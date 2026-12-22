"""AI 对话请求模型。"""

from uuid import UUID

from pydantic import Field

from app.common.schemas import BaseSchema


class ChatRequest(BaseSchema):
    """用户发送的单轮对话请求。"""

    # 当前会话唯一标识。
    thread_id: UUID

    # 用户本次输入的消息。
    message: str = Field(min_length=1, max_length=2000)
