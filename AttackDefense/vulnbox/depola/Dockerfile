FROM python:3.11-slim
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends gcc && rm -rf /var/lib/apt/lists/*
COPY app.py seed_users.py recovery.py start.py ./
COPY templates ./templates
COPY static ./static
COPY depola ./depola
RUN chmod +x ./depola
RUN pip install --no-cache-dir flask
ENV APP_HOST=0.0.0.0 APP_PORT=56812
ENV PLAYERS_FILE=/config/players.json
ENV SOCKET=/app/run/depola.sock
RUN mkdir -p data run
EXPOSE 56812
# Start the native process supervisor (owns the IPC socket), then the web app.
CMD ["sh", "-c", "umask 077 && python seed_users.py && exec python start.py"]
