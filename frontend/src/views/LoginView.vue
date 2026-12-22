<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { useAuthStore } from '../stores/auth'
import { getApiErrorMessage } from '../utils/apiError'
import AuthLayout from '../components/AuthLayout.vue'

const authStore = useAuthStore()
const route = useRoute()
const router = useRouter()

const username = ref('')
const password = ref('')
const showPassword = ref(false)// 默认隐藏密码，切换仅影响显示方式。
const loading = ref(false)
const errorMessage = ref('')

async function handleLogin() {
  errorMessage.value = ''

  if (!username.value || !password.value) {
    errorMessage.value = '请输入用户名和密码。'
    return
  }

  loading.value = true

  try {
    await authStore.login({
      username: username.value,
      password: password.value,
    })

    const redirectPath =
      typeof route.query.redirect === 'string'
        ? route.query.redirect
        : '/'

    await router.push(redirectPath)
  } catch (error: unknown) {
    // 优先显示后端业务提示；无法取得提示时使用默认文案。
    errorMessage.value = getApiErrorMessage(
      error,
      '登录失败，请稍后重试。',
    )
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <AuthLayout>
    <div class="auth-page auth-page--embedded">
      <section class="auth-card">
        <RouterLink to="/">返回首页</RouterLink>

        <h1>欢迎回来</h1>
        <p>登录 TRAVEL，继续探索目的地与规划旅程。</p>
        <p
          v-if="route.query.registered === '1' && !errorMessage"
          class="auth-success"
          role="status"
        >
          注册成功，请使用新账号登录。
        </p>

        <form @submit.prevent="handleLogin">
          <label>
            用户名
            <input
              v-model.trim="username"
              type="text"
              autocomplete="username"
              placeholder="请输入用户名"
            />
          </label>

          <div class="password-field">
            <label for="login-password">密码</label>
            <div class="password-control">
              <input
                id="login-password"
                v-model="password"
                :type="showPassword ? 'text' : 'password'"
                autocomplete="current-password"
                placeholder="请输入密码"
              />
              <button
                type="button"
                class="password-toggle"
                aria-controls="login-password"
                :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                @click="showPassword = !showPassword"
              >
                {{ showPassword ? '隐藏' : '显示' }}
              </button>
            </div>
          </div>

          <p v-if="errorMessage" class="error auth-error" role="alert">
            {{ errorMessage }}
          </p>

          <button type="submit" class="btn btn-accent" :disabled="loading">
            {{ loading ? '登录中...' : '登录' }}
          </button>
        </form>

        <p>
          还没有账号？
          <RouterLink to="/register">去注册</RouterLink>
        </p>
      </section>
    </div>
  </AuthLayout>
</template>
