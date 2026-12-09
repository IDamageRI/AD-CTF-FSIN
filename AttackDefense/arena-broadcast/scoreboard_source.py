"""Read-only LAN spectator board for the bundled ForcAD server (Python 3.8+)."""

import argparse
from datetime import datetime, timezone
from http.client import HTTPException
import json
import math
import threading
from urllib.parse import urlencode, urlsplit
from urllib.request import build_opener, HTTPRedirectHandler, ProxyHandler, Request
from uuid import uuid4


STATUSES = {101: "UP", 102: "CORRUPT", 103: "MUMBLE", 104: "DOWN",
            110: "CHECK FAILED", -1: "OFFLINE"}


def now():
    # flag_stolen does not include a timestamp. Record when the observer received it.
    return datetime.now(timezone.utc).isoformat(timespec="milliseconds")


def number(value, default=0):
    try:
        numeric = float(value)
    except (ValueError, TypeError, OverflowError):
        return default
    return numeric if math.isfinite(numeric) else default


def directory(records):
    return {str(row["id"]): str(row["name"])[:160] for row in records}


class ArenaState:
    """One writer consumes upstream events. All local viewers share its cache."""

    def __init__(self):
        self.lock = threading.Lock()
        self.team_names = {}
        self.task_names = {}
        self.game_start = None
        self.state = {
            "online": False, "phase": "offline", "round": None, "roundStart": None,
            "roundTime": None, "teams": [], "events": [], "updatedAt": None,
        }

    def encoded(self):
        with self.lock:
            return json.dumps(self.state, ensure_ascii=False, allow_nan=False).encode("utf-8")

    def disconnected(self):
        with self.lock:
            self.state.update(online=False, phase="offline")

    def consume(self, namespace, event, payload):
        data = payload["data"]
        with self.lock:
            if namespace == "/game_events" and event == "init_scoreboard":
                self.team_names = directory(data["teams"])
                self.task_names = directory(data["tasks"])
                config = data.get("config") or {}
                start = config.get("start_time")
                if self.game_start != start:
                    self.state["events"] = []
                self.game_start = start
                self.state["roundTime"] = number(config.get("round_time"), None)
                self.scoreboard(data.get("state") or {})
            elif namespace == "/game_events" and event == "update_scoreboard":
                self.scoreboard(data)
            elif namespace == "/live_events" and event == "flag_stolen":
                self.capture(data)

    def scoreboard(self, data):
        round_id = int(number(data.get("round")))
        if self.state["round"] is not None and round_id < self.state["round"]:
            self.state["events"] = []
        results = {(str(row["team_id"]), str(row["task_id"])): row
                   for row in data.get("team_tasks", [])}
        teams = []
        for team_id, team_name in self.team_names.items():
            score = 0.0
            services = []
            for task_id, task_name in self.task_names.items():
                row = results.get((team_id, task_id), {})
                checks = max(1, number(row.get("checks")))
                score += number(row.get("score")) * (number(row.get("checks_passed")) / checks)
                status = STATUSES.get(number(row.get("status")), "UNKNOWN")
                services.append({"name": task_name, "status": status})
            teams.append({"id": team_id, "name": team_name,
                          "score": round(number(score), 2), "services": services})
        teams.sort(key=lambda t: -t["score"])
        self.state.update(
            teams=teams, round=round_id, roundStart=number(data.get("round_start"), None),
            online=True, phase="live" if round_id > 0 else "waiting", updatedAt=now(),
        )

    def capture(self, data):
        source, target = str(data["attacker_id"]), str(data["victim_id"])
        service = self.task_names.get(str(data["task_id"]))
        if source not in self.team_names or target not in self.team_names or service is None:
            return
        stamp = now()
        item = {"id": uuid4().hex, "from": source, "to": target, "service": service,
                "count": 1, "delta": number(data.get("attacker_delta")), "at": stamp}
        self.state["events"] = [item, *self.state["events"][:99]]
        self.state["updatedAt"] = stamp


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def upstream_url(value):
    parts = urlsplit(value)
    if (parts.scheme not in ("http", "https") or not parts.hostname or parts.username
            or parts.password or parts.path not in ("", "/") or parts.query or parts.fragment):
        raise argparse.ArgumentTypeError("Use an http(s) origin, e.g. http://127.0.0.1:8080")
    try:
        _ = parts.port
    except ValueError as exc:
        raise argparse.ArgumentTypeError(str(exc)) from exc
    return value.rstrip("/")


class EventStream:
    """Minimal Engine.IO v4 text polling for the two public Socket.IO namespaces."""

    def __init__(self, base_url, board):
        self.url = base_url + "/socket.io/?EIO=4&transport=polling"
        self.http = build_opener(ProxyHandler({}), NoRedirect())
        self.board = board

    def request(self, url, payload=None, timeout=5):
        data = payload.encode() if payload is not None else None
        request = Request(url, data=data, headers={"Content-Type": "text/plain;charset=UTF-8"})
        with self.http.open(request, timeout=timeout) as response:
            raw = response.read(2_000_001)
        if len(raw) > 2_000_000:
            raise ValueError("Upstream packet too large")
        return raw.decode("utf-8")

    def listen(self, stop):
        opening = self.request(self.url)
        if not opening.startswith("0"):
            raise ValueError("Missing Engine.IO handshake")
        init = json.loads(opening[1:])
        url = self.url + "&" + urlencode({"sid": init["sid"]})
        timeout = min(90, max(10, (init["pingInterval"] + init["pingTimeout"]) / 1000 + 2))
        self.request(url, "40/game_events,\x1e40/live_events,")
        while not stop.is_set():
            for packet in self.request(url, timeout=timeout).split("\x1e"):
                if packet == "2":
                    self.request(url, "3")
                elif packet.startswith("42/"):
                    namespace, _, event_json = packet[2:].partition(",")
                    event, payload = json.loads(event_json)
                    self.board.consume(namespace, event, payload)
                elif packet.startswith(("1", "41", "44")):
                    raise ConnectionError("Upstream closed the event session")

    def run(self, stop):
        while not stop.is_set():
            try:
                self.listen(stop)
            except (OSError, HTTPException, ValueError, KeyError, TypeError, AttributeError, OverflowError):
                self.board.disconnected()
                stop.wait(3)


