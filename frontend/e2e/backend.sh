#!/usr/bin/env bash
# Runs the packaged backend (mvn package) on port 18080 with empty throwaway services; Ctrl+C removes them.
set -euo pipefail
cd "$(dirname "$0")"
jar=$(ls ../../backend/target/clinic-portal-backend-*.jar | head -1)
trap 'docker compose down' EXIT
docker compose up -d --wait
java -jar "$jar" --spring.profiles.active=dev --server.port=18080 --management.server.port=18081 \
  --spring.datasource.url=jdbc:postgresql://localhost:15433/medconnect \
  --spring.data.redis.port=16380 --spring.mail.port=11025 --spring.rabbitmq.port=15673 --app.storage.endpoint=http://localhost:19000
