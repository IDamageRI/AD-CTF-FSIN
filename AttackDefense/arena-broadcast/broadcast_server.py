"""Read-only spectator for ForcAD. Run from the extracted arena folder."""
import argparse
import hashlib
import json
import os
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit
from urllib.request import build_opener, HTTPRedirectHandler, ProxyHandler

STATUS = {-1: 'OFFLINE', 101: 'UP', 102: 'CORRUPT', 103: 'MUMBLE', 104: 'DOWN', 110: 'CHECK FAILED'}
EMPTY = dict(online=False, round=None, match=None, teams=[], events=[], firstBloods=None)
CAPTURES = """sf.flag_id, sf.attacker_id, f.team_id, s.name, sf.submit_time
    FROM StolenFlags sf JOIN Flags f ON f.id=sf.flag_id JOIN Tasks s ON s.id=f.task_id"""
LOCK = threading.Lock()
cache, last_ok = EMPTY, 0.0


def event(row):
    record, attacker, victim, service, stamp = row
    eid = hashlib.sha256(f'{record}:{attacker}:{stamp.timestamp()}'.encode()).hexdigest()[:32]
    return {'id': eid, 'from': str(attacker), 'to': str(victim), 'service': service, 'at': stamp.isoformat()}


def database(dsn):
    import psycopg
    opts = '-c default_transaction_read_only=on -c statement_timeout=5000 -c lock_timeout=1500'
    with psycopg.connect(dsn, connect_timeout=3, options=opts) as db:
        db.execute('SET TRANSACTION ISOLATION LEVEL REPEATABLE READ, READ ONLY')
        current, start = db.execute('SELECT real_round,start_time FROM GameConfig WHERE id=1').fetchone()
        teams = {}
        for tid, name, sid, service, status in db.execute("""SELECT t.id,t.name,s.id,s.name,v.status
            FROM Teams t LEFT JOIN Tasks s ON s.active
            LEFT JOIN TeamTasks v ON v.team_id=t.id AND v.task_id=s.id
            WHERE t.active ORDER BY t.id,s.id"""):
            team = teams.setdefault(tid, dict(id=str(tid), name=name, services=[]))
            if sid is not None:
                team['services'].append(dict(name=service, status=STATUS.get(status, 'UNKNOWN')))
        recent = db.execute('SELECT ' + CAPTURES +
            ' ORDER BY sf.submit_time DESC, sf.flag_id DESC, sf.attacker_id DESC LIMIT 100').fetchall()
        awards = db.execute('SELECT DISTINCT ON (f.task_id) ' + CAPTURES +
            ' ORDER BY f.task_id, sf.submit_time, sf.flag_id, sf.attacker_id').fetchall()
        return dict(online=True, round=current, match=start.isoformat() if start else None,
                    teams=list(teams.values()), events=list(map(event, recent)), firstBloods=list(map(event, awards)))


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


http = build_opener(ProxyHandler({}), NoRedirect())


def spectator(origin):
    with http.open(origin + '/api/state', timeout=3) as response:
        raw = response.read(2_000_001)
    if len(raw) > 2_000_000:
        raise ValueError('oversize')
    src = json.loads(raw)
    teams = [dict(id=str(t['id']), name=str(t['name']), services=[dict(name=str(s['name']),
             status=s['status'] if s['status'] in STATUS.values() else 'UNKNOWN') for s in t['services']])
             for t in src['teams']]
    events = [{k: str(e[k]) for k in ('id', 'from', 'to', 'service', 'at')} for e in src['events'][:100]]
    return dict(online=src['online'] is True, round=src.get('round'), match=None,
                teams=teams, events=events, firstBloods=None)


def poll(read_source, stop):
    global cache, last_ok
    last_error = None
    while not stop.is_set():
        try:
            snapshot = read_source()
        except Exception as exc:
            with LOCK:
                cache = dict(cache, online=False)
            error = type(exc).__name__
            if error != last_error:
                print('Source unavailable: ' + error, file=sys.stderr, flush=True)
            last_error = error
        else:
            with LOCK:
                cache, last_ok = snapshot, time.monotonic()
            last_error = None
        stop.wait(3)


class Handler(BaseHTTPRequestHandler):
    timeout = 8

    def do_GET(self):
        path = self.path.partition('?')[0]
        if path in ('/', '/broadcast.html'):
            body, media = self.server.page, 'text/html'
        elif path == '/api/state':
            with LOCK:
                snap = cache if time.monotonic() - last_ok < 22 else dict(cache, online=False)
            body, media = json.dumps(snap, ensure_ascii=False).encode(), 'application/json'
        else:
            self.send_error(404)
            return
        self.send_response(200)
        for key, value in [('Content-Type', media + '; charset=utf-8'), ('Content-Length', str(len(body))),
                           ('Cache-Control', 'no-store'), ('X-Content-Type-Options', 'nosniff')]:
            self.send_header(key, value)
        self.end_headers()
        if self.command != 'HEAD':
            self.wfile.write(body)

    do_HEAD = do_GET

    def log_request(self, code='-', size='-'):
        pass


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--bind', default='127.0.0.1')
    parser.add_argument('--port', type=int, default=31337)
    group = parser.add_mutually_exclusive_group()
    group.add_argument('--spectator', help='Existing spectator adapter exposing /api/state')
    group.add_argument('--scoreboard', default='http://127.0.0.1:8088', help='ForcAD scoreboard origin')
    args = parser.parse_args()
    uri = urlsplit(args.spectator or args.scoreboard)
    if uri.scheme not in ('http','https') or not uri.hostname or uri.username or uri.password or uri.path not in ('','/') or uri.query or uri.fragment:
        parser.error('Source expects an HTTP(S) origin')
    if not 1 <= args.port <= 65535:
        parser.error('--port must be 1..65535')
    dsn = os.getenv('FORCAD_DSN')
    if dsn:
        try:
            import psycopg
        except ImportError:
            parser.error('Database mode requires psycopg 3. See README.md.')
    page = Path(__file__).with_name('broadcast.html').read_bytes()
    stop = threading.Event()
    with ThreadingHTTPServer((args.bind, args.port), Handler) as server:
        server.page = page
        if dsn:
            read_source = lambda: database(dsn)
        elif args.spectator:
            read_source = lambda: spectator(args.spectator.rstrip('/'))
        else:
            from scoreboard_source import ArenaState, EventStream
            board = ArenaState()
            stream = EventStream(args.scoreboard.rstrip('/'), board)
            threading.Thread(target=stream.run, args=(stop,), daemon=True).start()
            read_source = lambda: json.loads(board.encoded())
        threading.Thread(target=poll, args=(read_source, stop), daemon=True).start()
        print(f'Arena: http://{args.bind}:{args.port}/', flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
        finally:
            stop.set()
