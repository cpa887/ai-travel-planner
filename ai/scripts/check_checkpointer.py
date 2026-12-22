"""在 ai 目录执行 uv run python -m scripts.check_checkpointer。"""

import asyncio
import sys
from typing import TypedDict
from uuid import uuid4

from langgraph.graph import END, START, StateGraph
from psycopg import AsyncConnection

from app.core.config import settings
from app.core.logging import configure_logging
from app.infra.checkpointer import close_checkpointer, init_checkpointer


class CheckState(TypedDict):
    count: int


def increment(state: CheckState) -> CheckState:
    """用确定性的计算代替模型调用。"""
    return {"count": state["count"] + 1}


async def main() -> None:
    configure_logging()
    tables = {"checkpoint_migrations", "checkpoints", "checkpoint_blobs", "checkpoint_writes"}
    thread_id = f"check-{uuid4().hex}"
    config = {"configurable": {"thread_id": thread_id}}

    # 在 setup 建表前确认 psycopg 实际连接的数据库和默认 Schema。
    async with await AsyncConnection.connect(
        settings.postgres.checkpoint_url, autocommit=True
    ) as conn:
        cursor = await conn.execute("SELECT current_database(), current_schema()")
        if await cursor.fetchone() != ("travel", "public"):
            raise RuntimeError("目标不是 travel.public，已停止初始化")

        builder = StateGraph(CheckState)
        builder.add_node("increment", increment)
        builder.add_edge(START, "increment")
        builder.add_edge("increment", END)

        try:
            saver = await init_checkpointer()
            cursor = await conn.execute(
                "SELECT tablename FROM pg_tables WHERE schemaname = 'public'"
            )
            missing = tables - {row[0] for row in await cursor.fetchall()}
            if missing:
                raise RuntimeError(f"缺少表：{sorted(missing)}")
            print("travel.public 中四张 Checkpoint 表均存在")

            graph = builder.compile(checkpointer=saver)
            print(f"测试线程：{thread_id}")
            result = await graph.ainvoke({"count": 0}, config)
            if result.get("count") != 1:
                raise RuntimeError("测试图执行结果异常")
        finally:
            await close_checkpointer()

    # 使用全新的连接池、Saver 和编译图，只读取，不重新执行节点。
    try:
        saver = await init_checkpointer()
        graph = builder.compile(checkpointer=saver)
        snapshot = await graph.aget_state(config)
        if snapshot.values != {"count": 1} or snapshot.next:
            raise RuntimeError("未恢复预期的最终状态")
        print("重建连接池后恢复成功，count = 1")

        # 仅清理本次随机生成的测试线程，保留表结构。
        await saver.adelete_thread(thread_id)
        print("已清理本次测试线程")
    finally:
        await close_checkpointer()


if __name__ == "__main__":
    # Windows 上 psycopg 异步连接需要 SelectorEventLoop。
    factory = asyncio.SelectorEventLoop if sys.platform == "win32" else None
    asyncio.run(main(), loop_factory=factory)
