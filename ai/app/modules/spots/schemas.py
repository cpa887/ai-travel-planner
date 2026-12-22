"""景点模块的数据结构，只暴露提示词需要的字段。"""

from typing import Annotated

from pydantic import ConfigDict, Field

from app.common.schemas import BaseSchema


class SpotBrief(BaseSchema):
    """景点候选摘要，不携带 ORM 对象或数据库内部字段。"""

    model_config = ConfigDict(
        from_attributes=False,          # 按字段映射校验，不自动读取 ORM 对象属性。
    )

    id: int = Field(gt=0)
    name: str = Field(min_length=1, max_length=100)
    city: str = Field(min_length=1, max_length=50)

    # 一个景点最多一个分类，未绑定分类时为 None。
    category: str | None = Field(default=None, max_length=100)

    # 按标签 ID 升序，最多 20 个。
    tags: list[
        Annotated[str, Field(min_length=1, max_length=100)]
    ] = Field(default_factory=list, max_length=20)

    opening_hours: str | None = Field(default=None, max_length=255)
    suggested_minutes: int | None = Field(default=None, gt=0)

    # description 优先，为空回退 detail，统一截断 200 字。
    summary: str = Field(default="", max_length=200)
