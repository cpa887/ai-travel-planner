import asyncio

from sqlalchemy import text

from app.infra.mysql import MySQLSessionFactory, check_mysql, close_mysql
from app.infra.postgres import PostgresSessionFactory, check_postgres, close_postgres


async def main() -> None:
    """手动验证 MySQL 和 PostgreSQL 连接，不参与自动化测试。"""
    try:
        # 1. 检查 MySQL 连接和当前数据库。
        await check_mysql()
        print("MySQL 连接成功")

        async with MySQLSessionFactory() as session:
            result = await session.execute(text("SELECT DATABASE()"))
            print(f"MySQL 当前数据库：{result.scalar_one()}")

        print("-" * 40)

        # 2. 检查 PostgreSQL 连接和默认 Schema。
        await check_postgres()
        print("PostgreSQL 连接成功")

        async with PostgresSessionFactory() as session:
            result = await session.execute(
                text("SELECT current_database(), current_schema()")
            )
            database, schema = result.one()
            print(f"PostgreSQL 当前数据库：{database}")
            print(f"PostgreSQL 当前 Schema：{schema}")

    finally:
        # 即使 PostgreSQL 释放失败，也要尝试释放 MySQL 连接池。
        try:
            await close_postgres()
        finally:
            await close_mysql()

        print("-" * 40)
        print("数据库连接池已关闭")


# 在 ai 目录执行 uv run python -m scripts.check_database。
if __name__ == "__main__":
    asyncio.run(main())
