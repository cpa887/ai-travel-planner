"""从环境变量和本地 .env 文件读取 AI 服务配置。"""
import os
from dataclasses import dataclass, field
from pathlib import Path

from dotenv import load_dotenv


# 根据当前文件定位 ai/.env，不依赖终端或 IDE 的启动目录。
ENV_FILE = Path(__file__).resolve().parents[1] / ".env"

load_dotenv(dotenv_path=ENV_FILE, override=False, encoding="utf-8")


@dataclass(frozen=True)
class Settings:
    """AI 服务配置，优先读取环境变量。"""

    # 地址统一去掉末尾斜杠，调用时追加 /chat/completions。
    deepseek_base_url: str = field(
        default_factory=lambda: os.getenv(
            "DEEPSEEK_BASE_URL",
            "https://api.deepseek.com",
        ).strip().rstrip("/")
    )

    # 从环境变量读取密钥，避免打印配置时泄露。
    deepseek_api_key: str = field(
        default_factory=lambda: os.getenv(
            "DEEPSEEK_API_KEY", ""
        ).strip(),
        repr=False,
    )

    # 模型名称允许通过环境变量调整。
    deepseek_model: str = field(
        default_factory=lambda: os.getenv(
          "DEEPSEEK_MODEL", "deepseek-flash"
        ).strip()
    )

    # Java 与 Python 之间的内部调用密钥，与 DeepSeek API Key 分开。。
    internal_api_key: str = field(
        default_factory=lambda: os.getenv(
            "AI_INTERNAL_API_KEY", ""
        ).strip(),
        repr=False,
    )

settings = Settings()
