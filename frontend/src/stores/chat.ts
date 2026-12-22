import { computed, reactive, ref } from 'vue'
import { defineStore } from 'pinia'

import { createChatThread, deleteChatThread, getChatHistory, listChatThreads, renameChatThread, type ChatMessage, type ChatThread } from '../api/chatThreads'
import { getPlanDraft, type PlanDraft } from '../api/planDrafts'
import { ChatStreamError, streamChat } from '../api/chatStream'

interface ChatSession {
  messages: ChatMessage[]
  draft: PlanDraft | null
  input: string
  error: string
  loaded: boolean
  isLoading: boolean
  isGenerating: boolean
}

// 一轮工具调用可能留下多条 AI 历史消息。只合并相邻回复，保留用户消息边界。
function groupHistory(messages: ChatMessage[]): ChatMessage[] {
  const result: ChatMessage[] = []
  for (const message of messages) {
    const last = result.at(-1)
    if (message.role === 'assistant' && last?.role === 'assistant') {
      last.content += '\n\n' + message.content
    } else {
      result.push({ ...message })
    }
  }
  return result
}

export const useChatStore = defineStore('chat', () => {
  const sessions = reactive(new Map<string, ChatSession>())
  const activeThreadId = ref<string | null>(null)
  const current = computed(() => activeThreadId.value
    ? sessions.get(activeThreadId.value) : undefined)

  // 每个会话独立请求。加载与生成互斥，切换会话不会取消后台请求。
  const requests = new Map<string, AbortController>()

  // done 后的历史同步不占用生成状态，下一次发送或手动刷新优先。
  const historySyncs = new Map<string, AbortController>()

  async function syncReply(threadId: string, session: ChatSession, message: string) {
    const controller = new AbortController()
    historySyncs.set(threadId, controller)
    try {
      const { data } = await getChatHistory(threadId, controller.signal)
      if (controller.signal.aborted || data.thread_id !== threadId) return

      // 只替换本轮回复，历史尚未写完时保留本地已收到的内容。
      const history = groupHistory(data.messages)
      const answer = history.at(-1)
      const question = history.at(-2)
      if (answer?.role !== 'assistant' || !answer.content.trim() ||
          question?.role !== 'user' || question.content.trim() !== message) return
      if (session.messages.at(-1)?.role === 'assistant') session.messages.pop()
      session.messages.push(answer)
    } catch {
      // 同步失败不重发问题，也不把已完成的对话标记成生成失败。
    } finally {
      if (historySyncs.get(threadId) === controller) historySyncs.delete(threadId)
    }
  }

  const threads = ref<ChatThread[]>([])
  const loadingThreads = ref(false)
  const threadsError = ref('')
  let listVersion = 0

  async function loadThreads() {
    // 只接受最近一次刷新，退出登录后丢弃旧账号的响应。
    const version = ++listVersion
    loadingThreads.value = true
    threadsError.value = ''
    try {
      const response = await listChatThreads()
      if (version === listVersion) threads.value = response.data
    } catch {
      if (version === listVersion) threadsError.value = '会话列表加载失败'
    } finally {
      if (version === listVersion) loadingThreads.value = false
    }
  }

  const creating = ref(false)
  let accountVersion = 0

  const deleting = reactive(new Set<string>())

  async function removeThread(id: string) {
    // 确认弹窗打开后状态可能已变化，发送删除请求前再次检查。
    if (deleting.has(id) || sessions.get(id)?.isGenerating ||
        !threads.value.some(thread => thread.id === id)) return

    const version = accountVersion
    deleting.add(id)
    threadsError.value = ''
    try {
      await deleteChatThread(id)
      if (version !== accountVersion) return
      // 作废较早的列表响应，终止该会话尚未完成的历史及草稿加载。
      // 删除前的列表可能包含已删会话，重新获取其他会话的最新顺序。
      if (loadingThreads.value) void loadThreads()
      historySyncs.get(id)?.abort()
      requests.get(id)?.abort()
      requests.delete(id)
      sessions.delete(id)
      const index = threads.value.findIndex(thread => thread.id === id)
      if (index >= 0) threads.value.splice(index, 1)

      // 删除后台会话时不改变用户当前正在阅读的内容。
      if (activeThreadId.value === id) {
        const next = threads.value[Math.max(index, 0)] ?? threads.value.at(-1)
        if (next) void selectThread(next.id)
        else activeThreadId.value = null
      }
    } catch {
      if (version === accountVersion) threadsError.value = '删除会话失败，请刷新列表后重试'
    } finally {
      if (version === accountVersion) deleting.delete(id)
    }
  }

  async function renameThread(id: string, value: string) {
    const title = value.trim()
    const thread = threads.value.find(item => item.id === id)
    if (!thread || !title || Array.from(title).length > 200) return false
    if (title === thread.title) return true

    const version = accountVersion
    const { data } = await renameChatThread(id, title)
    if (version !== accountVersion || data.id !== id) return false
    // 只更新列表元数据，保留正在生成的回复、预输入和草稿。
    const index = threads.value.findIndex(item => item.id === id)
    if (index >= 0) threads.value[index] = data
    // 重命名会更新服务端时间，按最新列表排序。
    void loadThreads()
    return true
  }

  async function createThread() {
    if (creating.value) return
    const version = accountVersion
    const previous = activeThreadId.value
    creating.value = true
    threadsError.value = ''
    try {
      const { data } = await createChatThread()
      if (version !== accountVersion) return
      // 新会话没有历史和草稿，直接开放输入；不抢走用户刚切换到的会话。
      sessionFor(data.id).loaded = true
      threads.value = [data, ...threads.value.filter(t => t.id !== data.id)]
      if (activeThreadId.value === previous) activeThreadId.value = data.id
      if (loadingThreads.value) void loadThreads()
    } catch {
      if (version === accountVersion) threadsError.value = '新建会话失败，请重试'
    } finally {
      if (version === accountVersion) creating.value = false
    }
  }

  function sessionFor(threadId: string) {
    if (!sessions.has(threadId)) {
      sessions.set(threadId, {
        messages: [], draft: null, input: '', error: '',
        loaded: false, isLoading: false, isGenerating: false,
      })
    }
    return sessions.get(threadId)!
  }

  async function selectThread(threadId: string) {
    activeThreadId.value = threadId
    const session = sessionFor(threadId)
    if (!session.loaded) await reload(threadId)
  }

  async function reload(threadId: string) {
    const session = sessions.get(threadId)
    if (!session || requests.has(threadId)) return

    historySyncs.get(threadId)?.abort()
    const controller = new AbortController()
    requests.set(threadId, controller)
    session.isLoading = true
    session.error = ''
    try {
      const [history, draft] = await Promise.all([
        getChatHistory(threadId, controller.signal),
        getPlanDraft(threadId, controller.signal),
      ])
      if (controller.signal.aborted) return
      if (history.data.thread_id !== threadId ||
          (draft.data && draft.data.thread_id !== threadId)) {
        throw new Error('会话不匹配')
      }
      session.messages = groupHistory(history.data.messages)
      session.draft = draft.data
      session.loaded = true
    } catch {
      if (controller.signal.aborted) return
      controller.abort()
      session.loaded = false
      session.error = '会话加载失败，请重新加载'
    } finally {
      session.isLoading = false
      if (requests.get(threadId) === controller) requests.delete(threadId)
    }
  }

  async function send(threadId: string) {
    const session = sessions.get(threadId)
    if (!session?.loaded || deleting.has(threadId) || requests.has(threadId)) return
    const message = session.input.trim()
    if (!message) return

    historySyncs.get(threadId)?.abort()
    const controller = new AbortController()
    requests.set(threadId, controller)
    session.isGenerating = true
    session.error = ''
    // 只清空本次发送的内容，不覆盖生成期间预输入的下一条消息。
    session.input = ''
    session.messages.push({ role: 'user', content: message })
    let reply: ChatMessage | undefined
    try {
      await streamChat(threadId, message, controller.signal, update => {
        // 始终写入发起请求的会话，不读取当前选中的会话。
        if (controller.signal.aborted) return
        if (update.type === 'draft') {
          session.draft = update.draft
          return
        }
        if (!reply) {
          reply = reactive<ChatMessage>({ role: 'assistant', content: '' })
          session.messages.push(reply)
        }
        reply.content += update.text
      })
      if (!controller.signal.aborted) {
        // 收到 done 后并行同步最终回复和服务端的最新会话排序。
        void syncReply(threadId, session, message)
        void loadThreads()
      }
    } catch (error) {
      if (controller.signal.aborted) return
      session.error = error instanceof ChatStreamError ? error.message : '回复失败，请重新加载会话'
    } finally {
      session.isGenerating = false
      if (requests.get(threadId) === controller) requests.delete(threadId)
    }
  }

  function reset() {
    for (const controller of historySyncs.values()) controller.abort()
    historySyncs.clear()
    for (const controller of requests.values()) controller.abort()
    requests.clear()
    accountVersion++
    deleting.clear()
    creating.value = false
    listVersion++
    threads.value = []
    loadingThreads.value = false
    threadsError.value = ''
    sessions.clear()
    activeThreadId.value = null
  }

  return {
    deleting, removeThread, creating, createThread, renameThread, threads, loadingThreads, threadsError, loadThreads,
    sessions, activeThreadId, current, selectThread, reload, send, reset,
  }
})
