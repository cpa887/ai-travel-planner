import http from './http'

/**
 * 行程项目。
 */
export interface PlanItem {
  // 未保存的 AI 草稿没有数据库 ID。
  id?: number | null
  timePeriod: 'MORNING' | 'NOON' | 'AFTERNOON' | 'EVENING'
  scenicSpotId: number | null
  // 仅用于响应回显，保存计划时不提交这两个字段。
  scenicSpotName?: string | null
  scenicSpotCity?: string | null
  title: string
  note: string
  sortOrder: number
}

/**
 * 每日安排。
 */
export interface PlanDay {
  // 未保存的 AI 草稿没有数据库 ID。
  id?: number | null
  dayNumber: number
  planDate: string | null
  description: string
  items: PlanItem[]
}

/**
 * 创建和修改计划时使用的请求结构。
 */
export interface TravelPlanForm {
  planName: string
  destination: string
  startDate: string | null
  travelDays: number
  budget: number | null
  description: string
  days: PlanDay[]
}

/**
 * 后端返回的旅游计划。
 */
export interface TravelPlan extends TravelPlanForm {
  id: number
  createdAt: string
  updatedAt: string
}

/**
 * 查询当前用户的所有计划。
 */
export function getMyTravelPlans() {
  return http.get<TravelPlan[]>('/api/travel-plans')
}

/**
 * 查询一份计划详情。
 */
export function getTravelPlan(id: number) {
  return http.get<TravelPlan>(`/api/travel-plans/${id}`)
}

/**
 * 创建计划。
 */
export function createTravelPlan(form: TravelPlanForm, expectedToken?: string) {
  return http.post<TravelPlan>('/api/travel-plans', form, expectedToken
    ? { headers: { Authorization: `Bearer ${expectedToken}` } }
    : undefined)
}

/**
 * 修改计划。
 */
export function updateTravelPlan(
  id: number,
  form: TravelPlanForm,
) {
  return http.put<TravelPlan>(`/api/travel-plans/${id}`, form)
}

/**
 * 删除计划。
 */
export function deleteTravelPlan(id: number) {
  return http.delete(`/api/travel-plans/${id}`)
}