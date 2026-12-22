"""AI 会话元数据模型。"""

from uuid import UUID, uuid4

from sqlalchemy import BigInteger, String
from sqlalchemy.dialects.postgresql import UUID as PG_UUID
from sqlalchemy.orm import Mapped, mapped_column

from app.infra.postgres import PostgresBase
from app.common.models import CreateAtMixin, UpdateAtMixin


class ChatThread(PostgresBase, CreateAtMixin, UpdateAtMixin):
    """AI 会话表，实际历史消息及 Agent 状态由 LangGraph 管理。"""

    __tablename__ = "chat_threads"

    # 会话唯一标识，同时作为 LangGraph 的 thread_id。
    id: Mapped[UUID] = mapped_column(
        PG_UUID(as_uuid=True),
        primary_key=True,
        default=uuid4,
    )

    # 所属用户 ID，逻辑关联 MySQL 的 app_user.id。
    user_id: Mapped[int] = mapped_column(BigInteger)

    # 会话标题。
    title: Mapped[str] = mapped_column(
        String(200),
        default="新会话",
        server_default="新会话",
    )
