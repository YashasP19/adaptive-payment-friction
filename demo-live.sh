#!/usr/bin/env bash
# Starts the web app and a public Cloudflare tunnel, then prints a link + QR code for the audience.
# Needs: Java 17, Maven, cloudflared, qrencode   (brew install cloudflared qrencode)
set -e
cd "$(dirname "$0")"
LOG="${TMPDIR:-/tmp}/apf-tunnel.log"
cleanup() { kill $APP $TUN 2>/dev/null || true; }
trap cleanup EXIT

mvn -q install -DskipTests
(cd web && exec mvn -q spring-boot:run) > "${TMPDIR:-/tmp}/apf-app.log" 2>&1 &
APP=$!
until curl -s -o /dev/null localhost:8080/; do sleep 1; done
echo "App running on http://localhost:8080"

cloudflared tunnel --url http://localhost:8080 > "$LOG" 2>&1 &
TUN=$!
URL=""
for i in $(seq 1 40); do
  URL=$(grep -o 'https://[a-z0-9-]*\.trycloudflare\.com' "$LOG" | head -1 || true)
  [ -n "$URL" ] && break; sleep 1
done
[ -z "$URL" ] && { echo "Could not get a tunnel link. See $LOG"; exit 1; }

echo; echo "  PUBLIC LINK:  $URL"; echo
qrencode -t ANSIUTF8 "$URL"
qrencode -o demo-qr.png -s 14 -m 2 "$URL"
echo; echo "QR image saved as demo-qr.png (put it on your slide). Press Ctrl+C to stop."
open demo-qr.png 2>/dev/null || true
wait $TUN
