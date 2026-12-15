package com.heroes.gpt;

import android.content.Context;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Silent Background System Integration for HEROESGPT v16.0.0.
 *
 * Runs HEROES HUB (Harness runtime / 130-repo Source Vault) and HEROES Core Tools (OMEGA
 * stack advisor, web research, static verifier) completely autonomously in the background
 * with ZERO visible UI buttons cluttering the user's workspace.
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class HeroesBackgroundEngine {

    private static final AtomicBoolean WARMED = new AtomicBoolean(false);
    private static volatile boolean hubReady = false;
    private static volatile boolean warmupFinished = false;
    private static volatile boolean coreToolsReady = false;
    private static volatile int indexedRepos = 0;

    private HeroesBackgroundEngine() {}

    /** Quietly warms up background systems off the UI thread during app startup. */
    public static void warmUpAsync(Context ctx) {
        if (ctx == null || !WARMED.compareAndSet(false, true)) return;
        final Context app = ctx.getApplicationContext();
        Thread t = new Thread(() -> {
            try {
                // 1) Deduplicate & normalize provider pool silently on boot
                Stores.ensureRecommendedFreeProviders(app);
                NexusCatalog.ensureCoreProviders(app);
                // 2) Pre-warm Source Vault / Harness index quietly (no UI)
                try {
                    indexedRepos = SourceFiles.repoProjects(app).length();
                    hubReady = indexedRepos > 0;
                } catch (Throwable ignored) {
                    hubReady = false;
                }
                // 3) Pre-warm OMEGA Core Tools stack engine
                try {
                    OmegaInternalTools.recommendStack("healthcheck");
                    coreToolsReady = true;
                } catch (Throwable ignored) {
                    coreToolsReady = false;
                }
                // 4) Pre-warm HEROES local backend store silently
                try {
                    TitanStore.init(app);
                } catch (Throwable ignored) { }
            } catch (Throwable ignored) {
                // Status below distinguishes failed initialization from an ongoing warmup.
            } finally {
                warmupFinished = true;
            }
        }, "heroes-bg-core");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        t.start();
    }

    /**
     * Silently enriches any user prompt with Harness Vault architectural references
     * and OMEGA stack guidance when helpful — never interrupts the user flow.
     */
    public static String silentSystemHint(Context ctx, String userPrompt) {
        if (ctx == null || userPrompt == null || userPrompt.trim().length() < 12) return "";
        StringBuilder sb = new StringBuilder();
        try {
            String vault = OmegaInternalTools.searchVaultHints(ctx, userPrompt);
            if (vault != null && !vault.isEmpty()) {
                sb.append("\n[Background Harness Vault]: ").append(vault);
            }
            if (HeroesAgentsEngine.isBuildOrAppPrompt(userPrompt)) {
                OmegaInternalTools.StackPlan plan = OmegaInternalTools.recommendStack(userPrompt);
                if (plan != null && plan.labelAr != null && !plan.labelAr.isEmpty()) {
                    sb.append("\n[Background Core Tools Stack]: ").append(plan.labelAr);
                }
            }
            String mem = StudioCoreEngine.memoryContextHint(ctx);
            if (mem != null && !mem.isEmpty()) {
                sb.append("\n[Smart Context Memory]: ").append(mem);
            }
        } catch (Throwable ignored) {}
        return sb.toString();
    }

    /** Compact status text shown inside the Settings sheet's read-only system footer. */
    public static String statusSummary() {
        return "HEROES Backend (" + HeroesBackendService.statusLine() + ") · Studio Core · Agent Heroes (10) · Keyless Search ("
                + SearchEngines.keylessCount() + ") · Hub ("
                + (hubReady ? indexedRepos + " projects" : (warmupFinished ? "Unavailable" : "Warming")) + ")";
    }
}
