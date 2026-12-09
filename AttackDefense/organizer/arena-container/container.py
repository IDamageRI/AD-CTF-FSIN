import os
import sys

from psycopg.conninfo import make_conninfo

os.environ["FORCAD_DSN"] = make_conninfo(host=os.environ["POSTGRES_HOST"], port=os.environ["POSTGRES_PORT"],
    dbname=os.environ["POSTGRES_DB"], user=os.environ["POSTGRES_USER"], password=os.environ["POSTGRES_PASSWORD"])
os.execv(sys.executable,[sys.executable,"-u","broadcast_server.py","--bind","0.0.0.0","--port","31337"])
