"""应用全局业务异常基类。"""


class ApplicationError(Exception):
    """所有模块的业务异常统一继承此类。"""

    # HTTP 响应状态码，同时作为统一响应中的业务错误码。
    status_code: int = 500
    # 可以安全返回给前端的错误提示。
    message: str = "服务器内部错误"
    # 可选响应头，例如 JWT 认证失败时的 WWW-Authenticate。
    headers: dict[str, str] | None = None
