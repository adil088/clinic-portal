#!/usr/bin/env bash
# Builds the committed version, uploads it and starts it on the server. The portal is away for about a minute.
#   deploy/deploy.sh             the current commit
#   deploy/deploy.sh <commit>    an earlier version that was deployed before
set -euo pipefail
cd "$(dirname "$0")/.."
for tool in aws terraform docker jq; do command -v $tool >/dev/null || { echo "Install $tool first" >&2; exit 1; }; done

out=$(terraform -chdir=deploy/terraform output -json)
value() { jq -er ".$1.value" <<<"$out"; }
region=$(value region) registry=$(value registry) instance=$(value instance_id)
export AWS_REGION=$region AWS_DEFAULT_REGION=$region AWS_PAGER=""

tag=$(git rev-parse --short=12 "${1:-HEAD}^{commit}")
exists() { aws ecr describe-images --repository-name "$1" --image-ids imageTag="$tag" >/dev/null 2>&1; }

if ! exists clinic-portal-backend || ! exists clinic-portal-web; then
  [ -z "${1:-}" ] || { echo "Version $tag was never uploaded, or is too old. Check that commit out and run deploy.sh without an argument." >&2; exit 1; }
  [ -z "$(git status --porcelain)" ] || { echo "Commit or stash your changes first: only committed code is deployed." >&2; exit 1; }
  aws ecr get-login-password | docker login --username AWS --password-stdin "$registry"
  # a tag is never overwritten, so an upload that broke off half-way continues with the missing image
  exists clinic-portal-backend || docker buildx build --platform linux/arm64 --provenance=false --push -t "$registry/clinic-portal-backend:$tag" backend
  exists clinic-portal-web || docker buildx build --platform linux/arm64 --provenance=false --push -t "$registry/clinic-portal-web:$tag" \
    -f deploy/web/Dockerfile --build-context deploy=deploy/web frontend
fi

script="set -e
cloud-init status --wait >/dev/null || true
mkdir -p /opt/clinic-portal
base64 -d > /opt/clinic-portal/compose.yml <<'END'
$(base64 < deploy/compose.yml)
END
base64 -d > /opt/clinic-portal/remote.sh <<'END'
$(base64 < deploy/remote.sh)
END
AWS_REGION='$region' REGISTRY='$registry' TAG='$tag' DOMAIN='$(value domain)' LOG_GROUP='$(value log_group)' PARAMETER_PATH='$(value parameter_path)' bash /opt/clinic-portal/remote.sh"

echo "Starting $tag on the server..."
id=$(aws ssm send-command --instance-ids "$instance" --document-name AWS-RunShellScript --comment "Deploy $tag" \
  --parameters "$(jq -n --arg s "$script" '{commands: [$s], executionTimeout: ["900"]}')" --query Command.CommandId --output text)
while :; do
  sleep 5
  result=$(aws ssm get-command-invocation --command-id "$id" --instance-id "$instance" --output json 2>/dev/null) || continue
  case $(jq -r .Status <<<"$result") in Pending | InProgress | Delayed) ;; *) break ;; esac
done
jq -r '.StandardOutputContent, .StandardErrorContent' <<<"$result"
[ "$(jq -r .Status <<<"$result")" = Success ] || { echo "The deployment failed. See 'When something is wrong' in deploy/README.md." >&2; exit 1; }
echo "Done: https://$(value domain)"
