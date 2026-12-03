#!/bin/bash
# Offline check of Party & Whispers parsing, arguments and send spacing (plain Java, no Minecraft): ./tools/party-check/run.sh
set -e
cd "$(dirname "$0")/../.."
OUT=build/party-check
rm -rf "$OUT"
mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" \
   src/main/java/dev/venti/modules/party/WhisperParser.java \
   src/main/java/dev/venti/modules/party/PartyText.java \
   src/main/java/dev/venti/modules/party/SendQueue.java \
   src/main/java/dev/venti/modules/commands/CommandLine.java \
   src/main/java/dev/venti/modules/commands/CommandSpec.java \
   src/main/java/dev/venti/modules/commands/NameMatcher.java \
   src/main/java/dev/venti/modules/commands/KeyNames.java \
   tools/party-check/PartyCheck.java
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT" PartyCheck
