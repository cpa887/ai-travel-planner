import asyncio

import httpx
from fastapi import HTTPException

from app.config import settings


async def request_model(messages: list[dict[str, str]]) -> dict:
    """调用模型，返回内部响应；后续业务层负责解析和校验行程。"""
    if not settings.deepseek_api_key:
        raise HTTPException(
            status_code=503,
            detail="AI 服务尚未配置密钥",
        )

    # 在 DeepSeek 基础地址后追加聊天接口路径。
    url = f"{settings.deepseek_base_url}/chat/completions"

    try:
        # 限制整个调用最多等待 60 秒。
        async with asyncio.timeout(60):
            # async with 会在请求结束后自动关闭客户端连接。
            async with httpx.AsyncClient(
                timeout=httpx.Timeout(50.0, connect=10.0)
            ) as client:
                response = await client.post(
                  url,
                  headers={
                    "Authorization": f"Bearer {settings.deepseek_api_key}",
                  },
                  json={
                    "model": settings.deepseek_model,
                    "messages": messages,
                    "stream": False,
                    "thinking": {"type": "disabled"},  # 关闭思考模式，本次只需要生成行程草稿。
                  },
                )

        if response.status_code == 429:
            raise HTTPException(
                status_code=429,
                detail="模型服务请求过于频繁，请稍后重试",
            )

        # 不向调用方转发模型服务的原始错误正文。
        if response.status_code != 200:
            raise HTTPException(
                status_code=502,
                detail="模型服务暂时不可用，请稍后重试",
            )

        body = response.json()
        if not isinstance(body, dict):
            raise ValueError("模型响应不是 JSON 对象")

        return body

    except (TimeoutError, httpx.TimeoutException):
        raise HTTPException(
            status_code=504,
            detail="AI 生成超时，请稍后重试",
        ) from None
    except httpx.RequestError:
        raise HTTPException(
            status_code=502,
            detail="无法连接模型服务，请稍后重试",
        ) from None
    except ValueError:
        raise HTTPException(
            status_code=502,
            detail="模型响应格式异常，请重新生成",
        ) from None


async def generate_text(messages: list[dict[str, str]]) -> str:
  """提取完整回答，仅供后续行程解析使用。"""
  body = await request_model(messages)

  try:
    # OpenAI 兼容接口将回答放在 choices[0].message.content。
    choice = body["choices"][0]
    finish_reason = choice["finish_reason"]
    content = choice["message"]["content"]
  except (KeyError, IndexError, TypeError):
    raise HTTPException(
      status_code=502,
      detail="模型回答结构异常，请重新生成",
    ) from None

  # 达到输出长度限制时，JSON 可能被截断，不能继续使用。
  if finish_reason == "length":
    raise HTTPException(
      status_code=502,
      detail="模型生成内容过长，未能完整返回，请减少出行天数后重试",
    )

  # 本功能只接受正常结束的文字回答。
  if finish_reason != "stop":
    raise HTTPException(
      status_code=502,
      detail="模型未能正常完成回答，请重新生成",
    )

  if not isinstance(content, str) or not content.strip():
    raise HTTPException(
      status_code=502,
      detail="模型未返回有效内容，请重新生成",
    )

  # 只读取正式回答，不提取或返回 reasoning_content 思考内容。
  return content.strip()
