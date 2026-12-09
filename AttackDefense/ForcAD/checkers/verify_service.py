"""Verify ordinary service operations with this diagnostic's own records."""
import argparse
import json
from pathlib import Path
import secrets
import subprocess
import sys

ROOT = Path(__file__).resolve().parent
SERVICES = ("depola", "powershist", "harborflow", "rfs")
STATUS = {101: "OK", 102: "CORRUPTED", 103: "MUMBLE", 104: "DOWN", 110: "CHECK FAILED"}


def verify(host, phase, records):
    results = {}
    for service in SERVICES:
        if phase != "after-reboot":
            records[service] = {"flag": "D" + secrets.token_hex(15).upper() + "=",
                                "receipt": secrets.token_hex(12)}
        record = records[service]
        # A check may itself write a new record. Read the old ID first.
        actions = ("get", "check") if phase == "after-reboot" else ("check", "put", "get")
        results[service] = {}
        for action in actions:
            args = [sys.executable, str(ROOT / service / "checker.py"), action, host]
            if action != "check":
                args.extend([record["receipt"], record["flag"], "1"])
            try:
                proc = subprocess.run(args, capture_output=True, timeout=32)
                state = STATUS.get(proc.returncode, f"EXIT {proc.returncode}")
                if action == "put" and state == "OK":
                    record["receipt"] = proc.stderr.decode().strip()
                    if not record["receipt"]:
                        state = "MISSING RECEIPT"
            except subprocess.TimeoutExpired:
                state = "TIMEOUT"
            results[service][action] = state
            if state != "OK" and phase != "after-reboot":
                break
    return results


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("host")
    parser.add_argument("phase", nargs="?", choices=("once", "before-reboot", "after-reboot"), default="once")
    args = parser.parse_args()
    records = json.load(sys.stdin) if args.phase == "after-reboot" else {}
    results = verify(args.host, args.phase, records)
    if args.phase == "once":
        for service, checks in results.items():
            for action, state in checks.items():
                print(service, action, state)
    else:
        # Only the organizer wrapper consumes this stream. It keeps receipts in the private match folder.
        json.dump({"results": results, "records": records}, sys.stdout)
    sys.exit(int(any(state != "OK" for checks in results.values() for state in checks.values())))
