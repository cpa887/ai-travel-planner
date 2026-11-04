<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import http from '../api/http'
import PaginationBar from '../components/PaginationBar.vue'
import MessageToast from '../components/MessageToast.vue'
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
// 表单在列表下方，编辑时用于滚动定位到表单。
const formPanel = ref<HTMLElement | null>(null)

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

/** 将景点数据填入编辑表单。 */
async function startEdit(spot: AdminScenicSpot) {
  if (saving.value) return

  const requestId = ++classificationRequestId
  classificationBindingsReady.value = false
  errorMessage.value = ''

  editingId.value = spot.id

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

  // 滚动到编辑表单位置
  formPanel.value?.scrollIntoView({
    behavior: 'smooth',
    block: 'start',
  })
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
  <main class="page admin-page">
    <nav class="page-navigation">
      <RouterLink to="/">
        景点首页
      </RouterLink>

      <RouterLink to="/admin/scenic-categories">
        分类管理
      </RouterLink>

      <RouterLink to="/admin/scenic-tags">
        标签管理
      </RouterLink>
    </nav>

    <h1>管理员景点管理</h1>

    <!-- 成功提示：显示在屏幕中央并自动消失 -->
    <MessageToast :message="successMessage" />

    <!-- 错误信息仍显示在页面顶部，方便用户查看 -->
    <p v-if="errorMessage" class="error" role="alert">
      {{ errorMessage }}
    </p>

    <section class="panel">
      <h2>景点列表</h2>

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
      </form>

      <p v-if="loading">
        正在加载...
      </p>

      <p v-else-if="scenicSpots.length === 0">
        暂无景点数据。
      </p>

      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>名称</th>
              <th>城市</th>
              <th>状态</th>
              <th>浏览量</th>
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
                  :class="
                    spot.status === 'ON_SALE'
                      ? 'status-on'
                      : 'status-off'
                  "
                >
                  {{ spot.status === 'ON_SALE' ? '上架' : '下架' }}
                </span>
              </td>
              <td>{{ spot.viewCount }}</td>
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

    <section ref="formPanel" class="panel">
      <h2>
        {{ editingId === null ? '新增景点' : '编辑景点' }}
      </h2>

      <form class="spot-form" @submit.prevent="saveSpot">
        <!-- 保存期间统一禁用输入和按钮，保持本次提交内容稳定。 -->
        <fieldset class="spot-form-fields" :disabled="saving">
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

          <label>
            地址
            <input
              v-model="form.address"
              maxlength="255"
            >
          </label>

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

          <label>
            封面图片 URL
            <input
              v-model="form.coverImageUrl"
              maxlength="500"
            >
          </label>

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

          <label>
            景点标签
            <select
              v-model="form.tagIds"
              multiple
              size="5"
            >
              <option
                v-for="tag in tags"
                :key="tag.id"
                :value="tag.id"
              >
                {{ tag.name }}
              </option>
            </select>

            <small>
              按住 Ctrl 点击可选择多个或取消标签
            </small>
          </label>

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
              v-if="editingId !== null"
              type="button"
              class="btn btn-secondary"
              @click="resetForm"
            >
              取消编辑
            </button>
          </div>
        </fieldset>
      </form>
    </section>
  </main>
</template>

<style scoped>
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

select[multiple] {
  min-height: 8rem;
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

th:nth-child(2) {
  width: 180px;
}

th:nth-child(3) {
  width: 160px;
}

th:nth-child(4) {
  width: 160px;
}

th:last-child {
  width: 240px;
}
</style>