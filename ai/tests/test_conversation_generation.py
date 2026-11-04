"""生成与修改共用链路测试，模型调用全部模拟。"""
import json
import unittest
from unittest.mock import AsyncMock, patch

from fastapi import HTTPException
from app.planner import generate_plan
from app.schemas import GeneratePlanRequest
from tests.test_ai_contract import draft_data, request_data


class ConversationGenerationTest(unittest.IsolatedAsyncioTestCase):
    async def test_passes_old_draft_and_returns_full_updated_plan(self):
        old = draft_data()
        updated = draft_data()
        updated["planName"] = "取消晚间活动后的行程"
        updated["days"][0]["items"].pop()
        data = request_data()
        data.update(preferences=[], currentDraft=old,
                    additionalRequirements="删除晚上的活动")
        request = GeneratePlanRequest(**data)
        with patch("app.planner.generate_text", new_callable=AsyncMock,
                   return_value=json.dumps(updated)) as model:
            result = await generate_plan(request)
        payload = json.loads(model.await_args.args[0][1]["content"])
        self.assertEqual(payload["currentDraft"], old)
        self.assertEqual(payload["additionalRequirements"], "删除晚上的活动")
        self.assertEqual(payload["preferences"], [])
        self.assertEqual(result.model_dump(), updated)
        self.assertEqual(len(request.currentDraft.days[0].items), 4)

    async def test_modification_still_rejects_non_candidate_spots(self):
        data = request_data()
        data.update(currentDraft=draft_data(), additionalRequirements="换一个景点")
        invalid = draft_data()
        invalid["days"][0]["items"][0]["scenicSpotId"] = 999
        with patch("app.planner.generate_text", new_callable=AsyncMock,
                   return_value=json.dumps(invalid)):
            with self.assertRaises(HTTPException) as caught:
                await generate_plan(GeneratePlanRequest(**data))
        self.assertEqual(caught.exception.status_code, 502)


if __name__ == "__main__":
    unittest.main()
