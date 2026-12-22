"""旅游规划 Agent 工具。"""

from typing import Annotated, Literal

from langchain.tools import ToolRuntime
from langchain_core.tools import tool
from pydantic import Field

from app.agents.context import TravelAgentContext
from app.infra.mysql import MySQLSessionFactory
from app.infra.postgres import PostgresSessionFactory
from app.modules.plan_draft.exceptions import (
    PlanDraftSpotError,
    PlanDraftValidationError,
)
from app.modules.plan_draft.schemas import PlanDraftForm
from app.modules.plan_draft.service import PlanDraftService
from app.modules.spots.repository import DEFAULT_LIMIT, MAX_LIMIT
from app.modules.spots.service import SpotService


@tool
async def search_spots(
    runtime: ToolRuntime[TravelAgentContext],
    city: Annotated[str, Field(min_length=1, max_length=50, pattern=r"\S")],
    keyword: Annotated[str, Field(max_length=100)] | None = None,
    tags: Annotated[
        list[Annotated[str, Field(max_length=100)]],
        Field(max_length=10),
    ] | None = None,
    limit: Annotated[int, Field(ge=1, le=MAX_LIMIT)] = DEFAULT_LIMIT,
) -> dict:
    """查询指定城市中真实存在且已上架的旅游景点。

    适用于景点咨询、景点推荐以及旅游计划生成前的候选景点查询。
    查询结果包含真实景点 ID、名称、城市、分类、标签、开放时间、
    建议游玩时长及景点摘要。

    Args:
        city: 城市名称，例如杭州、北京市。一次查询一个城市。
        keyword: 景点名称或简介关键词，支持模糊查询。
        tags: 景点标签名称，多个标签需要同时满足，建议优先使用少量标签。
        limit: 返回景点数量，默认 10 条，最多 20 条。
    """

    # 每次工具调用使用独立的 MySQL Session，查询完成后自动关闭。
    async with MySQLSessionFactory() as session:
        service = SpotService(session)

        spots = await service.search_spots(
            city=city,
            keyword=keyword,
            tags=tags,
            limit=limit,
        )

    # 没有匹配结果时明确告知模型，避免编造景点及 ID。
    if not spots:
        return {
            "count": 0,
            "spots": [],
            "message": "未查询到符合条件的景点，可尝试减少筛选条件或确认城市名称。",
        }
    
    # 将真实查询到的景点 ID 记录到本轮上下文。
    # 支持 Agent 多次查询，自动合并并去除重复 ID。
    runtime.context.candidate_ids.update(spot.id for spot in spots)

    # 转换为 JSON 兼容的字典，避免向模型传递 ORM 对象。
    return {
        "count": len(spots),
        "spots": [
            spot.model_dump(mode="json")
            for spot in spots
        ],
    }


@tool
async def get_plan_draft(
    runtime: ToolRuntime[TravelAgentContext],
) -> dict:
    """获取当前会话的旅游计划草稿。

    用户询问、解释或修改已有旅游计划时调用。
    用户可能已经手动修改或删除草稿，应以本工具返回的内容为准。
    """

    # 优先获取本轮已保存的草稿，否则读取对话开始时的草稿快照。
    ctx = runtime.context
    draft = ctx.saved_draft or ctx.current_draft

    if draft is None:
        return {
            "exists": False,
            "message": "当前会话暂无旅游计划草稿。",
        }

    # 只向模型提供旅游计划内容，隐藏用户身份及版本控制信息。
    return {
        "exists": True,
        "draft": draft.content.model_dump(mode="json"),
    }
    


@tool
async def submit_plan_draft(
    runtime: ToolRuntime[TravelAgentContext],
    action: Literal["GENERATE", "MODIFY", "REGENERATE"],
    draft: PlanDraftForm,
) -> str:
    """提交并保存完整的旅游计划草稿。

    Args:
        action: GENERATE 表示首次生成，MODIFY 表示修改已有草稿，
            REGENERATE 表示重新规划。
        draft: 完整的旅游计划草稿。
    """

    ctx = runtime.context

    # 每轮对话只允许成功保存一次。
    if ctx.saved_draft is not None:
        return "本轮已保存草稿，请勿重复提交。"

    try:
        async with PostgresSessionFactory() as session:
            service = PlanDraftService(session=session, agent=None)

            ctx.saved_draft = await service.save_generated(
                thread_id=ctx.thread_id,
                user_id=ctx.user_id,
                action=action,
                form=draft,
                current=ctx.current_draft,
                candidate_ids=ctx.candidate_ids,
            )

    except (PlanDraftValidationError, PlanDraftSpotError) as exc:
        return exc.message

    return "行程草稿已保存，可查看或编辑，尚未创建正式计划。"
