import http from './http'
import type { PageResponse } from '../types/pagination'
import type { UserInfo } from '../stores/auth'

/** 管理端复用统一用户信息，保留页面使用的类型名称。 */
export type AdminUser = UserInfo

/**
 * 查询普通用户。
 */
export function fetchAdminUsers(
  page = 1,
  pageSize = 10,
  keyword?: string,
) {
  return http.get<PageResponse<AdminUser>>(
    '/api/admin/users',
    {
      params: {
        page,
        pageSize,
        keyword: keyword || undefined,
      },
    },
  )
}

/**
 * 查询普通用户详情。
 */
export function fetchAdminUser(id: number) {
  return http.get<AdminUser>(`/api/admin/users/${id}`)
}

/**
 * 启用或禁用普通用户。
 */
export function updateAdminUserStatus(
  id: number,
  status: 'ACTIVE' | 'DISABLED',
) {
  return http.put<AdminUser>(
    `/api/admin/users/${id}/status`,
    { status },
  )
}

/**
 * 删除普通用户。
 */
export function deleteAdminUser(id: number) {
  return http.delete(`/api/admin/users/${id}`)
}
