"""AI 会话管理接口。"""

from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Request, Response, status
from fastapi.exceptions import RequestValidationError
from sqlalchemy.ext.asyncio import AsyncSession

from app.infra.postgres import get_postgres_session
from app.modules.chat_thread.schemas import (
    ChatHistoryResponse,
    ChatThreadCreate,
    ChatThreadResponse,
)
from app.modules.chat_thread.service import ChatThreadService
from app.modules.users.dependencies import require_user
from app.modules.users.schemas import CurrentUser


router = APIRouter(
    prefix="/api/v1/chat-threads",
    tags=["AI 会话管理"],
)


async def get_service(
    request: Request,
    session: Annotated[AsyncSession, Depends(get_postgres_session)],
) -> ChatThreadService:
    """注入 PostgreSQL Session 和旅游规划 Agent。"""

    return ChatThreadService(
        session=session,
        agent=request.app.state.agent,
    )


@router.post(
    "",
    response_model=ChatThreadResponse,
    status_code=status.HTTP_201_CREATED,
    summary="创建会话",
)
async def create_chat_thread(
    request: ChatThreadCreate,
    current_user: Annotated[CurrentUser, Depends(require_user)],
    service: Annotated[ChatThreadService, Depends(get_service)],
) -> ChatThreadResponse:
    """为当前登录用户创建会话。"""

    thread = await service.add(
        user_id=current_user.id,
        title=request.title,
    )

    return ChatThreadResponse.model_validate(thread)


@router.get(
    "",
    response_model=list[ChatThreadResponse],
    summary="查询会话列表",
)
async def list_chat_threads(
    current_user: Annotated[CurrentUser, Depends(require_user)],
    service: Annotated[ChatThreadService, Depends(get_service)],
) -> list[ChatThreadResponse]:
    """查询当前登录用户的会话列表。"""

    threads = await service.list_by_user(current_user.id)

    return [
        ChatThreadResponse.model_validate(thread)
        for thread in threads
    ]


@router.get(
    "/{thread_id}/messages",
    response_model=ChatHistoryResponse,
    summary="获取会话历史消息",
)
async def get_chat_history(
    thread_id: UUID,
    current_user: Annotated[CurrentUser, Depends(require_user)],
    service: Annotated[ChatThreadService, Depends(get_service)],
) -> ChatHistoryResponse:
    """获取当前用户指定会话的历史消息。"""

    return await service.get_history(
        thread_id=thread_id,
        user_id=current_user.id,
    )


@router.patch(
    "/{thread_id}",
    response_model=ChatThreadResponse,
    summary="修改会话标题",
)
async def rename_chat_thread(
    thread_id: UUID,
    request: ChatThreadCreate,
    current_user: Annotated[CurrentUser, Depends(require_user)],
    service: Annotated[ChatThreadService, Depends(get_service)],
) -> ChatThreadResponse:
    """修改当前登录用户的会话标题。"""

    # 创建和重命名共用请求模型，重命名时必须显式提交标题。
    if "title" not in request.model_fields_set:
        raise RequestValidationError([
            {
                "type": "missing",
                "loc": ("body", "title"),
                "msg": "请提供会话标题",
                "input": {},
            }
        ])

    thread = await service.rename(
        thread_id=thread_id,
        user_id=current_user.id,
        title=request.title,
    )

    return ChatThreadResponse.model_validate(thread)


@router.delete(
    "/{thread_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="删除会话",
)
async def delete_chat_thread(
    thread_id: UUID,
    current_user: Annotated[CurrentUser, Depends(require_user)],
    service: Annotated[ChatThreadService, Depends(get_service)],
) -> Response:
    """删除当前登录用户的会话及对应 Checkpoint。"""

    await service.delete(
        thread_id=thread_id,
        user_id=current_user.id,
    )

    return Response(status_code=status.HTTP_204_NO_CONTENT)
