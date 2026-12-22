"""旅游 AI 流式对话接口。"""

from collections.abc import AsyncIterator
from typing import Annotated

from fastapi import APIRouter, Depends, Request
from fastapi.sse import EventSourceResponse, ServerSentEvent

from app.agents.context import TravelAgentContext
from app.modules.chat.schemas import ChatRequest
from app.modules.chat.service import ChatService
from app.modules.chat_thread.exceptions import AgentUnavailableError
from app.modules.users.dependencies import require_user
from app.modules.users.schemas import CurrentUser


router = APIRouter(
    prefix="/api/v1/chat",
    tags=["AI 流式对话"],
)


async def get_chat_service(
    request: Request,
) -> ChatService:
    """获取应用启动时初始化的旅游规划 Agent。"""

    agent = request.app.state.agent

    if agent is None:
        raise AgentUnavailableError()

    return ChatService(agent)


async def get_chat_context(
    chat_request: ChatRequest,
    current_user: Annotated[CurrentUser, Depends(require_user)],
    service: Annotated[ChatService, Depends(get_chat_service)],
) -> TravelAgentContext:
    """在 SSE 响应开始前校验会话归属并构建运行时上下文。"""

    return await service.build_context(
        thread_id=chat_request.thread_id,
        user_id=current_user.id,
    )


@router.post(
    "",
    response_class=EventSourceResponse,
    summary="与旅游规划 Agent 进行流式对话",
)
async def chat(
    chat_request: ChatRequest,
    context: Annotated[TravelAgentContext, Depends(get_chat_context)],
    service: Annotated[ChatService, Depends(get_chat_service)],
) -> AsyncIterator[ServerSentEvent]:
    """发送用户消息，流式返回 AI 回复及本轮生成的旅游计划草稿。"""

    async for event in service.stream_chat(chat_request, context):
        yield event
