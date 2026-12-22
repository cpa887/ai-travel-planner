import axios from 'axios'

import { aiHttp } from './http'
import type { PlanDraft } from './planDrafts'
import { createSseParser, type SseEvent } from '../utils/sse'

export class ChatStreamError extends Error {
  readonly code?: number

  constructor(message: string, code?: number) {
    super(message)
    this.code = code
  }
}

type ChatUpdate =
  | { type: 'message'; text: string }
  | { type: 'draft'; draft: PlanDraft }

function parseEvent(event: SseEvent, threadId: string): ChatUpdate | { type: 'done' } {
  // FastAPI 将文本片段和 [DONE] 也编码为 JSON 字符串，保留空格和换行。
  const data = JSON.parse(event.data)
  switch (event.event) {
    case 'message':
      if (typeof data === 'string') return { type: 'message', text: data }
      break
    case 'draft':
      if (
        data?.thread_id === threadId && typeof data.id === 'string' && data.id &&
        Number.isInteger(data.version) && data.version > 0 &&
        typeof data.content?.planName === 'string' && Array.isArray(data.content.days)
      ) return { type: 'draft', draft: data }
      break
    case 'error':
      // Python 报错后直接结束，不再等待 done。
      if (Number.isInteger(data?.code) && typeof data.message === 'string' && data.message.trim()) {
        throw new ChatStreamError(data.message, data.code)
      }
      break
    case 'done':
      if (data === '[DONE]') return { type: 'done' }
  }
  throw new ChatStreamError('对话事件格式异常，请重新加载会话')
}

const httpMessages: Record<number, string> = {
  400: '请检查消息内容',
  401: '登录已失效，请重新登录',
  403: '当前账号无权使用 AI 对话',
  404: '会话不存在，请刷新会话列表',
  409: '草稿已变化，请重新加载草稿',
  422: '请检查会话和消息内容',
  429: '请求过于频繁，请稍后再试',
}

/** 每次调用独立读取一个会话。收到 done 才成功返回，失败时不自动重发。 */
export async function streamChat(
  threadId: string,
  message: string,
  signal: AbortSignal,
  onUpdate: (update: ChatUpdate) => void,
): Promise<void> {
  const timeout = AbortSignal.timeout(210_000)
  const requestSignal = AbortSignal.any([signal, timeout])
  // 只记录失败阶段，不输出请求头、消息或响应原文。
  const failures = {
    connect: '未能连接 AI 对话接口，请检查网络和 Python 服务',
    open: '无法打开回复流，请检查浏览器和接口响应',
    read: '读取回复时连接中断，请重新加载会话',
    parse: '回复数据解析失败，请重新加载会话',
    update: '更新聊天内容失败，请重新加载会话',
  }
  let stage: keyof typeof failures = 'connect'
  let reader: ReadableStreamDefaultReader<Uint8Array> | undefined
  const cancel = () => { void reader?.cancel().catch(() => {}) }

  try {
    requestSignal.throwIfAborted()
    const response = await aiHttp.post<ReadableStream<Uint8Array>>(
      '/api/v1/chat',
      { thread_id: threadId, message },
      {
        adapter: 'fetch',
        responseType: 'stream',
        headers: {
          Accept: 'text/event-stream, application/json',
          // 禁止 Axios 主动添加 User-Agent，由浏览器管理，避免额外的跨域预检头。
          'User-Agent': false,
        },
        signal: requestSignal,
        // 覆盖普通请求的 10 秒超时，使用上面的流式请求总时限。
        timeout: 0,
      },
    )
    stage = 'open'
    reader = response.data.getReader()
    requestSignal.addEventListener('abort', cancel, { once: true })
    requestSignal.throwIfAborted()
    if (String(response.headers['content-type']).split(';')[0]?.trim().toLowerCase() !== 'text/event-stream') {
      throw new ChatStreamError('响应格式异常，请重新加载会话')
    }

    let finished = false
    const decoder = new TextDecoder('utf-8', { fatal: true })
    const push = createSseParser(event => {
      if (finished || requestSignal.aborted) return
      const update = parseEvent(event, threadId)
      if (update.type === 'done') finished = true
      else {
        stage = 'update'
        onUpdate(update)
        stage = 'parse'
      }
    })
    while (!finished) {
      stage = 'read'
      const chunk = await reader.read()
      requestSignal.throwIfAborted()
      if (chunk.done) throw new ChatStreamError('回复未正常结束，请重新加载会话')
      stage = 'parse'
      push(decoder.decode(chunk.value, { stream: true }))
      requestSignal.throwIfAborted()
    }
  } catch (error) {
    if (axios.isAxiosError<ReadableStream>(error) && error.response) {
      // 非 2xx 同样返回流，不展示代理错误页或内部响应正文。
      void error.response.data?.cancel?.().catch(() => {})
    }
    if (signal.aborted) throw signal.reason
    if (timeout.aborted) throw new ChatStreamError('回复超时，请重新加载会话')
    if (error instanceof ChatStreamError) throw error
    if (import.meta.env.DEV) {
      console.warn('[AI SSE]', {
        stage,
        type: error instanceof Error ? error.name : 'Unknown',
        code: axios.isAxiosError(error) ? error.code : undefined,
        status: axios.isAxiosError(error) ? error.response?.status : undefined,
      })
    }
    if (axios.isAxiosError(error) && error.response) {
      const status = error.response.status
      throw new ChatStreamError(httpMessages[status] ?? 'AI 对话请求失败', status)
    }
    throw new ChatStreamError(failures[stage])
  } finally {
    requestSignal.removeEventListener('abort', cancel)
    cancel()
    reader?.releaseLock()
  }
}
