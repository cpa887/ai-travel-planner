import unittest
import json
from unittest.mock import AsyncMock, patch

from app.planner import generate_plan
from app.schemas import GeneratePlanRequest
from fastapi import HTTPException


from app.planner import parse_draft


class ParseDraftTest(unittest.TestCase):
    """使用模拟回答检查解析错误，不消耗模型额度。"""

    def test_invalid_json(self):
        # 模拟模型返回被截断的 JSON。
        content = '{"planName": "杭州一日游",'

        with self.assertRaises(HTTPException) as result:
            parse_draft(content)

        self.assertEqual(result.exception.status_code, 502)
        self.assertEqual(
            result.exception.detail,
            "AI 返回的行程格式不符合要求，请重新生成",
        )

    def test_invalid_structure(self):
        # JSON 本身合法，但缺少草稿必填字段，也应该拒绝。
        content = '{"planName": "杭州一日游"}'

        with self.assertRaises(HTTPException) as result:
            parse_draft(content)

        self.assertEqual(result.exception.status_code, 502)


class GeneratePlanTest(unittest.IsolatedAsyncioTestCase):
  """替换模型调用，检查完整生成流程中的景点校验。"""

  async def test_reject_unknown_spot(self):
    # 本次候选集合只有 ID 为 1 的景点。
    request = GeneratePlanRequest(
      destination="杭州",
      travelDays=1,
      budget=500,
      travelerCount=1,
      preferences=["自然风光"],
      candidates=[{
        "id": 1,
        "name": "测试景点",
        "city": "杭州",
        "category": "自然风光",
        "tags": ["轻松"],
        "openingHours": None,
        "suggestedMinutes": 120,
      }],
    )

    # 模拟模型编造了候选集合之外的 ID 999。
    fake_content = json.dumps({
      "planName": "杭州一日游",
      "description": "",
      "days": [{
        "dayNumber": 1,
        "description": "",
        "items": [{
          "timePeriod": "MORNING",
          "scenicSpotId": 999,
          "title": "游览景点",
          "note": "",
          "sortOrder": 1,
        }],
      }],
    })

    # 替换 planner 实际使用的函数，不发出真实网络请求。
    with patch(
      "app.planner.generate_text",
      new_callable=AsyncMock,
      return_value=fake_content,
    ) as mock_generate:
      with self.assertRaises(HTTPException) as result:
        await generate_plan(request)

      mock_generate.assert_awaited_once()

    self.assertEqual(result.exception.status_code, 502)
    self.assertEqual(
      result.exception.detail,
      "AI 使用了候选范围以外的景点，请重新生成",
    )

if __name__ == "__main__":
    unittest.main()
