"""旅游 AI 对话业务服务。"""

from collections.abc import AsyncIterator
from uuid import UUID

from fastapi.sse import ServerSentEvent
from langchain_core.messages import AIMessage, HumanMessage
from langgraph.graph.state import CompiledStateGraph

from app.agents.context import TravelAgentContext
from app.infra.postgres import PostgresSessionFactory
from app.modules.chat.schemas import ChatRequest
from app.modules.plan_draft.schemas import PlanDraftResponse
from app.modules.plan_draft.service import PlanDraftService
from app.modules.chat_thread.repository import ChatThreadRepository

from app.core.exceptions import ApplicationError
from app.core.logging import get_logger

logger = get_logger(__name__)


class ChatService:
    """负责 Agent 对话执行及旅游计划草稿处理。"""

    def __init__(self, agent: CompiledStateGraph):
        self.agent = agent


    async def stream_chat(
        self,
        request: ChatRequest,
        context: TravelAgentContext,
    ) -> AsyncIterator[ServerSentEvent]:
        """调用旅游规划 Agent，流式返回对话内容。"""

        # 1. 构建本轮用户输入，历史消息由 Checkpointer 自动恢复。
        agent_input = {
            "messages": [HumanMessage(content=request.message)]
        }

        # 2. 使用已校验的会话 ID 隔离不同会话的上下文。
        config = {
            "configurable": {
                "thread_id": str(context.thread_id)
            }
        }

        try:
            # 3. 流式返回 Agent 生成的文字内容。
            async for message, _ in self.agent.astream(
                agent_input,
                config=config,
                context=context,
                stream_mode="messages",
            ):
                if isinstance(message, AIMessage) and message.text:
                    yield ServerSentEvent(
                        event="message",
                        data=message.text,
                    )

            # 4. 对话正常完成后刷新会话时间，使最近使用的会话排在前面。
            try:
                async with PostgresSessionFactory.begin() as session:
                    await ChatThreadRepository(session).touch(
                        thread_id=context.thread_id,
                        user_id=context.user_id,
                    )

            except Exception as exc:
                # 更新时间失败不影响已经完成的对话及草稿返回。
                logger.warning(
                    "会话更新时间刷新失败，异常类型：%s",
                    type(exc).__name__,
                )

            # 5. 返回本轮成功保存的完整旅游计划草稿。
            if context.saved_draft is not None:
                yield ServerSentEvent(
                    event="draft",
                    data=context.saved_draft.model_dump(mode="json"),
                )

        except ApplicationError as exc:
            # 业务异常，保留原有错误码和提示。
            yield ServerSentEvent(
                event="error",
                data={
                    "code": exc.status_code,
                    "message": exc.message,
                },
            )
            return

        except Exception as exc:
            # 未知异常，避免向前端暴露内部错误信息。
            logger.error(
                "AI 流式对话失败，异常类型：%s",
                type(exc).__name__,
            )

            yield ServerSentEvent(
                event="error",
                data={
                    "code": 500,
                    "message": "AI 对话失败，请稍后重试",
                },
            )
            return

        # 6. 正常结束本轮对话。
        yield ServerSentEvent(
            event="done",
            data="[DONE]",
        )


    async def build_context(
        self,
        thread_id: UUID,
        user_id: int,
    ) -> TravelAgentContext:
        """校验会话归属并构建本轮 Agent 运行时上下文。"""

        # 使用独立的 PostgreSQL Session 读取当前草稿。
        async with PostgresSessionFactory() as session:
            draft_service = PlanDraftService(
                session=session,
                agent=self.agent,
            )

            # 复用已有会话归属校验及草稿查询逻辑。
            draft = await draft_service.get_current(
                thread_id=thread_id,
                user_id=user_id,
            )

            # 在 Session 关闭前转换为独立的草稿快照。
            current_draft = (
                PlanDraftResponse.model_validate(draft)
                if draft is not None
                else None
            )

        # 每轮对话创建独立上下文，候选景点集合自动初始化为空。
        return TravelAgentContext(
            user_id=user_id,
            thread_id=thread_id,
            current_draft=current_draft,
        )
