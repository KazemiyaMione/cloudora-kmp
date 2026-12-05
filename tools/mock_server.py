#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""Cloudora KMP 客户端联调用 **本地 mock 服务**（仅用于自测，不涉及线上）。

用途
----
在不需要真实广告 SDK 的情况下，完整联调客户端链路：
    token 登录校验 → 首页/积分任务 → 「广告完成」→ 上报积分(score-send) → 刷新积分

安全边界
--------
* 只有把 App 的服务器地址改成 `http://10.0.2.2:8000`（模拟器）或
  `http://<你的电脑内网IP>:8000`（真机同局域网）时才会生效；
* App 端的跳过广告闸门 `LocalMockRewardedAdGate` 只对**本机/内网地址**生效，
  生产域名（i.ilife798.com 等）下自动失效，不存在线上"跳过广告领积分"的路径。

启动
----
    python tools/mock_server.py            # 监听 0.0.0.0:8000
    python tools/mock_server.py 9000       # 自定义端口

App 内操作
----------
1. 登录页把服务器地址设为 `http://10.0.2.2:8000`（模拟器）或 `http://192.168.x.x:8000`；
2. 用「Token 登录」随便填 token/uid（mock 接受任意值，会回一个 mock 登录态）；
3. 进「积分」页：任务卡会显示「本地 mock 环境：可跳过广告直接上报（仅测试用）」；
4. 点「看广告领取积分」→ 本服务会把 score-send 的 query/body 打印出来，并返回成功。

切回生产地址后，广告领取会恢复为"需配置广告 SDK"，不会误触。
"""
from __future__ import annotations

import json
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8000

NOW_MS = lambda: int(time.time() * 1000)  # noqa: E731


def ok(data=None, msg=None, size=None, time_ms=None):
    return {
        "code": 0,
        "data": data,
        "msg": msg,
        "size": size,
        "time": NOW_MS() if time_ms is None else time_ms,
    }


def login_data():
    return {
        "adPlt": 1,
        "al": {
            "token": "mock-token-0000",
            "uid": "mock-uid-0000",
            "eid": "mock-eid-0000",
            "oid": "mock-oid",
        },
        "showAd": 2,
    }


def master_data():
    return {
        "account": {
            "id": "mock-uid-0000",
            "name": "Mock User",
            "pn": "13800000000",
            "adShow": 0,
            "useScore": 1,
        },
        "ads": [],
        "favos": [],
        "pltTotalScore": "1234",
    }


def task_data():
    return {
        "accScoreRsp": {
            "score": "1234",
            "validScore": "1234",
            "totalScore": "5000",
            "gift": "0",
            "daily": {"ltime": NOW_MS(), "reword": 0, "week": 3},
            "limits": [{"limit": 3, "refId": "MOCK_AD"}],
        },
        "dailyRSP": {
            "adId": "DAILY_CHECK_IN",
            "score": 5,
            "config": [
                {"day": 3.0, "rule": 7.0, "score": 5.0, "type": 1,
                 "msg": "双倍奖", "title": "连签三天奖%s积分"},
            ],
        },
        "lotteryEnable": False,
        "missions": [
            {
                "id": "mock-m1",
                "name": "看广告领 10 积分（mock）",
                "desc": "本地 mock 任务，点领取即可上报 score-send",
                "refId": "MOCK_AD",
                "score": 10,
                "limit": 3,
                "type": 2,
            }
        ],
    }


ROUTES = {
    ("POST", "/api/v1/acc/stat"): login_data,
    ("POST", "/api/v1/acc/login"): login_data,
    ("GET", "/api/v1/acc/stat"): login_data,
    ("GET", "/api/v1/ui/app/master"): master_data,
    ("GET", "/api/v1/acc/score/mission-lst"): task_data,
    ("GET", "/api/v1/acc/score/score-lst"): lambda: [],
    ("GET", "/api/v1/bill/lst-owner"): lambda: [],
    ("GET", "/api/v1/acc/wallet/owner"): lambda: {"eps": [], "vip": 0},
}


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def _read_body(self) -> bytes:
        length = int(self.headers.get("Content-Length") or 0)
        return self.rfile.read(length) if length else b""

    def _send(self, payload, status=200, content_type="application/json; charset=utf-8"):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _handle(self, method: str):
        parsed = urlparse(self.path)
        path, query = parsed.path, parse_qs(parsed.query)
        body = self._read_body()

        auth = self.headers.get("Authorization") or ""
        ua = self.headers.get("user-agent") or ""
        print(f"\n[{method}] {path}")
        print(f"  Authorization: {auth}")
        print(f"  user-agent   : {ua}")
        if query:
            print(f"  query        : { {k: v[0] for k, v in query.items()} }")
        if body:
            try:
                print(f"  body         : {json.dumps(json.loads(body), ensure_ascii=False)}")
            except Exception:
                print(f"  body(raw)    : {body[:500]!r}")

        if path == "/api/v1/captcha/" or path == "/api/v1/captcha":
            # 返回 1x1 透明 PNG，够登录页显示即可
            png = bytes.fromhex(
                "89504e470d0a1a0a0000000d4948445200000001000000010806000000"
                "1f15c4890000000d49444154789c63600000020001e221bc3300000000049454e44ae426082"
            )
            self.send_response(200)
            self.send_header("Content-Type", "image/png")
            self.send_header("Content-Length", str(len(png)))
            self.end_headers()
            self.wfile.write(png)
            return

        if path == "/api/v1/acc/score/score-send":
            print("  >>> score-send 收到（mock）：查询参数含 sign，body 即 AddScoreParm")
            self._send(ok(data=None, msg="mock 领取成功"))
            return

        factory = ROUTES.get((method, path))
        if factory is not None:
            self._send(ok(data=factory()))
            return

        print("  (未定义路由，返回空 data)")
        self._send(ok(data={}))

    def do_GET(self):  # noqa: N802
        self._handle("GET")

    def do_POST(self):  # noqa: N802
        self._handle("POST")

    def log_message(self, fmt, *args):  # 静音默认访问日志，只保留我们的结构化输出
        return


def main():
    # 保证日志实时输出（重定向到文件时也能立刻看到请求）
    try:
        sys.stdout.reconfigure(line_buffering=True)
    except Exception:
        pass
    server = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    print("=" * 60)
    print(f"Cloudora mock 服务已启动: http://0.0.0.0:{PORT}")
    print("Android 模拟器填: http://10.0.2.2:%d" % PORT)
    print("真机同局域网填  : http://<电脑内网IP>:%d" % PORT)
    print("=" * 60)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n已停止")


if __name__ == "__main__":
    main()
