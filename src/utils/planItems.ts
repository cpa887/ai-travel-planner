import type { PlanDay, PlanItem } from '../api/travelPlans'

/** 时间段选项，供下拉渲染与 AI 草稿排序共用。 */
export const timePeriodOptions = [
  { value: 'MORNING', label: '上午' },
  { value: 'NOON', label: '中午' },
  { value: 'AFTERNOON', label: '下午' },
  { value: 'EVENING', label: '晚上' },
] as const

/** 时间段在一天中的排列顺序，由选项顺序推导，避免两处不同步。 */
export const timePeriodOrder = Object.fromEntries(
  timePeriodOptions.map((option, index) => [option.value, index]),
) as Record<PlanItem['timePeriod'], number>

/** 把每条安排的 sortOrder 重编号为 1 起始的连续序号。 */
export function resetPlanItemsOrder(day: PlanDay) {
  day.items.forEach((item, index) => {
    item.sortOrder = index + 1
  })
}

/** 新增一条安排，sortOrder 排在当天末尾；默认值由页面传入。 */
export function addPlanItem(day: PlanDay, init: Omit<PlanItem, 'sortOrder'>) {
  day.items.push({
    ...init,
    sortOrder: day.items.length + 1,
  })
}

/** 删除指定安排并重新编号；数量守卫与附加清理由页面自行保留。 */
export function removePlanItemAt(day: PlanDay, index: number) {
  day.items.splice(index, 1)
  resetPlanItemsOrder(day)
}

/** 只在同一时间段内移动，避免打乱一天的时间顺序。 */
export function movePlanItem(
  day: PlanDay,
  index: number,
  direction: -1 | 1,
) {
  const targetIndex = index + direction
  const current = day.items[index]
  const target = day.items[targetIndex]

  if (!isMovablePair(current, target)) {
    return false
  }

  day.items[index] = target
  day.items[targetIndex] = current
  resetPlanItemsOrder(day)
  return true
}

/** 上移按钮是否可用：目标项存在且时间段相同。 */
export function canMoveUp(day: PlanDay, index: number) {
  return isMovablePair(day.items[index], day.items[index - 1])
}

/** 下移按钮是否可用：目标项存在且时间段相同。 */
export function canMoveDown(day: PlanDay, index: number) {
  return isMovablePair(day.items[index], day.items[index + 1])
}

function isMovablePair(current?: PlanItem, target?: PlanItem) {
  return !!current && !!target && current.timePeriod === target.timePeriod
}
