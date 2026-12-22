"""景点查询服务：把 ORM 结果整理成 SpotBrief。"""

from sqlalchemy.ext.asyncio import AsyncSession

from app.common.city import city_aliases
from app.modules.spots.repository import DEFAULT_LIMIT, SpotRepository
from app.modules.spots.schemas import SpotBrief

# 摘要固定截断长度，与提示词的长度预算保持一致。
SUMMARY_MAX_LENGTH = 200


def build_summary(description: str | None, detail: str | None) -> str:
    """description 优先，为空回退 detail，统一截断 200 字。"""
    text = (description or "").strip() or (detail or "").strip()
    return text[:SUMMARY_MAX_LENGTH]


def normalize_tags(tags: list[str] | None) -> list[str]:
    """去除标签首尾空白、空白项和重复项，保留首次出现的顺序。"""
    cleaned = (tag.strip() for tag in tags or [])

    # 利用字典键唯一且保持插入顺序的特性去重。
    return list(dict.fromkeys(tag for tag in cleaned if tag))


class SpotService:
    """景点查询入口，返回纯 Pydantic 对象，不输出 ORM 实体。"""

    def __init__(self, session: AsyncSession):
        self.repository = SpotRepository(session)


    async def search_spots(
        self,
        city: str,
        keyword: str | None = None,
        tags: list[str] | None = None,
        limit: int = DEFAULT_LIMIT,
    ) -> list[SpotBrief]:
        """按城市/关键词/标签查候选景点，最多 limit 条（上限 20）。"""

        spots = await self.repository.find_candidates(
            cities=city_aliases(city),
            keyword=keyword,
            tags=normalize_tags(tags),
            limit=limit,
        )

        if not spots:
            return []

        # 批量取分类和标签，避免逐个景点再查一次。
        spot_ids = [spot.id for spot in spots]
        category_names = await self.repository.find_category_names(spot_ids)
        tag_names = await self.repository.find_tag_names(spot_ids)

        # 只把需要的字段整理成字典，再交给 Pydantic 校验。
        return [
            SpotBrief.model_validate(
                {
                    "id": spot.id,
                    "name": spot.name,
                    "city": spot.city,
                    "category": category_names.get(spot.id),
                    "tags": tag_names.get(spot.id, []),
                    "opening_hours": spot.opening_hours,
                    "suggested_minutes": spot.suggested_minutes,
                    "summary": build_summary(
                        spot.description, spot.detail
                    ),
                }
            )
            for spot in spots
        ]
