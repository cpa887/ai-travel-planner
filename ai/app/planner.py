from fastapi import HTTPException
from pydantic import ValidationError
from app.model_client import generate_text
from app.prompts import build_messages, build_analysis_messages
from app.schemas import AnalyzeConversationResponse
from app.schemas import AnalyzeConversationRequest

from app.schemas import GeneratePlanRequest, TravelPlanDraft


def unwrap_json_block(content: str) -> str:
  """只去除完整的外层 Markdown 代码块，不修补内部 JSON。"""
  content = content.strip()
  lines = content.splitlines()

  if (
    len(lines) >= 3
    and lines[0].strip().lower() in {"```json", "```"}
    and lines[-1].strip() == "```"
  ):
    return "\n".join(lines[1:-1]).strip()

  return content

def parse_draft(content: str) -> TravelPlanDraft:
  """兼容完整代码块包装，并严格解析、校验草稿字段。"""
  content = unwrap_json_block(content)

  try:
    return TravelPlanDraft.model_validate_json(content)
  except ValidationError:
    raise HTTPException(
      status_code=502,
      detail="AI 返回的行程格式不符合要求，请重新生成",
    ) from None


def parse_analysis(content: str) -> AnalyzeConversationResponse:
    """解析需求识别结果，兼容完整外层代码块。"""
    content = unwrap_json_block(content)

    try:
      # 校验 JSON、动作枚举、需求字段和回复长度。
      return AnalyzeConversationResponse.model_validate_json(content)
    except ValidationError:
      # 不把模型原文或内部校验细节暴露给用户。
      raise HTTPException(
        status_code=502,
        detail="AI 返回的对话格式不符合要求，请重试",
      ) from None


def validate_analysis(
  result: AnalyzeConversationResponse,
  request: AnalyzeConversationRequest,
) -> None:
  """检查缺失字段、动作和当前草稿是否一致。"""
  requirement_fields = (
    "destination",
    "travelDays",
    "budget",
    "travelerCount",
    "preferences",
  )

  # 由代码计算实际缺失项，不直接相信模型的 missingFields。
  # 必须判断 None：预算 0 和明确无偏好的 [] 都是已提供的值。
  actual_missing = {
    field
    for field in requirement_fields
    if getattr(result.requirements, field) is None
  }

  reported_missing = set(result.missingFields)

  if (
    reported_missing != actual_missing
    or len(reported_missing) != len(result.missingFields)
  ):
    raise HTTPException(
      status_code=502,
      detail="AI 返回的需求缺失信息不一致，请重试",
    )

  # 重新生成也必须具备完整需求；缺失时沿用原有追问逻辑。
  if result.action in {"GENERATE", "MODIFY", "REGENERATE"} and actual_missing:
    # 模型过早要求生成时，按实际缺失项转为追问。
    # 不猜测缺失值，也不进入草稿生成流程。
    field_labels = {
      "destination": "目的地",
      "travelDays": "出行天数",
      "budget": "所有人整趟旅行的总预算",
      "travelerCount": "出行总人数",
      "preferences": "旅游偏好（没有特别偏好也可以说明）",
    }

    missing_labels = [
      field_labels[field]
      for field in requirement_fields
      if field in actual_missing
    ]

    result.action = "CLARIFY"
    result.reply = "还需要确认：" + "、".join(missing_labels) + "。"

  if result.action == "MODIFY" and request.draft is None:
    raise HTTPException(
      status_code=502,
      detail="当前没有可修改的行程草稿，请重试",
    )

  if result.action == "GENERATE" and request.draft is not None:
    raise HTTPException(
      status_code=502,
      detail="已有草稿时应按修改流程处理，请重试",
    )

def validate_draft(
  draft: TravelPlanDraft,
  request: GeneratePlanRequest,
) -> None:
  """检查草稿是否符合本次请求，校验失败就拒绝结果。"""

  # 必须恰好包含第 1 天到用户要求的最后一天，且按顺序返回。
  expected_days = list(range(1, request.travelDays + 1))
  actual_days = [day.dayNumber for day in draft.days]

  if actual_days != expected_days:
    raise HTTPException(
      status_code=502,
      detail="AI 返回的行程天数或顺序不正确，请重新生成",
    )

  candidate_ids = {spot.id for spot in request.candidates}
  period_order = {
    "MORNING": 0,
    "NOON": 1,
    "AFTERNOON": 2,
    "EVENING": 3,
  }

  for day in draft.days:
    # 每天的安排序号从 1 连续递增，避免重复或缺失。
    actual_orders = [item.sortOrder for item in day.items]
    if actual_orders != list(range(1, len(day.items) + 1)):
      raise HTTPException(
        status_code=502,
        detail="AI 返回的安排顺序不正确，请重新生成",
      )

    # 按上午、中午、下午、晚上排列，允许同一时间段有多项活动。
    periods = [period_order[item.timePeriod] for item in day.items]
    if periods != sorted(periods):
      raise HTTPException(
        status_code=502,
        detail="AI 返回的时间段顺序不正确，请重新生成",
      )

    for item in day.items:
      # 自定义活动可以不关联景点；关联时必须来自本次候选集合。
      if (
        item.scenicSpotId is not None
        and item.scenicSpotId not in candidate_ids
      ):
        raise HTTPException(
          status_code=502,
          detail="AI 使用了候选范围以外的景点，请重新生成",
        )


async def generate_plan(request: GeneratePlanRequest) -> TravelPlanDraft:
    """生成并校验行程草稿，不执行数据库保存。"""

    # 1. 将固定规则、用户需求和候选景点组装成消息。
    messages = build_messages(request)

    # 2. 等待模型返回完整回答。
    content = await generate_text(messages)

    # 3. 将回答解析为草稿对象，检查字段类型和长度。
    draft = parse_draft(content)

    # 4. 检查天数、安排顺序和候选景点 ID。
    validate_draft(draft, request)

    # 只有全部检查通过，才返回结构化草稿。
    return draft


async def analyze_conversation(
  request: AnalyzeConversationRequest,
) -> AnalyzeConversationResponse:
  """识别本轮需求并校验结果，不生成草稿、不保存上下文。"""

  # 固定规则与 Java 提供的对话数据分开组装。
  messages = build_analysis_messages(request)

  # 复用现有模型配置、超时处理和正式回答提取逻辑。
  content = await generate_text(messages)

  # 先检查 JSON 和字段格式，再检查业务关系。
  result = parse_analysis(content)
  validate_analysis(result, request)

  return result
