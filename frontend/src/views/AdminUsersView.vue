<script setup lang="ts">
import { onMounted, ref } from 'vue'

import AdminLayout from '../components/AdminLayout.vue'
import {
  deleteAdminUser,
  fetchAdminUser,
  fetchAdminUsers,
  updateAdminUserStatus,
  type AdminUser,
} from '../api/adminUsers'
import { usePagedList } from '../composables/usePagedList'
import { useTimedMessage } from '../composables/useTimedMessage'
import PaginationBar from '../components/PaginationBar.vue'
import MessageToast from '../components/MessageToast.vue'
import { getApiErrorMessage } from '../utils/apiError'
import { confirmAction } from '../utils/confirm'

const keyword = ref('')
// 列表刷新和翻页沿用已提交的条件，不读取尚未查询的输入。
const appliedKeyword = ref('')

const {
  records: users,
  page,
  pageSize,
  total,
  pages,
  loading,
  errorMessage,
  load: loadUsers,
  changePage,
  changePageSize,
} = usePagedList<AdminUser>(
  async (page, pageSize) => {
    const response = await fetchAdminUsers(
      page,
      pageSize,
      appliedKeyword.value,
    )

    return response.data
  },
  '用户列表加载失败，请重新查询。',
)

const selectedUser = ref<AdminUser | null>(null)
// 新提示重新计时，离开页面时自动清理。
const { message, show: showMessage } = useTimedMessage(2000)

function searchUsers() {
  appliedKeyword.value = keyword.value.trim()
  page.value = 1
  void loadUsers()
}

function resetSearch() {
  keyword.value = ''
  appliedKeyword.value = ''
  page.value = 1
  void loadUsers()
}

async function viewUser(user: AdminUser) {
  // 再次点击当前用户时收起详情，不重复请求。
  if (selectedUser.value?.id === user.id) {
    selectedUser.value = null
    return
  }
  try {
    const response = await fetchAdminUser(user.id)
    selectedUser.value = response.data
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(error, '用户详情加载失败')
  }
}

async function changeStatus(user: AdminUser) {
  const nextStatus =
    user.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'

  try {
    const response = await updateAdminUserStatus(
      user.id,
      nextStatus,
    )

    Object.assign(user, response.data)

    if (selectedUser.value?.id === user.id) {
      selectedUser.value = response.data
    }

    showMessage(
      nextStatus === 'ACTIVE' ? '用户已启用' : '用户已禁用',
    )
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(error, '用户状态修改失败')
  }
}

async function removeUser(user: AdminUser) {
  const confirmed = await confirmAction(
    `确定删除用户“${user.username}”吗？该用户的旅游计划、行程和收藏也会被删除，删除后无法恢复。`,
    {
      title: '删除用户',
      confirmText: '确定删除',
      danger: true,
    },
  )

  if (!confirmed) {
    return
  }

  try {
    await deleteAdminUser(user.id)
    // 从后端同步记录、总数和页码，不只删除本地数组中的一项。
    await loadUsers()

    if (selectedUser.value?.id === user.id) {
      selectedUser.value = null
    }

    showMessage('用户已删除')
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(error, '用户删除失败')
  }
}

onMounted(() => {
  void loadUsers()
})
</script>

<template>
  <AdminLayout title="用户管理">
    <div class="admin-users-page">

    <header class="admin-page-intro">
      <h1>用户管理</h1>
      <p>查看普通用户并管理账号状态。</p>
    </header>
    <section class="users-panel" aria-label="用户查询与管理">
    <section class="toolbar">
      <input
        v-model="keyword"
        type="search"
        placeholder="按用户名查询"
        @keyup.enter="searchUsers"
      >

      <button
        type="button"
        class="btn btn-primary"
        @click="searchUsers"
      >
        查询
      </button>

      <button
        type="button"
        class="btn btn-secondary"
        @click="resetSearch"
      >
        重置
      </button>
    </section>

    <p
      v-if="loading"
      class="admin-list-state"
      role="status"
    >
      正在加载用户列表...
    </p>

    <p
      v-else-if="errorMessage"
      class="error-message"
      role="alert"
    >
      {{ errorMessage }}
    </p>

    <section
      v-else
      class="content-grid"
      :class="{ 'content-grid--full': !selectedUser }"
    >
      <div class="table-card">
        <table>
          <thead>
            <tr>
              <th>用户名</th>
              <th>昵称</th>
              <th>邮箱</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>

          <tbody>
            <tr
              v-for="user in users"
              :key="user.id"
              :class="{ 'is-selected': selectedUser?.id === user.id }"
            >
              <td>{{ user.username }}</td>
              <td>{{ user.nickname }}</td>
              <td>{{ user.email || '未填写' }}</td>
              <td>
                <span
                  :class="
                    user.status === 'ACTIVE'
                      ? 'status-on'
                      : 'status-off'
                  "
                >
                  {{ user.status === 'ACTIVE' ? '启用' : '禁用' }}
                </span>
              </td>
              <td class="actions">
                <button
                  type="button"
                  class="btn"
                  :class="selectedUser?.id === user.id ? 'btn-primary' : 'btn-secondary'"
                  :aria-expanded="selectedUser?.id === user.id"
                  @click="viewUser(user)"
                >
                  {{ selectedUser?.id === user.id ? '收起' : '查看' }}
                </button>

                <button
                  type="button"
                  class="btn btn-secondary"
                  @click="changeStatus(user)"
                >
                  {{ user.status === 'ACTIVE' ? '禁用' : '启用' }}
                </button>

                <button
                  type="button"
                  class="btn btn-danger"
                  @click="removeUser(user)"
                >
                  删除
                </button>
              </td>
            </tr>

            <tr v-if="users.length === 0">
              <td
                colspan="5"
                class="empty-cell"
              >
                没有找到普通用户
              </td>
            </tr>
          </tbody>
        </table>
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
      </div>

      <aside
        v-if="selectedUser"
        class="detail-card"
      >
        <div class="detail-card-header">
          <h2>用户详情</h2>
        </div>

        <dl>
          <div>
            <dt>用户名</dt>
            <dd>{{ selectedUser.username }}</dd>
          </div>

          <div>
            <dt>昵称</dt>
            <dd>{{ selectedUser.nickname }}</dd>
          </div>

          <div>
            <dt>邮箱</dt>
            <dd>{{ selectedUser.email || '未填写' }}</dd>
          </div>

          <div>
            <dt>个人简介</dt>
            <dd>{{ selectedUser.bio || '未填写' }}</dd>
          </div>

          <div>
            <dt>状态</dt>
            <dd>
              {{ selectedUser.status === 'ACTIVE' ? '启用' : '禁用' }}
            </dd>
          </div>
        </dl>
      </aside>
    </section>
    </section>

    <MessageToast :message="message" variant="primary" />
    </div>
  </AdminLayout>
</template>

<style scoped>
.admin-users-page {
  min-width: 0;
  color: var(--color-text);
}

/* 搜索栏嵌入列表卡片，使用统一的辅助底色。 */
.toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-3);
  width: 100%;
  box-sizing: border-box;
  margin: 0 0 var(--space-4);
  padding: var(--space-3);
  border-radius: var(--radius-control);
  background: var(--color-admin-surface-soft);
}

.toolbar input {
  flex: 1 1 240px;
  min-width: 0;
  max-width: 420px;
  box-sizing: border-box;
  padding: 0.65rem 0.85rem;
  border: 1px solid var(--color-border-strong);
  border-radius: 0.5rem;
  background: var(--color-control-background);
  color: var(--color-text);
  font: inherit;
}

.toolbar input:focus {
  outline: none;
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-ring);
}

.toolbar button {
  flex-shrink: 0;
}

.content-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 1rem;
}

/* 未打开详情时，让用户表格占满内容区域。 */
.content-grid--full {
  grid-template-columns: minmax(0, 1fr);
}

.table-card,
.detail-card {
  min-width: 0;
  overflow: auto;
  padding: 1.25rem;
  border: 1px solid var(--color-admin-panel-border);
  border-radius: 0.75rem;
  background: var(--color-surface);
  box-shadow: var(--shadow-admin-panel);
}

/* 搜索、状态提示和列表放在同一张卡片内。 */
.users-panel {
  min-width: 0;
  padding: var(--space-4);
  border: 1px solid var(--color-admin-panel-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  box-shadow: var(--shadow-admin-panel);
}

/* 表格沿用原有横向滚动能力，不再重复显示边框和内边距。 */
.users-panel .table-card {
  padding: 0;
  border: 0;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
}

table {
  width: 100%;
  border-collapse: collapse;
  white-space: nowrap;
}

th,
td {
  padding: 0.52rem 0.75rem;
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  vertical-align: middle;
}

th {
  background: var(--color-admin-surface-soft);
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
  font-weight: 600;
}

th:nth-child(4),
td:nth-child(4),
th:last-child,
td:last-child {
  text-align: center;
}

tbody tr:hover {
  background: var(--color-surface-soft);
}

/* 当前查看的用户：与右侧详情保持视觉关联。 */
tbody tr.is-selected {
  background: var(--color-accent-soft);
}

tbody tr.is-selected td:first-child {
  box-shadow: inset 3px 0 0 var(--color-accent);
}

tbody tr:last-child td {
  border-bottom: 0;
}

/* 保留操作单元格的表格布局，按钮之间留出间距。 */
.actions {
  white-space: nowrap;
}

.actions .btn + .btn {
  margin-left: 0.35rem;
}

/* 用户状态：文字与底色共同表达，避免仅靠颜色区分。 */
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
  color: var(--color-accent-text);
  background: var(--color-accent-soft);
}

.status-off {
  color: var(--color-danger);
  background: var(--color-danger-soft);
}

.detail-card {
  align-self: stretch;
}

.detail-card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  margin-bottom: 1rem;
  padding-bottom: 0.85rem;
  border-bottom: 1px solid var(--color-border);
}

.detail-card-header h2 {
  margin: 0;
  font-size: 1.05rem;
  font-weight: 600;
}

.detail-card dl {
  display: grid;
  gap: 1rem;
  margin: 0;
}

.detail-card dl div {
  display: grid;
  min-width: 0;
  gap: 0.35rem;
}

.detail-card dt {
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
}

.detail-card dd {
  margin: 0;
  color: var(--color-text);
  font-weight: 500;
  line-height: 1.6;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.empty-cell {
  padding: 2rem;
  color: var(--color-text-muted);
  text-align: center;
}

.pagination-bar {
  margin-top: 1rem;
}

/* 每行上下各增加 1px，8 条数据合计增加约 16px。 */
.table-card tbody td {
  padding-block: calc(0.52rem + 1px);
}
</style>