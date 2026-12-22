type MarkdownBlock =
  | { type: 'heading'; level: 1 | 2 | 3 | 4 | 5 | 6; text: string }
  | { type: 'paragraph'; text: string }
  | { type: 'quote'; text: string }
  | { type: 'list'; ordered: boolean; items: string[] }
  | { type: 'code'; text: string }
  | { type: 'table'; headers: string[]; rows: string[][] }

// 流式回复每次按当前完整文本解析，未收齐的表格先作为普通文本展示。
export function parseBlocks(markdown: string): MarkdownBlock[] {
  const lines = markdown.replace(/\r\n/g, '\n').split('\n')
  const blocks: MarkdownBlock[] = []
  let paragraph: string[] = []
  let list: { ordered: boolean; items: string[] } | null = null
  let code: string[] | null = null

  function flushParagraph() {
    if (paragraph.length === 0) return
    blocks.push({ type: 'paragraph', text: paragraph.join('\n') })
    paragraph = []
  }

  function flushList() {
    if (!list) return
    blocks.push({ type: 'list', ordered: list.ordered, items: list.items })
    list = null
  }

  for (let index = 0; index < lines.length; index += 1) {
    const line = lines[index] ?? ''
    if (line.trim().startsWith('```')) {
      flushParagraph()
      flushList()
      if (code) {
        blocks.push({ type: 'code', text: code.join('\n') })
        code = null
      } else {
        code = []
      }
      continue
    }
    if (code) {
      code.push(line)
      continue
    }

    if (!line.trim()) {
      flushParagraph()
      flushList()
      continue
    }

    const table = parseTable(lines, index)
    if (table) {
      flushParagraph()
      flushList()
      blocks.push({ type: 'table', headers: table.headers, rows: table.rows })
      index = table.nextIndex - 1
      continue
    }

    const heading = /^(#{1,6})\s+(.+)$/.exec(line)
    if (heading) {
      flushParagraph()
      flushList()
      blocks.push({
        type: 'heading',
        level: heading[1]!.length as 1 | 2 | 3 | 4 | 5 | 6,
        text: heading[2]!,
      })
      continue
    }

    const unordered = /^\s*[-*+]\s+(.+)$/.exec(line)
    const ordered = /^\s*\d+[.)]\s+(.+)$/.exec(line)
    if (unordered || ordered) {
      flushParagraph()
      const isOrdered = Boolean(ordered)
      if (!list || list.ordered !== isOrdered) {
        flushList()
        list = { ordered: isOrdered, items: [] }
      }
      list.items.push((unordered ?? ordered)?.[1] ?? '')
      continue
    }

    const quote = /^\s*>\s?(.+)$/.exec(line)
    if (quote) {
      flushParagraph()
      flushList()
      blocks.push({ type: 'quote', text: quote[1]! })
      continue
    }

    flushList()
    paragraph.push(line)
  }

  if (code) blocks.push({ type: 'code', text: code.join('\n') })
  flushParagraph()
  flushList()
  return blocks
}

function parseTable(lines: string[], startIndex: number) {
  const header = splitTableRow(lines[startIndex] ?? '')
  const separator = splitTableRow(lines[startIndex + 1] ?? '')
  if (!header || !separator || header.length === 0 || separator.length !== header.length) {
    return null
  }
  if (!separator.every((cell) => /^:?-{3,}:?$/.test(cell.trim()))) {
    return null
  }

  const rows: string[][] = []
  let nextIndex = startIndex + 2
  while (nextIndex < lines.length) {
    const row = splitTableRow(lines[nextIndex] ?? '')
    if (!row || row.length > header.length) break
    rows.push(row)
    nextIndex += 1
  }
  return { headers: header, rows, nextIndex }
}

function splitTableRow(line: string): string[] | null {
  const trimmed = line.trim()
  if (!trimmed.includes('|')) return null
  return trimmed
    .replace(/^\|/, '')
    .replace(/\|$/, '')
    .split('|')
    .map((cell) => cell.trim())
}
