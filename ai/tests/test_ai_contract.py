"""AI 异常回归测试：所有外部模型请求都在 HTTP 边界被替换。"""
import json
import unittest
from dataclasses import replace
from unittest.mock import AsyncMock, patch

import httpx
from fastapi import HTTPException

from app import model_client
from main import app
from app.config import settings
from app.planner import parse_draft, validate_draft
from app.schemas import GeneratePlanRequest


def request_data():
    return dict(destination="北京", travelDays=1, budget=500, travelerCount=2,
                preferences=["轻松"], candidates=[dict(
                    id=1, name="测试景点", city="北京", category=None,
                    tags=[], openingHours=None, suggestedMinutes=120)])


def draft_data():
    return dict(planName="一日游", description="", days=[dict(
        dayNumber=1, description="", items=[dict(
            timePeriod=period, scenicSpotId=1 if index == 1 else None,
            title="测试安排", note="", sortOrder=index)
            for index, period in enumerate(
                ["MORNING", "NOON", "AFTERNOON", "EVENING"], 1)])])


class DraftContractTest(unittest.TestCase):
    def test_accepts_plain_and_fenced_json(self):
        body = json.dumps(draft_data())
        for content in (body, f"```json\n{body}\n```", f"```\n{body}\n```"):
            with self.subTest(content=content[:8]):
                draft = parse_draft(content)
                validate_draft(draft, GeneratePlanRequest(**request_data()))
                self.assertEqual(draft.days[0].items[0].scenicSpotId, 1)

    def test_does_not_repair_broken_json_or_explanations(self):
        body = json.dumps(draft_data())
        for content in (f"说明\n{body}", f"```json\n{body}\n```\n说明",
                        f"```json\n{body[:-5]}\n```", "null"):
            with self.subTest(content=content[:8]):
                with self.assertRaises(HTTPException) as caught:
                    parse_draft(content)
                self.assertEqual(caught.exception.status_code, 502)

    def test_rejects_wrong_type(self):
        body = draft_data()
        body["days"][0]["items"][0]["scenicSpotId"] = "1"
        with self.assertRaises(HTTPException):
            parse_draft(json.dumps(body))

    def test_rejects_wrong_days_order_and_ids(self):
        for problem in ("days", "order", "period", "spot"):
            with self.subTest(problem=problem):
                body = draft_data()
                day = body["days"][0]
                if problem == "days":
                    day["dayNumber"] = 2
                elif problem == "order":
                    day["items"][0]["sortOrder"] = 2
                elif problem == "period":
                    day["items"][0]["timePeriod"] = "EVENING"
                else:
                    day["items"][0]["scenicSpotId"] = 999
                with self.assertRaises(HTTPException) as caught:
                    validate_draft(parse_draft(json.dumps(body)),
                                   GeneratePlanRequest(**request_data()))
                self.assertEqual(caught.exception.status_code, 502)


class ModelTransportTest(unittest.IsolatedAsyncioTestCase):
    async def test_upstream_errors_are_sanitized(self):
        # 固定假密钥和假地址，patch post 后不可能发送真实模型请求。
        fake_settings = replace(
            settings,
            deepseek_api_key="test-only-key",
            deepseek_base_url="https://model.invalid",
        )
        cases = [(httpx.Response(429, text="private-provider-detail"), 429),
                 (httpx.Response(403, text="private-provider-detail"), 502),
                 (httpx.Response(200, text="not-json"), 502),
                 (httpx.ReadTimeout("private-provider-detail"), 504),
                 (httpx.ConnectError("private-provider-detail"), 502)]
        for outcome, expected in cases:
            with self.subTest(expected=expected, outcome=type(outcome).__name__):
                with patch.object(model_client, "settings", fake_settings), patch(
                    "app.model_client.httpx.AsyncClient.post", new_callable=AsyncMock
                ) as post:
                    if isinstance(outcome, Exception):
                        post.side_effect = outcome
                    else:
                        post.return_value = outcome
                    with self.assertRaises(HTTPException) as caught:
                        await model_client.request_model([])
                    self.assertEqual(caught.exception.status_code, expected)
                    self.assertNotIn("private-provider-detail", caught.exception.detail)
                    self.assertNotIn("test-only-key", caught.exception.detail)

    async def test_extracts_only_complete_nonempty_answer(self):
        for content, finish, accepted in [("回答", "stop", True),
                                           (" ", "stop", False),
                                           ("半段", "length", False)]:
            body = {"choices": [{"finish_reason": finish,
                                 "message": {"content": content}}]}
            with patch("app.model_client.request_model", new_callable=AsyncMock,
                       return_value=body):
                if accepted:
                    self.assertEqual(await model_client.generate_text([]), content)
                else:
                    with self.assertRaises(HTTPException) as caught:
                        await model_client.generate_text([])
                    self.assertEqual(caught.exception.status_code, 502)


class InternalEndpointTest(unittest.IsolatedAsyncioTestCase):
    async def test_internal_key_checked_before_model_call(self):
        with patch("main.settings", replace(settings, internal_api_key="test-internal")), patch(
            "main.generate_plan", new_callable=AsyncMock,
            return_value=parse_draft(json.dumps(draft_data()))
        ) as generate:
            async with httpx.AsyncClient(transport=httpx.ASGITransport(app=app),
                                         base_url="http://test") as client:
                for headers in ({}, {"X-Internal-Key": "wrong"}):
                    response = await client.post("/internal/travel-plans/generate",
                                                 json=request_data(), headers=headers)
                    self.assertEqual(response.status_code, 403)
                generate.assert_not_awaited()
                response = await client.post("/internal/travel-plans/generate",
                                             json=request_data(),
                                             headers={"X-Internal-Key": "test-internal"})
                self.assertEqual(response.status_code, 200)
                generate.assert_awaited_once()
