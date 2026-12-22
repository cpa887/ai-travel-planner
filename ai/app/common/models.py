"""数据库模型基类与公共时间戳字段。"""

from datetime import datetime

from sqlalchemy import DateTime, func
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column


class Base(DeclarativeBase):
    """所有表模型的基础类，统一调试输出。"""

    def __repr__(self) -> str:
        """时间字段格式化为字符串，跳过下划线开头的内部属性。"""
        cls_name = self.__class__.__name__
        attrs: dict[str, object] = {}
        for key, val in vars(self).items():
            if key.startswith("_"):
                continue
            if isinstance(val, datetime):
                attrs[key] = val.strftime("%Y-%m-%d %H:%M:%S")
            else:
                attrs[key] = val
        return f"{cls_name}({attrs})"


class CreateAtMixin:
    """创建时间，插入时由数据库自动生成。"""

    created_at: Mapped[datetime] = mapped_column(
        DateTime().with_variant(DateTime(timezone=True), "postgresql"),
        server_default=func.now(),
    )


class UpdateAtMixin:
    """更新时间，插入时由数据库生成，更新时由 ORM 自动刷新。"""

    updated_at: Mapped[datetime] = mapped_column(
        DateTime().with_variant(DateTime(timezone=True), "postgresql"),
        server_default=func.now(),
        onupdate=func.now(),
    )
