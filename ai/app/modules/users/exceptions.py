from app.core.exceptions import ApplicationError


class AuthenticationError(ApplicationError):
    """未登录、凭证无效或登录身份已失效。"""

    status_code = 401
    message = "未登录或登录已失效"
    headers = {"WWW-Authenticate": "Bearer"}


class PermissionDeniedError(ApplicationError):
    """当前用户没有访问权限。"""

    status_code = 403
    message = "无权访问该资源"


class UserDisabledError(ApplicationError):
    """当前用户已被禁用。"""

    status_code = 403
    message = "当前用户已被禁用"


class AuthServiceError(ApplicationError):
    """认证配置异常或身份查询服务暂时不可用。"""

    status_code = 503
    message = "认证服务暂时不可用"