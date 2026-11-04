import asyncio

from fastapi import HTTPException

from app.planner import generate_plan
from app.schemas import GeneratePlanRequest


async def main():
    """手动检查完整生成流程，不参与自动化测试。"""
    request = GeneratePlanRequest(
        destination="测试城市",
        travelDays=1,
        budget=500,
        travelerCount=1,
        preferences=["自然风光", "轻松"],
        additionalRequirements="节奏轻松，景点不足时安排自由活动。",
        candidates=[{
            # 仅用于检查流程的模拟景点，不代表数据库真实记录。
            "id": 1,
            "name": "示例湖畔公园",
            "city": "测试城市",
            "category": "自然风光",
            "tags": ["轻松"],
            "openingHours": "09:00—17:00",
            "suggestedMinutes": 120,
        }],
    )

    try:
        # 内部依次完成模型调用、JSON 解析和业务校验。
        draft = await generate_plan(request)

        # 只显示校验通过的草稿，不打印模型原始响应。
        print(draft.model_dump_json(indent=2))
    except HTTPException as exc:
        print(f"生成失败（{exc.status_code}）：{exc.detail}")


# 在 ai 目录执行 python -m scripts.check_plan。
if __name__ == "__main__":
    asyncio.run(main())
