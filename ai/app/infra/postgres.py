"""PostgreSQL 业务数据库的异步引擎与会话管理。"""

from collections.abc import AsyncGenerator

from sqlalchemy import text
from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)
from sqlalchemy.orm import DeclarativeBase

from app.core.config import settings
from app.core.logging import get_logger

logger = get_logger(__name__)


# 1. PostgreSQL 独立 ORM 基类，与 MySQL 模型的元数据隔离。
class PostgresBase(DeclarativeBase):
    """PostgreSQL 业务表模型基类。"""

    pass


# 2. PostgreSQL 数据库连接地址。
POSTGRES_URL = settings.postgres.url

# 3. 创建 PostgreSQL 异步数据库引擎。
engine: AsyncEngine = create_async_engine(
    POSTGRES_URL,
    echo=settings.postgres.echo,                  # 是否打印 SQL 语句
    pool_size=settings.postgres.pool_size,        # 连接池中长期保留的连接数
    max_overflow=settings.postgres.max_overflow,  # 池满后允许临时创建的连接数
    pool_recycle=settings.postgres.pool_recycle,  # 连接存活超过该秒数后重建
    pool_pre_ping=True,                           # 取出连接前先检查是否可用
)

# 4. 创建异步 Session 工厂。
PostgresSessionFactory = async_sessionmaker(
    bind=engine,
    autoflush=False,         # 执行查询前不自动 flush
    expire_on_commit=False,  # commit 后保留 ORM 对象属性
)


# 5. 为每次调用创建独立 PostgreSQL Session，用完自动关闭。
async def get_postgres_session() -> AsyncGenerator[AsyncSession, None]:
    """供依赖注入使用，每次调用独立创建会话。"""
    async with PostgresSessionFactory() as session:
        yield session


# 6. 释放 PostgreSQL 连接池。
async def close_postgres() -> None:
    """关闭 PostgreSQL 引擎并释放连接池中的连接。"""
    await engine.dispose()
    logger.info("PostgreSQL 连接池已关闭")


# 7. PostgreSQL 健康检查，只执行 SELECT 1，不读业务表。
async def check_postgres() -> None:
    """确认 PostgreSQL 可用，失败时由调用方处理异常。"""
    async with engine.connect() as connection:
        await connection.execute(text("SELECT 1"))

    logger.info("PostgreSQL 连接成功")
