"""AI 会话数据访问。"""

from uuid import UUID

from sqlalchemy import func, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from app.modules.chat_thread.models import ChatThread


class ChatThreadRepository:
    """AI 会话数据访问入口，事务由 Service 统一管理。"""

    def __init__(self, session: AsyncSession):
        self.session = session


    def add(self, thread: ChatThread) -> None:
        """添加会话到当前 Session。"""

        self.session.add(thread)


    async def list_by_user(
        self,
        user_id: int,
    ) -> list[ChatThread]:
        """查询指定用户的会话，最近更新的会话排在前面。"""

        stmt = (
            select(ChatThread)
            .where(ChatThread.user_id == user_id)
            .order_by(
                ChatThread.updated_at.desc(),
                ChatThread.id.desc(),
            )
        )

        result = await self.session.scalars(stmt)
        return list(result.all())


    async def find_owned(
        self,
        thread_id: UUID,
        user_id: int,
    ) -> ChatThread | None:
      """根据会话 ID 和用户 ID 查询会话，校验会话归属。"""

      stmt = select(ChatThread).where(
        ChatThread.id == thread_id,
        ChatThread.user_id == user_id,
      )

      return await self.session.scalar(stmt)


    async def delete(self, thread: ChatThread) -> None:
        """删除已经完成归属校验的会话记录。"""

        await self.session.delete(thread)


    async def touch(
        self,
        thread_id: UUID,
        user_id: int,
    ) -> None:
        """刷新会话更新时间，供后续 AI 对话完成后调用。"""

        stmt = (
            update(ChatThread)
            .where(
                ChatThread.id == thread_id,
                ChatThread.user_id == user_id,
            )
            .values(updated_at=func.now())
        )

        await self.session.execute(stmt)


    async def list_user_ids(
        self,
        last_user_id: int | None = None,
        limit: int = 100,
    ) -> list[int]:
        """分批查询拥有会话的用户 ID，去重后按升序排列。"""

        stmt = select(ChatThread.user_id).distinct()

        # 从上一批最后一个用户 ID 之后继续查询。
        if last_user_id is not None:
            stmt = stmt.where(ChatThread.user_id > last_user_id)

        stmt = stmt.order_by(ChatThread.user_id).limit(limit)

        result = await self.session.scalars(stmt)
        return list(result.all())


    async def list_threads_by_user_ids(
        self,
        user_ids: set[int],
        last_thread_id: UUID | None = None,
        limit: int = 100,
    ) -> list[tuple[UUID, int]]:
        """分批查询指定用户的会话 ID 和所属用户 ID。"""

        if not user_ids:
            return []

        stmt = select(
            ChatThread.id,
            ChatThread.user_id,
        ).where(
            ChatThread.user_id.in_(user_ids)
        )

        # 使用会话 UUID 作为分页游标，避免删除数据后跳过记录。
        if last_thread_id is not None:
            stmt = stmt.where(ChatThread.id > last_thread_id)

        stmt = stmt.order_by(ChatThread.id).limit(limit)

        result = await self.session.execute(stmt)
        return [(thread_id, user_id) for thread_id, user_id in result]

