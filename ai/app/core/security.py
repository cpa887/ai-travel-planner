"""JWT 用户身份凭证验证。"""

from dataclasses import dataclass

import jwt
from jwt.exceptions import InvalidTokenError

from app.core.config import settings


# 与 Java 签发 JWT 时使用的算法保持一致。
JWT_ALGORITHM = "HS256"


@dataclass(frozen=True, slots=True)
class TokenClaims:
    """JWT 验证通过后提取的用户身份信息。"""

    username: str
    role: str
    issued_at: int  # JWT 签发时间，Unix 时间戳，单位为秒。


def verify_token(token: str) -> TokenClaims:
    """验证 Java 签发的 JWT，并提取用户名和角色。"""

    secret = settings.security.jwt_secret.get_secret_value()

    # 未配置密钥时禁止进行 JWT 验证。
    if not secret:
        raise RuntimeError("JWT 签名密钥未配置")

    if not settings.security.jwt_issuer.strip():
        raise RuntimeError("JWT 签发者未配置")

    try:
        payload = jwt.decode(
            token,
            key=secret.encode("utf-8"),
            algorithms=[JWT_ALGORITHM],
            issuer=settings.security.jwt_issuer,
            options={
                "require": ["iss", "sub", "iat", "exp", "role"],
            },
        )
    except (InvalidTokenError, TypeError, ValueError, OverflowError):
        raise InvalidTokenError("登录凭证无效或已过期") from None

    username = payload["sub"]
    role = payload["role"]

    # 用户名必须是非空字符串。
    if not isinstance(username, str) or not username.strip():
        raise InvalidTokenError("登录凭证无效")

    # 角色必须符合当前 Java 系统定义。
    if role not in ("USER", "ADMIN"):
        raise InvalidTokenError("登录凭证无效")

    # Java 签发的时间字段为整数形式的 Unix 时间戳。
    if type(payload["iat"]) is not int or type(payload["exp"]) is not int:
        raise InvalidTokenError("登录凭证无效")

    return TokenClaims(
        username=username,
        role=role,
        issued_at=payload["iat"],

      
    )
