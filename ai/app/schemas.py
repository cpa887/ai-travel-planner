"""内部请求与行程草稿的数据结构。"""
from typing import Annotated, Literal
from decimal import Decimal
from pydantic import BaseModel, ConfigDict, Field


class DraftItem(BaseModel):
    """一天中的一项活动，字段名称与现有计划接口保持一致。"""

    model_config = ConfigDict(
        extra="forbid",           # 拒绝模型生成未定义的字段。
        strict=True,             # 不把字符串等错误类型自动转成数字。
        str_strip_whitespace=True,
    )

    timePeriod: Literal["MORNING", "NOON", "AFTERNOON", "EVENING"]

    # 午餐、交通、休息等活动必须明确填写 null。
    scenicSpotId: int | None = Field(gt=0)

    title: str = Field(min_length=1, max_length=200)
    note: str = Field(max_length=1000)
    sortOrder: int = Field(ge=1, le=8)


class DraftDay(BaseModel):
    """某一天的安排，第一版每天最多安排 8 项活动。"""

    model_config = ConfigDict(
        extra="forbid",
        strict=True,
        str_strip_whitespace=True,
    )

    dayNumber: int = Field(ge=1, le=7)
    description: str = Field(max_length=1000)
    items: list[DraftItem] = Field(min_length=1, max_length=8)


class TravelPlanDraft(BaseModel):
    """模型负责生成的内容，不包含数据库 ID 或用户身份。"""

    model_config = ConfigDict(
        extra="forbid",
        strict=True,
        str_strip_whitespace=True,
    )

    planName: str = Field(min_length=1, max_length=100)
    description: str = Field(max_length=2000)
    days: list[DraftDay] = Field(min_length=1, max_length=7)


class CandidateSpot(BaseModel):
  """Java 后端筛选出的已上架景点，供模型选择。"""

  model_config = ConfigDict(
    extra="forbid",
    strict=True,
    str_strip_whitespace=True,
  )

  id: int = Field(gt=0)
  name: str = Field(min_length=1, max_length=100)
  city: str = Field(min_length=1, max_length=50)

  # 只传分类和标签名称，不传完整数据库实体。
  category: str | None = Field(max_length=100)
  tags: list[
    Annotated[str, Field(min_length=1, max_length=100)]
  ] = Field(max_length=20)

  # 数据库允许为空；缺失的信息由提示词要求模型谨慎处理。
  openingHours: str | None = Field(max_length=255)
  suggestedMinutes: int | None = Field(gt=0)


class GeneratePlanRequest(BaseModel):
    """Java 发给 Python 的内部请求，候选景点由 Java 查询提供。"""

    model_config = ConfigDict(
      extra="forbid",
      strict=True,
      str_strip_whitespace=True,
    )

    destination: str = Field(min_length=1, max_length=100)
    travelDays: int = Field(ge=1, le=7)

    # 总预算，单位为人民币元；与数据库 DECIMAL(12, 2) 对齐。
    # 单独允许把 JSON 数字转换成 Decimal。
    budget: Decimal = Field(
      strict=False,
      ge=0,
      max_digits=12,
      decimal_places=2,
      allow_inf_nan=False,
    )

    # 只限定人数；老人、儿童、同事等情况通过补充要求描述。
    travelerCount: int = Field(ge=1, le=20)

    # 自然语言偏好；空列表表示用户明确没有特别偏好。
    preferences: list[
      Annotated[str, Field(min_length=1, max_length=100)]
    ] = Field(max_length=10)

    # 对话生成时传入本轮用户要求，与消息长度限制保持一致。
    additionalRequirements: str = Field(default="", max_length=2000)

    # 限制提示词规模；没有候选景点时应在调用模型前给出提示。
    candidates: list[CandidateSpot] = Field(min_length=1, max_length=30)

    # 首次生成时为空；修改时提供旧草稿，要求返回完整的新版本。
    currentDraft: TravelPlanDraft | None = None


class TravelRequirements(BaseModel):
  """对话中已识别的需求；尚未确定的字段为 None。"""

  model_config = ConfigDict(
    extra="forbid",
    strict=True,
    str_strip_whitespace=True,
  )

  destination: str | None = Field(
    default=None, min_length=1, max_length=100
  )
  travelDays: int | None = Field(default=None, ge=1, le=7)

  # 总预算允许未知；不能把未提供预算理解为 0 元。
  budget: Decimal | None = Field(
    default=None,
    strict=False,
    ge=0,
    max_digits=12,
    decimal_places=2,
    allow_inf_nan=False,
  )

  travelerCount: int | None = Field(default=None, ge=1, le=20)

  # None 表示未知，空列表表示用户明确没有特别偏好。
  preferences: list[
                 Annotated[str, Field(min_length=1, max_length=100)]
               ] | None = Field(default=None, max_length=10)


class ConversationMessage(BaseModel):
    """由 Java 提供的对话消息，不接受 system 角色。"""

    model_config = ConfigDict(
      extra="forbid",
      strict=True,
      str_strip_whitespace=True,
    )

    # 用户发言或 AI 正式回复，不包含系统提示词和思考过程。
    role: Literal["user", "assistant"]

    content: str = Field(min_length=1, max_length=2000)


class AnalyzeConversationRequest(BaseModel):
    """Java 读取服务端上下文后，交给 Python 识别本轮需求。"""

    model_config = ConfigDict(
      extra="forbid",
      strict=True,
      str_strip_whitespace=True,
    )

    # 之前已保存的消息，不包含本次新输入。
    messages: list[ConversationMessage] = Field(max_length=20)

    # 已识别的需求，本轮在此基础上补充或修改。
    requirements: TravelRequirements

    # 本次用户输入单独传递，避免重复放入历史消息。
    message: str = Field(min_length=1, max_length=2000)

    # 帮助理解“第二天下午换一个”等针对当前行程的要求。
    # 尚未生成过行程时，Java 传 null。
    draft: TravelPlanDraft | None


class AnalyzeConversationResponse(BaseModel):
  """需求识别结果；此阶段不返回新草稿。"""

  model_config = ConfigDict(
    extra="forbid",
    strict=True,
    str_strip_whitespace=True,
  )

  # 追问、首次生成、修改、重新生成，或普通说明。
  action: Literal["CLARIFY", "GENERATE", "MODIFY", "REGENERATE", "REPLY"]

  # 给用户看的简短回复，不包含模型思考过程。
  reply: str = Field(min_length=1, max_length=2000)

  # 返回合并本轮输入后的完整需求，而不是仅返回变化字段。
  requirements: TravelRequirements

  # 没有缺失信息时返回空列表。
  missingFields: list[
    Literal[
      "destination",
      "travelDays",
      "budget",
      "travelerCount",
      "preferences",
    ]
  ] = Field(max_length=5)
