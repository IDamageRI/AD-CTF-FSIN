FROM python:3.11-slim-bookworm
WORKDIR /app
# Native Odin "script store" service (RFS1 protocol on :31337).
COPY rfs ./rfs
COPY start.py framing.py ./
RUN chmod +x ./rfs
ENV RFS_DATA_DIR=/app/data
EXPOSE 31339
CMD ["python", "-u", "start.py"]
