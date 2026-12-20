#!/usr/bin/env bash
#
# Runs ON the target box (test or prod). Idempotent: provisions the directory
# layout and systemd units on first run, then on every run atomically swaps the
# 'current' release, restarts the services, health-checks them, and rolls back
# if the new version does not come up.
#
# Usage:  deploy.sh <release-tag>
# Expects ~/incoming/ to contain (uploaded by CI):
#   dist/                  the unpacked server build
#   matchmaker.service     systemd unit (with __SERVICE_USER__ placeholder)
#   router.service         systemd unit
#
set -euo pipefail

TAG="${1:?usage: deploy.sh <release-tag>}"

APP_ROOT=/opt/tribaltrouble
RELEASES="$APP_ROOT/releases"
SHARED="$APP_ROOT/shared"
CURRENT="$APP_ROOT/current"
INCOMING="$HOME/incoming"
DEPLOY_USER="$(whoami)"
# The servers face the internet, so they run as an account with no login and no sudo.
SERVICE_USER=tribaltrouble
GAMES_DIR=/var/games
UNIT_DIR=/etc/systemd/system

# Ports the two servers listen on (see RouterInterface / MatchmakingServerInterface).
MATCHMAKER_PORT=33214
ROUTER_PORT=11221

echo ">> Deploying $TAG as user $DEPLOY_USER, services run as $SERVICE_USER"

# --- 1. Provision layout (idempotent) ---------------------------------------
if ! id -u "$SERVICE_USER" >/dev/null 2>&1; then
  sudo useradd --system --user-group --no-create-home --home-dir /nonexistent \
    --shell /usr/sbin/nologin "$SERVICE_USER"
fi
sudo mkdir -p "$RELEASES" "$SHARED" "$SHARED/logs" "$GAMES_DIR"
sudo chown "$DEPLOY_USER" "$APP_ROOT" "$RELEASES" "$SHARED"
sudo chmod 755 "$APP_ROOT" "$RELEASES" "$SHARED"
# The service user cannot enter the deploy user's home, and sudo -u keeps the working directory.
cd "$APP_ROOT"

# --- 2. Seed shared config on first run; never overwrite real secrets --------
if [ ! -f "$SHARED/server.properties" ]; then
  cp "$INCOMING/dist/server.properties" "$SHARED/server.properties"
  echo "!! Created $SHARED/server.properties from the template."
  echo "!! Fill in the real DB password / Discord / Steam values, then re-run the deploy."
fi
sudo chown "$DEPLOY_USER:$SERVICE_USER" "$SHARED/server.properties"
sudo chmod 640 "$SHARED/server.properties"
configured_games_dir="$(sed -n 's/^SPECTATOR_DATA_DIR=//p' "$SHARED/server.properties" | tr -d '\r' | tail -1)"
if [ -n "$configured_games_dir" ] && [ "$configured_games_dir" != "$GAMES_DIR" ]; then
  echo "!! SPECTATOR_DATA_DIR is $configured_games_dir, but the services can only write to $GAMES_DIR."
  exit 1
fi

# --- 3. Stage the new release ------------------------------------------------
DEST="$RELEASES/$TAG"
rm -rf "$DEST"
mkdir -p "$DEST"
cp -a "$INCOMING/dist/." "$DEST/"
chmod -R u+rwX,go+rX,go-w "$DEST"
# Point config + logs at the persistent shared copies so deploys never clobber them.
rm -f "$DEST/server.properties"
ln -sfn "$SHARED/server.properties" "$DEST/server.properties"
rm -rf "$DEST/logs"
ln -sfn "$SHARED/logs" "$DEST/logs"
chmod +x "$DEST"/bin/* 2>/dev/null || true

# --- 4. Find a JDK the service user can run ----------------------------------
java_home="$(systemctl show matchmaker -p Environment --value 2>/dev/null \
  | tr ' ' '\n' | sed -n 's/^JAVA_HOME=//p' | tail -1 || true)"
if [ -z "$java_home" ] && command -v java >/dev/null; then
  java_home="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"
fi
if [ -z "$java_home" ] || ! sudo test -x "$java_home/bin/java"; then
  echo "!! No JDK found. Set JAVA_HOME in $UNIT_DIR/matchmaker.service.d/java.conf and re-run."
  exit 1
fi
java_home="$(sudo readlink -f "$java_home")"
case "$java_home" in
  /root/*|/home/*)
    shared_jdk="$APP_ROOT/jdk/$(basename "$java_home")"
    if [ ! -d "$shared_jdk" ]; then
      echo ">> Copying the JDK from $java_home to $shared_jdk"
      sudo mkdir -p "$APP_ROOT/jdk"
      sudo rm -rf "$shared_jdk.tmp"
      sudo cp -a "$java_home" "$shared_jdk.tmp"
      sudo chown -R root:root "$shared_jdk.tmp"
      sudo chmod -R u+rwX,go+rX,go-w "$shared_jdk.tmp"
      sudo mv "$shared_jdk.tmp" "$shared_jdk"
    fi
    java_home="$shared_jdk"
    ;;
esac

# Nothing live has changed yet, so stop here if the service user lacks what it needs.
if ! sudo -u "$SERVICE_USER" "$java_home/bin/java" -version \
    || ! sudo -u "$SERVICE_USER" test -r "$DEST/server.properties" \
    || ! sudo -u "$SERVICE_USER" test -x "$DEST/bin/matchmaker"; then
  echo "!! $SERVICE_USER cannot run $java_home or read $DEST. The live servers were not touched."
  exit 1
fi

# --- 5. Install / refresh systemd units (idempotent) -------------------------
UNIT_FILES="matchmaker.service matchmaker.service.d/java.conf router.service router.service.d/java.conf"
UNIT_BACKUP="$(mktemp -d)"
for file in $UNIT_FILES; do
  if sudo test -f "$UNIT_DIR/$file"; then
    mkdir -p "$UNIT_BACKUP/$(dirname "$file")"
    sudo cp "$UNIT_DIR/$file" "$UNIT_BACKUP/$file"
  fi
done

restore_units() {
  local file
  for file in $UNIT_FILES; do
    if sudo test -f "$UNIT_BACKUP/$file"; then
      sudo cp "$UNIT_BACKUP/$file" "$UNIT_DIR/$file"
    else
      sudo rm -f "$UNIT_DIR/$file"
    fi
  done
  sudo systemctl daemon-reload
}

for unit in matchmaker router; do
  sed "s/__SERVICE_USER__/$SERVICE_USER/g" "$INCOMING/$unit.service" \
    | sudo tee "$UNIT_DIR/$unit.service" >/dev/null
  sudo mkdir -p "$UNIT_DIR/$unit.service.d"
  printf '[Service]\nEnvironment=JAVA_HOME=%s\n' "$java_home" \
    | sudo tee "$UNIT_DIR/$unit.service.d/java.conf" >/dev/null
done
sudo systemctl daemon-reload
sudo systemctl enable matchmaker router >/dev/null 2>&1 || true

# --- 6. Atomic swap (remember the previous target for rollback) --------------
PREV="$(readlink -f "$CURRENT" 2>/dev/null || true)"
ln -sfn "$DEST" "$CURRENT"

# Ownership changes while the servers are stopped, since a running one still creates files as its old user.
restart_services() {
  local owner
  owner="$(sed -n 's/^User=//p' "$UNIT_DIR/matchmaker.service")"
  sudo systemctl stop matchmaker router || true
  sudo chown -R "${owner:-root}:" "$SHARED/logs" "$GAMES_DIR"
  sudo systemctl start matchmaker router
}

in_unit() { grep -Eq '/(matchmaker|router)\.service$' "/proc/$1/cgroup" 2>/dev/null; }

# Servers or restart-loop launch scripts running outside our units (a hand-started
# pre-systemd install) hold or retake the ports; launchers go first so nothing respawns.
stop_strays() {
  local pattern pid stopped=""
  for pattern in '^(/usr)?/bin/(ba)?sh ([^ ]*/)?(router|matchmaker)$' \
                 'com\.oddlabs\.(routerserver\.RouterServer|matchserver\.MatchmakingServer)'; do
    for pid in $(pgrep -f -- "$pattern"); do
      in_unit "$pid" && continue
      echo "!! Stopping stray $pid: $(ps -o args= -p "$pid" | cut -c1-100)"
      sudo kill "$pid" 2>/dev/null || true
      stopped="$stopped $pid"
    done
  done
  for pid in $stopped; do
    timeout 10 tail --pid="$pid" -f /dev/null || sudo kill -9 "$pid" 2>/dev/null || true
  done
}

# An open port is not enough: it must be our unit listening on it.
serves() {
  local pid
  pid="$(sudo ss -ltnpH "sport = :$1" | grep -o 'pid=[0-9]*' | head -1 | cut -d= -f2)"
  [ -n "$pid" ] && in_unit "$pid"
}

is_healthy() {
  systemctl is-active --quiet matchmaker || return 1
  systemctl is-active --quiet router     || return 1
  serves "$MATCHMAKER_PORT" || return 1
  serves "$ROUTER_PORT"
}

stop_strays

echo ">> Restarting services on $TAG"
restart_services

# Give the JVMs time to bind their ports; poll up to ~30s.
healthy=0
for _ in $(seq 1 15); do
  if is_healthy; then healthy=1; break; fi
  sleep 2
done

# --- 7. Roll back if the new version is not healthy --------------------------
if [ "$healthy" -ne 1 ]; then
  echo "!! Health check FAILED for $TAG"
  sudo ss -ltnp "( sport = :$MATCHMAKER_PORT or sport = :$ROUTER_PORT )" || true
  if [ -n "$PREV" ] && [ -d "$PREV" ]; then
    echo "!! Rolling back to $(basename "$PREV")"
    ln -sfn "$PREV" "$CURRENT"
    restore_units
    restart_services
  else
    echo "!! No previous release to roll back to (first deploy?)."
    echo "!! If this box is new, confirm $SHARED/server.properties has real secrets."
  fi
  exit 1
fi

echo ">> $TAG is live and healthy."
sudo rm -rf "$UNIT_BACKUP"

# --- 8. Drop every release except the one now live (redeploy a tag to roll back) ---
live="$(readlink -f "$CURRENT")"
for old in "$RELEASES"/*/; do
  [ -d "$old" ] || continue
  [ "$(readlink -f "$old")" = "$live" ] && continue
  rm -rf "$old"
done

echo ">> Done."
