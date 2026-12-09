package com.heroes.gpt;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Smart Provider Deduplicator & Silent Load-Balancer for HEROESGPT v16.0.0.
 *
 * Solves duplicate provider UI cards (e.g. multiple "Pollinations GPT-OSS — مجهول بلا مفتاح")
 * by:
 *  1) Normalizing and consolidating duplicate provider entries into a SINGLE clean card
 *     while merging all distinct fallback API keys (newline-separated inside `key`).
 *  2) Presenting all keyless Pollinations endpoints as ONE unified card:
 *     "Pollinations (Auto-Routing)" — Ready ✓
 *  3) Silently rotating through healthy free endpoints & multiple fallback API keys
 *     behind the scenes with per-endpoint cooldown tracking (120s on 429/error).
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class ProviderLoadBalancer {

    public static final String POLLINATIONS_DISPLAY_NAME = "Pollinations (Auto-Routing)";
    public static final String POLLINATIONS_BASE = "https://text.pollinations.ai/openai";
    public static final String POLLINATIONS_KEY_URL = "https://enter.pollinations.ai/?ref=classic";

    private static final long COOLDOWN_MS = 120_000L;
    private static final ConcurrentHashMap<String, Long> COOLDOWNS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, AtomicInteger> CURSORS = new ConcurrentHashMap<>();

    private static final List<String> POLLINATIONS_MODELS = Collections.unmodifiableList(Arrays.asList(
            "gpt-oss-20b",
            "openai-fast",
            "qwen-coder",
            "deepseek",
            "mistral",
            "claude-fast",
            "openai"
    ));

    private static final List<String> KILO_ENDPOINTS = Collections.unmodifiableList(Arrays.asList(
            "https://api.kilo.ai/api/gateway|kilo-auto/free",
            "https://ai-gateway.kilo.ai/api/v1|nvidia/nemotron-3-ultra-550b-a55b:free",
            "https://ai-gateway.kilo.ai/api/v1|baidu/ernie-5.5-flash-preview:free",
            "https://ai-gateway.kilo.ai/api/v1|nvidia/nemotron-3.5-super-vl:free"
    ));

    private static final List<String> CLOUDFLARE_MODELS = Collections.unmodifiableList(Arrays.asList(
            "glm-4.7-flash",
            "glm-5.2",
            "@cf/qwen/qwen2.5-coder-32b-instruct",
            "@cf/deepseek-ai/deepseek-r1-distill-qwen-32b",
            "@cf/meta/llama-3.3-70b-instruct-fp8-fast"
    ));

    private static final List<String> OPENCODE_MODELS = Collections.unmodifiableList(Arrays.asList(
            "big-pickle",
            "glm-5.3-flash-free",
            "deepseek-v4.1-flash-free"
    ));

    private static final List<String> QWEN_GUEST_MODELS = Collections.unmodifiableList(Arrays.asList(
            "qwen3.7-plus",
            "qwen3.8-max"
    ));

    private ProviderLoadBalancer() {}

    /** Canonical deduplication group key per provider family/host. */
    public static String groupKey(Provider p) {
        if (p == null) return "";
        String base = safeLower(p.base);
        String name = safeLower(p.name);
        String kind = safeLower(p.kind);

        if (base.contains("pollinations.ai") || name.contains("pollinations")) {
            return "family:pollinations";
        }
        if (base.contains("kilo.ai")) {
            return "family:kilo";
        }
        if ("cloudflare".equals(kind) || base.contains("playground.ai.cloudflare.com")) {
            return "family:cloudflare";
        }
        if (base.contains("opencode.ai/zen")) {
            return "family:opencode_zen";
        }
        if ("qwen_guest".equals(kind) || base.contains("chat.qwen.ai")) {
            return "family:qwen_guest";
        }
        if (base.contains("chatgpt-proxy-chi-five")) {
            return "family:heroes_proxy";
        }
        if (base.contains("api.apinex.bond")) {
            return "family:apinex";
        }
        if (base.contains("api.llm7.io")) {
            return "family:llm7";
        }
        if (base.contains("generativelanguage.googleapis.com")) {
            return "family:gemini";
        }
        if (base.contains("openrouter.ai")) {
            return "family:openrouter";
        }
        if (base.contains("api.groq.com")) {
            return "family:groq";
        }
        if (base.contains("api.cerebras.ai")) {
            return "family:cerebras";
        }
        if (base.contains("huggingface.co")) {
            return "family:huggingface";
        }
        if (base.contains("api.mistral.ai")) {
            return "family:mistral";
        }
        if (base.contains("api.cohere.ai")) {
            return "family:cohere";
        }
        if (base.contains("api.deepseek.com")) {
            return "family:deepseek";
        }
        if (base.contains("api.together.xyz")) {
            return "family:together";
        }
        if (base.contains("api.fireworks.ai")) {
            return "family:fireworks";
        }
        if (base.contains("api.deepinfra.com")) {
            return "family:deepinfra";
        }
        if (base.contains("integrate.api.nvidia.com")) {
            return "family:nvidia";
        }
        if (base.contains("api.sambanova.ai")) {
            return "family:sambanova";
        }
        if (base.contains("models.github.ai")) {
            return "family:github_models";
        }
        if (base.contains("api.bazaarlink.ai")) {
            return "family:bazaarlink";
        }
        if (base.contains("api.openai.com")) {
            return "family:openai";
        }
        if (base.contains("api.anthropic.com")) {
            return "family:anthropic";
        }
        if (base.contains("api.x.ai")) {
            return "family:xai";
        }
        if (base.contains("api.z.ai")) {
            return "family:zai";
        }
        if (base.contains("apigpt6")) {
            return "family:apigpt6";
        }
        if (base.contains("blockrun.ai")) {
            return "family:blockrun";
        }
        if (base.contains("kepler.ai.cloud.ovh.net")) {
            return "family:ovh";
        }
        if (base.contains("api.freeapikeyllm.com")) {
            return "family:freeapikeyllm";
        }
        if (!base.isEmpty()) {
            try {
                URI u = URI.create(base);
                String host = u.getHost();
                int port = u.getPort();
                if (host != null && !host.isEmpty()) {
                    return "host:" + host.toLowerCase(Locale.US) + (port > 0 ? ":" + port : "") + "|" + kind;
                }
            } catch (Exception ignored) {}
            return "base:" + base + "|" + kind;
        }
        return "custom:" + (p.id != null ? p.id : name);
    }

    /**
     * Exact storage deduplication: collapses ALL duplicate/same-family provider entries
     * while preserving user-selected models when explicitly activated AND merging every
     * unique non-empty API key (newline-separated) into the single consolidated entry!
     */
    public static List<Provider> deduplicateAndConsolidate(List<Provider> raw) {
        if (raw == null || raw.isEmpty()) return new ArrayList<>();
        Map<String, Provider> merged = new LinkedHashMap<>();
        Map<String, LinkedHashSet<String>> keysByGroup = new LinkedHashMap<>();

        for (Provider item : raw) {
            if (item == null) continue;
            // Keep explicit nexus_ catalog pins only when they aren't duplicates of exact same base+model;
            // for Pollinations / provider cards, collapse every keyless clone into ONE unified card.
            String gk = groupKey(item);
            LinkedHashSet<String> keySet = keysByGroup.get(gk);
            if (keySet == null) {
                keySet = new LinkedHashSet<>();
                keysByGroup.put(gk, keySet);
            }
            for (String k : splitKeys(item.key)) {
                if (!isPlaceholderKey(k)) keySet.add(k);
            }

            Provider existing = merged.get(gk);
            if (existing == null) {
                Provider copy = copyOf(item);
                normalizeUnifiedLabel(gk, copy);
                merged.put(gk, copy);
            } else {
                // Keep enabled if any duplicate was enabled
                if (item.enabled) existing.enabled = true;
                if (item.noKeyNeeded) existing.noKeyNeeded = true;
                if ((existing.keyUrl == null || existing.keyUrl.trim().isEmpty())
                        && item.keyUrl != null && !item.keyUrl.trim().isEmpty()) {
                    existing.keyUrl = item.keyUrl.trim();
                }
                if ((existing.model == null || existing.model.trim().isEmpty())
                        && item.model != null && !item.model.trim().isEmpty()) {
                    existing.model = item.model.trim();
                }
                if ((existing.base == null || existing.base.trim().isEmpty())
                        && item.base != null && !item.base.trim().isEmpty()) {
                    existing.base = item.base.trim();
                }
                // Preserve preferred stable id if item was an explicit user-selected pin
                if (item.id != null && item.id.startsWith("nexus_") && (existing.id == null || !existing.id.startsWith("nexus_"))) {
                    existing.id = item.id;
                }
            }
        }

        List<Provider> out = new ArrayList<>(merged.size());
        for (Map.Entry<String, Provider> e : merged.entrySet()) {
            String gk = e.getKey();
            Provider p = e.getValue();
            LinkedHashSet<String> ks = keysByGroup.get(gk);
            if (ks != null && !ks.isEmpty()) {
                p.key = joinKeys(ks);
            } else if ("family:llm7".equals(gk)) {
                p.key = "unused";
                p.noKeyNeeded = true;
            } else if ("family:opencode_zen".equals(gk)) {
                p.key = "public";
                p.noKeyNeeded = true;
            }
            normalizeUnifiedLabel(gk, p);
            out.add(p);
        }
        return out;
    }

    /** Adds or merges a new API key into a provider without creating duplicate cards. */
    public static boolean mergeKeyInto(Provider target, String newKey) {
        if (target == null || newKey == null) return false;
        String clean = newKey.trim();
        if (clean.isEmpty()) return false;
        LinkedHashSet<String> ks = new LinkedHashSet<>();
        for (String existing : splitKeys(target.key)) {
            if (!isPlaceholderKey(existing)) ks.add(existing);
        }
        boolean added = ks.add(clean);
        target.key = joinKeys(ks);
        target.enabled = true;
        return added;
    }

    /** Counts how many distinct real API keys are configured inside a consolidated provider. */
    public static int keyCount(Provider p) {
        if (p == null) return 0;
        int n = 0;
        for (String k : splitKeys(p.key)) {
            if (!isPlaceholderKey(k)) n++;
        }
        return n;
    }

    /** Counts how many silent auto-routing endpoints back this provider card. */
    public static int endpointPoolSize(Provider p) {
        String gk = groupKey(p);
        switch (gk) {
            case "family:pollinations": return POLLINATIONS_MODELS.size();
            case "family:kilo": return KILO_ENDPOINTS.size();
            case "family:cloudflare": return CLOUDFLARE_MODELS.size();
            case "family:opencode_zen": return OPENCODE_MODELS.size();
            case "family:qwen_guest": return QWEN_GUEST_MODELS.size();
            default: return Math.max(1, keyCount(p));
        }
    }

    /** Clean, human-friendly subtitle/status line for `ProvidersActivity`. */
    public static String statusBadge(Provider p) {
        int keys = keyCount(p);
        int pool = endpointPoolSize(p);
        String gk = groupKey(p);
        if ("family:pollinations".equals(gk)) {
            if (keys > 1) return "Ready ✓ · Auto-Routing (" + pool + " endpoints · " + keys + " keys)";
            if (keys == 1) return "Ready ✓ · Auto-Routing (" + pool + " endpoints · Key ✓)";
            return "Ready ✓ · Auto-Routing (" + pool + " free endpoints)";
        }
        if (p.noKeyNeeded && pool > 1) {
            return "Ready ✓ · Auto-Routing (" + pool + " endpoints"
                    + (keys > 0 ? " · " + keys + " key" + (keys > 1 ? "s" : "") : "") + ")";
        }
        if (p.noKeyNeeded) {
            return keys > 0 ? "Ready ✓ · Free + " + keys + " key" + (keys > 1 ? "s" : "") : "Ready ✓ · Keyless";
        }
        if (keys > 1) {
            return "Ready ✓ · Rotating " + keys + " fallback keys";
        }
        if (keys == 1) {
            return "Ready ✓ · Key active";
        }
        return "Needs API key";
    }

    /** Resolve a key pool without changing the explicit relay model. */
    public static Provider resolveExactForCall(Provider p) {
        if (p == null) return null;
        Provider resolved = copyOf(p);
        List<String> keys = new ArrayList<>();
        for (String k : splitKeys(p.key)) if (!isPlaceholderKey(k)) keys.add(k);
        if (!keys.isEmpty()) resolved.key = pickHealthy(groupKey(p) + ":key", keys);
        return resolved;
    }

    /** Returns an immutable clone of `p` resolved to the next healthy endpoint & API key. */
    public static Provider resolveForCall(Provider p) {
        if (p == null) return null;
        Provider resolved = resolveExactForCall(p);
        String gk = groupKey(p);

        // 2) Rotate free keyless model pools silently for consolidated auto-routing cards
        boolean isPollinations = "family:pollinations".equals(gk);
        boolean autoLabel = p.name != null && (p.name.contains("Auto-Routing") || isPollinations);
        if (isPollinations && (autoLabel || p.model == null || p.model.isEmpty() || "gpt-oss-20b".equals(p.model))) {
            resolved.base = POLLINATIONS_BASE;
            resolved.model = pickHealthy("pool:pollinations", POLLINATIONS_MODELS);
        } else if ("family:kilo".equals(gk) && p.name != null && p.name.contains("Auto-Routing")) {
            String pick = pickHealthy("pool:kilo", KILO_ENDPOINTS);
            int sep = pick.indexOf('|');
            if (sep > 0) {
                resolved.base = pick.substring(0, sep);
                resolved.model = pick.substring(sep + 1);
            }
        } else if ("family:cloudflare".equals(gk) && p.name != null && p.name.contains("Auto-Routing")) {
            resolved.model = pickHealthy("pool:cloudflare", CLOUDFLARE_MODELS);
            resolved.kind = "cloudflare";
        } else if ("family:opencode_zen".equals(gk) && p.name != null && p.name.contains("Auto-Routing")) {
            resolved.model = pickHealthy("pool:opencode", OPENCODE_MODELS);
            if (resolved.key == null || resolved.key.trim().isEmpty()) resolved.key = "public";
        } else if ("family:qwen_guest".equals(gk) && p.name != null && p.name.contains("Auto-Routing")) {
            resolved.model = pickHealthy("pool:qwen", QWEN_GUEST_MODELS);
            resolved.kind = "qwen_guest";
        }
        return resolved;
    }

    /** Records a successful call so an endpoint/key stays immediately eligible. */
    public static void recordSuccess(Provider resolved) {
        if (resolved == null) return;
        COOLDOWNS.remove(endpointId(resolved));
        if (resolved.key != null && !isPlaceholderKey(resolved.key)) {
            COOLDOWNS.remove(groupKey(resolved) + ":key|" + resolved.key.trim());
        }
    }

    /** Records a failed/rate-limited call and applies a temporary silent cooldown. */
    public static void recordFailure(Provider resolved) {
        if (resolved == null) return;
        long until = System.currentTimeMillis() + COOLDOWN_MS;
        COOLDOWNS.put(endpointId(resolved), until);
        if (resolved.key != null && !isPlaceholderKey(resolved.key)) {
            COOLDOWNS.put(groupKey(resolved) + ":key|" + resolved.key.trim(), until);
        }
    }

    private static String pickHealthy(String poolKey, List<String> candidates) {
        if (candidates.isEmpty()) return "";
        if (candidates.size() == 1) return candidates.get(0);
        AtomicInteger cursor = CURSORS.get(poolKey);
        if (cursor == null) {
            AtomicInteger created = new AtomicInteger(0);
            AtomicInteger prev = CURSORS.putIfAbsent(poolKey, created);
            cursor = prev != null ? prev : created;
        }
        int start = Math.floorMod(cursor.getAndIncrement(), candidates.size());
        long now = System.currentTimeMillis();
        for (int i = 0; i < candidates.size(); i++) {
            String item = candidates.get((start + i) % candidates.size());
            Long until = COOLDOWNS.get(poolKey + "|" + item);
            if (until == null || until <= now) return item;
        }
        return candidates.get(start);
    }

    private static String endpointId(Provider p) {
        String gk = groupKey(p);
        String m = p.model == null ? "" : p.model.trim();
        if ("family:pollinations".equals(gk)) return "pool:pollinations|" + m;
        if ("family:kilo".equals(gk)) return "pool:kilo|" + (p.base == null ? "" : p.base.trim()) + "|" + m;
        if ("family:cloudflare".equals(gk)) return "pool:cloudflare|" + m;
        if ("family:opencode_zen".equals(gk)) return "pool:opencode|" + m;
        if ("family:qwen_guest".equals(gk)) return "pool:qwen|" + m;
        return gk + "|" + m;
    }

    private static void normalizeUnifiedLabel(String gk, Provider p) {
        switch (gk) {
            case "family:pollinations":
                p.name = POLLINATIONS_DISPLAY_NAME;
                p.base = POLLINATIONS_BASE;
                if (p.model == null || p.model.trim().isEmpty()) p.model = "gpt-oss-20b";
                p.noKeyNeeded = true;
                if (p.keyUrl == null || p.keyUrl.trim().isEmpty()) p.keyUrl = POLLINATIONS_KEY_URL;
                break;
            case "family:kilo":
                if (p.name == null || p.name.isEmpty() || p.name.contains("Kilo")) {
                    p.name = "Kilo Gateway (Auto-Routing)";
                }
                p.noKeyNeeded = true;
                break;
            case "family:cloudflare":
                p.name = "HEROES Cloudflare (Auto-Routing)";
                p.kind = "cloudflare";
                p.noKeyNeeded = true;
                break;
            case "family:opencode_zen":
                p.name = "OpenCode Zen (Auto-Routing)";
                p.noKeyNeeded = true;
                if (p.keyUrl == null || p.keyUrl.trim().isEmpty()) p.keyUrl = "https://opencode.ai/auth";
                break;
            case "family:qwen_guest":
                p.name = "Qwen Guest (Auto-Routing)";
                p.kind = "qwen_guest";
                p.noKeyNeeded = true;
                break;
            case "family:llm7":
                p.name = "LLM7.io (Auto-Routing)";
                p.noKeyNeeded = true;
                if (p.keyUrl == null || p.keyUrl.trim().isEmpty()) p.keyUrl = "https://llm7.io";
                break;
            case "family:heroes_proxy":
                p.name = "Heroes Free GPT (Auto-Routing)";
                p.noKeyNeeded = true;
                break;
            default:
                break;
        }
    }

    public static List<String> splitKeys(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        String[] parts = raw.split("[\\r\\n,;]+");
        for (String part : parts) {
            String t = part.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    private static String joinKeys(Set<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(k);
        }
        return sb.toString();
    }

    private static boolean isPlaceholderKey(String k) {
        if (k == null) return true;
        String lo = k.trim().toLowerCase(Locale.US);
        return lo.isEmpty() || "unused".equals(lo) || "public".equals(lo)
                || "free".equals(lo) || "ollama".equals(lo) || "local".equals(lo);
    }

    private static String safeLower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.US);
    }

    public static Provider copyOf(Provider s) {
        Provider c = new Provider();
        c.id = s.id;
        c.name = s.name;
        c.base = s.base;
        c.model = s.model;
        c.key = s.key == null ? "" : s.key;
        c.enabled = s.enabled;
        c.noKeyNeeded = s.noKeyNeeded;
        c.keyUrl = s.keyUrl == null ? "" : s.keyUrl;
        c.kind = (s.kind == null || s.kind.isEmpty()) ? "openai" : s.kind;
        return c;
    }
}
