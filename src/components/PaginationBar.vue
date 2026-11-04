<script setup lang="ts">
withDefaults(
  defineProps<{
    /** 当前页码。 */
    page: number
    /** 总页数。 */
    pages: number
    /** 记录总数。 */
    total: number
    /** 每页数量，配合 v-model:page-size 使用。 */
    pageSize: number
    /** 加载中时禁用每页数量与翻页按钮。 */
    loading?: boolean
    /** 配色：primary 为管理端蓝色，accent 为门户绿色。 */
    variant?: 'primary' | 'accent'
  }>(),
  {
    loading: false,
    variant: 'primary',
  },
)

const emit = defineEmits<{
  /** v-model:page-size 的同步事件。 */
  'update:pageSize': [nextPageSize: number]
  /** 每页数量变化，在 v-model 同步完成后触发，页面据此重新加载。 */
  'size-change': []
  /** 点击翻页按钮，参数为目标页码。 */
  'page-change': [targetPage: number]
}>()

/** 下拉变化时先同步 v-model，再通知页面重新加载，保证页面读到新的每页数量。 */
function handlePageSizeChange(event: Event) {
  const select = event.target as HTMLSelectElement
  const nextPageSize = Number(select.value)
  emit('update:pageSize', nextPageSize)
  emit('size-change')
}
</script>

<template>
  <nav
    class="pagination-bar"
    :class="{ 'pagination-bar--accent': variant === 'accent' }"
    aria-label="分页"
  >
    <span>共 {{ total }} 条，第 {{ page }} / {{ pages }} 页</span>

    <label>
      每页
      <select
        :value="pageSize"
        :disabled="loading"
        @change="handlePageSizeChange"
      >
        <option :value="6">6</option>
        <option :value="12">12</option>
        <option :value="24">24</option>
      </select>
      条
    </label>

    <button
      type="button"
      :disabled="page <= 1 || loading"
      @click="emit('page-change', page - 1)"
    >
      上一页
    </button>

    <button
      type="button"
      :disabled="page >= pages || loading"
      @click="emit('page-change', page + 1)"
    >
      下一页
    </button>
  </nav>
</template>

<style scoped>
.pagination-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 1rem;
  color: var(--color-accent-text-muted);
}

.pagination-bar label {
  display: flex;
  align-items: center;
  gap: 0.4rem;
}

.pagination-bar select,
.pagination-bar button {
  padding: 0.5rem 0.75rem;
  border: 1px solid var(--color-primary-border);
  border-radius: 0.5rem;
  background: #fff;
  font: inherit;
}

/* 分页按钮：统一字重，并平滑切换背景；禁用按钮不产生悬停或按下反馈。 */
.pagination-bar button {
  color: var(--color-primary);
  cursor: pointer;
  font-weight: 600;
  transition: background-color 0.2s;
}

.pagination-bar button:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.pagination-bar--accent select,
.pagination-bar--accent button {
  border-color: var(--color-accent-border-strong);
}

.pagination-bar--accent button {
  color: var(--color-accent);
}

/* 悬停与按下：默认蓝色，禁用按钮不产生反馈。 */
.pagination-bar button:hover:not(:disabled) {
  background: var(--color-primary-soft);
}

.pagination-bar button:active:not(:disabled) {
  background: var(--color-primary-soft-hover);
}

.pagination-bar button:focus-visible {
  outline: 2px solid var(--color-primary);
  outline-offset: 3px;
}

/* 首页分页继续使用绿色。 */
.pagination-bar--accent button:hover:not(:disabled) {
  background: var(--color-accent-soft);
}

.pagination-bar--accent button:active:not(:disabled) {
  background: var(--color-accent-border);
}

.pagination-bar--accent button:focus-visible {
  outline-color: var(--color-accent);
}
</style>
