#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
source 'back end code/scripts/use-java25.sh'
export GOMAXPROCS=1 COMPOSE_PARALLEL_LIMIT=1
export MAVEN_OPTS="-XX:ActiveProcessorCount=1 -Xmx640m -XX:+UseSerialGC"
compose(){ docker compose -p vault-web -f docker-compose.yml -f ../infrastructure/web.yml "$@"; }
if [[ ${1:-} == stop ]]; then cd 'back end code'; compose stop; exit; fi
if [[ ${1:-} != serve ]]; then
  (cd 'front end'
   if [[ ! -x node_modules/.bin/vite ]]; then npm ci --no-audit --no-fund; fi
   ./node_modules/.bin/tsc --noEmit -p tsconfig.app.json
   npm run build)
  cd 'back end code'
  ./scripts/setup-local.sh
  jar=target/copyright-service-0.0.1-SNAPSHOT.jar
  if [[ ! -s "$jar" || ! -s "${jar%.jar}-keycloak-provider.jar" || -n $(find src/main pom.xml -newer "$jar" -print -quit) ]]; then
    ./mvnw -B -ntp -DskipTests package
  fi
  chmod 644 target/copyright-service-0.0.1-SNAPSHOT-keycloak-provider.jar
  if docker volume inspect copyright-service_virusdb >/dev/null 2>&1 && docker image inspect python:3.13-slim >/dev/null 2>&1; then
    docker volume create --label com.docker.compose.project=vault-web --label com.docker.compose.volume=virusdb vault-web_virusdb >/dev/null
    if docker run --rm --network none -v copyright-service_virusdb:/from:ro -v vault-web_virusdb:/to python:3.13-slim python -c '
import shutil,sys,glob
files=glob.glob("/from/*.[cC][lv]d")
if not files: sys.exit(1)
for f in files: shutil.copy2(f,"/to")
'; then export VIRUS_OFFLINE=true; fi
  fi
  for service in postgres mail storage buckets tsa antivirus keycloak; do
    if [[ "$service" == keycloak ]]; then
      compose up --no-start --no-deps keycloak
      docker run --rm --network none -v vault-web_identity:/data python:3.13-slim python -c "import os;os.chown('/data',1000,0)"
    fi
    compose up -d --no-deps "$service"
    case "$service" in
      buckets) test "$(docker wait vault-web-buckets-1)" = 0 ;;
      keycloak) timeout 300 bash -c 'until curl -fs --noproxy "*" http://127.0.0.1:8081/realms/copyright/.well-known/openid-configuration >/dev/null; do sleep 3; done' ;;
      antivirus) timeout 420 bash -c 'until docker exec vault-web-antivirus-1 clamdscan --ping=1 >/dev/null 2>&1; do sleep 5; done' ;;
    esac
  done
  cd ..
fi
exec python3 scripts/serve.py
