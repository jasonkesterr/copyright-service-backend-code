#!/usr/bin/env bash
# Source this file in the current shell: source scripts/use-java25.sh
export JAVA_HOME="${COPYRIGHT_JAVA_HOME:-$HOME/.local/share/copyright-toolchain/jdk-25}"
export PATH="$JAVA_HOME/bin:$PATH"
if [ -x "$HOME/bin/docker" ]; then export PATH="$HOME/bin:$PATH"; fi
if [ -z "${DOCKER_HOST:-}" ] && [ -S "/run/user/$(id -u)/docker.sock" ]; then
 export DOCKER_HOST="unix:///run/user/$(id -u)/docker.sock"
 export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE="/run/user/$(id -u)/docker.sock"
fi
