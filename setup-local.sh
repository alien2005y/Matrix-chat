#!/usr/bin/env bash
# One-command local Matrix test setup (Synapse + PostgreSQL + Element Web).
# Requires: Docker + Docker Compose. On Windows use WSL or Git Bash.
set -euo pipefail
cd "$(dirname "$0")"

COMPOSE="docker compose -f docker-compose.local.yml"
IMG="matrixdotorg/synapse:latest"

mkdir -p synapse

if [ ! -f synapse/homeserver.yaml ]; then
  echo "==> Generating Synapse config"
  docker run --rm -v "$PWD/synapse:/data" \
    -e SYNAPSE_SERVER_NAME=localhost -e SYNAPSE_REPORT_STATS=no \
    "$IMG" generate

  echo "==> Applying local settings"
  docker run --rm --entrypoint python -v "$PWD/synapse:/data" \
    -v "$PWD/patch_homeserver.py:/patch_homeserver.py:ro" \
    "$IMG" /patch_homeserver.py
fi

echo "==> Starting containers"
$COMPOSE up -d

echo "==> Waiting for Synapse"
ok=0
for i in $(seq 1 60); do
  if curl -fsS http://localhost:8008/health >/dev/null 2>&1; then ok=1; break; fi
  sleep 2
done
if [ "$ok" != "1" ]; then
  echo "Synapse did not become ready. Check: $COMPOSE logs synapse" >&2
  exit 1
fi

gen_pass() { head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 14; }
ADMIN_PASS="$(gen_pass)"
USER_PASS="$(gen_pass)"

echo "==> Creating users"
$COMPOSE exec -T synapse register_new_matrix_user -c /data/homeserver.yaml \
  -u admin -p "$ADMIN_PASS" -a http://localhost:8008
$COMPOSE exec -T synapse register_new_matrix_user -c /data/homeserver.yaml \
  -u ali -p "$USER_PASS" --no-admin http://localhost:8008

cat <<EOF

Done. Open http://localhost:8080
  admin / $ADMIN_PASS   (admin)
  ali   / $USER_PASS
Save these passwords now; they are not stored anywhere.
EOF
