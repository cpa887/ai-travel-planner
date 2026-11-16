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

    <div class="plans-heading">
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

    <div v-if="loading" class="plan-state" role="status">
      正在加载你的旅行计划…
    </div>

    <div
      v-else-if="errorMessage"
      class="plan-state plan-state--error"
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

    <div v-else-if="plans.length === 0" class="plan-state">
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
        class="plan-card"
      >
        <div class="plan-card-content">
          <h2>{{ plan.planName }}</h2>

          <p class="plan-destination">
            {{ plan.destination }}
          </p>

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

.plans-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4);
  margin-bottom: var(--space-6);
}

.plans-heading h1 {
  margin: 0 0 var(--space-2);
  color: var(--color-text);
  font-size: var(--font-size-title);
  line-height: 1.3;
}

.plans-heading p {
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  line-height: 1.7;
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
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  box-shadow: var(--shadow-card);
  transition: border-color 0.18s, box-shadow 0.18s;
}

.plan-card:hover,
.plan-card:focus-within {
  border-color: var(--color-accent-border-strong);
  box-shadow: var(--shadow-raised);
}

.plan-card-content {
  flex: 1;
  min-width: 0;
  overflow-wrap: anywhere;
}

.plan-card h2 {
  margin: 0 0 var(--space-3);
  color: var(--color-text);
  font-size: var(--font-size-subtitle);
  line-height: 1.4;
}

.plan-destination {
  display: inline-block;
  margin: 0;
  padding: var(--space-1) var(--space-2);
  border-radius: var(--radius-control);
  background: var(--color-accent-soft);
  color: var(--color-accent-text);
  font-size: var(--font-size-small);
  font-weight: 500;
}

.plan-description {
  max-width: 48rem;
  margin-bottom: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  line-height: 1.8;
  white-space: pre-line;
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

.plan-meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3) var(--space-8);
  margin: var(--space-4) 0 0;
}

.plan-meta > div {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}

.plan-meta dt {
  color: var(--color-text-muted);
  font-size: var(--font-size-xs);
}

.plan-meta dd {
  margin: 0;
  color: var(--color-text);
  font-size: var(--font-size-small);
  font-weight: 500;
  line-height: 1.6;
}

.plan-actions {
  display: flex;
  gap: 0.5rem;
  flex-shrink: 0;
}

.plan-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-4);
  min-height: 260px;
  padding: var(--space-8) var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  text-align: center;
  overflow-wrap: anywhere;
}

.plan-state strong {
  color: var(--color-text);
  font-size: var(--font-size-subtitle);
  font-weight: 600;
}

.plan-state p {
  margin: 0;
  line-height: 1.7;
}

.plan-state--error {
  background: var(--color-danger-soft);
}

.plan-state--error p {
  color: var(--color-danger);
}
</style>