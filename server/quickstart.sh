#!/bin/sh
# Prepares a deployment directory for the ekko server: a docker-compose.yml and a .env.
#
#   sh quickstart.sh <deploy-dir>
#
# Safe to run again: values already in .env are kept and only missing ones are asked for;
# docker-compose.yml is always regenerated. Nothing is started; the last lines say what to do.
set -eu

if [ $# -ne 1 ]; then
  echo "Usage: sh quickstart.sh <deploy-dir>" >&2
  exit 1
fi

mkdir -p "$1"
cd "$1"

# Values from an earlier run. Also lets you pass answers in the environment:
#   EKKO_FEED_RR=... EKKO_FEED_PAPAYA=... sh quickstart.sh dir
if [ -f .env ]; then
  # shellcheck disable=SC1091
  . ./.env
fi

EKKO_SERVER_IMAGE=${EKKO_SERVER_IMAGE:-ghcr.io/mathiazom/ekko-server:latest}
QUICKSTART_URL=${QUICKSTART_URL:-https://raw.githubusercontent.com/mathiazom/ekko/main/server/quickstart.sh}
EKKO_FEED_RR=${EKKO_FEED_RR:-}
EKKO_FEED_PAPAYA=${EKKO_FEED_PAPAYA:-}
PROXY_NETWORK=${PROXY_NETWORK:-}

restore_terminal() { stty echo 2>/dev/null || true; }
trap restore_terminal EXIT INT TERM

# prompt_value NAME "question" [secret]
# Asks only when NAME is empty and a terminal is attached.
prompt_value() {
  name=$1
  question=$2
  secret=${3:-}
  eval "current=\${$name}"
  if [ -n "$current" ] || [ ! -t 0 ]; then
    return
  fi
  printf '%s: ' "$question"
  [ -n "$secret" ] && stty -echo
  read -r answer
  if [ -n "$secret" ]; then
    stty echo
    echo
  fi
  eval "$name=\$answer"
}

# The feed addresses are private (the repository is public), so they are only ever asked for
# here and stored in .env on this machine.
prompt_value EKKO_FEED_RR "Address of the RR feed" secret
prompt_value EKKO_FEED_PAPAYA "Address of the Papaya feed" secret
prompt_value PROXY_NETWORK "Docker network your reverse proxy is on (docker network ls)"

# Values are single-quoted in .env so that characters like & and ? survive both Compose and
# a later `. ./.env`. A single quote inside a value would break that.
for name in EKKO_SERVER_IMAGE EKKO_FEED_RR EKKO_FEED_PAPAYA PROXY_NETWORK; do
  eval "value=\${$name}"
  case $value in
    *"'"*)
      echo "$name must not contain a single quote." >&2
      exit 1
      ;;
  esac
done

umask 077
cat >.env <<ENV
# Written by quickstart.sh. Keep this file private: the feed addresses are secret.
EKKO_SERVER_IMAGE='$EKKO_SERVER_IMAGE'
EKKO_FEED_RR='$EKKO_FEED_RR'
EKKO_FEED_PAPAYA='$EKKO_FEED_PAPAYA'
PROXY_NETWORK='$PROXY_NETWORK'
ENV
umask 022

# Quoted heredoc: nothing is expanded here, Compose reads .env itself.
cat >docker-compose.yml <<'COMPOSE'
# Written by quickstart.sh; changes are overwritten when it runs again.
services:
  ekko-server:
    image: ${EKKO_SERVER_IMAGE}
    container_name: ekko-server
    restart: unless-stopped
    environment:
      EKKO_FEED_RR: ${EKKO_FEED_RR}
      EKKO_FEED_PAPAYA: ${EKKO_FEED_PAPAYA}
    volumes:
      - pb_data:/pb_data
    healthcheck:
      test: ["CMD", "wget", "-q", "-O", "/dev/null", "http://localhost:8090/api/health"]
      interval: 30s
      timeout: 5s
      retries: 3
    # No published ports: the reverse proxy reaches the container on the shared network.
    networks:
      - proxy

volumes:
  pb_data:

networks:
  proxy:
    external: true
    name: ${PROXY_NETWORK}
COMPOSE

cat > update.sh.tmp <<UPDATE
#!/bin/sh
# Fetches the newest quickstart.sh, runs it (it keeps .env and regenerates this file and
# docker-compose.yml), then pulls the newest image and restarts the server on it. Data is kept
# in the pb_data volume. Written by quickstart.sh; do not edit.
set -eu
cd "\$(dirname "\$0")"
curl -fsSL "$QUICKSTART_URL" -o quickstart.sh.new
sh quickstart.sh.new .
rm quickstart.sh.new
docker compose pull
docker compose up -d
docker image prune -f
UPDATE
chmod +x update.sh.tmp
# mv replaces the file without touching the copy a running update.sh is reading.
mv update.sh.tmp update.sh

echo "Wrote $(pwd)/.env, docker-compose.yml and update.sh"

missing=""
[ -z "$EKKO_FEED_RR" ] && missing="$missing EKKO_FEED_RR"
[ -z "$EKKO_FEED_PAPAYA" ] && missing="$missing EKKO_FEED_PAPAYA"
[ -z "$PROXY_NETWORK" ] && missing="$missing PROXY_NETWORK"
if [ -n "$missing" ]; then
  echo
  echo "Still empty in .env:$missing"
  echo "Fill them in, then run this script again."
  exit 0
fi

cat <<NEXT

Start it:
  cd $(pwd) && docker compose up -d

Update later (new image, same data):
  $(pwd)/update.sh

In your reverse proxy, forward a hostname to:  ekko-server  port 8090  (http)

Then open the dashboard (https://<your hostname>/_/) and create your user in the "users"
collection with a username and a password. Upload photos to "photos". Enter the address,
username and password in the app.

If you make the hostname reachable from the internet, consider blocking /_/ (the dashboard) in
your reverse proxy and using it from home only.
NEXT
