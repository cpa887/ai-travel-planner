import { API_BASE_URL, handleUnauthorized } from './http'
import { createSseParser, type SseEvent } from '../utils/sse'

/** 可直接向用户展示的流式请求错误。 */
export class AiStreamError extends Error {}

/** 校验后的事件类型，页面按 type 分支处理。 */
export type AiConversationStreamEvent =
  | { type: 'start' | 'heartbeat' }
  | { type: 'progress' | 'delta'; message: string }
  | { type: 'complete'; updatedAt: string; hasDraft: boolean }
  | { type: 'error'; code: string; message: string }

/**
 * 校验 SSE 的 JSON 数据和对话归属。
 * 只返回页面需要的字段，不直接把任意响应对象交给页面。
 */
export function parseAiConversationStreamEvent(
  event: SseEvent,
  conversationId: string,
): AiConversationStreamEvent {
  const invalid = () => new AiStreamError(
    '流式事件格式不正确，请重新读取对话确认状态',
  )

  let value: unknown

  try {
    value = JSON.parse(event.data)
  } catch {
    // 不显示 JSON 解析异常，避免回显响应原文。
    throw invalid()
  }

  if (
    typeof value !== 'object' ||
    value === null ||
    Array.isArray(value)
  ) {
    throw invalid()
  }

  const data = value as Record<string, unknown>

  // 即使页面当前请求未变化，也核对事件中的对话 ID。
  if (data.conversationId !== conversationId) {
    throw invalid()
  }

  switch (event.event) {
    case 'start':
    case 'heartbeat':
      return { type: event.event }

    case 'progress':
    case 'delta':
      if (typeof data.message !== 'string') throw invalid()

      // 不 trim，回复片段里的空格和换行需要完整保留。
      return {
        type: event.event,
        message: data.message,
      }

    case 'complete':
      if (
        typeof data.updatedAt !== 'string' ||
        !data.updatedAt.trim() ||
        typeof data.hasDraft !== 'boolean'
      ) {
        throw invalid()
      }

      return {
        type: 'complete',
        // 保留后端原始版本字符串，不转成 Date。
        updatedAt: data.updatedAt,
        hasDraft: data.hasDraft,
      }

    case 'error':
      if (
        typeof data.code !== 'string' ||
        !data.code.trim() ||
        typeof data.message !== 'string' ||
        !data.message.trim()
      ) {
        throw invalid()
      }

      return {
        type: 'error',
        code: data.code,
        message: data.message,
      }

    default:
      // 当前前后端事件名称固定，未知事件不能默认为成功。
      throw invalid()
  }
}

/**
 * 使用 POST + JWT 读取 SSE。
 * 每次调用只发送一次，不自动重试，避免重复提交消息。
 */
export async function streamAiConversationMessage(
  conversationId: string,
  content: string,
  token: string,
  signal: AbortSignal,
  onEvent: (event: SseEvent) => void,
): Promise<void> {
  // 页面离开或账号变化时，由调用方取消。
  // 另设总时限，防止网络异常导致页面一直处于发送状态。
  const timeoutController = new AbortController()
  const timeoutId = window.setTimeout(
    () => timeoutController.abort(),
    210_000,
  )
  const requestSignal = AbortSignal.any([
    signal,
    timeoutController.signal,
  ])

  let reader: ReadableStreamDefaultReader<Uint8Array> | undefined

  try {
    requestSignal.throwIfAborted()

    const baseUrl = API_BASE_URL.replace(/\/+$/, '')
    const response = await fetch(
      `${baseUrl}/api/ai/conversations/${
        encodeURIComponent(conversationId)
      }/messages/stream`,
      {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${token}`,
          'Content-Type': 'application/json',
          // 连接前的权限、参数错误仍然返回 JSON。
          Accept: 'text/event-stream, application/json',
        },
        body: JSON.stringify({ content }),
        signal: requestSignal,
        cache: 'no-store',
      },
    )

    if (!response.ok) {
      // 错误响应不读取正文，主动取消，释放剩余传输资源。
      // 此时尚未创建 reader，不能依赖 finally 中的 reader 清理。
      try {
        await response.body?.cancel()
      } catch {
        // 清理失败不覆盖原来的 HTTP 错误提示。
      }

      if (response.status === 401) {
        // 仅清理本次凭证仍属于当前登录的情况。
        handleUnauthorized(token)
        throw new AiStreamError('登录已失效，请重新登录')
      }

      // 使用固定安全提示，不将代理错误页或内部响应原文展示出来。
      const message = {
        400: '请求内容不符合要求，请检查消息',
        403: '当前账号无权使用 AI 对话',
        404: '请求的接口或对话不存在，请重新读取确认',
        409: '对话已变化，请重新读取后再操作',
        429: '请求过于频繁，请稍后再试',
      }[response.status]

      throw new AiStreamError(
        message ?? '请求未能正常完成，请先重新读取对话确认状态',
      )
    }

    const contentType = response.headers.get('Content-Type') ?? ''

    if (
      contentType.split(';')[0]?.trim().toLowerCase() !==
      'text/event-stream'
    ) {
      await response.body?.cancel()
      throw new AiStreamError('响应格式不正确，请重新读取对话确认状态')
    }

    if (!response.body) {
      throw new AiStreamError('浏览器未能读取响应流，请重新读取对话')
    }

    reader = response.body.getReader()

    // 同一个解码器持续使用，保留跨网络块的 UTF-8 字节。
    const decoder = new TextDecoder('utf-8', { fatal: true })
    const push = createSseParser(onEvent)

    while (true) {
      requestSignal.throwIfAborted()

      const { value, done } = await reader.read()

      // 读取期间可能刚好退出页面，不再处理旧事件。
      requestSignal.throwIfAborted()

      if (done) {
        push(decoder.decode())
        break
      }

      push(decoder.decode(value, { stream: true }))
    }
  } catch (error: unknown) {
    if (signal.aborted) {
      // 主动取消交给页面识别，不显示“网络失败”。
      throw signal.reason
    }

    if (timeoutController.signal.aborted) {
      throw new AiStreamError(
        '等待响应超时，请先重新读取对话确认状态',
      )
    }

    if (error instanceof AiStreamError) throw error

    // 网络、解码或解析异常都不自动重发。
    throw new AiStreamError(
      '连接中断或响应异常，请先重新读取对话确认状态',
    )
  } finally {
    window.clearTimeout(timeoutId)

    if (reader) {
      try {
        // 包括事件处理抛错的情况，都停止读取并释放连接资源。
        await reader.cancel()
      } catch {
        // 连接可能已经断开，清理失败不覆盖原来的错误。
      } finally {
        reader.releaseLock()
      }
    }
  }
}
