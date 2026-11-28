# Tennis Training: phone = racket (gyroscope). Its server always serves the phone over HTTPS
# with a self-signed cert; Caddy terminates the real cert in front and talks to that port.
FROM node:20-alpine
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --omit=dev --no-audit --no-fund
COPY . .
# Patch: HOST_IP is a hostname here (for a trusted cert via Caddy); only put real IPs in the
# internal self-signed cert's IP SANs, otherwise certificate generation crashes.
RUN sed -i "s#ips.filter((ip) => ip !== 'localhost')#ips.filter((ip) => /^[0-9.]+\$/.test(ip))#" server.js \
 && grep -q 'test(ip))' server.js
# Low-power mode for the TV app (user agent contains GameNightTV): no shadows, no MSAA.
RUN sed -i "s#antialias: true, powerPreference: 'high-performance'#antialias: !/GameNightTV/.test(navigator.userAgent), powerPreference: 'high-performance'#; s#renderer.shadowMap.enabled = true;#renderer.shadowMap.enabled = !/GameNightTV/.test(navigator.userAgent);#" public/js/world.js \
 && sed -i "s#antialias: true, alpha: true#antialias: !/GameNightTV/.test(navigator.userAgent), alpha: true#" public/js/racketPreview.js \
 && [ "$(grep -c GameNightTV public/js/world.js)" = 2 ] && grep -q GameNightTV public/js/racketPreview.js
RUN chown -R node:node /app
USER node
# HTTPS_PORT matches the public Caddy port so the QR code / join link is correct.
ENV PORT=8080 HTTPS_PORT=8111
EXPOSE 8080 8111
CMD ["node", "server.js"]
