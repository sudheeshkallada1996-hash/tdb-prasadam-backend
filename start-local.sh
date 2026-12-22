#!/bin/sh
set -eu
cd "$(dirname "$0")"
if [ ! -e .env ]; then
    password=$(openssl rand -hex 24)
    (umask 077; set -C; printf 'DB_PASSWORD=%s\n' "$password" > .env)
fi
docker compose up --build --wait
printf 'Readiness: http://%s/actuator/health/readiness\n' "$(docker compose port gateway 8080)"
