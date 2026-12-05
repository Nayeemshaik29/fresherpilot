#!/usr/bin/env bash
# Creates (or re-keys) the app's own database role with a random password kept in the macOS Keychain, and hands it the
# app's tables in schema public. Neither password is printed. Only a SCRAM-SHA-256 verifier (computed here) is
# sent, so the plain password never reaches the server or its logs. Used for Supabase, where the main
# "postgres" role's password can only be changed in the dashboard.
#   infra/deploy/set-db-password.sh <host> <port> <login user> <app role>
# Afterwards: DB_USERNAME=<app role>.<project ref> on Supabase's pooler; the password is left on the clipboard.
set -euo pipefail
HOST=${1:?host}; PORT=${2:?port}; LOGIN=${3:?login user}; ROLE=${4:?role}
OLD=$(osascript -e 'text returned of (display dialog "CURRENT database password (stays on this Mac)" default answer "" with hidden answer)')
# The new password lives in the macOS Keychain (item "noscambro-db"): made once, reused on re-runs.
NEW=$(security find-generic-password -s noscambro-db -a "$ROLE" -w 2>/dev/null || true)
if [ -z "$NEW" ]; then
  NEW=$(openssl rand -hex 24)
  security add-generic-password -s noscambro-db -a "$ROLE" -l "NoScamBro database ($ROLE)" -w "$NEW"
  echo "new password saved in Keychain as noscambro-db"
fi
VERIFIER=$(NEW="$NEW" python3 -c '
import base64, hashlib, hmac, os
pw = os.environ["NEW"].encode(); salt = os.urandom(16); it = 4096
salted = hashlib.pbkdf2_hmac("sha256", pw, salt, it)
ck = hmac.new(salted, b"Client Key", hashlib.sha256).digest()
sk = hmac.new(salted, b"Server Key", hashlib.sha256).digest()
b = lambda x: base64.b64encode(x).decode()
print(f"SCRAM-SHA-256${it}:{b(salt)}${b(hashlib.sha256(ck).digest())}:{b(sk)}")')
conn="host=$HOST port=$PORT dbname=postgres user=$LOGIN sslmode=require"
docker run --rm -i -e PGPASSWORD="$OLD" postgres:17-alpine psql "$conn" -v ON_ERROR_STOP=1 -v v="$VERIFIER" -v role="$ROLE" -q <<'SQL'
SELECT format('CREATE ROLE %I LOGIN', :'role') WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'role') \gexec
ALTER ROLE :"role" WITH LOGIN PASSWORD :'v';
GRANT :"role" TO CURRENT_USER;
GRANT USAGE, CREATE ON SCHEMA public TO :"role";
-- Hand over the app's own objects in public (not ones that belong to an extension such as pgvector).
SELECT format('ALTER %s public.%I OWNER TO %I',
         CASE c.relkind WHEN 'r' THEN 'TABLE' WHEN 'p' THEN 'TABLE' WHEN 'S' THEN 'SEQUENCE' WHEN 'v' THEN 'VIEW' WHEN 'm' THEN 'MATERIALIZED VIEW' END,
         c.relname, :'role')
  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE n.nspname = 'public' AND c.relkind IN ('r','p','v','m')
   AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = c.oid AND d.deptype = 'e') \gexec
SELECT format('ALTER FUNCTION %s OWNER TO %I', p.oid::regprocedure, :'role')
  FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
 WHERE n.nspname = 'public'
   AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = p.oid AND d.deptype = 'e') \gexec
SQL
echo "role ready"
# Supabase's pooler names users "<role>.<project ref>"; a plain server just uses the role name.
APP_LOGIN=$ROLE; case $LOGIN in *.*) APP_LOGIN="$ROLE.${LOGIN#*.}";; esac
echo "log in as: $APP_LOGIN"
for _ in 1 2 3 4 5 6; do # the pooler may need a moment to see the new password
  if docker run --rm -e PGPASSWORD="$NEW" postgres:17-alpine psql "host=$HOST port=$PORT dbname=postgres user=$APP_LOGIN sslmode=require" -tAc "select 'new password works'" 2>/dev/null; then
    printf %s "$NEW" | pbcopy && echo "new password copied to the clipboard"; exit 0
  fi
  sleep 20
done
echo "new password not accepted yet"; exit 1
