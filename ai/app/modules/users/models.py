"""用户身份只读模型，仅映射鉴权需要的字段。"""

from sqlalchemy import BigInteger, String
from sqlalchemy.orm import Mapped, mapped_column

from app.common.models import Base, CreateAtMixin


class AppUser(Base, CreateAtMixin):
    """用户表，供 JWT 身份查询和账号状态校验使用。"""

    __tablename__ = "app_user"

    id: Mapped[int] = mapped_column(
        BigInteger, primary_key=True, autoincrement=True
    )

    # JWT 的 sub 对应数据库中的登录用户名。
    username: Mapped[str] = mapped_column(String(32), unique=True)
    # 用户角色：USER / ADMIN。
    role: Mapped[str] = mapped_column(String(16))
    # 用户状态：ACTIVE / DISABLED。
    status: Mapped[str] = mapped_column(String(16))
