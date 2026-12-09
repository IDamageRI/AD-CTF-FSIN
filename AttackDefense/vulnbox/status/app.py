#!/usr/bin/env python3
"""
Team vulnbox status board + local self-service admin.

Runs on each team's vulnbox PC. Two jobs:

1. Liveness view (read-only, no auth) — a fullscreen "is my stack alive?"
   board. Server-side probes the team's OWN services on the internal docker
   network and shows green/red tiles with latency and last-check time.

2. Self-service admin (optional, token-gated) — lets the team restart / view
   logs of ONLY their own services, via the Docker socket, using the same
   allow-list as `vulnctl`. Enabled only when STATUS_ADMIN_TOKEN is set.

Env:
  TEAM_NAME            display name, e.g. "team1"
  SCOREBOARD_URL       link to ForcAD scoreboard (shown in footer), optional
  STATUS_ADMIN_TOKEN   if set, enables restart/logs admin actions
  SERVICES             JSON override of the probe list (optional)
  STATUS_PORT          listen port (default 8090)
"""
from __future__ import annotations

import json
import os
import socket
import time
from urllib.request import urlopen
from urllib.error import URLError, HTTPError

from flask import Flask, jsonify, render_template, request

TEAM_NAME = os.environ.get("TEAM_NAME", "team")
SCOREBOARD_URL = os.environ.get("SCOREBOARD_URL", "")
ADMIN_TOKEN = os.environ.get("STATUS_ADMIN_TOKEN", "")
STATUS_PORT = int(os.environ.get("STATUS_PORT", "8090"))

# Allow-list mirrors ssh/vulnctl: a team may only touch its own services.
ALLOWED_SERVICES = {
    "depola", "powershist", "rfs", "ssh",
    "harborflow-app", "harborflow-nginx", "harborflow-frontend",
    "harborflow-postgres", "harborflow-redis",
}

# Scored / player-facing services shown as big tiles. Probed over the internal
# docker network (service name = DNS name inside the compose project).
DEFAULT_SERVICES = [
    {"name": "depola", "label": "Depola", "kind": "http",
     "url": "http://depola:56812/", "port": 56812, "ok_below": 500},
    {"name": "powershist", "label": "PowersHist", "kind": "http",
     "url": "http://powershist:31338/health", "port": 31338, "ok_below": 500},
    {"name": "harborflow", "container": "harborflow-app", "label": "HarborFlow", "kind": "http",
     "url": "http://harborflow-app:8080/", "port": 8080, "ok_below": 500},
    {"name": "rfs", "label": "RFS", "kind": "tcp",
     "host": "rfs", "port": 31339, "public_port": 31337},
    {"name": "ssh", "label": "SSH (patch)", "kind": "tcp",
     "host": "ssh", "port": 22},
]

try:
    SERVICES = json.loads(os.environ["SERVICES"]) if os.environ.get("SERVICES") else DEFAULT_SERVICES
except (ValueError, KeyError):
    SERVICES = DEFAULT_SERVICES

app = Flask(__name__, template_folder="templates")


def _probe_http(spec: dict) -> dict:
    start = time.monotonic()
    try:
        resp = urlopen(spec["url"], timeout=4)
        code = resp.getcode()
        resp.read(64)
        up = code < spec.get("ok_below", 500)
        return {"up": up, "code": code, "latency_ms": round((time.monotonic() - start) * 1000)}
    except HTTPError as exc:  # service answered, even if 4xx — it is alive
        up = exc.code < spec.get("ok_below", 500)
        return {"up": up, "code": exc.code, "latency_ms": round((time.monotonic() - start) * 1000)}
    except (URLError, socket.timeout, OSError) as exc:
        return {"up": False, "code": None, "latency_ms": None, "error": str(getattr(exc, "reason", exc))}


def _probe_tcp(spec: dict) -> dict:
    start = time.monotonic()
    try:
        with socket.create_connection((spec["host"], spec["port"]), timeout=4):
            return {"up": True, "code": None, "latency_ms": round((time.monotonic() - start) * 1000)}
    except OSError as exc:
        return {"up": False, "code": None, "latency_ms": None, "error": str(exc)}


def probe_all() -> list:
    out = []
    for spec in SERVICES:
        result = _probe_tcp(spec) if spec.get("kind") == "tcp" else _probe_http(spec)
        out.append({
            "name": spec["name"],
            "container": spec.get("container", spec["name"]),
            "label": spec.get("label", spec["name"]),
            "port": spec.get("public_port", spec.get("port")),
            **result,
        })
    return out


# ---- Docker control (self-service admin, optional) ----

def _docker_client():
    try:
        import docker  # type: ignore
    except ImportError:
        return None
    try:
        return docker.from_env()
    except Exception:
        return None


def _own_containers(client, service: str):
    # Containers of THIS compose project with the requested compose service label.
    project = os.environ.get("TEAM_COMPOSE_PROJECT")
    if not project:
        return []
    return client.containers.list(all=True, filters={"label": [
        f"com.docker.compose.project={project}", f"com.docker.compose.service={service}",
    ]})


def _admin_ok() -> bool:
    if not ADMIN_TOKEN:
        return False
    provided = request.headers.get("X-Admin-Token") or (request.get_json(silent=True) or {}).get("token", "")
    return bool(provided) and provided == ADMIN_TOKEN


@app.get("/")
def index():
    return render_template(
        "index.html",
        team_name=TEAM_NAME,
        scoreboard_url=SCOREBOARD_URL,
        admin_enabled=bool(ADMIN_TOKEN),
    )


@app.get("/api/status")
def api_status():
    services = probe_all()
    up = sum(1 for s in services if s["up"])
    return jsonify({
        "team": TEAM_NAME,
        "ts": int(time.time()),
        "up": up,
        "total": len(services),
        "all_up": up == len(services),
        "services": services,
    })


@app.post("/api/admin/restart")
def api_restart():
    if not _admin_ok():
        return jsonify({"ok": False, "error": "admin disabled or bad token"}), 403
    service = str((request.get_json(silent=True) or {}).get("service", "")).strip()
    if service not in ALLOWED_SERVICES:
        return jsonify({"ok": False, "error": f"service not allowed: {service}"}), 400
    client = _docker_client()
    if client is None:
        return jsonify({"ok": False, "error": "docker socket not available"}), 503
    restarted = []
    for c in _own_containers(client, service):
        c.restart(timeout=10)
        restarted.append(c.name)
    if not restarted:
        return jsonify({"ok": False, "error": "no such running service"}), 404
    return jsonify({"ok": True, "restarted": restarted})


@app.post("/api/admin/logs")
def api_logs():
    if not _admin_ok():
        return jsonify({"ok": False, "error": "admin disabled or bad token"}), 403
    service = str((request.get_json(silent=True) or {}).get("service", "")).strip()
    if service not in ALLOWED_SERVICES:
        return jsonify({"ok": False, "error": f"service not allowed: {service}"}), 400
    client = _docker_client()
    if client is None:
        return jsonify({"ok": False, "error": "docker socket not available"}), 503
    for c in _own_containers(client, service):
        tail = c.logs(tail=120).decode("utf-8", "replace")
        return jsonify({"ok": True, "service": service, "container": c.name, "logs": tail})
    return jsonify({"ok": False, "error": "no such service"}), 404


if __name__ == "__main__":
    app.run("0.0.0.0", port=STATUS_PORT, threaded=True)
