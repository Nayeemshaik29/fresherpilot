#!/bin/bash
# Creates .env, prod.env and staging.env with fresh random secrets. Run once on the VM, as the deploy user:
#   sudo -u deploy /opt/fresherpilot/setup-env.sh <api-domain> <staging-api-domain> <website-domain> <your-email>
#   e.g. setup-env.sh api-noscambro.duckdns.org staging-api-noscambro.duckdns.org noscambro.pages.dev you@example.com
# Never overwrites a filled file. Add Google, Gemini, email and Sentry keys later by editing prod.env / staging.env.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
[[ $# -eq 4 ]] || { grep '^#   ' "$0" >&2; exit 2; }
api=$1 staging_api=$2 web=$3 email=$4
for d in "$api" "$staging_api" "$web"; do
  [[ "$d" =~ ^[a-z0-9-]+(\.[a-z0-9-]+)+$ ]] || { echo "not a plain domain name: $d" >&2; exit 2; }
done
for f in .env prod.env staging.env; do
  [[ ! -s $f ]] || { echo "$f is already filled; not touching anything" >&2; exit 1; }
done

password() { openssl rand -hex 24; }
key() { openssl rand -base64 32; }
b64url() { base64 | tr -d '\n=' | tr '/+' '_-'; }
# Web Push (VAPID) pair: the P-256 private key is bytes 8-39 of the DER file, the public key its last 65 bytes.
vapid() {
  local der; der=$(mktemp)
  openssl ecparam -name prime256v1 -genkey -noout -outform DER > "$der"
  echo "VAPID_PUBLIC_KEY=$(tail -c 65 "$der" | b64url)"
  echo "VAPID_PRIVATE_KEY=$(tail -c +8 "$der" | head -c 32 | b64url)"
  rm -f "$der"
}
app_env() { # db password, api domain, website domain
  cat <<CONF
DB_PASSWORD=$1
JWT_SECRET=$(key)
TOKEN_ENCRYPTION_KEY=$(key)
FRONTEND_URL=https://$3
CORS_ALLOWED_ORIGINS=https://$3
GMAIL_REDIRECT_URI=https://$2/api/gmail/oauth/callback
VAPID_SUBJECT=https://$3
$(vapid)
AI_PERSONAL_DATA_ALLOWED=false
GOOGLE_CLIENT_ID=
GOOGLE_CLIENT_SECRET=
GEMINI_API_KEY=
GROQ_API_KEY=
ADZUNA_APP_ID=
ADZUNA_APP_KEY=
JOOBLE_API_KEY=
EMAIL_PROVIDER=brevo
EMAIL_API_KEY=
EMAIL_FROM=
SENTRY_DSN=
RAZORPAY_KEY_ID=
RAZORPAY_KEY_SECRET=
RAZORPAY_WEBHOOK_SECRET=
CONF
}

prod_db=$(password) staging_db=$(password)
app_env "$prod_db" "$api" "$web" > prod.env
app_env "$staging_db" "$staging_api" "staging.$web" > staging.env
cat > .env <<CONF
API_DOMAIN=$api
STAGING_API_DOMAIN=$staging_api
ACME_EMAIL=$email
PROD_TAG=staging
STAGING_TAG=staging
POSTGRES_SUPERUSER_PASSWORD=$(password)
FP_PROD_DB_PASSWORD=$prod_db
FP_STAGING_DB_PASSWORD=$staging_db
CONF
echo "Created .env, prod.env and staging.env. Next: docker compose up -d"
