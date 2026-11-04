<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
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
  <main class="admin-users-page">
    <nav class="page-nav">
      <RouterLink to="/" class="btn btn-primary">返回</RouterLink>
    </nav>

    <header class="page-intro">
      <div>
        <span class="eyebrow">TRAVEL · ADMIN</span>
        <h1>用户管理</h1>
        <p>查看普通用户并管理账号状态。</p>
      </div>
    </header>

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
      class="state-message"
    >
      正在加载用户列表...
    </p>

    <p
      v-else-if="errorMessage"
      class="error-message"
    >
      {{ errorMessage }}
    </p>

    <section
      v-else
      class="content-grid"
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
                  class="btn btn-secondary"
                  @click="viewUser(user)"
                >
                  查看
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
        <h2>用户详情</h2>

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

    <MessageToast :message="message" variant="primary" />
  </main>
</template>

<style scoped>
.admin-users-page {
  width: min(100% - 2rem, 1180px);
  margin: 0 auto;
  padding: 2rem 0 4rem;
  color: var(--color-text);
}

.page-nav {
  display: flex;
  justify-content: space-between;
  margin-bottom: 2rem;
}

.eyebrow {
  color: var(--color-primary);
  font-size: var(--font-size-xs);
  font-weight: 700;
  letter-spacing: 0.16em;
}

h1 {
  margin: 0.5rem 0;
  font-size: var(--font-size-display);
}

.page-intro p {
  color: var(--color-text-muted);
}

.toolbar {
  display: flex;
  align-items: stretch;
  gap: 0.75rem;
  width: calc(100% - 300px - 2rem);
  margin: 2rem 0 1rem;
}

.toolbar input {
  flex: 1;
  min-width: 0;
  padding: 0.75rem 0.9rem;
  border: 1px solid var(--color-border-strong);
  border-radius: 0.65rem;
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

.table-card,
.detail-card {
  overflow: auto;
  padding: 1rem;
  border: 1px solid var(--color-border);
  border-radius: 1rem;
  background: #fff;
  box-shadow: 0 12px 32px var(--color-primary-shadow);
}

table {
  width: 100%;
  border-collapse: collapse;
  white-space: nowrap;
}

th,
td {
  padding: 0.85rem;
  border-bottom: 1px solid var(--color-border);
  text-align: center;
}

.actions {
  display: flex;
  gap: 0.4rem;
  justify-content: center;
  white-space: nowrap;
}

.detail-card h2 {
  margin-top: 0;
}

dl {
  display: grid;
  gap: 0.85rem;
}

dl div {
  display: grid;
  gap: 0.25rem;
}

dt {
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
}

dd {
  margin: 0;
  font-weight: 700;
  white-space: normal;
}

.empty-cell,
.state-message {
  padding: 2rem;
  color: var(--color-text-muted);
  text-align: center;
}

@media (max-width: 850px) {
  .content-grid {
    grid-template-columns: 1fr;
  }

  .toolbar {
    width: 100%;
    flex-wrap: wrap;
  }

  .toolbar input {
    flex-basis: 180px;
  }
}

.pagination-bar {
  margin-top: 1rem;
}
</style>