"""AI 服务统一日志配置。"""

import logging
import sys


def configure_logging(level: str = "INFO") -> None:
    """初始化应用日志，统一日志格式和输出级别。"""

    # 1. 将字符串日志级别转换为 logging 常量。
    log_level = getattr(logging, level.strip().upper(), logging.INFO)

    # 2. 统一控制台日志格式。
    formatter = logging.Formatter(
        fmt="%(asctime)s | %(levelname)-8s | %(name)s | %(message)s",
        datefmt="%Y-%m-%d %H:%M:%S",
    )

    # 3. 配置 app 命名空间下的所有应用日志。
    app_logger = logging.getLogger("app")
    app_logger.setLevel(log_level)
    app_logger.propagate = False

    # 避免重复初始化时添加多个控制台处理器。
    if not app_logger.handlers:
        console_handler = logging.StreamHandler(sys.stdout)
        console_handler.setFormatter(formatter)
        app_logger.addHandler(console_handler)

    # 4. 减少第三方库的非必要日志输出。
    logging.getLogger("sqlalchemy.engine").setLevel(logging.WARNING)
    logging.getLogger("httpx").setLevel(logging.WARNING)
    logging.getLogger("httpcore").setLevel(logging.WARNING)
    logging.getLogger("psycopg.pool").setLevel(logging.WARNING)


def get_logger(name: str) -> logging.Logger:
    """获取指定模块的日志记录器。"""
    return logging.getLogger(name)
