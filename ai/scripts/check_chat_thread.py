"""在 ai 目录执行 uv run python -m scripts.check_chat_thread [--restart] [--checkpoint]。

仅对本机 8001 端口发请求。使用普通测试用户的 Java JWT。
--restart 暂停等待手动重启服务。--checkpoint 使用当前配置直连 travel.public。
"""

import argparse
import asyncio
import sys
from getpass import getpass
from uuid import UUID, uuid4

import httpx


class CheckError(Exception):
    """只显示脚本定义的提示，避免输出凭证或响应正文。"""


def require(ok, message):
    if not ok:
        raise CheckError(message)


async def request(client, method, path, expected, **kwargs):
    response = await client.request(method, "/api/v1/chat-threads" + path, **kwargs)
    require(response.status_code == expected,
            f"{method} 预期 HTTP {expected}，实际 {response.status_code}")
    if expected == 204:
        require(not response.content, "删除响应应为空")
        return
    return response.json()


async def find(client, key):
    items = await request(client, "GET", "", 200)
    require(isinstance(items, list), "列表响应格式异常")
    return next((item for item in items if item["id"] == key), None)


async def checkpoint(key, title, action):
    # 每次使用独立短连接，不执行 setup，不直接操作 LangGraph 内部表。
    from langgraph.checkpoint.base import empty_checkpoint
    from langgraph.checkpoint.postgres.aio import AsyncPostgresSaver
    from app.core.config import settings

    config = {"configurable": {"thread_id": key, "checkpoint_ns": ""}}
    async with AsyncPostgresSaver.from_conn_string(settings.postgres.checkpoint_url) as saver:
        cursor = await saver.conn.execute(
            "SELECT current_database() AS db, current_schema() AS ns")
        target = await cursor.fetchone()
        require((target["db"], target["ns"]) == ("travel", "public"), "数据库目标不匹配")
        if action == "write":
            cursor = await saver.conn.execute(
                "SELECT 1 FROM public.chat_threads WHERE id = %s AND title = %s",
                (UUID(key), title))
            require(await cursor.fetchone(), "当前数据库找不到本次测试会话")
            require(await saver.aget_tuple(config) is None, "新会话已有 Checkpoint，停止写入")
            await saver.aput(config, empty_checkpoint(), {"source": "input", "step": -1}, {})
        saved = await saver.aget_tuple(config)
        if action == "deleted":
            require(saved is None, "接口删除后仍能读取测试 Checkpoint")
        else:
            require(saved is not None, "未找到测试 Checkpoint")


async def main(args):
    token = getpass("请输入普通用户的 Java JWT（输入隐藏）：").strip()
    if token.lower().startswith("bearer "):
        token = token[7:].strip()
    require(token and token.isascii() and not any(c.isspace() for c in token), "JWT 格式异常")
    title = "会话联调-" + uuid4().hex
    async with httpx.AsyncClient(
        base_url="http://127.0.0.1:8001", trust_env=False, timeout=15,
        headers={"Authorization": "Bearer " + token},
    ) as client:
        item = await request(client, "POST", "", 201, json={})
        key = str(UUID(item["id"]))
        print("本次新建会话 ID：", key)
        removed = False
        try:
            require(UUID(key).version == 4 and item["title"] == "新会话", "UUID 或默认标题异常")
            require(await find(client, key) == item, "创建后列表数据不一致")
            print("通过：创建、默认标题、UUID4、列表查询")
            changed = await request(client, "PATCH", "/" + key, 200, json={"title": f"  {title}  "})
            require(changed["id"] == key and changed["title"] == title, "重命名结果异常")
            require(changed["created_at"] == item["created_at"], "创建时间发生变化")
            require(await find(client, key) == changed, "重命名后列表数据不一致")
            print("通过：重命名及首尾空白处理")
            if args.checkpoint:
                await checkpoint(key, title, "write")
                print("通过：写入并读回测试 Checkpoint")
            if args.restart:
                await asyncio.to_thread(input, "请在另一终端重启 Python 服务，启动成功后按回车继续。")
                require(await find(client, key) == changed, "重启后会话数据不一致")
                if args.checkpoint:
                    await checkpoint(key, title, "read")
                print("通过：暂停后重新读取会话及所选状态")
        finally:
            # 只删除本次 POST 返回的 UUID，失败时保留诊断信息。
            try:
                await request(client, "DELETE", "/" + key, 204)
                removed = True
            finally:
                if not removed:
                    print("未确认清理成功，请按上方测试 ID 核对。")
        require(await find(client, key) is None, "删除后仍能查到测试会话")
        if args.checkpoint:
            await checkpoint(key, title, "deleted")
            print("通过：接口删除后测试 Checkpoint 已不可读取")
        print("通过：删除本次测试会话，列表复查成功")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--restart", action="store_true", help="等待手动重启")
    parser.add_argument("--checkpoint", action="store_true", help="验证真实 Checkpoint")
    factory = asyncio.SelectorEventLoop if sys.platform == "win32" else None
    try:
        asyncio.run(main(parser.parse_args()), loop_factory=factory)
    except CheckError as exc:
        sys.exit(f"检查失败：{exc}")
    except Exception as exc:
        sys.exit(f"检查失败：{type(exc).__name__}，请核对服务状态和本地配置。")
