import http from './http'
import type { TravelPlanForm } from './travelPlans'

/** 对话中已识别的需求，null 表示尚未确定。 */
export interface AiTravelRequirements {
  destination: string | null
  travelDays: number | null
  budget: number | null
  travelerCount: number | null
  preferences: string[] | null
}

/** 消息说话方，与账号的 USER、ADMIN 权限无关。 */
export interface AiConversationMessage {
  role: 'user' | 'assistant'
  content: string
}

/** 后端返回的完整对话状态。 */
export interface AiConversation {
  conversationId: string
  messages: AiConversationMessage[]
  requirements: AiTravelRequirements
  draft: TravelPlanForm | null
  updatedAt: string
}

/** 创建空对话，不调用模型。 */
export function createAiConversation() {
  return http.post<AiConversation>('/api/ai/conversations')
}

/** 从后端恢复消息、需求和当前草稿。 */
export function getAiConversation(conversationId: string) {
  return http.get<AiConversation>(
    `/api/ai/conversations/${encodeURIComponent(conversationId)}`,
  )
}

/** 删除服务端上下文，重复删除也视为成功。 */
export function deleteAiConversation(conversationId: string) {
  return http.delete<void>(
    `/api/ai/conversations/${encodeURIComponent(conversationId)}`,
  )
}

/**
 * 保存手动修改，只更新 Redis 草稿。
 * 明确组装请求字段，不提交数据库 ID 和景点名称等回显信息。
 */
export function updateAiConversationDraft(
  conversationId: string,
  updatedAt: string,
  form: TravelPlanForm,
) {
  return http.put<AiConversation>(
    `/api/ai/conversations/${encodeURIComponent(conversationId)}/draft`,
    {
      // 原样传回时间字符串，保留版本精度。
      updatedAt,
      planName: form.planName,
      destination: form.destination,
      startDate: form.startDate,
      travelDays: form.travelDays,
      budget: form.budget,
      description: form.description ?? '',
      days: form.days.map(day => ({
        dayNumber: day.dayNumber,
        planDate: day.planDate,
        description: day.description ?? '',
        items: day.items.map(item => ({
          timePeriod: item.timePeriod,
          scenicSpotId: item.scenicSpotId,
          title: item.title,
          note: item.note ?? '',
          sortOrder: item.sortOrder,
        })),
      })),
    },
  )
}

/**
 * 只删除当前草稿，保留对话消息和需求。
 */
export function deleteAiConversationDraft(
  conversationId: string,
  updatedAt: string,
) {
  return http.delete<AiConversation>(
    `/api/ai/conversations/${encodeURIComponent(conversationId)}/draft`,
    {
      // Axios 的 DELETE 请求正文放在配置对象的 data 中。
      data: { updatedAt },
    },
  )
}
