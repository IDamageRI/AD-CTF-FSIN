"""RFS1 wire format for reindexing local files. From the bundled RFS client."""
import hashlib
import hmac as _hmac
import struct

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


