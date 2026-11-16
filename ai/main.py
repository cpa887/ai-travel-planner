import logging
import secrets
from typing import Annotated

from fastapi import FastAPI, Header, HTTPException

from app.config import settings
from app.planner import generate_plan, analyze_conversation
from app.schemas import (
    GeneratePlanRequest,
    TravelPlanDraft,
    AnalyzeConversationRequest,
    AnalyzeConversationResponse,
)

logger = logging.getLogger("uvicorn.error")

# 创建内部 AI 服务，供 Java 后端调用。
app = FastAPI(title="旅游 AI 服务")


@app.get("/health")
def health() -> dict[str, str]:
    """检查服务是否运行，不调用模型、不消耗额度。"""
    return {"status": "ok"}


def verify_internal_key(internal_key: str | None) -> None:
  """校验 Java 调用 Python 的内部密钥，不输出密钥内容。"""
  if not settings.internal_api_key:
    raise HTTPException(
      status_code=503,
      detail="AI 内部调用密钥尚未配置",
    )

  # 使用安全比较，并保留对异常请求头内容的兼容。
  if internal_key is None or not secrets.compare_digest(
    internal_key.encode("utf-8"),
    settings.internal_api_key.encode("utf-8"),
  ):
    raise HTTPException(
      status_code=403,
      detail="无权调用 AI 内部接口",
    )


@app.post("/internal/travel-plans/generate", response_model=TravelPlanDraft)
async def generate(
    request: GeneratePlanRequest,
    internal_key: Annotated[
        str | None, Header(alias="X-Internal-Key")
    ] = None,
) -> TravelPlanDraft:
    """供 Java 后端调用，返回经过校验的行程草稿。"""
    verify_internal_key(internal_key)

    try:
        return await generate_plan(request)
    except HTTPException as exc:
        # 统一记录一次安全错误摘要，不记录密钥、请求正文或模型原文。
        logger.warning(
            "行程生成失败：status=%s，reason=%s",
            exc.status_code,
            exc.detail,
        )
        raise


@app.post("/internal/conversations/analyze",response_model=AnalyzeConversationResponse)
async def analyze(
    request: AnalyzeConversationRequest,
    internal_key: Annotated[
        str | None, Header(alias="X-Internal-Key")
    ] = None,
) -> AnalyzeConversationResponse:
    """供 Java 识别本轮旅游需求，不生成或保存行程。"""
    verify_internal_key(internal_key)

    try:
        return await analyze_conversation(request)
    except HTTPException as exc:
        # 只记录安全错误摘要，不记录对话正文或模型原文。
        logger.warning(
            "需求识别失败：status=%s，reason=%s",
            exc.status_code,
            exc.detail,
        )
        raise


if __name__ == "__main__":
    import uvicorn

    uvicorn.run(app, host="127.0.0.1", port=8001)
