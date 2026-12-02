import test, { before, after, beforeEach, afterEach } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { createRenderer, reactive, nextTick, ssrContextKey } from 'vue'
import { createRouter, createMemoryHistory } from 'vue-router'

// 加载真实页面 setup、watch 和生命周期；仅替换网络与认证依赖。
// 不模拟浏览器绘制，视觉效果仍需用户联调确认。
let vite, component, app, state, fixture, timers, timerId
let windowDescriptor, storageDescriptor
const renderer = createRenderer({
  createElement: () => ({}), createText: () => ({}), createComment: () => ({}),
  insert() {}, remove() {}, setText() {}, setElementText() {}, patchProp() {},
  parentNode: () => null, nextSibling: () => null,
})

before(async () => {
  vite = await createServer({
    // 与开发服务器及其他测试进程隔离，避免覆盖浏览器正在加载的依赖。
    cacheDir: 'node_modules/.vite-test-planner-display',
    server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom',
    plugins: [{
      name: 'test-ai-page-dependencies', enforce: 'pre',
      load(id) {
        const path = id.replaceAll('\\', '/').split('?')[0]
        if (path.endsWith('/src/stores/auth.ts')) {
          return 'export const useAuthStore = () => globalThis.__aiPageTest.auth'
        }
        if (path.endsWith('/src/api/aiConversations.ts')) {
          return `
            export const getAiConversation = (...args) => globalThis.__aiPageTest.get(...args);
            export const createAiConversation = () => { throw new Error('unexpected create') };
            export const deleteAiConversation = () => { throw new Error('unexpected delete') };
          `
        }
        if (path.endsWith('/src/api/aiConversationStream.ts')) {
          return `
            export class AiStreamError extends Error {}
            export const parseAiConversationStreamEvent = event => event;
            export const streamAiConversationMessage = (...args) => globalThis.__aiPageTest.stream(...args);
          `
        }
      },
    }],
  })
  component = (await vite.ssrLoadModule('/src/views/AiPlannerView.vue')).default
  // 本测试只验证真实页面逻辑，使用空渲染函数避免引入 DOM 库。
  component.render = () => null
})
after(async () => { await vite?.close() })

const flush = async () => { for (let i = 0; i < 12; i++) await Promise.resolve(); await nextTick() }
const tick = async () => {
  for (const [id, callback] of [...timers]) { timers.delete(id); callback() }
  await flush()
}

beforeEach(async () => {
  timers = new Map(); timerId = 0
  windowDescriptor = Object.getOwnPropertyDescriptor(globalThis, 'window')
  storageDescriptor = Object.getOwnPropertyDescriptor(globalThis, 'localStorage')
  Object.defineProperty(globalThis, 'window', { configurable: true, value: {
    setTimeout(callback, delay) { assert.equal(delay, 30); const id = ++timerId; timers.set(id, callback); return id },
    clearTimeout(id) { timers.delete(id) },
  } })
  Object.defineProperty(globalThis, 'localStorage', { configurable: true, value: { getItem: () => null } })
  fixture = {
    auth: reactive({ token: 'test-token', user: { id: 7, role: 'USER' } }),
    gets: 0, sends: 0, signal: null,
    result: { conversationId: 'c', messages: [{ role: 'assistant', content: '最终回复' }], draft: { planName: '新草稿' } },
    get: async () => { fixture.gets++; return { data: fixture.result } },
    stream: async (_id, _content, _token, signal, onEvent) => {
      fixture.sends++; fixture.signal = signal
      onEvent({ type: 'delta', message: '1234567😀ABCDEFGH' })
      onEvent({ type: 'delta', message: '尾段' })
      onEvent({ type: 'complete', updatedAt: 'version', hasDraft: true })
    },
  }
  globalThis.__aiPageTest = fixture
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/ai-planner', component }] })
  await router.push('/ai-planner'); await router.isReady()
  app = renderer.createApp(component)
  // Vite 的 SSR 加载结果会登记组件模块，需要提供对应上下文。
  app.provide(ssrContextKey, {})
  app.use(router)
  const instance = app.mount({})
  state = instance.$.setupState
  await flush()
  state.conversation = { conversationId: 'c', messages: [], draft: { planName: '旧草稿' } }
  state.messageInput = '用户请求'
})

afterEach(() => {
  app?.unmount(); app = null
  delete globalThis.__aiPageTest
  if (windowDescriptor) Object.defineProperty(globalThis, 'window', windowDescriptor)
  else delete globalThis.window
  if (storageDescriptor) Object.defineProperty(globalThis, 'localStorage', storageDescriptor)
  else delete globalThis.localStorage
})

test('合并到达的 delta 分次显示，队列结束后才读取最新状态', async () => {
  const pending = state.handleSendMessage()
  assert.equal(state.pendingUserMessage, '用户请求')
  await flush()
  assert.equal(state.streamingReply, '1234567😀')
  assert.equal(fixture.gets, 0)
  assert.equal(state.sendingMessage, true)
  await state.handleSendMessage()
  assert.equal(fixture.sends, 1)
  await tick()
  assert.equal(state.streamingReply, '1234567😀ABCDEFGH')
  assert.equal(fixture.gets, 0)
  await tick()
  assert.equal(state.streamingReply, '1234567😀ABCDEFGH尾段')
  assert.equal(fixture.gets, 0)
  await tick(); await pending
  assert.equal(fixture.gets, 1)
  assert.equal(state.streamingReply, '')
  assert.equal(state.pendingUserMessage, '')
  assert.equal(state.messageInput, '')
  assert.equal(state.conversation.draft.planName, '新草稿')
  assert.equal(state.sendingMessage, false)
  assert.equal(timers.size, 0)
})

test('离开页面取消展示，不再同步或追加回复', async () => {
  const pending = state.handleSendMessage(); await flush()
  const displayed = state.streamingReply
  app.unmount(); app = null
  await pending; await flush()
  assert.equal(fixture.signal.aborted, true)
  assert.equal(state.streamingReply, displayed)
  assert.equal(fixture.gets, 0)
  assert.equal(timers.size, 0)
})

test('切换账号取消展示并清理旧账号页面内容', async () => {
  const pending = state.handleSendMessage(); await flush()
  fixture.auth.token = 'new-token'
  await pending; await flush()
  assert.equal(fixture.signal.aborted, true)
  assert.equal(state.conversation, null)
  assert.equal(state.streamingReply, '')
  assert.equal(state.messageInput, '')
  assert.equal(fixture.gets, 0)
  assert.equal(timers.size, 0)
})

test('收到 error 后停止已有队列，保留输入和旧草稿', async () => {
  fixture.stream = async (_id, _content, _token, signal, onEvent) => {
    fixture.signal = signal
    onEvent({ type: 'delta', message: '1234567890123456' })
    await flush()
    onEvent({ type: 'error', message: '模拟失败' })
  }
  await state.handleSendMessage(); await flush()
  assert.equal(state.streamingReply, '')
  assert.equal(state.messageInput, '用户请求')
  assert.equal(state.conversation.draft.planName, '旧草稿')
  assert.equal(state.needsConversationReload, true)
  assert.equal(fixture.gets, 0)
  assert.equal(timers.size, 0)
})
