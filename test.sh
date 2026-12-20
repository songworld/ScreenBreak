#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"

src=app/src/main/java/family/screenbreak
mkdir -p build
out=$(mktemp -d build/tests.XXXXXX)
trap 'rm -rf -- "$out"' EXIT

javac -encoding UTF-8 --release 8 -d "$out" \
  "$src"/{Keypad,ViewingClock,ViewingRule,Session,PinAttempts}.java tests/*.java
for test in tests/*Test.java; do
  class=${test##*/}
  java -ea -cp "$out" "family.screenbreak.${class%.java}"
done
