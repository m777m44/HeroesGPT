package com.heroes.gpt;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JVM regression suite for v60.0.0:
 *  - WandboxCompat dynamic compiler resolution (never emits bogus "dart-head" / HTTP 500)
 *  - Toolchain/infrastructure failure detection vs real code errors
 *  - Flutter/Dart static pre-flight verification (including the real sky_market failure scenario)
 *  - ProjectLint Flutter checks
 *  - SandboxAutoFix synthetic response.md filtering, priority ordering, and Prompt Engineer drift guard
 */
public final class HeroesV60LogicTest {

    private static int passed = 0;

    private static void check(boolean cond, String label) {
        if (!cond) throw new AssertionError("FAIL: " + label);
        passed++;
    }

    public static void main(String[] args) {
        testWandboxCompilerSelection();
        testToolchainErrorDetection();
        testFrameworkClassification();
        testSkyMarketFlutterStaticCheck();
        testCleanFlutterProjectCheck();
        testProjectLintFlutter();
        testAutoFixFiltersAndPriorities();
        System.out.println("HeroesV60LogicTest: " + passed + " checks passed");
    }

    private static void testWandboxCompilerSelection() {
        Map<String, String> catalog = new LinkedHashMap<>();
        catalog.put("cpython-3.12.7", "Python");
        catalog.put("nodejs-20.17.0", "JavaScript");
        catalog.put("gcc-head", "C++");
        catalog.put("rust-1.82.0", "Rust");
        catalog.put("ruby-3.3.5", "Ruby");

        check("cpython-3.12.7".equals(WandboxCompat.pickCompiler(catalog, "py", new String[]{"cpython-head", "cpython-3"})),
                "prefix match selects python 3.12");
        check("nodejs-20.17.0".equals(WandboxCompat.pickCompiler(catalog, "js", new String[]{"nodejs-head", "nodejs-20"})),
                "prefix match selects node 20");
        check("ruby-3.3.5".equals(WandboxCompat.pickCompiler(catalog, "rb", new String[]{"ruby-head"})),
                "language fallback matches Ruby");
        // Critical: Dart is absent from Wandbox catalog -> MUST return null, never "dart-head"
        check(WandboxCompat.pickCompiler(catalog, "dart", new String[]{"dart-head"}) == null,
                "unsupported dart returns null instead of bogus dart-head");
        check(WandboxCompat.pickCompiler(new LinkedHashMap<>(), "dart", new String[]{"dart-head"}) == null,
                "empty catalog returns null for dart");
    }

    private static void testToolchainErrorDetection() {
        check(WandboxCompat.isUnknownCompilerError(500, "Error: Unknown compiler"),
                "detects HTTP 500 Unknown compiler");
        check(WandboxCompat.isUnknownCompilerError(400, "compiler not found"),
                "detects HTTP 400 compiler not found");
        check(!WandboxCompat.isUnknownCompilerError(200, "Unknown compiler"),
                "ignores HTTP 200 stdout");
        check(WandboxCompat.isToolchainOrInfraError(500, "Wandbox Cloud Sandbox (Keyless)",
                "⚠️ تعذّر الاتصال بمحرك Wandbox (HTTP 500)\nError: Unknown compiler"),
                "detects user's exact Wandbox HTTP 500 error as infra");
        check(WandboxCompat.isToolchainOrInfraError(127, "Wandbox Cloud Sandbox (Unavailable)",
                "لا يتوفر مترجم «Dart»"),
                "detects unavailable Wandbox engine as infra");
        check(!WandboxCompat.isToolchainOrInfraError(1, "HEROES Flutter/Dart Verifier (Local)",
                "ملف مستورد مفقود من المشروع: ../../../core/utils/validators.dart"),
                "real Flutter missing import is NOT treated as infra error");
        check(!WandboxCompat.isToolchainOrInfraError(1, "Wandbox Cloud Sandbox (Keyless)",
                "SyntaxError: unexpected EOF while parsing"),
                "real Python syntax error is NOT treated as infra error");
        check("lib/presentation/screens/auth/profile_setup_screen.dart".equals(
                WandboxCompat.extractReportFile(
                        "- file=lib/presentation/screens/auth/profile_setup_screen.dart · engine=Wandbox Cloud Sandbox (Keyless) · exit=500")),
                "extracts file path from emulator error report");
    }

    private static void testFrameworkClassification() {
        String dartScreen = "import 'package:flutter/material.dart';\nclass X extends StatelessWidget { @override build(BuildContext c)=>Container(); }";
        check(WandboxCompat.isFlutterFile("lib/screens/x.dart", dartScreen, null), "detects Flutter screen");
        check(WandboxCompat.isAndroidSdkFile("MainActivity.java", "import android.os.Bundle;\nclass MainActivity extends Activity {}"),
                "detects Android Java file");
        check(WandboxCompat.isFrontendModuleFile("src/App.tsx", "import React from 'react';\nexport default function App(){}"),
                "detects React TSX file");
        check(!WandboxCompat.isFlutterOrMobileFrameworkFile("hello.py", "print('hi')", null),
                "standalone python script stays runnable on Wandbox");
        check(!WandboxCompat.isFlutterOrMobileFrameworkFile("main.cpp", "#include <iostream>\nint main(){}", null),
                "standalone cpp snippet stays runnable on Wandbox");
    }

    private static void testSkyMarketFlutterStaticCheck() {
        String pubspec = "name: sky_market\n"
                + "dependencies:\n"
                + "  flutter:\n"
                + "    sdk: flutter\n"
                + "  flutter_riverpod: ^2.4.9\n"
                + "  go_router: ^13.0.1\n"
                + "  flutter_animate: ^4.5.0\n"
                + "flutter:\n"
                + "  assets:\n"
                + "    - assets/images/\n"
                + "  fonts:\n"
                + "    - family: Cairo\n"
                + "      fonts:\n"
                + "        - asset: assets/fonts/Cairo-Regular.ttf\n";

        String truncatedScreen = "import 'package:flutter/material.dart';\n"
                + "import 'package:flutter_riverpod/flutter_riverpod.dart';\n"
                + "import 'package:go_router/go_router.dart';\n"
                + "import 'package:missing_pkg/foo.dart';\n"
                + "import '../../../core/utils/validators.dart';\n"
                + "class ProfileSetupScreen extends ConsumerStatefulWidget {\n"
                + "  @override Widget build(BuildContext context) {\n"
                + "    final c = TextEditingController();\n"
                + "    return TextFormField(controller: _displayNameCon";

        Map<String, String> files = new LinkedHashMap<>();
        files.put("pubspec.yaml", pubspec);
        files.put("lib/presentation/screens/auth/profile_setup_screen.dart", truncatedScreen);

        WandboxCompat.StaticCheck chk = WandboxCompat.analyzeFlutterDart(
                "lib/presentation/screens/auth/profile_setup_screen.dart", truncatedScreen, files);
        check(!chk.ok, "broken sky_market screen fails static check honestly");
        check("HEROES Flutter/Dart Verifier (Local)".equals(chk.engine), "uses local Flutter verifier");
        check(chk.stderr.contains("missing_pkg"), "flags undeclared pubspec dependency");
        check(chk.stderr.contains("validators.dart"), "flags missing relative import");
        check(chk.stderr.contains("main.dart"), "flags missing lib/main.dart entry point");
        check(chk.warnings.stream().anyMatch(w -> w.contains("Cairo-Regular.ttf")), "warns on missing font asset");
        check(chk.warnings.stream().anyMatch(w -> w.contains("dispose")), "warns on missing dispose()");
        check(chk.installHint.contains("flutter pub get"), "provides flutter build command");
    }

    private static void testCleanFlutterProjectCheck() {
        String pubspec = "name: demo_app\ndependencies:\n  flutter:\n    sdk: flutter\n";
        String mainDart = "import 'package:flutter/material.dart';\n"
                + "import 'home_screen.dart';\n"
                + "void main() { runApp(const MaterialApp(home: HomeScreen())); }\n";
        String homeDart = "import 'package:flutter/material.dart';\n"
                + "class HomeScreen extends StatelessWidget {\n"
                + "  const HomeScreen({super.key});\n"
                + "  @override Widget build(BuildContext context) => const Scaffold(body: Text('OK'));\n"
                + "}\n";
        Map<String, String> files = new LinkedHashMap<>();
        files.put("pubspec.yaml", pubspec);
        files.put("lib/main.dart", mainDart);
        files.put("lib/home_screen.dart", homeDart);

        WandboxCompat.StaticCheck chk = WandboxCompat.analyzeFlutterDart("lib/main.dart", mainDart, files);
        check(chk.ok, "clean complete Flutter project passes static verifier: " + chk.stderr);
        ProjectLint.Report rep = ProjectLint.review(files, files.keySet());
        check(rep.clean(), "ProjectLint clean on complete Flutter project: " + rep.summary());
    }

    private static void testProjectLintFlutter() {
        Map<String, String> broken = new LinkedHashMap<>();
        broken.put("pubspec.yaml", "name: bad_app\ndependencies:\n  flutter:\n    sdk: flutter\n");
        broken.put("lib/screens/login.dart",
                "import 'package:http/http.dart';\nimport '../core/missing.dart';\nclass Login {}\n");
        ProjectLint.Report rep = ProjectLint.review(broken, broken.keySet());
        check(!rep.clean(), "ProjectLint catches broken Flutter project");
        String sum = rep.summary();
        check(sum.contains("lib/main.dart"), "ProjectLint reports missing main.dart");
        check(sum.contains("missing.dart"), "ProjectLint reports missing relative import");
        check(sum.contains("package:http"), "ProjectLint reports undeclared pubspec package");
    }

    private static void testAutoFixFiltersAndPriorities() {
        check(SandboxAutoFix.isSyntheticDocArtifact("response.md", "msg1#doc"), "filters response.md #doc");
        check(SandboxAutoFix.isSyntheticDocArtifact("response.md", null), "filters response.md by name");
        check(!SandboxAutoFix.isSyntheticDocArtifact("lib/main.dart", "msg1#0"), "keeps real source files");

        check(SandboxAutoFix.looksLikePromptEngineerDrift(
                "فهمت. من الآن فصاعدًا أنا **مُهندس برومبتات (Prompt Engineer)**"),
                "detects Arabic Prompt Engineer drift");
        check(SandboxAutoFix.looksLikePromptEngineerDrift(
                "I am a Prompt Engineer. أرسل لي أول مدخل"),
                "detects mixed Prompt Engineer drift");
        check(!SandboxAutoFix.looksLikePromptEngineerDrift("void main() { runApp(const App()); }"),
                "does not flag real code as drift");
        check("dart".equals(SandboxAutoFix.wandboxLangForExt("lib/presentation/screens/auth/profile_setup_screen.dart")),
                "wandboxLangForExt maps .dart to dart instead of sh");
        check("kt".equals(SandboxAutoFix.wandboxLangForExt("MainActivity.kt")),
                "wandboxLangForExt maps .kt to kt");
        check("swift".equals(SandboxAutoFix.wandboxLangForExt("ContentView.swift")),
                "wandboxLangForExt maps .swift to swift");
        check(WandboxCompat.isToolchainOrInfraError(0, "",
                "file=lib/a.dart · engine=Wandbox Cloud Sandbox (Keyless) · exit=500\ntimeout"),
                "detects Wandbox exit=500 in pasted errorReport string");
        check(WandboxCompat.isFlutterFile("lib/presentation/screens/auth/profile_setup_screen.dart",
                "return TextFormField(controller: _c", null),
                "detects truncated Flutter screen without imports or pubspec");

        List<String> ordered = SandboxAutoFix.prioritizeAutoFixFiles(
                Arrays.asList("response.md", "lib/core/utils/haptic_feedback.dart",
                        "lib/main.dart", "pubspec.yaml",
                        "lib/presentation/screens/auth/profile_setup_screen.dart"),
                "file=lib/presentation/screens/auth/profile_setup_screen.dart · exit=1");
        check(ordered.size() == 4, "response.md excluded from ordered auto-fix files");
        check("lib/presentation/screens/auth/profile_setup_screen.dart".equals(ordered.get(0)),
                "failing file placed first");
        check("pubspec.yaml".equals(ordered.get(1)), "manifest placed second");
        check("lib/main.dart".equals(ordered.get(2)), "entry point placed third");
    }
}
