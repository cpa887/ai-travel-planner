"""AI 会话管理业务逻辑。"""

from uuid import UUID

from langchain_core.messages import AIMessage, HumanMessage
from langgraph.graph.state import CompiledStateGraph

from app.modules.chat_thread.schemas import (
    ChatHistoryResponse,
    ChatMessageResponse,
)
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.logging import get_logger
from app.modules.chat_thread.exceptions import (
    AgentUnavailableError,
    ChatThreadDeleteError,
    ChatThreadNotFoundError,
)
from app.modules.chat_thread.models import ChatThread
from app.modules.chat_thread.repository import ChatThreadRepository

logger = get_logger(__name__)


class ChatThreadService:
    """AI 会话管理服务。"""

    def __init__(
        self,
        session: AsyncSession,
        agent: CompiledStateGraph | None,
    ):
        self.session = session
        self.repository = ChatThreadRepository(session)
        self.agent = agent


    async def add(
        self,
        user_id: int,
        title: str,
    ) -> ChatThread:
        """创建会话，暂不创建 Checkpoint。"""

        async with self.session.begin():
            thread = ChatThread(
                user_id=user_id,
                title=title,
            )

            self.repository.add(thread)

        return thread


    async def list_by_user(
        self,
        user_id: int,
    ) -> list[ChatThread]:
        """查询当前用户的会话列表。"""

        return await self.repository.list_by_user(user_id)


    async def get_history(
        self,
        thread_id: UUID,
        user_id: int,
    ) -> ChatHistoryResponse:
        """从 Agent 最新状态中获取会话历史消息。"""

        # 1. 校验会话归属，禁止读取其他用户的历史消息。
        await self.get_owned(thread_id, user_id)

        if self.agent is None:
          raise AgentUnavailableError()

        # 2. 根据会话 ID 获取 Agent 最新状态。
        config = {"configurable": {"thread_id": str(thread_id)}}
        snapshot = await self.agent.aget_state(config)

        # 3. 只保留用户消息和 AI 回复。
        messages = []

        for message in snapshot.values.get("messages", []):
          if isinstance(message, HumanMessage):
            role = "user"
          elif isinstance(message, AIMessage):
            # 跳过调用工具时产生的中间消息，只展示普通 AI 回复。
            if message.tool_calls or message.invalid_tool_calls:
              continue

            role = "assistant"
          else:
            continue

          # 跳过没有文本内容的消息，例如纯工具调用消息。
          if message.text:
            messages.append(
              ChatMessageResponse(
                role=role,
                content=message.text,
              )
            )

        return ChatHistoryResponse(
          thread_id=thread_id,
          messages=messages,
        )


    async def rename(
        self,
        thread_id: UUID,
        user_id: int,
        title: str,
    ) -> ChatThread:
        """修改当前用户的会话标题。"""

        async with self.session.begin():
            thread = await self.get_owned(thread_id, user_id)

            thread.title = title

            # 执行更新并重新读取数据库生成的更新时间。
            await self.session.flush()
            await self.session.refresh(thread)

        return thread


    async def delete(
        self,
        thread_id: UUID,
        user_id: int,
    ) -> None:
        """先删除 Checkpoint，再删除会话业务记录。"""

        try:
            async with self.session.begin():
                thread = await self.get_owned(thread_id, user_id)

                if self.agent is None:
                  raise AgentUnavailableError()

                # 通过 Agent 获取 Checkpointer，优先清理会话状态。
                await self.agent.checkpointer.adelete_thread(str(thread_id))

                # Checkpoint 清理成功后再删除会话记录。
                await self.repository.delete(thread)

        except (ChatThreadNotFoundError, AgentUnavailableError):
          raise

        except Exception as exc:
            # 保留会话记录以便重试，避免记录敏感的异常内容。
            logger.error(
                "删除 AI 会话失败，异常类型：%s",
                type(exc).__name__,
            )
            raise ChatThreadDeleteError() from exc
      

    async def get_owned(
        self,
        thread_id: UUID,
        user_id: int,
    ) -> ChatThread:
        """查询会话并校验归属，供其他会话业务复用。"""

        thread = await self.repository.find_owned(thread_id, user_id)

        if thread is None:
            raise ChatThreadNotFoundError()

        return thread
