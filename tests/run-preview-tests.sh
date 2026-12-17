#!/usr/bin/env bash
set -euo pipefail
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
javac -d "$OUT" tests/java/android/graphics/Color.java app/src/main/java/com/heroes/gpt/GatewayHttp.java app/src/main/java/com/heroes/gpt/SkillRank.java app/src/main/java/com/heroes/gpt/ReferencePolicy.java app/src/main/java/com/heroes/gpt/NetworkFailure.java app/src/main/java/com/heroes/gpt/NetRoute.java app/src/main/java/com/heroes/gpt/DnsFallback.java app/src/main/java/com/heroes/gpt/RelayPolicy.java app/src/main/java/com/heroes/gpt/RelayHealth.java app/src/main/java/com/heroes/gpt/AttemptDeadline.java app/src/main/java/com/heroes/gpt/PartialAnswer.java app/src/main/java/com/heroes/gpt/RelayOptionalFallback.java app/src/main/java/com/heroes/gpt/RelayOrdering.java app/src/main/java/com/heroes/gpt/StreamRetry.java app/src/main/java/com/heroes/gpt/RelayFailureMessage.java app/src/main/java/com/heroes/gpt/VaultQuery.java app/src/main/java/com/heroes/gpt/WebScriptDiagnostics.java app/src/main/java/com/heroes/gpt/WebPreviewResolver.java app/src/main/java/com/heroes/gpt/ProjectWebPreview.java app/src/main/java/com/heroes/gpt/CodeArtifacts.java app/src/main/java/com/heroes/gpt/SandboxScript.java app/src/main/java/com/heroes/gpt/WandboxCompat.java app/src/main/java/com/heroes/gpt/SandboxAutoFix.java app/src/main/java/com/heroes/gpt/SandboxDiagnostics.java app/src/main/java/com/heroes/gpt/FileTreeModel.java app/src/main/java/com/heroes/gpt/FoldPolicy.java tests/java/com/heroes/gpt/PreviewRegressionTest.java tests/java/com/heroes/gpt/RelayTestSupport.java tests/java/com/heroes/gpt/RelayPolicyTest.java tests/java/com/heroes/gpt/RelayHealthTest.java tests/java/com/heroes/gpt/AttemptDeadlineTest.java tests/java/com/heroes/gpt/NetworkFailureTest.java tests/java/com/heroes/gpt/HttpRetryTest.java app/src/main/java/com/heroes/gpt/SessionExecutionManager.java app/src/main/java/com/heroes/gpt/LiveRuns.java tests/java/com/heroes/gpt/SessionExecutionManagerTest.java tests/java/com/heroes/gpt/RelayImprovementsTest.java tests/java/com/heroes/gpt/RelayOptionalFallbackTest.java tests/java/com/heroes/gpt/SandboxScriptTest.java tests/java/com/heroes/gpt/FileTreeModelTest.java app/src/main/java/com/heroes/gpt/PlanParser.java app/src/main/java/com/heroes/gpt/SkillCatalog.java app/src/main/java/com/heroes/gpt/SkillCatalogExtra.java app/src/main/java/com/heroes/gpt/ChatMemory.java app/src/main/java/com/heroes/gpt/ThemeCatalog.java app/src/main/java/com/heroes/gpt/PluginCatalog.java app/src/main/java/com/heroes/gpt/AutoTools.java tests/java/com/heroes/gpt/V28LogicTest.java app/src/main/java/com/heroes/gpt/RepoEdits.java app/src/main/java/com/heroes/gpt/LessonBook.java app/src/main/java/com/heroes/gpt/TaskStatus.java tests/java/com/heroes/gpt/V29LogicTest.java app/src/main/java/com/heroes/gpt/MiniJson.java app/src/main/java/com/heroes/gpt/HttpKit.java app/src/main/java/com/heroes/gpt/HttpRetry.java app/src/main/java/com/heroes/gpt/AuthLinks.java app/src/main/java/com/heroes/gpt/DeployApi.java app/src/main/java/com/heroes/gpt/AdaptiveIconSpec.java app/src/main/java/com/heroes/gpt/ProjectLint.java app/src/main/java/com/heroes/gpt/BulkUpload.java app/src/main/java/com/heroes/gpt/LongMemory.java app/src/main/java/com/heroes/gpt/AgentBridge.java app/src/main/java/com/heroes/gpt/McpClient.java tests/java/com/heroes/gpt/V30LogicTest.java app/src/main/java/com/heroes/gpt/TaskRevival.java app/src/main/java/com/heroes/gpt/SecretCodec.java tests/java/com/heroes/gpt/V31LogicTest.java app/src/main/java/com/heroes/gpt/GoogleSignInText.java tests/java/com/heroes/gpt/V32LogicTest.java tests/java/com/heroes/gpt/V40LogicTest.java tests/java/com/heroes/gpt/HeroesV56LogicTest.java tests/java/com/heroes/gpt/HeroesV60LogicTest.java tests/java/com/heroes/gpt/GatewayHttpTest.java tests/java/com/heroes/gpt/SkillRankTest.java tests/java/com/heroes/gpt/ReferencePolicyTest.java app/src/main/java/com/heroes/gpt/ZipEngine.java tests/java/com/heroes/gpt/ZipEngineTest.java
java -cp "$OUT" com.heroes.gpt.PreviewRegressionTest

java -cp "$OUT" com.heroes.gpt.RelayPolicyTest

java -cp "$OUT" com.heroes.gpt.NetworkFailureTest
java -cp "$OUT" com.heroes.gpt.HttpRetryTest
java -cp "$OUT" com.heroes.gpt.SessionExecutionManagerTest

java -cp "$OUT" com.heroes.gpt.RelayImprovementsTest

java -cp "$OUT" com.heroes.gpt.RelayOptionalFallbackTest

java -cp "$OUT" com.heroes.gpt.RelayHealthTest

java -cp "$OUT" com.heroes.gpt.AttemptDeadlineTest

java -cp "$OUT" com.heroes.gpt.SandboxScriptTest
java -cp "$OUT" com.heroes.gpt.ZipEngineTest

java -cp "$OUT" com.heroes.gpt.FileTreeModelTest

java -cp "$OUT" com.heroes.gpt.V28LogicTest

java -cp "$OUT" com.heroes.gpt.V29LogicTest

java -cp "$OUT" com.heroes.gpt.V30LogicTest

java -cp "$OUT" com.heroes.gpt.V31LogicTest

java -cp "$OUT" com.heroes.gpt.V32LogicTest
java -cp "$OUT" com.heroes.gpt.V40LogicTest
java -cp "$OUT" com.heroes.gpt.HeroesV56LogicTest
java -cp "$OUT" com.heroes.gpt.HeroesV60LogicTest

java -cp "$OUT" com.heroes.gpt.GatewayHttpTest
java -cp "$OUT" com.heroes.gpt.SkillRankTest
java -cp "$OUT" com.heroes.gpt.ReferencePolicyTest

sh tests/cli-installer-test.sh
echo "All JVM suites passed"
