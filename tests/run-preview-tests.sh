#!/usr/bin/env bash
set -euo pipefail
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
javac -d "$OUT" tests/java/android/graphics/Color.java app/src/main/java/com/heroes/gpt/NetworkFailure.java app/src/main/java/com/heroes/gpt/RelayPolicy.java app/src/main/java/com/heroes/gpt/RelayOptionalFallback.java app/src/main/java/com/heroes/gpt/RelayOrdering.java app/src/main/java/com/heroes/gpt/StreamRetry.java app/src/main/java/com/heroes/gpt/RelayFailureMessage.java app/src/main/java/com/heroes/gpt/GatewayHttp.java app/src/main/java/com/heroes/gpt/SkillRank.java app/src/main/java/com/heroes/gpt/VaultQuery.java app/src/main/java/com/heroes/gpt/WebScriptDiagnostics.java app/src/main/java/com/heroes/gpt/WebPreviewResolver.java app/src/main/java/com/heroes/gpt/CodeArtifacts.java tests/java/com/heroes/gpt/PreviewRegressionTest.java tests/java/com/heroes/gpt/RelayPolicyTest.java tests/java/com/heroes/gpt/NetworkFailureTest.java tests/java/com/heroes/gpt/RelayImprovementsTest.java tests/java/com/heroes/gpt/RelayOptionalFallbackTest.java tests/java/com/heroes/gpt/SkillRankTest.java tests/java/com/heroes/gpt/GatewayHttpTest.java
java -cp "$OUT" com.heroes.gpt.PreviewRegressionTest

java -cp "$OUT" com.heroes.gpt.RelayPolicyTest

java -cp "$OUT" com.heroes.gpt.NetworkFailureTest

java -cp "$OUT" com.heroes.gpt.RelayImprovementsTest

java -cp "$OUT" com.heroes.gpt.RelayOptionalFallbackTest

java -cp "$OUT" com.heroes.gpt.SkillRankTest

java -cp "$OUT" com.heroes.gpt.GatewayHttpTest
