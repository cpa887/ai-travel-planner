<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'

import { confirmAction } from '../utils/confirm'
import { useChatStore } from '../stores/chat'

const chat = useChatStore()
const emit = defineEmits<{ selected: [] }>()

function selectThread(id: string) {
  void chat.selectThread(id)
  emit('selected')
}
onMounted(() => chat.loadThreads())

const vSelectTitle = { mounted: (input: HTMLInputElement) => input.select() }
const editingId = ref('')
const title = ref('')
const saving = ref(false)
const error = ref('')

function edit(id = '', name = '') {
  if (saving.value) return
  editingId.value = id
  title.value = name
  error.value = ''
}

watch(() => chat.threads, threads => {
  if (!threads.some(thread => thread.id === editingId.value)) edit()
})

async function confirmDelete(id: string, name: string) {
  if (chat.sessions.get(id)?.isGenerating || chat.deleting.has(id)) return
  const confirmed = await confirmAction(
    '确定删除“' + name + '”吗？聊天记录和草稿将一并删除，已保存的旅游计划不受影响。',
    { title: '删除会话', confirmText: '删除', danger: true },
  )
  if (confirmed) await chat.removeThread(id)
}

async function saveTitle() {
  if (saving.value) return
  if (!title.value.trim()) {
    error.value = '请输入会话名称'
    return
  }
  saving.value = true
  error.value = ''
  try {
    if (await chat.renameThread(editingId.value, title.value)) editingId.value = ''
  } catch {
    error.value = '重命名失败，请重试'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <nav class="chat-sidebar" aria-label="历史会话">
    <header>
      <h2>历史会话</h2>
      <button type="button" :disabled="chat.loadingThreads" @click="chat.loadThreads()">
        {{ chat.loadingThreads ? '加载中…' : chat.threadsError ? '重试' : '刷新' }}
      </button>
    </header>
    <p v-if="chat.threadsError" role="alert">{{ chat.threadsError }}</p>
    <p v-else-if="!chat.loadingThreads && !chat.threads.length">暂无历史会话</p>
    <ul :aria-busy="chat.loadingThreads">
      <li v-for="thread in chat.threads" :key="thread.id">
        <form v-if="editingId === thread.id" @submit.prevent="saveTitle" @keydown.esc="edit()">
          <input v-model="title" aria-label="会话名称" maxlength="200" :disabled="saving"
            v-select-title />
          <p v-if="error" role="alert">{{ error }}</p>
          <button type="button" :disabled="saving" @click="edit()">取消</button>
          <button type="submit" :disabled="saving">{{ saving ? '保存中…' : '保存' }}</button>
        </form>
        <div v-else class="thread-row">
          <button
            type="button"
            :aria-current="chat.activeThreadId === thread.id ? 'true' : undefined"
            :title="thread.title"
            @click="selectThread(thread.id)"
          >
            <span>{{ thread.title }}</span>
            <small v-if="chat.sessions.get(thread.id)?.isGenerating">生成中</small>
            <small v-else-if="chat.sessions.get(thread.id)?.input.trim()">待发送</small>
          </button>
          <button type="button" class="rename" :aria-label="'重命名 ' + thread.title"
            title="重命名" :disabled="saving || chat.deleting.has(thread.id)" @click="edit(thread.id, thread.title)">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
              stroke-width="1.8" stroke-linejoin="round" aria-hidden="true">
              <path d="M4 16 17 3l4 4-13 13-5 1zM14 6l4 4" />
            </svg>
          </button>
          <button type="button" class="remove" :aria-label="'删除会话 ' + thread.title"
            :title="chat.sessions.get(thread.id)?.isGenerating ? '生成中，暂时不能删除' : '删除会话'"
            :disabled="chat.deleting.has(thread.id) || chat.sessions.get(thread.id)?.isGenerating"
            @click="confirmDelete(thread.id, thread.title)">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
              stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7m4-7v7" />
            </svg>
          </button>
        </div>
      </li>
    </ul>
  </nav>
</template>

<style scoped>
.chat-sidebar {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  padding: var(--space-3);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  box-shadow: 0 5px 18px rgb(27 43 61 / 6%);
  border-radius: var(--radius-card);
}

header { padding-bottom: var(--space-2); border-bottom: 1px solid var(--color-ai-border); }
header, button {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}

h2 { margin: 0; font-size: 1rem; }
p { color: var(--color-text-muted); font-size: .875rem; }
ul { margin: var(--space-3) 0 0; padding: 0; list-style: none; overflow-y: auto; }
li + li { margin-top: .25rem; }

button {
  background: transparent;
  color: inherit;
  font: inherit;
  border: 0;
  border-radius: var(--radius-control);
  padding: .65rem;
  cursor: pointer;
}

.thread-row { display: flex; align-items: center; }
.thread-row > button:first-child { flex: 1; min-width: 0; }
.rename, .remove { color: var(--color-text-muted); padding: .45rem; }
.remove:hover:not(:disabled) { color: var(--color-danger, #bd3636); background: #fff1f1; }
.remove:disabled { opacity: .4; cursor: not-allowed; }
.rename:hover, form button[type="submit"] { color: var(--color-ai); }
form { display: flex; flex-wrap: wrap; justify-content: flex-end; }
form input {
  box-sizing: border-box;
  width: 100%;
  padding: .6rem;
  font: inherit;
  border: 1px solid var(--color-ai);
  border-radius: var(--radius-control);
}
form p { width: 100%; margin: .25rem 0; }
form button { font-size: .875rem; }
button:hover { background: var(--color-surface-soft); }
button[aria-current] { box-shadow: inset 3px 0 var(--color-ai); font-weight: 600; color: var(--color-ai); background: var(--color-ai-soft); }
button:disabled { cursor: wait; }
header button, small { color: var(--color-ai); font-size: .8125rem; flex: none; }
span { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }

@media (max-width: 760px) {
  .thread-row button { min-height: 2.75rem; }
  .rename, .remove { min-width: 2.75rem; justify-content: center; }
  form input { font-size: 16px; }
}
</style>
