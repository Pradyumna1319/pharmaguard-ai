#!/usr/bin/env bash
# Starts the API and the review screen from the committed outputs. No key needed.
# Then open http://localhost:5173
set -euo pipefail
cd "$(dirname "$0")"
for port in 8080 5173; do
  if (exec 3<>"/dev/tcp/localhost/$port") 2>/dev/null; then
    echo "Port $port is already in use. Stop the program using it and run ./start.sh again." >&2
    exit 1
  fi
done
./mvnw -B -q package -DskipTests
java_bin=java
if [ -n "${JAVA_HOME:-}" ]; then
  java_bin="$JAVA_HOME/bin/java"
fi
[ -d frontend/node_modules ] || npm --prefix frontend ci
"$java_bin" -jar backend/target/backend-0.1.0-SNAPSHOT.jar &
api=$!
trap 'kill "$api" 2>/dev/null || true' EXIT
npm --prefix frontend run dev
