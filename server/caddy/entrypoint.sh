#!/bin/sh
# Keeps the public *.local-ip.sh wildcard certificate fresh and runs Caddy.
# local-ip.sh re-issues this Let's Encrypt cert regularly; we re-download it every
# 12 hours and hot-reload Caddy when it changes.
set -u
CERT=/certs/server.pem
KEY=/certs/server.key
SRC=https://local-ip.sh

fetch() {
  wget -q -T 20 -O /tmp/server.pem "$SRC/server.pem" &&
  wget -q -T 20 -O /tmp/server.key "$SRC/server.key" &&
  grep -q "BEGIN CERTIFICATE" /tmp/server.pem &&
  grep -q "PRIVATE KEY" /tmp/server.key || return 1
  if ! cmp -s /tmp/server.pem "$CERT"; then
    mv /tmp/server.pem "$CERT"; mv /tmp/server.key "$KEY"
    echo "[cert] installed new certificate"
    return 0
  fi
  return 2
}

mkdir -p /certs
until [ -s "$CERT" ] || fetch; do
  echo "[cert] waiting for certificate download..."; sleep 15
done

caddy run --config /etc/gamenight/Caddyfile --adapter caddyfile &
CADDY=$!
trap 'kill $CADDY; wait $CADDY; exit 0' TERM INT

while kill -0 $CADDY 2>/dev/null; do
  sleep 43200 &
  wait $!
  if fetch; then caddy reload --config /etc/gamenight/Caddyfile --adapter caddyfile; fi
done
wait $CADDY
