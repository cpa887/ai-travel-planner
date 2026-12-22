import { threadUrl } from './chatThreads'
import { aiHttp } from './http'
import type { TravelPlanForm } from './travelPlans'

// Python 的 Decimal 以字符串返回，编辑时也接受数字，预算不能为空。
export interface PlanDraftForm extends Omit<TravelPlanForm, 'budget'> {
  budget: string | number
}

export interface PlanDraft {
  id: string
  thread_id: string
  content: PlanDraftForm & { budget: string }
  version: number
  created_at: string
  updated_at: string
}

// 使用编辑开始时的草稿快照，防止旧页面覆盖新版本或误删重新生成的草稿。
type DraftSnapshot = Pick<PlanDraft, 'thread_id' | 'id' | 'version'>

function draftUrl(threadId: string) {
  return `${threadUrl(threadId)}/draft`
}

export function getPlanDraft(threadId: string, signal?: AbortSignal) {
  return aiHttp.get<PlanDraft | null>(draftUrl(threadId), { signal })
}

export function updatePlanDraft(draft: DraftSnapshot, form: PlanDraftForm) {
  // Python 禁止额外字段，过滤数据库 ID、景点名称及城市等回显信息。
  const { planName, destination, startDate, travelDays, budget, description } = form
  return aiHttp.put<PlanDraft>(draftUrl(draft.thread_id), {
    draft_id: draft.id,
    version: draft.version,
    content: {
      planName, destination, startDate, travelDays, budget,
      description: description ?? '',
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
  })
}

export function deletePlanDraft(draft: DraftSnapshot) {
  // DELETE 请求正文放在 Axios 配置的 data 中，版本冲突由页面处理。
  return aiHttp.delete<void>(draftUrl(draft.thread_id), {
    data: { draft_id: draft.id, version: draft.version },
  })
}
