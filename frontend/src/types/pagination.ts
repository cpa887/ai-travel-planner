/**
 * 后端统一分页响应。
 * 字段名与现有接口保持一致，records 只包含当前页数据。
 */
export interface PageResponse<T> {
  records: T[]
  page: number
  pageSize: number
  total: number
  pages: number
}
