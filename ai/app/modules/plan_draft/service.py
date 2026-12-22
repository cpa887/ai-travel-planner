"""旅游计划草稿业务服务。"""

from typing import Literal
from uuid import UUID

from langgraph.graph.state import CompiledStateGraph
from sqlalchemy.ext.asyncio import AsyncSession

from app.infra.mysql import MySQLSessionFactory
from app.modules.chat_thread.service import ChatThreadService
from app.modules.plan_draft.exceptions import (
    PlanDraftConflictError,
    PlanDraftSpotError,
    PlanDraftValidationError,
)
from app.modules.plan_draft.models import PlanDraft
from app.modules.plan_draft.repository import PlanDraftRepository
from app.modules.plan_draft.schemas import (
    PlanDraftContent,
    PlanDraftForm,
    PlanDraftResponse,
    PlanDraftUpdate,
    PlanDraftVersion,
)
from app.modules.plan_draft.validators import (
    validate_draft_structure,
    validate_candidate_spots,
)
from app.modules.spots.repository import SpotRepository


class PlanDraftService:
    """旅游计划草稿的校验、组装及管理。"""

    def __init__(
        self,
        session: AsyncSession,
        agent: CompiledStateGraph | None,
    ):
        self.session = session
        self.repository = PlanDraftRepository(session)
        self.thread_service = ChatThreadService(session, agent)


    async def save_generated(
        self,
        thread_id: UUID,
        user_id: int,
        action: Literal["GENERATE", "MODIFY", "REGENERATE"],
        form: PlanDraftForm,
        current: PlanDraftResponse | None,
        candidate_ids: set[int],
    ) -> PlanDraftResponse:
        """校验并保存 Agent 生成或修改的旅游计划草稿。"""

        # 1. 已有草稿时，需要明确修改还是重新规划。
        if action == "GENERATE" and current is not None:
            raise PlanDraftValidationError("已有草稿，请确认修改还是重新规划")

        # 2. 复制本轮候选景点，避免影响其他工具调用。
        allowed_ids = candidate_ids.copy()

        if action == "MODIFY":
            if current is None:
                raise PlanDraftValidationError("当前没有可修改的草稿")

            # 修改时允许保留原有景点。
            allowed_ids.update(
                item.scenicSpotId
                for day in current.content.days
                for item in day.items
                if item.scenicSpotId is not None
            )

        # 3. 校验 AI 使用的景点是否属于允许的候选范围。
        validate_candidate_spots(form, allowed_ids)

        async with self.session.begin():
            # 4. 保存前重新校验会话归属。
            await self.thread_service.get_owned(thread_id, user_id)

            # 5. 复查景点上架状态并补充真实景点信息。
            content = await self.prepare_content(form)
            
            # 6. 修改已有行程时，保留用户手动设置的日期。
            if action == "MODIFY" and current is not None:
                previous = current.content

                # 保留已有的出发日期。
                if previous.startDate is not None:
                    content.startDate = previous.startDate

                # 按日期编号匹配，避免调整行程天数时发生越界。
                previous_dates = {
                    day.dayNumber: day.planDate
                    for day in previous.days
                    if day.planDate is not None
                }

                for day in content.days:
                    if day.dayNumber in previous_dates:
                        day.planDate = previous_dates[day.dayNumber]            

            # 7. 根据对话开始时的草稿快照创建或更新。
            if current is None:
                draft = await self.repository.create(
                    thread_id=thread_id,
                    content=content,
                )
            else:
                draft = await self.repository.update(
                    thread_id=thread_id,
                    draft_id=current.id,
                    version=current.version,
                    content=content,
                )

            # 8. 防止覆盖生成期间用户手动修改的草稿。
            if draft is None:
                raise PlanDraftConflictError()

        return PlanDraftResponse.model_validate(draft)


    async def get_current(
        self,
        thread_id: UUID,
        user_id: int,
    ) -> PlanDraft | None:
        """校验会话归属并查询当前草稿，供前端和 Agent 使用。"""

        # 会话不存在或不属于当前用户时，统一返回 404。
        await self.thread_service.get_owned(thread_id, user_id)

        # 新建会话或已删除草稿的会话允许没有草稿。
        return await self.repository.find_by_thread_id(thread_id)


    async def update(
        self,
        thread_id: UUID,
        user_id: int,
        request: PlanDraftUpdate,
    ) -> PlanDraft:
        """用户手动修改当前草稿，不调用模型，不保存正式旅游计划。"""

        async with self.session.begin():
            # 1. 校验会话是否存在且属于当前用户。
            await self.thread_service.get_owned(thread_id, user_id)

            # 2. 校验行程结构及景点上架状态，补充真实景点信息。
            content = await self.prepare_content(request.content)

            # 3. 使用草稿 ID 和版本号进行原子更新。
            draft = await self.repository.update(
                thread_id=thread_id,
                draft_id=request.draft_id,
                version=request.version,
                content=content,
            )

            # 4. 草稿已被修改、删除或重新生成时拒绝覆盖。
            if draft is None:
                raise PlanDraftConflictError()

        return draft


    async def delete(
        self,
        thread_id: UUID,
        user_id: int,
        request: PlanDraftVersion,
    ) -> None:
        """删除当前草稿，保留会话及对话历史。"""

        async with self.session.begin():
            # 校验会话归属。
            await self.thread_service.get_owned(thread_id, user_id)

            # 使用草稿 ID 和版本号进行原子删除。
            deleted = await self.repository.delete(
                thread_id=thread_id,
                draft_id=request.draft_id,
                version=request.version,
            )

            # 防止旧版本请求删除最新草稿。
            if not deleted:
                raise PlanDraftConflictError()
          

    async def prepare_content(
        self,
        form: PlanDraftForm,
    ) -> PlanDraftContent:
        """校验草稿内容，并补充真实景点信息。"""

        # 1. 校验行程天数、活动序号及时间段顺序。
        validate_draft_structure(form, form.travelDays)

        # 2. 收集所有关联的景点 ID，自动去重。
        # 交通、休息等自定义活动不需要查询景点。
        spot_ids = {
            item.scenicSpotId
            for day in form.days
            for item in day.items
            if item.scenicSpotId is not None
        }

        # 3. 使用独立的 MySQL Session 批量查询已上架景点。
        spots = {}

        if spot_ids:
            async with MySQLSessionFactory() as session:
                repository = SpotRepository(session)
                spots = await repository.find_available_by_ids(spot_ids)

            # 提交的景点必须全部存在且已上架。
            if spot_ids != spots.keys():
                raise PlanDraftSpotError()

        # 4. 将编辑表单转换为字典，保留原有日期和预算等信息。
        content = form.model_dump()

        # 5. 使用数据库中的真实景点名称和城市补充回显信息。
        for day in content["days"]:
            for item in day["items"]:
                spot_id = item["scenicSpotId"]

                if spot_id is not None:
                    name, city = spots[spot_id]

                    item["scenicSpotName"] = name
                    item["scenicSpotCity"] = city

        # 6. 转换为完整草稿模型，供后续保存及返回前端。
        return PlanDraftContent.model_validate(content)
