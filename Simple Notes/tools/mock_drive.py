"""A tiny stand-in for the Google Drive calls the app makes, for testing sync with the debug build.

    python tools/mock_drive.py            # then run the debug build in the emulator

Extra test routes: GET /_state, POST /_put?name=.. (replace/create file), POST /_fail?code=.. (next request fails).
"""
import hashlib, json, re, sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

files, log, state = {}, [], {"n": 0, "fail": 0, "md5": True}


def meta(i):
    return {"id": i, "md5Checksum": hashlib.md5(files[i]).hexdigest()}


class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def reply(self, code, body=b""):
        if not isinstance(body, bytes):
            body = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def handle_any(self):
        u = urlparse(self.path)
        q = parse_qs(u.query)
        body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        p = u.path
        if p == "/_state":
            return self.reply(200, {"files": {k: json.loads(v) for k, v in files.items()}, "log": log})
        if p == "/_put":
            i = q.get("id", [None])[0] or next(iter(files), None) or "f0"
            files[i] = body
            return self.reply(200, meta(i))
        if p == "/_fail":
            state["fail"] = int(q["code"][0])
            return self.reply(200)
        if p == "/_clearlog":
            log.clear()
            return self.reply(200)
        log.append(self.command + " " + p)
        if self.headers.get("Authorization") != "Bearer test-token":
            return self.reply(401, {"error": "bad token"})
        if state["fail"]:
            code, state["fail"] = state["fail"], 0
            return self.reply(code, {"error": "injected"})
        if p == "/drive/v3/about":
            return self.reply(200, {"user": {"emailAddress": "tester@example.com"}})
        if p == "/drive/v3/files" and self.command == "GET":
            assert q["spaces"] == ["appDataFolder"] and q["q"] == ["name='notes.json'"], q
            return self.reply(200, {"files": [meta(i) for i in files]})
        if p == "/upload/drive/v3/files" and self.command == "POST":
            b = re.search("boundary=(.+)", self.headers["Content-Type"]).group(1).encode()
            parts = body.split(b"--" + b)
            assert parts[-1].strip() == b"--" and len(parts) == 4, parts
            m = json.loads(parts[1].split(b"\r\n\r\n", 1)[1])
            assert m == {"name": "notes.json", "parents": ["appDataFolder"]}, m
            content = parts[2].split(b"\r\n\r\n", 1)[1][:-2]
            json.loads(content)
            state["n"] += 1
            i = "file%d" % state["n"]
            files[i] = content
            return self.reply(200, meta(i))
        m = re.fullmatch("(/upload)?/drive/v3/files/([^/]+)", p)
        if m and m.group(2) in files:
            i = m.group(2)
            if self.command == "PATCH" and m.group(1):
                json.loads(body)
                files[i] = body
                return self.reply(200, meta(i))
            if self.command == "GET" and q.get("alt") == ["media"]:
                return self.reply(200, files[i])
            if self.command == "DELETE":
                del files[i]
                return self.reply(204)
        self.reply(404, {"error": "not found"})

    do_GET = do_POST = do_PATCH = do_DELETE = handle_any


if __name__ == "__main__":
    ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1]) if len(sys.argv) > 1 else 8765), H).serve_forever()
