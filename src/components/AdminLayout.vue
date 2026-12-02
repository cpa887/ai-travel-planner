<script setup lang="ts">
import { RouterLink } from 'vue-router'

defineProps<{
  title: string
}>()

const navigation = [
  { to: '/admin/scenic-spots', label: '景点管理' },
  { to: '/admin/scenic-categories', label: '分类管理' },
  { to: '/admin/scenic-tags', label: '标签管理' },
  { to: '/admin/users', label: '用户管理' },
]
</script>

<template>
  <div class="admin-layout">
    <aside class="admin-sidebar">
      <RouterLink class="admin-brand" to="/">
        <span class="brand-mark" aria-hidden="true">行</span>
        <span>
          <strong>TRAVEL</strong>
          <small>管理工作台</small>
        </span>
      </RouterLink>

      <nav class="admin-menu" aria-label="管理端导航">
        <RouterLink
          v-for="item in navigation"
          :key="item.to"
          :to="item.to"
        >
          {{ item.label }}
        </RouterLink>
      </nav>

      <RouterLink class="portal-link" to="/">
        ← 返回首页
      </RouterLink>
    </aside>

    <div class="admin-workspace">
      <header class="admin-topbar">
        <nav class="admin-location" aria-label="当前位置">
          <span>管理工作台</span>
          <span aria-hidden="true">/</span>
          <strong aria-current="page">{{ title }}</strong>
        </nav>
        <RouterLink to="/profile">个人中心</RouterLink>
      </header>

      <main class="admin-content">
        <slot />
      </main>
    </div>
  </div>
</template>

<style scoped>
.admin-layout {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);
  min-height: 100dvh;
  background: var(--color-admin-background);
}

.admin-sidebar {
  position: sticky;
  top: 0;
  align-self: start;
  height: 100dvh;
  box-sizing: border-box;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: var(--space-8);
  padding: var(--space-6) var(--space-4);
  border-right: 1px solid var(--color-admin-sidebar-border);
  background: var(--background-admin-sidebar);
}

.admin-brand {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  color: var(--color-text);
  text-decoration: none;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: var(--radius-control);
  background: var(--color-accent);
  color: var(--color-surface);
  font-size: var(--font-size-subtitle);
  font-weight: 600;
}

.admin-brand strong {
  letter-spacing: 0.1em;
}

.admin-brand small {
  display: block;
  margin-top: var(--space-1);
  color: var(--color-text-muted);
  font-size: var(--font-size-xs);
}

.admin-menu {
  display: grid;
  gap: var(--space-2);
}

.admin-menu a {
  display: flex;
  align-items: center;
  min-height: 44px;
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-control);
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  text-decoration: none;
  transition: background-color 0.2s, color 0.2s;
}

.admin-menu a:hover {
  background: var(--color-surface-soft);
  color: var(--color-accent);
}

/* 当前管理模块：使用品牌色强调所在位置。 */
.admin-menu a.router-link-exact-active {
  background: var(--color-accent);
  color: var(--color-on-primary);
  font-weight: 600;
  box-shadow: 0 4px 12px var(--color-primary-shadow-strong);
}

.portal-link {
  margin-top: auto;
  padding: var(--space-3);
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  text-decoration: none;
}

.admin-workspace {
  min-width: 0;
}

.admin-topbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  min-height: 68px;
  padding: var(--space-4) var(--page-gutter);
  border-bottom: 1px solid var(--color-border);
  background: var(--color-surface);
  font-size: var(--font-size-small);
}

.admin-location {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  color: var(--color-text-muted);
}

.admin-location strong {
  color: var(--color-text);
  font-weight: 500;
}

.admin-topbar > a {
  color: var(--color-accent);
  text-decoration: none;
}

.admin-content {
  min-width: 0;
  padding: var(--space-6) var(--page-gutter);
}

.admin-layout a:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 3px;
}

</style>