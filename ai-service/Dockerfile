# PulseRoute AI Service — Sovereign Python ML, OR-Tools, RAG & Agent Microservice
# Build context is repository root (`.`), as configured in docker-compose.yml.
FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PYTHONPATH=/app/ai-service \
    NO_PROXY=localhost,127.0.0.1,::1,postgres,redis,backend,ai-service,host.docker.internal

WORKDIR /app

# Install native runtime libs required by LightGBM (libgomp1) and psycopg
RUN apt-get update && apt-get install -y --no-install-recommends \
    libgomp1 \
    && rm -rf /var/lib/apt/lists/*

COPY ai-service/requirements.txt /app/ai-service/requirements.txt
RUN pip install --no-cache-dir -r /app/ai-service/requirements.txt

COPY data-simulator/ /app/data-simulator/
COPY ai-service/ /app/ai-service/

EXPOSE 8000

CMD ["uvicorn", "main:app", "--app-dir", "ai-service", "--host", "0.0.0.0", "--port", "8000"]
