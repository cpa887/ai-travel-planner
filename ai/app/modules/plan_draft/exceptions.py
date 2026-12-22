"""旅游计划草稿业务异常。"""

from app.core.exceptions import ApplicationError


class PlanDraftConflictError(ApplicationError):
    """草稿已被其他操作修改、删除或重新生成。"""

    status_code = 409
    message = "草稿已发生变化，请重新加载后再操作"


class PlanDraftValidationError(ApplicationError):
    """草稿内容不符合旅游计划业务规则。"""

    status_code = 400
    message = "旅游计划草稿内容不符合要求"

    def __init__(self, message: str):
        # 根据具体校验失败原因返回对应提示。
        self.message = message
        super().__init__(message)


class PlanDraftSpotError(ApplicationError):
    """草稿中关联的景点不存在或已下架。"""

    status_code = 400
    message = "草稿中的景点已下架或不存在，请重新选择"
