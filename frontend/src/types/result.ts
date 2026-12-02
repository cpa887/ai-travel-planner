/**
 * 后端普通 JSON 接口的统一响应外层。
 * HTTP 请求层解包后，页面读取的是其中的业务数据。
 */
export interface Result<T> {
  // 成功为 0，失败使用对应的 HTTP 状态码。
  code: number
  message: string
  // 无业务数据或失败时为 null。
  data: T | null
}
