"""旅游计划草稿的数据结构、请求及响应模型。"""

from datetime import date, datetime
from decimal import Decimal
from typing import Literal
from uuid import UUID

from pydantic import ConfigDict, Field

from app.common.schemas import BaseSchema


# ==================== 1. AI 生成的基础行程 ====================

class DraftItem(BaseSchema):
  """行程中的一项活动。"""

  model_config = ConfigDict(
    strict=True,  # 严格校验 AI 返回的数据类型。
  )

  # 活动所属时间段。
  timePeriod: Literal["MORNING", "NOON", "AFTERNOON", "EVENING"]

  # 午餐、交通、休息等自定义活动允许不关联景点。
  scenicSpotId: int | None = Field(gt=0)

  title: str = Field(min_length=1, max_length=200)
  note: str = Field(max_length=1000)
  sortOrder: int = Field(ge=1, le=8)


class DraftDay(BaseSchema):
  """每日行程，最多安排 8 项活动。"""

  model_config = ConfigDict(
    strict=True,  # 严格校验日期编号及行程数据类型。
  )

  dayNumber: int = Field(ge=1, le=7)
  description: str = Field(max_length=1000)
  items: list[DraftItem] = Field(min_length=1, max_length=8)


class TravelPlanDraft(BaseSchema):
  """AI 负责生成的旅游计划内容，最多规划 7 天。"""

  model_config = ConfigDict(
    strict=True,  # 严格校验 AI 生成的草稿结构。
  )

  planName: str = Field(min_length=1, max_length=100)
  description: str = Field(max_length=2000)
  days: list[DraftDay] = Field(min_length=1, max_length=7)


# ==================== 2. 用户编辑表单 ====================

class PlanDraftDay(DraftDay):
  """支持用户指定日期的每日行程。"""

  # 允许前端提交日期字符串，草稿阶段也可以暂不确定日期。
  planDate: date | None = Field(default=None, strict=False)


class PlanDraftForm(TravelPlanDraft):
  """支持用户手动编辑的完整旅游计划。"""

  destination: str = Field(min_length=1, max_length=100)

  # 草稿阶段允许暂时不确定出发日期。
  startDate: date | None = Field(default=None, strict=False)

  travelDays: int = Field(ge=1, le=7)

  # 所有同行人员整趟旅行的人民币总预算。
  budget: Decimal = Field(
    strict=False,  # 允许将 JSON 数字转换为 Decimal。
    ge=0,  # 总预算不能为负数。
    max_digits=12,  # 最多 12 位数字。
    decimal_places=2,  # 最多保留两位小数。
    allow_inf_nan=False,
  )

  # 编辑草稿时，每日行程允许包含具体日期。
  days: list[PlanDraftDay] = Field(min_length=1, max_length=7)


# ==================== 3. 草稿存储及回显 ====================

class PlanDraftItemContent(DraftItem):
  """包含真实景点名称和城市的行程项目。"""

  # 景点名称和城市由服务端查询数据库后补充。
  scenicSpotName: str | None = None
  scenicSpotCity: str | None = None


class PlanDraftDayContent(PlanDraftDay):
  """包含景点回显信息的每日行程。"""

  items: list[PlanDraftItemContent] = Field(
    min_length=1,
    max_length=8,
  )


class PlanDraftContent(PlanDraftForm):
  """保存到 PostgreSQL 的完整草稿内容。"""

  days: list[PlanDraftDayContent] = Field(
    min_length=1,
    max_length=7,
  )


# ==================== 4. 接口请求及响应 ====================

class PlanDraftVersion(BaseSchema):
  """草稿版本信息，用于修改和删除时的乐观锁校验。"""

  # 防止旧页面操作删除后重新生成的草稿。
  draft_id: UUID

  # 防止并发修改覆盖最新草稿。
  version: int = Field(strict=True, ge=1)


class PlanDraftUpdate(PlanDraftVersion):
  """用户手动修改当前草稿。"""

  content: PlanDraftForm


class PlanDraftResponse(BaseSchema):
  """当前会话的完整草稿响应。"""

  id: UUID
  thread_id: UUID
  content: PlanDraftContent
  version: int
  created_at: datetime
  updated_at: datetime
