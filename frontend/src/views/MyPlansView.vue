<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import {
  deleteTravelPlan,
  getMyTravelPlans,
  type TravelPlan,
} from '../api/travelPlans'
import MessageToast from '../components/MessageToast.vue'
import AppHeader from '../components/AppHeader.vue'
import PhotoCardBackground from '../components/PhotoCardBackground.vue'
import { useTimedMessage } from '../composables/useTimedMessage'
import { confirmAction } from '../utils/confirm'
import { getApiErrorMessage } from '../utils/apiError'

const router = useRouter()

const plans = ref<TravelPlan[]>([])
const loading = ref(false)
const errorMessage = ref('')
const { message: deleteErrorMessage, show: showDeleteError } = useTimedMessage(3000)

/**
 * 加载当前登录用户的计划。
 */
async function loadPlans() {
  loading.value = true
  errorMessage.value = ''

  try {
    const response = await getMyTravelPlans()
    plans.value = response.data
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(
      error,
      '旅游计划加载失败，请稍后重试',
    )
  } finally {
    loading.value = false
  }
}

/**
 * 删除计划。
 */
async function removePlan(plan: TravelPlan) {
  const confirmed = await confirmAction(
    `确定删除计划“${plan.planName}”吗？计划内的每日安排和行程项目也会被删除，删除后无法恢复。`,
    {
      title: '删除旅游计划',
      confirmText: '确定删除',
      danger: true,
    },
  )

  if (!confirmed) {
    return
  }

  try {
    await deleteTravelPlan(plan.id)
    await loadPlans()
  } catch (error: unknown) {
    showDeleteError(getApiErrorMessage(error, '删除失败，请稍后重试'))
  }
}

/**
 * 格式化预算显示。
 */
function formatBudget(budget: number | null) {
  if (budget === null || budget === undefined) {
    return '未设置'
  }

  return `¥${budget.toFixed(2)}`
}

onMounted(loadPlans)
</script>

<template>
  <main class="plans-page">
    <AppHeader />

    <div class="plans-heading portal-banner">
      <div>
        <h1>我的旅游计划</h1>
        <p>把旅行灵感整理成每日安排，让下一次出发更从容。</p>
      </div>

      <button
        class="btn btn-accent"
        type="button"
        @click="router.push({ name: 'my-plans-create' })"
      >
        ＋ 新建计划
      </button>
    </div>

    <div v-if="loading" class="plan-state collection-state" role="status">
      正在加载你的旅行计划…
    </div>

    <div
      v-else-if="errorMessage"
      class="plan-state collection-state plan-state--error"
      role="alert"
    >
      <strong>暂时无法加载计划</strong>
      <p>{{ errorMessage }}</p>
      <button
        class="btn btn-accent-secondary"
        type="button"
        @click="loadPlans"
      >
        重新加载
      </button>
    </div>

    <div v-else-if="plans.length === 0" class="plan-state collection-state">
      <strong>下一段旅程，从这里开始</strong>
      <p>创建一份计划，把目的地与每日安排慢慢填满。</p>
      <button
        class="btn btn-accent"
        type="button"
        @click="router.push({ name: 'my-plans-create' })"
      >
        创建第一份计划
      </button>
    </div>

    <section v-else class="plan-list">
      <article
        v-for="plan in plans"
        :key="plan.id"
        class="plan-card photo-card"
      >
        <PhotoCardBackground src="/images/travel-hero.jpg" />
        <div class="plan-card-content">
         <div class="plan-title-row">
            <h2>{{ plan.planName }}</h2>
            <p class="plan-destination location-tag">
              {{ plan.destination }}
            </p>
          </div>

          <dl class="plan-meta">
            <div>
              <dt>出发日期</dt>
              <dd>{{ plan.startDate || '日期待定' }}</dd>
            </div>
            <div>
              <dt>行程天数</dt>
              <dd>{{ plan.travelDays }} 天</dd>
            </div>
            <div>
              <dt>旅行预算</dt>
              <dd>{{ formatBudget(plan.budget) }}</dd>
            </div>
          </dl>

          <p v-if="plan.description" class="plan-description">
            {{ plan.description }}
          </p>
        </div>

        <div class="plan-actions">
          <button
            class="btn btn-secondary"
            type="button"
            @click="
              router.push({
                name: 'my-plans-edit',
                params: { id: plan.id },
              })
            "
          >
            编辑
          </button>

          <button
            class="btn btn-danger"
            type="button"
            @click="removePlan(plan)"
          >
            删除
          </button>
        </div>
      </article>
    </section>

    <MessageToast :message="deleteErrorMessage" variant="danger" />
  </main>
</template>

<style scoped>
.plans-page {
  width: min(
    calc(100% - var(--page-gutter) - var(--page-gutter)),
    var(--container-width)
  );
  margin: 0 auto;
  padding-block: var(--space-8) var(--space-12);
}

.plan-list {
  display: grid;
  gap: 1rem;
}

.plan-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-6);
  padding: var(--space-6);
}

.plan-card-content,
.plan-actions {
  position: relative;
  z-index: 2;
}

/* 信息集中在左侧，给右侧景色留出空间。 */
.plan-card-content {
  flex: 0 1 58%;
  min-width: 0;
  overflow-wrap: anywhere;
}

/* 名称与目的地并排，空间不足时自然换行。 */
.plan-title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2) var(--space-3);
}

.plan-title-row h2 {
  min-width: 0;
}

.plan-title-row .plan-destination {
  max-width: 100%;
  padding: 0;
  background: none;
  border: none;
  border-radius: 0;
  color: var(--color-photo-card-muted);
  font-size: var(--font-size-small);
  font-weight: 400;
}

.plan-card h2 {
  margin: 0;
  font-size: var(--font-size-subtitle);
  line-height: 1.4;
  color: var(--color-photo-card-text);
}

.plan-destination {
  margin: 0;
}

/* 列表只展示两行摘要，避免长简介占据过多空间。 */
.plan-description {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  overflow: hidden;
  max-width: 48rem;
  margin: 0.75rem 0 0;
  font-size: var(--font-size-small);
  line-height: 1.7;
  white-space: normal;
  color: var(--color-photo-card-muted);
}

@media (max-width: 700px) {
  .plan-card {
    align-items: stretch;
    flex-direction: column;
    gap: var(--space-4);
    padding: var(--space-4);
  }

  .plan-actions {
    flex-wrap: wrap;
    justify-content: flex-end;
  }
}

/* 日期、天数和预算等宽排列，便于快速查看。 */
.plan-meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-3);
  max-width: 480px;
  margin: var(--space-4) 0 0;
}

.plan-meta > div {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
  padding: var(--space-2) 0;
  background: none;
  border: none;
  border-radius: 0;
  color: var(--color-photo-card-text);
}

/* 小屏逐项排列，避免日期和预算被挤断。 */
@media (max-width: 600px) {
  .plan-meta {
    grid-template-columns: minmax(0, 1fr);
  }
}

.plan-meta dt {
  font-size: var(--font-size-xs);
  color: var(--color-photo-card-muted);
}

.plan-meta dd {
  margin: 0;
  color: inherit;
  font-size: var(--font-size-small);
  font-weight: 600;
  line-height: 1.6;
  font-variant-numeric: tabular-nums;
}

.plan-actions {
  display: flex;
  gap: 0.5rem;
  flex-shrink: 0;
}

/* 桌面端将操作与计划内容分隔，按钮纵向排列。 */
@media (min-width: 701px) {
  .plan-actions {
    align-self: stretch;
    flex-direction: column;
    justify-content: center;
    gap: var(--space-3);
    padding-left: var(--space-6);
  }

  .plan-actions .btn {
    min-width: 88px;
  }
}

.plan-state--error {
  background: var(--color-danger-soft);
}

/* 目的地作为辅助文字，不再显示黑色标签底。 */

/* 无边框操作按钮，悬停时提供背景反馈。 */
.plan-card .plan-actions .btn-secondary {
  background: none;
  border: 1px solid transparent;
  color: var(--color-photo-card-text);
  box-shadow: none;
}

.plan-card .plan-actions .btn-secondary:hover:not(:disabled) {
  background: var(--color-photo-card-panel);
  border-color: transparent;
}

/* 删除保留足够的点击面积，但去掉浅色块。 */
.plan-card .plan-actions .btn-danger {
  background: none;
  border: 1px solid transparent;
  color: var(--color-photo-card-danger);
  box-shadow: none;
}

.plan-card .plan-actions .btn-danger:hover:not(:disabled) {
  background: var(--color-photo-card-danger-hover);
}

.plan-card .plan-actions .btn:focus-visible {
  outline: 2px solid var(--color-photo-card-text);
  outline-offset: 3px;
}

.plan-state--error p {
  color: var(--color-danger);
}

/* 小屏文字区域恢复全宽，用深色底保证阅读。 */
@media (max-width: 700px) {
  .plan-card-content {
    flex: none;
    width: 100%;
    padding: var(--space-4);
    box-sizing: border-box;
    border-radius: var(--radius-control);
    background: var(--color-photo-card-panel);
  }
}
</style>