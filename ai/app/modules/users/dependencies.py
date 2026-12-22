"""用户鉴权相关的 FastAPI 依赖。"""

from datetime import datetime, timedelta, timezone
from typing import Annotated

from fastapi import Depends
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from jwt.exceptions import InvalidTokenError
from sqlalchemy.exc import SQLAlchemyError

from app.core.security import verify_token
from app.infra.mysql import MySQLSessionFactory
from app.modules.users.exceptions import (
    AuthenticationError,
    AuthServiceError,
    PermissionDeniedError,
    UserDisabledError,
)
from app.modules.users.repository import UserRepository
from app.modules.users.schemas import CurrentUser


# MySQL created_at 使用本地东八区时间，不携带时区信息。
MYSQL_TIMEZONE = timezone(timedelta(hours=8))
# 由 FastAPI 提取 Bearer Token，认证异常交给我们统一处理。
bearer_scheme = HTTPBearer(auto_error=False)


async def get_current_user(
    credentials: Annotated[
        HTTPAuthorizationCredentials | None,
        Depends(bearer_scheme),
    ],
) -> CurrentUser:
    """验证 JWT 并查询当前用户，返回可信的登录身份。"""

    # 1. 检查是否携带有效格式的 Bearer Token。
    if credentials is None:
        raise AuthenticationError()

    # 2. 验证 JWT 签名、有效期及必要字段。
    try:
        claims = verify_token(credentials.credentials)
    except InvalidTokenError:
        raise AuthenticationError() from None
    except RuntimeError:
        raise AuthServiceError() from None

    # 3. 根据 JWT 中的用户名查询真实用户身份。
    try:
        async with MySQLSessionFactory() as session:
            repository = UserRepository(session)
            user = await repository.find_by_username(claims.username)
    except SQLAlchemyError:
        raise AuthServiceError() from None

    # 4. 用户已删除或身份信息不一致。
    if user is None or user.username != claims.username:
        raise AuthenticationError()

    # 5. 用户已被禁用。
    if user.status != "ACTIVE":
        raise UserDisabledError()

    # 6. 数据库角色发生变化，原有登录凭证失效。
    if user.role != claims.role:
        raise AuthenticationError()
    
    # 7. 拒绝早于当前账号创建时间签发的 Token，
    # 降低用户删除后同名重新注册导致的身份冒用风险。
    created_at = user.created_at.replace(tzinfo=MYSQL_TIMEZONE)
    issued_at = datetime.fromtimestamp(claims.issued_at, tz=timezone.utc)

    if issued_at < created_at:
        raise AuthenticationError()

    # 8. 使用数据库中的真实用户信息构建当前登录身份。
    return CurrentUser(
        id=user.id,
        username=user.username,
        role=user.role,
    )


async def require_user(
    current_user: Annotated[CurrentUser, Depends(get_current_user)],
) -> CurrentUser:
    """仅允许普通用户访问 AI 业务接口，禁止管理员访问。"""

    if current_user.role != "USER":
        raise PermissionDeniedError()

    return current_user
