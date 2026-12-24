#!/usr/bin/env bash
# Stores one setting in Parameter Store without showing it or leaving it in the shell history:
#   deploy/set.sh MAIL_PASSWORD      It takes effect at the next deployment.
set -euo pipefail
name=${1:?Usage: deploy/set.sh NAME}
case $name in DB_PASSWORD | RABBITMQ_PASSWORD | JWT_SECRET | FIELD_ENCRYPTION_KEY)
  echo "$name was created once and must stay as it is" >&2; exit 1 ;;
esac
read -rsp "$name: " value; echo
[ -n "$value" ] || { echo "Nothing entered" >&2; exit 1; }
aws ssm put-parameter --region ap-south-1 --overwrite --type SecureString --name "/clinic-portal/$name" --value "$value" >/dev/null
echo "Saved"
