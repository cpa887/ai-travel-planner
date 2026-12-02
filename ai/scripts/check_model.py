import asyncio

from fastapi import HTTPException

from app.model_client import generate_text


async def main():
    """手动检查 DeepSeek 连接，会调用真实模型，不写入数据库。"""
    try:
        content = await generate_text([
            {
                "role": "system",
                "content": "你是连接检查助手，只回复：连接成功",
            },
            {
                "role": "user",
                "content": "请确认连接。",
            },
        ])
        print("模型回答：", content)
    except HTTPException as exc:
        # 只输出我们定义的错误提示，不打印密钥或原始异常。
        print(f"调用失败（{exc.status_code}）：{exc.detail}")


# 在 ai 目录执行 python -m scripts.check_model；导入模块不会调用模型。
if __name__ == "__main__":
    asyncio.run(main())
