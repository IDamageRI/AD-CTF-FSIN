"""Prepare independent classroom matches, run their judging stack and issue team envelopes."""
import argparse
from datetime import datetime, timedelta, timezone
import json
import os
from pathlib import Path
import re
import secrets
import shutil
import subprocess
import sys
import tempfile
import zipfile

import yaml

ROOT = Path(__file__).resolve().parents[1]
ADMIN = "150.150.1.100"
MSK = timezone(timedelta(hours=3))
TASKS = ("depola", "powershist", "harborflow", "rfs")
COMPOSE = ["docker", "compose", "-f", "docker-compose-base.yml", "-f", "docker-compose-fast.yml"]


def match_path(name):
    if not re.fullmatch(r"[a-z][a-z0-9-]{0,30}", name):
        raise ValueError("Match name: 1–31 lowercase Latin letters, digits or hyphens; start with a letter.")
    if name.split(".")[0] in {"con","nul","aux","prn",*(f"com{i}" for i in range(1,10)),*(f"lpt{i}" for i in range(1,10))}:
        raise ValueError("Choose a directory name supported on Windows.")
    return ROOT / "matches" / name


def put_json(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


def pack_vm(archive, settings, logins):
    with zipfile.ZipFile(archive, "x", compression=zipfile.ZIP_DEFLATED) as out:
        template = ROOT / "vulnbox"
        for path in sorted(template.rglob("*")):
            if path.is_file() and "__pycache__" not in path.parts:
                out.write(path, path.relative_to(template).as_posix())
        out.writestr(".env", settings)
        out.writestr("config/players.json", json.dumps({"players":logins}))


def prepare(args):
    dest = match_path(args.match)
    if dest.exists():
        raise ValueError("Match already exists; use start to resume or choose a new match name.")
    sizes = args.players * args.teams if len(args.players)==1 else args.players
    if len(sizes)!=args.teams or any(n not in (3,4,5) for n in sizes):
        raise ValueError("Specify 3–5 players for all teams or one number per team.")
    now = datetime.now(MSK).replace(tzinfo=None)
    start = datetime.strptime(args.start,"%Y-%m-%d %H:%M") if args.start else (now+timedelta(minutes=30)).replace(second=0,microsecond=0)
    if start <= now:
        raise ValueError("Start time must be in the future, Moscow time.")
    dest.parent.mkdir(exist_ok=True)
    # Rename a fully built directory. Interrupted preparations cannot replace an existing match.
    with tempfile.TemporaryDirectory(dir=dest.parent,prefix=".prepare-") as tmp:
        match = Path(tmp)/"match"
        game = match/"ForcAD"
        shutil.copytree(ROOT/"ForcAD",game)
        arena = game/"arena-broadcast"
        arena.mkdir()
        for name in ("broadcast.html","broadcast_server.py","scoreboard_source.py"):
            shutil.copy2(ROOT/"arena-broadcast"/name,arena/name)
        for name in ("Dockerfile","container.py"):
            shutil.copy2(ROOT/"organizer"/"arena-container"/name,arena/name)
        vm = match/"vm"
        vm.mkdir()
        teams=[]
        access={}
        for i,size in enumerate(sizes,1):
            name,ip=f"team{i}",f"150.150.1.{100+i}"
            teams.append({"name":name,"ip":ip})
            users=[{"username":f"player{j:02}","password":secrets.token_urlsafe(15)} for j in range(1,size+1)]
            ssh=secrets.token_urlsafe(18)
            settings=(f"COMPOSE_PROJECT_NAME=ad_{args.match}_{name}\nGAME_BIND={ip}\nTEAM_NAME={name}\n"
                      f"SSH_PORT=2222\nCTF_SSH_PASSWORD={ssh}\nSTATUS_ADMIN_TOKEN={secrets.token_urlsafe(24)}\n"
                      f"SCOREBOARD_URL=http://{ADMIN}:8088/\n")
            pack_vm(vm/(name+".zip"),settings,users)
            access[name]={"ip":ip,"ssh":ssh,"players":users}
        config={"admin":{"username":"forcad","password":secrets.token_urlsafe(30)},
                "game":{"mode":"classic","round_time":120,"start_time":start,"timezone":"Europe/Moscow",
                        "default_score":2500.0,"flag_lifetime":5,"game_hardness":10.0,"inflation":True},
                "tasks":[{"name":s,"checker":s+"/checker.py","checker_type":"pfr","checker_timeout":30,
                          "gets":2,"places":1,"puts":1} for s in TASKS],"teams":teams}
        (game/"config.yml").write_text(yaml.safe_dump(config,sort_keys=False),encoding="utf-8")
        (game/".env").write_text(f"COMPOSE_PROJECT_NAME=ad_{args.match}_org\nGAME_SERVER_BIND={ADMIN}\n",encoding="ascii")
        subprocess.run([sys.executable,"-B","control.py","setup"],cwd=game,check=True)
        put_json(match/"team-access.private.json",access)
        bundle=match/"team-packages"
        bundle.mkdir()
        os.rename(match,dest)
    print(f"Prepared {dest}. {len(teams)} teams, {sum(sizes)} players. Start {start:%Y-%m-%d %H:%M} MSK.")


def participant_packs(match, tokens):
    access=json.loads((match/"team-access.private.json").read_text(encoding="utf-8"))
    if set(tokens)!=set(access) or len(set(tokens.values()))!=len(access) or not all(tokens.values()):
        raise ValueError("Live team tokens do not match the roster. No packages issued.")
    parent=match/"team-packages"
    with tempfile.TemporaryDirectory(dir=parent) as tmp:
        out=Path(tmp)/"packs"
        out.mkdir()
        for name,team in access.items():
            ip=team["ip"]
            handout=(f"# {name} · {match.name}\n\n"
                     f"Табло и счёт http://{ADMIN}:8088/  ·  Зрительская карта http://{ADMIN}:31337/\n"
                     f"Ваш командный узел {ip}. Состояние контейнеров http://{ip}:8090/\n"
                     f"Ваш вход в командную ВМ через игровой SSH: ssh -p 2222 ctf@{ip}\n"
                     f"Пароль игрового SSH: {team['ssh']}\n"
                     f"Сдача в ForcAD: PUT http://{ADMIN}:8088/flags, JSON-массив строк, заголовок X-Team-Token.\n"
                     f"Ваш командный токен: {tokens[name]}\n\n"
                     f"Depola http://{ip}:56812/ · Powershist http://{ip}:31338/\n"
                     f"Harborflow http://{ip}:8082/ (API :8080) · RFS TCP {ip}:31337\n\n"
                     "## Учётные записи Depola\n\n"
                     "| Логин | Пароль |\n|---|---|\n"+
                     "\n".join(f"| `{p['username']}` | `{p['password']}` |" for p in team["players"])+
                     "\n\n## Первые действия\n\n"
                     "1. Откройте табло и найдите свою команду и четыре сервиса.\n"
                     "2. Откройте страницу состояния своей ВМ. В игровом SSH команда `sudo vulnctl ps` покажет контейнеры.\n"
                     "3. Для журналов используйте, например, `sudo vulnctl logs harborflow-app`. "
                     "Игровой статус и очки смотрите на табло.\n"
                     "4. На карте нажмите малое здание, чтобы увидеть статус конкретного сервиса.\n")
            with zipfile.ZipFile(out/(name+".zip"),"x",compression=zipfile.ZIP_DEFLATED) as archive:
                archive.writestr("START.md",handout)
        target=parent/("issued-"+datetime.now().strftime("%Y%m%d-%H%M%S")+"-"+secrets.token_hex(2))
        out.rename(target)
    print(f"Private handouts: {target}. Give each team only its own ZIP.")


def verify_team(match, team_number, phase):
    roster = json.loads((match / "team-access.private.json").read_text(encoding="utf-8"))
    team = roster.get(f"team{team_number}")
    if not team:
        raise ValueError("Team absent from this match.")
    command = [*COMPOSE, "exec", "-T", "celery", "python3", "/checkers/verify_service.py", team["ip"], phase]
    game = match / "ForcAD"
    if phase == "once":
        subprocess.run(command, cwd=game, check=True)
        return
    store = match / "diagnostics"
    receipt = store / f"team{team_number}.private.json"
    if phase == "after-reboot" and not receipt.exists():
        raise ValueError("Run before-reboot for this team first.")
    if phase == "before-reboot" and receipt.exists():
        raise ValueError("A reboot check for this team is pending. Finish it with after-reboot.")
    data = receipt.read_text(encoding="utf-8") if phase == "after-reboot" else ""
    result = subprocess.run(command, cwd=game, capture_output=True, text=True, input=data)
    if not result.stdout.strip():
        raise ValueError("No report from the checker worker. Check the match status.")
    report = json.loads(result.stdout)
    required = ("get", "check") if phase == "after-reboot" else ("check", "put", "get")
    results = report["results"]
    if set(results) != set(TASKS) or any(
        action not in required or not re.fullmatch(r"OK|CORRUPTED|MUMBLE|DOWN|CHECK FAILED|EXIT -?[0-9]+|MISSING RECEIPT|TIMEOUT", state)
        for actions in results.values() for action, state in actions.items()
    ):
        raise ValueError("Invalid diagnostics report. Previous records retained.")
    store.mkdir(mode=0o700, exist_ok=True)
    stamp = datetime.now(MSK)
    summary = store / f"team{team_number}-{phase}-{stamp:%Y%m%d-%H%M%S-%f}.json"
    put_json(summary, {"team": team_number, "time": stamp.isoformat(), "phase": phase, "results": results})
    print("Diagnostic summary:", summary)
    for service, actions in results.items():
        for action, state in actions.items():
            print(service, action, state)
    if result.returncode or any(results[s].get(a) != "OK" for s in TASKS for a in required):
        raise ValueError("Diagnostic failed. See the service results above.")
    if phase == "before-reboot":
        with os.fdopen(os.open(receipt, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600), "w", encoding="utf-8") as handle:
            json.dump(report["records"], handle)
        print("Records saved for this team. Run after-reboot when its services return.")
    else:
        receipt.unlink()
        print("All four records written before reboot were read successfully.")


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    subs=parser.add_subparsers(dest="action",required=True)
    for action in ("prepare","start","stop","status","packs","check","verify"):
        sub=subs.add_parser(action)
        sub.add_argument("--match",required=True)
        if action=="verify":
            sub.add_argument("--team",required=True,type=int,choices=range(1,6))
            sub.add_argument("--phase", choices=("once","before-reboot","after-reboot"), default="once")
        if action=="prepare":
            sub.add_argument("--teams",type=int,choices=range(2,6),default=2)
            sub.add_argument("--players",type=int,nargs="+",default=[4],metavar="N")
            sub.add_argument("--start",help="Moscow time, YYYY-MM-DD HH:MM; default in 30 minutes")
    args=parser.parse_args()
    if args.action=="prepare":
        prepare(args)
        return
    match=match_path(args.match)
    game=match/"ForcAD"
    if not (game/"docker-compose-base.yml").is_file(): raise ValueError("Unknown or incomplete match.")
    if args.action=="verify":
        verify_team(match, args.team, args.phase)
        return
    if args.action=="packs":
        result=subprocess.run([*COMPOSE,"exec","-T","ticker","python3","/app/scripts/print_tokens.py"],
                              cwd=game,capture_output=True,text=True)
        if result.returncode:raise ValueError("ForcAD ticker/database unavailable. No packages issued.")
        pairs=re.findall(r"^(team[1-5]):([^\s:]+)$",result.stdout,re.MULTILINE)
        if len(pairs) != len(dict(pairs)):
            raise ValueError("Duplicate team name from the live database. No packages issued.")
        participant_packs(match,dict(pairs))
        return
    command={"start":["up","-d","--build"],"stop":["stop"],"status":["ps"],"check":["config","--quiet"]}[args.action]
    subprocess.run([*COMPOSE,*command],cwd=game,check=True)


if __name__=="__main__":
    try:
        main()
    except (ValueError,OSError,subprocess.CalledProcessError) as exc:
        sys.exit(str(exc))
