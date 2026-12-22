"""旅游计划草稿的公共业务校验。"""

from app.modules.plan_draft.schemas import (
    PlanDraftForm,
    TravelPlanDraft,
)
from app.modules.plan_draft.exceptions import PlanDraftValidationError

# 活动时间段的先后顺序，允许同一时间段安排多项活动。
PERIOD_ORDER = {
    "MORNING": 0,
    "NOON": 1,
    "AFTERNOON": 2,
    "EVENING": 3,
}


def validate_draft_structure(
    draft: TravelPlanDraft,
    travel_days: int,
) -> None:
    """校验行程天数、每日活动序号及时间段顺序。"""

    # 1. 实际天数必须与要求一致，日期编号从第 1 天连续递增。
    expected_days = list(range(1, travel_days + 1))
    actual_days = [day.dayNumber for day in draft.days]

    if actual_days != expected_days:
      raise PlanDraftValidationError("行程天数或日期顺序不正确")

    for day in draft.days:
        # 2. 每天的活动序号必须从 1 开始连续递增。
        expected_orders = list(range(1, len(day.items) + 1))
        actual_orders = [item.sortOrder for item in day.items]

        if actual_orders != expected_orders:
          raise PlanDraftValidationError(
            f"第{day.dayNumber}天的活动序号不正确"
          )

        # 3. 活动必须按照上午、中午、下午、晚上排列。
        periods = [
            PERIOD_ORDER[item.timePeriod]
            for item in day.items
        ]

        if periods != sorted(periods):
          raise PlanDraftValidationError(
            f"第{day.dayNumber}天的时间段顺序不正确"
          )


def validate_candidate_spots(
    draft: PlanDraftForm,
    candidate_ids: set[int],
) -> None:
    """检查 AI 使用的景点是否属于允许的候选范围。"""

    # 收集所有超出候选范围的景点，避免模型逐个修正、反复提交。
    invalid_ids = {
        item.scenicSpotId
        for day in draft.days
        for item in day.items
        if item.scenicSpotId is not None
        and item.scenicSpotId not in candidate_ids
    }

    if invalid_ids:
        raise PlanDraftValidationError(
            f"以下景点 ID 超出允许的候选范围：{sorted(invalid_ids)}。"
            "请调用 search_spots 重新查询相关景点，"
            "使用本轮查询返回的真实景点 ID 修正行程后再提交。"
            "不要重复提交未经修正的草稿，也不要通过清空景点 ID 绕过校验。"
        )