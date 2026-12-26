#!/bin/sh
# Core tests and preview renders. Needs only a JDK (21+) and a Gson jar: GSON=/path/to/gson.jar sh tools/run-tests.sh
set -e
cd "$(dirname "$0")/.."
: "${GSON:?set GSON to the path of a gson jar}"
OUT=$(mktemp -d)
javac -Xlint:all -d "$OUT" -cp "$GSON" src/main/java/dev/donutamp/core/*.java tools/tests/Tests.java
cp -r src/main/resources/. "$OUT"
java -cp "$OUT:$GSON" Tests
rm -rf "$OUT"
