import { aiHttp } from './http'

export interface ChatThread {
  id: string
  title: string
  created_at: string
  updated_at: string
}

export interface ChatMessage {
  role: 'user' | 'assistant'
  content: string
}

export interface ChatHistory {
  thread_id: string
  messages: ChatMessage[]
}

const threadsUrl = '/api/v1/chat-threads'

export function threadUrl(threadId: string) {
  return `${threadsUrl}/${encodeURIComponent(threadId)}`
}

export function createChatThread(title?: string) {
  // 未指定标题时发送空对象，使用 Python 的默认标题。
  return aiHttp.post<ChatThread>(threadsUrl, { title })
}

export function listChatThreads() {
  return aiHttp.get<ChatThread[]>(threadsUrl)
}

export function renameChatThread(threadId: string, title: string) {
  return aiHttp.patch<ChatThread>(threadUrl(threadId), { title })
}

export function deleteChatThread(threadId: string) {
  return aiHttp.delete<void>(threadUrl(threadId))
}

export function getChatHistory(threadId: string, signal?: AbortSignal) {
  // 历史加载可以独立取消，不影响同一会话的流式回复。
  return aiHttp.get<ChatHistory>(`${threadUrl(threadId)}/messages`, { signal })
}
