<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import { useAuthStore } from '../stores/auth'
import { getApiErrorMessage } from '../utils/apiError'
import AuthLayout from '../components/AuthLayout.vue'

const authStore = useAuthStore()
const router = useRouter()

const username = ref('')
const password = ref('')
const showPassword = ref(false)
const nickname = ref('')
const loading = ref(false)
const errorMessage = ref('')

async function handleRegister() {
  errorMessage.value = ''

  if (!username.value || !password.value || !nickname.value) {
    errorMessage.value = '请完整填写用户名、密码和昵称。'
    return
  }

  if (password.value.length < 8) {
    errorMessage.value = '密码长度至少为 8 个字符。'
    return
  }

  loading.value = true

  try {
    await authStore.register({
      username: username.value,
      password: password.value,
      nickname: nickname.value,
    })

    // 注册成功后跳转到登录页面。
    await router.push({
      name: 'login',
      query: {
        registered: '1',
      },
    })
  } catch (error: unknown) {
    // 统一解析后端提示，保留注册失败时的默认文案。
    errorMessage.value = getApiErrorMessage(
      error,
      '注册失败，请稍后重试。',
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

        <h1>开启你的旅行计划</h1>
        <p>创建 TRAVEL 账号，收藏目的地，规划属于你的旅程。</p>

        <form @submit.prevent="handleRegister">
          <label>
            用户名
            <input
              v-model.trim="username"
              type="text"
              autocomplete="username"
              placeholder="3 到 32 个字符"
            />
          </label>

          <label>
            昵称
            <input
              v-model.trim="nickname"
              type="text"
              autocomplete="nickname"
              placeholder="请输入昵称"
            />
          </label>

          <div class="password-field">
            <label for="register-password">密码</label>
            <div class="password-control">
              <input
                id="register-password"
                v-model="password"
                :type="showPassword ? 'text' : 'password'"
                autocomplete="new-password"
                placeholder="至少 8 个字符"
              />
              <button
                type="button"
                class="password-toggle"
                aria-controls="register-password"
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
            {{ loading ? '注册中...' : '注册' }}
          </button>
        </form>

        <p>
          已经有账号？
          <RouterLink to="/login">去登录</RouterLink>
        </p>
      </section>
    </div>
  </AuthLayout>
</template>
