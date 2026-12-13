#!/usr/bin/env bash
# Rebuilds out/ from fixtures/, documents/ and the catalog. No key and no network.
# Usage: ./replay.sh [path/to/field_catalog.json]
set -euo pipefail
caller="$PWD"
catalog="${1:-}"
cd "$(dirname "$0")"
if [ -n "$catalog" ]; then
  case "$catalog" in
    /* | [A-Za-z]:*) ;;
    *) catalog="$caller/$catalog" ;;
  esac
fi
jar=backend/target/backend-0.1.0-SNAPSHOT.jar
./mvnw -B -q package -DskipTests
java_bin=java
if [ -n "${JAVA_HOME:-}" ]; then
  java_bin="$JAVA_HOME/bin/java"
fi
exec "$java_bin" -jar "$jar" replay ${catalog:+"--pipeline.catalog=$catalog"}
