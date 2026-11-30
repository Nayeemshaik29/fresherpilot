#!/bin/bash
# Nightly encrypted database backups (systemd timer, see bootstrap.sh).
# 1. pg_dump each database (custom format) inside the postgres container
# 2. encrypt with AES-256 (openssl, key in /opt/fresherpilot/backup.key, chmod 600) — dumps contain personal data
# 3. keep 7 days locally; optionally copy off the VM to Oracle Object Storage (Always Free 20 GB) via rclone
set -euo pipefail
cd "$(dirname "$0")"

stamp=$(date -u +%Y%m%dT%H%M%SZ)
mkdir -p backups
for db in fresherpilot_prod fresherpilot_staging; do
  out="backups/${db}-${stamp}.dump.enc"
  docker compose exec -T postgres pg_dump -U postgres -Fc "$db" \
    | openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt -pass file:backup.key -out "$out"
  echo "backup written: $out ($(du -h "$out" | cut -f1))"
done

find backups -name '*.dump.enc' -mtime +7 -delete

# Off-VM copy (recommended: the VM itself is the thing we're protecting against losing).
if [[ -f rclone.conf ]]; then
  docker run --rm -v "$PWD/backups:/backups:ro" -v "$PWD/rclone.conf:/config/rclone/rclone.conf:ro" \
    rclone/rclone:1.72 copy /backups oci:fresherpilot-backups --include "*-${stamp}.dump.enc"
  echo "copied to object storage"
fi

# Restore (see docs/runbook.md):
#   openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass file:backup.key -in X.dump.enc \
#     | docker compose exec -T postgres pg_restore -U postgres -d <db> --clean --if-exists
