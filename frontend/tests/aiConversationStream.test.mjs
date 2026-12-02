import test, { before, after, beforeEach, afterEach } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'

// Vite 只负责加载实际 TypeScript 和 import.meta.env，不启动监听端口。
let vite
let streamMessage
let AiStreamError
let parseEvent
let http
let originalFetch
let timer
let clearCount
let storage
let windowDescriptor
let storageDescriptor

before(async () => {
  vite = await createServer({
    // 测试使用独立缓存，不能重建正在运行的开发服务器依赖缓存。
    cacheDir: 'node_modules/.vite-test-stream',
    server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom',
  })
  const module = await vite.ssrLoadModule('/src/api/aiConversationStream.ts')
  streamMessage = module.streamAiConversationMessage
  AiStreamError = module.AiStreamError
  parseEvent = module.parseAiConversationStreamEvent
  http = await vite.ssrLoadModule('/src/api/http.ts')
})
after(async () => { await vite?.close() })

beforeEach(() => {
  originalFetch = globalThis.fetch
  windowDescriptor = Object.getOwnPropertyDescriptor(globalThis, 'window')
  storageDescriptor = Object.getOwnPropertyDescriptor(globalThis, 'localStorage')
  storage = new Map([['travel_token', 'test-token'], ['travel_user', '{}']])
  clearCount = 0
  Object.defineProperty(globalThis, 'window', { configurable: true, value: {
    setTimeout(callback, delay) { assert.equal(delay, 210_000); timer = callback; return 123 },
    clearTimeout(id) { assert.equal(id, 123); clearCount++ },
  } })
  Object.defineProperty(globalThis, 'localStorage', { configurable: true, value: {
    getItem: key => storage.get(key) ?? null,
    removeItem: key => storage.delete(key),
  } })
  http.setUnauthorizedHandler(() => { storage.clear() })
})
afterEach(() => {
  globalThis.fetch = originalFetch
  if (windowDescriptor) Object.defineProperty(globalThis, 'window', windowDescriptor)
  else delete globalThis.window
  if (storageDescriptor) Object.defineProperty(globalThis, 'localStorage', storageDescriptor)
  else delete globalThis.localStorage
})

function run(onEvent = () => {}, controller = new AbortController()) {
  return streamMessage('conversation', '北京😀', 'test-token', controller.signal, onEvent)
}

test('POST 携带 JWT，逐字节 UTF-8 解码并释放 reader', async () => {
  const wire = 'event: delta\ndata: {"message":"你好😀"}\n\nevent: complete\ndata: {}\n\n'
  const bytes = new TextEncoder().encode(wire)
  let calls = 0
  const body = new ReadableStream({ start(controller) {
    for (const byte of bytes) controller.enqueue(new Uint8Array([byte]))
    controller.close()
  } })
  globalThis.fetch = async (url, options) => {
    calls++
    assert.ok(url.endsWith('/api/ai/conversations/conversation/messages/stream'))
    assert.equal(options.method, 'POST')
    assert.equal(options.headers.Authorization, 'Bearer test-token')
    assert.equal(options.headers.Accept, 'text/event-stream, application/json')
    assert.deepEqual(JSON.parse(options.body), { content: '北京😀' })
    assert.ok(options.signal instanceof AbortSignal)
    return new Response(body, { headers: { 'Content-Type': 'text/event-stream; charset=UTF-8' } })
  }
  const events = []
  await run(event => events.push(event))
  assert.deepEqual(events, [
    { event: 'delta', data: '{"message":"你好😀"}' }, { event: 'complete', data: '{}' },
  ])
  assert.equal(calls, 1)
  assert.equal(body.locked, false)
  assert.equal(clearCount, 1)
})

test('当前 Token 的 401 触发退出，不展示服务器原文', async () => {
  globalThis.fetch = async () => new Response('PRIVATE_DETAIL', { status: 401 })
  await assert.rejects(run(), error => error instanceof AiStreamError && error.message === '登录已失效，请重新登录')
  assert.equal(storage.size, 0)
})

test('旧 Token 的 401 不清除新登录', async () => {
  storage.set('travel_token', 'new-token')
  globalThis.fetch = async () => new Response('', { status: 401 })
  await assert.rejects(run(), /登录已失效/)
  assert.equal(storage.get('travel_token'), 'new-token')
})

test('非成功响应使用安全提示，并取消未消费的响应体', async () => {
  let cancelled = false
  const body = new ReadableStream({ cancel() { cancelled = true } })
  globalThis.fetch = async () => new Response(body, { status: 503 })
  await assert.rejects(run(), /请先重新读取对话确认状态/)
  assert.equal(cancelled, true)
  assert.equal(clearCount, 1)
})

test('拒绝非 SSE 响应并取消响应体', async () => {
  let cancelled = false
  globalThis.fetch = async () => new Response(new ReadableStream({ cancel() { cancelled = true } }), {
    headers: { 'Content-Type': 'text/html' },
  })
  await assert.rejects(run(), /响应格式不正确/)
  assert.equal(cancelled, true)
})

test('网络失败不自动重发', async () => {
  let calls = 0
  globalThis.fetch = async () => { calls++; throw new TypeError('PRIVATE_NETWORK_DETAIL') }
  await assert.rejects(run(), error => error instanceof AiStreamError && !error.message.includes('PRIVATE'))
  assert.equal(calls, 1)
})

test('开始前主动取消，不发送请求', async () => {
  const controller = new AbortController()
  controller.abort()
  globalThis.fetch = async () => { assert.fail('不应发送请求') }
  await assert.rejects(run(() => {}, controller), error => error === controller.signal.reason)
  assert.equal(clearCount, 1)
})

test('读取期间主动取消，释放 reader 并保留取消原因', async () => {
  const controller = new AbortController()
  let started
  const reading = new Promise(resolve => { started = resolve })
  let body
  globalThis.fetch = async (_url, options) => {
    body = new ReadableStream({ start(stream) {
      // 模拟 fetch 在信号取消后中断响应体读取。
      options.signal.addEventListener('abort', () => stream.error(options.signal.reason), { once: true })
      started()
    } })
    return new Response(body, { headers: { 'Content-Type': 'text/event-stream' } })
  }
  const pending = run(() => {}, controller)
  await reading
  controller.abort()
  await assert.rejects(pending, error => error === controller.signal.reason)
  assert.equal(body.locked, false)
})

test('总时限触发后取消 fetch，并返回安全超时提示', async () => {
  globalThis.fetch = (_url, options) => new Promise((_resolve, reject) => {
    options.signal.addEventListener('abort', () => reject(options.signal.reason), { once: true })
  })
  const pending = run()
  timer()
  await assert.rejects(pending, /等待响应超时/)
  assert.equal(clearCount, 1)
})

test('流中途报错，不生成额外成功事件且不重试', async () => {
  let pulls = 0
  const body = new ReadableStream({ pull(controller) {
    if (pulls++ === 0) controller.enqueue(new TextEncoder().encode('event: progress\ndata: {}\n\n'))
    else controller.error(new Error('PRIVATE_READ_DETAIL'))
  } })
  globalThis.fetch = async () => new Response(body, { headers: { 'Content-Type': 'text/event-stream' } })
  const events = []
  await assert.rejects(run(event => events.push(event)), /连接中断或响应异常/)
  assert.ok(events.every(event => event.event !== 'complete'))
  assert.equal(body.locked, false)
})

test('事件处理失败会取消响应体并保留安全业务错误', async () => {
  let cancelled = false
  const body = new ReadableStream({
    start(controller) { controller.enqueue(new TextEncoder().encode('event: error\ndata: {}\n\n')) },
    cancel() { cancelled = true },
  })
  globalThis.fetch = async () => new Response(body, { headers: { 'Content-Type': 'text/event-stream' } })
  await assert.rejects(run(() => { throw new AiStreamError('安全业务提示') }), /安全业务提示/)
  assert.equal(cancelled, true)
  assert.equal(body.locked, false)
})

test('六种事件按契约解析，回复空白和版本精度不变', () => {
  const parse = (event, data) => parseEvent({ event, data: JSON.stringify({ conversationId: 'c', ...data }) }, 'c')
  for (const type of ['start', 'heartbeat']) assert.deepEqual(parse(type, {}), { type })
  for (const type of ['progress', 'delta']) {
    assert.deepEqual(parse(type, { message: ' 你好\n', privateField: '不透传' }), { type, message: ' 你好\n' })
  }
  const updatedAt = '2026-10-22T01:02:03.123456789Z'
  for (const hasDraft of [true, false]) {
    assert.deepEqual(parse('complete', { updatedAt, hasDraft }), { type: 'complete', updatedAt, hasDraft })
  }
  assert.deepEqual(parse('error', { code: 'AI_409', message: '重新读取' }), {
    type: 'error', code: 'AI_409', message: '重新读取',
  })
})

test('非法 JSON、非对象和错误对话 ID 均拒绝且不泄漏原文', () => {
  for (const data of ['PRIVATE_DETAIL', 'null', '[]', '1', '{}', '{"conversationId":"other"}']) {
    assert.throws(() => parseEvent({ event: 'start', data }, 'c'), error =>
      error instanceof AiStreamError && !error.message.includes('PRIVATE_DETAIL'))
  }
})

test('complete 缺少有效版本或布尔草稿状态不能当成成功', () => {
  for (const fields of [
    {}, { updatedAt: '', hasDraft: false }, { updatedAt: ' ', hasDraft: false },
    { updatedAt: 123, hasDraft: false }, { updatedAt: 'version' },
    { updatedAt: 'version', hasDraft: 'false' },
  ]) {
    assert.throws(() => parseEvent({ event: 'complete', data: JSON.stringify({ conversationId: 'c', ...fields }) }, 'c'), AiStreamError)
  }
})

test('正文和错误码缺失或类型不正确时拒绝', () => {
  for (const event of ['progress', 'delta', 'error']) {
    for (const message of [undefined, null, 123, {}]) {
      assert.throws(() => parseEvent({ event, data: JSON.stringify({ conversationId: 'c', message }) }, 'c'), AiStreamError)
    }
  }
  for (const fields of [{ message: '错误' }, { message: ' ', code: 'AI_500' }, { message: '错误', code: ' ' }]) {
    assert.throws(() => parseEvent({ event: 'error', data: JSON.stringify({ conversationId: 'c', ...fields }) }, 'c'), AiStreamError)
  }
})

test('未知事件不默认为成功', () => {
  assert.throws(() => parseEvent({ event: 'unknown', data: '{"conversationId":"c"}' }, 'c'), AiStreamError)
})
