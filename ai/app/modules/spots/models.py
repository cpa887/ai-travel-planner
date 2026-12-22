"""景点相关的 5 张表，只映射本阶段查询用到的字段。"""

from sqlalchemy import (
    BigInteger,
    ForeignKey,
    Integer,
    String,
    Text,
    UniqueConstraint,
)
from sqlalchemy.orm import Mapped, mapped_column

from app.common.models import Base, CreateAtMixin, UpdateAtMixin


class ScenicSpot(Base, CreateAtMixin, UpdateAtMixin):
    """景点主表，status 只取 ON_SALE / OFF_SALE。"""

    __tablename__ = "scenic_spot"

    id: Mapped[int] = mapped_column(
        BigInteger, primary_key=True, autoincrement=True
    )
    name: Mapped[str] = mapped_column(String(100))
    city: Mapped[str] = mapped_column(String(50))

    # 简介长度与建表脚本一致；为空时摘要回退 detail。
    description: Mapped[str | None] = mapped_column(String(500))
    address: Mapped[str | None] = mapped_column(String(255))
    detail: Mapped[str | None] = mapped_column(Text)

    opening_hours: Mapped[str | None] = mapped_column(String(255))
    suggested_minutes: Mapped[int | None] = mapped_column(Integer)
    cover_image_url: Mapped[str | None] = mapped_column(String(500))

    status: Mapped[str] = mapped_column(
        String(20), default="ON_SALE", server_default="ON_SALE"
    )
    view_count: Mapped[int] = mapped_column(
        BigInteger, default=0, server_default="0"
    )


class ScenicCategory(Base, CreateAtMixin, UpdateAtMixin):
    """景点分类，名称唯一。"""

    __tablename__ = "scenic_category"
    __table_args__ = (
        UniqueConstraint("name", name="uk_scenic_category_name"),
    )

    id: Mapped[int] = mapped_column(
        BigInteger, primary_key=True, autoincrement=True
    )
    name: Mapped[str] = mapped_column(String(100))
    description: Mapped[str | None] = mapped_column(String(500))


class ScenicTag(Base, CreateAtMixin, UpdateAtMixin):
    """景点标签，名称唯一。"""

    __tablename__ = "scenic_tag"
    __table_args__ = (
        UniqueConstraint("name", name="uk_scenic_tag_name"),
    )

    id: Mapped[int] = mapped_column(
        BigInteger, primary_key=True, autoincrement=True
    )
    name: Mapped[str] = mapped_column(String(100))
    description: Mapped[str | None] = mapped_column(String(500))


class ScenicSpotCategory(Base):
    """景点与分类的绑定，一个景点最多一条记录。"""

    __tablename__ = "scenic_spot_category"

    scenic_spot_id: Mapped[int] = mapped_column(
        BigInteger,
        ForeignKey("scenic_spot.id", ondelete="CASCADE"),
        primary_key=True,
    )
    category_id: Mapped[int] = mapped_column(
        BigInteger, ForeignKey("scenic_category.id")
    )


class ScenicSpotTag(Base):
    """景点与标签的多对多绑定，同一标签不能重复。"""

    __tablename__ = "scenic_spot_tag"

    scenic_spot_id: Mapped[int] = mapped_column(
        BigInteger,
        ForeignKey("scenic_spot.id", ondelete="CASCADE"),
        primary_key=True,
    )
    tag_id: Mapped[int] = mapped_column(
        BigInteger, ForeignKey("scenic_tag.id"), primary_key=True
    )
