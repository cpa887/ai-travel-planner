"""旅游规划 Agent 运行时上下文。"""

from dataclasses import dataclass, field
from uuid import UUID

from app.modules.plan_draft.schemas import PlanDraftResponse


@dataclass
class TravelAgentContext:
    """由 Python 业务层提供的本轮 Agent 运行时数据。"""

    # 当前登录用户 ID，来自 JWT 身份校验。
    user_id: int

    # 当前会话 ID，已经过会话归属校验。
    thread_id: UUID

    # 本轮对话开始时读取的草稿快照，用于修改及版本控制。
    current_draft: PlanDraftResponse | None = None

    # 本轮工具查询到的真实候选景点 ID。
    candidate_ids: set[int] = field(default_factory=set)

    # 本轮成功保存的草稿，防止 Agent 重复提交。
    saved_draft: PlanDraftResponse | None = None