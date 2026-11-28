# Pizza Peers: tiny Express + WebSocket signalling server; the game runs in the TV browser.
FROM node:20-alpine
WORKDIR /app
COPY package.json ./
RUN npm install --omit=dev --no-audit --no-fund express@4 websocket@1
COPY index.js ./
COPY public ./public
ENV PORT=8888
EXPOSE 8888
CMD ["node", "index.js"]
