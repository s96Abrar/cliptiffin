#!/usr/bin/env python3
"""Spike SP-3, for the owner's own computer only: does Groq write down a clip well enough?

Usage: groq_try.py SOUND.m4a [--language bn] [--show]

Sends one sound file to Groq exactly as the app does, and prints how many lines came back and in which language.
--show prints the text too, to judge it. It asks for the key without showing it. The key and the text are kept nowhere,
and the file's name isn't sent. Needs Python 3.9 or later and nothing else. Never run it in CI, and never pass the key as an
argument or in a variable: both can end up in a history or a log.

groq_try.py --self-test talks to a server on this computer only.
"""
import argparse
import getpass
import http.client
import json
import pathlib
import re
import ssl
import sys
import uuid

HOST = "api.groq.com"
PATH = "/openai/v1/audio/transcriptions"
MODEL = "whisper-large-v3-turbo"
MOST_BYTES = 24_000_000
KEY = re.compile(r"gsk_[A-Za-z0-9_]{4,196}")
MEANING = {
    401: "Groq didn't accept the key.", 403: "Groq didn't accept the key.", 413: "The file is too big for Groq.",
    429: "The free limit is reached for now.",
}


class Failed(Exception):
    """What went wrong, in words that hold neither the key nor Groq's own text."""


def body_of(sound, language, boundary):
    fields = [("model", MODEL), ("response_format", "verbose_json"), ("timestamp_granularities[]", "segment")]
    if language:
        fields.append(("language", language))
    parts = [
        f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="audio.m4a"\r\nContent-Type: audio/mp4\r\n\r\n'.encode() + sound + b"\r\n"
    ]
    parts += [f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode() for name, value in fields]
    return b"".join(parts) + f"--{boundary}--\r\n".encode()


def ask(connection, sound, key, language):
    """http.client follows no redirect and reads no proxy setting, so the key goes to this one host only."""
    boundary = uuid.uuid4().hex
    headers = {"Authorization": f"Bearer {key}", "Content-Type": f"multipart/form-data; boundary={boundary}"}
    try:
        connection.request("POST", PATH, body_of(sound, language, boundary), headers)
        response = connection.getresponse()
        answer = response.read()
    except (OSError, http.client.HTTPException) as error:
        raise Failed(f"No answer ({type(error).__name__}).") from None
    finally:
        connection.close()
    if response.status == 429 and response.headers.get("Retry-After"):
        wait = re.sub(r"[^\w .,:]", "", response.headers["Retry-After"])[:40]
        raise Failed(f"{MEANING[429]} Groq says to wait: {wait}")
    if response.status != 200:
        raise Failed(MEANING.get(response.status, f"Groq answered with HTTP {response.status}."))
    try:
        found = json.loads(answer)
        return str(found.get("language", "unknown")), [str(line["text"]).strip() for line in found["segments"] if str(line["text"]).strip()]
    except (ValueError, KeyError, TypeError, AttributeError):
        raise Failed("The answer isn't what the app expects. Please note that in status.md.") from None


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("sound", nargs="?", type=pathlib.Path)
    parser.add_argument("--language", help="a code such as bn; left out, Groq finds it out")
    parser.add_argument("--show", action="store_true", help="print the text too")
    parser.add_argument("--self-test", action="store_true")
    options = parser.parse_args()
    if options.self_test:
        return self_test()
    if options.sound is None or not options.sound.is_file():
        parser.error("give one sound file")
    if options.language and not re.fullmatch(r"[a-z]{2,3}", options.language):
        parser.error("a language is two or three letters, such as bn")
    if options.sound.stat().st_size > MOST_BYTES:
        print("The app wouldn't send this file: it is over 24 MB.")
        return 1
    if not sys.stdin.isatty():
        print("Run this in a terminal, so that the key can be typed without being shown.")
        return 1
    key = getpass.getpass("Groq key (not shown): ").strip()
    if not KEY.fullmatch(key):
        print("That doesn't look like a Groq key. It starts with gsk_")
        return 1
    print("Sending…")
    connection = http.client.HTTPSConnection(HOST, timeout=120, context=ssl.create_default_context())
    try:
        language, lines = ask(connection, options.sound.read_bytes(), key, options.language)
    except Failed as failure:
        print(failure)
        return 1
    print(f"{len(lines)} lines, language: {language}")
    if options.show:
        print("\n".join(lines))
    return 0


def self_test():
    import http.server
    import threading

    root = pathlib.Path(__file__).resolve().parent.parent
    good = (root / "docs/testing/fixtures/service-response.json").read_bytes()
    seen = []
    answers = []

    class Handler(http.server.BaseHTTPRequestHandler):
        def do_POST(self):
            seen.append((self.path, dict(self.headers), self.rfile.read(int(self.headers["Content-Length"]))))
            status, headers, body = answers.pop(0)
            self.send_response(status)
            for name, value in headers.items():
                self.send_header(name, value)
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def log_message(self, *_):
            pass

    server = http.server.HTTPServer(("127.0.0.1", 0), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    key = "gsk_not_a_real_key"

    def one(status, body=b"", headers=None, language=None):
        answers.append((status, headers or {}, body))
        return ask(http.client.HTTPConnection("127.0.0.1", server.server_port, timeout=10), b"SOUND", key, language)

    try:
        assert one(200, good, language="bn") == ("English", ["Wash the rice.", "Then soak it."])
        path, headers, body = seen[0]
        assert path == PATH and headers["Authorization"] == f"Bearer {key}"
        assert key.encode() not in body and b'filename="audio.m4a"' in body and body.count(b"Content-Disposition") == 5
        cases = [
            (401, b"key gsk_secret of org_1", None, "accept"), (413, b"", None, "too big"), (500, b"org_1", None, "HTTP 500"),
            (429, b"org_1", {"Retry-After": "90"}, "wait: 90"), (429, b"", None, "limit"), (200, b"<html>", None, "expects"), (200, b"{}", None, "expects"),
            (302, b"", {"Location": f"http://127.0.0.1:{server.server_port}/other"}, "HTTP 302"),
        ]
        for status, answer, extra, words in cases:
            before = len(seen)
            try:
                one(status, answer, extra)
            except Failed as failure:
                assert words in str(failure) and "org_1" not in str(failure) and "gsk_" not in str(failure), (status, failure)
            else:
                raise AssertionError(f"{status} was taken for an answer")
            assert len(seen) == before + 1, "a second request"
    finally:
        server.shutdown()
        server.server_close()
    print("groq_try: self-test passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
