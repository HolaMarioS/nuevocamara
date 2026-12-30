#!/usr/bin/env python3
"""Cliente mínimo para la API local de CamaraFull (solo red local).

Uso:
  export CAMARAFULL_API_KEY=tu_api_key
  python3 api-cliente-ejemplo.py --host 192.168.10.20 status
  python3 api-cliente-ejemplo.py --host 192.168.10.20 snapshot foto.jpg
  python3 api-cliente-ejemplo.py --host 192.168.10.20 ptz left 300
  python3 api-cliente-ejemplo.py --host 192.168.10.20 light auto
  python3 api-cliente-ejemplo.py --host 192.168.10.20 resolution sd
  python3 api-cliente-ejemplo.py --host 192.168.10.20 cameras
  python3 api-cliente-ejemplo.py --host 192.168.10.20 diagnostics
  python3 api-cliente-ejemplo.py --host 192.168.10.20 stream 2
"""
import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.request

class CamaraFullApi:
    def __init__(self, host, port, key, timeout=15):
        self.base = f"http://{host}:{port}"
        self.key = key
        self.timeout = timeout

    def _request(self, method, path, body=None):
        data = None
        headers = {"X-API-Key": self.key}
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            headers["Content-Type"] = "application/json"
        req = urllib.request.Request(self.base + path, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=self.timeout) as r:
                return r.status, r.headers.get("Content-Type", ""), r.read()
        except urllib.error.HTTPError as e:
            return e.code, e.headers.get("Content-Type", ""), e.read()

    def json(self, method, path, body=None):
        status, _, raw = self._request(method, path, body)
        text = raw.decode("utf-8", "replace")
        if status >= 400:
            raise RuntimeError(f"HTTP {status}: {text}")
        return json.loads(text)

    def status(self): return self.json("GET", "/api/v1/status")
    def camera(self): return self.json("GET", "/api/v1/camera")
    def cameras(self): return self.json("GET", "/api/v1/cameras")
    def diagnostics(self): return self.json("GET", "/api/v1/diagnostics")
    def scan(self): return self.json("POST", "/api/v1/scan", {})
    def ptz(self, direction, ms=300): return self.json("POST", "/api/v1/ptz", {"direction": direction, "duration_ms": ms})
    def ptz_start(self, direction): return self.json("POST", "/api/v1/ptz/start", {"direction": direction})
    def ptz_stop(self): return self.json("POST", "/api/v1/ptz/stop", {})
    def light(self, mode): return self.json("POST", "/api/v1/light", {"mode": mode})
    def led(self, on): return self.json("POST", "/api/v1/led", {"on": bool(on)})
    def rotation(self, enabled): return self.json("POST", "/api/v1/rotation", {"enabled": bool(enabled)})
    def tracking(self, enabled): return self.json("POST", "/api/v1/tracking", {"enabled": bool(enabled)})
    def resolution(self, mode): return self.json("POST", "/api/v1/resolution", {"mode": mode})
    def reboot(self): return self.json("POST", "/api/v1/reboot", {})
    def reconnect(self): return self.json("POST", "/api/v1/reconnect", {})

    def snapshot(self, out):
        status, ctype, raw = self._request("GET", "/api/v1/snapshot.jpg")
        if status != 200:
            raise RuntimeError(f"HTTP {status}: {raw[:200]!r}")
        with open(out, "wb") as f:
            f.write(raw)
        return len(raw)

    def stream(self, fps, out):
        req = urllib.request.Request(self.base + f"/api/v1/stream.mjpg?fps={fps}", headers={"X-API-Key": self.key})
        with urllib.request.urlopen(req, timeout=30) as r, open(out, "wb") as f:
            boundary = b"--frame"
            buf = b""
            while True:
                chunk = r.read(4096)
                if not chunk:
                    break
                buf += chunk
                while True:
                    i = buf.find(boundary)
                    if i < 0:
                        break
                    j = buf.find(b"\r\n\r\n", i)
                    if j < 0:
                        break
                    head = buf[i:j]
                    cl = None
                    for line in head.split(b"\r\n"):
                        if line.lower().startswith(b"content-length:"):
                            cl = int(line.split(b":", 1)[1].strip())
                    if cl is None:
                        buf = buf[j + 4:]
                        continue
                    start = j + 4
                    if len(buf) < start + cl:
                        break
                    f.write(buf[start:start + cl])
                    f.flush()
                    buf = buf[start + cl:]


def main():
    p = argparse.ArgumentParser(description="Cliente de ejemplo para CamaraFull")
    p.add_argument("--host", default="192.168.10.20")
    p.add_argument("--port", type=int, default=8080)
    p.add_argument("--key", default=os.environ.get("CAMARAFULL_API_KEY", ""))
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("status"); sub.add_parser("camera"); sub.add_parser("cameras"); sub.add_parser("diagnostics"); sub.add_parser("scan")
    s = sub.add_parser("snapshot"); s.add_argument("out")
    s = sub.add_parser("stream"); s.add_argument("fps", type=int, nargs="?", default=1); s.add_argument("out", nargs="?", default="stream.mjpeg")
    s = sub.add_parser("ptz"); s.add_argument("direction"); s.add_argument("ms", type=int, nargs="?", default=300)
    s = sub.add_parser("ptz-start"); s.add_argument("direction")
    sub.add_parser("ptz-stop")
    s = sub.add_parser("light"); s.add_argument("mode", choices=["ir", "color", "auto"])
    s = sub.add_parser("led"); s.add_argument("onoff", choices=["on", "off"])
    s = sub.add_parser("rotation"); s.add_argument("onoff", choices=["on", "off"])
    s = sub.add_parser("tracking"); s.add_argument("onoff", choices=["on", "off"])
    s = sub.add_parser("resolution"); s.add_argument("mode", choices=["hd", "sd", "auto"])
    sub.add_parser("reboot"); sub.add_parser("reconnect")
    a = p.parse_args()
    if not a.key:
        print("Falta la API key: usa --key o exporta CAMARAFULL_API_KEY", file=sys.stderr)
        return 2
    api = CamaraFullApi(a.host, a.port, a.key)
    if a.cmd == "status": r = api.status()
    elif a.cmd == "camera": r = api.camera()
    elif a.cmd == "cameras": r = api.cameras()
    elif a.cmd == "diagnostics": r = api.diagnostics()
    elif a.cmd == "scan": r = api.scan()
    elif a.cmd == "snapshot": r = {"ok": True, "bytes": api.snapshot(a.out), "file": a.out}
    elif a.cmd == "stream": api.stream(a.fps, a.out); r = {"ok": True, "file": a.out}
    elif a.cmd == "ptz": r = api.ptz(a.direction, a.ms)
    elif a.cmd == "ptz-start": r = api.ptz_start(a.direction)
    elif a.cmd == "ptz-stop": r = api.ptz_stop()
    elif a.cmd == "light": r = api.light(a.mode)
    elif a.cmd == "led": r = api.led(a.onoff == "on")
    elif a.cmd == "rotation": r = api.rotation(a.onoff == "on")
    elif a.cmd == "tracking": r = api.tracking(a.onoff == "on")
    elif a.cmd == "resolution": r = api.resolution(a.mode)
    elif a.cmd == "reboot": r = api.reboot()
    elif a.cmd == "reconnect": r = api.reconnect()
    else: r = {"ok": False}
    print(json.dumps(r, ensure_ascii=False, indent=2))
    return 0 if r.get("ok", True) else 1

if __name__ == "__main__":
    sys.exit(main())
