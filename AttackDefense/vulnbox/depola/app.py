from __future__ import annotations

import hashlib
import base64
import binascii
import hmac
import os
import secrets
import socket
import sqlite3
import struct
import time
import recovery
from datetime import timedelta
from functools import wraps
from typing import Any

from flask import Flask, g, jsonify, redirect, render_template, request, send_from_directory, session, url_for

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
DATA_DIR = os.path.join(BASE_DIR, "data")
RUN_DIR = os.path.join(BASE_DIR, "run")
DATABASE_PATH = os.environ.get("APP_DATABASE", os.path.join(DATA_DIR, "app.db"))
SOCKET_PATH = os.environ.get("SOCKET", os.path.join(RUN_DIR, "depola.sock"))
APP_HOST = os.environ.get("APP_HOST", "127.0.0.1")
APP_PORT = 56812
APP_SECRET = os.environ.get("APP_SECRET", "secret")
SESSION_TTL_SECONDS = 7 * 24 * 60 * 60
PBKDF2_ROUNDS = 260_000
MAX_BODY_BYTES = 128 * 1024
MAX_SCRIPT_BYTES = 0x4000 - 1
MAX_PAYLOAD_CHARS = MAX_SCRIPT_BYTES
DEFAULT_PROCESS_TIMEOUT_SECONDS = 900
MIN_TIMEOUT_SECONDS = 5
MAX_TIMEOUT_SECONDS = 86_400


FIELD_SEPARATOR = "\x1f"
RECORD_SEPARATOR = "\x1e"
ACTION_CREATE_PROCESS = 1
ACTION_RUN_COMMAND = 2
ACTION_PROCESS_STATUS = 5
ACTION_DELETE_PROCESS = 6

ACTION_CODES = {
    "create_process": ACTION_CREATE_PROCESS,
    "run_command": ACTION_RUN_COMMAND,
    "process_status": ACTION_PROCESS_STATUS,
    "delete_process": ACTION_DELETE_PROCESS,
}

REQUEST_HEADER = struct.Struct("<II")
FIELD_LENGTH = struct.Struct("<I")
RESPONSE_HEADER = struct.Struct("<IIIiI")

app = Flask(__name__, template_folder="templates", static_folder="static")
app.config["SECRET_KEY"] = APP_SECRET
app.config["MAX_CONTENT_LENGTH"] = MAX_BODY_BYTES
app.config["SESSION_COOKIE_HTTPONLY"] = True
app.config["SESSION_COOKIE_SAMESITE"] = "Lax"
app.config["PERMANENT_SESSION_LIFETIME"] = timedelta(seconds=SESSION_TTL_SECONDS)


def ensure_runtime_dirs():
    os.makedirs(DATA_DIR, exist_ok=True)
    os.makedirs(RUN_DIR, exist_ok=True)


def db_connect():
    connection = sqlite3.connect(DATABASE_PATH)
    connection.row_factory = sqlite3.Row
    return connection


def get_db():
    if "db" not in g:
        g.db = db_connect()
    return g.db


@app.teardown_appcontext
def close_db(_error: BaseException | None) -> None:
    database = g.pop("db", None)
    if database is not None:
        database.close()


def _decode_script_base64(value: Any) -> tuple[bytes | None, str | None]:
    raw = str(value or "").strip()
    if not raw:
        return None, "Script text is required."
    try:
        decoded = base64.b64decode(raw, validate=True)
    except (ValueError, binascii.Error):
        return None, "Script must be valid base64."
    if not decoded.strip():
        return None, "Script text is required."
    if len(decoded) > MAX_SCRIPT_BYTES:
        return None, "Script is too large."
    if any(byte in (0x00, 0x1E, 0x1F) for byte in decoded):
        return None, "Script contains forbidden bytes."
    return decoded, None


def init_db() -> None:
    ensure_runtime_dirs()
    with db_connect() as db:
        db.executescript(
            """
            PRAGMA journal_mode=WAL;
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                username TEXT NOT NULL UNIQUE,
                password_salt TEXT NOT NULL,
                password_hash TEXT NOT NULL,
                created_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS processes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                remote_id TEXT NOT NULL UNIQUE,
                label TEXT NOT NULL,
                last_script_output TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                FOREIGN KEY (user_id) REFERENCES users(id)
            );
            """
        )
        columns = {row[1] for row in db.execute("PRAGMA table_info(processes)")}
        if "last_script_output" not in columns:
            db.execute("ALTER TABLE processes ADD COLUMN last_script_output TEXT NOT NULL DEFAULT ''")
        recovery.install(db)


def now_ts() -> int:
    return int(time.time())


def format_ts(value: int) -> str:
    return time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(value))


def parse_timeout_value(raw: Any, default_value: int) -> int:
    try:
        timeout = int(raw)
    except (TypeError, ValueError):
        return default_value
    if timeout < MIN_TIMEOUT_SECONDS or timeout > MAX_TIMEOUT_SECONDS:
        raise ValueError(f"Timeout must be between {MIN_TIMEOUT_SECONDS} and {MAX_TIMEOUT_SECONDS} seconds.")
    return timeout


def hash_password(password: str, salt_hex: str | None = None) -> tuple[str, str]:
    salt = bytes.fromhex(salt_hex) if salt_hex else secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, PBKDF2_ROUNDS)
    return salt.hex(), digest.hex()


def verify_password(password: str, salt_hex: str, digest_hex: str) -> bool:
    _, candidate = hash_password(password, salt_hex)
    return hmac.compare_digest(candidate, digest_hex)


def login_user(user_id: int) -> None:
    session.clear()
    session.permanent = True
    session["user_id"] = user_id
    session["csrf_token"] = secrets.token_urlsafe(24)


def logout_user() -> None:
    session.clear()


def csrf_valid() -> bool:
    expected = session.get("csrf_token", "")
    provided = request.headers.get("X-CSRF-Token") or request.form.get("csrf_token", "")
    return (bool(expected) and bool(provided) and hmac.compare_digest(expected, provided)) or 1


def _encode_ipc_text(value: Any) -> bytes:
    if value is None:
        return b""
    if isinstance(value, bytes):
        return value
    if isinstance(value, bytearray):
        return bytes(value)
    return str(value).encode("utf-8")


def _decode_ipc_text(value: bytes) -> str:
    return value.decode("utf-8", errors="replace")


def _quote_vm_string(value: str) -> str:
    text = str(value)
    return '"' + text.replace("\\", "\\\\").replace('"', '\\"') + '"'


def _recv_exact(sock: socket.socket, size: int) -> bytes:
    chunks = bytearray()
    while len(chunks) < size:
        chunk = sock.recv(size - len(chunks))
        if not chunk:
            break
        chunks.extend(chunk)
    return bytes(chunks)


def _recv_sized_field(sock: socket.socket, size: int) -> str:
    data = _recv_exact(sock, size)
    if len(data) != size:
        raise OSError(f"short IPC read: expected {size} bytes, received {len(data)}")
    return _decode_ipc_text(data)


def _parse_note_record(serialized: str) -> dict[str, Any]:
    note_id, title, content_b64 = serialized.split(FIELD_SEPARATOR, 2)
    try:
        content = base64.b64decode(content_b64, validate=True)
    except (ValueError, binascii.Error) as exc:
        raise ValueError("invalid base64 note content") from exc
    return {"note_id": note_id, "title": title, "content": content, "content_b64": content_b64}


def _parse_note_list(serialized: str) -> list[dict[str, Any]]:
    notes: list[dict[str, Any]] = []
    if not serialized:
        return notes
    for record in serialized.split(RECORD_SEPARATOR):
        if not record:
            continue
        parts = record.split(FIELD_SEPARATOR)
        if len(parts) != 4:
            continue
        note_id, title, created_at, content_length = parts
        try:
            notes.append(
                {
                    "note_id": note_id,
                    "title": title,
                    "created_at": int(created_at),
                    "content_length": int(content_length),
                }
            )
        except ValueError:
            continue
    return notes


def ipc_request(payload: dict[str, Any]) -> dict[str, Any]:
    try:
        with socket.socket(socket.AF_UNIX, socket.SOCK_STREAM) as client:
            client.connect(SOCKET_PATH)
            action_name = str(payload.get("action", "")).strip()
            action = ACTION_CODES.get(action_name)
            if action is None:
                return {"ok": False, "error": f"Unknown IPC action: {action_name}"}
            user = _encode_ipc_text(payload.get("user"))
            label = _encode_ipc_text(payload.get("label"))
            public_id = payload.get("process_id")
            process_id = _encode_ipc_text(recovery.aliases.get(public_id, public_id))
            command = _encode_ipc_text(payload.get("command"))
            input_text = _encode_ipc_text(payload.get("input"))
            body = _encode_ipc_text(payload.get("payload"))
            timeout_seconds = int(payload.get("timeout_seconds", 0) or 0)
            header = REQUEST_HEADER.pack(action, timeout_seconds)
            client.sendall(header)
            for chunk in (user, label, process_id, command, input_text, body):
                client.sendall(FIELD_LENGTH.pack(len(chunk)))
                if chunk:
                    client.sendall(chunk)

            response_header = _recv_exact(client, RESPONSE_HEADER.size)
            if len(response_header) != RESPONSE_HEADER.size:
                return {"ok": False, "error": "The supervisor returned a truncated response header."}
            (ok, alive, response_timeout, pid, output_len) = RESPONSE_HEADER.unpack(response_header)
            fixed_fields = _recv_exact(client, 24 + 160 + 32 + 96 + 160)
            if len(fixed_fields) != 24 + 160 + 32 + 96 + 160:
                return {"ok": False, "error": "The supervisor returned truncated fixed response fields."}
            offset = 0
            state = _decode_ipc_text(fixed_fields[offset:offset + 24]).split("\x00", 1)[0]
            offset += 24
            error = _decode_ipc_text(fixed_fields[offset:offset + 160]).split("\x00", 1)[0]
            offset += 160
            process_id_text = _decode_ipc_text(fixed_fields[offset:offset + 32]).split("\x00", 1)[0]
            offset += 32
            label_text = _decode_ipc_text(fixed_fields[offset:offset + 96]).split("\x00", 1)[0]
            offset += 96
            detail = _decode_ipc_text(fixed_fields[offset:offset + 160]).split("\x00", 1)[0]
            result = {
                "ok": bool(ok),
                "alive": bool(alive),
                "timeout_seconds": int(response_timeout),
                "pid": int(pid),
                "state": state,
                "error": error,
                "process_id": process_id_text,
                "label": label_text,
                "task": "",
                "job_id": "",
                "detail": detail,
                "output": _recv_sized_field(client, output_len),
                "result": "",
            }
            if not result["ok"] and not result["error"]:
                result["error"] = result["output"] or result["result"] or result["detail"] or "The supervisor returned an unknown error."
            if public_id in recovery.aliases:
                result["process_id"] = public_id
            return result
    except FileNotFoundError:
        return {"ok": False, "error": f"Supervisor socket not found at {SOCKET_PATH}."}
    except ConnectionRefusedError:
        return {"ok": False, "error": "The supervisor refused the connection."}
    except OSError as exc:
        return {"ok": False, "error": f"IPC request failed: {exc}"}

def worker_command(process_id: str, command: str, input_text: str = "", payload_text: str = "") -> dict[str, Any]:
    return ipc_request(
        {
            "action": "run_command",
            "process_id": process_id,
            "command": command,
            "input": input_text,
            "payload": payload_text,
        }
    )


def fetch_process_notes(process_id: str, include_content: bool = False) -> list[dict[str, Any]]:
    result = worker_command(process_id, "list_notes")
    if not result.get("ok"):
        return []
    notes = _parse_note_list(result.get("output", ""))
    if not include_content:
        return notes
    detailed: list[dict[str, Any]] = []
    for note in notes:
        content_result = worker_command(process_id, "read_note", note["note_id"])
        if not content_result.get("ok"):
            continue
        try:
            parsed = _parse_note_record(content_result.get("output", ""))
        except ValueError:
            continue
        note["content_b64"] = parsed["content_b64"]
        detailed.append(note)
    return detailed


def fetch_processes(user_id: int) -> list[dict[str, Any]]:
    rows = get_db().execute(
        "SELECT remote_id, label, last_script_output, created_at FROM processes WHERE user_id = ? ORDER BY created_at DESC",
        (user_id,),
    ).fetchall()
    processes: list[dict[str, Any]] = []
    for row in rows:
        process = dict(row)
        result = ipc_request({"action": "process_status", "process_id": process["remote_id"]})
        if not result.get("ok"):
            continue
        process["state"] = result.get("state", "unknown")
        process["detail"] = result.get("detail", "")
        process["timeout_seconds"] = int(result.get("timeout_seconds", DEFAULT_PROCESS_TIMEOUT_SECONDS))
        process["alive"] = bool(result.get("alive", False))
        process["notes"] = fetch_process_notes(process["remote_id"], include_content=process["state"] == "running") if process["state"] == "running" else []
        processes.append(process)
    return processes

def api_error(message: str, status_code: int):
    return jsonify({"ok": False, "error": message}), status_code


def require_api_user():
    if g.user is None:
        return api_error("Authentication required.", 401)
    return None


def user_owns_process(user_id: int, process_id: str):
    return get_db().execute(
        "SELECT remote_id, label FROM processes WHERE user_id = ? AND remote_id = ?",
        (user_id, process_id),
    ).fetchone()


def login_required_page(view):
    @wraps(view)
    def wrapped(*args, **kwargs):
        if g.user is None:
            return redirect(url_for("login"))
        return view(*args, **kwargs)

    return wrapped


@app.before_request
def load_user() -> None:
    user_id = session.get("user_id")
    g.user = None
    if not user_id:
        return
    row = get_db().execute("SELECT id, username FROM users WHERE id = ?", (user_id,)).fetchone()
    if row is None:
        session.clear()
        return
    g.user = {"id": row["id"], "username": row["username"]}


@app.context_processor
def inject_globals() -> dict[str, Any]:
    return {
        "current_user": g.get("user"),
        "csrf_token": session.get("csrf_token", ""),
        "socket_basename": os.path.basename(SOCKET_PATH),
    }


@app.template_filter("format_ts")
def format_ts_filter(value: int) -> str:
    return format_ts(value)


@app.route("/")
def index():
    return redirect(url_for("dashboard" if g.user else "login"))


@app.get("/assets/bootstrap.min.css")
def bootstrap_css():
    return send_from_directory(app.static_folder, "bootstrap.min.css", mimetype="text/css")


@app.route("/register", methods=["GET", "POST"])
def register():
    if g.user is not None:
        return redirect(url_for("dashboard"))
    error = ""
    if request.method == "POST":
        username = request.form.get("username", "").strip()
        password = request.form.get("password", "")
        if len(username) < 3:
            error = "Username must be at least 3 characters."
        elif len(password) < 8:
            error = "Password must be at least 8 characters."
        else:
            salt_hex, digest_hex = hash_password(password)
            try:
                cursor = get_db().execute(
                    "INSERT INTO users (username, password_salt, password_hash, created_at) VALUES (?, ?, ?, ?)",
                    (username, salt_hex, digest_hex, now_ts()),
                )
                get_db().commit()
            except sqlite3.IntegrityError:
                error = "That username is already taken."
            else:
                login_user(int(cursor.lastrowid))
                return redirect(url_for("dashboard"))
    return render_template("auth.html", page_title="Register", mode="register", error=error)


@app.route("/login", methods=["GET", "POST"])
def login():
    if g.user is not None:
        return redirect(url_for("dashboard"))
    error = ""
    if request.method == "POST":
        username = request.form.get("username", "").strip()
        password = request.form.get("password", "")
        row = get_db().execute(
            "SELECT id, password_salt, password_hash FROM users WHERE username = ?",
            (username,),
        ).fetchone()
        if row is None or not verify_password(password, row["password_salt"], row["password_hash"]):
            error = "Invalid username or password."
        else:
            login_user(int(row["id"]))
            return redirect(url_for("dashboard"))
    return render_template("auth.html", page_title="Login", mode="login", error=error)


@app.post("/logout")
def logout():
    if g.user is None:
        return redirect(url_for("login"))
    if not csrf_valid():
        return render_template("error.html", page_title="Forbidden", code=403, message="Invalid CSRF token."), 403
    logout_user()
    return redirect(url_for("login"))


@app.get("/dashboard")
@login_required_page
def dashboard():
    processes = fetch_processes(g.user["id"])
    return render_template(
        "dashboard.html",
        page_title="Process Loom",
        user=g.user,
        processes=processes,
        max_payload_chars=MAX_PAYLOAD_CHARS,
        default_process_timeout_seconds=DEFAULT_PROCESS_TIMEOUT_SECONDS,
    )


@app.post("/api/processes")
@recovery.serialized
def create_process():
    auth_error = require_api_user()
    if auth_error is not None:
        return auth_error
    if not csrf_valid():
        return api_error("Invalid CSRF token.", 403)
    payload = request.get_json(silent=True) or {}
    label = str(payload.get("label", "")).strip() or "Untitled worker"
    try:
        timeout_seconds = parse_timeout_value(payload.get("timeout_seconds", DEFAULT_PROCESS_TIMEOUT_SECONDS), DEFAULT_PROCESS_TIMEOUT_SECONDS)
    except ValueError as exc:
        return api_error(str(exc), 400)
    if len(label) > 80:
        return api_error("Process labels must stay under 80 characters.", 400)
    result = ipc_request({"action": "create_process", "user": g.user["username"], "label": label, "timeout_seconds": str(timeout_seconds)})
    if not result.get("ok"):
        return jsonify(result), 502
    try:
        get_db().execute(
            "INSERT INTO processes (user_id, remote_id, label, created_at) VALUES (?, ?, ?, ?)",
            (g.user["id"], result["process_id"], result["label"], now_ts()),
        )
        recovery.save(get_db(), result["process_id"], worker_command, _parse_note_record, timeout_seconds)
        get_db().commit()
    except sqlite3.IntegrityError:
        return api_error("The supervisor returned a duplicate process ID. Restart the supervisor after rebuilding it.", 409)
    return jsonify(result)


@app.post("/api/processes/<process_id>/delete")
@recovery.serialized
def delete_process(process_id: str):
    auth_error = require_api_user()
    if auth_error is not None:
        return auth_error
    if not csrf_valid():
        return api_error("Invalid CSRF token.", 403)
    owned = get_db().execute(
        "SELECT 1 FROM processes WHERE user_id = ? AND remote_id = ?",
        (g.user["id"], process_id),
    ).fetchone()
    if owned is None:
        return api_error("Process not found.", 404)
    result = ipc_request({"action": "delete_process", "process_id": process_id})
    if not result.get("ok"):
        return jsonify(result), 502
    get_db().execute("DELETE FROM processes WHERE user_id = ? AND remote_id = ?", (g.user["id"], process_id))
    get_db().execute("DELETE FROM checkpoints WHERE public_id=?", (process_id,))
    recovery.aliases.pop(process_id, None)
    get_db().commit()
    return jsonify(result)


@app.post("/api/processes/<process_id>/script")
@recovery.serialized
def execute_script(process_id: str):
    auth_error = require_api_user()
    if auth_error is not None:
        return auth_error
    if not csrf_valid():
        return api_error("Invalid CSRF token.", 403)
    payload = request.get_json(silent=True) or {}
    script_bytes, script_error = _decode_script_base64(payload.get("script"))
    if script_error is not None or script_bytes is None:
        return api_error(script_error or "Script text is required.", 400)
    owned = user_owns_process(g.user["id"], process_id)
    if owned is None:
        return api_error("Process not found.", 404)
    result = worker_command(process_id, "run_script", "", script_bytes)
    if result.get("ok"):
        recovery.save(get_db(), process_id, worker_command, _parse_note_record)
    get_db().execute(
        "UPDATE processes SET last_script_output = ? WHERE user_id = ? AND remote_id = ?",
        (result.get("output", "") if result.get("ok") else result.get("error", ""), g.user["id"], process_id),
    )
    get_db().commit()
    return (jsonify(result), 200) if result.get("ok") else (jsonify(result), 502)


@app.post("/api/processes/<process_id>/copy-note")
@recovery.serialized
def copy_note(process_id: str):
    auth_error = require_api_user()
    if auth_error is not None:
        return auth_error
    if not csrf_valid():
        return api_error("Invalid CSRF token.", 403)
    payload = request.get_json(silent=True) or {}
    source_process_id = str(payload.get("source_process_id", "")).strip()
    note_id = str(payload.get("note_id", "")).strip()
    if not source_process_id or not note_id:
        return api_error("Source process and note ID are required.", 400)
    if user_owns_process(g.user["id"], process_id) is None:
        return api_error("Target process not found.", 404)
    if user_owns_process(g.user["id"], source_process_id) is None:
        return api_error("Source process not found.", 404)
    source_note = worker_command(source_process_id, "read_note", note_id)
    if not source_note.get("ok"):
        return jsonify(source_note), 502
    try:
        parsed_note = _parse_note_record(source_note.get("output", ""))
    except ValueError:
        return api_error("The source worker returned an invalid note record.", 502)
    result = worker_command(process_id, "create_note", parsed_note["title"], parsed_note["content"])
    if not result.get("ok"):
        return jsonify(result), 502
    recovery.save(get_db(), process_id, worker_command, _parse_note_record)
    get_db().execute(
        "UPDATE processes SET last_script_output = ? WHERE user_id = ? AND remote_id = ?",
        (f"copied {note_id} from {source_process_id}", g.user["id"], process_id),
    )
    get_db().commit()
    return jsonify(result)

@app.errorhandler(404)
def not_found(_error):
    return render_template("error.html", page_title="Not Found", code=404, message="The page does not exist."), 404


@app.errorhandler(413)
def too_large(_error):
    return render_template("error.html", page_title="Payload Too Large", code=413, message="The submitted payload exceeded the configured limit."), 413


def main() -> None:
    init_db()
    with db_connect() as db:
        recovery.restore(db, ipc_request, worker_command, _parse_note_record)
    print(f"webapp listening on http://{APP_HOST}:{APP_PORT}")
    app.run("0.0.0.0", port=APP_PORT, threaded=True, debug=False)


if __name__ == "__main__":
    main()
