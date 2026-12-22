"""公共 Pydantic 数据模型基类。"""

from pydantic import BaseModel, ConfigDict


class BaseSchema(BaseModel):
    """统一业务数据模型的基础配置。"""

    model_config = ConfigDict(
        from_attributes=True,        # 支持从 ORM 对象读取属性。
        extra="forbid",              # 禁止传入未定义的字段。
        str_strip_whitespace=True,   # 自动去除字符串首尾空白。
    )
