#!/bin/sh
set -eu
public_url="${CLEARCLAIM_PUBLIC_URL:-http://localhost:5173}"
sed -i "s|http://localhost:5173|${public_url}|g" /opt/keycloak/data/import/clearclaim-realm.json
exec /opt/keycloak/bin/kc.sh "$@"
