#!/usr/bin/env python3
"""
Real ForcAD checker for the `depola` service (Flask + native process_hub, :56812).

Flag lives as a NOTE inside a per-flag worker process, created through the VM
script `create` statement (the legitimate note-creation path; the same
create_note primitive the web UI's copy-note uses). Credentials are derived
deterministically from the ForcAD flag seed; the server-generated process id and
note id are threaded PUT -> GET via private_flag_data (stderr) for `pfr`.

ForcAD `pfr` contract:
  put <host> <private_flag_data> <flag> <vuln>   stdout=public_id, stderr=private
  get <host> <private_flag_data> <flag> <vuln>   argv[3] == what PUT wrote to stderr

Legitimate flow (what a defender's service must keep working):
  register (auto-login, session cookie) -> create process -> run VM script
  `create title "..." data "<flag>"` -> read it back with `read "<note-id>"`.

"""
import base64
import hashlib
import sys
from pathlib import Path

import requests

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from checklib import BaseChecker, Status, cquit  # noqa: E402

PORT = 56812
SERVICE = "depola"
TIMEOUT = 12
SALT = "depola-forcad-checker-v1"
SEP = "\x1f"
# Worker idle timeout; must comfortably exceed flag_lifetime * round_time.
PROC_TIMEOUT = 3600


def _h(seed: str, tag: str) -> str:
    return hashlib.sha256(f"{seed}|{SALT}|{tag}".encode()).hexdigest()


def _creds(seed: str):
    username = f"chk{_h(seed, 'user')[:18]}"   # >=3, unique
    password = _h(seed, 'pass')[:24]            # >=8
    return username, password


def _vm_quote(value: str) -> str:
    return '"' + value.replace("\\", "\\\\").replace('"', '\\"') + '"'


def _b64_script(text: str) -> str:
    return base64.b64encode(text.encode()).decode()


class Checker(BaseChecker):
    def _base(self) -> str:
        return f"http://{self.host}:{PORT}"

    def _session_login(self, username, password, register=True):
        s = requests.Session()
        if register:
            s.post(f"{self._base()}/register",
                   data={"username": username, "password": password},
                   timeout=TIMEOUT, allow_redirects=True)
        # Ensure an authenticated session regardless of whether register
        # auto-logged-in or the account already existed.
        s.post(f"{self._base()}/login",
               data={"username": username, "password": password},
               timeout=TIMEOUT, allow_redirects=True)
        return s

    def _create_process(self, s, label):
        r = s.post(f"{self._base()}/api/processes",
                   json={"label": label, "timeout_seconds": PROC_TIMEOUT},
                   timeout=TIMEOUT)
        return r

    def _run_script(self, s, pid, text):
        return s.post(f"{self._base()}/api/processes/{pid}/script",
                      json={"script": _b64_script(text)}, timeout=TIMEOUT)

    @staticmethod
    def _parse_record(line: str):
        """note_id<US>title<US>content_b64, optionally prefixed by 'created '/'read'."""
        for prefix in ("created ", "edited ", "copied ", "read "):
            if line.startswith(prefix):
                line = line[len(prefix):]
                break
        parts = line.split(SEP)
        if len(parts) >= 3:
            note_id, title, content_b64 = parts[0].strip(), parts[1], parts[2].strip()
            try:
                content = base64.b64decode(content_b64, validate=True).decode(errors="replace")
            except Exception:
                content = None
            return note_id, title, content
        return None, None, None

    # ---- SLA ----
    def check(self):
        import secrets
        username = f"chk{secrets.token_hex(9)}"
        password = secrets.token_hex(12)
        marker = secrets.token_hex(12).upper()
        try:
            s = self._session_login(username, password)
            cp = self._create_process(s, "sla")
            if cp.status_code != 200 or not cp.json().get("ok"):
                self.cquit(Status.MUMBLE, "process create failed", cp.text[:200])
            pid = cp.json()["process_id"]
            cr = self._run_script(s, pid, f'create title="sla" data={_vm_quote(marker)}')
            if cr.status_code != 200 or not cr.json().get("ok"):
                self.cquit(Status.MUMBLE, "note create failed", cr.text[:200])
            note_id, _, _ = self._parse_record(cr.json().get("output", ""))
            note_id = note_id or "note-0000"
            rd = self._run_script(s, pid, f'read id={_vm_quote(note_id)}')
            if rd.status_code != 200 or not rd.json().get("ok"):
                self.cquit(Status.MUMBLE, "note read failed", rd.text[:200])
            _, _, content = self._parse_record(rd.json().get("output", ""))
            self.assert_eq(content, marker, "note content mismatch", status=Status.MUMBLE)
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        except (ValueError, KeyError) as exc:
            self.cquit(Status.MUMBLE, "bad service response", str(exc))
        self.cquit(Status.OK)

    # ---- PUT flag ----
    def put(self, flag_id, flag, vuln):
        seed = flag_id
        username, password = _creds(seed)
        try:
            s = self._session_login(username, password)
            cp = self._create_process(s, "manifest")
            if cp.status_code != 200 or not cp.json().get("ok"):
                self.cquit(Status.MUMBLE, "process create failed", cp.text[:200])
            pid = cp.json()["process_id"]
            cr = self._run_script(s, pid, f'create title="flag" data={_vm_quote(flag)}')
            if cr.status_code != 200 or not cr.json().get("ok"):
                self.cquit(Status.MUMBLE, "flag store failed", cr.text[:200])
            note_id, _, _ = self._parse_record(cr.json().get("output", ""))
            note_id = note_id or "note-0000"
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        except (ValueError, KeyError) as exc:
            self.cquit(Status.MUMBLE, "bad service response", str(exc))
        self.cquit(Status.OK, f"proc={pid} note={note_id}", f"{seed}|{pid}|{note_id}")

    # ---- GET flag ----
    def get(self, flag_id, flag, vuln):
        parts = (flag_id or "").split("|")
        if len(parts) != 3:
            self.cquit(Status.CORRUPT, "bad private state", f"got {flag_id!r}")
        seed, pid, note_id = parts
        username, password = _creds(seed)
        try:
            s = self._session_login(username, password, register=False)
            rd = self._run_script(s, pid, f'read id={_vm_quote(note_id)}')
            if rd.status_code != 200:
                self.cquit(Status.CORRUPT, "flag process gone", f"HTTP {rd.status_code}: {rd.text[:160]}")
            body = rd.json()
            if not body.get("ok"):
                self.cquit(Status.CORRUPT, "flag note unreadable", str(body.get("error"))[:160])
            _, _, content = self._parse_record(body.get("output", ""))
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        except (ValueError, KeyError) as exc:
            self.cquit(Status.CORRUPT, "bad service response", str(exc))
        self.assert_eq(content, flag, "flag mismatch", status=Status.CORRUPT)
        self.cquit(Status.OK)


if __name__ == "__main__":
    c = Checker(sys.argv[2])
    try:
        c.action(sys.argv[1], *sys.argv[3:])
    except c.get_check_finished_exception():
        cquit(Status(c.status), c.public, c.private)
