"""旅游计划草稿数据模型。"""

from typing import Any
from uuid import UUID, uuid4

from sqlalchemy import ForeignKey, Integer, text
from sqlalchemy.dialects.postgresql import JSONB
from sqlalchemy.dialects.postgresql import UUID as PG_UUID
from sqlalchemy.orm import Mapped, mapped_column

from app.common.models import CreateAtMixin, UpdateAtMixin
from app.infra.postgres import PostgresBase


class PlanDraft(PostgresBase, CreateAtMixin, UpdateAtMixin):
    """旅游计划草稿表，每个 AI 会话最多保留一份最新草稿。"""

    __tablename__ = "travel_plan_drafts"

    # 草稿唯一标识。
    id: Mapped[UUID] = mapped_column(
        PG_UUID(as_uuid=True),
        primary_key=True,
        default=uuid4,
    )

    # 所属会话，删除会话时由数据库级联删除草稿。
    thread_id: Mapped[UUID] = mapped_column(
        PG_UUID(as_uuid=True),
        ForeignKey("chat_threads.id", ondelete="CASCADE"),
        unique=True,
    )

    # 完整的结构化行程草稿，具体业务字段由 Pydantic 校验。
    content: Mapped[dict[str, Any]] = mapped_column(JSONB)

    # 乐观锁版本号，每次成功修改草稿后递增。
    version: Mapped[int] = mapped_column(
        Integer,
        default=1,
        server_default=text("1"),
    )
