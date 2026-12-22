import asyncio

from app.infra.mysql import MySQLSessionFactory, close_mysql
from app.modules.spots.service import SpotService


async def main() -> None:
    """手动验证景点查询，不参与自动化测试。"""
    try:
        async with MySQLSessionFactory() as session:
            service = SpotService(session)

            # 两种城市写法必须查到同一批候选。
            by_short = await service.search_spots("北京")
            by_suffix = await service.search_spots("北京市")
            # 关键词过滤顺带验证一次。
            by_keyword = await service.search_spots("北京", keyword="故宫")

            print(f"北京：{len(by_short)} 条")
            print(f"北京市：{len(by_suffix)} 条")
            print(f"两种写法一致：{[s.id for s in by_short] == [s.id for s in by_suffix]}")
            print(f"关键词“故宫”：{[s.name for s in by_keyword]}")

            for spot in by_short:
                print("-" * 40)
                print(f"id={spot.id}")
                print(f"name={spot.name}")
                print(f"city={spot.city}")
                print(f"category={spot.category}")
                print(f"tags={spot.tags}")
                print(f"opening_hours={spot.opening_hours}")
                print(f"suggested_minutes={spot.suggested_minutes}")
                print(f"summary={spot.summary}")

    finally:
        # 无论查询成功还是发生异常，都释放 MySQL 连接池。
        await close_mysql()


# 在 ai 目录执行 python -m scripts.check_spots。
if __name__ == "__main__":
    asyncio.run(main())
