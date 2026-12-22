<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElDialog, ElImage } from 'element-plus'

import http from '../api/http'
import PaginationBar from '../components/PaginationBar.vue'
import MessageToast from '../components/MessageToast.vue'
import AdminLayout from '../components/AdminLayout.vue'
import { usePagedList } from '../composables/usePagedList'
import { useTimedMessage } from '../composables/useTimedMessage'
import type { PageResponse } from '../types/pagination'
import type {
  AdminScenicSpot,
  ScenicCategoryOption,
  ScenicSpotForm,
  ScenicTagOption,
} from '../types/scenic'
import { confirmAction } from '../utils/confirm'
import { getApiErrorMessage } from '../utils/apiError'

const searchCity = ref('')
const searchKeyword = ref('')
// 列表刷新和翻页使用已提交条件，避免未查询的输入影响结果。
const appliedCity = ref('')
const appliedKeyword = ref('')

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
} = usePagedList<AdminScenicSpot>(
  async (page, pageSize) => {
    const response =
      await http.get<PageResponse<AdminScenicSpot>>(
        '/api/admin/scenic-spots',
        {
          params: {
            page,
            pageSize,
            city: appliedCity.value || undefined,
            keyword: appliedKeyword.value || undefined,
          },
        },
      )

    return response.data
  },
  '管理员景点列表加载失败',
)

// 分类下拉选项
const categories = ref<ScenicCategoryOption[]>([])
// 标签多选选项
const tags = ref<ScenicTagOption[]>([])
const saving = ref(false)
// 加载成功且结果为空，与加载失败是不同状态。
const classificationOptionsReady = ref(false)
// 新增表单没有旧绑定，默认可用；编辑时必须等待绑定加载成功。
const classificationBindingsReady = ref(true)
let classificationRequestId = 0
const editingId = ref<number | null>(null)
// 新增与编辑共用同一个弹窗。
const formVisible = ref(false)

// 沿用现有变量和方法名，统一管理提示计时及页面卸载清理。
const {
  message: successMessage,
  show: showSuccess,
} = useTimedMessage(2000)

const form = reactive<ScenicSpotForm>({
  name: '',
  city: '',
  description: '',
  detail: '',
  address: '',
  openingHours: '',
  suggestedMinutes: null,
  coverImageUrl: '',
  // 默认没有分类
  categoryId: null,
  // 默认没有标签
  tagIds: [],
})

/**
 * 查询条件变化时，从第一页重新查询。
 */
function reloadFromFirstPage() {
  if (loading.value) return
  appliedCity.value = searchCity.value.trim()
  appliedKeyword.value = searchKeyword.value.trim()

  page.value = 1
  void loadScenicSpots()
}

/** 清空搜索条件，并回到第一页。 */
function resetSearch() {
  if (loading.value) return

  searchCity.value = ''
  searchKeyword.value = ''
  reloadFromFirstPage()
}

/**
 * 加载分类和标签选项。
 * 这两个接口是公开接口，
 * 管理员页面也可以直接读取。
 */
async function loadClassificationOptions() {
  classificationOptionsReady.value = false

  try {
    const [
      categoryResponse,
      tagResponse,
    ] = await Promise.all([
      http.get<ScenicCategoryOption[]>(
        '/api/scenic-categories',
      ),
      http.get<ScenicTagOption[]>(
        '/api/scenic-tags',
      ),
    ])

    categories.value = categoryResponse.data
    tags.value = tagResponse.data

    // 两个请求都成功后，才允许保存。
    classificationOptionsReady.value = true
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(
      error,
      '分类和标签加载失败，请稍后重试。',
    )
  }
}

/** 清空新增或编辑表单。 */
function resetForm() {
  // 取消编辑或保存完成后，让尚未返回的绑定请求失效。
  classificationRequestId++
  classificationBindingsReady.value = true

  editingId.value = null

  Object.assign(form, {
    name: '',
    city: '',
    description: '',
    detail: '',
    address: '',
    openingHours: '',
    suggestedMinutes: null,
    coverImageUrl: '',
    categoryId: null,
    tagIds: [],
  })
}

/** 打开新增窗口，清除上一次编辑内容。 */
function startCreate() {
  if (saving.value) return

  resetForm()
  errorMessage.value = ''
  formVisible.value = true
}

/** 取消或关闭时，让未返回的分类绑定请求失效。 */
function closeForm() {
  if (saving.value) return

  formVisible.value = false
  resetForm()
  errorMessage.value = ''
}

/** 右上角关闭按钮、Esc 与取消按钮使用相同清理逻辑。 */
function beforeFormClose(done: () => void) {
  if (saving.value) return

  closeForm()
  done()
}

/** 将景点数据填入编辑表单。 */
async function startEdit(spot: AdminScenicSpot) {
  if (saving.value) return

  const requestId = ++classificationRequestId
  classificationBindingsReady.value = false
  errorMessage.value = ''

  editingId.value = spot.id
  formVisible.value = true

  // 先加载景点基本信息
  Object.assign(form, {
    name: spot.name,
    city: spot.city,
    description: spot.description || '',
    detail: spot.detail || '',
    address: spot.address || '',
    openingHours: spot.openingHours || '',
    suggestedMinutes: spot.suggestedMinutes,
    coverImageUrl: spot.coverImageUrl || '',

    // 先清空旧的分类和标签
    categoryId: null,
    tagIds: [],
  })

  try {
    // 同时加载当前分类和标签
    const [
      categoryResponse,
      tagsResponse,
    ] = await Promise.all([
      http.get<ScenicCategoryOption | null>(
        `/api/admin/scenic-spots/${spot.id}/category`,
      ),
      http.get<ScenicTagOption[]>(
        `/api/admin/scenic-spots/${spot.id}/tags`,
      ),
    ])

    // 用户可能已切换景点或取消编辑，忽略旧请求。
    if (requestId !== classificationRequestId) return

    // 没有分类时保持 null
    form.categoryId =
      categoryResponse.data?.id ?? null

    // 把标签对象转换为标签 ID 数组
    form.tagIds = tagsResponse.data.map(
      (tag) => tag.id,
    )

    classificationBindingsReady.value = true
  } catch (error: unknown) {
    // 保留旧请求保护，忽略已失效的编辑请求。
    if (requestId !== classificationRequestId) return

    errorMessage.value = getApiErrorMessage(
      error,
      '景点分类和标签加载失败',
    )
  }
}

/** 保存新增或编辑结果。 */
async function saveSpot() {
  if (saving.value) return

  if (!classificationBindingsReady.value) {
    errorMessage.value = '当前景点的分类和标签尚未加载成功，请重新点击编辑。'
    return
  }

  if (!classificationOptionsReady.value) {
    errorMessage.value = '分类和标签选项尚未加载成功，请刷新页面后重试。'
    return
  }

  if (!form.name.trim() || !form.city.trim()) {
    errorMessage.value = '景点名称和城市不能为空'
    return
  }

  saving.value = true
  errorMessage.value = ''
  successMessage.value = ''

  // 记录正在保存的阶段，用于说明部分成功的结果。
  let saveStage: '基本信息' | '分类' | '标签' = '基本信息'

  try {
    // 保存景点基本信息时，不把前端扩展字段发送给景点接口
    const spotRequest = {
      name: form.name.trim(),
      city: form.city.trim(),
      description: form.description,
      detail: form.detail,
      address: form.address,
      openingHours: form.openingHours,
      suggestedMinutes: form.suggestedMinutes,
      coverImageUrl: form.coverImageUrl,
    }

    let spotId: number

    if (editingId.value === null) {
      // 新增景点，并从响应中获取数据库生成的 ID
      const response = await http.post<AdminScenicSpot>(
        '/api/admin/scenic-spots',
        spotRequest,
      )

      spotId = response.data.id

      // 基本信息已创建成功，立即记住 ID。
      // 后续分类或标签保存失败时，重试应更新这条景点。
      editingId.value = spotId
    } else {
      // 修改已有景点
      await http.put(
        `/api/admin/scenic-spots/${editingId.value}`,
        spotRequest,
      )

      spotId = editingId.value
    }

    // 无论是否选择分类，都发送请求。
    // categoryId 为 null 时，后端会清空旧分类。
    saveStage = '分类'
    await http.put(
      `/api/admin/scenic-spots/${spotId}/category`,
      {
        categoryId: form.categoryId,
      },
    )

    // 每次保存都重新设置标签。
    // 即使 tagIds 是空数组，也会清空旧标签。
    saveStage = '标签'
    await http.put(
      `/api/admin/scenic-spots/${spotId}/tags`,
      {
        tagIds: form.tagIds,
      },
    )

    // 基本信息、分类、标签都保存成功后，才显示整体成功。
    showSuccess('景点及分类、标签保存成功')
    resetForm()
    formVisible.value = false
    resetForm()
    await loadScenicSpots()
    await loadScenicSpots()
  } catch (error: unknown) {
    const stageMessages = {
      基本信息: '基本信息未确认保存成功。',
      分类: '基本信息已保存，分类未确认保存成功，标签尚未提交。',
      标签: '基本信息和分类已保存，标签未确认保存成功。',
    }

    // 没有后端提示时返回空字符串，由当前页面说明保存阶段。
    const detail = getApiErrorMessage(error, '')

    errorMessage.value =
      stageMessages[saveStage] +
      (detail ? `原因：${detail}。` : '') +
      '请检查后重试。'

    // 保留当前表单及已获得的景点 ID，供用户继续保存。
  } finally {
    saving.value = false
  }
}

/** 下架景点。 */
async function takeOffline(spot: AdminScenicSpot) {
  const confirmed = await confirmAction(
    `确定要下架“${spot.name}”吗？下架后，用户将无法查看该景点详情。`,
    {
      title: '下架景点',
      confirmText: '确定下架',
      danger: true,
    },
  )

  if (!confirmed) {
    return
  }

  try {
    await http.delete(`/api/admin/scenic-spots/${spot.id}`)
    showSuccess('景点已下架')
    await loadScenicSpots()
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(
      error,
      '景点下架失败',
    )
  }
}

/** 重新上架景点。 */
async function putOnline(spot: AdminScenicSpot) {
  try {
    await http.put(`/api/admin/scenic-spots/${spot.id}/online`)
    showSuccess('景点已重新上架')
    await loadScenicSpots()
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(
      error,
      '景点上架失败',
    )
  }
}

onMounted(async () => {
  // 先加载分类和标签选项
  await loadClassificationOptions()

  // 再加载管理员景点列表
  await loadScenicSpots()
})
</script>

<template>
  <AdminLayout title="景点管理" class="scenic-admin-layout">
    <div class="admin-page scenic-list-page">
    
      <header class="admin-page-intro">
        <h1>景点管理</h1>
        <p>维护景点信息、分类与标签，并管理景点上下架状态。</p>
      </header>

      <!-- 成功提示：显示在屏幕中央并自动消失 -->
      <MessageToast :message="successMessage" />

      <!-- 错误信息仍显示在页面顶部，方便用户查看 -->
      <p v-if="errorMessage && !formVisible" class="error" role="alert">
        {{ errorMessage }}
      </p>

      <section class="panel spot-list-panel">

        <form
          class="filter-form"
          @submit.prevent="reloadFromFirstPage"
        >
          <input
            v-model="searchCity"
            type="search"
            aria-label="按城市查询"
            placeholder="按城市查询"
          >

          <input
            v-model="searchKeyword"
            type="search"
            aria-label="按名称或关键词查询"
            placeholder="按名称或关键词查询"
          >

          <button type="submit" class="btn btn-primary" :disabled="loading">
            查询
          </button>

          <button
            type="button"
            class="btn btn-secondary"
            :disabled="loading"
            @click="resetSearch"
          >
            重置
          </button>
          <button
            type="button"
            class="btn btn-primary create-spot-button"
            :disabled="saving"
            @click="startCreate"
          >
            ＋ 新增景点
          </button>
        </form>

        <p v-if="loading" class="admin-list-state" role="status">
          正在加载景点列表...
        </p>

        <p v-else-if="scenicSpots.length === 0" class="admin-list-state">
          {{
            errorMessage
              ? '当前没有可展示的景点，请查看上方错误提示并重试。'
              : appliedCity || appliedKeyword
                ? '没有找到符合条件的景点，请调整查询条件。'
                : '暂无景点，可在下方新增。'
          }}
        </p>

        <div v-else class="table-wrapper">
          <table :style="{ '--spot-row-count': scenicSpots.length }">
            <thead>
              <tr>
                <th>名称</th>
                <th>城市</th>
                <th>开放时间</th>
                <th>浏览量</th>
                <th>状态</th>
                <th>操作</th>
              </tr>
            </thead>

            <tbody>
              <tr
                v-for="spot in scenicSpots"
                :key="spot.id"
              >
                <td>{{ spot.name }}</td>
                <td>{{ spot.city }}</td>
                <td>
                  <span
                    class="opening-hours-text"
                    :title="spot.openingHours || '未填写'"
                  >
                    {{ spot.openingHours || '未填写' }}
                  </span>
                </td>
                <td>{{ spot.viewCount }}</td>
                <td>
                  <span
                    :class="
                      spot.status === 'ON_SALE'
                        ? 'status-on'
                        : 'status-off'
                    "
                  >
                    {{ spot.status === 'ON_SALE' ? '上架' : '下架' }}
                  </span>
                </td>
                <td class="actions">
                  <button
                    type="button"
                    class="btn btn-secondary"
                    @click="startEdit(spot)"
                  >
                    编辑
                  </button>

                  <button
                    v-if="spot.status === 'ON_SALE'"
                    type="button"
                    class="btn btn-danger"
                    @click="takeOffline(spot)"
                  >
                    下架
                  </button>

                  <button
                    v-else
                    type="button"
                    class="btn btn-secondary"
                    @click="putOnline(spot)"
                  >
                    上架
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <PaginationBar
          v-if="!loading && total > 0"
          v-model:page-size="pageSize"
          :page="page"
          :pages="pages"
          :total="total"
          :loading="loading"
          @page-change="changePage"
          @size-change="changePageSize"
        />
      </section>

      <ElDialog
        v-model="formVisible"
        :title="editingId === null ? '新增景点' : '编辑景点'"
        width="min(900px, calc(100vw - 32px))"
        top="5vh"
        :close-on-click-modal="false"
        :close-on-press-escape="!saving"
        :show-close="!saving"
        :before-close="beforeFormClose"
      >
        <!-- 保留管理表单的公共样式作用域。 -->
        <section class="admin-page">
          <div class="panel">
            <p v-if="errorMessage" class="error-message" role="alert">
              {{ errorMessage }}
            </p>

            <form class="spot-form" @submit.prevent="saveSpot">
              <!-- 保存期间统一禁用输入和按钮，保持本次提交内容稳定。 -->
              <fieldset class="spot-form-fields" :disabled="saving">
                <h3 class="form-section-title">基本信息</h3>
                <label>
                  <span>景点名称<span class="required-mark" aria-hidden="true">*</span></span>
                  <input
                    v-model="form.name"
                    required
                    maxlength="100"
                  >
                </label>

                <label>
                  <span>城市<span class="required-mark" aria-hidden="true">*</span></span>
                  <input
                    v-model="form.city"
                    required
                    maxlength="50"
                  >
                </label>

                <label>
                  简介
                  <textarea
                    v-model="form.description"
                    maxlength="500"
                  />
                </label>

                <label>
                  详细描述
                  <textarea v-model="form.detail" />
                </label>

                <h3 class="form-section-title">游览信息</h3>
                <label>
                  开放时间
                  <input
                    v-model="form.openingHours"
                    maxlength="255"
                  >
                </label>

                <label>
                  推荐游玩时长（分钟）
                  <input
                    v-model.number="form.suggestedMinutes"
                    type="number"
                    min="1"
                  >
                </label>

                <label class="spot-address-field">
                  地址
                  <input
                    v-model="form.address"
                    maxlength="255"
                  >
                </label>

                <div class="spot-cover-field">
                  <label>
                    封面图片 URL
                    <input
                      v-model="form.coverImageUrl"
                      maxlength="500"
                      placeholder="输入图片地址，下方显示预览"
                    >
                  </label>

                  <ElImage
                    v-if="form.coverImageUrl.trim()"
                    :key="form.coverImageUrl.trim()"
                    class="spot-cover-preview"
                    :src="form.coverImageUrl.trim()"
                    fit="cover"
                  >
                    <template #placeholder>
                      <div class="spot-cover-placeholder">图片加载中…</div>
                    </template>
                    <template #error>
                      <div class="spot-cover-placeholder">
                        图片暂时无法显示，请检查地址
                      </div>
                    </template>
                  </ElImage>
                  <div v-else class="spot-cover-preview">
                    <div class="spot-cover-placeholder">添加图片，让景点更直观</div>
                  </div>
                </div>

                <h3 class="form-section-title">分类与标签</h3>
                <label>
                  所属分类
                  <select v-model="form.categoryId">
                    <option :value="null">
                      未选择分类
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

                <div class="tag-field">
                  <p id="scenic-tags-label" class="tag-field-title">
                    景点标签（可多选）
                  </p>
                  <div
                    class="tag-options"
                    role="group"
                    aria-labelledby="scenic-tags-label"
                  >
                    <label
                      v-for="tag in tags"
                      :key="tag.id"
                      class="tag-option"
                      :class="{ 'is-selected': form.tagIds.includes(tag.id) }"
                    >
                      <input
                        v-model="form.tagIds"
                        type="checkbox"
                        :value="tag.id"
                      >
                      <span>{{ tag.name }}</span>
                    </label>
                    <p v-if="tags.length === 0" class="tag-empty">
                      暂无可选标签
                    </p>
                  </div>
                </div>

                <div class="form-actions">
                  <button
                    type="submit"
                    class="btn btn-primary"
                    :disabled="
                      saving ||
                      !classificationOptionsReady ||
                      !classificationBindingsReady
                    "
                  >
                    {{ saving ? '保存中...' : '保存景点' }}
                  </button>

                  <button
                    type="button"
                    class="btn btn-secondary"
                    :disabled="saving"
                    @click="closeForm"
                  >
                    取消
                  </button>
                </div>
              </fieldset>
            </form>
          </div>
        </section>
      </ElDialog>
    </div>
  </AdminLayout>
</template>

<style scoped>
/* 景点筛选：城市简短，关键词保留更多输入空间。 */
.filter-form {
  align-items: center;
  padding: 0.75rem;
  margin-bottom: 1rem;
  border-radius: 0.5rem;
  background: var(--color-admin-surface-soft);
}

.filter-form input:first-child {
  flex: 0 1 180px;
}

.filter-form input:nth-child(2) {
  flex: 1 1 260px;
  max-width: 480px;
}

.filter-form .btn {
  flex-shrink: 0;
}

.filter-form .create-spot-button {
  margin-left: auto;
}

.spot-form {
  display: flex;
  flex-wrap: wrap;
  gap: 1rem;
  align-items: flex-start;
}

.spot-form label {
  display: grid;
  flex: 1 1 45%;
  /* 标签文字与控件之间的距离，与其他三页一致。 */
  gap: 0.5rem;
  align-self: start;
}

/* 保留原有表单布局，只使用 fieldset 的统一禁用能力。 */
.spot-form-fields {
  display: contents;
}

.tag-field {
  flex: 1 1 45%;
  min-width: 0;
}

.tag-field-title {
  margin: 0 0 0.5rem;
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
}

.tag-options {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.spot-form .tag-option {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 0.4rem;
  padding: 0.45rem 0.7rem;
  border: 1px solid var(--color-border-strong);
  border-radius: 0.5rem;
  cursor: pointer;
}

.spot-form .tag-option.is-selected {
  border-color: var(--color-primary);
  background: var(--color-primary-soft);
  color: var(--color-primary);
}

.tag-option input[type='checkbox'] {
  margin: 0;
  padding: 0;
  accent-color: var(--color-primary);
}

.tag-empty {
  margin: 0;
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
}

/* 表单操作区在 flex 布局中独占一行。 */
.form-actions {
  width: 100%;
}

table {
  min-width: 920px;
}

/* 除首列外单元格不换行（名称列在下方单独放开）。 */
th,
td {
  white-space: nowrap;
}

/* 景点名称可能较长，允许换行，避免挤入相邻列。 */
tbody td:first-child {
  white-space: normal;
}

th:first-child {
  width: 24%;
}

th:nth-child(2) {
  width: 12%;
}

th:nth-child(3) {
  width: 28%;
}

th:nth-child(4) {
  width: 10%;
}

th:nth-child(5) {
  width: 10%;
}

th:last-child {
  width: 16%;
}

/* 开放时间较长时省略，悬停可查看完整内容。 */
.admin-page th:nth-child(3),
.admin-page td:nth-child(3) {
  text-align: center;
}

.opening-hours-text {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--color-text-muted);
}

/* 名称与城市居中，与其他列保持一致。 */
.admin-page th:first-child,
.admin-page td:first-child,
.admin-page th:nth-child(2),
.admin-page td:nth-child(2) {
  text-align: center;
}

/* 浏览量居中，与状态列保持清晰间隔。 */
.admin-page th:nth-child(4),
.admin-page td:nth-child(4) {
  text-align: center;
  font-variant-numeric: tabular-nums;
}

/* 景点列表：标题清晰，八条数据保持适中的阅读密度。 */
.spot-list-heading {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 1rem;
}

.spot-list-heading h2 {
  margin: 0;
}

.spot-list-heading p {
  margin: 0;
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
}

.admin-page .spot-list-panel th,
.admin-page .spot-list-panel td {
  padding: 0.4rem 0.75rem;
  font-size: var(--font-size-small);
}

.admin-page .spot-list-panel td:first-child {
  font-weight: 500;
}

/* 状态标签：与操作按钮区分，保持适度强调。 */
.status-on,
.status-off {
  display: inline-flex;
  align-items: center;
  padding: 0.2rem 0.55rem;
  border-radius: 0.35rem;
  font-size: var(--font-size-small);
  font-weight: 500;
  line-height: 1.5;
}

.status-on {
  background: var(--color-primary-soft);
}

.status-off {
  background: var(--color-danger-soft);
}

/* 分组标题独占一行，蓝色短线与管理端主色呼应。 */
.spot-form .form-section-title {
  display: flex;
  align-items: center;
  flex: 0 0 100%;
  gap: 0.6rem;
  margin: 0.5rem 0 0;
  padding-top: 1rem;
  border-top: 1px solid var(--color-border);
  font-size: 1rem;
  font-weight: 600;
}

.spot-form .form-section-title::before {
  content: '';
  width: 3px;
  height: 1rem;
  border-radius: 2px;
  background: var(--color-primary);
}

.spot-form .form-section-title:first-child {
  margin-top: 0;
  padding-top: 0;
  border-top: 0;
}

/* 封面独占一行，地址与预览并排展示。 */
.spot-cover-field {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  align-items: center;
  gap: 1.5rem;
  flex: 0 0 100%;
  min-width: 0;
  box-sizing: border-box;
  padding: 1rem;
  border: 1px solid var(--color-border);
  border-radius: 0.5rem;
  background: var(--color-admin-surface-soft);
}

.spot-form .spot-cover-field > label {
  min-width: 0;
  align-self: center;
}

.spot-cover-preview {
  display: block;
  width: 100%;
  height: 160px;
  margin: 0;
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: 0.5rem;
  background: var(--color-admin-surface-soft);
}

.spot-cover-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
}

/* 地址放在时间信息与封面之间，独占一行。 */
.spot-form .spot-address-field {
  flex: 0 0 100%;
}

/* 缩减列表上下留白，让分页更早出现在视口内。 */
.admin-page .spot-list-panel {
  padding-top: 1rem;
  padding-bottom: 1rem;
}

.spot-list-panel .spot-list-heading {
  margin-bottom: 0.75rem;
}

.admin-page .spot-list-panel :deep(.pagination-bar) {
  margin-top: 0.75rem;
  gap: 0.65rem;
  font-size: var(--font-size-small);
}

/* 标题与新增按钮合为一行，减少列表上方的高度。 */
.spot-list-panel .spot-list-heading {
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-3);
  margin-bottom: var(--space-3);
}

.spot-list-heading h1 {
  margin: 0;
  color: var(--color-text);
  font-size: var(--font-size-subtitle);
  font-weight: 600;
  line-height: 1.4;
}

/* 桌面端：列表占据剩余窗口高度，分页始终位于卡片底部。 */
@media (min-width: 1100px) and (min-height: 650px) {
  .scenic-admin-layout {
    height: 100dvh;
    min-height: 0;
    grid-template-rows: minmax(0, 1fr);
  }

  .scenic-admin-layout :deep(.admin-workspace) {
    display: flex;
    flex-direction: column;
    min-height: 0;
  }

  .scenic-admin-layout :deep(.admin-topbar) {
    flex-shrink: 0;
  }

  .scenic-admin-layout :deep(.admin-content) {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-height: 0;
  }

  /* 专用类只加在列表外层，不影响弹窗里的 admin-page。 */
  .scenic-list-page {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-height: 0;
  }

  .scenic-list-page > .admin-page-intro,
  .scenic-list-page > .error {
    flex-shrink: 0;
  }

  .scenic-list-page > .spot-list-panel {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-height: 0;
    margin-bottom: 0;
  }

  .spot-list-panel > .spot-list-heading,
  .spot-list-panel > .filter-form,
  .spot-list-panel > :deep(.pagination-bar) {
    flex-shrink: 0;
  }

/* 表格占据剩余空间，分页保持在卡片底部。 */
.spot-list-panel > .table-wrapper {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

/* 表头与数据区分别分配高度，避免原生表格拉伸造成重叠。 */
.admin-page .spot-list-panel table {
  display: grid;
  grid-template-rows: 40px minmax(0, 1fr);
  height: 100%;
  min-height: calc(40px + var(--spot-row-count) * 46px);
  border-collapse: separate;
  border-spacing: 0;
}

.spot-list-panel thead {
  display: block;
  min-height: 0;
}

.spot-list-panel tbody {
  display: grid;
  grid-template-rows: repeat(
    var(--spot-row-count),
    minmax(46px, 1fr)
  );
  min-height: 0;
}

/* 表头和数据行使用完全相同的列宽。 */
.spot-list-panel tr {
  display: grid;
  grid-template-columns: 24% 12% 28% 10% 10% 16%;
  min-width: 0;
}

.spot-list-panel thead tr {
  height: 100%;
}

/* 单元格内容居中，分隔线位于整行底部。 */
.admin-page .spot-list-panel th,
.admin-page .spot-list-panel td {
  display: flex;
  align-items: center;
  justify-content: center;
  width: auto;
  min-width: 0;
  box-sizing: border-box;
}

.admin-page .spot-list-panel td.actions {
  display: flex;
}

.spot-list-panel .opening-hours-text {
  min-width: 0;
  max-width: 100%;
}

.spot-list-panel th {
  background: var(--color-admin-surface-soft);
}

  /* 加载中或没有结果时，分页仍靠近卡片底部。 */
  .spot-list-panel > .admin-list-state {
    flex: 1;
  }
}
</style>