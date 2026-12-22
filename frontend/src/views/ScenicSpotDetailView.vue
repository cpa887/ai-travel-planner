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
import { ElImage } from 'element-plus'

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
import AppHeader from '../components/AppHeader.vue'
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
  // 每次请求重新进入加载状态，清除上一次失败提示。
  loading.value = true
  errorMessage.value = ''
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

/** 用户主动重试详情，成功后同步收藏状态。 */
async function retryDetail() {
  if (loading.value) return

  await loadDetail()

  if (!errorMessage.value) {
    favoriteError.value = ''
    await loadFavoriteStatus()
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
  <main class="page scenic-detail-page">
    <AppHeader />
    <RouterLink to="/" class="detail-back-link">
      <span aria-hidden="true">←</span>
      <span>返回景点列表</span>
    </RouterLink>

    <div v-if="loading" class="detail-state collection-state" role="status">
      <strong>正在准备目的地信息</strong>
      <p>景点介绍与游玩信息加载中，请稍候。</p>
    </div>

    <div
      v-else-if="errorMessage"
      class="detail-state collection-state detail-state--error"
      role="alert"
    >
      <strong>暂时无法展示景点详情</strong>
      <p>{{ errorMessage }}</p>

      <button
        type="button"
        class="btn btn-accent"
        :disabled="loading"
        @click="retryDetail"
      >
        重新加载
      </button>

      <RouterLink to="/" class="btn btn-accent-secondary">
        返回探索其他景点
      </RouterLink>
    </div>

    <article
      v-else-if="scenicSpot"
      class="detail-card"
    >
      <div class="detail-hero portal-panel">
      <ElImage
        class="cover-image"
        :src="scenicSpot.coverImageUrl || ''"
        :alt="scenicSpot.name"
        fit="cover"
      >
        <template #placeholder>
          <div class="detail-cover-placeholder" role="status">
            正在加载景点图片…
          </div>
        </template>

        <template #error>
          <div class="detail-cover-placeholder">
            <span class="placeholder-title">风景，待你亲自发现</span>
            <span>暂无可展示的景点图片</span>
          </div>
        </template>
      </ElImage>
      <div class="detail-overview">
      <span class="city location-tag">{{ scenicSpot.city }}</span>

      <h1>{{ scenicSpot.name }}</h1>

      <p class="description">
        {{ scenicSpot.description || '暂无简介' }}
      </p>

      <!-- 保留普通用户权限，统一管理操作区的间距和换行。 -->
      <div
        v-if="authStore.isAuthenticated && authStore.user?.role === 'USER'"
        class="detail-actions"
      >
        <button
          type="button"
          class="btn btn-accent"
          @click="openAddToPlanDialog"
        >
          加入我的旅游计划
        </button>

        <button
          type="button"
          class="btn btn-accent-secondary favorite-button"
          :class="{ 'is-favorite': favorite }"
          :aria-pressed="favorite"
          :disabled="loadingFavorite"
          @click="toggleFavorite"
        >
          <span aria-hidden="true">{{ favorite ? '★' : '☆' }}</span>
          {{
            loadingFavorite
              ? '处理中...'
              : favorite
                ? '已收藏 · 取消'
                : '收藏景点'
          }}
        </button>
      </div>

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
      </div><!-- detail-overview -->
      </div><!-- detail-hero -->
      <div class="detail-information portal-panel">
      <section
        v-if="scenicSpot.detail"
        class="detail-introduction"
        aria-labelledby="introduction-title"
      >
        <h2 id="introduction-title">关于这个目的地</h2>
        <p>{{ scenicSpot.detail }}</p>
      </section>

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
      </div><!-- detail-information -->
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
  margin-top: var(--space-3);
  border-radius: var(--radius-card);
  overflow-wrap: anywhere;
  padding: 0;
  border: none;
  background: none;
  box-shadow: none;
}

.cover-image {
  display: block;
}

.city {
  margin-top: 0;
}

.detail-card h1 {
  color: var(--color-text);
  margin: var(--space-3) 0;
  font-size: var(--font-size-title);
  line-height: 1.35;
}

.description {
  max-width: 48rem;
  margin: 0 0 var(--space-4);
  color: var(--color-text-secondary);
  font-size: var(--font-size-body);
  line-height: 1.8;
}

/* 实用信息集中展示，与上方介绍内容分区。 */
.info-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-6);
  margin: 0;
  padding: 0;
  border: none;
  border-radius: 0;
  background: none;
}

.info-list > div {
  display: grid;
  align-content: start;
  gap: var(--space-2);
  min-width: 0;
}

.info-list dt {
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
  font-weight: 500;
}

.info-list dd {
  margin: 0;
  color: var(--color-text);
  font-size: var(--font-size-body);
  line-height: 1.7;
  overflow-wrap: anywhere;
  white-space: pre-line;
}

@media (max-width: 600px) {
  .info-list {
    grid-template-columns: 1fr;
    gap: var(--space-4);
  }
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
  background: var(--color-modal-backdrop);
}

.dialog-card {
  width: min(100%, 430px);
  padding: 1.5rem;
  border-radius: 1rem;
  background: var(--color-surface);
  box-shadow: var(--shadow-modal);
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

/* 与首页保持相同的容器宽度，让公共顶栏位置一致。 */
.scenic-detail-page {
  width: min(
    calc(100% - var(--page-gutter) - var(--page-gutter)),
    var(--container-width)
  );
  padding-block: var(--space-8) var(--space-12);
}

.detail-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

.favorite-button {
  gap: var(--space-2);
}

/* 收藏成功后使用暖色强调，同时保留文字和星形状态。 */
.favorite-button.is-favorite {
  border-color: var(--color-travel-border);
  background: var(--color-travel-soft);
  color: var(--color-travel);
}

.favorite-button.is-favorite:hover:not(:disabled) {
  border-color: var(--color-travel);
  background: var(--color-travel-soft);
}

/* 图片缺失或加载失败时保留封面空间，避免页面突然跳动。 */
.detail-cover-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-3);
  width: 100%;
  height: 100%;
  padding: var(--space-6);
  background: var(--color-accent-soft);
  color: var(--color-accent-text-muted);
  font-size: var(--font-size-small);
  text-align: center;
}

.placeholder-title {
  color: var(--color-accent-text);
  font-size: var(--font-size-subtitle);
  font-weight: 600;
}

/* 长介绍限制阅读宽度，并保留后台录入的换行。 */
.detail-introduction {
  margin-top: var(--space-8);
  padding-top: var(--space-6);
  border-top: 1px solid var(--color-border);
  margin: 0;
  padding: 0;
  border: none;
  background: none;
  box-shadow: none;
}

.detail-introduction h2 {
  margin: 0 0 var(--space-4);
  color: var(--color-text);
  font-size: var(--font-size-subtitle);
  font-weight: 600;
  line-height: 1.4;
}

.detail-introduction p {
  max-width: 52rem;
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-body);
  line-height: 1.9;
  white-space: pre-line;
  overflow-wrap: anywhere;
}

.detail-state {
  min-height: 280px;
  margin-top: var(--space-6);
  padding: var(--space-8) var(--space-6);
}

.detail-state p {
  color: var(--color-text-secondary);
}

.detail-state--error {
  background: var(--color-danger-soft);
}

.detail-state--error p {
  color: var(--color-danger);
}

/* 上方形成完整的目的地概览，下方保留独立内容卡片。 */
.detail-hero {
  position: relative;
  min-height: 360px;
  display: grid;
  grid-template-columns: minmax(0, 36fr) minmax(0, 64fr);
  overflow: hidden;
}

.detail-overview {
  grid-column: 1;
  grid-row: 1;
  align-self: center;
  min-width: 0;
  padding: var(--space-8);
}

/* 图片脱离网格高度计算，只填满右侧区域。 */
.detail-hero > .cover-image {
  position: absolute;
  inset: 0 0 0 auto;
  width: 64%;
  height: 100%;
  min-height: 0;
  border-radius: 0;
}

/* 介绍与实用信息共用一个外框。 */
.detail-information {
  margin-top: var(--space-6);
  padding: var(--space-6);
}

/* 有介绍时用细线分隔；没有介绍时不留空白。 */
.detail-information .detail-introduction + .info-list {
  margin-top: var(--space-6);
  padding-top: var(--space-6);
  border-top: 1px solid var(--color-portal-border);
}

@media (max-width: 800px) {
  .detail-hero {
    grid-template-columns: minmax(0, 1fr);
  }

  .detail-hero > .cover-image {
    position: relative;
    inset: auto;
    grid-column: 1;
    grid-row: 2;
    width: 100%;
    height: 260px;
    min-height: 0;
  }

  .detail-overview {
    grid-column: 1;
    grid-row: 1;
    padding: var(--space-6);
  }
}

@media (max-width: 600px) {
  .detail-overview,
  .detail-information {
    padding: var(--space-4);
  }
}

/* 轻量返回入口，不添加按钮底框。 */
.detail-back-link {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  padding-block: var(--space-2);
  color: var(--color-accent-text);
  font-size: var(--font-size-small);
  font-weight: 500;
  line-height: 1.6;
  text-decoration: none;
}

.detail-back-link:hover {
  color: var(--color-accent-hover);
  text-decoration: none;
}

/* 悬停时只给文字加下划线。 */
.detail-back-link:hover > span:last-child {
  text-decoration: underline;
  text-underline-offset: 4px;
}

.detail-back-link:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 4px;
  border-radius: var(--radius-control);
}
</style>