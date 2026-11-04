"""从环境变量读取 AI 服务配置。"""
import os
from dataclasses import dataclass, field


@dataclass(frozen=True)
class Settings:
    """AI 服务配置，优先读取环境变量。"""

    # 地址统一去掉末尾斜杠，后续只追加 /chat/completions。
    modelscope_base_url: str = field(
        default_factory=lambda: os.getenv(
            "MODELSCOPE_BASE_URL",
            "https://api-inference.modelscope.cn/v1",
        ).strip().rstrip("/")
    )

    # repr=False 避免打印配置对象时意外显示 Token。
    modelscope_api_key: str = field(
        default_factory=lambda: os.getenv(
            "MODELSCOPE_API_KEY", ""
        ).strip(),
        repr=False,
    )

    # 可以通过环境变量切换模型，不写死在调用逻辑中。
    modelscope_model: str = field(
        default_factory=lambda: os.getenv(
            "MODELSCOPE_MODEL", "Qwen/Qwen3.5-35B-A3B"
        ).strip()
    )

    # Java 与 Python 之间的调用密钥，与魔搭 Token 分开。
    internal_api_key: str = field(
        default_factory=lambda: os.getenv(
            "AI_INTERNAL_API_KEY", ""
        ).strip(),
        repr=False,
    )

settings = Settings()
