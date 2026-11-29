#!/bin/bash
# Offline check of the Staff Helper matcher (plain Java, no Minecraft): ./tools/staff-check/run.sh
set -e
cd "$(dirname "$0")/../.."
OUT=build/staff-check
rm -rf "$OUT"
mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" \
   src/main/java/dev/venti/modules/staff/StaffMatcher.java \
   src/main/java/dev/venti/modules/staff/ChatRules.java \
   src/main/java/dev/venti/modules/staff/SenderParser.java \
   tools/staff-check/StaffCheck.java
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT" StaffCheck
