
import sys
from contextlib import AsyncExitStack, asynccontextmanager


from app.core.logging import configure_logging, get_logger
from app.infra.mysql import check_mysql, close_mysql
from app.infra.postgres import check_postgres, close_postgres
from app.infra.checkpointer import init_checkpointer, close_checkpointer
from app.modules.chat_thread.router import router as chat_thread_router
from app.modules.chat_thread.cleanup import cleanup_deleted_user_threads
from app.agents.travel_planner import init_travel_planner

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse
from fastapi.middleware.cors import CORSMiddleware

from app.core.config import settings
from app.core.exceptions import ApplicationError
from app.modules.plan_draft.router import router as plan_draft_router
from app.modules.chat.router import router as chat_router

# 固定入口模块的日志名称，兼容直接运行和模块导入。
logger = get_logger("app.main")


@asynccontextmanager
async def lifespan(app: FastAPI):
    """统一管理 AI 服务启动和关闭时的基础设施资源。"""

    # 1. 初始化统一日志。
    configure_logging()
    logger.info("旅游 AI 服务启动中...")

    async with AsyncExitStack() as stack:
        # 2. 注册数据库清理方法，退出时按注册的逆序执行。
        stack.push_async_callback(close_mysql)
        stack.push_async_callback(close_postgres)

        # 3. 检查 MySQL 和 PostgreSQL 业务数据库连接。
        await check_mysql()
        await check_postgres()

        # 4. 初始化 Checkpointer，成功后注册关闭方法。
        checkpointer = await init_checkpointer()
        stack.push_async_callback(close_checkpointer)

       # 5. 初始化旅游规划 Agent，复用 PostgreSQL Checkpointer。
        # 初始化失败时保留基础会话及草稿管理功能。
        try:
            app.state.agent = init_travel_planner(checkpointer)

        except Exception as exc:
            app.state.agent = None
            logger.error(
                "旅游规划 Agent 初始化失败，异常类型：%s",
                type(exc).__name__,
            )

        # 6. 清理已删除用户遗留的会话及 Checkpoint。
        # Agent 不可用时跳过清理，等待下次启动重试。
        if app.state.agent is not None:
            try:
                await cleanup_deleted_user_threads(app.state.agent)

            except Exception as exc:
                logger.error(
                    "已删除用户的会话清理失败，异常类型：%s",
                    type(exc).__name__,
                )
        else:
            logger.warning("旅游规划 Agent 不可用，跳过本次会话清理")

        logger.info("旅游 AI 服务启动成功")

        try:
            yield
        finally:
            logger.info("旅游 AI 服务关闭中...")
           # 移除应用持有的 Agent 引用。
            del app.state.agent

    logger.info("旅游 AI 服务已关闭")


# 创建独立的旅游 AI 服务。
app = FastAPI(
    title="旅游 AI 服务",
    lifespan=lifespan,
)


# 配置跨域访问，允许指定的前端来源携带 JWT 直接请求 AI 服务。
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.security.cors_allowed_origins,
    allow_credentials=False,
    allow_methods=["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
    allow_headers=["Authorization", "Content-Type"],
)


@app.exception_handler(ApplicationError)
async def handle_application_error(
    request: Request,
    exc: ApplicationError,
) -> JSONResponse:
    """统一处理业务异常，保持与 Java 后端一致的响应结构。"""

    return JSONResponse(
        status_code=exc.status_code,
        content={
            "code": exc.status_code,
            "message": exc.message,
            "data": None,
        },
        headers=exc.headers,
    )


# 注册 AI 会话管理接口。
app.include_router(chat_thread_router)
app.include_router(plan_draft_router)
app.include_router(chat_router)


@app.get("/health")
def health() -> dict[str, str]:
    """检查服务是否运行，不调用模型、不消耗额度。"""
    return {"status": "ok"}



if __name__ == "__main__":
    import uvicorn

    uvicorn.run(
        app,
        host="127.0.0.1",
        port=8001,
        # Windows 下 psycopg 异步连接需要 SelectorEventLoop。
        loop="asyncio:SelectorEventLoop" if sys.platform == "win32" else "auto",
    )
