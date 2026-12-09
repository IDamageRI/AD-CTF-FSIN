#!/usr/bin/env python3
"""
Real ForcAD checker for the `harborflow` service (Java/Spring, :8080).

Flag lives as the CONTENT of a Document owned by a per-flag user+org. All
credentials are derived deterministically from the ForcAD flag seed so PUT
and GET (separate process invocations) agree. The server-generated orgId and
documentId are threaded PUT -> GET via the private_flag_data channel (stderr),
which ForcAD passes back to GET as argv[3] for `pfr` checkers.

ForcAD `pfr` contract:
  put <host> <private_flag_data> <flag> <vuln>   stdout=public_id, stderr=private
  get <host> <private_flag_data> <flag> <vuln>   argv[3] == what PUT wrote to stderr

Legitimate flow (what a defender's service must keep working):
  register -> create org (creator becomes ORG_ADMIN) -> create document with
  contentBase64=flag -> download document bytes.

"""
import base64
import hashlib
import secrets
import sys
from pathlib import Path

import requests

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from checklib import BaseChecker, Status, cquit  # noqa: E402

PORT = 8080
SERVICE = "harborflow"
TIMEOUT = 12
# Checker-side secret: keeps derived credentials unguessable by teams.
SALT = "harborflow-forcad-checker-v1"


def _rnd(n: int, alphabet: str = "abcdefghijklmnopqrstuvwxyz0123456789") -> str:
    return "".join(secrets.choice(alphabet) for _ in range(n))


def _h(seed: str, tag: str) -> str:
    return hashlib.sha256(f"{seed}|{SALT}|{tag}".encode()).hexdigest()


def _uuid_from(seed: str, tag: str) -> str:
    x = _h(seed, tag)
    return f"{x[0:8]}-{x[8:12]}-{x[12:16]}-{x[16:20]}-{x[20:32]}"


def _creds(seed: str):
    email = f"c{_h(seed, 'email')[:18]}@chk.local"
    username = f"chk{_h(seed, 'user')[:18]}"      # 3..80, unique
    password = _h(seed, 'pass')[:24]               # 8..200
    slug = f"o{_h(seed, 'slug')[:30]}"             # ^[a-z0-9-]{3,64}$ (hex ok)
    return email, username, password, slug


class Checker(BaseChecker):
    def _base(self) -> str:
        return f"http://{self.host}:{PORT}"

    def _bearer(self, token: str) -> dict:
        return {"Authorization": f"Bearer {token}"}

    def _register(self, email, username, password):
        r = requests.post(f"{self._base()}/api/v1/auth/register",
                          json={"email": email, "username": username, "password": password},
                          timeout=TIMEOUT)
        return r

    def _login(self, username, password):
        r = requests.post(f"{self._base()}/api/v1/auth/login",
                          json={"usernameOrEmail": username, "password": password},
                          timeout=TIMEOUT)
        return r

    def _create_org(self, token, name, slug):
        return requests.post(f"{self._base()}/api/v1/orgs",
                            json={"name": name, "slug": slug},
                            headers=self._bearer(token), timeout=TIMEOUT)

    def _create_doc(self, token, org_id, target_id, title, content):
        body = {
            "targetType": "VESSEL",
            "targetId": target_id,
            "title": title,
            "documentType": "CERTIFICATE",
            "filePath": "flag.txt",
            "contentBase64": base64.b64encode(content.encode()).decode(),
        }
        return requests.post(f"{self._base()}/api/v1/orgs/{org_id}/documents",
                            json=body, headers=self._bearer(token), timeout=TIMEOUT)

    def _download(self, token, org_id, doc_id):
        return requests.get(f"{self._base()}/api/v1/orgs/{org_id}/documents/{doc_id}/download",
                           headers=self._bearer(token), timeout=TIMEOUT)

    # ---- SLA ----
    def check(self):
        base = self._base()
        try:
            email = f"c{_rnd(16, 'abcdef0123456789')}@chk.local"
            username = f"chk{_rnd(16, 'abcdef0123456789')}"
            password = _rnd(24, "abcdef0123456789")
            slug = f"o{_rnd(20, 'abcdef0123456789')}"

            rr = self._register(email, username, password)
            if rr.status_code not in (200, 201):
                self.cquit(Status.MUMBLE, "register failed", f"HTTP {rr.status_code}: {rr.text[:200]}")
            token = self.get_json(rr, "invalid register json").get("accessToken")
            self.assert_(bool(token), "no accessToken on register", status=Status.MUMBLE)

            org = self._create_org(token, "Check Org", slug)
            if org.status_code not in (200, 201):
                self.cquit(Status.MUMBLE, "org create failed", f"HTTP {org.status_code}: {org.text[:200]}")
            org_id = self.get_json(org, "invalid org json").get("id")
            self.assert_(bool(org_id), "no org id", status=Status.MUMBLE)

            marker = _rnd(24)
            cr = self._create_doc(token, org_id, _uuid_from(marker, "t"), "manifest", marker)
            if cr.status_code not in (200, 201):
                self.cquit(Status.MUMBLE, "doc create failed", f"HTTP {cr.status_code}: {cr.text[:200]}")
            doc_id = self.get_json(cr, "invalid doc json").get("id")
            self.assert_(bool(doc_id), "no doc id", status=Status.MUMBLE)

            dl = self._download(token, org_id, doc_id)
            if dl.status_code != 200:
                self.cquit(Status.MUMBLE, "download failed", f"HTTP {dl.status_code}: {dl.text[:200]}")
            self.assert_eq(dl.content.decode(errors="replace"), marker, "content mismatch", status=Status.MUMBLE)
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        self.cquit(Status.OK)

    # ---- PUT flag ----
    def put(self, flag_id, flag, vuln):
        seed = flag_id
        email, username, password, slug = _creds(seed)
        try:
            rr = self._register(email, username, password)
            if rr.status_code not in (200, 201):
                # account may already exist from a retried PUT -> fall back to login
                lr = self._login(username, password)
                if lr.status_code != 200:
                    self.cquit(Status.MUMBLE, "register failed", f"HTTP {rr.status_code}: {rr.text[:200]}")
                token = self.get_json(lr, "invalid login json").get("accessToken")
            else:
                token = self.get_json(rr, "invalid register json").get("accessToken")
            if not token:
                self.cquit(Status.MUMBLE, "no token after auth", "")

            org = self._create_org(token, "Fleet HQ", slug)
            if org.status_code not in (200, 201):
                self.cquit(Status.MUMBLE, "org create failed", f"HTTP {org.status_code}: {org.text[:200]}")
            org_id = self.get_json(org, "invalid org json").get("id")

            cr = self._create_doc(token, org_id, _uuid_from(seed, "target"), "certificate", flag)
            if cr.status_code not in (200, 201):
                self.cquit(Status.MUMBLE, "flag store failed", f"HTTP {cr.status_code}: {cr.text[:200]}")
            doc_id = self.get_json(cr, "invalid doc json").get("id")
            if not doc_id:
                self.cquit(Status.MUMBLE, "no doc id", "")
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        # public hint (attacker-facing) = org/doc location; private = state for GET
        self.cquit(Status.OK, f"org={org_id} doc={doc_id}", f"{seed}|{org_id}|{doc_id}")

    # ---- GET flag ----
    def get(self, flag_id, flag, vuln):
        parts = (flag_id or "").split("|")
        if len(parts) != 3:
            self.cquit(Status.CORRUPT, "bad private state", f"got {flag_id!r}")
        seed, org_id, doc_id = parts
        _, username, password, _ = _creds(seed)
        try:
            lr = self._login(username, password)
            if lr.status_code != 200:
                self.cquit(Status.CORRUPT, "account lost", f"login HTTP {lr.status_code}")
            token = self.get_json(lr, "invalid login json").get("accessToken")
            dl = self._download(token, org_id, doc_id)
        except requests.RequestException as exc:
            self.cquit(Status.DOWN, "service unreachable", str(exc))
        if dl.status_code in (403, 404):
            self.cquit(Status.CORRUPT, "flag document missing", f"HTTP {dl.status_code}")
        self.check_response(dl, "download failed")
        self.assert_eq(dl.content.decode(errors="replace"), flag, "flag mismatch", status=Status.CORRUPT)
        self.cquit(Status.OK)


if __name__ == "__main__":
    c = Checker(sys.argv[2])
    try:
        c.action(sys.argv[1], *sys.argv[3:])
    except c.get_check_finished_exception():
        cquit(Status(c.status), c.public, c.private)
