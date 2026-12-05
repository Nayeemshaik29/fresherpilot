#!/usr/bin/env bash
# Starts the production server image once against a real database (e.g. Supabase), applies the migrations,
# prints only warnings/errors/migration lines, then exits. The password is typed, never shown or stored.
#   infra/deploy/test-db-start.sh '<jdbc url>' <db user> [image]
set -euo pipefail
URL=${1:?jdbc url}; USER_NAME=${2:?db user}; IMAGE=${3:-ghcr.io/nayeemshaik29/fresherpilot-backend:staging}
if [ -n "${KEYCHAIN_ITEM:-}" ]; then # e.g. noscambro-db, made by set-db-password.sh
  PW=$(security find-generic-password -s "$KEYCHAIN_ITEM" -a "${USER_NAME%%.*}" -w)
elif [ -n "${ASK_GUI:-}" ]; then # macOS pop-up with a hidden field (when no terminal can take the input)
  PW=$(osascript -e 'text returned of (display dialog "Database password (stays on this Mac)" default answer "" with hidden answer)')
else
  read -rsp "Database password: " PW; echo
fi
# 1) Plain psql with the same values: separates a wrong password from a driver/config problem.
HOSTPART=${URL#jdbc:postgresql://}; HOST=${HOSTPART%%:*}; PORT=${HOSTPART#*:}; PORT=${PORT%%/*}
echo "password length: ${#PW}"
docker run --rm -e PGPASSWORD="$PW" postgres:17-alpine psql "host=$HOST port=$PORT dbname=postgres user=$USER_NAME sslmode=require" -tAc "select 'psql ok'" 2>&1 | tail -2
# 2) The server itself.
docker run --rm --memory 512m \
  -e DB_URL="$URL" -e DB_USERNAME="$USER_NAME" -e DB_PASSWORD="$PW" \
  -e JWT_SECRET="$(openssl rand -base64 32)" \
  -e FRONTEND_URL=https://noscambro.pages.dev -e CORS_ALLOWED_ORIGINS=https://noscambro.pages.dev \
  -e APP_SCHEDULING_ENABLED=false \
  -e JAVA_OPTS="-XX:SharedArchiveFile=app.jsa -XX:+UseSerialGC -Dspring.context.exit=onRefresh" \
  "$IMAGE" 2>&1 | python3 -c '
import sys, json
for line in sys.stdin:
    try: j = json.loads(line)
    except ValueError: continue
    m = j.get("message", "")
    if j["log"]["level"] in ("ERROR", "WARN") or any(k in m for k in ("Started", "Migrating", "Successfully applied", "Current version")):
        print(j["log"]["level"], j["log"]["logger"].split(".")[-1] + ":", m[-700:])
' || true
echo "exit: ${PIPESTATUS[0]}"
