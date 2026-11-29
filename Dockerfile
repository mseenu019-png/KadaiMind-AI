FROM node:22-alpine AS web-build
WORKDIR /frontend
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM python:3.12-slim
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 \
    DATABASE_URL=sqlite:////data/kadaimind.db COOKIE_SECURE=1 KADAI_LOCAL_AI_URL=""
WORKDIR /app
COPY backend/requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt "psycopg[binary]==3.3.8" \
    && useradd -m -u 10001 kadai \
    && install -d -o kadai -g kadai /data
COPY backend/app ./app
COPY --from=web-build /frontend/dist ./public
USER kadai
EXPOSE 10000
CMD ["sh", "-c", "exec uvicorn app.hosted:app --host 0.0.0.0 --port ${PORT:-10000} --proxy-headers"]
