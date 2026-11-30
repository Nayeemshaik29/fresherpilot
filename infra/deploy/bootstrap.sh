#!/bin/bash
# One-time setup of a fresh Oracle Cloud Always Free VM (Ubuntu 24.04, Ampere A1 ARM or E2 AMD).
# Idempotent: safe to re-run. Run as the default 'ubuntu' user with sudo:
#   curl -fsSLO https://raw.githubusercontent.com/Nayeemshaik29/fresherpilot/main/infra/deploy/bootstrap.sh
#   less bootstrap.sh   # read it first
#   sudo bash bootstrap.sh "ssh-ed25519 AAAA... github-actions-deploy"
# Afterwards: fill the env files in /opt/fresherpilot (see env.example) and run `docker compose up -d` as 'deploy'.
set -euo pipefail

DEPLOY_KEY="${1:?pass the CI deploy public key (ssh-ed25519 ...) as the first argument}"
APP_DIR=/opt/fresherpilot
REPO_RAW=https://raw.githubusercontent.com/Nayeemshaik29/fresherpilot/main/infra/deploy
[[ $EUID -eq 0 ]] || { echo "run with sudo" >&2; exit 1; }

echo "== packages, automatic security updates, fail2ban"
export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get install -yq ca-certificates curl gnupg unattended-upgrades fail2ban iptables-persistent openssl
dpkg-reconfigure -f noninteractive unattended-upgrades
systemctl enable --now fail2ban

echo "== Docker Engine + compose plugin (official repo)"
if ! command -v docker >/dev/null; then
  install -m 0755 -d /etc/apt/keyrings
  curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
    > /etc/apt/sources.list.d/docker.list
  apt-get update -q
  apt-get install -yq docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
fi
cat > /etc/docker/daemon.json <<'JSON'
{ "log-driver": "json-file", "log-opts": { "max-size": "10m", "max-file": "3" }, "live-restore": true }
JSON
systemctl restart docker

echo "== host firewall: Oracle's Ubuntu images REJECT everything but 22 in iptables; open 80/443 (also open them in the VCN security list)"
for port in 80 443; do
  iptables -C INPUT -p tcp --dport "$port" -j ACCEPT 2>/dev/null || iptables -I INPUT 5 -p tcp --dport "$port" -j ACCEPT
done
iptables -C INPUT -p udp --dport 443 -j ACCEPT 2>/dev/null || iptables -I INPUT 5 -p udp --dport 443 -j ACCEPT
netfilter-persistent save

echo "== 2 GB swap (JVMs + Postgres on a small box)"
if ! swapon --show | grep -q /swapfile; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  grep -q /swapfile /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi
sysctl -w vm.swappiness=10 >/dev/null && echo 'vm.swappiness=10' > /etc/sysctl.d/99-swappiness.conf

echo "== SSH: keys only, no root login"
cat > /etc/ssh/sshd_config.d/99-hardening.conf <<'CONF'
PasswordAuthentication no
KbdInteractiveAuthentication no
PermitRootLogin no
X11Forwarding no
MaxAuthTries 3
CONF
systemctl reload ssh

echo "== 'deploy' user (CI logs in as this user; can only run deploy.sh)"
id deploy >/dev/null 2>&1 || useradd --create-home --shell /bin/bash deploy
usermod -aG docker deploy
install -d -m 700 -o deploy -g deploy /home/deploy/.ssh
# Forced command: this key can run deploy.sh and nothing else (see ci-deploy.sh).
echo "command=\"$APP_DIR/ci-deploy.sh\",no-port-forwarding,no-agent-forwarding,no-X11-forwarding,no-pty $DEPLOY_KEY" \
  > /home/deploy/.ssh/authorized_keys
chown deploy:deploy /home/deploy/.ssh/authorized_keys && chmod 600 /home/deploy/.ssh/authorized_keys

echo "== app directory $APP_DIR"
install -d -m 750 -o deploy -g deploy "$APP_DIR" "$APP_DIR/postgres" "$APP_DIR/alloy" "$APP_DIR/backups"
for f in docker-compose.yml Caddyfile deploy.sh ci-deploy.sh backup.sh postgres/init.sh alloy/config.alloy env.example; do
  curl -fsSL "$REPO_RAW/$f" -o "$APP_DIR/$f"
done
chmod +x "$APP_DIR"/*.sh "$APP_DIR/postgres/init.sh"
for f in .env prod.env staging.env monitoring.env; do
  [[ -f "$APP_DIR/$f" ]] || install -m 600 /dev/null "$APP_DIR/$f"
done
[[ -f "$APP_DIR/backup.key" ]] || (umask 077 && openssl rand -base64 48 > "$APP_DIR/backup.key")
chown -R deploy:deploy "$APP_DIR"

echo "== nightly backups at 02:30 IST (21:00 UTC)"
cat > /etc/systemd/system/fresherpilot-backup.service <<UNIT
[Unit]
Description=FresherPilot encrypted database backup
[Service]
Type=oneshot
User=deploy
ExecStart=$APP_DIR/backup.sh
UNIT
cat > /etc/systemd/system/fresherpilot-backup.timer <<'UNIT'
[Unit]
Description=Nightly FresherPilot backup
[Timer]
OnCalendar=*-*-* 21:00:00 UTC
Persistent=true
[Install]
WantedBy=timers.target
UNIT
systemctl daemon-reload
systemctl enable --now fresherpilot-backup.timer

cat <<DONE

Done. Next (as root or via 'sudo -u deploy -i'):
  1. Fill $APP_DIR/.env, prod.env, staging.env (and monitoring.env) from env.example. Generate secrets with
     'openssl rand -base64 32'. Copy backup.key somewhere safe OFF this VM (password manager): without it,
     backups cannot be restored.
  2. Point DNS (A records) for API_DOMAIN and STAGING_API_DOMAIN at this VM's public IP.
  3. Log in to GHCR only if the image is private: echo \$TOKEN | docker login ghcr.io -u <user> --password-stdin
  4. cd $APP_DIR && sudo -u deploy docker compose up -d   (add --profile monitoring for Grafana Alloy)
  5. curl https://\$API_DOMAIN/api/health
DONE
