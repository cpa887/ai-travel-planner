"""在 ai 目录执行 python -m scripts.check_model，调用真实模型，不访问数据库。"""

import asyncio
import sys

from langchain.chat_models import init_chat_model

from app.core.config import settings


async def main():
    try:
        # 只检查模型连接，不加载 Agent 工具或数据库。
        if not settings.llm.api_key.strip():
            sys.exit("DeepSeek API Key 尚未配置")
        model = init_chat_model(
            model=settings.llm.model,
            model_provider="deepseek",
            api_key=settings.llm.api_key,
            timeout=60,
            max_retries=2,
            extra_body={"thinking": {"type": "disabled"}},
        )
        reply = await model.ainvoke("请只回复：连接成功")
    except Exception as exc:
        # 不打印供应商原始错误或凭证。
        sys.exit(f"模型连接失败（{type(exc).__name__}），请核对配置和网络。")
    if not reply.content:
        sys.exit("模型未返回有效内容")
    print("模型回答：", reply.content)


if __name__ == "__main__":
    asyncio.run(main())
