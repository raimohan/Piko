#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
scratch=$(mktemp -d)
trap 'rm -rf "$scratch"' EXIT
curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20250107/json-20250107.jar -o "$scratch/json.jar"
src=app/src/main/java/in/piko/voice
javac -encoding UTF-8 -cp "$scratch/json.jar" -d "$scratch" "$src/TextRules.java" "$src/Groq.java" "$src/Releases.java" "$src/SpellingHints.java" checks/NetworkCheck.java
java -cp "$scratch/json.jar:$scratch" in.piko.voice.NetworkCheck
