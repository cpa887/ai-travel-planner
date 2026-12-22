import axios, { AxiosError } from 'axios'

import type { Result } from '../types/result'

// 服务地址不包含 /api，具体路径由各接口提供。
const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'
const AI_API_BASE_URL =
  import.meta.env.VITE_AI_API_BASE_URL || 'http://localhost:8001'

const http = axios.create({ baseURL: API_BASE_URL, timeout: 10000 })
export const aiHttp = axios.create({ baseURL: AI_API_BASE_URL, timeout: 10000 })

// 由应用入口连接认证状态，避免 HTTP 模块反向导入认证 store。
let unauthorizedHandler: (() => void) | undefined

export function setUnauthorizedHandler(handler: () => void) {
  unauthorizedHandler = handler
}

/**
 * 处理当前凭证失效，由两个 Axios 实例共用。
 * 旧请求返回 401 时，不能清除后来建立的新登录。
 */
function handleUnauthorized(requestToken: string | null) {
  const currentToken = localStorage.getItem('travel_token')

  if (!requestToken || requestToken !== currentToken) return

  if (unauthorizedHandler) {
    unauthorizedHandler()
  } else {
    // 应用入口尚未注册退出函数时，清理浏览器中的登录信息。
    localStorage.removeItem('travel_token')
    localStorage.removeItem('travel_user')
  }
}

// 两个服务共用登录凭证。403、409 等错误保留原始响应，由业务页面处理。
for (const client of [http, aiHttp]) {
  client.defaults.headers.common['Content-Type'] = 'application/json'
  client.interceptors.request.use((config) => {
    const token = localStorage.getItem('travel_token')

    // 跨服务保存时若调用方已指定登录凭证，不能换成另一个账号继续提交。
    const expected = config.headers.Authorization
    if (expected && (!token || expected !== `Bearer ${token}`)) {
      throw new axios.CanceledError('登录状态已变化，请重新打开草稿')
    }

    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }

    return config
  })

  client.interceptors.response.use(
    undefined,
    (error) => {
      const requestAuthorization = error.config?.headers?.Authorization

      if (
        error.response?.status === 401 &&
        typeof requestAuthorization === 'string' &&
        requestAuthorization.startsWith('Bearer ')
      ) {
        // 取本次请求实际使用的凭证，再判断是否仍属于当前登录。
        handleUnauthorized(requestAuthorization.slice(7))
      }

      return Promise.reject(error)
    },
  )
}

// 只有 Java 接口返回 Result，Python 直接返回对象、列表或 null。
http.interceptors.response.use(
  (response) => {
    // 204 没有正文，保留跳过解包的处理。
    if (response.status === 204) {
      return response
    }

    const body: unknown = response.data

    // Java JSON 接口必须返回统一结构。
    if (
      typeof body !== 'object' ||
      body === null ||
      Array.isArray(body) ||
      !('code' in body) ||
      typeof body.code !== 'number' ||
      !('message' in body) ||
      typeof body.message !== 'string' ||
      !('data' in body)
    ) {
      throw new AxiosError(
        '接口响应格式不正确',
        AxiosError.ERR_BAD_RESPONSE,
        response.config,
        response.request,
        response,
      )
    }

    const result = body as Result<unknown>

    // 防止异常的 HTTP 2xx 响应被页面当作业务成功。
    // 正常业务失败仍应由后端返回对应的 4xx、5xx。
    if (result.code !== 0) {
      throw new AxiosError(
        result.message || '请求处理失败',
        AxiosError.ERR_BAD_RESPONSE,
        response.config,
        response.request,
        response,
      )
    }

    // 只解包正文，保留真实 HTTP 状态及响应头。
    response.data = result.data
    return response
  },
)

export default http
