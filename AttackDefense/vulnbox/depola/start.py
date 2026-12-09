"""Keep HTTP and the native supervisor in one failure domain."""
import os
from pathlib import Path
import signal
import subprocess
import sys
import time

base = Path(__file__).resolve().parent
sock = Path(os.getenv("SOCKET", str(base / "run/depola.sock")))
children = []


def stop(*_):
    raise SystemExit(0)


def main():
    os.umask(0o077)
    sock.parent.mkdir(parents=True, exist_ok=True)
    if sock.is_socket():
        sock.unlink()
    signal.signal(signal.SIGTERM, stop)
    try:
        children.append(subprocess.Popen([str(base / "depola"), str(sock)]))
        for _ in range(150):
            if children[0].poll() is not None:
                raise RuntimeError("Native supervisor stopped")
            if sock.is_socket():
                break
            time.sleep(.1)
        else:
            raise TimeoutError("Native supervisor not ready")
        children.append(subprocess.Popen([sys.executable, "-u", str(base / "app.py")]))
        while all(child.poll() is None for child in children):
            time.sleep(.3)
        raise RuntimeError("Depola subprocess stopped")
    finally:
        for child in reversed(children):
            if child.poll() is None:
                child.terminate()
                try:
                    child.wait(timeout=3)
                except subprocess.TimeoutExpired:
                    child.kill()
                    child.wait()


if __name__ == "__main__":
    main()
