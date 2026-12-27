#!/bin/sh
set -eu
printf 'window.CLEARCLAIM_CONFIG = { keycloakUrl: "%s" };\n' "${CLEARCLAIM_KEYCLOAK_URL:-http://localhost:8080}" > /usr/share/nginx/html/runtime-config.js
