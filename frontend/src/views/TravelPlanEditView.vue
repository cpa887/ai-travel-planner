<script setup lang="ts">
import { isCancel } from 'axios'
import { computed, onMounted, onUnmounted, ref } from 'vue'
import {
  onBeforeRouteLeave,
  onBeforeRouteUpdate,
  useRoute,
  useRouter,
} from 'vue-router'

import http from '../api/http'
import { deletePlanDraft, getPlanDraft, updatePlanDraft, type PlanDraft } from '../api/planDrafts'
import { useChatStore } from '../stores/chat'
import MessageToast from '../components/MessageToast.vue'
import { useTimedMessage } from '../composables/useTimedMessage'
import {
  createTravelPlan,
  getTravelPlan,
  updateTravelPlan,
  type PlanDay,
  type PlanItem,
  type TravelPlanForm,
} from '../api/travelPlans'
import { confirmAction } from '../utils/confirm'
import { getApiErrorMessage, getApiErrorStatus } from '../utils/apiError'
import {
  addPlanItem,
  canMoveDown,
  canMoveUp,
  movePlanItem,
  removePlanItemAt,
  resetPlanItemsOrder,
  timePeriodOptions,
  timePeriodOrder,
} from '../utils/planItems'
import type { PageResponse } from '../types/pagination'
import type { ScenicSpotOption } from '../types/scenic'

const chat = useChatStore()
const route = useRoute()
const router = useRouter()

// 与手动创建共用表单，草稿通过会话 ID 从 Python 加载。
const isAiDraft = computed(() => route.name === 'ai-draft-edit')

const conversationId = computed(() => {
  const value = route.params.conversationId
  return typeof value === 'string' ? value : ''
})

// 保存编辑开始时的版本，避免覆盖其他页面或 AI 刚更新的草稿。
const editorToken = localStorage.getItem('travel_token')
function checkDraftLogin() {
  if (editorToken && editorToken === localStorage.getItem('travel_token')) return true
  errorMessage.value = '登录状态已变化，请重新打开草稿'
  return false
}

const draftSnapshot = ref<PlanDraft | null>(null)
const draftBusy = computed(() => isAiDraft.value &&
  !!chat.sessions.get(conversationId.value)?.isGenerating)
const successMessage = ref('')

// 记录本页面正式保存成功的版本，避免同一版本重复创建计划。
const savedDraftPlan = ref<{
  conversationId: string
  draftId: string
  version: number
  planId: number
} | null>(null)

const currentDraftSaved = computed(() => {
  const saved = savedDraftPlan.value

  return saved !== null &&
    saved.conversationId === conversationId.value &&
    saved.draftId === draftSnapshot.value?.id &&
    saved.version === draftSnapshot.value?.version
})

const loading = ref(false)
const saving = ref(false)
const generatingDays = ref(false)
const loadFailed = ref(false)
const errorMessage = ref('')
const { message: successToastMessage, show: showSuccessToast } = useTimedMessage(2000)
const { message: scenicSearchErrorMessage, show: showScenicSearchError } = useTimedMessage(3000)

// 使用活动对象记录状态，排序后仍对应原来的活动。
const collapsedItems = ref(new Set<PlanItem>())

// 每次从当前表单重新收集，避免保留已删除的活动对象。
function collapseAllItems() {
  collapsedItems.value = new Set(
    form.value.days.flatMap(day => day.items),
  )
}

function toggleItemCollapsed(item: PlanItem) {
  const shouldExpand = collapsedItems.value.has(item)

  collapseAllItems()

  if (shouldExpand) {
    collapsedItems.value.delete(item)
  }
}

const form = ref<TravelPlanForm>({
  planName: '',
  destination: '',
  startDate: null,
  travelDays: 1,
  budget: null,
  description: '',
  days: [],
})

// 只切换展示日期，所有日期的编辑数据仍保存在 form.days 中。
const selectedDayNumber = ref(1)

// 减少天数后，如果原来选中的日期不存在，自动显示最后一天。
const currentDayNumber = computed(() => {
  const days = form.value.days

  if (days.some((day) => day.dayNumber === selectedDayNumber.value)) {
    return selectedDayNumber.value
  }

  return days[days.length - 1]?.dayNumber ?? 1
})

// 保留原对象引用，切换日期不会清空已经输入的内容。
const visibleDays = computed(() =>
  form.value.days.filter(
    (day) => day.dayNumber === currentDayNumber.value,
  ),
)

// null 表示尚未成功读取草稿，此时不提示未保存。
const savedDraftSnapshot = ref<string | null>(null)

/**
 * 按固定字段顺序生成快照。
 * 只比较编辑内容，忽略数据库 ID、景点名称和搜索状态。
 */
function getDraftSnapshot(): string {
  const value = form.value

  return JSON.stringify({
    planName: value.planName,
    destination: value.destination,
    startDate: value.startDate || null,
    travelDays: value.travelDays,
    budget: value.budget,
    description: value.description ?? '',
    days: value.days.map(day => ({
      dayNumber: day.dayNumber,
      planDate: day.planDate || null,
      description: day.description ?? '',
      items: day.items.map(item => ({
        timePeriod: item.timePeriod,
        scenicSpotId: item.scenicSpotId ?? null,
        title: item.title,
        note: item.note ?? '',
        sortOrder: item.sortOrder,
      })),
    })),
  })
}

const hasUnsavedDraftChanges = computed(() =>
  isAiDraft.value &&
  savedDraftSnapshot.value !== null &&
  getDraftSnapshot() !== savedDraftSnapshot.value,
)

const scenicSpots = ref<ScenicSpotOption[]>([])

// 搜索词仅用于界面展示，不提交给后端。
const scenicSearches = ref(new Map<PlanItem, string>())

interface ScenicSearchResult {
  requestId: number
  keyword: string
  records: ScenicSpotOption[]
  page: number
  pages: number
  loading: boolean
  failed: boolean
}

// 每条安排拥有独立的搜索状态，互不覆盖。
const scenicSearchResults = ref(new Map<PlanItem, ScenicSearchResult>())
let scenicSearchRequestId = 0

const editingId = computed(() => {
  const value = route.params.id

  if (typeof value !== 'string') {
    return null
  }

  const id = Number(value)
  return Number.isSafeInteger(id) && id > 0 ? id : null
})

const pageTitle = computed(() => {
  if (isAiDraft.value) return '编辑行程草稿'
  return editingId.value === null ? '创建旅游计划' : '编辑旅游计划'
})

function createEmptyDay(dayNumber: number): PlanDay {
  return {
    dayNumber,
    planDate: null,
    description: '',
    items: [],
  }
}

/**
 * 根据天数生成安排，保留已有内容。
 * 减少天数时，如果被移除的日期有内容，先提示用户。
 */
async function generateDays(): Promise<boolean> {
  if (generatingDays.value) return false

  generatingDays.value = true

  try {
    const count = Number(form.value.travelDays)

    if (!Number.isSafeInteger(count) || count <= 0) {
      errorMessage.value = '出行天数必须是大于 0 的整数'
      return false
    }

    if (isAiDraft.value && count > 7) {
      errorMessage.value = 'AI 草稿的出行天数只能为 1～7 天'
      return false
    }

    const removedDays = form.value.days.filter(
      (day) => day.dayNumber > count,
    )

    const hasContent = removedDays.some(
      (day) =>
        day.items.length > 0 ||
        Boolean(day.description?.trim()) ||
        Boolean(day.planDate),
    )

    if (hasContent) {
      const confirmed = await confirmAction(
        '减少天数会移除超出天数的日期及其行程安排，是否继续？',
        {
          title: '减少出行天数',
          confirmText: '确定减少',
          danger: true,
        },
      )

      if (!confirmed) {
        form.value.travelDays = form.value.days.length
        return false
      }
    }

    const oldDays = form.value.days

    form.value.days = Array.from({ length: count }, (_, index) => {
      const dayNumber = index + 1

      return (
        oldDays.find((day) => day.dayNumber === dayNumber) ??
        createEmptyDay(dayNumber)
      )
    })

    // 仅在确认移除日期后，清理被删除安排的搜索状态。
    removedDays.forEach((day) => {
      day.items.forEach((item) => {
        scenicSearches.value.delete(item)
        scenicSearchResults.value.delete(item)
      })
    })

    errorMessage.value = ''
    return true
  } finally {
    generatingDays.value = false
  }
}

/**
 * AI 草稿按时间段排列，同一时间段保留当前相对顺序。
 * 新增或修改时间段后，重新生成连续序号。
 */
function sortDraftItems(day: PlanDay) {
  if (!isAiDraft.value) return

  day.items.sort(
    (a, b) => timePeriodOrder[a.timePeriod] - timePeriodOrder[b.timePeriod],
  )
  resetPlanItemsOrder(day)
}

function addItem(day: PlanDay) {
  if (isAiDraft.value && day.items.length >= 8) {
    errorMessage.value = 'AI 草稿每天最多安排 8 项活动'
    return
  }

  // 先收起已有安排，新添加的安排默认展开。
  collapseAllItems()
  addPlanItem(day, {
    timePeriod: 'MORNING',
    scenicSpotId: null,
    title: '',
    note: '',
  })

  sortDraftItems(day)
}

function removeItem(day: PlanDay, itemIndex: number) {
  const item = day.items[itemIndex]

  if (item) {
    collapsedItems.value.delete(item)
    scenicSearches.value.delete(item)
    // 清除搜索结果，并阻止未完成的请求重新写入。
    scenicSearchResults.value.delete(item)
  }

  removePlanItemAt(day, itemIndex)
}

function getScenicSpotName(scenicSpotId: number | null) {
  return (
    scenicSpots.value.find((spot) => spot.id === scenicSpotId)?.name ??
    '原景点（当前列表不可用）'
  )
}

/**
 * 编辑时回显关联景点，格式与搜索选中时一致。
 */
function getScenicSpotLabel(scenicSpotId: number) {
  const spot = scenicSpots.value.find(
    (spot) => spot.id === scenicSpotId,
  )

  return spot
    ? `${spot.name}（${spot.city}）`
    : '原景点（当前列表不可用）'
}

/**
 * 读取当前安排的后端搜索结果。
 * 不再从本地缓存筛选，避免搜索范围局限于已加载景点。
 */
function searchScenicSpots(item: PlanItem) {
  const keyword = scenicSearches.value.get(item)?.trim()
  const result = scenicSearchResults.value.get(item)

  // 输入已变化或请求尚未完成时，不展示旧结果。
  if (!keyword || result?.keyword !== keyword || result.loading) {
    return []
  }

  return result.records
}

function updateScenicSearch(item: PlanItem, event: Event) {
  const input = event.target as HTMLInputElement
  const keyword = input.value

  scenicSearches.value.set(item, keyword)

  // 查询后端；清空输入时也同步清空结果，并使之前的请求失效。
  // 请求异常已在 loadScenicSearch 内处理。
  void loadScenicSearch(item, keyword)

  // 用户清空输入框时，自动清除景点关联。
  if (!keyword.trim()) {
    item.scenicSpotId = null
    scenicSearches.value.delete(item)
    return
  }

  // 用户修改已选择的景点名称时，也取消原关联。
  if (
    item.scenicSpotId !== null &&
    !keyword.includes(getScenicSpotName(item.scenicSpotId))
  ) {
    item.scenicSpotId = null
  }
}

function selectScenicSpot(
  item: PlanItem,
  spot: ScenicSpotOption,
) {
  // 只保存景点关联关系，不修改安排标题。
  item.scenicSpotId = spot.id

  // 让关联景点输入框显示已选择的景点。
  scenicSearches.value.set(
    item,
    `${spot.name}（${spot.city}）`,
  )
}

function clearScenicSpot(item: PlanItem) {
  item.scenicSpotId = null
  scenicSearches.value.delete(item)

  // 清除候选结果，同时使这条安排尚未完成的搜索请求失效。
  // 请求返回后找不到对应 requestId，就不会再写入搜索结果。
  scenicSearchResults.value.delete(item)
}

async function loadScenicSpots(keyword = '', page = 1) {
  const response = await http.get<PageResponse<ScenicSpotOption>>(
    '/api/scenic-spots',
    {
      params: {
        keyword: keyword.trim() || undefined,
        page,
        pageSize: 8,
      },
    },
  )

  // 保留已加载景点的名称，避免翻页后原有关联只能显示占位文字。
  const spotsById = new Map(
    scenicSpots.value.map((spot) => [spot.id, spot]),
  )

  for (const spot of response.data.records) {
    spotsById.set(spot.id, spot)
  }

  scenicSpots.value = [...spotsById.values()]

  // 返回当前页及分页信息，后续搜索结果直接使用这份数据。
  return response.data
}

async function loadScenicSearch(
  item: PlanItem,
  keyword: string,
  page = 1,
) {
  const normalizedKeyword = keyword.trim()
  const requestId = ++scenicSearchRequestId

  // 替换状态会使这条安排之前的请求失效。
  scenicSearchResults.value.set(item, {
    requestId,
    keyword: normalizedKeyword,
    records: [],
    page,
    pages: 0,
    loading: normalizedKeyword !== '',
    failed: false,
  })

  if (!normalizedKeyword) return

  try {
    const result = await loadScenicSpots(normalizedKeyword, page)
    const current = scenicSearchResults.value.get(item)

    // 用户可能已经输入新关键词，旧响应不能覆盖新结果。
    if (current?.requestId !== requestId) return

    current.records = result.records
    current.page = result.page
    current.pages = result.pages
  } catch (error: unknown) {
    // 保留旧请求保护，不让过期错误覆盖当前搜索。
    const current = scenicSearchResults.value.get(item)
    if (current?.requestId !== requestId) return

    current.failed = true
    showScenicSearchError(getApiErrorMessage(error, '景点搜索失败，请重试。'))
  } finally {
    const current = scenicSearchResults.value.get(item)

    // 旧请求结束时，也不能提前关闭新请求的加载状态。
    if (current?.requestId === requestId) {
      current.loading = false
    }
  }
}

/**
 * 将正式计划或 Python 草稿填入同一套表单。
 * 复制每天和每项安排，避免编辑时直接修改原始响应。
 */
function applyPlanToForm(plan: TravelPlanForm) {
  // 换入数据时清除旧搜索状态，使未完成的旧搜索响应失效。
  scenicSearches.value.clear()
  scenicSearchResults.value.clear()

  const spotsById = new Map(
    scenicSpots.value.map(spot => [spot.id, spot]),
  )

  // 从响应补齐景点名称，避免只加载列表第一页时无法回显。
  for (const day of plan.days) {
    for (const item of day.items) {
      if (
        item.scenicSpotId != null &&
        item.scenicSpotName != null &&
        item.scenicSpotCity != null
      ) {
        spotsById.set(item.scenicSpotId, {
          id: item.scenicSpotId,
          name: item.scenicSpotName,
          city: item.scenicSpotCity,
        })
      }
    }
  }

  scenicSpots.value = [...spotsById.values()]

  form.value = {
    planName: plan.planName,
    destination: plan.destination,
    startDate: plan.startDate,
    travelDays: plan.travelDays,
    budget: plan.budget,
    description: plan.description ?? '',
    days: plan.days.map(day => ({
      ...day,
      description: day.description ?? '',
      items: day.items.map(item => ({
        ...item,
        note: item.note ?? '',
        scenicSpotId: item.scenicSpotId ?? null,
      })),
    })),
  }
  collapseAllItems()
}

async function loadPlan() {
  if (isAiDraft.value) {
    if (!conversationId.value) {
      throw new Error('对话编号无效')
    }

    const id = conversationId.value
    const { data: draft } = await getPlanDraft(id)
    if (conversationId.value !== id) return
    if (!draft || draft.thread_id !== id) {
      const session = chat.sessions.get(id)
      if (!draft && session && !session.isGenerating) session.draft = null
      draftSnapshot.value = null
      loadFailed.value = true
      errorMessage.value = '当前会话没有可查看的草稿，请返回对话重新生成。'
      return
    }

    applyDraft(draft)
    return
  }

  if (route.params.id !== undefined && editingId.value === null) {
    throw new Error('计划编号无效')
  }

  if (editingId.value === null) {
    await generateDays()
    return
  }

  const response = await getTravelPlan(editingId.value)
  applyPlanToForm(response.data)

  // 正式计划继续沿用原来的补齐日期规则。
  await generateDays()
}

function applyDraft(draft: PlanDraft) {
  if (draft.thread_id !== conversationId.value) return
  draftSnapshot.value = draft
  applyPlanToForm({ ...draft.content, budget: Number(draft.content.budget) })
  savedDraftSnapshot.value = getDraftSnapshot()
  const session = chat.sessions.get(draft.thread_id)
  if (session && !session.isGenerating) session.draft = draft
}

function draftError(error: unknown, fallback: string) {
  return getApiErrorStatus(error) === 409
    ? '草稿已更新，请先保留本地修改，再重新读取最新草稿。'
    : getApiErrorMessage(error, fallback)
}

/**
 * 重新读取当前会话的最新草稿。
 * 有本地修改时先确认；读取失败时保留当前表单和快照。
 */
async function reloadDraft() {
  if (
    !isAiDraft.value ||
    loading.value ||
    saving.value ||
    generatingDays.value
  ) {
    return
  }

  if (hasUnsavedDraftChanges.value) {
    const confirmed = await confirmAction(
      '重新读取会丢弃尚未保存的修改，是否继续？',
      {
        title: '重新读取草稿',
        confirmText: '放弃修改并读取',
        danger: true,
      },
    )

    if (!confirmed) return
  }

  loading.value = true
  errorMessage.value = ''
  successMessage.value = ''

  try {
    // 复用已有读取逻辑，同时更新表单、版本和保存快照。
    if (loadFailed.value) await loadScenicSpots()
    await loadPlan()
    if (!draftSnapshot.value) return
    loadFailed.value = false
    showSuccessToast('已读取最新草稿')
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(
      error,
      '读取草稿失败，请稍后重试。',
    )
  } finally {
    loading.value = false
  }
}

async function savePlan() {
  if (draftBusy.value) return
  if (saving.value || generatingDays.value || loadFailed.value) {
    return
  }

  errorMessage.value = ''
  successMessage.value = ''

  if (!form.value.planName.trim()) {
    errorMessage.value = '请输入计划名称'
    return
  }

  if (!form.value.destination.trim()) {
    errorMessage.value = '请输入目的地'
    return
  }

  if (!(await generateDays())) {
    return
  }

  // 数字输入框清空时可能产生空字符串，提交前统一转成 null。
  const budgetText = String(form.value.budget ?? '').trim()
  const budget = budgetText === '' ? null : Number(budgetText)

  if (budget !== null && (!Number.isFinite(budget) || budget < 0)) {
    errorMessage.value = '预算必须为大于或等于 0 的金额'
    return
  }

  if (isAiDraft.value && budget === null) {
    errorMessage.value = '请填写 AI 草稿的总预算，允许填写 0'
    return
  }

  for (const day of form.value.days) {
    if (
      isAiDraft.value &&
      (day.items.length < 1 || day.items.length > 8)
    ) {
      errorMessage.value = `第 ${day.dayNumber} 天需要保留 1～8 项安排`
      return
    }

    const untitledItem = day.items.find((item) => !item.title.trim())

    if (untitledItem) {
      selectedDayNumber.value = day.dayNumber
      collapseAllItems()
      collapsedItems.value.delete(untitledItem)
      errorMessage.value = `请填写第 ${day.dayNumber} 天所有安排的标题`
      return
    }
  }

  // 明确组装请求，避免把搜索词等界面状态传给后端。
  const payload: TravelPlanForm = {
    planName: form.value.planName.trim(),
    destination: form.value.destination.trim(),
    startDate: form.value.startDate || null,
    travelDays: Number(form.value.travelDays),
    budget,
    description: form.value.description.trim(),
    days: form.value.days.map((day) => ({
      dayNumber: day.dayNumber,
      planDate: day.planDate || null,
      description: day.description.trim(),
      items: day.items.map((item, index) => ({
        timePeriod: item.timePeriod,
        scenicSpotId: item.scenicSpotId,
        title: item.title.trim(),
        note: item.note.trim(),
        sortOrder: index + 1,
      })),
    })),
  }

  saving.value = true

  try {
    if (isAiDraft.value) {
      const draft = draftSnapshot.value
      if (!draft || draft.thread_id !== conversationId.value || budget === null || draftBusy.value) {
        errorMessage.value = '请先重新读取草稿'
        return
      }
      const response = await updatePlanDraft(draft, { ...payload, budget })
      applyDraft(response.data)
      showSuccessToast('修改已保存到临时草稿，尚未保存为我的旅游计划')

      // 草稿保存到此结束，不继续执行 MySQL 创建和页面跳转。
      return
    }

    if (editingId.value === null) {
      await createTravelPlan(payload)
    } else {
      await updateTravelPlan(editingId.value, payload)
    }

    await router.push({ name: 'my-plans' })
  } catch (error: unknown) {
    errorMessage.value = isAiDraft.value
      ? draftError(error, '草稿保存失败，请检查填写内容后重试')
      : getApiErrorMessage(error, '保存失败，请检查填写内容后重试')
  } finally {
    saving.value = false
  }
}

/**
 * 正式保存前核对草稿版本，再复用手动创建接口。
 */
async function saveDraftAsPlan() {
  if (
    !isAiDraft.value ||
    loading.value ||
    saving.value ||
    generatingDays.value ||
    loadFailed.value
  ) {
    return
  }

  errorMessage.value = ''
  successMessage.value = ''

  // 防止用户误以为尚未保存到草稿的表单内容也会正式保存。
  if (hasUnsavedDraftChanges.value) {
    errorMessage.value = '请先点击“保存修改”，再保存为我的旅游计划。'
    return
  }

  if (currentDraftSaved.value) {
    showSuccessToast('当前版本已保存，无需重复操作')
    return
  }

  const id = conversationId.value
  const draft = draftSnapshot.value

  if (!draft || draft.thread_id !== id || draftBusy.value || savedDraftSnapshot.value === null) {
    errorMessage.value = '请先重新读取草稿。'
    return
  }

  // 共用保存状态，阻止重复点击、同时编辑和站内离开。
  saving.value = true

  try {
    // 两次请求之间可能发生退出登录或切换账号。
    if (!checkDraftLogin() || !editorToken) return
    const { data: latest } = await getPlanDraft(id)
    if (!checkDraftLogin()) return
    if (!latest || latest.thread_id !== id || latest.id !== draft.id || latest.version !== draft.version) {
      errorMessage.value = '草稿已更新或删除，请重新读取后再保存。'
      return
    }
    const content = latest.content
    const response = await createTravelPlan({
      ...content,
      budget: Number(content.budget),
      days: content.days.map(day => ({
        ...day,
        items: day.items.map(({ timePeriod, scenicSpotId, title, note, sortOrder }) =>
          ({ timePeriod, scenicSpotId, title, note, sortOrder })),
      })),
    }, editorToken)

    savedDraftPlan.value = {
      conversationId: id,
      draftId: draft.id,
      version: draft.version,
      planId: response.data.id,
    }

    showSuccessToast('已保存为我的旅游计划')

  } catch (error: unknown) {
    if (isCancel(error)) {
      errorMessage.value = '登录状态已变化，请重新打开草稿'
      return
    }
    errorMessage.value =
      `${getApiErrorMessage(error, '正式保存失败')}。` +
      '若发生超时或网络中断，请先查看“我的旅游计划”，确认是否已保存。'
  } finally {
    saving.value = false
  }
}

/**
 * 删除当前临时草稿。
 * 删除成功后清除编辑快照，返回对话时不再提示未保存。
 */
async function removeCurrentDraft() {
  if (
    !isAiDraft.value ||
    loading.value ||
    saving.value ||
    generatingDays.value ||
    loadFailed.value
  ) {
    return
  }

  const id = conversationId.value
  const draft = draftSnapshot.value
  if (!draft || draft.thread_id !== id || draftBusy.value || savedDraftSnapshot.value === null) return

  // 确认期间也锁定表单，避免同时保存或重复点击删除。
  saving.value = true
  errorMessage.value = ''
  successMessage.value = ''

  let deleted = false

  try {
    const confirmed = await confirmAction(
      '确定删除当前草稿吗？本页未保存的修改也会丢弃。' +
      '聊天消息、已识别的旅行需求和已保存的旅游计划都会保留。',
      {
        title: '删除当前草稿',
        confirmText: '删除草稿',
        danger: true,
      },
    )

    if (!confirmed) return

    await deletePlanDraft(draft)
    const session = chat.sessions.get(id)
    if (session?.draft?.id === draft.id) session.draft = null
    draftSnapshot.value = null
    savedDraftSnapshot.value = null
    loadFailed.value = true
    successMessage.value = '当前草稿已删除，可以返回对话继续咨询或重新生成。'
    deleted = true
  } catch (error: unknown) {
    // 删除失败时保留表单和快照，版本冲突时可重新读取。
    errorMessage.value = draftError(
      error,
      '删除草稿失败，请重新读取后重试。',
    )
  } finally {
    saving.value = false
  }

  // 必须在解除操作锁之后跳转，否则会被自己的离开守卫拦住。
  if (deleted) {
    await backToPreviousPage()
  }
}

/**
 * 草稿返回原对话，普通计划返回计划列表。
 * 未保存提醒由路由守卫统一处理，避免重复弹窗。
 */
function backToPreviousPage() {
  if (isAiDraft.value) {
    return router.push({
      name: 'ai-planner',
      query: { conversationId: conversationId.value },
    })
  }

  return router.push({ name: 'my-plans' })
}

/**
 * 返回按钮、浏览器后退和站内路由跳转共用此检查。
 */
async function confirmLeaveDraft(): Promise<boolean> {
  if (!isAiDraft.value) return true

  // 读取或提交期间暂不离开，避免操作未完成时切换页面。
  if (loading.value || saving.value || generatingDays.value) {
    errorMessage.value = '当前操作尚未完成，请稍后再离开'
    return false
  }

  if (!hasUnsavedDraftChanges.value) return true

  return confirmAction(
    '草稿存在未保存修改，离开后这些修改将丢失，是否继续？',
    {
      title: '未保存修改',
      confirmText: '放弃修改并离开',
      danger: true,
    },
  )
}

onBeforeRouteLeave(() => confirmLeaveDraft())

// 同一组件切换到其他计划或对话时，也需要检查。
onBeforeRouteUpdate((to, from) => {
  if (to.path === from.path) return true
  return confirmLeaveDraft()
})

/**
 * 刷新或关闭页面时使用浏览器原生提醒。
 * 浏览器决定提示文字，不能使用自定义弹窗替代。
 */
function handleBeforeUnload(event: BeforeUnloadEvent) {
  if (!hasUnsavedDraftChanges.value) return

  event.preventDefault()
  event.returnValue = ''
}

onMounted(async () => {
  window.addEventListener('beforeunload', handleBeforeUnload)
  loading.value = true

  try {
    await Promise.all([loadScenicSpots(), loadPlan()])
  } catch (error: unknown) {
    // 初始化失败时继续禁止编辑，避免保存不完整的数据。
    loadFailed.value = true
    errorMessage.value = getApiErrorMessage(
      error,
      '页面数据加载失败，请刷新页面重试',
    )
  } finally {
    loading.value = false
  }
})

onUnmounted(() => {
  window.removeEventListener('beforeunload', handleBeforeUnload)

  // 释放每条安排的搜索状态。
  // 未完成的搜索请求找不到对应 requestId 后，会忽略返回结果。
  scenicSearchResults.value.clear()
  scenicSearches.value.clear()
})
</script>

<template>
  <main class="edit-page travel-plan-editor">
    <header class="editor-heading editor-heading--plan">
      <button
        class="btn btn-accent-secondary"
        type="button"
        @click="backToPreviousPage"
      >
        <span aria-hidden="true">←</span>
        <span>{{ isAiDraft ? '返回对话' : '返回我的计划' }}</span>
      </button>

      <div class="editor-title">
        <h1>{{ pageTitle }}</h1>
        <p>从目的地到每日安排，按自己的节奏规划旅行。</p>
      </div>
    </header>

    <p v-if="loading" class="state-message">正在加载...</p>

    <template v-else>
      <p v-if="errorMessage" class="error-message" role="alert">
        {{ errorMessage }}
      </p>

      <p v-if="successMessage" role="status">
        {{ successMessage }}
      </p>

      <button v-if="loadFailed && isAiDraft" type="button" class="btn btn-secondary"
        :disabled="draftBusy" @click="reloadDraft">重新读取草稿</button>
      <form
        v-if="!loadFailed"
        @submit.prevent="savePlan"
      >
        <!-- 保存期间禁用编辑，避免重复提交或修改正在提交的数据。 -->
        <fieldset
          class="form-fields"
          :disabled="saving || generatingDays || draftBusy"
        >
          <section class="form-section basic-info">
            <h2>基本信息</h2>

            <label>
              <span>计划名称<span class="required-mark" aria-hidden="true">*</span></span>
              <input
                v-model="form.planName"
                type="text"
                maxlength="100"
                placeholder="例如：杭州三日游"
                required
              >
            </label>

            <label>
              <span>目的地<span class="required-mark" aria-hidden="true">*</span></span>
              <input
                v-model="form.destination"
                type="text"
                maxlength="100"
                placeholder="例如：杭州"
                required
              >
            </label>

            <div class="form-row">
              <label>
                开始日期
                <input v-model="form.startDate" type="date">
              </label>

              <label>
                <span>出行天数<span class="required-mark" aria-hidden="true">*</span></span>
                <input
                  v-model.number="form.travelDays"
                  type="number"
                  min="1"
                  :max="isAiDraft ? 7 : undefined"
                  step="1"
                  required
                  @change="generateDays"
                >
              </label>

              <label>
                预算（元）
                <div class="budget-input">
                  <button
                    type="button"
                    @click="form.budget = Math.max(0, Number(form.budget || 0) - 1000)"
                  >
                    −1000
                  </button>

                  <input
                    v-model.number="form.budget"
                    class="budget-amount"
                    type="number"
                    min="0"
                    step="0.01"
                    placeholder="可选"
                  >

                  <button
                    type="button"
                    @click="form.budget = Number(form.budget || 0) + 1000"
                  >
                    +1000
                  </button>
                </div>
              </label>
            </div>

            <label class="basic-notes">
              备注
              <textarea
                v-model="form.description"
                rows="3"
                maxlength="2000"
                placeholder="填写旅行节奏、注意事项等"
              />
            </label>
          </section>

          <section class="form-section">
            <div class="section-title-row">
              <div>
                <h2>每日安排</h2>
                <p class="section-hint">
                  可以搜索关联景点，也可以直接填写自定义活动。
                </p>
              </div>

            </div>

            <nav class="day-switcher" aria-label="选择要编辑的日期">
              <button
                v-for="day in form.days"
                :key="day.dayNumber"
                type="button"
                class="day-switcher-button"
                :class="{ 'is-active': day.dayNumber === currentDayNumber }"
                :aria-pressed="day.dayNumber === currentDayNumber"
                @click="selectedDayNumber = day.dayNumber"
              >
                第 {{ day.dayNumber }} 天
              </button>
            </nav>
            <article
              v-for="day in visibleDays"
              :key="day.dayNumber"
              class="day-card"
            >
              <div class="day-title">
                <h3 class="day-badge">
                  第 {{ day.dayNumber }} 天
                </h3>

                <label class="day-date">
                  <span>当天日期</span>
                  <input v-model="day.planDate" type="date">
                </label>
              </div>

              <!-- 长说明自动换行，也可以拖动右下角展开查看。 -->
              <textarea
                v-model="day.description"
                class="day-description"
                rows="3"
                maxlength="1000"
                :aria-label="`第 ${day.dayNumber} 天的安排说明`"
                placeholder="当天安排说明，可选"
              />

              <p v-if="day.items.length === 0" class="empty-day">
                暂无安排，添加景点、午餐或自由活动。
              </p>

              <div
                v-for="(item, itemIndex) in day.items"
                :key="itemIndex"
                class="item-card"
                :class="{ 'is-collapsed': collapsedItems.has(item) }"
                :data-period="item.timePeriod"
              >
                <div class="item-heading">
                  <strong class="period-heading">
                    {{
                      timePeriodOptions.find(
                        option => option.value === item.timePeriod,
                      )?.label || '待安排'
                    }}
                    <span>· {{ item.title || `安排 ${itemIndex + 1}` }}</span>
                  </strong>
                    <button
                    type="button"
                    class="btn btn-accent-secondary small-button"
                    :aria-expanded="!collapsedItems.has(item)"
                    @click="toggleItemCollapsed(item)"
                  >
                    {{ collapsedItems.has(item) ? '展开编辑' : '收起' }}
                  </button>
                </div>

                <div
                  v-if="!collapsedItems.has(item)"
                  class="item-editor"
                >
                  <div class="item-row">
                  <label>
                    时间段
                    <select
                      v-model="item.timePeriod"
                      @change="sortDraftItems(day)"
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

                  <div class="scenic-picker">
                    <span class="field-label">关联景点（可选）</span>

                    <div class="scenic-search-row">
                      <input
                        :value="
                          scenicSearches.get(item) ??
                          (item.scenicSpotId !== null
                            ? getScenicSpotLabel(item.scenicSpotId)
                            : '')
                        "
                        type="search"
                        aria-label="搜索关联景点"
                        placeholder="输入景点名称或城市搜索"
                        @input="updateScenicSearch(item, $event)"
                      >

                      <button
                        v-if="item.scenicSpotId != null"
                        type="button"
                        class="btn btn-secondary"
                        @click="clearScenicSpot(item)"
                      >
                        取消关联
                      </button>
                    </div>

                    <!-- 每条安排单独展示搜索状态，不影响其他安排。 -->
                    <div
                      v-if="
                        item.scenicSpotId === null &&
                        scenicSearches.get(item)?.trim()
                      "
                      aria-live="polite"
                    >
                      <p
                        v-if="scenicSearchResults.get(item)?.loading"
                        class="search-hint"
                      >
                        正在搜索景点…
                      </p>

                      <div v-else-if="scenicSearchResults.get(item)?.failed">
                        <button
                          type="button"
                          class="btn btn-secondary"
                          @click="
                            loadScenicSearch(
                              item,
                              scenicSearches.get(item) ?? '',
                              scenicSearchResults.get(item)?.page ?? 1,
                            )
                          "
                        >
                          重试搜索
                        </button>
                      </div>

                      <p
                        v-else-if="
                          scenicSearchResults.get(item) &&
                          searchScenicSpots(item).length === 0
                        "
                        class="search-hint"
                      >
                        当前页没有匹配的上架景点，请更换关键词。
                      </p>
                    </div>

                    <div
                      v-if="
                        item.scenicSpotId === null &&
                        scenicSearches.get(item)?.trim() &&
                        searchScenicSpots(item).length > 0
                      "
                      class="scenic-results"
                    >
                      <button
                        v-for="spot in searchScenicSpots(item)"
                        :key="spot.id"
                        type="button"
                        class="scenic-result"
                        @click="selectScenicSpot(item, spot)"
                      >
                        <span>{{ spot.name }}</span>
                        <small>{{ spot.city }}</small>
                      </button>

                      <small class="search-hint">
                        每页最多展示 8 条，可翻页或输入更具体的关键词。
                      </small>
                    </div>

                    <!-- 翻页沿用本次搜索词，只更新当前安排的候选景点。 -->
                    <div
                      v-if="
                        item.scenicSpotId === null &&
                        scenicSearches.get(item)?.trim() &&
                        !scenicSearchResults.get(item)?.loading &&
                        (scenicSearchResults.get(item)?.pages ?? 0) > 1
                      "
                      class="scenic-search-row"
                    >
                      <button
                        type="button"
                        class="btn btn-secondary"
                        :disabled="
                          (scenicSearchResults.get(item)?.page ?? 1) <= 1
                        "
                        @click="
                          loadScenicSearch(
                            item,
                            scenicSearchResults.get(item)?.keyword ?? '',
                            (scenicSearchResults.get(item)?.page ?? 1) - 1,
                          )
                        "
                      >
                        上一页
                      </button>

                      <span class="search-hint">
                        第 {{ scenicSearchResults.get(item)?.page }} /
                        {{ scenicSearchResults.get(item)?.pages }} 页
                      </span>

                      <button
                        type="button"
                        class="btn btn-secondary"
                        :disabled="
                          (scenicSearchResults.get(item)?.page ?? 1) >=
                          (scenicSearchResults.get(item)?.pages ?? 0)
                        "
                        @click="
                          loadScenicSearch(
                            item,
                            scenicSearchResults.get(item)?.keyword ?? '',
                            (scenicSearchResults.get(item)?.page ?? 1) + 1,
                          )
                        "
                      >
                        下一页
                      </button>
                    </div>
                  </div>
                </div>

                <p v-if="item.scenicSpotId === null" class="association-hint">
                  可自由填写午餐、休息、交通等安排。
                </p>

                <label>
                  <span>安排标题<span class="required-mark" aria-hidden="true">*</span></span>
                  <input
                    v-model="item.title"
                    type="text"
                    maxlength="200"
                    placeholder="例如：西湖游览、午餐、自由活动"
                    required
                  >
                </label>

                <label>
                  安排备注
                  <textarea
                    v-model="item.note"
                    rows="3"
                    maxlength="1000"
                    placeholder="填写具体安排或注意事项，可选"
                  />
                </label>

                <div class="item-actions">
                  <button
                    class="btn btn-secondary small-button"
                    type="button"
                    :disabled="!canMoveUp(day, itemIndex)"
                    @click="movePlanItem(day, itemIndex, -1)"
                  >
                    上移
                  </button>

                  <button
                    class="btn btn-secondary small-button"
                    type="button"
                    :disabled="!canMoveDown(day, itemIndex)"
                    @click="movePlanItem(day, itemIndex, 1)"
                  >
                    下移
                  </button>

                  <button
                    class="btn btn-danger small-button"
                    type="button"
                    @click="removeItem(day, itemIndex)"
                  >
                    删除安排
                  </button>
                </div>
                </div><!-- item-editor -->
              </div>

              <button
                class="btn btn-secondary"
                type="button"
                @click="addItem(day)"
              >
                + 添加安排
              </button>
            </article>
          </section>

          <p v-if="isAiDraft" class="section-hint">
            {{ hasUnsavedDraftChanges ? '有未保存的修改，请先保存修改。' : '保存修改只更新草稿，保存为我的旅游计划后可在我的计划中查看。' }}
          </p>
          <div class="form-actions">
            <button v-if="isAiDraft" type="button" class="btn btn-secondary" @click="reloadDraft">
              重新读取草稿
            </button>
            <button
              v-if="!isAiDraft"
              class="btn btn-secondary"
              type="button"
              @click="backToPreviousPage"
            >
              取消
            </button>

            <button
              v-if="isAiDraft"
              class="btn btn-danger"
              type="button"
              :disabled="saving || generatingDays"
              @click="removeCurrentDraft"
            >
              删除当前草稿
            </button>

            <button
              class="btn"
              :class="isAiDraft ? 'btn-accent-secondary' : 'btn-accent'"
              type="submit"
              :disabled="saving"
            >
              {{ saving ? '保存中...' : isAiDraft ? '保存修改' : '保存整份计划' }}
            </button>

            <!-- type="button" 避免触发表单的“保存修改”。 -->
            <button
              v-if="isAiDraft && !currentDraftSaved"
              class="btn btn-accent"
              type="button"
              :disabled="saving || generatingDays"
              @click="saveDraftAsPlan"
            >
              保存为我的旅游计划
            </button>

            <button
              v-if="isAiDraft && currentDraftSaved"
              class="btn btn-accent"
              type="button"
              @click="router.push({
                name: 'my-plans-edit',
                params: { id: savedDraftPlan!.planId },
              })"
            >
              查看已保存的计划
            </button>
          </div>
        </fieldset>
      </form>
    </template>

    <MessageToast :message="successToastMessage" variant="primary" />
    <MessageToast :message="scenicSearchErrorMessage" variant="danger" />
  </main>
</template>

<style scoped src="./TravelPlanEditView.css"></style>
