"""在 ai 目录执行 uv run python -m scripts.check_jwt，验证 Java 登录身份。"""

import asyncio
import warnings
from getpass import GetPassWarning, getpass

from fastapi.security import HTTPAuthorizationCredentials
from sqlalchemy.exc import SQLAlchemyError

from app.core.config import settings
from app.core.exceptions import ApplicationError
from app.infra.mysql import close_mysql
from app.modules.users.dependencies import get_current_user, require_user


async def main() -> int:
    # 只检查配置是否存在，不显示密钥或连接信息。
    if not settings.security.jwt_secret.get_secret_value():
        print("配置检查失败：Python 未读取到 JWT_SECRET。")
        return 1
    if not settings.security.jwt_issuer.strip():
        print("配置检查失败：JWT_ISSUER 为空。")
        return 1

    # 终端无法隐藏输入时直接停止，禁止回退到明文输入。
    with warnings.catch_warnings():
        warnings.simplefilter("error", GetPassWarning)
        token = getpass("请粘贴 Java 登录 Token（输入隐藏），按回车确认：").strip()

    if token.lower().startswith("bearer "):
        token = token[7:].strip()
    if not token:
        print("未输入 Token，已取消。")
        return 1

    try:
        # 直接调用现有依赖，不启动 Web 服务或注册测试路由。
        credentials = HTTPAuthorizationCredentials(scheme="Bearer", credentials=token)
        user = await get_current_user(credentials)
        print(f"身份验证通过：ID={user.id}，用户名={user.username}，角色={user.role}")

        await require_user(user)
        print("AI 普通用户权限校验通过。")
        return 0
    except ApplicationError as exc:
        print(f"校验失败（{exc.status_code}）：{exc.message}")
        # 依赖用 raise ... from None 隐藏了原异常。仅本地脚本读取其类型和错误码。
        cause = exc.__context__
        if isinstance(cause, SQLAlchemyError):
            print("JWT 已验证通过，失败发生在 MySQL 身份查询阶段。")
            args = getattr(getattr(cause, "orig", None), "args", ())
            code = args[0] if args and type(args[0]) is int else None
            if code == 2061:
                # 仅匹配驱动的已知提示，不输出原始异常或连接参数。
                reason = args[1] if len(args) > 1 and isinstance(args[1], str) else ""
                if "Public key retrieval is not allowed" in reason:
                    print("MySQL 2061：驱动拒绝在未加密连接上获取服务器 RSA 公钥。")
                elif "invalid or weak RSA public key" in reason:
                    print("MySQL 2061：服务器 RSA 公钥无效或强度不足。")
                elif "Empty authentication salt" in reason:
                    print("MySQL 2061：服务器返回的认证随机值为空。")
                else:
                    print("MySQL 2061：其他认证插件错误。")
                return 1
            hints = {
                1044: "检查账号对目标数据库的访问权限。",
                1045: "检查 MySQL 账号、密码和授权主机。",
                1049: "检查 MYSQL_NAME 指定的库名。",
                1054: "检查用户表字段与 ORM 映射是否一致。",
                1142: "检查 app_user 的查询授权。",
                1143: "检查 app_user 的列级查询权限。",
                1146: "检查目标库中是否存在 app_user。",
                2003: "检查 MySQL 服务、地址和端口。",
            }
            if code is not None:
                print(f"MySQL 错误码 {code}。", hints.get(code, "请按错误码排查。"))
            else:
                print(f"数据库异常类型：{type(cause).__name__}")
        elif exc.status_code == 503:
            print("JWT 验证阶段发生运行时错误。")
        return 1
    finally:
        await close_mysql()


if __name__ == "__main__":
    try:
        raise SystemExit(asyncio.run(main()))
    except GetPassWarning:
        raise SystemExit("无法隐藏输入，请在本地交互式终端中运行。") from None
    except (KeyboardInterrupt, EOFError):
        raise SystemExit("已取消验证。") from None
    except Exception:
        # 不打印可能包含连接信息或凭证的底层异常。
        raise SystemExit("验证异常，请检查本地配置和 MySQL 连接。") from None
