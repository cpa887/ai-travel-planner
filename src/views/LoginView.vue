<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { getApiErrorMessage } from '../utils/apiError'

const authStore = useAuthStore()
const route = useRoute()
const router = useRouter()

const username = ref('')
const password = ref('')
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
  <main class="auth-page">
    <section class="auth-card">
      <RouterLink to="/">返回</RouterLink>

      <h1>登录</h1>
      <p>登录后可以查看个人信息。</p>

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

        <label>
          密码
          <input
            v-model="password"
            type="password"
            autocomplete="current-password"
            placeholder="请输入密码"
          />
        </label>

        <p v-if="errorMessage" class="error">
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
  </main>
</template>
