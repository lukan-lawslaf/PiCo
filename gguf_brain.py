"""Windows desktop test backend using the official llama.cpp CPU server."""

import http.client
import json
import os
import secrets
import socket
import subprocess
import tempfile
import time
from reply_settings import CHAT_TEMPERATURE, MAX_TOKENS, REPEAT_PENALTY, TOP_K


class GGUFBrain:
    def __init__(self, root):
        executable = root / ".cache" / "llama" / "llama-server.exe"
        model = root / ".models" / "LFM2.5-350M-Q4_0.gguf"
        if not executable.is_file() or not model.is_file():
            raise FileNotFoundError("Run setup_models.py online to prepare the Windows LFM runtime.")
        with socket.socket() as reservation:
            reservation.bind(("127.0.0.1", 0))
            self.port = reservation.getsockname()[1]
        self.key = secrets.token_urlsafe(32)
        self.log = tempfile.TemporaryFile(mode="w+b")
        self.process = None
        try:
            self.process = subprocess.Popen(
                [str(executable), "-m", str(model), "--alias", "pico", "--offline",
                 "--host", "127.0.0.1", "--port", str(self.port), "--no-ui",
                 "-ngl", "0", "-np", "1", "-c", "1024", "-b", "128", "-ub", "64",
                 "--no-repack", "--cache-ram", "0", "-t", "4",
                 "--threads-http", "2", "--verbosity", "2"],
                cwd=executable.parent, stdin=subprocess.DEVNULL,
                stdout=self.log, stderr=subprocess.STDOUT,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
                env={**os.environ, "LLAMA_API_KEY": self.key},
            )
            deadline = time.monotonic() + 60
            while time.monotonic() < deadline:
                if self.process.poll() is not None:
                    self.log.seek(0)
                    detail = self.log.read().decode(errors="replace").strip()[-1200:]
                    raise RuntimeError(f"LFM server exited ({self.process.returncode}). {detail}")
                try:
                    status, _ = self.request("/v1/models", timeout=1)
                except PermissionError as error:
                    raise RuntimeError("Windows blocked the connection to Pico on localhost.") from error
                except (OSError, http.client.HTTPException):
                    status = 503
                if status == 200:
                    break
                time.sleep(0.1)
            else:
                raise RuntimeError("Timed out waiting for LFM. Check whether localhost connections are allowed.")
        except BaseException:
            self.close()
            raise

    def request(self, path, body=None, timeout=60):
        # Numeric loopback and a direct connection avoid DNS and system proxies.
        connection = http.client.HTTPConnection("127.0.0.1", self.port, timeout=timeout)
        try:
            headers = {"Authorization": f"Bearer {self.key}", "Content-Type": "application/json"}
            data = json.dumps(body, ensure_ascii=False).encode() if body is not None else None
            connection.request("POST" if body is not None else "GET", path, data, headers)
            response = connection.getresponse()
            return response.status, response.read()
        finally:
            connection.close()

    def reply(self, messages, temperature=CHAT_TEMPERATURE):
        try:
            status, data = self.request("/v1/chat/completions", {
                "model": "pico", "messages": messages, "temperature": temperature,
                "max_tokens": MAX_TOKENS, "top_k": TOP_K, "repeat_penalty": REPEAT_PENALTY,
                "seed": 42,
            })
        except (OSError, http.client.HTTPException) as error:
            raise RuntimeError(f"Could not reach Pico's local LFM: {error}") from error
        if status != 200:
            raise RuntimeError(f"Local LFM returned {status}: {data.decode(errors='replace')[:400]}")
        return json.loads(data)["choices"][0]["message"]["content"].strip()

    def close(self):
        if self.process is not None and self.process.poll() is None:
            self.process.terminate()
            try:
                self.process.wait(timeout=5)
            except subprocess.TimeoutExpired:
                self.process.kill()
                self.process.wait()
        self.log.close()
