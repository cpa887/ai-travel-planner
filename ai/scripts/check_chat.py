"""真实 SSE 多轮联调。只访问本机 Python 服务，会创建持久会话并调用模型。"""

import json
import sys
from getpass import getpass
from uuid import UUID

import httpx

THREADS = "/api/v1/chat-threads"


def select_thread(client, key):
    if key:
        tid = str(UUID(key))
        client.get(f"{THREADS}/{tid}/messages").raise_for_status()
    else:
        response = client.post(THREADS, json={}).raise_for_status()
        tid = str(UUID(response.json()["id"]))
    print("当前会话", tid)
    return tid


def chat(client, tid, text):
    with client.stream("POST", "/api/v1/chat", json={"thread_id": tid, "message": text},
                       headers={"Accept": "text/event-stream"}) as response:
        response.raise_for_status()
        if not response.headers.get("content-type", "").startswith("text/event-stream"):
            print("未收到 SSE 响应")
            return
        print("助手：", end="", flush=True)
        event = ""
        for line in response.iter_lines():
            if line.startswith("event:"):
                event = line[6:].strip()
            elif line.startswith("data:"):
                data = json.loads(line[5:])
                if event == "message":
                    print(data, end="", flush=True)
                elif event == "draft":
                    print("\n已保存草稿", data["content"]["planName"], "版本", data["version"])
                elif event == "error":
                    print("\n请求失败", data["code"], data["message"])
                    return
                elif event == "done":
                    print()
                    return
        print("\n连接提前结束，可用 /draft 核对保存结果。")


def main():
    token = getpass("普通用户 JWT（隐藏输入）：").strip()
    if token.lower().startswith("bearer "):
        token = token[7:].strip()
    if not token or not token.isascii() or any(c.isspace() for c in token):
        sys.exit("JWT 格式异常")
    with httpx.Client(base_url="http://127.0.0.1:8001", trust_env=False,
                      headers={"Authorization": "Bearer " + token}, timeout=240) as client:
        tid = select_thread(client, input("已有会话 UUID（回车新建）：").strip())
        print("/new 新建 | /use UUID 切换 | /history 历史 | /draft 草稿 | /quit 退出并保留会话")
        while True:
            text = input("你：").strip()
            if not text:
                continue
            try:
                if text == "/quit":
                    return
                if text == "/new":
                    tid = select_thread(client, "")
                elif text.startswith("/use "):
                    tid = select_thread(client, text[5:].strip())
                elif text in ("/history", "/draft"):
                    suffix = "messages" if text == "/history" else "draft"
                    data = client.get(f"{THREADS}/{tid}/{suffix}").raise_for_status().json()
                    print(json.dumps(data, ensure_ascii=False, indent=2))
                elif text.startswith("/"):
                    print("未知命令")
                else:
                    chat(client, tid, text)
            except httpx.HTTPStatusError as exc:
                print("HTTP", exc.response.status_code)
            except (httpx.HTTPError, ValueError, KeyError) as exc:
                print("请检查会话 ID、服务连接或响应格式：", type(exc).__name__)


if __name__ == "__main__":
    try:
        main()
    except (KeyboardInterrupt, EOFError):
        print()
    except httpx.HTTPStatusError as exc:
        sys.exit(f"HTTP {exc.response.status_code}，请核对登录状态和会话权限")
    except (httpx.HTTPError, ValueError, KeyError) as exc:
        sys.exit(f"连接或会话初始化失败：{type(exc).__name__}")
