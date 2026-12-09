#!/usr/bin/env python3
"""Create depola users from back/config/players.json on vulnbox start."""

from __future__ import annotations

import json
import os
import sqlite3
import sys
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
ROOT = BASE_DIR.parent
PLAYERS_FILE = Path(os.environ.get("PLAYERS_FILE", ROOT / "config" / "players.json"))
DATABASE_PATH = os.environ.get("APP_DATABASE", str(BASE_DIR / "data" / "app.db"))


def hash_password(password: str, salt_hex: str | None = None):
    import hashlib
    import secrets

    salt = bytes.fromhex(salt_hex) if salt_hex else secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, 260_000)
    return salt.hex(), digest.hex()


def main() -> int:
    if not PLAYERS_FILE.exists():
        print(f"seed_users: missing {PLAYERS_FILE}", file=sys.stderr)
        return 1

    data = json.loads(PLAYERS_FILE.read_text(encoding="utf-8"))
    players = data.get("players", [])
    if not players:
        print("seed_users: no players in config", file=sys.stderr)
        return 1

    os.makedirs(os.path.dirname(DATABASE_PATH), exist_ok=True)
    conn = sqlite3.connect(DATABASE_PATH)
    conn.execute(
        """
        CREATE TABLE IF NOT EXISTS users (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            username TEXT NOT NULL UNIQUE,
            password_salt TEXT NOT NULL,
            password_hash TEXT NOT NULL,
            created_at TEXT NOT NULL
        )
        """
    )

    import time

    now = str(int(time.time()))
    created = 0
    for p in players:
        username = p["username"].strip()
        password = p["password"]
        salt_hex, digest_hex = hash_password(password)
        try:
            conn.execute(
                "INSERT INTO users (username, password_salt, password_hash, created_at) VALUES (?, ?, ?, ?)",
                (username, salt_hex, digest_hex, now),
            )
            created += 1
        except sqlite3.IntegrityError:
            conn.execute(
                "UPDATE users SET password_salt = ?, password_hash = ? WHERE username = ?",
                (salt_hex, digest_hex, username),
            )
    conn.commit()
    conn.close()
    print(f"seed_users: ensured {len(players)} accounts ({created} new)", flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
