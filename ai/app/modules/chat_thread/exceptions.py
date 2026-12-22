"""AI 会话管理业务异常。"""

from app.core.exceptions import ApplicationError


class ChatThreadNotFoundError(ApplicationError):
    """会话不存在或不属于当前用户。"""

    status_code = 404
    message = "会话不存在"


class ChatThreadDeleteError(ApplicationError):
    """会话记录或 Checkpoint 删除失败。"""

    status_code = 500
    message = "会话删除失败，请稍后重试"


class AgentUnavailableError(ApplicationError):
    """旅游规划 Agent 尚未成功初始化。"""

    status_code = 503
    message = "AI 服务暂时不可用，请稍后重试"

