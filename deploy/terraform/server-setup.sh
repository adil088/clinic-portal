#!/bin/bash
# First start of the server (Amazon Linux 2023, ARM).
set -euxo pipefail
dnf install -y docker jq
plugin=/usr/local/lib/docker/cli-plugins/docker-compose
mkdir -p "$(dirname $plugin)"
curl -fsSL --retry 5 -o $plugin https://github.com/docker/compose/releases/download/v5.8.1/docker-compose-linux-aarch64
echo "e169103deb35aa6633a78eca0a2a0658275d573dd689a33c839c71badfa00cce  $plugin" | sha256sum -c
chmod +x $plugin
systemctl enable --now docker
