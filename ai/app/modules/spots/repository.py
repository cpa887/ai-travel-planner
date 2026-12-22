"""景点候选查询，只用 select + 绑定参数。"""

from sqlalchemy import exists, or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.modules.spots.models import (
    ScenicCategory,
    ScenicSpot,
    ScenicSpotCategory,
    ScenicSpotTag,
    ScenicTag,
)

# 默认返回条数与上限，避免调用方一次拉太多。
DEFAULT_LIMIT = 10
MAX_LIMIT = 20

# 每个景点最多带出的标签数。
MAX_TAGS_PER_SPOT = 20


def escape_like(value: str) -> str:
    """转义 LIKE 的通配符；反斜杠必须最先替换，否则会重复转义。"""
    return (
        value.replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")
    )


class SpotRepository:
    """景点查询入口，只读，不写库。"""

    def __init__(self, session: AsyncSession):
        self.session = session


    async def find_available_by_ids(
        self,
        spot_ids: set[int],
    ) -> dict[int, tuple[str, str]]:
        """根据景点 ID 批量查询已上架景点，返回真实名称和城市。"""

        # 草稿中可能只有交通、休息等自定义活动。
        if not spot_ids:
            return {}

        # 只查询草稿校验及回显需要的字段。
        stmt = (
            select(
                ScenicSpot.id,
                ScenicSpot.name,
                ScenicSpot.city,
            )
            .where(
                ScenicSpot.id.in_(spot_ids),
                ScenicSpot.status == "ON_SALE",
            )
        )

        rows = (await self.session.execute(stmt)).all()

        # 以景点 ID 为键，方便后续校验和补充景点信息。
        return {
            spot_id: (name, city)
            for spot_id, name, city in rows
        }


    async def find_candidates(
        self,
        cities: list[str],
        keyword: str | None = None,
        tags: list[str] | None = None,
        limit: int = DEFAULT_LIMIT,
    ) -> list[ScenicSpot]:
        """按城市/关键词/标签查候选景点，所有条件都用绑定参数。"""

        # 没有城市别名时不可能命中，直接返回，避免无谓的全表扫描。
        if not cities:
            return []

        # LIMIT 兜底：默认 10，最多 20，最小 1。
        safe_limit = min(max(limit, 1), MAX_LIMIT)

        stmt = (
            select(ScenicSpot)
            .where(
                ScenicSpot.status == "ON_SALE",
                ScenicSpot.city.in_(cities),
            )
            .order_by(
                ScenicSpot.view_count.desc(),
                ScenicSpot.id.asc(),
            )
            .limit(safe_limit)
        )

        # 关键词同时匹配名称和简介；通配符必须先转义。
        if keyword is not None and keyword.strip():
            pattern = f"%{escape_like(keyword.strip())}%"
            stmt = stmt.where(
                or_(
                    ScenicSpot.name.like(pattern, escape="\\"),
                    ScenicSpot.description.like(pattern, escape="\\"),
                )
            )

        # 多个标签按 AND 语义：每个标签都必须命中。
        for tag_name in tags or []:
            stmt = stmt.where(
                exists(
                    select(1)
                    .select_from(ScenicSpotTag)
                    .join(
                        ScenicTag,
                        ScenicTag.id == ScenicSpotTag.tag_id,
                    )
                    .where(
                        ScenicSpotTag.scenic_spot_id == ScenicSpot.id,
                        ScenicTag.name == tag_name,
                    )
                )
            )

        result = await self.session.execute(stmt)
        return list(result.scalars().all())


    async def find_category_names(
        self, spot_ids: list[int]
    ) -> dict[int, str]:
        """一次查出这批景点的分类名，一个景点最多一条。"""

        if not spot_ids:
            return {}

        stmt = (
            select(
                ScenicSpotCategory.scenic_spot_id,
                ScenicCategory.name,
            )
            .join(
                ScenicCategory,
                ScenicCategory.id == ScenicSpotCategory.category_id,
            )
            .where(ScenicSpotCategory.scenic_spot_id.in_(spot_ids))
        )

        rows = (await self.session.execute(stmt)).all()
        return {spot_id: name for spot_id, name in rows}


    async def find_tag_names(
        self,
        spot_ids: list[int],
        per_spot_limit: int = MAX_TAGS_PER_SPOT,
    ) -> dict[int, list[str]]:
        """一次查出这批景点的标签名，按标签 ID 升序，每个景点截断。"""

        if not spot_ids:
            return {}

        stmt = (
            select(
                ScenicSpotTag.scenic_spot_id,
                ScenicTag.name,
            )
            .join(ScenicTag, ScenicTag.id == ScenicSpotTag.tag_id)
            .where(ScenicSpotTag.scenic_spot_id.in_(spot_ids))
            # 先按景点分组、再按标签 ID 排序，Python 侧顺序截断即可。
            .order_by(
                ScenicSpotTag.scenic_spot_id.asc(),
                ScenicTag.id.asc(),
            )
        )

        rows = (await self.session.execute(stmt)).all()

        grouped: dict[int, list[str]] = {}
        for spot_id, name in rows:
            names = grouped.setdefault(spot_id, [])
            if len(names) < per_spot_limit:
                names.append(name)

        return grouped
