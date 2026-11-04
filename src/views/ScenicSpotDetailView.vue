<script setup lang="ts">
import {
  computed,
  onActivated,
  onMounted,
  ref,
  watch,
} from 'vue'
import {
  RouterLink,
  useRoute,
  useRouter,
} from 'vue-router'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import {
  getMyTravelPlans,
  getTravelPlan,
  updateTravelPlan,
  type PlanItem,
  type TravelPlan,
} from '../api/travelPlans'
import {
  addFavorite,
  getFavoriteStatus,
  removeFavorite,
} from '../api/favorites'
import MessageToast from '../components/MessageToast.vue'
import { useTimedMessage } from '../composables/useTimedMessage'
import {
  getApiErrorMessage,
  getApiErrorStatus,
} from '../utils/apiError'
import { timePeriodOptions } from '../utils/planItems'
import type { ScenicSpotDetail } from '../types/scenic'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const scenicSpot = ref<ScenicSpotDetail | null>(null)
const loading = ref(true)
const errorMessage = ref('')

const favorite = ref(false)
const loadingFavorite = ref(false)
const favoriteError = ref('')

const myPlans = ref<TravelPlan[]>([])
const selectedPlan = ref<TravelPlan | null>(null)
const selectedPlanId = ref<number | null>(null)
const selectedDayNumber = ref<number | null>(null)
const selectedTimePeriod = ref<PlanItem['timePeriod']>('MORNING')

const showAddPlanDialog = ref(false)
const loadingPlans = ref(false)
const loadingSelectedPlan = ref(false)
let selectedPlanRequestId = 0
const addingToPlan = ref(false)
const addPlanMessage = ref('')

// 新提示重新计时，离开页面时自动清理。
const { message, show: showMessage } = useTimedMessage(2000)

const currentScenicSpotId = computed(() => {
  const id = Number(route.params.id)

  return Number.isInteger(id) && id > 0 ? id : null
})

/**
 * 加载景点详情。
 */
async function loadDetail() {
  try {
    const id = route.params.id

    const response = await http.get<ScenicSpotDetail>(
      `/api/scenic-spots/${id}`,
    )

    scenicSpot.value = response.data
  } catch (error: unknown) {
    // 保留 404 的业务含义，优先显示后端提供的提示。
    const fallback = getApiErrorStatus(error) === 404
      ? '景点不存在或已经下架。'
      : '景点详情加载失败，请稍后重试。'

    errorMessage.value = getApiErrorMessage(error, fallback)
  } finally {
    loading.value = false
  }
}

/**
 * 加载当前用户对当前景点的收藏状态。
 */
async function loadFavoriteStatus() {
  if (
    !authStore.isAuthenticated
    || authStore.user?.role !== 'USER'
    || currentScenicSpotId.value === null
  ) {
    favorite.value = false
    favoriteError.value = ''
    return
  }

  try {
    const response = await getFavoriteStatus(
      currentScenicSpotId.value,
    )

    favorite.value = response.data.favorite
  } catch (error: unknown) {
    favoriteError.value = getApiErrorMessage(
      error,
      '收藏状态加载失败，请稍后重试。',
    )
  }
}

/**
 * 收藏或取消收藏当前景点。
 */
async function toggleFavorite() {
  if (!authStore.isAuthenticated) {
    await router.push({
      name: 'login',
      query: {
        redirect: route.fullPath,
      },
    })

    return
  }

  if (authStore.user?.role !== 'USER') {
    return
  }

  if (currentScenicSpotId.value === null) {
    return
  }

  loadingFavorite.value = true
  favoriteError.value = ''

  try {
    if (favorite.value) {
      await removeFavorite(currentScenicSpotId.value)
      favorite.value = false
    } else {
      await addFavorite(currentScenicSpotId.value)
      favorite.value = true
    }
  } catch (error: unknown) {
    const message = getApiErrorMessage(
      error,
      favorite.value
        ? '取消收藏失败，请稍后重试。'
        : '收藏失败，请稍后重试。',
    )

    favoriteError.value = message

    if (getApiErrorStatus(error) === 409) {
      // 冲突后重新查询实际状态，不直接猜测是否已收藏。
      try {
        const response = await getFavoriteStatus(
          currentScenicSpotId.value,
        )

        favorite.value = response.data.favorite
      } catch {
        favoriteError.value = `${message}；收藏状态同步失败，请刷新页面。`
      }
    }
  } finally {
    loadingFavorite.value = false
  }
}

/**
 * 根据计划 ID 加载完整计划详情。
 * 列表接口只返回计划基本信息，
 * 选择计划后再获取 days 和 items。
 */
async function loadSelectedPlan(planId: number) {
  const requestId = ++selectedPlanRequestId

  loadingSelectedPlan.value = true
  addPlanMessage.value = ''

  // 切换目标后，不再保留上一份计划及其日期。
  selectedPlan.value = null
  selectedDayNumber.value = null

  try {
    const response = await getTravelPlan(planId)

    // 只接受最后一次选择的结果；弹窗关闭后也不再回填。
    if (
      requestId !== selectedPlanRequestId ||
      selectedPlanId.value !== planId ||
      !showAddPlanDialog.value
    ) {
      return
    }

    selectedPlan.value = response.data
    selectedDayNumber.value =
      response.data.days[0]?.dayNumber ?? null
  } catch (error: unknown) {
    // 旧请求的失败不能覆盖新请求的提示。
    if (
      requestId !== selectedPlanRequestId ||
      selectedPlanId.value !== planId ||
      !showAddPlanDialog.value
    ) {
      return
    }

    addPlanMessage.value = getApiErrorMessage(
      error,
      '计划详情加载失败，请重新选择计划或重试。',
    )
  } finally {
    // 旧请求结束时，不能关闭新请求的加载状态。
    if (requestId === selectedPlanRequestId) {
      loadingSelectedPlan.value = false
    }
  }
}

/**
 * 打开加入计划弹窗。
 */
async function openAddToPlanDialog() {
  if (!authStore.isAuthenticated) {
    await router.push({
      name: 'login',
      query: {
        redirect: route.fullPath,
      },
    })

    return
  }

  if (authStore.user?.role !== 'USER') {
    return
  }

  addPlanMessage.value = ''
  loadingPlans.value = true
  showAddPlanDialog.value = true

  try {
    const response = await getMyTravelPlans()
    myPlans.value = response.data

    if (myPlans.value.length === 0) {
      addPlanMessage.value =
        '你还没有旅游计划，请先创建一份计划。'
      return
    }

    selectedPlanId.value = myPlans.value[0].id
    await loadSelectedPlan(selectedPlanId.value)
  } catch (error: unknown) {
    addPlanMessage.value = getApiErrorMessage(
      error,
      '旅游计划加载失败，请稍后重试。',
    )
  } finally {
    loadingPlans.value = false
  }
}

/**
 * 切换目标计划。
 */
async function handlePlanChange() {
  if (selectedPlanId.value === null) {
    selectedPlan.value = null
    selectedDayNumber.value = null
    return
  }

  try {
    await loadSelectedPlan(selectedPlanId.value)
  } catch (error: unknown) {
    addPlanMessage.value = getApiErrorMessage(
      error,
      '计划详情加载失败，请稍后重试。',
    )
  }
}

/**
 * 把当前景点添加到目标日期。
 */
async function addCurrentSpotToPlan() {
  // 正在提交或加载计划列表时，不重复执行。
  if (
    addingToPlan.value ||
    loadingPlans.value ||
    loadingSelectedPlan.value
  ) return

  if (
    selectedPlan.value === null ||
    selectedPlan.value.id !== selectedPlanId.value ||
    selectedDayNumber.value === null ||
    currentScenicSpotId.value === null ||
    scenicSpot.value === null
  ) {
    // 下拉框的目标计划必须与已加载的详情一致。
    addPlanMessage.value = '请等待目标计划加载完成，并选择有效日期。'
    return
  }

  const targetDay = selectedPlan.value.days.find(
    (day) => day.dayNumber === selectedDayNumber.value,
  )

  if (!targetDay) {
    addPlanMessage.value = '目标日期不存在。'
    return
  }

  addingToPlan.value = true
  addPlanMessage.value = ''

  try {
    // 显式复制提交字段，避免修改原计划，也不提交回显专用字段。
    const days = selectedPlan.value.days.map((day) => ({
      dayNumber: day.dayNumber,
      planDate: day.planDate,
      description: day.description,
      items: day.items.map((item) => ({
        timePeriod: item.timePeriod,
        scenicSpotId: item.scenicSpotId,
        title: item.title,
        note: item.note,
        sortOrder: item.sortOrder,
      })),
    }))

    const targetDayCopy = days.find(
      (day) => day.dayNumber === targetDay.dayNumber,
    )

    if (!targetDayCopy) {
      addPlanMessage.value = '目标日期不存在。'
      return
    }

    // 只修改本次提交的副本，失败后重试不会重复累加。
    targetDayCopy.items.push({
      timePeriod: selectedTimePeriod.value,
      scenicSpotId: currentScenicSpotId.value,
      title: scenicSpot.value.name,
      note: '',
      sortOrder: targetDayCopy.items.length + 1,
    })

    await updateTravelPlan(selectedPlan.value.id, {
      planName: selectedPlan.value.planName,
      destination: selectedPlan.value.destination,
      startDate: selectedPlan.value.startDate,
      travelDays: selectedPlan.value.travelDays,
      budget: selectedPlan.value.budget,
      description: selectedPlan.value.description,
      days,
    })

    showAddPlanDialog.value = false
    showMessage('景点已加入旅游计划。')
  } catch (error: unknown) {
    addPlanMessage.value = getApiErrorMessage(
      error,
      '加入旅游计划失败，请稍后重试。',
    )
  } finally {
    addingToPlan.value = false
  }
}

onMounted(async () => {
  await loadDetail()
  await loadFavoriteStatus()
})

// 页面从缓存或浏览器返回时，重新读取收藏状态。
onActivated(() => {
  void loadFavoriteStatus()
})

// 景点 ID 变化时重新加载详情和收藏状态。
watch(
  () => route.params.id,
  async () => {
    await loadDetail()
    await loadFavoriteStatus()
  },
)
</script>

<template>
  <main class="page page--narrow">
    <RouterLink to="/" class="btn btn-accent back-button">返回</RouterLink>

    <p v-if="loading">正在加载景点详情...</p>

    <p v-else-if="errorMessage" class="error">
      {{ errorMessage }}
    </p>

    <article
      v-else-if="scenicSpot"
      class="detail-card"
    >
      <img
        v-if="scenicSpot.coverImageUrl"
        :src="scenicSpot.coverImageUrl"
        :alt="scenicSpot.name"
        class="cover-image"
      >

      <span class="city">{{ scenicSpot.city }}</span>

      <h1>{{ scenicSpot.name }}</h1>

      <p class="description">
        {{ scenicSpot.description || '暂无简介' }}
      </p>

      <!-- 仅普通用户显示加入旅游计划按钮。 -->
      <button
        v-if="authStore.isAuthenticated && authStore.user?.role === 'USER'"
        type="button"
        class="btn btn-accent"
        @click="openAddToPlanDialog"
      >
        加入我的旅游计划
      </button>

      <!-- 仅普通用户显示收藏按钮。 -->
      <button
        v-if="authStore.isAuthenticated && authStore.user?.role === 'USER'"
        type="button"
        class="btn btn-accent-secondary"
        :disabled="loadingFavorite"
        @click="toggleFavorite"
      >
        {{
          loadingFavorite
            ? '处理中...'
            : favorite
              ? '取消收藏'
              : '收藏景点'
        }}
      </button>

      <p
        v-if="favoriteError"
        class="error"
      >
        {{ favoriteError }}
      </p>

      <!-- 景点所属分类 -->
      <p
        v-if="scenicSpot.category"
        class="category-info"
      >
        所属分类：
        <strong>{{ scenicSpot.category.name }}</strong>
      </p>

      <!-- 景点标签 -->
      <div
        v-if="scenicSpot.tags.length > 0"
        class="tag-list"
      >
        <span
          v-for="tag in scenicSpot.tags"
          :key="tag.id"
          class="tag"
        >
          {{ tag.name }}
        </span>
      </div>

      <p v-if="scenicSpot.detail">
        {{ scenicSpot.detail }}
      </p>

      <dl class="info-list">
        <div v-if="scenicSpot.address">
          <dt>地址</dt>
          <dd>{{ scenicSpot.address }}</dd>
        </div>

        <div v-if="scenicSpot.openingHours">
          <dt>开放时间</dt>
          <dd>{{ scenicSpot.openingHours }}</dd>
        </div>

        <div v-if="scenicSpot.suggestedMinutes">
          <dt>推荐游玩时长</dt>
          <dd>{{ scenicSpot.suggestedMinutes }} 分钟</dd>
        </div>

        <div>
          <dt>浏览量</dt>
          <dd>{{ scenicSpot.viewCount }}</dd>
        </div>
      </dl>
    </article>

    <!-- 加入旅游计划弹窗。 -->
    <div
      v-if="showAddPlanDialog && authStore.isAuthenticated && authStore.user?.role === 'USER'"
      class="dialog-mask"
      @click.self="showAddPlanDialog = false"
    >
      <section class="dialog-card">
        <h2>加入我的旅游计划</h2>

        <p
          v-if="addPlanMessage"
          class="error"
        >
          {{ addPlanMessage }}
        </p>

        <p v-if="loadingPlans">
          正在加载旅游计划...
        </p>

        <template
          v-else-if="myPlans.length > 0"
        >
          <label>
            目标计划

            <select
              v-model="selectedPlanId"
              :disabled="addingToPlan"
              @change="handlePlanChange"
            >
              <option
                v-for="plan in myPlans"
                :key="plan.id"
                :value="plan.id"
              >
                {{ plan.planName }}
              </option>
            </select>
          </label>

          <p v-if="loadingSelectedPlan" role="status">
            正在加载计划详情…
          </p>

          <button
            v-else-if="!selectedPlan && selectedPlanId !== null"
            type="button"
            class="btn btn-accent-secondary"
            :disabled="addingToPlan"
            @click="
              selectedPlanId !== null &&
              loadSelectedPlan(selectedPlanId)
            "
          >
            重试加载
          </button>

          <label>
            第几天

            <select
              v-model="selectedDayNumber"
              :disabled="loadingSelectedPlan || !selectedPlan || addingToPlan"
            >
              <option
                v-for="day in selectedPlan?.days ?? []"
                :key="day.dayNumber"
                :value="day.dayNumber"
              >
                第 {{ day.dayNumber }} 天
              </option>
            </select>
          </label>

          <label>
            时间段

            <select
              v-model="selectedTimePeriod"
              :disabled="addingToPlan"
            >
              <option
                v-for="option in timePeriodOptions"
                :key="option.value"
                :value="option.value"
              >
                {{ option.label }}
              </option>
            </select>
          </label>

          <div class="dialog-actions">
            <button
              type="button"
              class="btn btn-accent-secondary"
              @click="showAddPlanDialog = false"
            >
              取消
            </button>

            <button
              type="button"
              class="btn btn-accent"
              :disabled="
                addingToPlan ||
                loadingSelectedPlan ||
                !selectedPlan ||
                selectedPlan.id !== selectedPlanId ||
                selectedDayNumber === null
              "
              @click="addCurrentSpotToPlan"
            >
              {{ addingToPlan ? '保存中...' : '确认加入' }}
            </button>
          </div>
        </template>

        <template
          v-else-if="myPlans.length === 0"
        >
          <div class="dialog-actions">
            <button
              type="button"
              class="btn btn-accent-secondary"
              @click="showAddPlanDialog = false"
            >
              取消
            </button>

            <button
              type="button"
              class="btn btn-accent"
              @click="
                router.push({ name: 'my-plans-create' })
              "
            >
              创建旅游计划
            </button>
          </div>
        </template>
      </section>
    </div>

    <MessageToast :message="message" variant="success" />
  </main>
</template>

<style scoped>
.detail-card {
  margin-top: 2rem;
  padding: 2rem;
  border: 1px solid var(--color-accent-border);
  border-radius: 1rem;
  background: #fff;
}

.cover-image {
  width: 100%;
  max-height: 360px;
  object-fit: cover;
  border-radius: 0.75rem;
}

.city {
  display: inline-block;
  margin-top: 1.5rem;
  color: var(--color-accent);
  font-weight: 700;
}

.description {
  font-size: 1.1rem;
}

.info-list {
  display: grid;
  gap: 1rem;
  margin-top: 2rem;
}

.info-list div {
  display: flex;
  gap: 1rem;
}

dt {
  min-width: 7rem;
  color: var(--color-accent-text-muted);
  font-weight: 700;
}

dd {
  margin: 0;
}

.category-info {
  margin: 1rem 0;
  color: var(--color-accent-text);
}

.category-info strong {
  color: var(--color-accent);
}

.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  margin: 1rem 0 1.5rem;
}

.tag {
  padding: 0.35rem 0.75rem;
  border-radius: 999px;
  background: var(--color-accent-soft);
  color: var(--color-accent);
  font-size: var(--font-size-small);
  font-weight: 600;
}

.dialog-mask {
  position: fixed;
  inset: 0;
  z-index: 20;
  display: grid;
  place-items: center;
  padding: 1.5rem;
  background: rgb(0 0 0 / 45%);
}

.dialog-card {
  width: min(100%, 430px);
  padding: 1.5rem;
  border-radius: 1rem;
  background: #fff;
  box-shadow: 0 12px 40px rgb(0 0 0 / 20%);
}

.dialog-card h2 {
  margin-top: 0;
  font-size: var(--font-size-subtitle);
}

.dialog-card label {
  display: grid;
  gap: 0.4rem;
  margin: 1rem 0;
  color: var(--color-accent-text);
  font-weight: 500;
}

.dialog-card select {
  padding: 0.6rem;
  border: 1px solid var(--color-accent-border-strong);
  border-radius: 0.5rem;
  font: inherit;
}

.dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 0.75rem;
  margin-top: 1.5rem;
}
</style>