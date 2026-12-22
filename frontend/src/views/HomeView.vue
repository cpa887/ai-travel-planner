<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElImage } from 'element-plus'
import { RouterLink } from 'vue-router'

import AppHeader from '../components/AppHeader.vue'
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

onMounted(async () => {
  await loadFilters()
  await loadScenicSpots()
})
</script>

<template>
  <main class="page home-page">
    <AppHeader />
    <section class="home-hero" aria-labelledby="home-title">
      <div class="hero-copy">
        <span class="eyebrow">TRAVEL · 探索与灵感</span>
        <h1 id="home-title">发现下一站，<br>让旅行从灵感开始。</h1>
        <p class="hero-description">
          探索心动的目的地，收藏旅行灵感，
          用 AI 把想法整理成每日行程。
        </p>
      </div>

      <figure class="hero-photo">
        <img
          src="/images/travel-hero.jpg"
          alt="意大利布拉伊埃斯湖，蓝绿色湖水环绕在森林与群山之间"
          width="1600"
          height="900"
          fetchpriority="high"
        >
        <figcaption>旅行灵感 · 意大利布拉伊埃斯湖</figcaption>
      </figure>
    </section>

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

    <div class="results-heading">
      <h2>探索目的地</h2>
      <span v-if="!loading && !errorMessage">
        共 {{ total }} 个景点
      </span>
    </div>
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
        <ElImage
          class="spot-cover"
          :src="spot.coverImageUrl || ''"
          :alt="`${spot.name}封面`"
          fit="cover"
          loading="lazy"
        >
          <template #placeholder>
            <div class="cover-placeholder" role="status">
              图片加载中
            </div>
          </template>
          <template #error>
            <div class="cover-placeholder">
              <span class="cover-symbol" aria-hidden="true">山 · 海 · 城</span>
              <span>风景，待你亲自发现</span>
            </div>
          </template>
        </ElImage>
        <!-- 景点名称仅作展示，点击下方“查看详情”进入详情页 -->
        <h2>{{ spot.name }}</h2>

        <p class="city location-tag">{{ spot.city }}</p>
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
/* 左侧介绍、右侧风景，图片承担首页的主要视觉色彩。 */
/* 首页横幅：整幅风景作为背景，左侧渐变保证文字清晰。 */
.home-hero {
  position: relative;
  isolation: isolate;
  display: flex;
  align-items: center;
  min-height: 300px;
  margin-bottom: var(--space-8);
  padding: 32px 48px 56px;
  overflow: hidden;
  border-radius: var(--radius-card);
  background: var(--color-hero-fallback);
}

.hero-copy {
  position: relative;
  z-index: 2;
  width: min(100%, 480px);
  min-width: 0;
}

/* 图片铺满横幅，保留现有图片及其替代文本。 */
.hero-photo {
  position: absolute;
  inset: 0;
  z-index: 0;
  margin: 0;
}

.hero-photo img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
}

/* 左侧浅色遮罩用于承载文字，右侧展示风景。 */
.home-hero::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: 1;
  pointer-events: none;
  background: var(--background-hero-overlay);
}

.hero-photo figcaption {
  position: absolute;
  right: 16px;
  bottom: 40px;
  padding: 6px 10px;
  border-radius: var(--radius-control);
  background: var(--color-photo-caption);
  color: var(--color-text-secondary);
  font-size: var(--font-size-xs);
}

/* 小屏增加遮罩强度，并为右下角图片说明留出空间。 */
@media (max-width: 700px) {
  .home-hero {
    min-height: 320px;
    padding: 32px 24px 64px;
  }

  .home-hero::before {
    background: var(--background-hero-overlay-mobile);
  }

  .hero-photo img {
    object-position: 65% center;
  }
}

.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  color: var(--color-accent);
  font-size: var(--font-size-xs);
  font-weight: 600;
  letter-spacing: 0.08em;
}

/* 用一小段暖色线条点缀，保持旅行氛围。 */
.eyebrow::before {
  content: '';
  width: 24px;
  height: 2px;
  background: var(--color-travel);
}

.home-hero h1 {
  margin: var(--space-4) 0 var(--space-3);
  color: var(--color-text);
  font-size: clamp(1.75rem, 3.5vw, 2.5rem);
  font-weight: 700;
  line-height: 1.3;
  letter-spacing: -0.02em;
}

.hero-description {
  max-width: 48rem;
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  line-height: 1.8;
}

/* 搜索卡片略微叠在横幅底部，形成前后层次。 */
.search-form {
  position: relative;
  z-index: 3;
  display: grid;
  gap: var(--space-4);
  margin: calc(-1 * var(--space-8) - 20px) 28px var(--space-8);
  padding: var(--space-4) var(--space-6);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  box-shadow: var(--shadow-search);
}

/* 小屏恢复自然排列，给输入控件保留足够宽度。 */
@media (max-width: 700px) {
  .search-form {
    margin: 0 0 var(--space-8);
    box-shadow: var(--shadow-card);
  }
}

/* 筛选行与关键词搜索保持清晰分组。 */
.filter-row {
  padding-top: var(--space-4);
  border-top: 1px solid var(--color-border);
}

/* 防止较长的选项文字把 flex 布局撑宽。 */
.search-form label {
  min-width: 0;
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

/* 桌面端压缩搜索行，让景点内容更早进入视野。 */
@media (min-width: 701px) {
  .search-form .keyword-field {
    display: grid;
    grid-template-columns: auto minmax(0, 1fr);
    align-items: center;
    gap: var(--space-3);
  }

  .keyword-row {
    align-items: center;
  }

  .keyword-row input,
  .keyword-row .action-button {
    min-height: 44px;
  }
}

/* 第二行：三个筛选条件平均分配空间 */
/* 辅助筛选采用“名称 + 控件”横排，减少表单高度。 */
.search-form .filter-row label {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  align-items: center;
  gap: var(--space-3);
  flex: 1 1 0;
}

.search-form .filter-row input,
.search-form .filter-row select {
  padding: 0.5rem 0.75rem;
  border-color: var(--color-border);
  background: var(--color-surface-soft);
  font-size: var(--font-size-small);
}

/* 小屏纵向排列时，让三个筛选控件的左边缘对齐。 */
@media (max-width: 700px) {
  .search-form .filter-row label {
    grid-template-columns: 3rem minmax(0, 1fr);
  }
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
  background: var(--color-control-background);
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
  background: var(--color-control-background);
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
  color: var(--color-on-primary);
  font: inherit;
  /* 与管理页公共按钮保持相同字重和行高。 */
  font-weight: 600;
  line-height: 1.2;
  cursor: pointer;
  transition: background-color 0.2s, border-color 0.2s;
}

.secondary-button {
  background: var(--color-control-background);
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
/* 自适应列数；结果较少时，卡片不会被拉伸成整行。 */
.spot-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 240px), 1fr));
  gap: var(--space-6);
}

/* 统一卡片基础高度，详情入口继续保持底部对齐。 */
.spot-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-width: 0;
  min-height: 220px;
  padding: 0 0 var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  box-shadow: var(--shadow-card);
  overflow-wrap: anywhere;
  transition: border-color 0.18s, box-shadow 0.18s;
}

/* 文字区统一左右留白，图片保持铺满宽度。 */
.spot-card > h2,
.spot-card > .city,
.spot-card > .description,
.spot-card > .detail-link {
  margin-left: var(--space-4);
  margin-right: var(--space-4);
}

/* 城市名称较长时，仍然限制在卡片文字区内。 */
.spot-card > .city {
  max-width: calc(100% - var(--space-4) - var(--space-4));
}

/* 标题和图片之间，比普通文字行多留一点空间。 */
.spot-card > h2 {
  padding-top: var(--space-1);
  line-height: 1.4;
}

/* 鼠标悬停与键盘进入卡片时，提供一致的反馈。 */
.spot-card:hover,
.spot-card:focus-within {
  border-color: var(--color-accent-border-strong);
  box-shadow: var(--shadow-raised);
}

.spot-card h2 {
  margin-block: 0; 
  font-size: var(--font-size-subtitle);
  font-weight: 600;
}

.spot-card a {
  color: var(--color-accent);
}

/* 城市使用小标签，与景点名称、简介形成不同层级。 */
.city {
  align-self: flex-start;
  max-width: 100%;
  margin: 0;
}

/* 简介最多展示三行，完整内容可通过“查看详情”阅读。 */
.description {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 3;
  overflow: hidden;
  margin: 0;
  color: var(--color-text-secondary);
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

/* 状态区域保留足够空间，避免提示文字孤零零贴在筛选栏下面。 */
.status-message {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-4);
  min-height: 200px;
  margin: 0;
  padding: var(--space-8) var(--space-6);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  line-height: 1.7;
  text-align: center;
  overflow-wrap: anywhere;
}

.status-message p {
  margin: 0;
}

/* 错误用浅红背景区分，重试按钮继续使用品牌色。 */
.status-message[role='alert'] {
  border-color: var(--color-danger);
  background: var(--color-danger-soft);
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

/* 固定封面比例，图片加载前后保持相同空间。 */
.spot-cover {
  display: block;
  flex-shrink: 0;
  width: 100%;
  aspect-ratio: 16 / 10;
  overflow: hidden;
  border-radius: var(--radius-card) var(--radius-card) 0 0;
  background: var(--color-accent-soft);
}

.cover-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-3);
  width: 100%;
  height: 100%;
  padding: var(--space-4);
  background: var(--color-accent-soft);
  color: var(--color-accent-text-muted);
  font-size: var(--font-size-xs);
  text-align: center;
}

.cover-symbol {
  color: var(--color-accent);
  font-size: var(--font-size-subtitle);
  font-weight: 600;
  letter-spacing: 0.16em;
}

/* 首页使用宽版容器，为图片卡片和搜索区域留出空间。 */
.home-page {
  width: min(
    calc(100% - var(--page-gutter) - var(--page-gutter)),
    var(--container-width)
  );
  padding-block: var(--space-8) var(--space-12);
}

/* 列表标题与结果数量分开呈现，建立内容区层级。 */
.results-heading {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-4);
  margin-bottom: var(--space-4);
}

.results-heading h2 {
  margin: 0;
  color: var(--color-text);
  font-size: var(--font-size-subtitle);
  font-weight: 600;
  line-height: 1.4;
}

.results-heading > span {
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
}


/* 首页卡片使用暖白色，边框和辅助底色一起调整。 */
.home-page {
  min-height: 100vh;
  --color-surface: var(--color-portal-surface);
  --color-surface-soft: var(--color-portal-surface-soft);
  --color-border: var(--color-portal-border);
}
</style>