"""用户身份只读查询。"""

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.modules.users.models import AppUser


class UserRepository:
    """用户身份查询入口，只读，不写库。"""

    def __init__(self, session: AsyncSession):
        self.session = session


    async def find_by_username(self, username: str) -> AppUser | None:
        """根据 JWT 中的用户名查询用户身份信息。"""

        stmt = select(AppUser).where(
            AppUser.username == username
        )

        result = await self.session.execute(stmt)
        return result.scalar_one_or_none()


    async def find_existing_ids(
      self,
      user_ids: list[int],
    ) -> list[int]:
      """批量查询仍然存在的用户 ID，不限制用户状态和角色。"""

      if not user_ids:
        return []

      stmt = select(AppUser.id).where(
        AppUser.id.in_(user_ids)
      )

      result = await self.session.scalars(stmt)
      return list(result.all())
