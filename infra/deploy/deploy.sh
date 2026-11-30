#!/bin/bash
# Deploy one environment to a given image tag, verify health through Caddy's network, roll back on failure.
#   ./deploy.sh staging sha-1a2b3c4
#   ./deploy.sh prod    sha-1a2b3c4
set -euo pipefail
cd "$(dirname "$0")"

env="${1:?usage: deploy.sh staging|prod <tag>}"
tag="${2:?usage: deploy.sh staging|prod <tag>}"
case "$env" in
  prod) service=backend-prod; var=PROD_TAG ;;
  staging) service=backend-staging; var=STAGING_TAG ;;
  *) echo "unknown environment: $env" >&2; exit 2 ;;
esac
[[ "$tag" =~ ^[A-Za-z0-9._-]{1,64}$ ]] || { echo "bad tag: $tag" >&2; exit 2; }

previous=$(grep -E "^${var}=" .env | cut -d= -f2- || true)
set_tag() { sed -i.bak -E "s/^${var}=.*/${var}=$1/" .env && rm -f .env.bak; }

healthy() {
  for _ in $(seq 1 60); do
    if docker compose exec -T caddy wget -qO- "http://${service}:8080/api/health" 2>/dev/null | grep -q '"status":"UP"'; then
      return 0
    fi
    sleep 3
  done
  return 1
}

echo "Deploying $service: ${previous:-none} -> $tag"
set_tag "$tag"
pull() { [[ "${DEPLOY_SKIP_PULL:-}" == "1" ]] || docker compose pull "$service"; }   # skip only for local testing

if pull && docker compose up -d --no-deps "$service" && healthy; then
  echo "$service healthy on $tag"
  docker image prune -f >/dev/null
  exit 0
fi

echo "$service failed health checks on $tag; recent logs:" >&2
docker compose logs --tail 80 "$service" >&2 || true
if [[ -n "$previous" && "$previous" != "$tag" ]]; then
  echo "Rolling back to $previous" >&2
  set_tag "$previous"
  docker compose up -d --no-deps "$service"
  healthy && echo "Rolled back to $previous" >&2
fi
exit 1
