"""当前登录用户的身份信息。"""

from typing import Literal

from pydantic import ConfigDict, Field

from app.common.schemas import BaseSchema


class CurrentUser(BaseSchema):
    """经过 JWT 验证和数据库状态校验的当前用户。"""

    model_config = ConfigDict(
        frozen=True,                    # 身份验证通过后，禁止重新赋值。
        str_strip_whitespace=False,     # 保留用户名首尾空白，避免改变原始身份信息。
    )

    id: int = Field(gt=0, strict=True)
    username: str = Field(min_length=1, max_length=32)
    role: Literal["USER", "ADMIN"]
