<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  deleteTravelPlan,
  getMyTravelPlans,
  type TravelPlan,
} from '../api/travelPlans'
import MessageToast from '../components/MessageToast.vue'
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
    <div class="page-header">
      <button
        class="btn btn-primary back-button"
        type="button"
        @click="router.push('/')"
      >
        返回
      </button>

      <div class="page-heading">
        <h1>我的旅游计划</h1>
        <p>管理你自己安排的旅游行程。</p>
      </div>

      <button
        class="btn btn-primary header-end"
        type="button"
        @click="router.push({ name: 'my-plans-create' })"
      >
        新建计划
      </button>
    </div>

    <p v-if="loading" class="state-message">
      正在加载计划...
    </p>

    <p v-else-if="errorMessage" class="error-message">
      {{ errorMessage }}
    </p>

    <div v-else-if="plans.length === 0" class="empty-state">
      <p>你还没有旅游计划。</p>

      <button
        class="btn btn-primary"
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

          <p>
            {{ plan.travelDays }} 天
            <span class="separator">·</span>
            预算：{{ formatBudget(plan.budget) }}
          </p>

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
  max-width: 1000px;
  margin: 0 auto;
  padding: 2rem 1.25rem;
}

.plan-list {
  display: grid;
  gap: 1rem;
}

.plan-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1.25rem;
  padding: 1.25rem;
  border: 1px solid var(--color-border);
  border-radius: 0.75rem;
  background: #ffffff;
}

.plan-card h2 {
  margin: 0 0 0.5rem;
  font-size: var(--font-size-subtitle);
}

.plan-destination {
  color: var(--color-primary);
  font-weight: 500;
}

.plan-description {
  color: var(--color-text-muted);
}

.separator {
  margin: 0 0.375rem;
  color: var(--color-text-faint);
}

.plan-actions {
  display: flex;
  gap: 0.5rem;
  flex-shrink: 0;
}

.empty-state,
.state-message {
  padding: 2.5rem 1.25rem;
  text-align: center;
}
</style>