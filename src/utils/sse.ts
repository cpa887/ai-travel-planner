/** 一个完整的 SSE 事件，data 暂时保留原始文本。 */
export interface SseEvent {
  event: string
  data: string
}

/**
 * 创建有状态的 SSE 解析器，每次请求单独创建。
 * 返回的函数接收逐次解码后的文本块。
 */
export function createSseParser(
  onEvent: (event: SseEvent) => void,
): (chunk: string) => void {
  let line = ''
  let eventName = ''
  let dataLines: string[] = []

  // CRLF 可能跨两个网络块，记住是否需要跳过紧随 CR 的 LF。
  let skipNextLf = false

  // 限制一个未结束事件的大小，避免异常响应无限占用内存。
  let eventSize = 0
  const maxEventSize = 256 * 1024

  function consumeLine() {
    const currentLine = line
    line = ''

    if (currentLine === '') {
      // 先重置，再通知调用方，避免遗留上一事件的数据。
      const event = {
        event: eventName || 'message',
        data: dataLines.join('\n'),
      }
      const hasData = dataLines.length > 0

      eventName = ''
      dataLines = []
      eventSize = 0

      if (hasData) onEvent(event)
      return
    }

    // 冒号开头是注释，不作为业务事件内容。
    if (currentLine.startsWith(':')) return

    const colon = currentLine.indexOf(':')
    const field = colon === -1
      ? currentLine
      : currentLine.slice(0, colon)

    let value = colon === -1
      ? ''
      : currentLine.slice(colon + 1)

    // SSE 只去掉冒号后最多一个空格，不使用 trim()。
    if (value.startsWith(' ')) value = value.slice(1)

    if (field === 'event') {
      eventName = value
    } else if (field === 'data') {
      dataLines.push(value)
    }

    // 当前 POST 流不自动重连，不处理 id、retry 等字段。
  }

  return (chunk: string) => {
    for (const character of chunk) {
      if (skipNextLf) {
        skipNextLf = false
        if (character === '\n') continue
      }

      eventSize += character.length
      if (eventSize > maxEventSize) {
        throw new Error('流式事件过大，请重新读取对话确认状态')
      }

      if (character === '\r') {
        skipNextLf = true
        consumeLine()
      } else if (character === '\n') {
        consumeLine()
      } else {
        // 未结束的行保留到下一个网络块继续拼接。
        line += character
      }
    }
  }
}
