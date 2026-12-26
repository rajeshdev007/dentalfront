#!/bin/sh
# Builds DentalFront and runs it on this Mac, reachable only from this Mac.
#
#   ./deploy.sh         build the current code, check it, and run it
#   ./deploy.sh start   run the last build again, for example after a restart of the Mac
#   ./deploy.sh stop    stop it; the data stays
#
# The key that encrypts the data is kept in the Keychain of the macOS user who runs this.
set -eu
cd "$(dirname "$0")"
# Where Docker Desktop puts its commands when it is installed without an administrator.
PATH=$PATH:$HOME/.docker/bin:/Applications/Docker.app/Contents/Resources/bin

NAME=dentalfront
VOLUME=dentalfront-data
KEYCHAIN_ITEM=dentalfront-data-key
PORT=${DENTALFRONT_PORT:-8443}
URL=https://localhost:$PORT
CERTIFICATE=$HOME/.dentalfront/localhost.crt

fail() {
  echo "deploy: $*" >&2
  exit 1
}

check_mac() {
  command -v security >/dev/null || fail "this script needs macOS, because it keeps the data key in the Keychain"
  docker info >/dev/null 2>&1 || fail "Docker is not running. Open Docker Desktop in this macOS user and try again"
  if command -v fdesetup >/dev/null && ! fdesetup status | grep -q "FileVault is On"; then
    echo "WARNING: FileVault is off. Turn it on in System Settings > Privacy & Security before adding real patients."
  fi
}

read_key() {
  security find-generic-password -a "$NAME" -s "$KEYCHAIN_ITEM" -w 2>/dev/null || true
}

# Makes the key once. Data without its key can never be read again, so a missing key is never replaced.
load_key() {
  KEY=$(read_key)
  [ -z "$KEY" ] || return 0
  if docker volume inspect "$VOLUME" >/dev/null 2>&1; then
    fail "there is data, but its key is not in this user's Keychain. Unlock the Keychain, or bring back \"$KEYCHAIN_ITEM\""
  fi
  KEY=$(head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \n')
  # Through standard input, so that the key does not show in the list of running programs.
  echo "add-generic-password -a $NAME -s $KEYCHAIN_ITEM -w $KEY" | security -i >/dev/null
  [ "$(read_key)" = "$KEY" ] || fail "could not save the data key in the Keychain"
  echo "Made a data key and saved it in your Keychain as \"$KEYCHAIN_ITEM\"."
}

stop_app() {
  docker stop --time 30 "$NAME" >/dev/null 2>&1 || true
  docker rm "$NAME" >/dev/null 2>&1 || true
}

status() {
  curl --silent --output /dev/null --max-time 5 --cacert "$CERTIFICATE" --write-out '%{http_code}' "$URL/v1/patients" \
    -X POST -H 'Content-Type: application/json' -d '{}' || true
}

start_app() {
  docker image inspect "$NAME" >/dev/null 2>&1 || fail "nothing is built yet. Run ./deploy.sh first"
  load_key
  stop_app
  docker run --detach --name "$NAME" \
    --publish "127.0.0.1:$PORT:8443" \
    --volume "$VOLUME:/data" \
    --read-only --tmpfs /tmp --tmpfs /run/dentalfront:uid=10001,mode=0700,size=1m \
    --cap-drop ALL --security-opt no-new-privileges \
    --log-opt max-size=10m --log-opt max-file=3 \
    "$NAME" >/dev/null
  printf %s "$KEY" | docker exec -i "$NAME" sh -c \
    'umask 077; cd /run/dentalfront; cat > data-key.new; mv data-key.new data-key'

  mkdir -p "$(dirname "$CERTIFICATE")"
  tries=0
  while [ "$tries" -lt 60 ]; do
    # 401 means the app is up and refuses a request without a sign-in, as it should.
    if docker exec "$NAME" cat /run/dentalfront/localhost.crt >"$CERTIFICATE" 2>/dev/null && [ "$(status)" = 401 ]; then
      echo "DentalFront is running at $URL"
      echo "Its certificate is in $CERTIFICATE"
      return 0
    fi
    [ "$(docker inspect --format '{{.State.Running}}' "$NAME")" = true ] || break
    tries=$((tries + 1))
    sleep 1
  done
  docker logs --tail 30 "$NAME" >&2
  fail "the app did not start. Its last messages are above"
}

case ${1:-deploy} in
  deploy)
    check_mac
    # The running version stays up until the new one has passed the build.
    docker build --tag "$NAME" .
    start_app
    ;;
  start)
    check_mac
    start_app
    ;;
  stop)
    stop_app
    echo "DentalFront is stopped. The data is kept."
    ;;
  *)
    fail "use ./deploy.sh, ./deploy.sh start or ./deploy.sh stop"
    ;;
esac
