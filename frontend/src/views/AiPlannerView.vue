<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { isAxiosError } from 'axios'
import { useAuthStore } from '../stores/auth'
import {
  createAiConversation,
  deleteAiConversation,
  getAiConversation,
  type AiConversation,
  type AiConversationMessage,
} from '../api/aiConversations'
import {
  AiStreamError,
  parseAiConversationStreamEvent,
  streamAiConversationMessage,
} from '../api/aiConversationStream'
import { getApiErrorMessage } from '../utils/apiError'

const auth = useAuthStore()

const route = useRoute()
const router = useRouter()

// 以服务端返回的完整对话为准，不在前端自行拼接历史。
const conversation = ref<AiConversation | null>(null)
const messageInput = ref('')
const messageTextarea = ref<HTMLTextAreaElement | null>(null)

// 临时显示本轮消息，不提前写入服务端历史或替换旧草稿。
const pendingUserMessage = ref('')
const streamingReply = ref('')
const processingStage = ref('')

// 请求结果不确定时，先重新读取，避免直接重复发送。
const needsConversationReload = ref(false)

// 创建、恢复或清空对话后，以服务端状态替换临时显示。
watch(
  conversation,
  () => {
    pendingUserMessage.value = ''
    streamingReply.value = ''
    processingStage.value = ''
    needsConversationReload.value = false
  },
  { flush: 'sync' },
)

// 每次发送创建一个控制器，离开页面或切换身份时取消。
let activeStream: AbortController | null = null

// 服务端历史 + 当前正在发送的一轮消息。
const displayedMessages = computed<AiConversationMessage[]>(() => {
  const messages = [...(conversation.value?.messages ?? [])]

  if (pendingUserMessage.value) {
    messages.push({
      role: 'user',
      content: pendingUserMessage.value,
    })
  }

  if (streamingReply.value) {
    messages.push({
      role: 'assistant',
      content: streamingReply.value,
    })
  }

  return messages
})

// 分别记录恢复、创建、发送和删除的等待状态。
const restoringConversation = ref(false)
const creatingConversation = ref(false)
const sendingMessage = ref(false)
const deletingConversation = ref(false)

const conversationError = ref('')

const conversationBusy = computed(() =>
  restoringConversation.value ||
  creatingConversation.value ||
  sendingMessage.value ||
  deletingConversation.value,
)

const messagesElement = ref<HTMLDivElement | null>(null)

// 历史恢复、本轮用户消息或回复片段变化后，滚动到底部。
// 监听整个对话：历史达到 20 条后，数量不变也能触发。
watch(
  displayedMessages,
  () => {
    const element = messagesElement.value
    if (!element) return

    element.scrollTop = element.scrollHeight
  },
  { flush: 'post' },
)

// 浏览器只保存当前对话 ID，消息和草稿仍从后端读取。
// 按用户区分，避免切换账号后恢复到另一个用户的对话。
const conversationStorageKey = computed(() => {
  const userId = auth.user?.id
  return userId == null ? null : `travel_ai_conversation_${userId}`
})

// 离开页面后，不再接收这次页面发起的请求结果。
let pageDisposed = false

onBeforeUnmount(() => {
  pageDisposed = true
  activeStream?.abort()
})

// 身份变化时立即取消旧流，并清除旧账号的页面内容。
watch(
  [() => auth.token, () => auth.user?.id],
  () => {
    activeStream?.abort()
    conversation.value = null
    messageInput.value = ''
    pendingUserMessage.value = ''
    streamingReply.value = ''
    processingStage.value = ''
    conversationError.value = ''
  },
  { flush: 'sync' },
)

/** 创建新的空对话，不调用模型。 */
async function handleCreateConversation() {
  if (conversationBusy.value) return
  if (auth.user?.role !== 'USER') return

  // 固定本次请求的账号和凭证，避免切换账号后写回旧结果。
  const storageKey = conversationStorageKey.value
  const requestToken = auth.token
  if (!storageKey || !requestToken) return

  creatingConversation.value = true
  conversationError.value = ''

  try {
    const response = await createAiConversation()

    if (
      pageDisposed ||
      auth.token !== requestToken ||
      conversationStorageKey.value !== storageKey
    ) return

    conversation.value = response.data
    messageInput.value = ''

    try {
      // 仅保存 ID，刷新后通过后端恢复完整对话。
      localStorage.setItem(storageKey, response.data.conversationId)
    } catch {
      // 存储受限不影响当前聊天，但需要说明无法保证刷新恢复。
      conversationError.value = '对话已创建，但浏览器无法记住对话，刷新后可能无法恢复。'
    }
  } catch (error: unknown) {
    if (pageDisposed || auth.token !== requestToken) return

    conversationError.value = getApiErrorMessage(
      error,
      '创建对话失败，请重试',
    )
  } finally {
    creatingConversation.value = false
  }
}

/** 恢复当前用户未过期的对话，不调用模型。 */
async function restoreConversation() {
  if (conversationBusy.value) return
  if (auth.user?.role !== 'USER') return

  const storageKey = conversationStorageKey.value
  const requestToken = auth.token
  if (!storageKey || !requestToken) return

  restoringConversation.value = true
  conversationError.value = ''

  let conversationId: string | null = null

  try {
    // 从草稿页返回时，优先恢复地址中指定的原对话。
    // 普通进入聊天页时，继续恢复浏览器记住的对话。
    const requestedId = route.query.conversationId

    conversationId =
      typeof requestedId === 'string' && requestedId.trim()
        ? requestedId.trim()
        : localStorage.getItem(storageKey)
    if (!conversationId) return

    const response = await getAiConversation(conversationId)

    if (
      pageDisposed ||
      auth.token !== requestToken ||
      conversationStorageKey.value !== storageKey
    ) return

    // 恢复消息、已识别需求和当前草稿。
    conversation.value = response.data

    try {
      // 将刚恢复的对话记为当前对话，供后续刷新恢复。
      localStorage.setItem(storageKey, response.data.conversationId)

      // 成功记住后移除临时定位参数。
      // 避免用户随后新建对话，刷新时又被旧参数带回原对话。
      if (route.query.conversationId !== undefined) {
        const query = { ...route.query }
        delete query.conversationId
        await router.replace({ query })
      }
    } catch {
      conversationError.value =
        '对话已恢复，但无法更新浏览器中的恢复信息。'
    }
  } catch (error: unknown) {
    if (
      pageDisposed ||
      auth.token !== requestToken ||
      conversationStorageKey.value !== storageKey
    ) return

    if (isAxiosError(error) && error.response?.status === 404) {
      conversation.value = null

      try {
        // 只清理本次读取的 ID，避免误删其他标签页刚保存的新 ID。
        if (localStorage.getItem(storageKey) === conversationId) {
          localStorage.removeItem(storageKey)
        }
      } catch {
        // 浏览器存储受限时，仍允许用户新建对话。
      }

      conversationError.value = '原对话已过期或被清空，请新建对话。'
      return
    }

    // 网络等临时错误不删除 ID，用户可以重试恢复。
    conversationError.value = getApiErrorMessage(
      error,
      '恢复对话失败，请重试',
    )
  } finally {
    restoringConversation.value = false
  }
}

/**
 * 给浏览器留出绘制时间。
 * 页面离开或账号变化时立即结束等待，并清理定时器。
 */
function waitForReplyDisplay(signal: AbortSignal): Promise<void> {
  if (signal.aborted) return Promise.resolve()

  return new Promise(resolve => {
    const timer = window.setTimeout(finish, 30)

    function finish() {
      window.clearTimeout(timer)
      signal.removeEventListener('abort', finish)
      resolve()
    }

    signal.addEventListener('abort', finish, { once: true })
  })
}

/** 回车直接发送，Ctrl + Enter 在光标处插入换行；输入法组合输入时不拦截。 */
function handleInputKeydown(event: KeyboardEvent) {
  if (event.key !== 'Enter' || event.isComposing) return

  event.preventDefault()

  if (!event.ctrlKey) {
    handleSendMessage()
    return
  }

  insertNewline()
}

/** 手动插入换行，不依赖浏览器的默认行为。 */
async function insertNewline() {
  const textarea = messageTextarea.value
  if (!textarea) return

  const start = textarea.selectionStart
  const end = textarea.selectionEnd
  const next = `${messageInput.value.slice(0, start)}\n${messageInput.value.slice(end)}`

  if (next.length > 2000) return

  messageInput.value = next
  await nextTick()
  textarea.selectionStart = start + 1
  textarea.selectionEnd = start + 1
}

/** 发送本轮正文，由后端读取历史并处理需求或草稿。 */
async function handleSendMessage() {
  if (conversationBusy.value) return
  if (auth.user?.role !== 'USER') return

  const current = conversation.value
  const content = messageInput.value.trim()

  if (!current) {
    conversationError.value = '请先新建或恢复对话。'
    return
  }

  if (!content || content.length > 2000) {
    conversationError.value = '请输入消息，且不能超过 2000 字符。'
    return
  }

  if (needsConversationReload.value) {
    conversationError.value = '请先重新读取对话，确认上一条消息的结果。'
    return
  }

  const conversationId = current.conversationId
  const requestToken = auth.token
  const requestUserId = auth.user?.id
  if (!requestToken) return

  const controller = new AbortController()
  activeStream = controller

  // 立即显示本轮用户消息，但输入框内容等成功同步后再清空。
  pendingUserMessage.value = content
  streamingReply.value = ''
  processingStage.value = '正在连接……'
  sendingMessage.value = true
  conversationError.value = ''

  let completed = false

  // 网络接收继续进行，展示按顺序排队。
  let displayQueue = Promise.resolve()
  let displayStopped = false

  // 每次处理事件和异步结果前，都确认仍属于当前页面和账号。
  const isCurrentRequest = () =>
    !pageDisposed &&
    !controller.signal.aborted &&
    activeStream === controller &&
    auth.token === requestToken &&
    auth.user?.id === requestUserId &&
    conversation.value?.conversationId === conversationId

  try {
    try {
      await streamAiConversationMessage(
        conversationId,
        content,
        requestToken,
        controller.signal,
        rawEvent => {
          if (!isCurrentRequest() || completed) return

          const event = parseAiConversationStreamEvent(
            rawEvent,
            conversationId,
          )

          switch (event.type) {
            case 'start':
              processingStage.value = '正在理解你的旅行需求…'
              break

            case 'heartbeat':
              // 心跳不覆盖当前业务阶段。
              break

            case 'progress':
              processingStage.value = event.message
              break

            case 'delta':
              displayQueue = displayQueue.then(async () => {
                // 按 Unicode 码点拆分，避免截断 emoji 的代理对。
                const characters = Array.from(event.message)

                for (let offset = 0; offset < characters.length; offset += 8) {
                  if (displayStopped || !isCurrentRequest()) return

                  streamingReply.value += characters
                    .slice(offset, offset + 8)
                    .join('')

                  // 每次展示最多 8 个字符，间隔约 30 毫秒。
                  await waitForReplyDisplay(controller.signal)
                }
              })
              break

            case 'complete':
              // 解析函数已检查版本与草稿状态。
              // 完整消息和草稿仍通过后续 GET 获取。
              completed = true
              processingStage.value = '正在显示回复……'
              break

            case 'error':
              throw new AiStreamError(event.message)
          }
        },
      )
    } catch (error: unknown) {
      // 已收到成功事件后即使连接异常，也尝试读取已保存结果。
      // 没收到成功事件时，不自行猜测业务是否成功。
      if (!completed) throw error
    }

    if (!isCurrentRequest()) return

    if (!completed) {
      throw new AiStreamError(
        '连接已结束，但未收到完成确认，请先重新读取对话',
      )
    }

    // 收到完成事件后，先等已接收的回复展示完。
    // 避免 GET 返回完整历史，立即覆盖尚未显示完的临时回复。
    await displayQueue
    if (!isCurrentRequest()) return

    processingStage.value = '正在同步最新对话……'

    // 不调用 restoreConversation：当前 sendingMessage 会使其提前返回。
    const response = await getAiConversation(conversationId)

    if (!isCurrentRequest()) return

    // 使用最新完整状态；其他标签页可能已产生比 complete 更新的版本。
    // 上面的 watch 会同时移除临时消息，避免重复显示。
    conversation.value = response.data

    if (messageInput.value.trim() === content) {
      messageInput.value = ''
    }
  } catch (error: unknown) {
    if (!isCurrentRequest()) return

    // 保留输入、用户临时消息和旧草稿。
    // 清除不完整回复，避免把片段误认为最终结果。
    displayStopped = true
    streamingReply.value = ''
    needsConversationReload.value = true

    const message = error instanceof AiStreamError
      ? error.message
      : getApiErrorMessage(error, '同步对话失败')

    conversationError.value = message.includes('重新读取')
      ? message
      : `${message}。请先重新读取对话确认状态。`
  } finally {
    // 无论成功、失败还是离开页面，都停止剩余展示并清理等待。
    displayStopped = true
    controller.abort()

    // 旧请求不能清理后来创建的新请求状态。
    if (activeStream === controller) {
      activeStream = null
      sendingMessage.value = false
      processingStage.value = ''
    }
  }
}

/** 删除当前对话及其草稿，不影响已保存的旅游计划。 */
async function handleClearConversation() {
  if (conversationBusy.value) return
  if (auth.user?.role !== 'USER') return

  const current = conversation.value
  const storageKey = conversationStorageKey.value
  const requestToken = auth.token
  if (!current || !storageKey || !requestToken) return

  const conversationId = current.conversationId
  deletingConversation.value = true
  conversationError.value = ''

  try {
    await deleteAiConversation(conversationId)

    if (
      pageDisposed ||
      auth.token !== requestToken ||
      conversation.value?.conversationId !== conversationId
    ) return

    conversation.value = null
    messageInput.value = ''

    try {
      // 避免误删其他标签页新建对话后保存的 ID。
      if (localStorage.getItem(storageKey) === conversationId) {
        localStorage.removeItem(storageKey)
      }
    } catch {
      conversationError.value =
        '对话已清空，但浏览器中的恢复记录未能清除。'
    }
  } catch (error: unknown) {
    if (
      pageDisposed ||
      auth.token !== requestToken ||
      conversation.value?.conversationId !== conversationId
    ) return

    // 删除失败时保留页面内容，允许用户再次尝试。
    conversationError.value = getApiErrorMessage(
      error,
      '清空对话失败，请重试',
    )
  } finally {
    deletingConversation.value = false
  }
}

onMounted(restoreConversation)
</script>

<template>
  <main class="ai-planner" :class="{ 'has-draft': !!conversation?.draft }">
    <header class="ai-heading">
      <div class="ai-heading-copy">
        <span class="ai-label">TRAVEL · AI 旅行助手</span>
        <h1>聊聊你的下一段旅程</h1>
        <p>从旅行建议到每日安排，一起完善你的出行计划。</p>
      </div>

      <nav class="ai-heading-links" aria-label="页面导航">
        <RouterLink to="/">返回首页</RouterLink>
        <RouterLink to="/my-plans">我的旅游计划 →</RouterLink>
      </nav>
    </header>

    <section class="conversation-panel" aria-label="AI 行程对话">
      <div class="conversation-actions">
        <button
          type="button"
          class="btn btn-accent-secondary"
          :disabled="conversationBusy"
          @click="handleCreateConversation"
        >
          {{ creatingConversation ? '正在创建……' : '新建对话' }}
        </button>

        <button
          type="button"
          class="btn btn-danger"
          :disabled="!conversation || conversationBusy"
          @click="handleClearConversation"
        >
          {{ deletingConversation ? '正在清空……' : '清空当前对话' }}
        </button>

        <button
          type="button"
          class="btn btn-accent-secondary"
          :disabled="conversationBusy"
          @click="restoreConversation"
        >
          {{ restoringConversation ? '正在读取……' : '重新读取对话' }}
        </button>
      </div>

      <p v-if="conversationError" class="error-message" role="alert">
        {{ conversationError }}
      </p>

      <div
        ref="messagesElement"
        class="conversation-messages"
        role="log"
        aria-live="polite"
      >
        <div v-if="!displayedMessages.length" class="conversation-welcome">
          <span class="welcome-label">AI 旅行助手</span>
          <h2>下一段旅程，想怎么出发？</h2>
          <p>
            {{
              conversation
                ? '告诉我目的地、天数和偏好，我们一起完善行程。'
                : '点击上方“新建对话”，开始规划你的旅行。'
            }}
          </p>

          <blockquote class="welcome-example">
            <span>可以这样描述</span>
            <p>我们三个人去北京玩三天，总预算 5000 元，喜欢历史文化。</p>
          </blockquote>
        </div>

        <article
          v-for="(message, index) in displayedMessages"
          :key="index"
          class="conversation-message"
          :class="message.role"
        >
          <!-- 用户消息显示当前昵称，缺失时回退到用户名。 -->
          <strong>{{ message.role === 'user' ? (auth.user?.nickname?.trim() || auth.user?.username || '你') : 'AI 助手' }}</strong>
          <!-- 使用文本插值显示内容，不将模型回复作为 HTML 执行。 -->
          <p style="white-space: pre-wrap; overflow-wrap: anywhere">
            {{ message.content }}
          </p>
        </article>
      </div>

      <form @submit.prevent="handleSendMessage">
        <label for="ai-message">旅行需求或修改要求</label>
        <textarea
          id="ai-message"
          ref="messageTextarea"
          v-model="messageInput"
          rows="4"
          maxlength="2000"
          :disabled="!conversation || conversationBusy"
          placeholder="例如：把第一天安排得轻松一点"
          @keydown="handleInputKeydown"
        />

        <div class="form-actions">
          <span class="send-hint">Ctrl + Enter 换行</span>
          <button
            type="submit"
            class="btn btn-accent"
            :disabled="
              !conversation ||
              conversationBusy ||
              needsConversationReload ||
              !messageInput.trim()
            "
          >
            {{ sendingMessage ? '正在处理……' : '发送' }}
          </button>
        </div>
      </form>

      <p v-if="sendingMessage" class="processing-status" role="status">
        <span class="processing-dot" aria-hidden="true"></span>
        <span>{{ processingStage || '正在整理你的旅行需求…' }}</span>
      </p>
    </section>

    <section
      v-if="conversation?.draft"
      class="draft-preview"
      aria-label="当前草稿状态"
    >
      <h2>行程草稿已生成</h2>
      <p>这是一份临时草稿。你可以继续通过对话调整，或进入草稿页编辑，再保存为正式旅游计划。</p>

      <!-- 请求处理期间不进入编辑页，避免读取到尚未更新的草稿。 -->
      <RouterLink
        v-if="!conversationBusy"
        class="btn btn-accent"
        :to="{
          name: 'ai-draft-edit',
          params: { conversationId: conversation.conversationId },
        }"
      >
        查看草稿
      </RouterLink>

      <p v-else role="status">当前操作完成后，可以查看草稿。</p>
    </section>
  </main>
</template>

<style scoped>
/* 无草稿时占满视口，页面不随消息增长；滚动交给消息区域。 */
.ai-planner {
  box-sizing: border-box;
  display: grid;
  grid-template-rows: auto minmax(0, 1fr);
  height: 100dvh;
  max-width: 1000px;
  margin: 0 auto;
  padding: 2rem 1.25rem;
}

/* 草稿出现后恢复页面滚动，保留聊天空间并在其下方显示草稿入口。 */
.ai-planner.has-draft {
  height: auto;
  min-height: 100dvh;
  grid-template-rows: auto minmax(32rem, 1fr) auto;
}

.ai-planner.has-draft .conversation-panel {
  height: max(32rem, 72dvh);
}

.draft-preview {
  display: grid;
  gap: var(--space-3);
  min-width: 0;
  margin-top: var(--space-6);
  padding: var(--space-6);
  border: 1px solid var(--color-ai-border);
  border-radius: var(--radius-card);
  background: var(--color-ai-soft);
}

.draft-preview h2 {
  margin: 0;
  color: var(--color-ai);
  font-size: var(--font-size-subtitle);
  line-height: 1.4;
}

.draft-preview p {
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  line-height: 1.8;
}

.draft-preview .btn {
  justify-self: start;
  margin-top: var(--space-1);
}

.conversation-panel {
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
  gap: 1rem;
  padding: 1.25rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 0.75rem;
}

.conversation-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--color-border);
}

.conversation-actions .btn {
  padding: 0.5rem 0.75rem;
  font-size: var(--font-size-small);
}

/* 消息较多时在区域内滚动，避免输入框被推得太远。 */
.conversation-messages {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
  flex: 1;
  min-height: 0;
  overscroll-behavior-y: contain;
  overflow-y: auto;
  padding: 0.25rem;
}

/* 通过位置、角色名和颜色共同区分双方消息。 */
.conversation-message {
  flex-shrink: 0;
  box-sizing: border-box;
  min-width: 0;
  max-width: 86%;
  padding: var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  color: var(--color-text);
  font-size: var(--font-size-small);
  line-height: 1.8;
  overflow-wrap: anywhere;
}

.conversation-message.user {
  align-self: flex-end;
  border-color: var(--color-accent-border);
  border-top-right-radius: var(--space-1);
  background: var(--color-accent-soft);
}

.conversation-message.assistant {
  align-self: flex-start;
  border-color: var(--color-border);
  border-top-left-radius: var(--space-1);
  background: var(--color-surface-soft);
}

.conversation-message > strong {
  display: block;
  margin-bottom: var(--space-2);
  color: var(--color-accent-text);
  font-size: var(--font-size-xs);
  font-weight: 600;
}

.conversation-message.assistant > strong {
  color: var(--color-ai);
}

.conversation-message p {
  margin: 0;
}

.conversation-panel > :not(.conversation-messages) {
  flex-shrink: 0;
}

.conversation-panel > p {
  margin: 0;
  max-height: 15dvh;
  overflow-y: auto;
}

/* 输入区与消息区分开，保持在对话面板底部。 */
.conversation-panel form {
  display: grid;
  gap: var(--space-2);
  min-width: 0;
  padding: var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface-soft);
}

.conversation-panel form > label {
  color: var(--color-text-secondary);
  font-size: var(--font-size-xs);
  font-weight: 500;
}

.conversation-panel textarea {
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  height: clamp(4rem, 14dvh, 7rem);
  padding: var(--space-2);
  border: 1px solid transparent;
  border-radius: var(--radius-control);
  background: var(--color-surface);
  color: var(--color-text);
  font: inherit;
  font-size: var(--font-size-small);
  line-height: 1.7;
  resize: none;
}

.conversation-panel textarea:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 1px;
}

.conversation-panel .form-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}

.conversation-panel .form-actions > button {
  margin-left: auto;
}

.conversation-panel .send-hint {
  color: var(--color-text-muted);
  font-size: var(--font-size-xs);
}

.conversation-panel button:disabled,
.conversation-panel textarea:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

@media (max-width: 600px) {
  .ai-planner {
    padding: 1rem 0.75rem;
  }

  .conversation-panel {
    padding: 0.875rem;
  }

  .conversation-message {
    max-width: 100%;
  }
}

/* 等待提示保持轻量，不抢占消息内容的视觉重点。 */
.processing-status {
  display: flex;
  align-items: baseline;
  gap: var(--space-2);
  color: var(--color-ai);
  font-size: var(--font-size-xs);
  line-height: 1.7;
  overflow-wrap: anywhere;
}

.processing-dot {
  flex-shrink: 0;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: currentColor;
}

/* 引导区随消息区域滚动，小屏不会挤压底部输入框。 */
.conversation-welcome {
  flex-shrink: 0;
  width: min(100%, 560px);
  margin: auto;
  padding: var(--space-6) var(--space-3);
  text-align: center;
}

.welcome-label {
  color: var(--color-ai);
  font-size: var(--font-size-xs);
  font-weight: 600;
}

.conversation-welcome h2 {
  margin: var(--space-3) 0;
  color: var(--color-text);
  font-size: var(--font-size-subtitle);
  line-height: 1.5;
}

.conversation-welcome > p {
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  line-height: 1.8;
}

.welcome-example {
  margin: var(--space-6) 0 0;
  padding: var(--space-4);
  border: 1px solid var(--color-ai-border);
  border-radius: var(--radius-card);
  background: var(--color-ai-soft);
  text-align: left;
}

.welcome-example > span {
  color: var(--color-ai);
  font-size: var(--font-size-xs);
  font-weight: 600;
}

.welcome-example p {
  margin: var(--space-2) 0 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  line-height: 1.8;
}

.ai-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3) var(--space-6);
  margin-bottom: var(--space-4);
}

.ai-heading-copy {
  min-width: 0;
}

.ai-label {
  color: var(--color-ai);
  font-size: var(--font-size-xs);
  font-weight: 600;
}

.ai-heading h1 {
  margin: var(--space-2) 0;
  color: var(--color-text);
  font-size: var(--font-size-subtitle);
  line-height: 1.4;
}

.ai-heading p {
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  line-height: 1.7;
}

.ai-heading-links {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
}

.ai-heading-links a {
  padding-block: var(--space-2);
  color: var(--color-accent);
  font-size: var(--font-size-small);
  text-decoration: none;
}

.ai-heading-links a:hover {
  text-decoration: underline;
}

.ai-heading-links a:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 3px;
}
</style>
