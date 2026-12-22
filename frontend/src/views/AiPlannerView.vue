<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import AiReply from '../components/AiReply.vue'
import ChatSidebar from '../components/ChatSidebar.vue'
import { useAuthStore } from '../stores/auth'
import { useChatStore } from '../stores/chat'

const auth = useAuthStore()
const chat = useChatStore()
const route = useRoute()
const router = useRouter()
const historyOpen = ref(false)
const historyButton = ref<HTMLButtonElement | null>(null)

function closeHistory() {
  if (!historyOpen.value) return
  historyOpen.value = false
  historyButton.value?.focus({ preventScroll: true })
}

// 草稿页刷新后 Pinia 可能为空，返回时按路由恢复原会话。
onMounted(() => {
  const id = route.query.conversationId
  if (typeof id !== 'string' || !id) return
  if (id !== chat.activeThreadId) void chat.selectThread(id)
  // 返回参数只用于本次定位，删除或切换后刷新不再打开旧会话。
  const query = { ...route.query }
  delete query.conversationId
  void router.replace({ query })
})

const conversation = computed(() => chat.current)
const title = computed(() => chat.threads.find(t => t.id === chat.activeThreadId)?.title)
const messageTextarea = ref<HTMLTextAreaElement | null>(null)
const messagesElement = ref<HTMLDivElement | null>(null)
const displayedMessages = computed(() => conversation.value?.messages ?? [])
const messageInput = computed({
  get: () => conversation.value?.input ?? '',
  set: value => {
    if (conversation.value) conversation.value.input = value
  },
})
const canSend = computed(() => conversation.value?.loaded && !chat.deleting.has(chat.activeThreadId ?? '') && !conversation.value.isLoading &&
  !conversation.value.isGenerating && !!messageInput.value.trim())

// 用户上翻时保留阅读位置，切换会话或主动发送时回到底部。
let follow = true
function trackScroll() {
  const box = messagesElement.value
  if (box) follow = box.scrollHeight - box.clientHeight - box.scrollTop < 64
}
watch(() => chat.activeThreadId, () => { follow = true }, { flush: 'sync' })
watch([() => chat.activeThreadId, displayedMessages, () => displayedMessages.value.length,
  () => displayedMessages.value.at(-1)?.content, () => conversation.value?.isGenerating],
() => {
  const box = messagesElement.value
  if (box && follow) box.scrollTop = box.scrollHeight
}, { flush: 'post' })

function handleSendMessage() {
  if (!canSend.value || !chat.activeThreadId) return
  follow = true
  return chat.send(chat.activeThreadId)
}

function handleInputKeydown(event: KeyboardEvent) {
  if (event.key !== 'Enter' || event.isComposing) return
  // 触屏软键盘保留原生换行，避免误发送。
  if (window.matchMedia?.('(pointer: coarse)').matches) return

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

</script>

<template>
  <main class="ai-planner" :class="{ 'history-open': historyOpen }" @keydown.esc="closeHistory">
    <header class="ai-heading">
      <div class="ai-heading-copy">
        <span class="ai-label">TRAVEL · AI 旅行助手</span>
        <h1>聊聊你的下一段旅程</h1>
        <p>从旅行建议到每日安排，一起完善你的出行计划。</p>
      </div>

      <button ref="historyButton" class="history-toggle btn btn-accent-secondary"
        type="button" aria-controls="chat-history" :aria-expanded="historyOpen"
        @click="historyOpen = !historyOpen">
        {{ historyOpen ? '返回对话' : '历史会话' }}
      </button>
      <nav class="ai-heading-links" aria-label="页面导航">
        <RouterLink to="/">返回首页</RouterLink>
        <RouterLink to="/my-plans">我的旅游计划 →</RouterLink>
      </nav>
    </header>

    <ChatSidebar id="chat-history" @selected="closeHistory" />
    <section class="conversation-panel" aria-label="AI 行程对话">
      <p v-if="chat.threadsError" class="mobile-thread-error error-message" role="alert">
        {{ chat.threadsError }}
      </p>
      <div class="conversation-actions">
        <strong>{{ title || 'AI 旅行助手' }}</strong>
        <template v-if="conversation?.draft && chat.activeThreadId && !chat.deleting.has(chat.activeThreadId)">
          <button v-if="conversation.isGenerating || conversation.isLoading"
            type="button" class="btn draft-link" disabled>草稿更新中…</button>
          <RouterLink v-else class="btn draft-link" :title="conversation.draft.content.planName"
            :to="{ name: 'ai-draft-edit', params: { conversationId: chat.activeThreadId } }">
            查看草稿 →
          </RouterLink>
        </template>
        <button type="button" class="btn btn-accent-secondary" :disabled="chat.creating"
          @click="chat.createThread()">{{ chat.creating ? '创建中…' : '新建对话' }}</button>
      </div>
      <p v-if="conversation?.error" class="error-message" role="alert">
        {{ conversation.error }}
        <button v-if="chat.activeThreadId" type="button" class="btn btn-accent-secondary"
          :disabled="conversation.isLoading || conversation.isGenerating"
          @click="chat.reload(chat.activeThreadId)">重新加载</button>
      </p>

      <div
        ref="messagesElement"
        @scroll="trackScroll"
        class="conversation-messages"
        role="log"
        aria-live="polite"
      >
        <p v-if="conversation?.isLoading" role="status">正在加载会话…</p>
        <div v-else-if="!displayedMessages.length" class="conversation-welcome">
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
          <AiReply v-if="message.role === 'assistant'" :content="message.content" />
          <p v-else style="white-space: pre-wrap; overflow-wrap: anywhere">{{ message.content }}</p>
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
          :disabled="!conversation"
          placeholder="例如：把第一天安排得轻松一点"
          @keydown="handleInputKeydown"
        />

        <div class="form-actions">
          <span class="send-hint">Ctrl + Enter 换行</span>
          <button
            type="submit"
            class="btn btn-accent"
            :disabled="!canSend"
          >
            {{ conversation?.isGenerating ? '正在处理……' : '发送' }}
          </button>
        </div>
      </form>

      <p v-if="conversation?.isGenerating" class="processing-status" role="status">
        <span class="processing-dot" aria-hidden="true"></span>
        <span>正在整理你的旅行需求…</span>
      </p>
    </section>

  </main>
</template>

<style scoped>
.ai-planner {
  box-sizing: border-box;
  display: grid;
  grid-template-columns: 15rem minmax(0, 1fr);
  grid-template-rows: auto minmax(30rem, 1fr);
  column-gap: var(--space-4);
  height: 100dvh;
  max-width: 1260px;
  margin: 0 auto;
  padding: 2rem 1.25rem;
}

.ai-heading { grid-column: 1 / -1; }
.conversation-actions strong {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.conversation-actions .draft-link {
  color: white;
  background: var(--color-ai);
  border: 1px solid var(--color-ai);
  text-decoration: none;
}
.draft-link:hover { filter: brightness(.94); }

.history-toggle, .mobile-thread-error { display: none; }

.conversation-panel {
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
  gap: 1rem;
  padding: 1.25rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  box-shadow: 0 5px 18px rgb(27 43 61 / 6%);
  border-radius: 0.75rem;
}

.conversation-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--color-ai-border);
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
  border-left: 3px solid var(--color-ai-border);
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
  height: clamp(4rem, 10dvh, 6rem);
  padding: var(--space-2);
  border: 1px solid var(--color-border-strong);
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
/* 小屏共用同一块空间，隐藏聊天区时保留滚动位置和后台连接。 */
@media (max-width: 760px) {
  .ai-planner {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: auto minmax(0, 1fr);
    padding: .5rem .625rem max(.5rem, env(safe-area-inset-bottom));
  }
  .ai-heading { margin-bottom: .5rem; gap: .375rem; }
  .ai-heading-copy { display: none; }
  .mobile-thread-error { display: block; }
  .ai-heading-links { gap: .5rem; }
  .ai-heading-links a { font-size: .8125rem; }
  .history-toggle { display: inline-flex; min-height: 2.75rem; padding: .5rem .625rem; font-size: .875rem; }
  .ai-planner > .chat-sidebar, .conversation-panel { grid-area: 2 / 1; }
  .ai-planner:not(.history-open) > .chat-sidebar,
  .history-open .conversation-panel { visibility: hidden; }
  .conversation-panel { padding: .625rem; gap: .5rem; overflow-y: auto; }
  .conversation-actions { gap: .375rem; padding-bottom: .5rem; }
  .conversation-actions .btn { min-height: 2.5rem; padding: .375rem .5rem; font-size: .8125rem; }
  .conversation-messages { min-height: 6rem; gap: .625rem; }
  .conversation-message { max-width: 96%; padding: .625rem .75rem; }
  .conversation-welcome { padding: .75rem .25rem; }
  .conversation-panel form { gap: .375rem; padding: .5rem; }
  .conversation-panel textarea { height: clamp(3.5rem, 10dvh, 5rem); font-size: 16px; }
  .conversation-panel .form-actions > button { min-height: 2.75rem; padding: .375rem 1rem; }
}
@media (pointer: coarse) {
  .conversation-panel .send-hint { display: none; }
}
</style>
