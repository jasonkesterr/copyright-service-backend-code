#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -d "$HOME/.local/share/copyright-toolchain/jdk-25" ]]; then source scripts/use-java25.sh; fi
if [[ ! -s target/copyright-service-0.0.1-SNAPSHOT.jar ]]; then
  echo "Missing or empty application JAR. Rebuild on a stable machine before startup." >&2
  exit 1
fi
set -a
source .env
set +a
exec java -jar target/copyright-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
