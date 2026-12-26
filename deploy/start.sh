#!/bin/sh
# Runs inside the container. Waits for deploy.sh to hand over the data key, then starts the app.
# /run/dentalfront is in memory only, so neither the key nor the certificate's key is ever saved.
set -eu
umask 077
cd /run/dentalfront

waited=0
until [ -f data-key ]; do
  [ "$waited" -lt 60 ] || { echo "No data key arrived. Start the app with deploy.sh." >&2; exit 1; }
  waited=$((waited + 1))
  sleep 1
done
DATA_KEY=$(cat data-key)
rm data-key

HTTPS_PASSWORD=$(head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \n')
export DATA_KEY HTTPS_PASSWORD
keytool -genkeypair -alias https -keyalg EC -groupname secp256r1 -validity 365 \
  -dname CN=localhost -ext san=dns:localhost,ip:127.0.0.1 \
  -storetype PKCS12 -keystore https.p12 -storepass:env HTTPS_PASSWORD 2>/dev/null
keytool -exportcert -rfc -alias https -keystore https.p12 -storepass:env HTTPS_PASSWORD -file localhost.crt 2>/dev/null

exec java -cp "/app/dentalfront.jar:/app/lib/*" com.dentalfront.App server /app/local.yml
