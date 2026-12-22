"""AI 会话管理请求及响应模型。"""

from datetime import datetime
from typing import Literal
from uuid import UUID

from pydantic import ConfigDict, Field

from app.common.schemas import BaseSchema


class ChatThreadCreate(BaseSchema):
  """创建会话及修改会话标题请求。"""

  title: str = Field(default="新会话", min_length=1, max_length=200)


class ChatThreadResponse(BaseSchema):
    """会话元数据响应。"""

    id: UUID
    title: str
    created_at: datetime
    updated_at: datetime


class ChatMessageResponse(BaseSchema):
    """单条历史消息。"""

    # 保留消息原始格式，避免破坏 Markdown 或代码缩进。
    model_config = ConfigDict(str_strip_whitespace=False)

    role: Literal["user", "assistant"]
    content: str


class ChatHistoryResponse(BaseSchema):
    """会话历史消息响应。"""

    thread_id: UUID
    messages: list[ChatMessageResponse]