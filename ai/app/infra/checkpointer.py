"""LangGraph PostgreSQL Checkpointer 及其专用连接池管理。"""

from langgraph.checkpoint.postgres.aio import AsyncPostgresSaver
from psycopg.rows import dict_row
from psycopg_pool import AsyncConnectionPool

from app.core.config import settings
from app.core.logging import get_logger

logger = get_logger(__name__)

# Checkpointer 专用连接池，由应用生命周期统一管理。
checkpoint_pool: AsyncConnectionPool | None = None


async def init_checkpointer() -> AsyncPostgresSaver:
    """初始化专用连接池及 PostgreSQL Checkpointer。"""
    global checkpoint_pool

    if checkpoint_pool is not None:
        raise RuntimeError("Checkpointer 已初始化")

    # 1. 创建专用连接池，不在构造时自动打开连接。
    pool = AsyncConnectionPool(
        conninfo=settings.postgres.checkpoint_url,
        min_size=settings.postgres.checkpoint_pool_min_size,
        max_size=settings.postgres.checkpoint_pool_max_size,
        kwargs={
            "autocommit": True,       # 自动提交，保证初始化建表操作正常执行
            "prepare_threshold": 0,   # SQL 首次执行时即使用预准备语句
            "row_factory": dict_row,  # 查询结果以字典形式返回
        },
        open=False,
    )

    try:
        # 2. 打开连接池并等待最小连接数就绪。
        await pool.open(wait=True)
        logger.info("Checkpointer 连接池初始化成功")

        # 3. 创建 Checkpointer 并初始化相关数据库表。
        checkpointer = AsyncPostgresSaver(pool)
        await checkpointer.setup()

    except BaseException:
        # 初始化失败或任务被取消时，释放已经创建的连接池。
        await pool.close()
        raise

    # 4. 初始化全部成功后，再保存连接池引用。
    checkpoint_pool = pool
    logger.info("Checkpointer 初始化成功")

    return checkpointer


async def close_checkpointer() -> None:
    """关闭 Checkpointer 专用连接池。"""
    global checkpoint_pool

    if checkpoint_pool is None:
        return

    await checkpoint_pool.close()
    checkpoint_pool = None

    logger.info("Checkpointer 连接池已关闭")
