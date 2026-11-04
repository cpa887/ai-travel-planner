<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import http from '../api/http'
import PaginationBar from '../components/PaginationBar.vue'
import { usePagedList } from '../composables/usePagedList'
import { getApiErrorMessage } from '../utils/apiError'
import type { PageResponse } from '../types/pagination'
import type {
  ScenicCategoryOption,
  ScenicSpotSummary,
  ScenicTagOption,
} from '../types/scenic'

const authStore = useAuthStore()
const router = useRouter()

// 城市精确匹配，关键词模糊搜索
const city = ref('')
const keyword = ref('')
// 分类筛选条件。
const categoryId = ref<number | undefined>(undefined) // undefined 表示不限制分类。
// 标签筛选条件。
const tagId = ref<number | undefined>(undefined)
// 分类和标签下拉选项
const categories = ref<ScenicCategoryOption[]>([])
// 标签下拉选项
const tags = ref<ScenicTagOption[]>([])

const {
  records: scenicSpots,
  page,
  pageSize,
  total,
  pages,
  loading,
  errorMessage,
  load: loadScenicSpots,
  changePage,
  changePageSize,
} = usePagedList<ScenicSpotSummary>(
  async (page, pageSize) => {
    const response = await http.get<PageResponse<ScenicSpotSummary>>(
      '/api/scenic-spots',
      {
        // Axios 自动编码中文参数，空条件不发送
        params: {
          page,
          pageSize,
          // 空字符串不发送给后端
          city: city.value.trim() || undefined,
          // 空关键词不发送给后端
          keyword: keyword.value.trim() || undefined,
          // undefined 时不限制分类
          categoryId: categoryId.value,
          // undefined 时不限制标签
          tagId: tagId.value,
        },
      },
    )

    return response.data
  },
  '景点加载失败，请确认后端已启动，或稍后重试。',
)

/**
 * 从第一页重新查询。
 */
function reloadFromFirstPage() {
  page.value = 1
  void loadScenicSpots()
}

/**
 * 加载公开分类和标签。
 * 这两个接口允许未登录用户访问。
 */
async function loadFilters() {
  try {
    const [categoryResponse, tagResponse] =
      await Promise.all([
        http.get<ScenicCategoryOption[]>(
          '/api/scenic-categories',
        ),
        http.get<ScenicTagOption[]>(
          '/api/scenic-tags',
        ),
      ])

    categories.value = categoryResponse.data
    tags.value = tagResponse.data
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(
      error,
      '分类和标签加载失败，请稍后重试。',
    )
  }
}

/** 清空筛选条件，重新加载全部公开景点。 */
function resetFilters() {
  city.value = ''
  keyword.value = ''
  categoryId.value = undefined
  tagId.value = undefined
  reloadFromFirstPage()
}

/** 清除登录状态并跳转到登录页。 */
function handleLogout() {
  authStore.logout()
  void router.push('/login')
}

onMounted(async () => {
  await loadFilters()
  await loadScenicSpots()
})
</script>

<template>
  <main class="page page--narrow">
    <!-- 沿用已有的登录状态和导航功能 -->
    <nav class="page-navigation" aria-label="主导航">
      <RouterLink to="/">首页</RouterLink>
      <template v-if="authStore.isAuthenticated">
        <!-- AI 行程推荐仅向已登录的普通用户显示。 -->
        <RouterLink
          v-if="authStore.user?.role === 'USER'"
          to="/ai-planner"
        >
          AI
        </RouterLink>
        <RouterLink
          v-if="authStore.user?.role === 'USER'"
          to="/my-plans"
        >
          我的旅游计划
        </RouterLink>
        <RouterLink
          v-if="authStore.user?.role === 'USER'"
          to="/favorites"
        >
          我的收藏
        </RouterLink>
        <RouterLink
          v-if="authStore.user?.role === 'ADMIN'"
          to="/admin/scenic-spots"
        >
          景点管理
        </RouterLink>
        <RouterLink
          v-if="authStore.user?.role === 'ADMIN'"
          to="/admin/scenic-categories"
        >
          分类管理
        </RouterLink>
        <RouterLink
          v-if="authStore.user?.role === 'ADMIN'"
          to="/admin/scenic-tags"
        >
          标签管理
        </RouterLink>
        <RouterLink
          v-if="authStore.user?.role === 'ADMIN'"
          to="/admin/users"
        >
          用户管理
        </RouterLink>
        <RouterLink to="/profile">个人信息</RouterLink>
        <button
          type="button"
          class="link-button"
          @click="handleLogout"
        >
          退出登录
        </button>
      </template>

      <template v-else>
        <RouterLink to="/login">登录</RouterLink>
        <RouterLink to="/register">注册</RouterLink>
      </template>
    </nav>

    <span class="eyebrow">TRAVEL · 景点列表</span>
    <h1>发现值得去的地方</h1>

    <form
      class="search-form"
      @submit.prevent="reloadFromFirstPage"
    >
      <!-- 第一行：关键词、搜索、重置 -->
      <div class="search-row keyword-row">
        <label class="keyword-field">
          关键词
          <input
            v-model="keyword"
            type="search"
            maxlength="100"
            placeholder="搜索景点名称、简介或详情"
          >
        </label>

        <button
          type="submit"
          class="action-button"
          :disabled="loading"
        >
          {{ loading ? '查询中...' : '搜索' }}
        </button>

        <button
          type="button"
          class="action-button secondary-button"
          :disabled="loading"
          @click="resetFilters"
        >
          重置
        </button>
      </div>

      <!-- 第二行：城市、分类、标签 -->
      <div class="search-row filter-row">
        <label>
          城市
          <input
            v-model="city"
            type="text"
            maxlength="50"
            placeholder="例如：北京市"
          >
        </label>

        <label>
          分类
          <select
            v-model="categoryId"
            @change="reloadFromFirstPage"
          >
            <option :value="undefined">
              全部分类
            </option>
            <option
              v-for="category in categories"
              :key="category.id"
              :value="category.id"
            >
              {{ category.name }}
            </option>
          </select>
        </label>

        <label>
          标签
          <select
            v-model="tagId"
            @change="reloadFromFirstPage"
          >
            <option :value="undefined">
              全部标签
            </option>
            <option
              v-for="tag in tags"
              :key="tag.id"
              :value="tag.id"
            >
              {{ tag.name }}
            </option>
          </select>
        </label>
      </div>
    </form>

    <!-- 加载、失败、空数据和正常列表分别显示 -->
    <p v-if="loading" class="status-message" role="status">
      正在加载景点...
    </p>

    <div v-else-if="errorMessage" class="status-message" role="alert">
      <p class="error">{{ errorMessage }}</p>

      <button
        type="button"
        class="action-button"
        @click="loadScenicSpots"
      >
        重新加载
      </button>
    </div>

    <p
      v-else-if="scenicSpots.length === 0"
      class="status-message"
      role="status"
    >
      暂无符合条件的景点，请调整城市或关键词。
    </p>

    <section v-else class="spot-list" aria-label="景点列表">
      <article
        v-for="spot in scenicSpots"
        :key="spot.id"
        class="spot-card"
      >
        <!-- 景点名称仅作展示，点击下方“查看详情”进入详情页 -->
        <h2>{{ spot.name }}</h2>

        <p class="city">{{ spot.city }}</p>
        <p class="description">{{ spot.description || '暂无简介' }}</p>

        <RouterLink
          class="detail-link"
          :to="{
            name: 'scenic-spot-detail',
            params: { id: spot.id },
          }"
        >
          查看详情 →
        </RouterLink>
      </article>
    </section>
    <PaginationBar
      v-if="!loading && !errorMessage && total > 0"
      variant="accent"
      v-model:page-size="pageSize"
      :page="page"
      :pages="pages"
      :total="total"
      :loading="loading"
      @page-change="changePage"
      @size-change="changePageSize"
    />
  </main>
</template>

<style scoped>
/* 导航区域在窄屏下允许换行，间距比管理端更大 */
.page-navigation {
  margin-bottom: 3rem;
}

/* 导航链接与退出按钮：字重降为 600，普通状态无下划线，悬停或聚焦时强调 */
.page-navigation a,
.link-button {
  color: var(--color-accent);
  font-weight: 600;
  text-decoration: none;
}

.link-button {
  padding: 0;
  border: 0;
  background: transparent;
  font: inherit;
  /* 放在 font 后，避免字重被重置，与导航链接一致。 */
  font-weight: 600;
  cursor: pointer;
}

.page-navigation a:hover,
.page-navigation a:focus-visible,
.link-button:hover,
.link-button:focus-visible {
  text-decoration: underline;
}

.eyebrow {
  color: var(--color-accent);
  font-size: var(--font-size-xs);
  font-weight: 700;
  letter-spacing: 0.16em;
}

h1 {
  margin: 1rem 0 2rem;
  font-size: var(--font-size-title);
  font-weight: 700;
}

/* 筛选区域整体 */
.search-form {
  display: grid;
  gap: 1rem;
  margin-bottom: 2rem;
}

/* 每一行内部使用横向布局 */
.search-row {
  display: flex;
  align-items: flex-end;
  gap: 0.75rem;
}

/* 第一行：关键词占主要宽度 */
.keyword-row .keyword-field {
  flex: 1 1 auto;
}

/* 第二行：三个筛选条件平均分配空间 */
.filter-row label {
  flex: 1 1 0;
}

/* 标签文字 small/500，输入内容通过下方覆盖保持 body/400 */
.search-form label {
  display: grid;
  gap: 0.5rem;
  color: var(--color-accent-text);
  font-size: var(--font-size-small);
  font-weight: 500;
}

.search-form input {
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  padding: 0.7rem;
  border: 1px solid var(--color-accent-border-strong);
  border-radius: 0.5rem;
  background: #fff;
  font: inherit;
  font-size: var(--font-size-body);
  font-weight: 400;
  /* 与管理页表单控件保持一致的文字行高。 */
  line-height: 1.5;
}

/* 分类和标签下拉框与输入框保持相同视觉风格 */
.search-form select {
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  padding: 0.7rem;
  border: 1px solid var(--color-accent-border-strong);
  border-radius: 0.5rem;
  background: #fff;
  font: inherit;
  font-size: var(--font-size-body);
  font-weight: 400;
  /* 与管理页表单控件保持一致的文字行高。 */
  line-height: 1.5;
}

.action-button {
  padding: 0.7rem 1rem;
  border: 1px solid var(--color-accent);
  border-radius: 0.5rem;
  background: var(--color-accent);
  color: #fff;
  font: inherit;
  /* 与管理页公共按钮保持相同字重和行高。 */
  font-weight: 600;
  line-height: 1.2;
  cursor: pointer;
  transition: background-color 0.2s, border-color 0.2s;
}

.secondary-button {
  background: #fff;
  color: var(--color-accent);
}

/* 搜索按钮：悬停变亮，按下加深；禁用时不触发。 */
.action-button:hover:not(:disabled) {
  background: var(--color-accent-hover);
  border-color: var(--color-accent-hover);
}

.action-button:active:not(:disabled) {
  background: var(--color-accent-active);
  border-color: var(--color-accent-active);
}

/* 重置按钮：保留绿色文字，通过浅色背景提供反馈。 */
.secondary-button:hover:not(:disabled) {
  background: var(--color-accent-soft);
  border-color: var(--color-accent);
}

.secondary-button:active:not(:disabled) {
  background: var(--color-accent-border);
  border-color: var(--color-accent-active);
}

.action-button:disabled {
  opacity: 0.6;
  cursor: wait;
}

.search-form input:focus-visible,
.search-form select:focus-visible,
button:focus-visible,
a:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 3px;
}

/* 景点卡片布局 */
.spot-list {
  display: grid;
  gap: 1rem;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
}

/* 卡片内部间距统一由 gap 控制，标题与段落的外边距全部归零 */
.spot-card {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  padding: 1.25rem;
  border: 1px solid var(--color-accent-border);
  border-radius: 1rem;
  background: #fff;
  overflow-wrap: anywhere;
  transition: border-color 0.2s, box-shadow 0.2s;
}

.spot-card:hover {
  border-color: var(--color-accent-border-strong);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.06);
}

.spot-card h2 {
  margin: 0;
  font-size: var(--font-size-subtitle);
  font-weight: 600;
}

.spot-card a {
  color: var(--color-accent);
}

.city {
  margin: 0;
  color: var(--color-accent-text-muted);
  font-size: var(--font-size-small);
  font-weight: 500;
}

.description {
  margin: 0;
  color: var(--color-accent-text-muted);
  font-size: var(--font-size-small);
  line-height: 1.7;
}

.detail-link {
  align-self: flex-start;
  margin-top: auto;
  padding-top: 0.25rem; /* 加上卡片 gap 后与简介至少保持 12px */
  font-weight: 600;
  text-decoration: none;
}

.detail-link:hover,
.detail-link:focus-visible {
  text-decoration: underline;
}

.status-message {
  padding: 1rem 0;
  color: var(--color-accent-text-muted);
}

@media (max-width: 700px) {
  .search-row {
    flex-direction: column;
    align-items: stretch;
  }

  .keyword-row .action-button {
    width: 100%;
  }

  .filter-row label {
    width: 100%;
  }
}

.pagination-bar {
  margin-top: 2rem;
}
</style>