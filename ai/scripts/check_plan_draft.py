"""在 ai 目录执行 uv run python -m scripts.check_plan_draft，可选 --spot-id 已上架景点ID。"""

import argparse
import asyncio
import sys
from getpass import getpass
from uuid import UUID, uuid4

import httpx

from app.infra.postgres import PostgresSessionFactory, close_postgres
from app.modules.chat_thread.models import ChatThread
from app.modules.plan_draft.repository import PlanDraftRepository
from app.modules.plan_draft.schemas import PlanDraftContent

BASE = "/api/v1/chat-threads"


class CheckError(Exception):
    pass


def check(ok, message):
    if not ok:
        raise CheckError(message)


async def request(client, method, url, expected, **kwargs):
    response = await client.request(method, url, **kwargs)
    check(response.status_code == expected,
          f"{method} {url} 预期 {expected}，实际 {response.status_code}")
    if expected == 204:
        check(not response.content, "204 响应应为空")
        return None
    return response.json()


async def seed(thread_id, title, form):
    # A 阶段没有创建草稿的 HTTP 接口，只向本次新建的测试会话插入草稿。
    async with PostgresSessionFactory() as session, session.begin():
        thread = await session.get(ChatThread, thread_id)
        check(thread is not None and thread.title == title, "请确认服务和脚本连接同一测试库")
        row = await PlanDraftRepository(session).create(
            thread_id, PlanDraftContent.model_validate(form)
        )
        check(row is not None and row.version == 1, "初始化草稿失败")
        return str(row.id)


async def run(client, spot_id):
    title = "草稿联调-" + uuid4().hex
    thread = await request(client, "POST", BASE, 201, json={"title": title})
    tid = UUID(thread["id"])
    path = f"{BASE}/{tid}"
    url = path + "/draft"
    print("本次临时会话 ID", tid)
    removed = False
    try:
        check(await request(client, "GET", url, 200) is None, "新会话已有草稿")
        item = dict(timePeriod="NOON", scenicSpotId=None, title="午餐", note="", sortOrder=1)
        form = dict(planName="联调草稿", destination="杭州", travelDays=1, budget=100,
                    description="", days=[dict(dayNumber=1, description="", items=[item])])
        first = await seed(tid, title, form)
        row = await request(client, "GET", url, 200)
        check(row["id"] == first and row["version"] == 1, "初始草稿读取失败")
        old = dict(draft_id=first, version=1)
        item["sortOrder"] = 2
        await request(client, "PUT", url, 400, json=dict(old, content=form))
        item["sortOrder"] = 1
        if spot_id is not None:
            item.update(scenicSpotId=spot_id, title="参观景点")
        form.update(planName="手动修改", startDate="2030-01-01")
        form["days"][0]["planDate"] = form["startDate"]
        updated = await request(client, "PUT", url, 200, json=dict(old, content=form))
        check(updated["version"] == 2 and updated["id"] == first, "版本递增失败")
        check(updated["content"]["planName"] == form["planName"], "编辑内容未保存")
        if spot_id is not None:
            spot = updated["content"]["days"][0]["items"][0]
            check(spot["scenicSpotId"] == spot_id and spot["scenicSpotName"]
                  and spot["scenicSpotCity"], "景点回显失败")
        await request(client, "PUT", url, 409, json=dict(old, content=form))
        await request(client, "DELETE", url, 409, json=old)
        check(await request(client, "GET", url, 200) == updated, "冲突后草稿发生变化")
        print("通过：查询、结构校验、编辑及旧版本保护")
        await request(client, "DELETE", url, 204, json=dict(old, version=2))
        check(await request(client, "GET", url, 200) is None, "删除后仍有草稿")
        item.update(scenicSpotId=None, title="午餐")
        second = await seed(tid, title, form)
        check(first != second, "重建后 ID 未变化")
        await request(client, "DELETE", url, 409, json=old)
        check((await request(client, "GET", url, 200))["id"] == second, "重建草稿被误删")
        print("通过：删除草稿保留会话、旧 ID 无法删除同版本新草稿")
        await request(client, "DELETE", path, 204)
        removed = True
        async with PostgresSessionFactory() as session:
            check(await PlanDraftRepository(session).find_by_thread_id(tid) is None,
                  "会话已删除但草稿仍存在，请检查外键")
        print("通过：会话删除后 PostgreSQL 草稿已级联删除")
    finally:
        if not removed:
            try:
                await request(client, "DELETE", path, 204)
            except Exception:
                print("临时会话清理未确认，请按上方 ID 核对。")
                raise


async def main(spot_id):
    token = getpass("请输入普通用户 JWT（隐藏输入）：").strip()
    if token.lower().startswith("bearer "):
        token = token[7:].strip()
    check(token and token.isascii() and not any(c.isspace() for c in token), "JWT 格式异常")
    try:
        async with httpx.AsyncClient(
            base_url="http://127.0.0.1:8001", timeout=15, trust_env=False,
            headers={"Authorization": "Bearer " + token},
        ) as client:
            await run(client, spot_id)
    finally:
        await close_postgres()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--spot-id", type=int, help="可选，使用真实已上架景点验证回显")
    args = parser.parse_args()
    if args.spot_id is not None and args.spot_id <= 0:
        parser.error("景点 ID 必须为正整数")
    try:
        factory = asyncio.SelectorEventLoop if sys.platform == "win32" else None
        asyncio.run(main(args.spot_id), loop_factory=factory)
    except CheckError as exc:
        sys.exit(f"检查失败：{exc}")
    except Exception as exc:
        sys.exit(f"检查失败：{type(exc).__name__}，请核对服务与数据库配置。")
