<script setup lang="ts">
import { RouterLink, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const authStore = useAuthStore()
const router = useRouter()

// 沿用首页现有退出流程。
function handleLogout() {
  authStore.logout()
  void router.push('/login')
}
</script>

<template>
  <header class="app-header">
    <RouterLink class="brand" to="/" aria-label="TRAVEL 旅行规划首页">
      <span class="brand-mark" aria-hidden="true">行</span>
      <span class="brand-copy">
        <strong>TRAVEL</strong>
        <span>探索目的地 · AI 规划行程</span>
      </span>
    </RouterLink>

    <nav class="header-nav" aria-label="主导航">
      <RouterLink to="/">首页</RouterLink>

      <template v-if="authStore.isAuthenticated">
        <template v-if="authStore.user?.role === 'USER'">
          <RouterLink to="/ai-planner">AI 行程</RouterLink>
          <RouterLink to="/my-plans">我的旅游计划</RouterLink>
          <RouterLink to="/favorites">我的收藏</RouterLink>
        </template>

        <template v-if="authStore.user?.role === 'ADMIN'">
          <RouterLink to="/admin/scenic-spots">景点管理</RouterLink>
          <RouterLink to="/admin/scenic-categories">分类管理</RouterLink>
          <RouterLink to="/admin/scenic-tags">标签管理</RouterLink>
          <RouterLink to="/admin/users">用户管理</RouterLink>
        </template>

        <RouterLink to="/profile">个人信息</RouterLink>
        <button class="logout-button" type="button" @click="handleLogout">
          退出登录
        </button>
      </template>

      <template v-else>
        <RouterLink to="/login">登录</RouterLink>
        <RouterLink to="/register">注册</RouterLink>
      </template>
    </nav>
  </header>
</template>

<style scoped>
.app-header {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-4) var(--space-8);
  margin-bottom: var(--space-8);
  padding-bottom: var(--space-4);
  border-bottom: 1px solid var(--color-border);
}

.brand {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: var(--space-3);
  max-width: 100%;
  color: var(--color-text);
  text-decoration: none;
}

.brand-mark {
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 44px;
  height: 44px;
  border-radius: var(--radius-control);
  background: var(--color-accent);
  color: var(--color-surface);
  font-size: var(--font-size-subtitle);
  font-weight: 700;
}

.brand-copy {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}

.brand-copy strong {
  font-size: var(--font-size-body);
  letter-spacing: 0.12em;
}

.brand-copy > span {
  color: var(--color-text-muted);
  font-size: var(--font-size-xs);
}

.header-nav {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  min-width: 0;
  gap: var(--space-1);
}

.header-nav a,
.logout-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 44px;
  padding: var(--space-2) var(--space-3);
  border: 0;
  border-radius: var(--radius-control);
  background: transparent;
  color: var(--color-text-secondary);
  font: inherit;
  font-size: var(--font-size-small);
  font-weight: 500;
  line-height: 1.5;
  text-decoration: none;
  cursor: pointer;
  transition: background-color 0.18s, color 0.18s;
}

.header-nav a:hover,
.logout-button:hover {
  background: var(--color-surface-soft);
  color: var(--color-accent);
}

.header-nav a.router-link-exact-active {
  background: var(--color-accent-soft);
  color: var(--color-accent-active);
  font-weight: 600;
}

.logout-button {
  margin-left: auto;
}

.app-header a:focus-visible,
.app-header button:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 3px;
}

@media (max-width: 900px) {
  .header-nav {
    flex-basis: 100%;
    justify-content: flex-start;
  }
}
</style>