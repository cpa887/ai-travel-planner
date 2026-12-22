import { createRouter, createWebHistory } from 'vue-router'

import { useAuthStore } from '../stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      name: 'home',
      component: () => import('../views/HomeView.vue'),
    },
    {
      path: '/my-plans',
      name: 'my-plans',
      component: () => import('../views/MyPlansView.vue'),
      meta: {
        requiresAuth: true,
        requiresUser: true,
      },
    },
    {
      path: '/my-plans/create',
      name: 'my-plans-create',
      component: () => import('../views/TravelPlanEditView.vue'),
      meta: {
        requiresAuth: true,
        requiresUser: true,
      },
    },
    {
      path: '/my-plans/:id/edit',
      name: 'my-plans-edit',
      component: () => import('../views/TravelPlanEditView.vue'),
      meta: {
        requiresAuth: true,
        requiresUser: true,
      },
    },
    {
      path: '/admin/users',
      name: 'admin-users',
      component: () => import('../views/AdminUsersView.vue'),
      meta: {
        requiresAuth: true,
        requiresAdmin: true,
      },
    },
    {
      // 景点详情页，允许未登录用户访问
      path: '/scenic-spots/:id',
      name: 'scenic-spot-detail',
      component: () => import('../views/ScenicSpotDetailView.vue'),
    },
    {
      path: '/admin/scenic-spots',
      name: 'admin-scenic-spots',
      component: () => import('../views/AdminScenicSpotsView.vue'),
      meta: {
        requiresAuth: true,
        requiresAdmin: true,
      },
    },
    {
      path: '/admin/scenic-categories',
      name: 'admin-scenic-categories',
      component: () =>
        import('../views/AdminScenicCategoriesView.vue'),
      meta: {
        requiresAuth: true,
        requiresAdmin: true,
      },
    },
    {
      path: '/admin/scenic-tags',
      name: 'admin-scenic-tags',
      component: () =>
        import('../views/AdminScenicTagsView.vue'),
      meta: {
        requiresAuth: true,
        requiresAdmin: true,
      },
    },
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('../views/RegisterView.vue'),
    },
    {
      path: '/profile',
      name: 'profile',
      component: () => import('../views/ProfileView.vue'),
      meta: {
        requiresAuth: true,
      },
    },
    {
      path: '/favorites',
      name: 'favorites',
      component: () => import('../views/FavoritesView.vue'),
      meta: {
        requiresAuth: true,
        requiresUser: true,
      },
    },
    {
      path: '/ai-planner',
      name: 'ai-planner',
      component: () => import('../views/AiPlannerView.vue'),
      // 复用现有登录恢复和普通用户权限检查。
      meta: {
        requiresAuth: true,
        requiresUser: true,
      },
    },
    {
      path: '/ai-planner/:conversationId/draft',
      name: 'ai-draft-edit',
      // 复用手动创建、编辑旅游计划的表单和样式。
      component: () => import('../views/TravelPlanEditView.vue'),
      meta: {
        requiresAuth: true,
        requiresUser: true,
      },
    },
  ],
})

/**
 * 路由进入前检查登录状态。
 */
router.beforeEach(async (to) => {
  const authStore = useAuthStore()

  // 刷新页面后，根据 Token 恢复最新用户信息。
  if (authStore.token && !authStore.user) {
    await authStore.restore()
  }

  if (to.meta.requiresAuth && !authStore.isAuthenticated) {
    return {
      name: 'login',
      query: {
        redirect: to.fullPath,
      },
    }
  }

  // 需要管理员权限的页面，必须登录且角色为 ADMIN
  if (to.meta.requiresAdmin && authStore.user?.role !== 'ADMIN') {
    return {
      name: 'home',
    }
  }

  // 用户旅游计划页面仅允许普通用户访问。
  if (to.meta.requiresUser && authStore.user?.role !== 'USER') {
    return {
      name: 'home',
    }
  }

  if (
    (to.name === 'login' || to.name === 'register') &&
    authStore.isAuthenticated
  ) {
    return {
      name: 'profile',
    }
  }
  return true
})

export default router