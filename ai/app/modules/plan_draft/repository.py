"""旅游计划草稿数据访问层。"""

from uuid import UUID

from sqlalchemy import delete, select, update
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.dialects.postgresql import insert

from app.modules.plan_draft.schemas import PlanDraftContent
from app.modules.plan_draft.models import PlanDraft


class PlanDraftRepository:
    """负责 PostgreSQL 旅游计划草稿的查询及持久化。"""

    def __init__(self, session: AsyncSession):
        self.session = session


    async def create(
        self,
        thread_id: UUID,
        content: PlanDraftContent,
    ) -> PlanDraft | None:
        """首次创建草稿，当前会话已有草稿时返回 None。"""

        stmt = (
            insert(PlanDraft)
            .values(
                thread_id=thread_id,
                # 将日期、金额等字段转换为 JSON 兼容数据。
                content=content.model_dump(mode="json"),
            )
            # 同一会话只允许存在一份草稿，冲突时不覆盖已有数据。
            .on_conflict_do_nothing(
                index_elements=[PlanDraft.thread_id],
            )
            # 直接返回新创建的草稿，避免再次查询。
            .returning(PlanDraft)
        )

        result = await self.session.execute(stmt)
        return result.scalar_one_or_none()


    async def find_by_thread_id(
        self,
        thread_id: UUID,
    ) -> PlanDraft | None:
        """根据会话 ID 查询当前草稿，没有草稿时返回 None。"""

        stmt = (
            select(PlanDraft)
            .where(PlanDraft.thread_id == thread_id)
            .execution_options(populate_existing=True)
        )

        result = await self.session.execute(stmt)
        return result.scalar_one_or_none()


    async def update(
        self,
        thread_id: UUID,
        draft_id: UUID,
        version: int,
        content: PlanDraftContent,
    ) -> PlanDraft | None:
        """通过乐观锁更新草稿，草稿不存在或版本冲突时返回 None。"""

        stmt = (
            update(PlanDraft)
            .where(
                # 确保操作的是当前会话下的指定草稿。
                PlanDraft.thread_id == thread_id,
                PlanDraft.id == draft_id,
                # 只有数据库版本与读取时的版本一致才允许更新。
                PlanDraft.version == version,
            )
            .values(
                content=content.model_dump(mode="json"),
                # 由数据库原子递增版本号。
                version=PlanDraft.version + 1,
            )
            # 返回更新后的完整草稿。
            .returning(PlanDraft)
            .execution_options(populate_existing=True)
        )

        result = await self.session.execute(stmt)
        return result.scalar_one_or_none()


    async def delete(
        self,
        thread_id: UUID,
        draft_id: UUID,
        version: int,
    ) -> bool:
        """通过乐观锁删除当前草稿，保留会话及对话历史。"""

        stmt = (
            delete(PlanDraft)
            .where(
                # 确保删除的是当前会话下的指定草稿。
                PlanDraft.thread_id == thread_id,
                PlanDraft.id == draft_id,
                # 防止旧版本请求删除已经更新的草稿。
                PlanDraft.version == version,
            )
            # 只返回被删除的草稿 ID，用于判断是否删除成功。
            .returning(PlanDraft.id)
        )

        result = await self.session.execute(stmt)
        return result.scalar_one_or_none() is not None
