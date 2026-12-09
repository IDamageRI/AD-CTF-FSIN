#!/usr/bin/env python3
"""
Real ForcAD checker for the `powershist` service (PowerShell notes API, :31338).

Flag lives as a PRIVATE note ('.name') owned by a per-flag account. All
credentials are derived deterministically from the ForcAD flag seed
(private_flag_data, argv[3]) so that PUT and GET — separate process
invocations — agree without any shared state.

ForcAD `pfr` contract:
  put <host> <private_flag_data> <flag> <vuln>   stdout=public_id, stderr=private
  get <host> <private_flag_data> <flag> <vuln>   argv[3] == whatever PUT wrote to stderr
We echo the seed back on stderr so GET can re-derive the same account.

"""
import hashlib
import secrets
import sys
from pathlib import Path

import requests

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from checklib import BaseChecker, Status, cquit  # noqa: E402

PORT = 31338
SERVICE = "powershist"
TIMEOUT = 8
# Checker-side secret: keeps derived passwords unguessable by teams.
SALT = "powershist-forcad-checker-v1"


def _rnd(n: int, alphabet: str = "abcdefghijklmnopqrstuvwxyz0123456789") -> str:
    return "".join(secrets.choice(alphabet) for _ in range(n))


def _derive(seed: str):
    def h(tag: str) -> str:
        return hashlib.sha256(f"{seed}|{SALT}|{tag}".encode()).hexdigest()

    username = ("c" + h("user"))[:24]              # ^[a-zA-Z0-9_-]{1,32}$
    password = h("pass")[:32]                       # hex only -> no -like wildcards
    note_name = ".flag_" + h("note")[:20]           # leading dot => private note
    return username, password, note_name


class Checker(BaseChecker):
    def _base(self) -> str:
        return f"http://{self.host}:{PORT}"

    def _auth_header(self, username: str, password: str) -> dict:
        import base64
        token = base64.b64encode(f"{username}:{password}".encode()).decode()
        return {"Authorization": f"Bearer {token}"}

    # ---- SLA ----
    def check(self):
        base = self._base()
        try:
            r = requests.get(f"{base}/health", timeout=TIMEOUT)
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        self.check_response(r, "bad /health")
        data = self.get_json(r, "invalid /health json")
        self.assert_eq(data.get("status"), "ok", "unexpected /health status", status=Status.MUMBLE)

        # Functional round-trip on a throwaway account.
        user = "chk" + _rnd(10, "abcdef0123456789")
        pw = _rnd(24, "abcdef0123456789")
        try:
            rr = requests.post(f"{base}/api/register", json={"username": user, "password": pw}, timeout=TIMEOUT)
            if rr.status_code not in (201, 409):
                self.cquit(Status.MUMBLE, "register failed", f"HTTP {rr.status_code}: {rr.text[:200]}")
            name, content = ".chk_" + _rnd(10), _rnd(24)
            hdr = self._auth_header(user, pw)
            cr = requests.post(f"{base}/api/notes", json={"name": name, "content": content, "private": True},
                               headers=hdr, timeout=TIMEOUT)
            if cr.status_code != 201:
                self.cquit(Status.MUMBLE, "note create failed", f"HTTP {cr.status_code}: {cr.text[:200]}")
            gr = requests.get(f"{base}/api/notes/{name}", headers=hdr, timeout=TIMEOUT)
            if gr.status_code != 200:
                self.cquit(Status.MUMBLE, "note read failed", f"HTTP {gr.status_code}: {gr.text[:200]}")
            got = self.get_json(gr, "invalid note json")
            self.assert_eq(got.get("content"), content, "note content mismatch", status=Status.MUMBLE)
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        self.cquit(Status.OK)

    # ---- PUT flag ----
    def put(self, flag_id, flag, vuln):
        seed = flag_id  # private_flag_data
        username, password, note_name = _derive(seed)
        base = self._base()
        try:
            rr = requests.post(f"{base}/api/register", json={"username": username, "password": password}, timeout=TIMEOUT)
            if rr.status_code not in (201, 409):
                self.cquit(Status.MUMBLE, "register failed", f"HTTP {rr.status_code}: {rr.text[:200]}")
            hdr = self._auth_header(username, password)
            cr = requests.post(f"{base}/api/notes",
                               json={"name": note_name, "content": flag, "private": True},
                               headers=hdr, timeout=TIMEOUT)
            if cr.status_code != 201:
                self.cquit(Status.MUMBLE, "flag store failed", f"HTTP {cr.status_code}: {cr.text[:200]}")
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        # public (attacker-facing flag_id hint) = the owner account; private = seed for GET
        self.cquit(Status.OK, f"user={username} note={note_name}", seed)

    # ---- GET flag ----
    def get(self, flag_id, flag, vuln):
        seed = flag_id  # == seed echoed by PUT (stderr -> private_flag_data)
        username, password, note_name = _derive(seed)
        base = self._base()
        try:
            hdr = self._auth_header(username, password)
            gr = requests.get(f"{base}/api/notes/{note_name}", headers=hdr, timeout=TIMEOUT)
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        if gr.status_code == 401:
            self.cquit(Status.CORRUPT, "account lost", "auth rejected for checker account")
        if gr.status_code == 404:
            self.cquit(Status.CORRUPT, "flag note missing", note_name)
        self.check_response(gr, "note read failed")
        data = self.get_json(gr, "invalid note json")
        self.assert_in("content", data, "no content field", status=Status.CORRUPT)
        self.assert_eq(data["content"], flag, "flag mismatch", status=Status.CORRUPT)
        self.cquit(Status.OK)


if __name__ == "__main__":
    c = Checker(sys.argv[2])
    try:
        c.action(sys.argv[1], *sys.argv[3:])
    except c.get_check_finished_exception():
        cquit(Status(c.status), c.public, c.private)
