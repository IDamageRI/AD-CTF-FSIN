#!/usr/bin/env python3
"""
Real ForcAD checker for the `rfs` service (native Odin "script store", :31337).

Protocol recovered by reverse-engineering the shipped ELF (rfs). The service
speaks a length-prefixed binary framing over TCP:

  frame  = "RFS1" | u16 ver=1 | u16 cmd | u32 bodylen(<=1MiB) | u64 reqid
           | sig[32] | body
  sig    = HMAC_SHA256(key = derive_signing_key(msg), msg)
           where msg = everything in the frame before `sig`, followed by body.
  derive_signing_key = a custom keyed mixer whose seed constants are baked into
           the binary (see _dsk below). Responses set bit 0x8000 in `cmd`.

  cmd 1 PUT_SCRIPT : body = u16 nlen|name | u32 clen|content
                     resp = u16 status(0=ok) | u64 id | u64 version
  cmd 2 GET_SCRIPT : body = u64 id
                     resp ok  = u16 status | u64 id | u64 version
                                | u16 nlen|name | u32 clen|content
                     resp err = u16 status(!=0) | u16 msglen | msg

The flag lives as the CONTENT of a script; PUT stores it, GET reads it back by
id. The checker uses only the legitimate signed API.

"""
import hashlib
import hmac as _hmac
import secrets
import socket
import struct
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from checklib import BaseChecker, Status, cquit  # noqa: E402

PORT = 31337
SERVICE = "rfs"
TIMEOUT = 8

_M = (1 << 64) - 1
_GR1 = 0x9e3779b97f4a7c15
_GR2 = 0xd6e8feb86659fd93
_GR3 = 0x94d049bb133111eb
_S0 = [0x89a31d8f3c5e4b07, 0x2fd6b9147a01ce53, 0xc4b8e27d9613fa20, 0x5a73f0d91e4cb682]

CMD_PUT = 1
CMD_GET = 2


def _rotl(x, r):
    r &= 63
    return x & _M if r == 0 else ((x << r) | (x >> (64 - r))) & _M


def _dsk(data: bytes) -> bytes:
    """Port of main::derive_signing_key from the rfs binary."""
    s = _S0[:]
    n = len(data)
    for i in range(n):
        b = data[i]
        idx = i & 3
        sh = (b & 0x1f) + 1
        x = s[idx]
        x = (x ^ ((i + 1) * _GR1)) & _M
        x ^= (b + 0x100)
        x = _rotl(x & _M, sh)
        x = (x * _GR2) & _M
        x ^= s[(idx + 1) & 3]
        x = (x ^ ((n + i + 1) * _GR3)) & _M
        s[idx] = x & _M
    out = bytearray(32)
    for j in range(32):
        sh1 = (j % 17) + 7
        acc = (s[j & 3] ^ ((j + 1) * _GR1)) & _M
        if n > 0:
            acc = (acc ^ ((data[j % n] << ((j & 7) * 8)) & _M)) & _M
        v = (_rotl(acc, sh1) * _GR2) & _M
        out[j] = (v >> ((j & 7) * 8)) & 0xff
        v ^= s[((j & 3) + 1) & 3]
        v = (v ^ (((j * 13) + 0xA5A5A5A5A5A5A5A5) & _M)) & _M
        s[j & 3] = v & _M
    return bytes(out)


def _sig(msg: bytes) -> bytes:
    return _hmac.new(_dsk(msg), msg, hashlib.sha256).digest()


def _frame(cmd: int, body: bytes, rid: int) -> bytes:
    hdr = b"RFS1" + struct.pack("<HHIQ", 1, cmd, len(body), rid)
    return hdr + _sig(hdr + body) + body


class Checker(BaseChecker):
    def _port(self) -> int:
        return PORT

    def _recvn(self, s: socket.socket, n: int) -> bytes:
        data = b""
        while len(data) < n:
            chunk = s.recv(n - len(data))
            if not chunk:
                break
            data += chunk
        return data

    def _exchange(self, cmd: int, body: bytes):
        rid = secrets.randbits(64)
        try:
            s = socket.create_connection((self.host, self._port()), timeout=TIMEOUT)
            s.settimeout(TIMEOUT)
            s.sendall(_frame(cmd, body, rid))
            hdr = self._recvn(s, 52)
            if len(hdr) < 52:
                self.cquit(Status.MUMBLE, "no response", "short frame header (signature rejected?)")
            blen = struct.unpack("<I", hdr[8:12])[0]
            rbody = self._recvn(s, blen)
            s.close()
        except (ConnectionRefusedError, socket.timeout, OSError) as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        return rbody

    def _put_script(self, name: bytes, content: bytes):
        body = struct.pack("<H", len(name)) + name + struct.pack("<I", len(content)) + content
        rb = self._exchange(CMD_PUT, body)
        if len(rb) < 10 or struct.unpack_from("<H", rb, 0)[0] != 0:
            return None
        return struct.unpack_from("<Q", rb, 2)[0]

    def _get_script(self, sid: int):
        rb = self._exchange(CMD_GET, struct.pack("<Q", sid))
        if len(rb) < 2:
            return None, None
        status = struct.unpack_from("<H", rb, 0)[0]
        if status != 0:
            return status, None
        off = 2 + 8 + 8  # status | id | version
        if len(rb) < off + 2:
            return status, None
        nlen = struct.unpack_from("<H", rb, off)[0]
        off += 2 + nlen
        if len(rb) < off + 4:
            return status, None
        clen = struct.unpack_from("<I", rb, off)[0]
        off += 4
        return status, rb[off:off + clen]

    # ---- SLA ----
    def check(self):
        name = ("chk_" + secrets.token_hex(6)).encode()
        content = secrets.token_hex(16).encode()
        sid = self._put_script(name, content)
        if sid is None:
            self.cquit(Status.MUMBLE, "put_script failed")
        status, got = self._get_script(sid)
        if status != 0 or got is None:
            self.cquit(Status.MUMBLE, "get_script failed", f"status={status}")
        self.assert_eq(got, content, "note content mismatch", status=Status.MUMBLE)
        self.cquit(Status.OK)

    # ---- PUT flag ----
    def put(self, flag_id, flag, vuln):
        name = ("f" + hashlib.sha256((flag_id or flag).encode()).hexdigest()[:16]).encode()
        sid = self._put_script(name, flag.encode())
        if sid is None:
            self.cquit(Status.MUMBLE, "flag store failed")
        # public hint (attacker-facing) = the script id; private = id for GET
        self.cquit(Status.OK, f"id={sid}", str(sid))

    # ---- GET flag ----
    def get(self, flag_id, flag, vuln):
        try:
            sid = int((flag_id or "").strip())
        except ValueError:
            self.cquit(Status.CORRUPT, "bad private state", repr(flag_id))
        status, got = self._get_script(sid)
        if status != 0 or got is None:
            self.cquit(Status.CORRUPT, "flag script missing", f"status={status}")
        self.assert_eq(got.decode(errors="replace"), flag, "flag mismatch", status=Status.CORRUPT)
        self.cquit(Status.OK)


if __name__ == "__main__":
    c = Checker(sys.argv[2])
    try:
        c.action(sys.argv[1], *sys.argv[3:])
    except c.get_check_finished_exception():
        cquit(Status(c.status), c.public, c.private)
