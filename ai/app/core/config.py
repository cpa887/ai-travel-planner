"""从 ai/.env 和进程环境变量读取 AI 服务配置。"""

from pathlib import Path

from psycopg.conninfo import make_conninfo
from pydantic import Field, SecretStr, computed_field, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict
from sqlalchemy.engine import URL

# 以当前文件为基准向上两级，即 ai/ 目录，不依赖终端或 IDE 的启动目录。
APP_ROOT = Path(__file__).resolve().parents[2]


class EnvSettings(BaseSettings):
    """公共配置：固定读取 ai/.env，未定义的字段忽略。"""

    model_config = SettingsConfigDict(
        env_file=(APP_ROOT / ".env",),
        env_file_encoding="utf-8",
        extra="ignore",
    )


class LLMSettings(EnvSettings):
    """DeepSeek 模型配置。"""

    # 模型调用密钥，禁止在 repr 和日志中显示。
    api_key: str = Field(
        default="", alias="DEEPSEEK_API_KEY", repr=False
    )

    # Agent 使用的对话模型。
    model: str = Field(
        default="deepseek-flash", alias="DEEPSEEK_MODEL"
    )


class SecuritySettings(EnvSettings):
    """JWT 用户鉴权及跨域访问配置。"""

    # 与 Java 共用 JWT 签名密钥，使用 UTF-8 编码。
    jwt_secret: SecretStr = Field(
        default=SecretStr(""), alias="JWT_SECRET", repr=False
    )

    # JWT 签发者，与 Java 签发的 iss 保持一致。
    jwt_issuer: str = Field(
        default="travel-api", alias="JWT_ISSUER"
    )

    # 允许直接访问 Python 服务的前端来源。
    cors_allowed_origins: list[str] = Field(
        default_factory=list,
        alias="CORS_ALLOWED_ORIGINS",
    )


class MySQLSettings(EnvSettings):
    """MySQL 业务库配置，供景点和用户身份只读查询使用。"""

    host: str = Field(default="127.0.0.1", alias="MYSQL_HOST")
    port: int = Field(default=3306, alias="MYSQL_PORT")
    name: str = Field(default="travel", alias="MYSQL_NAME")

    # 只读账号不进入 repr。
    user: str = Field(default="", alias="MYSQL_USER", repr=False)
    password: str = Field(default="", alias="MYSQL_PASSWORD", repr=False)
    charset: str = Field(default="utf8mb4", alias="MYSQL_CHARSET")
    # MySQL RSA 公钥路径，用于非 TLS 连接时的密码加密认证。
    public_key_path: Path | None = Field(
        default=None, alias="MYSQL_PUBLIC_KEY_PATH"
    )

    # 连接池与调试开关。
    echo: bool = Field(default=False, alias="MYSQL_ECHO")
    pool_size: int = Field(default=5, alias="MYSQL_POOL_SIZE")
    max_overflow: int = Field(default=10, alias="MYSQL_MAX_OVERFLOW")
    pool_recycle: int = Field(default=1800, alias="MYSQL_POOL_RECYCLE")

    @field_validator("public_key_path", mode="before")
    @classmethod
    def normalize_public_key_path(cls, value: object) -> object:
        """未配置公钥路径时统一转换为 None。"""
        if isinstance(value, str) and not value.strip():
            return None
        return value

    @computed_field(repr=False)
    @property
    def url(self) -> str:
        """拼接异步 MySQL 连接串，账号密码为空时不写入 URL。

        使用 SQLAlchemy 的 URL 构建器，由它负责用户名、密码和库名的转义；
        pydantic 的 MySQLDsn.build 实测遇到含特殊字符的密码会报
        invalid port number，因此不采用。
        """
        return URL.create(
            drivername="mysql+asyncmy",
            username=self.user or None,
            password=self.password or None,
            host=self.host,
            port=self.port,
            database=self.name,
            query={"charset": self.charset},
        ).render_as_string(hide_password=False)


class PostgresSettings(EnvSettings):
    """PostgreSQL 配置，供会话业务和 LangGraph Checkpointer 使用。"""

    host: str = Field(default="127.0.0.1", alias="POSTGRES_HOST")
    port: int = Field(default=5432, alias="POSTGRES_PORT")
    name: str = Field(default="travel", alias="POSTGRES_NAME")

    # 数据库账号和密码不进入 repr。
    user: str = Field(default="postgres", alias="POSTGRES_USER", repr=False)
    password: SecretStr = Field(
        default=SecretStr(""),
        alias="POSTGRES_PASSWORD",
        repr=False,
        exclude=True,
    )

    # SQLAlchemy 业务数据库连接池。
    echo: bool = Field(default=False, alias="POSTGRES_ECHO")
    pool_size: int = Field(default=5, alias="POSTGRES_POOL_SIZE", ge=1)
    max_overflow: int = Field(default=10, alias="POSTGRES_MAX_OVERFLOW", ge=0)
    pool_recycle: int = Field(default=1800, alias="POSTGRES_POOL_RECYCLE", ge=1)

    # Checkpointer 专用连接池。
    checkpoint_pool_min_size: int = Field(
        default=1, alias="POSTGRES_CHECKPOINT_POOL_MIN_SIZE", ge=1
    )
    checkpoint_pool_max_size: int = Field(
        default=5, alias="POSTGRES_CHECKPOINT_POOL_MAX_SIZE", ge=1
    )

    @property
    def url(self) -> URL:
        """构建 SQLAlchemy 异步 PostgreSQL 连接地址。"""
        return URL.create(
            drivername="postgresql+asyncpg",
            username=self.user,
            password=self.password.get_secret_value(),
            host=self.host,
            port=self.port,
            database=self.name,
        )

    @property
    def checkpoint_url(self) -> str:
        """构建 psycopg 连接信息，由驱动负责特殊字符转义。"""
        return make_conninfo(
            host=self.host,
            port=self.port,
            dbname=self.name,
            user=self.user,
            password=self.password.get_secret_value(),
        )


class Settings(BaseSettings):
    """AI 服务配置；按领域分组，避免字段名互相污染。"""

    llm: LLMSettings = Field(default_factory=LLMSettings)
    security: SecuritySettings = Field(default_factory=SecuritySettings)
    mysql: MySQLSettings = Field(default_factory=MySQLSettings)
    postgres: PostgresSettings = Field(default_factory=PostgresSettings)

 
# 项目启动直接初始化。
settings = Settings()
