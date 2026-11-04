import { isAxiosError } from 'axios'

/**
 * 提取后端可展示的错误提示。
 * 网络故障、非预期响应或空提示使用页面提供的默认文案。
 */
export function getApiErrorMessage(
  error: unknown,
  fallback: string,
): string {
  if (!isAxiosError(error)) return fallback

  const data: unknown = error.response?.data

  if (typeof data !== 'object' || data === null || Array.isArray(data)) {
    return fallback
  }

  const body = data as Record<string, unknown>

  // 统一响应使用 message；缺失或空白时使用页面默认提示。
  const message = body.message
  return typeof message === 'string' && message.trim()
    ? message.trim()
    : fallback
}

/**
 * 只读取 HTTP 状态码，具体业务处理仍由页面决定。
 */
export function getApiErrorStatus(error: unknown): number | undefined {
  return isAxiosError(error) ? error.response?.status : undefined
}
