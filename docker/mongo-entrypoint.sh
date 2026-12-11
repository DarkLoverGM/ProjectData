#!/bin/bash
# Khoi dong mongod (qua entrypoint goc cua image), cho san sang roi chay docker/mongo-roles.js.
# Chi danh dau "ready" (healthcheck) khi phan quyen thanh cong -> service khong khoi dong voi DB chua khoa.
set -u
rm -f /tmp/mongo-ready

docker-entrypoint.sh "$@" &
pid=$!
trap 'kill -TERM "$pid" 2>/dev/null; wait "$pid"; exit $?' TERM INT

until mongosh --quiet --eval 'db.adminCommand("ping").ok' >/dev/null 2>&1; do
  if ! kill -0 "$pid" 2>/dev/null; then wait "$pid"; exit $?; fi
  sleep 1
done

if mongosh --quiet /docker/mongo-roles.js; then
  touch /tmp/mongo-ready
else
  echo "[mongo-roles] THAT BAI - mongodb se khong healthy" >&2
fi

wait "$pid"
