"""Rebuild the volatile native index before accepting clients on the published port."""
from pathlib import Path
import os
import re
import secrets
import signal
import socket
import socketserver
import struct
import subprocess
import threading
import time

from framing import _frame, CMD_PUT

ROOT = Path(os.environ.get("RFS_DATA_DIR", "/app/data")).resolve()
NATIVE = ("127.0.0.1", 31337)
PUBLIC = ("0.0.0.0", 31339)
MAX_BODY = 1024 * 1024
LIMIT = threading.BoundedSemaphore(64)


def read_exact(conn, count):
    buf = bytearray()
    while len(buf) < count:
        part = conn.recv(count - len(buf))
        if not part:
            raise EOFError
        buf.extend(part)
    return bytes(buf)


def frame(conn):
    header = read_exact(conn, 52)
    magic, version, kind, size = struct.unpack_from("<4sHHI", header)
    if magic != b"RFS1" or version != 1 or size > MAX_BODY:
        raise ValueError("Invalid RFS frame")
    return kind, header, read_exact(conn, size)


def note_name(number, name):
    dest = ROOT / "names" / str(number)
    tmp = dest.with_suffix(".pending")
    with tmp.open("wb") as stream:
        stream.write(name)
        stream.flush()
        os.fsync(stream.fileno())
    os.replace(tmp, dest)


class Relay(socketserver.BaseRequestHandler):
    def handle(self):
        try:
            self.request.settimeout(30)
            with socket.create_connection(NATIVE, timeout=15) as backend:
                while True:
                    kind, header, data = frame(self.request)
                    backend.sendall(header + data)
                    reply, response, body = frame(backend)
                    if kind == CMD_PUT and reply == (CMD_PUT | 0x8000) and len(body) >= 10:
                        status, number = struct.unpack_from("<HQ", body)
                        if status == 0:
                            length, = struct.unpack_from("<H", data)
                            note_name(number, data[2:2+length])
                    self.request.sendall(response + body)
        except (EOFError, ConnectionError, TimeoutError, ValueError, struct.error):
            return


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    request_queue_size = 64

    def process_request(self, request, address):
        if not LIMIT.acquire(blocking=False):
            self.shutdown_request(request)
            return
        try:
            super().process_request(request, address)
        except BaseException:
            LIMIT.release()
            raise

    def process_request_thread(self, request, address):
        try:
            super().process_request_thread(request, address)
        finally:
            LIMIT.release()


def prepare():
    (ROOT / "names").mkdir(parents=True, exist_ok=True)
    scripts = ROOT / "scripts"
    backup = ROOT / "reindex"
    if not backup.exists() and scripts.exists():
        scripts.rename(backup)
    if not backup.exists():
        return []
    entries = []
    for path in backup.iterdir():
        match = re.fullmatch(r"script_([1-9][0-9]*)\.rfs", path.name)
        if not match or path.is_symlink() or not path.is_file():
            raise ValueError("Unexpected item in RFS reindex directory")
        entries.append((int(match[1]), path))
    entries.sort()
    if any(n != expected for expected, (n, _) in enumerate(entries, 1)):
        raise ValueError("RFS index has gaps. Source files retained in reindex")
    return entries


def restore(entries):
    for number, path in entries:
        meta = ROOT / "names" / str(number)
        name = meta.read_bytes() if meta.exists() else f"restored-{number}".encode()
        if path.stat().st_size + len(name) + 6 > MAX_BODY:
            raise ValueError("RFS record too large")
        data = path.read_bytes()
        body = struct.pack("<H", len(name)) + name + struct.pack("<I", len(data)) + data
        with socket.create_connection(NATIVE, timeout=15) as conn:
            conn.sendall(_frame(CMD_PUT, body, secrets.randbits(64)))
            kind, _, reply = frame(conn)
        if (kind != CMD_PUT | 0x8000 or struct.unpack_from("<HQ", reply) != (0, number)
                or (ROOT / "scripts" / path.name).read_bytes() != data):
            raise RuntimeError("RFS reindex failed. Original files retained")
    backup = ROOT / "reindex"
    if backup.exists():
        backup.rename(ROOT / "verified-old")
        clean_verified()
    print(f"RFS restore: {len(entries)} files indexed", flush=True)


def clean_verified():
    old = ROOT / "verified-old"
    if old.is_dir():
        for path in old.iterdir():
            if not re.fullmatch(r"script_[1-9][0-9]*\.rfs", path.name) or path.is_symlink():
                raise RuntimeError("Unexpected RFS backup entry")
            if path.read_bytes() != (ROOT / "scripts" / path.name).read_bytes():
                raise RuntimeError("RFS copies differ, both retained")
            path.unlink()
        old.rmdir()


def stop(*_):
    raise SystemExit(0)


def main():
    os.umask(0o077)
    signal.signal(signal.SIGTERM, stop)
    clean_verified()
    entries = prepare()
    child = subprocess.Popen([str(Path(__file__).with_name("rfs"))], env=dict(os.environ, RFS_DATA_DIR=str(ROOT)))
    try:
        for _ in range(150):
            if child.poll() is not None:
                raise RuntimeError("Native RFS stopped")
            try:
                with socket.create_connection(NATIVE, timeout=.3):
                    break
            except OSError:
                time.sleep(.1)
        else:
            raise TimeoutError("Native RFS unavailable")
        restore(entries)
        with Server(PUBLIC, Relay) as server:
            server.timeout = .5
            while child.poll() is None:
                server.handle_request()
            raise RuntimeError("Native RFS stopped")
    finally:
        if child.poll() is None:
            child.terminate()
            try:
                child.wait(timeout=3)
            except subprocess.TimeoutExpired:
                child.kill()
                child.wait()


if __name__ == "__main__":
    main()
