<script setup lang="ts">
import { computed, h, type VNodeChild } from 'vue'

import { parseBlocks } from '../utils/markdown'

const props = defineProps<{ content: string }>()
const blocks = computed(() => parseBlocks(props.content))

// 只生成固定的标签，模型返回的 HTML 和未闭合的标记按文本显示。
function Inline({ text }: { text: string }) {
  const nodes: VNodeChild[] = []
  const pattern = /\*\*([^*]+)\*\*|`([^`]+)`|\[([^\]\n]+)\]\((https?:\/\/[^\s)]+)\)/gi
  let start = 0
  for (const match of text.matchAll(pattern)) {
    const [token, bold, code, label, href] = match
    nodes.push(text.slice(start, match.index))
    if (bold) nodes.push(h('strong', bold))
    else if (code) nodes.push(h('code', code))
    else nodes.push(h('a', { href, target: '_blank', rel: 'noopener noreferrer' }, label))
    start = match.index! + token.length
  }
  nodes.push(text.slice(start))
  return nodes
}
</script>

<template>
  <div class="ai-reply">
    <template v-for="(block, index) in blocks" :key="index">
      <component v-if="block.type === 'heading'" :is="'h' + Math.min(block.level + 2, 6)">
        <Inline :text="block.text" />
      </component>
      <component v-else-if="block.type === 'list'" :is="block.ordered ? 'ol' : 'ul'">
        <li v-for="(item, i) in block.items" :key="i"><Inline :text="item" /></li>
      </component>
      <div v-else-if="block.type === 'table'" class="reply-table" tabindex="0">
        <table>
          <thead>
            <tr>
              <th v-for="(header, i) in block.headers" :key="i" scope="col"><Inline :text="header" /></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(row, r) in block.rows" :key="r">
              <td v-for="(_, i) in block.headers" :key="i"><Inline :text="row[i] ?? ''" /></td>
            </tr>
          </tbody>
        </table>
      </div>
      <pre v-else-if="block.type === 'code'"><code>{{ block.text }}</code></pre>
      <blockquote v-else-if="block.type === 'quote'"><Inline :text="block.text" /></blockquote>
      <p v-else><Inline :text="block.text" /></p>
    </template>
  </div>
</template>

<style scoped>
.ai-reply { min-width: 0; white-space: pre-wrap; }
.ai-reply > * { margin: 0; }
.ai-reply > * + * { margin-top: .55rem; }
h3, h4, h5, h6 { font-size: 1.05em; color: var(--color-ai); }
ul, ol { padding-left: 1.5em; }
li + li { margin-top: .25rem; }
blockquote { border-left: 3px solid var(--color-ai-border); padding-left: .75rem; }
pre { overflow-x: auto; padding: .75rem; background: var(--color-ai-soft); border-radius: var(--radius-control); }
a { color: var(--color-ai); text-decoration: underline; }
code { background: var(--color-ai-soft); padding: .1em .3em; }
.reply-table {
  overflow-x: auto;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-control);
}
table { width: 100%; border-collapse: collapse; background: var(--color-surface); }
th, td { min-width: 6em; padding: .45rem .75rem; text-align: left; vertical-align: top; }
th { background: var(--color-ai-soft); color: var(--color-ai); }
td { border-top: 1px solid var(--color-border); }
th + th, td + td { border-left: 1px solid var(--color-border); }
</style>
