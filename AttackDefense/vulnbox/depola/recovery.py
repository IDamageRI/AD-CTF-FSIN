"""Persist user notes, never execute a saved user script at boot."""
import base64
import json
import re
from threading import RLock
from functools import wraps
import time

lock = RLock()
aliases = {}


def serialized(view):
    @wraps(view)
    def call(*args, **kwargs):
        with lock:
            return view(*args, **kwargs)
    return call


def install(db):
    db.execute("""CREATE TABLE IF NOT EXISTS checkpoints (
        public_id TEXT PRIMARY KEY, ttl INTEGER NOT NULL,
        expires INTEGER NOT NULL, notes TEXT NOT NULL, high_id INTEGER NOT NULL
    )""")


def save(db, public, command, parse_record, ttl=None):
    if ttl is None:
        row = db.execute("SELECT ttl,high_id FROM checkpoints WHERE public_id=?", (public,)).fetchone()
        ttl, high = row if row else (900, 0)
    else:
        high = 0
    response = command(public, "list_notes")
    if not response.get("ok"):
        raise RuntimeError("Cannot list notes")
    notes = []
    for line in response["output"].split("\x1e"):
        if not line:
            continue
        key, title, created, size = line.split("\x1f")
        if not re.fullmatch(r"note-[0-9]+", key):
            raise ValueError("Invalid note id")
        entry = command(public, "read_note", key)
        if not entry.get("ok"):
            raise RuntimeError("Cannot read note")
        note = parse_record(entry["output"])
        if note["note_id"] != key or len(note["content"]) != int(size):
            raise ValueError("Incomplete note")
        number = int(key[5:])
        high = max(number, high)
        notes.append((number, note["title"], note["content_b64"]))
    db.execute("INSERT OR REPLACE INTO checkpoints VALUES(?,?,?,?,?)",
               (public, ttl, int(time.time()) + ttl, json.dumps(notes), high))


def restore(db, ipc, command, parse_record):
    restored = failed = 0
    aliases.clear()
    rows = db.execute("""SELECT c.*,u.username,p.label FROM checkpoints c
        JOIN processes p ON p.remote_id=c.public_id JOIN users u ON u.id=p.user_id
        WHERE c.expires>? ORDER BY p.id""", (int(time.time()),)).fetchall()
    for row in rows:
        native = None
        try:
            current = ipc(dict(action="create_process", user=row["username"], label=row["label"],
                               timeout_seconds=row["ttl"]))
            if not current.get("ok"):
                raise RuntimeError("Worker unavailable")
            native = current["process_id"]
            notes = {n:(title, body) for n,title,body in json.loads(row["notes"])}
            for number in range(1, row["high_id"]+1):
                key = f"note-{number:04d}"
                title, body = notes.get(number, ("gap", "LQ=="))
                value = base64.b64decode(body, validate=True)
                entry = command(native, "create_note", title, value)
                if not entry.get("ok"):
                    raise RuntimeError("Cannot restore note")
                note = parse_record(entry["output"])
                if (note["note_id"],note["title"],note["content"]) != (key,title,value):
                    raise ValueError("Restored note differs")
                if number not in notes:
                    # Only a generated numeric ID enters this fixed statement.
                    deleted = command(native, "run_script", "", f'delete id="{key}"'.encode())
                    if not deleted.get("ok"):
                        raise RuntimeError("Cannot preserve deleted note ID")
            aliases[row["public_id"]] = native
            restored += 1
        except (RuntimeError, ValueError, KeyError, TypeError):
            if native:
                ipc(dict(action="delete_process", process_id=native))
            failed += 1
    print(f"Depola restore: {restored} ready, {failed} failed", flush=True)
