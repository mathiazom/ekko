#!/usr/bin/env bash
# Wipes the local server's data and creates the dev logins. They are public on purpose: the
# local server only listens on 127.0.0.1.
set -euo pipefail

admin_email=dev@example.com
user_name=dev
password=devpassword
address=127.0.0.1:8091 # not the dev port, so the temporary server cannot be mistaken for it

cd "$(dirname "$0")/../../server"

if curl -fsS --noproxy '*' -o /dev/null http://127.0.0.1:8090/api/health 2>/dev/null; then
  echo "Stop the server on port 8090 first." >&2
  exit 1
fi
read -rp "Delete everything in server/pb_data? [y/N] " answer
[ "$answer" = y ] || { echo "Nothing deleted." >&2; exit 1; }

# The server refuses to start without feed addresses; nothing here reads them.
export EKKO_FEED_RR=file:///dev/null EKKO_FEED_PAPAYA=file:///dev/null

go build -o bin/ekko-server .
rm -rf pb_data
bin/ekko-server superuser upsert "$admin_email" "$password" --dir=pb_data

bin/ekko-server serve --http="$address" --dir=pb_data >/dev/null &
server_pid=$!
trap 'kill "$server_pid" 2>/dev/null || true' EXIT
until curl -fsS --noproxy '*' -o /dev/null "http://$address/api/health" 2>/dev/null; do
  kill -0 "$server_pid" 2>/dev/null || { echo "the server did not start" >&2; exit 1; }
  sleep 1
done

# --noproxy: the box sends HTTP through its proxy otherwise.
post() { curl -fsS --noproxy '*' -H 'Content-Type: application/json' "$@"; }

token="$(post "http://$address/api/collections/_superusers/auth-with-password" \
  -d "{\"identity\":\"$admin_email\",\"password\":\"$password\"}" |
  sed -n 's/.*"token":"\([^"]*\)".*/\1/p')"
# Without this a second dashboard login is mailed to the admin, through the computer's sendmail,
# and bounces into its local mailbox.
post -X PATCH "http://$address/api/collections/_superusers" -H "Authorization: $token" \
  -d '{"authAlert":{"enabled":false}}' >/dev/null
post "http://$address/api/collections/users/records" -H "Authorization: $token" \
  -d "{\"username\":\"$user_name\",\"password\":\"$password\",\"passwordConfirm\":\"$password\"}" \
  >/dev/null

echo "App login:       $user_name / $password"
echo "Dashboard login: $admin_email / $password  (http://127.0.0.1:8090/_/)"
