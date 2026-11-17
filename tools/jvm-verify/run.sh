#!/usr/bin/env bash
# JVM-only verification of the pure-Kotlin modules (:core:common, :core:crypto) WITHOUT Gradle/Maven.
# Requires: JDK 17+, kotlinc (set KOTLINC=/path/to/kotlinc/bin/kotlinc). Uses a minimal JUnit-API shim
# (tools/jvm-verify/shim) because junit.jar normally comes from Maven Central.
# This is a FALLBACK for restricted environments. The authoritative run is `./gradlew test`.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
KOTLINC="${KOTLINC:-kotlinc}"
OUT="${OUT:-$ROOT/build/jvm-verify}"
rm -rf "$OUT"; mkdir -p "$OUT"
step() { echo "== $*"; }

step "shim";           "$KOTLINC" -nowarn -d "$OUT/shim.jar" "$ROOT/tools/jvm-verify/shim/"*.kt
step "core:common main"; "$KOTLINC" -nowarn -d "$OUT/common.jar" "$ROOT/core/common/src/main/kotlin"
step "core:crypto main"; "$KOTLINC" -nowarn -cp "$OUT/common.jar" -d "$OUT/crypto.jar" "$ROOT/core/crypto/src/main/kotlin"
step "tests";            "$KOTLINC" -nowarn -Xfriend-paths="$OUT/common.jar,$OUT/crypto.jar" -cp "$OUT/shim.jar:$OUT/common.jar:$OUT/crypto.jar" -d "$OUT/tests.jar" \
                           "$ROOT/core/common/src/test/kotlin" "$ROOT/core/crypto/src/test/kotlin"

CLASSES=$(unzip -Z1 "$OUT/tests.jar" | grep -E 'Test\.class$' | grep -v '\$' | sed 's/\.class$//; s#/#.#g' | sort)
KRT="$(dirname "$(dirname "$KOTLINC")")/lib/kotlin-stdlib.jar"
step "run"
java -Drepo.root="$ROOT" -cp "$OUT/shim.jar:$OUT/common.jar:$OUT/crypto.jar:$OUT/tests.jar:$KRT" MiniRunnerKt $CLASSES
