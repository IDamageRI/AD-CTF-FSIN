FROM python:3.11-slim
WORKDIR /app
RUN pip install --no-cache-dir "psycopg[binary]>=3.1,<4"
COPY broadcast.html broadcast_server.py scoreboard_source.py container.py ./
USER nobody
EXPOSE 31337
CMD ["python", "-u", "container.py"]
