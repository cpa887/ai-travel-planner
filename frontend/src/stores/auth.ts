import { useChatStore } from './chat'

import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

import http from '../api/http'

/**
 * 用户信息。
 * 后端不会返回 passwordHash。
 */
export interface UserInfo {
  id: number
  username: string
  nickname: string
  email: string | null
  avatarUrl: string | null
  bio: string | null
  role: 'USER' | 'ADMIN'
  status: 'ACTIVE' | 'DISABLED'
}

/**
 * 登录接口响应。
 */
interface LoginResponse {
  token: string
  user: UserInfo
}

/**
 * 注册接口请求参数。
 */
export interface RegisterForm {
  username: string
  password: string
  nickname: string
}

/**
 * 登录接口请求参数。
 */
export interface LoginForm {
  username: string
  password: string
}

/**
 * 修改个人资料请求参数。
 */
export interface ProfileForm {
  nickname: string
  email: string
  bio: string
}

/**
 * 修改密码请求参数。
 */
export interface ChangePasswordForm {
  oldPassword: string
  newPassword: string
  confirmPassword: string
}

/**
 * 用户认证状态。
 */
export const useAuthStore = defineStore('auth', () => {
  const chat = useChatStore()
  const token = ref(localStorage.getItem('travel_token'))

  // 首次启动时，由后端验证 Token 并返回最新用户信息。
  // 不使用本地缓存直接认定已登录，避免跳过身份恢复。
  const user = ref<UserInfo | null>(null)

  const isAuthenticated = computed(() => Boolean(token.value && user.value))

  let restorePromise: Promise<void> | null = null
  // 登录或退出时递增，用于识别已经过期的恢复请求。
  let authVersion = 0

  /**
   * 登录并保存 JWT 和用户信息。
   */
  async function login(form: LoginForm) {
    const response = await http.post<LoginResponse>('/api/auth/login', form)

    // 新登录建立后，之前的身份恢复请求不再有效。
    authVersion++
    restorePromise = null

    // 新登录不能复用上一账号的会话或连接。
    chat.reset()
    token.value = response.data.token
    user.value = response.data.user

    localStorage.setItem('travel_token', response.data.token)
    localStorage.setItem('travel_user', JSON.stringify(response.data.user))
  }

  /**
   * 注册普通用户。
   * 后端会固定设置 role=USER。
   */
  async function register(form: RegisterForm) {
    await http.post('/api/auth/register', form)
  }

  /**
   * 根据当前 Token 获取最新用户信息。
   * 刷新页面时使用，避免只依赖旧的 localStorage 用户信息。
   */
  async function restore(): Promise<void> {
    if (!token.value) return

    // 同时调用时共用一个请求。
    if (restorePromise) return restorePromise

    const requestVersion = authVersion

    restorePromise = (async () => {
      try {
        const response = await http.get<UserInfo>('/api/users/me')

        // 请求期间发生过登录或退出，忽略旧结果。
        if (requestVersion !== authVersion) return

        user.value = response.data
        localStorage.setItem('travel_user', JSON.stringify(response.data))
      } catch {
        if (requestVersion !== authVersion) return

        // 恢复失败（包括网络故障）时统一清除登录状态。
        logout()
      } finally {
        // 旧请求不能清除新会话正在使用的请求状态。
        if (requestVersion === authVersion) {
          restorePromise = null
        }
      }
    })()

    return restorePromise
  }

  /**
   * 退出登录。
   * 同时终止后台 AI 请求，清空当前用户的会话缓存。
   * 无状态 JWT 已经签发后，服务端不会因为这里的操作立即撤销它。
   */
  function logout() {
    // 即使旧请求稍后成功，也不能恢复已退出的登录状态。
    authVersion++
    restorePromise = null

    chat.reset()
    token.value = null
    user.value = null
    localStorage.removeItem('travel_token')
    localStorage.removeItem('travel_user')
  }

  /**
   * 修改当前用户的昵称、邮箱和个人简介。
   */
  async function updateProfile(form: ProfileForm) {
    const response = await http.put<UserInfo>(
      '/api/users/me/profile',
      form,
    )

    user.value = response.data
    localStorage.setItem('travel_user', JSON.stringify(response.data))
  }

  /**
   * 修改当前用户密码。
   */
  async function changePassword(form: ChangePasswordForm) {
    await http.put('/api/users/me/password', form)
  }

  return {
    token,
    user,
    isAuthenticated,
    login,
    register,
    restore,
    logout,
    updateProfile,
    changePassword,
  }
})
