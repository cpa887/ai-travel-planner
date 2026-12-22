<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'

import http from '../api/http'
import MessageToast from './MessageToast.vue'
import PaginationBar from './PaginationBar.vue'
import { usePagedList } from '../composables/usePagedList'
import { useTimedMessage } from '../composables/useTimedMessage'
import type { PageResponse } from '../types/pagination'
import { confirmAction } from '../utils/confirm'
import {
  getApiErrorMessage,
  getApiErrorStatus,
} from '../utils/apiError'

/** 名称 + 描述实体的列表项。 */
interface AdminEntityRecord {
  id: number
  name: string
  description: string | null
}

/**
 * 管理端“名称 + 描述”实体的页面文案与接口配置。
 * 标签管理和分类管理共用同一套增删改查流程。
 */
interface AdminEntityConfig {
  /** 管理接口基础路径，例如 /api/admin/scenic-tags。 */
  apiPath: string
  /** 实体名称，用于列表加载失败文案，例如“标签”。 */
  entityName: string
  /** 列表标题，例如“标签列表”。 */
  listTitle: string
  /** 搜索框占位文字。 */
  searchPlaceholder: string
  /** 搜索框无障碍标签。 */
  searchLabel: string
  /** 没有任何记录时的提示。 */
  emptyText: string
  /** 有筛选条件但没有匹配记录时的提示。 */
  noMatchText: string
  /** 名称输入框标签，例如“标签名称”。 */
  nameLabel: string
  /** 描述输入框标签，例如“标签描述”。 */
  descriptionLabel: string
  /** 新增与编辑时的表单标题。 */
  createTitle: string
  editTitle: string
  /** 保存按钮文字，例如“保存标签”。 */
  saveButtonText: string
  /** 删除确认框标题，例如“删除标签”。 */
  deleteTitle: string
  /** 删除确认文案，参数为当前实体名称。 */
  deleteMessage: (name: string) => string
  /** 新增、修改、删除成功的提示。 */
  createSuccess: string
  updateSuccess: string
  deleteSuccess: string
  /** 名称必填提示。 */
  nameRequired: string
  /** 保存与删除失败时的默认提示。 */
  saveError: string
  deleteError: string
  /** 名称重复、实体仍被占用时的提示。 */
  duplicateError: string
  inUseError: string
}

const props = defineProps<{
  config: AdminEntityConfig
}>()

const searchName = ref('')
// 列表刷新和翻页使用已提交的条件，避免未查询的输入影响结果。
const appliedName = ref('')

const {
  records: entities,
  page,
  pageSize,
  total,
  pages,
  loading,
  errorMessage,
  load: loadEntities,
  changePage,
  changePageSize,
} = usePagedList<AdminEntityRecord>(
  async (page, pageSize) => {
    const response = await http.get<PageResponse<AdminEntityRecord>>(
      props.config.apiPath,
      {
        params: {
          page,
          pageSize,
          name: appliedName.value || undefined,
        },
      },
    )

    return response.data
  },
  `${props.config.entityName}列表加载失败，请重新查询。`,
)

const saving = ref(false)
/**
 * 当前正在编辑的记录 ID。
 *
 * null 表示当前是新增模式。
 */
const editingId = ref<number | null>(null)
// 表单在列表下方，编辑时用于滚动定位到表单。
const formPanel = ref<HTMLElement | null>(null)

const form = reactive({
  name: '',
  description: '',
})

// 新提示重新计时，离开页面时自动清理。
const {
  message: successMessage,
  show: showSuccess,
} = useTimedMessage(2000)

const {
  message: errorToastMessage,
  show: showError,
} = useTimedMessage(3000)

// 列表加载失败的错误通过 usePagedList 的 errorMessage 转发到悬浮提示。
watch(errorMessage, (val) => {
  if (val) showError(val)
})

/** 清空表单，并回到新增模式。 */
function resetForm() {
  editingId.value = null

  Object.assign(form, {
    name: '',
    description: '',
  })
}

/** 把当前记录放入编辑表单。 */
function startEdit(entity: AdminEntityRecord) {
  editingId.value = entity.id

  Object.assign(form, {
    name: entity.name,
    description: entity.description || '',
  })

  // 滚动到编辑表单位置
  formPanel.value?.scrollIntoView({
    behavior: 'smooth',
    block: 'start',
  })
}

/**
 * 保存记录。
 *
 * editingId 为空时新增；有值时修改。
 */
async function saveEntity() {
  if (!form.name.trim()) {
    showError(props.config.nameRequired)
    return
  }

  saving.value = true
  successMessage.value = ''

  try {
    // 明确构造请求对象，避免把多余字段发送给后端
    const requestBody = {
      name: form.name.trim(),
      description: form.description.trim() || null,
    }

    if (editingId.value === null) {
      await http.post(props.config.apiPath, requestBody)

      showSuccess(props.config.createSuccess)
    } else {
      await http.put(
        `${props.config.apiPath}/${editingId.value}`,
        requestBody,
      )

      showSuccess(props.config.updateSuccess)
    }

    resetForm()
    await loadEntities()
  } catch (error: unknown) {
    const fallback = getApiErrorStatus(error) === 409
      ? props.config.duplicateError
      : props.config.saveError

    showError(getApiErrorMessage(error, fallback))
  } finally {
    saving.value = false
  }
}

/** 删除记录。 */
async function deleteEntity(entity: AdminEntityRecord) {
  const confirmed = await confirmAction(
    props.config.deleteMessage(entity.name),
    {
      title: props.config.deleteTitle,
      confirmText: '确定删除',
      danger: true,
    },
  )

  if (!confirmed) {
    return
  }

  successMessage.value = ''

  try {
    await http.delete(
      `${props.config.apiPath}/${entity.id}`,
    )

    showSuccess(props.config.deleteSuccess)

    // 删除的正是当前编辑项时，同时退出编辑模式，避免保存已删除的数据。
    if (editingId.value === entity.id) {
      resetForm()
    }

    await loadEntities()
  } catch (error: unknown) {
    const fallback = getApiErrorStatus(error) === 409
      ? props.config.inUseError
      : props.config.deleteError

    showError(getApiErrorMessage(error, fallback))
  }
}

/** 提交搜索条件，从第一页重新查询。 */
function searchEntities() {
  if (loading.value) return

  appliedName.value = searchName.value.trim()
  page.value = 1
  void loadEntities()
}

/** 清空输入和已提交条件，从第一页重新加载。 */
function resetSearch() {
  if (loading.value) return

  searchName.value = ''
  appliedName.value = ''
  page.value = 1
  void loadEntities()
}

onMounted(loadEntities)
</script>

<template>
  <MessageToast :message="successMessage" />
  <MessageToast :message="errorToastMessage" variant="danger" />

  <div class="entity-workspace">
    <section class="panel" :aria-label="config.listTitle">

      <form class="filter-form entity-filter" @submit.prevent="searchEntities">
        <input
          v-model="searchName"
          type="search"
          :placeholder="config.searchPlaceholder"
          :aria-label="config.searchLabel"
          maxlength="100"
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

      <p v-if="loading" class="admin-list-state" role="status">
        正在加载...
      </p>

      <p v-else-if="errorMessage" class="error-message" role="alert">
        {{ errorMessage }}
        请点击上方“查询”重试。
      </p>

      <p v-else-if="entities.length === 0" class="admin-list-state">
        {{ appliedName ? config.noMatchText : config.emptyText }}
      </p>

      <div v-else class="table-wrapper">
        <table class="entity-table">
          <thead>
            <tr>
              <th>名称</th>
              <th>描述</th>
              <th>操作</th>
            </tr>
          </thead>

          <tbody>
            <tr
              v-for="entity in entities"
              :key="entity.id"
            >
              <td>{{ entity.name }}</td>
              <td>
                <p class="entity-description">{{ entity.description || '—' }}</p>
              </td>
              <td class="actions">
                <button
                  type="button"
                  class="btn btn-secondary"
                  @click="startEdit(entity)"
                >
                  编辑
                </button>

                <button
                  type="button"
                  class="btn btn-danger"
                  @click="deleteEntity(entity)"
                >
                  删除
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- 分页入口不依赖当前页是否有记录。 -->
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
        {{ editingId === null ? config.createTitle : config.editTitle }}
      </h2>

      <form class="entity-form" @submit.prevent="saveEntity">
        <label>
          <span>{{ config.nameLabel }}<span class="required-mark" aria-hidden="true">*</span></span>

          <input
            v-model="form.name"
            required
            maxlength="100"
          >
        </label>

        <label>
          {{ config.descriptionLabel }}

          <textarea
            v-model="form.description"
            maxlength="500"
          />
        </label>

        <div class="form-actions">
          <button
            type="submit"
            class="btn btn-primary"
            :disabled="saving"
          >
            {{ saving ? '保存中...' : config.saveButtonText }}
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
      </form>
    </section>
  </div>
</template>
