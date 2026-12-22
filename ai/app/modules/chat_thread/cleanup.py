"""清理已删除用户遗留的 AI 会话及 Checkpoint。"""

from uuid import UUID

from langgraph.graph.state import CompiledStateGraph

from app.core.logging import get_logger
from app.infra.mysql import MySQLSessionFactory
from app.infra.postgres import PostgresSessionFactory
from app.modules.chat_thread.exceptions import ChatThreadNotFoundError
from app.modules.chat_thread.repository import ChatThreadRepository
from app.modules.chat_thread.service import ChatThreadService
from app.modules.users.repository import UserRepository

logger = get_logger(__name__)


async def cleanup_deleted_user_threads(
    agent: CompiledStateGraph,
) -> None:
    """分批清理 MySQL 中已不存在用户的会话及 Checkpoint。"""

    last_user_id: int | None = None

    # 清理结果统计。
    checked_users = 0
    deleted_users = 0
    success_count = 0
    failed_count = 0

    logger.info("开始检查已删除用户遗留的 AI 会话")

    while True:
        # 1. 分批查询 PostgreSQL 中拥有会话的用户 ID。
        async with PostgresSessionFactory() as session:
            repository = ChatThreadRepository(session)
            user_ids = await repository.list_user_ids(last_user_id)

        if not user_ids:
            break

        last_user_id = user_ids[-1]

        # 2. 批量查询 MySQL 中仍然存在的用户 ID。
        # 查询失败时直接向上抛出异常，禁止继续执行删除。
        async with MySQLSessionFactory() as session:
            user_repository = UserRepository(session)
            existing_ids = await user_repository.find_existing_ids(user_ids)

        checked_users += len(user_ids)

        # 3. 通过集合差集找出真正被删除的用户。
        deleted_ids = set(user_ids) - set(existing_ids)

        if not deleted_ids:
            continue

        deleted_users += len(deleted_ids)

        # 4. 分批查询已删除用户的会话。
        last_thread_id: UUID | None = None

        while True:
            async with PostgresSessionFactory() as session:
                repository = ChatThreadRepository(session)

                threads = await repository.list_threads_by_user_ids(
                    user_ids=deleted_ids,
                    last_thread_id=last_thread_id,
                )

            if not threads:
                break

            # 记录当前批次最后一个会话 ID。
            last_thread_id = threads[-1][0]

            # 5. 每个会话使用独立事务，避免单个失败影响其他会话。
            for thread_id, user_id in threads:
                try:
                    async with PostgresSessionFactory() as session:
                        service = ChatThreadService(session, agent)

                        await service.delete(
                            thread_id=thread_id,
                            user_id=user_id,
                        )

                    success_count += 1

                except ChatThreadNotFoundError:
                    # 会话已被其他操作删除，无需重复处理。
                    continue

                except Exception as exc:
                    # 保留失败记录，等待下次启动时重新清理。
                    failed_count += 1

                    logger.warning(
                        "单个 AI 会话清理失败，异常类型：%s",
                        type(exc).__name__,
                    )

    # 6. 输出清理结果，不记录用户身份及聊天内容。
    logger.info(
        "AI 会话清理完成，检查用户数=%d，已删除用户数=%d，"
        "成功清理会话数=%d，失败会话数=%d",
        checked_users,
        deleted_users,
        success_count,
        failed_count,
    )
