# Open Party Lab: follows the project's own hosted build (render.yaml).
FROM node:22-bookworm-slim
RUN apt-get update && apt-get install -y --no-install-recommends git ca-certificates && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY . .
RUN npm ci --include=dev \
 && npm run games:clone-all -- --fresh \
 && npm run build:hosted
ENV NODE_ENV=production PORT=3000 OPEN_PARTY_LAB_WEB_ROOT=artifacts/hosted/web
EXPOSE 3000
CMD ["node", "apps/server/dist/main.js"]
