"""MySQL 业务库的异步引擎与会话管理。"""

from collections.abc import AsyncGenerator

from sqlalchemy import text
from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)

from app.core.config import settings
from app.core.logging import get_logger

logger = get_logger(__name__)

# 1. MySQL 数据库连接地址。
MYSQL_URL = settings.mysql.url
# 配置 MySQL 驱动连接参数，使用可信 RSA 公钥加密认证密码。
connect_args = {}

public_key_path = settings.mysql.public_key_path
if public_key_path is not None:
    connect_args["server_public_key"] = public_key_path.read_bytes()

# 2. 创建 MySQL 异步数据库引擎。
engine: AsyncEngine = create_async_engine(
    MYSQL_URL,
    connect_args=connect_args,
    echo=settings.mysql.echo,                  # 是否打印 SQL 语句
    pool_size=settings.mysql.pool_size,        # 连接池中长期保留的连接数
    max_overflow=settings.mysql.max_overflow,  # 池满后允许临时创建的连接数
    pool_recycle=settings.mysql.pool_recycle,  # 连接存活超过该秒数后重建
    pool_pre_ping=True,                        # 取出连接前先检查是否可用
  
)

# 3. 创建异步 Session 工厂。
MySQLSessionFactory = async_sessionmaker(
    bind=engine,
    autoflush=False,         # 执行查询前不自动 flush
    expire_on_commit=False,  # commit 后保留 ORM 对象属性
)


# 4. 为每次调用创建独立 MySQL Session，用完自动关闭。
async def get_mysql_session() -> AsyncGenerator[AsyncSession, None]:
    """供依赖注入使用，每次调用独立创建会话。"""
    async with MySQLSessionFactory() as session:
        yield session


# 5. 释放 MySQL 连接池。
async def close_mysql() -> None:
    """关闭 MySQL 引擎并释放连接池中的连接。"""
    await engine.dispose()
    logger.info("MySQL 连接池已关闭")


# 6. MySQL 健康检查，只执行 SELECT 1，不读业务表。
async def check_mysql() -> None:
    """确认 MySQL 可用，失败时由调用方处理异常。"""
    async with engine.connect() as connection:
        await connection.execute(text("SELECT 1"))

    logger.info("MySQL 连接成功")
