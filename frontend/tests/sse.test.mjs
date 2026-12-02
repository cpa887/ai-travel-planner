import test from 'node:test'
import assert from 'node:assert/strict'
import { createSseParser } from '../src/utils/sse.ts'

// 使用 Node 内置测试工具，不安装额外框架、不请求后端或模型。
function parse(chunks) {
  const events = []
  const push = createSseParser(event => events.push(event))
  for (const chunk of chunks) push(chunk)
  return events
}

test('一个完整网络块可以包含多个事件', () => {
  assert.deepEqual(parse(['event: progress\ndata: 阶段\n\nevent: delta\ndata: 你好\n\n']), [
    { event: 'progress', data: '阶段' },
    { event: 'delta', data: '你好' },
  ])
})

test('任意两个文本块的拆分位置均不改变事件', () => {
  const wire = 'event: delta\r\ndata: {"message":"你好😀"}\r\n\r\nevent: complete\r\ndata: {}\r\n\r\n'
  const expected = [
    { event: 'delta', data: '{"message":"你好😀"}' },
    { event: 'complete', data: '{}' },
  ]
  // 包括字段名、JSON、代理对及 CRLF 中间的拆分位置。
  for (let index = 0; index <= wire.length; index++) {
    assert.deepEqual(parse([wire.slice(0, index), wire.slice(index)]), expected)
  }
  assert.deepEqual(parse(wire.split('')), expected)
})

test('UTF-8 每个字节单独到达时，流式解码后中文和 emoji 保持完整', () => {
  const decoder = new TextDecoder()
  const bytes = new TextEncoder().encode('event: delta\ndata: 你好😀\n\n')
  const chunks = Array.from(bytes, byte => decoder.decode(new Uint8Array([byte]), { stream: true }))
  chunks.push(decoder.decode())
  assert.deepEqual(parse(chunks), [{ event: 'delta', data: '你好😀' }])
})

test('支持 LF、CRLF 和单独 CR，并可跨块拆分', () => {
  for (const ending of ['\n', '\r\n', '\r']) {
    const wire = `event: delta${ending}data: hello${ending}${ending}`
    assert.deepEqual(parse(wire.split('')), [{ event: 'delta', data: 'hello' }])
  }
})

test('多行 data 合并，冒号后只移除一个空格', () => {
  assert.deepEqual(parse(['data:  第一行  \ndata:第二行:保留冒号\ndata:\n\n']), [
    { event: 'message', data: ' 第一行  \n第二行:保留冒号\n' },
  ])
})

test('注释和未知字段不产生事件，事件名称不会泄漏到下一事件', () => {
  assert.deepEqual(parse([':心跳注释\nid: 1\nretry: 1000\n\nevent: delta\n\ndata: 内容\n\n']), [
    { event: 'message', data: '内容' },
  ])
})

test('没有结束空行的残缺事件不会被提交', () => {
  assert.deepEqual(parse(['event: complete\ndata: {}\n']), [])
  assert.deepEqual(parse(['event: delta\ndata: 成功\n\nevent: complete\ndata: {']), [
    { event: 'delta', data: '成功' },
  ])
})

test('没有冒号的 data 表示空数据，重复 event 使用最后一个值', () => {
  assert.deepEqual(parse(['event: start\nevent: delta\ndata\n\n']), [
    { event: 'delta', data: '' },
  ])
})

test('未结束事件超过限制会拒绝，每个完整事件重新计数', () => {
  const push = createSseParser(() => {})
  assert.throws(() => push('data: ' + 'x'.repeat(256 * 1024)), /流式事件过大/)
  const wire = 'data: ' + 'x'.repeat(150_000) + '\n\n'
  assert.equal(parse([wire, wire]).length, 2)
})
