"""旅游计划草稿管理接口。"""

from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Request, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.infra.postgres import get_postgres_session
from app.modules.plan_draft.schemas import (
    PlanDraftResponse,
    PlanDraftUpdate,
    PlanDraftVersion,
)
from app.modules.plan_draft.service import PlanDraftService
from app.modules.users.dependencies import require_user
from app.modules.users.schemas import CurrentUser


router = APIRouter(
    prefix="/api/v1/chat-threads",
    tags=["旅游计划草稿管理"],
)


async def get_service(
    request: Request,
    session: Annotated[AsyncSession, Depends(get_postgres_session)],
) -> PlanDraftService:
    """注入 PostgreSQL Session 和旅游规划 Agent。"""

    return PlanDraftService(
        session=session,
        agent=request.app.state.agent,
    )


@router.get(
    "/{thread_id}/draft",
    response_model=PlanDraftResponse | None,
    summary="查询当前会话的旅游计划草稿",
)
async def get_plan_draft(
    thread_id: UUID,
    current_user: Annotated[CurrentUser, Depends(require_user)],
    service: Annotated[PlanDraftService, Depends(get_service)],
) -> PlanDraftResponse | None:
    """查询当前草稿，尚未生成或已删除时返回 null。"""

    draft = await service.get_current(
        thread_id=thread_id,
        user_id=current_user.id,
    )

    if draft is None:
        return None

    return PlanDraftResponse.model_validate(draft)


@router.put(
    "/{thread_id}/draft",
    response_model=PlanDraftResponse,
    summary="修改当前会话的旅游计划草稿",
)
async def update_plan_draft(
    thread_id: UUID,
    request: PlanDraftUpdate,
    current_user: Annotated[CurrentUser, Depends(require_user)],
    service: Annotated[PlanDraftService, Depends(get_service)],
) -> PlanDraftResponse:
    """保存用户手动修改的草稿，不调用 AI，不创建正式旅游计划。"""

    draft = await service.update(
        thread_id=thread_id,
        user_id=current_user.id,
        request=request,
    )

    return PlanDraftResponse.model_validate(draft)
    

@router.delete(
    "/{thread_id}/draft",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="删除当前会话的旅游计划草稿",
)
async def delete_plan_draft(
    thread_id: UUID,
    request: PlanDraftVersion,
    current_user: Annotated[CurrentUser, Depends(require_user)],
    service: Annotated[PlanDraftService, Depends(get_service)],
) -> Response:
    """删除当前草稿，保留会话、历史消息及 Agent 上下文。"""

    await service.delete(
        thread_id=thread_id,
        user_id=current_user.id,
        request=request,
    )

    return Response(status_code=status.HTTP_204_NO_CONTENT)