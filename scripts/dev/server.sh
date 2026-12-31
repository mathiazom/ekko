#!/usr/bin/env bash
# Runs the server on 127.0.0.1:8090 with its data in server/pb_data.
# The feed addresses are secret, so they are read from a file outside the repo (the box mounts
# the repo). Variables already set in the environment win over the file.
set -euo pipefail

env_file="${EKKO_DEV_ENV:-$HOME/.config/ekko/dev.env}"

if [ -z "${EKKO_FEED_RR:-}" ] || [ -z "${EKKO_FEED_PAPAYA:-}" ]; then
  if [ ! -f "$env_file" ]; then
    cat >&2 <<HELP
No feed addresses. Create $env_file with:

  EKKO_FEED_RR='<address>'
  EKKO_FEED_PAPAYA='<address>'
HELP
    exit 1
  fi
  set -a
  # shellcheck disable=SC1090
  . "$env_file"
  set +a
fi

cd "$(dirname "$0")/../../server"
# Built and then exec'ed, not `go run`: a signal to `go run` does not reach the server.
go build -o bin/ekko-server .
exec bin/ekko-server serve --http=127.0.0.1:8090 --dir=pb_data
