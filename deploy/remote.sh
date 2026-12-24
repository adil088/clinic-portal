#!/usr/bin/env bash
# Runs on the server, started by deploy.sh. Reads the settings from Parameter Store and starts the given version.
set -euo pipefail
: "${AWS_REGION:?}" "${REGISTRY:?}" "${TAG:?}" "${DOMAIN:?}" "${LOG_GROUP:?}" "${PARAMETER_PATH:?}"
export AWS_DEFAULT_REGION=$AWS_REGION
cd /opt/clinic-portal
umask 077

settings=$(aws ssm get-parameters-by-path --path "$PARAMETER_PATH" --with-decryption --output json |
  jq -r '.Parameters[] | "\(.Name | split("/") | last)=\(.Value)"')
if missing=$(grep -oE '^[A-Z_]+=CHANGE_ME$' <<<"$settings"); then
  echo "Not deployed. Still to be set in Parameter Store:" $(sed 's/=CHANGE_ME//' <<<"$missing") >&2
  exit 1
fi
printf '%s\n' "$settings" > app.env
sed -n 's/^RABBITMQ_PASSWORD=/RABBITMQ_DEFAULT_PASS=/p' app.env > rabbitmq.env
echo RABBITMQ_DEFAULT_USER=medconnect >> rabbitmq.env
printf '%s=%s\n' AWS_REGION "$AWS_REGION" REGISTRY "$REGISTRY" TAG "$TAG" DOMAIN "$DOMAIN" LOG_GROUP "$LOG_GROUP" > .env

aws ecr get-login-password | docker login --username AWS --password-stdin "$REGISTRY" >/dev/null 2>&1
docker compose pull --quiet
docker compose up -d --remove-orphans --wait --wait-timeout 300
docker image prune -af >/dev/null
echo "Running version $TAG"
