package com.heroes.gpt;

import android.content.Context;
import android.text.Html;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HEROESGPT v18.0.0 — Advanced Unified Keyless Multi-Engine Search Aggregator.
 * <p>
 * Integrates <b>12 TRUE 100% KEYLESS, FREE, FAST SEARCH ENGINES</b> (zero API key required!)
 * running <b>concurrently in parallel</b> with URL deduplication, multi-engine consensus
 * relevance ranking, smart intent categories, Arabic/English Wikipedia auto-routing,
 * per-engine latency reporting, and 5-minute TTL caching:
 * <ol>
 *   <li>DuckDuckGo (Instant Answer API + Lite HTML fallback)</li>
 *   <li>SearXNG (Public Meta-Search JSON cluster + optional custom URL)</li>
 *   <li>Wikipedia (Auto Arabic + English live encyclopedic API)</li>
 *   <li>Wikidata (Structured Entity Knowledge Graph)</li>
 *   <li>GitHub (Public Repositories &amp; Open-Source Search)</li>
 *   <li>StackOverflow (Stack Exchange Q&amp;A with vote scores)</li>
 *   <li>arXiv (AI &amp; Scientific Research Papers Atom API)</li>
 *   <li>Hacker News (Algolia Live Tech Community Search)</li>
 *   <li>Reddit (Public Live Discussions JSON Search)</li>
 *   <li>Crossref (DOI Scientific Publications Search)</li>
 *   <li>Open Library (Books &amp; Technical Literature)</li>
 *   <li>npm Registry (JavaScript / TypeScript Packages Search)</li>
 * </ol>
 * Plus retains all 7 optional API-key engines (Brave, Serper, Tavily, Google CSE, Bing, Exa, Perplexity)
 * when the user configures keys — <b>19 engines total</b>!
 */
public final class SearchEngines {

    /** Canonical search result item (backwards-compatible with BuddyMcpServer / OmegaInternalTools / ConsoleActivity). */
    public static final class Result {
        public String title = "";
        public String url = "";
        public String snippet = "";
        public String engine = "";
    }

    public static final class EngineMeta {
        public final String id;
        public final String name;
        public final String nameAr;
        public final String keyId;      // "" = 100% keyless & free
        public final String category;   // all, web, code, science, knowledge, community
        public final int accentColor;
        public final String desc;

        public EngineMeta(String id, String name, String nameAr, String keyId,
                          String category, int accentColor, String desc) {
            this.id = id;
            this.name = name;
            this.nameAr = nameAr;
            this.keyId = keyId;
            this.category = category;
            this.accentColor = accentColor;
            this.desc = desc;
        }

        public boolean isKeyless() {
            return keyId == null || keyId.isEmpty();
        }
    }

    public static final EngineMeta[] ALL = new EngineMeta[]{
            new EngineMeta("all",           "All Keyless",   "الكل (مجاني)",  "", "all",       0xFFD77757, "Parallel keyless aggregation across top engines"),
            new EngineMeta("duckduckgo",    "DuckDuckGo",    "دك دك غو",      "", "web",       0xFFDE5833, "Web instant answers + lite web index (free)"),
            new EngineMeta("searxng",       "SearXNG",       "سيركس ميتا",    "", "web",       0xFF38BDF8, "Public meta-search cluster (Google/Bing/DDG)"),
            new EngineMeta("wikipedia",     "Wikipedia",     "ويكيبيديا",     "", "knowledge", 0xFFF2B880, "Arabic & English live encyclopedia"),
            new EngineMeta("github",        "GitHub",        "غيت هاب",       "", "code",      0xFF818CF8, "Open-source repositories & live stars"),
            new EngineMeta("stackoverflow", "StackOverflow", "ستاك أوفرفلو",  "", "code",      0xFFF97316, "Verified developer Q&A and solutions"),
            new EngineMeta("hackernews",    "Hacker News",   "هاكر نيوز",     "", "community", 0xFFFB923C, "Algolia instant tech & startup index"),
            new EngineMeta("arxiv",         "arXiv",         "أركايف",        "", "science",   0xFFC084FC, "AI, CS & Physics research papers"),
            new EngineMeta("reddit",        "Reddit",        "ريديت",         "", "community", 0xFFFB7185, "Live community discussions & threads"),
            new EngineMeta("wikidata",      "Wikidata",      "ويكي بيانات",   "", "knowledge", 0xFF34D399, "Structured world knowledge graph"),
            new EngineMeta("crossref",      "Crossref",      "كروس ريف",      "", "science",   0xFF67E8F9, "Peer-reviewed scholarly DOI index"),
            new EngineMeta("openlibrary",   "Open Library",  "المكتبة الحرة", "", "knowledge", 0xFFA78BFA, "Books, textbooks & references"),
            new EngineMeta("npm",           "npm Packages",  "حزم npm",       "", "code",      0xFFEF4444, "JavaScript & TypeScript registry"),
            // Optional API-key engines (auto-included when user adds keys)
            new EngineMeta("brave",         "Brave",         "بريف",          "brave",      "web", 0xFFFB542B, "Brave Search API"),
            new EngineMeta("serper",        "Google Serper", "سيربر",         "serper",     "web", 0xFF60A5FA, "Google Search via Serper.dev"),
            new EngineMeta("tavily",        "Tavily AI",     "تافيلي",        "tavily",     "web", 0xFF22D3EE, "AI research snippets"),
            new EngineMeta("google_cse",    "Google CSE",    "غوغل مخصص",     "google_cse", "web", 0xFF3B82F6, "Google Custom Search JSON"),
            new EngineMeta("bing",          "Bing",          "بينغ",          "bing",       "web", 0xFF06B6D4, "Microsoft Bing Web Search"),
            new EngineMeta("exa",           "Exa Neural",    "إكسا",          "exa",        "web", 0xFF8B5CF6, "Neural semantic web search"),
            new EngineMeta("perplexity",    "Perplexity",    "بيربلكستي",     "perplexity", "web", 0xFF14B8A6, "Cited live AI answer")
    };

    /** Resilient public SearXNG JSON endpoints rotated automatically with zero API key needed. */
    private static final String[] SEARXNG_PUBLIC_INSTANCES = {
            "https://searx.be",
            "https://search.ononoki.org",
            "https://searx.tiekoetter.com",
            "https://priv.au"
    };

    public static final class SearchResponse {
        public String query;
        public String engineId;
        public long elapsedMs;
        public boolean fromCache;
        public final List<Result> results = new ArrayList<>();
        public final List<String> enginesSucceeded = new ArrayList<>();
        public final List<String> notes = new ArrayList<>();

        public String toPromptContext(int maxItems) {
            StringBuilder sb = new StringBuilder();
            int n = Math.min(maxItems, results.size());
            for (int i = 0; i < n; i++) {
                Result r = results.get(i);
                sb.append("[").append(i + 1).append("] (").append(r.engine).append(") ")
                        .append(r.title).append("\n")
                        .append(r.snippet == null ? "" : r.snippet).append("\n")
                        .append(r.url).append("\n\n");
            }
            return sb.toString().trim();
        }
    }

    private static final class CacheEntry {
        final long ts;
        final SearchResponse resp;
        CacheEntry(SearchResponse r) { this.ts = System.currentTimeMillis(); this.resp = r; }
    }

    private static final long CACHE_TTL_MS = 5 * 60 * 1000L;
    private static final Map<String, CacheEntry> CACHE = new LinkedHashMap<String, CacheEntry>(48, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
            return size() > 48;
        }
    };

    private static final ExecutorService POOL = Executors.newFixedThreadPool(8, r -> {
        Thread t = new Thread(r, "heroes-search");
        t.setDaemon(true);
        return t;
    });

    private SearchEngines() {}

    public static boolean isConfigured(Context c, EngineMeta m) {
        if (m == null) return false;
        if (m.isKeyless()) return true;
        if ("google_cse".equals(m.id)) {
            return !KeyConfig.key(c, "google_cse").isEmpty() && !KeyConfig.key(c, "google_cx").isEmpty();
        }
        return !KeyConfig.key(c, m.keyId).isEmpty();
    }

    public static int keylessCount() {
        int n = 0;
        for (EngineMeta m : ALL) if (!"all".equals(m.id) && m.isKeyless()) n++;
        return n;
    }

    public static int configuredCount(Context c) {
        int n = 0;
        for (EngineMeta m : ALL) if (!"all".equals(m.id) && isConfigured(c, m)) n++;
        return n;
    }

    public static int accentForEngineName(String engineName) {
        if (engineName == null) return 0xFFD77757;
        String lo = engineName.toLowerCase(Locale.ROOT);
        for (EngineMeta m : ALL) {
            if (lo.contains(m.id) || lo.contains(m.name.toLowerCase(Locale.ROOT))) {
                return m.accentColor;
            }
        }
        if (lo.contains("wiki")) return 0xFFF2B880;
        if (lo.contains("stack")) return 0xFFF97316;
        if (lo.contains("hacker") || lo.contains("hn")) return 0xFFFB923C;
        return 0xFF67E8F9;
    }

    public static boolean isReady(Context c, String engineId) {
        if (engineId == null || "all".equals(engineId)) return true;
        for (EngineMeta m : ALL) {
            if (m.id.equals(engineId)) return isConfigured(c, m);
        }
        return true;
    }

    public static String labelOf(String engineId) {
        return prettyName(engineId == null ? "all" : engineId);
    }

    /** Backwards-compatible entry point returning ranked {@link Result} list. */
    public static List<Result> search(Context c, String engineId, String query) {
        return searchDetailed(c, engineId, query).results;
    }

    /** Full parallel multi-engine search returning results, elapsed time, cache flag & engine telemetry. */
    public static SearchResponse searchDetailed(Context c, String engineId, String query) {
        String id = (engineId == null || engineId.trim().isEmpty()) ? "all" : engineId.trim().toLowerCase(Locale.ROOT);
        String q = query == null ? "" : query.trim();
        long t0 = System.currentTimeMillis();

        SearchResponse empty = new SearchResponse();
        empty.query = q;
        empty.engineId = id;
        if (q.isEmpty()) return empty;

        String cacheKey = id + "|" + q.toLowerCase(Locale.ROOT);
        synchronized (CACHE) {
            CacheEntry ce = CACHE.get(cacheKey);
            if (ce != null && (System.currentTimeMillis() - ce.ts) < CACHE_TTL_MS) {
                ce.resp.fromCache = true;
                return ce.resp;
            }
        }

        SearchResponse resp = "all".equals(id) ? searchAllParallel(c, q) : searchSingle(c, id, q);
        resp.query = q;
        resp.engineId = id;
        resp.elapsedMs = Math.max(1L, System.currentTimeMillis() - t0);
        resp.fromCache = false;

        if (!resp.results.isEmpty()) {
            synchronized (CACHE) { CACHE.put(cacheKey, new CacheEntry(resp)); }
        }
        return resp;
    }

    /** Executes smartly selected keyless (+ any configured keyed) engines concurrently! */
    private static SearchResponse searchAllParallel(Context c, String q) {
        SearchResponse out = new SearchResponse();
        String lo = q.toLowerCase(Locale.ROOT);
        boolean isCodeQuery = containsAny(lo, "code", "java", "python", "kotlin", "android", "react", "html",
                "css", "js", "javascript", "typescript", "api", "bug", "error", "exception", "github", "repo",
                "npm", "library", "sdk", "git", "sql", "docker", "flutter", "برمج", "كود", "خطأ", "تطبيق", "مكتبة");
        boolean isScienceQuery = containsAny(lo, "paper", "arxiv", "study", "research", "quantum", "neural",
                "transformer", "llm", "physics", "biology", "algorithm", "math", "theorem", "doi",
                "بحث علمي", "دراسة", "ورقة", "فيزياء", "رياضيات", "خوارزمية");

        // Core keyless roster run simultaneously (7-9 engines in parallel -> fast & comprehensive!)
        List<String> targets = new ArrayList<>();
        targets.add("duckduckgo");
        targets.add("wikipedia");
        targets.add("searxng");
        targets.add("hackernews");
        targets.add("github");
        targets.add("wikidata");
        if (isCodeQuery) {
            targets.add("stackoverflow");
            targets.add("npm");
        } else if (isScienceQuery) {
            targets.add("arxiv");
            targets.add("crossref");
        } else {
            targets.add("reddit");
            targets.add("stackoverflow");
            targets.add("openlibrary");
        }
        // Automatically include any optional keyed engine if user configured keys
        for (EngineMeta m : ALL) {
            if (!m.isKeyless() && isConfigured(c, m)) targets.add(m.id);
        }

        final Map<String, Future<List<Result>>> futures = new LinkedHashMap<>();
        for (final String engId : targets) {
            futures.put(engId, POOL.submit((Callable<List<Result>>) () -> runEngine(c, engId, q)));
        }

        // Deduplicate & compute multi-engine consensus + relevance score
        Map<String, Result> byUrl = new LinkedHashMap<>();
        Map<String, Integer> scores = new LinkedHashMap<>();
        String[] terms = q.toLowerCase(Locale.ROOT).split("\\s+");

        long deadline = System.currentTimeMillis() + 8500L;
        for (Map.Entry<String, Future<List<Result>>> entry : futures.entrySet()) {
            String engId = entry.getKey();
            long left = Math.max(250L, deadline - System.currentTimeMillis());
            try {
                List<Result> got = entry.getValue().get(left, TimeUnit.MILLISECONDS);
                if (got != null && !got.isEmpty()) {
                    out.enginesSucceeded.add(prettyName(engId));
                    int rankBonus = 28;
                    for (Result r : got) {
                        if (r == null || r.url == null || r.url.trim().isEmpty()) continue;
                        String norm = normalizeUrl(r.url);
                        int itemScore = scoreResult(r, terms, rankBonus);
                        rankBonus = Math.max(4, rankBonus - 4);
                        Result existing = byUrl.get(norm);
                        if (existing == null) {
                            byUrl.put(norm, r);
                            scores.put(norm, itemScore);
                        } else {
                            // Consensus boost when 2+ search engines agree on the same URL!
                            scores.put(norm, scores.get(norm) + 25);
                            if (existing.snippet == null || (r.snippet != null && r.snippet.length() > existing.snippet.length())) {
                                existing.snippet = r.snippet;
                            }
                            if (!existing.engine.contains(r.engine)) {
                                existing.engine = existing.engine + " + " + r.engine;
                            }
                        }
                    }
                }
            } catch (Exception ex) {
                entry.getValue().cancel(true);
                out.notes.add(engId + ": " + shortErr(ex));
            }
        }

        List<Map.Entry<String, Result>> ranked = new ArrayList<>(byUrl.entrySet());
        Collections.sort(ranked, (a, b) -> Integer.compare(
                scores.containsKey(b.getKey()) ? scores.get(b.getKey()) : 0,
                scores.containsKey(a.getKey()) ? scores.get(a.getKey()) : 0));

        int cap = Math.min(36, ranked.size());
        for (int i = 0; i < cap; i++) out.results.add(ranked.get(i).getValue());
        return out;
    }

    private static SearchResponse searchSingle(Context c, String id, String q) {
        SearchResponse out = new SearchResponse();
        try {
            List<Result> list = runEngine(c, id, q);
            if (list != null) out.results.addAll(list);
            if (!out.results.isEmpty()) out.enginesSucceeded.add(prettyName(id));
        } catch (Exception ex) {
            out.notes.add(id + ": " + shortErr(ex));
        }
        return out;
    }

    private static List<Result> runEngine(Context c, String id, String q) throws Exception {
        switch (id) {
            case "duckduckgo":    return duckDuckGo(q);
            case "searxng":       return searxng(c, q);
            case "wikipedia":     return wikipedia(q);
            case "wikidata":      return wikidata(q);
            case "github":        return githubRepos(q);
            case "stackoverflow": return stackOverflow(q);
            case "arxiv":         return arxiv(q);
            case "hackernews":    return hackerNews(q);
            case "reddit":        return reddit(q);
            case "crossref":      return crossref(q);
            case "openlibrary":   return openLibrary(q);
            case "npm":           return npmPackages(q);
            // Optional API-key engines
            case "brave":         return brave(c, q);
            case "serper":        return serper(c, q);
            case "tavily":        return tavily(c, q);
            case "google_cse":    return googleCse(c, q);
            case "bing":          return bing(c, q);
            case "exa":           return exa(c, q);
            case "perplexity":    return perplexity(c, q);
            default:              return duckDuckGo(q);
        }
    }

    // ==================== 12 KEYLESS FREE ENGINES ====================

    private static List<Result> duckDuckGo(String q) throws Exception {
        List<Result> out = new ArrayList<>();
        String enc = URLEncoder.encode(q, "UTF-8");
        try {
            String api = "https://api.duckduckgo.com/?q=" + enc + "&format=json&no_redirect=1&no_html=1&skip_disambig=1";
            JSONObject j = new JSONObject(httpGet(api, null, 5500));
            String abs = j.optString("AbstractText", "").trim();
            String absUrl = j.optString("AbstractURL", "").trim();
            String head = j.optString("Heading", "").trim();
            if (!abs.isEmpty() && !absUrl.isEmpty()) {
                Result r = new Result();
                r.title = head.isEmpty() ? q : head;
                r.url = absUrl;
                r.snippet = abs;
                r.engine = "DuckDuckGo";
                out.add(r);
            }
            JSONArray rel = j.optJSONArray("RelatedTopics");
            if (rel != null) {
                for (int i = 0; i < rel.length() && out.size() < 7; i++) {
                    JSONObject item = rel.optJSONObject(i);
                    if (item == null) continue;
                    String text = item.optString("Text", "").trim();
                    String url = item.optString("FirstURL", "").trim();
                    if (!text.isEmpty() && !url.isEmpty()) {
                        Result r = new Result();
                        int dash = text.indexOf(" - ");
                        r.title = dash > 0 && dash < 90 ? text.substring(0, dash) : truncate(text, 80);
                        r.url = url;
                        r.snippet = text;
                        r.engine = "DuckDuckGo";
                        out.add(r);
                    }
                }
            }
        } catch (Throwable ignored) {}

        // HTML Lite fallback for fresh general web queries
        if (out.size() < 3) {
            try {
                String html = httpGet("https://html.duckduckgo.com/html/?q=" + enc,
                        new String[][]{
                                {"User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"},
                                {"Accept", "text/html"}
                        }, 6000);
                Pattern pat = Pattern.compile(
                        "<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>[\\s\\S]{0,600}?class=\"result__snippet\"[^>]*>(.*?)</(?:a|div|span)>",
                        Pattern.CASE_INSENSITIVE);
                Matcher m = pat.matcher(html);
                while (m.find() && out.size() < 8) {
                    String href = m.group(1);
                    if (href.contains("uddg=")) {
                        int u = href.indexOf("uddg=") + 5;
                        int amp = href.indexOf('&', u);
                        href = java.net.URLDecoder.decode(amp > 0 ? href.substring(u, amp) : href.substring(u), "UTF-8");
                    }
                    if (!href.startsWith("http")) continue;
                    Result r = new Result();
                    r.title = stripHtml(m.group(2));
                    r.url = href;
                    r.snippet = stripHtml(m.group(3));
                    r.engine = "DuckDuckGo";
                    if (!r.title.isEmpty()) out.add(r);
                }
            } catch (Throwable ignored) {}
        }
        return out;
    }

    /** 100% keyless SearXNG: uses custom searxng_url if configured, else rotates public JSON instances. */
    private static List<Result> searxng(Context c, String q) throws Exception {
        List<String> bases = new ArrayList<>();
        String custom = KeyConfig.key(c, "searxng_url");
        if (!custom.isEmpty()) bases.add(custom.endsWith("/") ? custom.substring(0, custom.length() - 1) : custom);
        Collections.addAll(bases, SEARXNG_PUBLIC_INSTANCES);

        String enc = URLEncoder.encode(q, "UTF-8");
        Exception lastErr = null;
        for (int b = 0; b < Math.min(3, bases.size()); b++) {
            String base = bases.get(b);
            try {
                String url = base + "/search?q=" + enc + "&format=json&language=auto";
                String raw = httpGet(url, new String[][]{
                        {"User-Agent", "Mozilla/5.0 (compatible; HeroesGPT/18.0)"},
                        {"Accept", "application/json"}
                }, 4200);
                if (!raw.trim().startsWith("{")) continue;
                JSONArray arr = new JSONObject(raw).optJSONArray("results");
                if (arr == null || arr.length() == 0) continue;
                List<Result> out = new ArrayList<>();
                for (int i = 0; i < arr.length() && out.size() < 8; i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    Result r = new Result();
                    r.title = stripHtml(o.optString("title", ""));
                    r.url = o.optString("url", "");
                    r.snippet = stripHtml(o.optString("content", ""));
                    String sub = o.optString("engine", "");
                    r.engine = sub.isEmpty() ? "SearXNG" : ("SearXNG · " + sub);
                    if (!r.url.isEmpty() && !r.title.isEmpty()) out.add(r);
                }
                if (!out.isEmpty()) return out;
            } catch (Exception ex) {
                lastErr = ex;
            }
        }
        if (lastErr != null) throw lastErr;
        return new ArrayList<>();
    }

    /** Keyless Wikipedia API — automatically routes Arabic queries to ar.wikipedia.org! */
    private static List<Result> wikipedia(String q) throws Exception {
        boolean hasArabic = q.matches(".*[\\u0600-\\u06FF].*");
        String lang = hasArabic ? "ar" : "en";
        List<Result> out = queryWikiLang(lang, q, 6);
        if (hasArabic && out.size() < 3) {
            out.addAll(queryWikiLang("en", q, 3));
        }
        return out;
    }

    private static List<Result> queryWikiLang(String lang, String q, int limit) throws Exception {
        String url = "https://" + lang + ".wikipedia.org/w/api.php?action=query&list=search&srsearch="
                + URLEncoder.encode(q, "UTF-8")
                + "&srlimit=" + limit + "&format=json&utf8=1";
        JSONObject j = new JSONObject(httpGet(url, null, 5000));
        JSONObject query = j.optJSONObject("query");
        JSONArray arr = query != null ? query.optJSONArray("search") : null;
        List<Result> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String title = o.optString("title", "");
            if (title.isEmpty()) continue;
            Result r = new Result();
            r.title = title;
            r.url = "https://" + lang + ".wikipedia.org/wiki/" + URLEncoder.encode(title.replace(' ', '_'), "UTF-8");
            r.snippet = stripHtml(o.optString("snippet", ""));
            r.engine = "ar".equals(lang) ? "Wikipedia AR" : "Wikipedia";
            out.add(r);
        }
        return out;
    }

    /** Keyless Wikidata Entity Knowledge Graph API. */
    private static List<Result> wikidata(String q) throws Exception {
        String lang = q.matches(".*[\\u0600-\\u06FF].*") ? "ar" : "en";
        String url = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search="
                + URLEncoder.encode(q, "UTF-8")
                + "&language=" + lang + "&uselang=" + lang + "&limit=5&format=json";
        JSONArray arr = new JSONObject(httpGet(url, null, 5000)).optJSONArray("search");
        List<Result> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id", "");
            String label = o.optString("label", id);
            String desc = o.optString("description", "");
            if (id.isEmpty() || desc.isEmpty()) continue;
            Result r = new Result();
            r.title = label + " (" + id + ")";
            r.url = o.optString("concepturi", "https://www.wikidata.org/wiki/" + id);
            r.snippet = desc;
            r.engine = "Wikidata";
            out.add(r);
        }
        return out;
    }

    /** Keyless GitHub Public Repository Search API. */
    private static List<Result> githubRepos(String q) throws Exception {
        String url = "https://api.github.com/search/repositories?q=" + URLEncoder.encode(q, "UTF-8")
                + "&sort=stars&order=desc&per_page=6";
        JSONArray arr = new JSONObject(httpGet(url, new String[][]{
                {"Accept", "application/vnd.github+json"},
                {"User-Agent", "HeroesGPT/18.0"}
        }, 5500)).optJSONArray("items");
        List<Result> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String full = o.optString("full_name", "");
            String htmlUrl = o.optString("html_url", "");
            int stars = o.optInt("stargazers_count", 0);
            String lang = o.optString("language", "");
            String desc = o.optString("description", "");
            if ("null".equals(desc)) desc = "";
            if ("null".equals(lang)) lang = "";
            Result r = new Result();
            r.title = full + (stars > 0 ? (" ★ " + formatCompact(stars)) : "");
            r.url = htmlUrl;
            r.snippet = (lang.isEmpty() ? "" : ("[" + lang + "] ")) + desc;
            r.engine = "GitHub";
            if (!r.url.isEmpty()) out.add(r);
        }
        return out;
    }

    /** Keyless StackOverflow (Stack Exchange v2.3) Instant Q&A Search API. */
    private static List<Result> stackOverflow(String q) throws Exception {
        String url = "https://api.stackexchange.com/2.3/search/advanced?order=desc&sort=relevance&pagesize=6&site=stackoverflow&q="
                + URLEncoder.encode(q, "UTF-8");
        JSONArray arr = new JSONObject(httpGet(url, null, 5500)).optJSONArray("items");
        List<Result> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Result r = new Result();
            r.title = stripHtml(o.optString("title", ""));
            r.url = o.optString("link", "");
            int sc = o.optInt("score", 0);
            int ans = o.optInt("answer_count", 0);
            boolean answered = o.optBoolean("is_answered", false);
            JSONArray tags = o.optJSONArray("tags");
            StringBuilder tg = new StringBuilder();
            if (tags != null) {
                for (int t = 0; t < Math.min(4, tags.length()); t++) {
                    if (tg.length() > 0) tg.append(", ");
                    tg.append('#').append(tags.optString(t));
                }
            }
            r.snippet = (answered ? "✓ Answered · " : "") + "Score " + sc + " · " + ans + " answers"
                    + (tg.length() > 0 ? (" · " + tg) : "");
            r.engine = "StackOverflow";
            if (!r.url.isEmpty()) out.add(r);
        }
        return out;
    }

    /** Keyless arXiv Scientific Research Papers Atom API. */
    private static List<Result> arxiv(String q) throws Exception {
        String url = "https://export.arxiv.org/api/query?search_query=all:"
                + URLEncoder.encode(q, "UTF-8") + "&start=0&max_results=6";
        String xml = httpGet(url, new String[][]{{"Accept", "application/atom+xml"}}, 6500);
        List<Result> out = new ArrayList<>();
        Pattern entryPat = Pattern.compile("<entry>([\\s\\S]*?)</entry>");
        Matcher em = entryPat.matcher(xml);
        while (em.find() && out.size() < 6) {
            String block = em.group(1);
            String title = extractTag(block, "title");
            String idUrl = extractTag(block, "id");
            String summary = extractTag(block, "summary");
            String pub = extractTag(block, "published");
            if (title.isEmpty() || idUrl.isEmpty()) continue;
            Result r = new Result();
            r.title = title;
            r.url = idUrl.replace("http://", "https://");
            String yr = pub.length() >= 10 ? ("[" + pub.substring(0, 10) + "] ") : "";
            r.snippet = yr + truncate(summary, 240);
            r.engine = "arXiv";
            out.add(r);
        }
        return out;
    }

    /** Keyless Hacker News Algolia Instant Search API. */
    private static List<Result> hackerNews(String q) throws Exception {
        String url = "https://hn.algolia.com/api/v1/search?query="
                + URLEncoder.encode(q, "UTF-8") + "&tags=story&hitsPerPage=6";
        JSONArray arr = new JSONObject(httpGet(url, null, 4800)).optJSONArray("hits");
        List<Result> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String title = o.optString("title", "");
            String oid = o.optString("objectID", "");
            String link = o.optString("url", "");
            if (link.isEmpty() || "null".equals(link)) link = "https://news.ycombinator.com/item?id=" + oid;
            int pts = o.optInt("points", 0);
            int com = o.optInt("num_comments", 0);
            String author = o.optString("author", "");
            if (title.isEmpty()) continue;
            Result r = new Result();
            r.title = title;
            r.url = link;
            r.snippet = "▲ " + pts + " points · " + com + " comments · by " + author;
            r.engine = "Hacker News";
            out.add(r);
        }
        return out;
    }

    /** Keyless Reddit Public JSON Search API. */
    private static List<Result> reddit(String q) throws Exception {
        String url = "https://www.reddit.com/search.json?q="
                + URLEncoder.encode(q, "UTF-8") + "&limit=6&sort=relevance&raw_json=1";
        JSONObject data = new JSONObject(httpGet(url, new String[][]{
                {"User-Agent", "android:com.heroes.gpt:v18.0.0"}
        }, 5500)).optJSONObject("data");
        JSONArray children = data != null ? data.optJSONArray("children") : null;
        List<Result> out = new ArrayList<>();
        if (children == null) return out;
        for (int i = 0; i < children.length(); i++) {
            JSONObject wrap = children.optJSONObject(i);
            JSONObject o = wrap != null ? wrap.optJSONObject("data") : null;
            if (o == null) continue;
            String title = o.optString("title", "");
            String perm = o.optString("permalink", "");
            String sub = o.optString("subreddit_name_prefixed", "");
            String self = o.optString("selftext", "").trim();
            int ups = o.optInt("ups", 0);
            int com = o.optInt("num_comments", 0);
            if (title.isEmpty() || perm.isEmpty()) continue;
            Result r = new Result();
            r.title = title;
            r.url = "https://www.reddit.com" + perm;
            String body = self.isEmpty() ? "" : (" — " + truncate(self.replaceAll("\\s+", " "), 160));
            r.snippet = sub + " · ▲ " + formatCompact(ups) + " · " + com + " comments" + body;
            r.engine = "Reddit";
            out.add(r);
        }
        return out;
    }

    /** Keyless Crossref Scholarly DOI API. */
    private static List<Result> crossref(String q) throws Exception {
        String url = "https://api.crossref.org/works?query="
                + URLEncoder.encode(q, "UTF-8") + "&rows=5&select=DOI,title,publisher,URL,is-referenced-by-count";
        JSONObject msg = new JSONObject(httpGet(url, null, 6000)).optJSONObject("message");
        JSONArray arr = msg != null ? msg.optJSONArray("items") : null;
        List<Result> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            JSONArray titles = o.optJSONArray("title");
            String title = (titles != null && titles.length() > 0) ? stripHtml(titles.optString(0)) : "";
            String doi = o.optString("DOI", "");
            String link = o.optString("URL", doi.isEmpty() ? "" : ("https://doi.org/" + doi));
            String pub = o.optString("publisher", "");
            int cites = o.optInt("is-referenced-by-count", 0);
            if (title.isEmpty() || link.isEmpty()) continue;
            Result r = new Result();
            r.title = title;
            r.url = link;
            r.snippet = (pub.isEmpty() ? "Scholarly paper" : pub) + " · Citations: " + cites + " · DOI: " + doi;
            r.engine = "Crossref";
            out.add(r);
        }
        return out;
    }

    /** Keyless Open Library Books Search API. */
    private static List<Result> openLibrary(String q) throws Exception {
        String url = "https://openlibrary.org/search.json?q="
                + URLEncoder.encode(q, "UTF-8") + "&limit=5&fields=key,title,author_name,first_publish_year";
        JSONArray arr = new JSONObject(httpGet(url, null, 5500)).optJSONArray("docs");
        List<Result> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String title = o.optString("title", "");
            String key = o.optString("key", "");
            int yr = o.optInt("first_publish_year", 0);
            JSONArray auth = o.optJSONArray("author_name");
            String author = (auth != null && auth.length() > 0) ? auth.optString(0) : "";
            if (title.isEmpty() || key.isEmpty()) continue;
            Result r = new Result();
            r.title = title;
            r.url = "https://openlibrary.org" + key;
            r.snippet = (author.isEmpty() ? "Book" : ("By " + author)) + (yr > 0 ? (" · Published " + yr) : "");
            r.engine = "Open Library";
            out.add(r);
        }
        return out;
    }

    /** Keyless npm Registry Package Search API. */
    private static List<Result> npmPackages(String q) throws Exception {
        String url = "https://registry.npmjs.org/-/v1/search?text="
                + URLEncoder.encode(q, "UTF-8") + "&size=6";
        JSONArray arr = new JSONObject(httpGet(url, null, 4800)).optJSONArray("objects");
        List<Result> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject wrap = arr.optJSONObject(i);
            JSONObject pkg = wrap != null ? wrap.optJSONObject("package") : null;
            if (pkg == null) continue;
            String name = pkg.optString("name", "");
            String ver = pkg.optString("version", "");
            String desc = pkg.optString("description", "");
            JSONObject links = pkg.optJSONObject("links");
            String link = links != null ? links.optString("npm", "https://www.npmjs.com/package/" + name)
                    : ("https://www.npmjs.com/package/" + name);
            if (name.isEmpty()) continue;
            Result r = new Result();
            r.title = name + (ver.isEmpty() ? "" : (" v" + ver));
            r.url = link;
            r.snippet = desc;
            r.engine = "npm";
            out.add(r);
        }
        return out;
    }

    // ==================== 7 OPTIONAL KEYED ENGINES ====================

    private static List<Result> brave(Context c, String q) throws Exception {
        String key = require(c, "brave", "Brave Search");
        String url = "https://api.search.brave.com/res/v1/web/search?q=" + URLEncoder.encode(q, "UTF-8") + "&count=8";
        JSONObject j = new JSONObject(httpGet(url, new String[][]{{"X-Subscription-Token", key}}, 7000));
        JSONArray arr = j.optJSONObject("web") != null ? j.optJSONObject("web").optJSONArray("results") : null;
        List<Result> out = new ArrayList<>();
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Result r = new Result();
            r.title = stripHtml(o.optString("title", ""));
            r.url = o.optString("url", "");
            r.snippet = stripHtml(o.optString("description", ""));
            r.engine = "Brave";
            if (!r.url.isEmpty()) out.add(r);
        }
        return out;
    }

    private static List<Result> serper(Context c, String q) throws Exception {
        String key = require(c, "serper", "Serper.dev");
        JSONObject body = new JSONObject().put("q", q).put("num", 8);
        JSONObject j = new JSONObject(httpJson("https://google.serper.dev/search", "POST", body,
                new String[][]{{"X-API-KEY", key}}));
        JSONArray arr = j.optJSONArray("organic");
        List<Result> out = new ArrayList<>();
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Result r = new Result();
            r.title = o.optString("title", "");
            r.url = o.optString("link", "");
            r.snippet = o.optString("snippet", "");
            r.engine = "Serper";
            if (!r.url.isEmpty()) out.add(r);
        }
        return out;
    }

    private static List<Result> tavily(Context c, String q) throws Exception {
        String key = require(c, "tavily", "Tavily");
        JSONObject body = new JSONObject().put("api_key", key).put("query", q)
                .put("search_depth", "basic").put("max_results", 8).put("include_answer", true);
        JSONObject j = new JSONObject(httpJson("https://api.tavily.com/search", "POST", body, null));
        List<Result> out = new ArrayList<>();
        String ans = j.optString("answer", "").trim();
        if (!ans.isEmpty()) {
            Result a = new Result();
            a.title = "✦ Tavily AI Summary";
            a.url = "https://tavily.com";
            a.snippet = ans;
            a.engine = "Tavily";
            out.add(a);
        }
        JSONArray arr = j.optJSONArray("results");
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Result r = new Result();
            r.title = o.optString("title", "");
            r.url = o.optString("url", "");
            r.snippet = o.optString("content", "");
            r.engine = "Tavily";
            if (!r.url.isEmpty()) out.add(r);
        }
        return out;
    }

    private static List<Result> googleCse(Context c, String q) throws Exception {
        String key = require(c, "google_cse", "Google CSE");
        String cx = require(c, "google_cx", "Google CX");
        String url = "https://www.googleapis.com/customsearch/v1?key=" + URLEncoder.encode(key, "UTF-8")
                + "&cx=" + URLEncoder.encode(cx, "UTF-8") + "&q=" + URLEncoder.encode(q, "UTF-8") + "&num=8";
        JSONArray arr = new JSONObject(httpGet(url, null, 7000)).optJSONArray("items");
        List<Result> out = new ArrayList<>();
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Result r = new Result();
            r.title = o.optString("title", "");
            r.url = o.optString("link", "");
            r.snippet = o.optString("snippet", "");
            r.engine = "Google CSE";
            if (!r.url.isEmpty()) out.add(r);
        }
        return out;
    }

    private static List<Result> bing(Context c, String q) throws Exception {
        String key = require(c, "bing", "Bing Search");
        String url = "https://api.bing.microsoft.com/v7.0/search?q=" + URLEncoder.encode(q, "UTF-8") + "&count=8";
        JSONObject j = new JSONObject(httpGet(url, new String[][]{{"Ocp-Apim-Subscription-Key", key}}, 7000));
        JSONArray arr = j.optJSONObject("webPages") != null ? j.optJSONObject("webPages").optJSONArray("value") : null;
        List<Result> out = new ArrayList<>();
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Result r = new Result();
            r.title = o.optString("name", "");
            r.url = o.optString("url", "");
            r.snippet = o.optString("snippet", "");
            r.engine = "Bing";
            if (!r.url.isEmpty()) out.add(r);
        }
        return out;
    }

    private static List<Result> exa(Context c, String q) throws Exception {
        String key = require(c, "exa", "Exa");
        JSONObject body = new JSONObject().put("query", q).put("numResults", 8)
                .put("contents", new JSONObject().put("text", new JSONObject().put("maxCharacters", 360)));
        JSONArray arr = new JSONObject(httpJson("https://api.exa.ai/search", "POST", body,
                new String[][]{{"x-api-key", key}})).optJSONArray("results");
        List<Result> out = new ArrayList<>();
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Result r = new Result();
            r.title = o.optString("title", o.optString("url", ""));
            r.url = o.optString("url", "");
            r.snippet = o.optString("text", "");
            r.engine = "Exa";
            if (!r.url.isEmpty()) out.add(r);
        }
        return out;
    }

    private static List<Result> perplexity(Context c, String q) throws Exception {
        String key = require(c, "perplexity", "Perplexity");
        JSONObject body = new JSONObject()
                .put("model", "sonar")
                .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", q)));
        JSONObject j = new JSONObject(httpJson("https://api.perplexity.ai/chat/completions", "POST", body,
                new String[][]{{"Authorization", "Bearer " + key}}));
        String answer = "";
        JSONArray ch = j.optJSONArray("choices");
        if (ch != null && ch.length() > 0) {
            JSONObject msg = ch.getJSONObject(0).optJSONObject("message");
            if (msg != null) answer = msg.optString("content", "");
        }
        List<Result> out = new ArrayList<>();
        if (!answer.isEmpty()) {
            Result r = new Result();
            r.title = "✦ Perplexity Sonar";
            r.url = "https://www.perplexity.ai";
            r.snippet = answer;
            r.engine = "Perplexity";
            out.add(r);
        }
        return out;
    }

    // ==================== RANKING & HELPERS ====================

    private static int scoreResult(Result r, String[] terms, int baseRank) {
        int s = baseRank;
        String tLo = (r.title == null ? "" : r.title).toLowerCase(Locale.ROOT);
        String snLo = (r.snippet == null ? "" : r.snippet).toLowerCase(Locale.ROOT);
        for (String term : terms) {
            if (term.length() < 2) continue;
            if (tLo.contains(term)) s += 16;
            if (snLo.contains(term)) s += 6;
        }
        if (r.snippet != null && r.snippet.length() >= 60) s += 8;
        if (r.engine != null && r.engine.contains("DuckDuckGo")) s += 6;
        if (r.engine != null && r.engine.contains("Wikipedia")) s += 5;
        return s;
    }

    private static String normalizeUrl(String url) {
        String u = url.trim().toLowerCase(Locale.ROOT);
        if (u.startsWith("https://")) u = u.substring(8);
        else if (u.startsWith("http://")) u = u.substring(7);
        if (u.startsWith("www.")) u = u.substring(4);
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    private static String prettyName(String id) {
        for (EngineMeta m : ALL) if (m.id.equals(id)) return m.name;
        return id;
    }

    private static String extractTag(String block, String tag) {
        Pattern p = Pattern.compile("<" + tag + "[^>]*>([\\s\\S]*?)</" + tag + ">", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(block);
        return m.find() ? stripHtml(m.group(1)).replaceAll("\\s+", " ").trim() : "";
    }

    @SuppressWarnings("deprecation")
    private static String stripHtml(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            return Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\s+", " ").trim();
        } catch (Throwable ignored) {
            return s.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : (s.substring(0, max - 1) + "…");
    }

    private static String formatCompact(int n) {
        if (n >= 1_000_000) return String.format(Locale.US, "%.1fM", n / 1_000_000.0);
        if (n >= 1_000) return String.format(Locale.US, "%.1fk", n / 1_000.0);
        return String.valueOf(n);
    }

    private static String shortErr(Exception ex) {
        String m = ex.getMessage();
        if (m == null || m.trim().isEmpty()) return ex.getClass().getSimpleName();
        return truncate(m.trim(), 70);
    }

    private static boolean containsAny(String s, String... needles) {
        for (String n : needles) if (s.contains(n)) return true;
        return false;
    }

    private static String require(Context c, String keyId, String label) throws Exception {
        String k = KeyConfig.key(c, keyId);
        if (k.isEmpty()) {
            throw new Exception(AppLocale.t(c,
                    label + " key not set (12 free keyless engines are ready to use!)",
                    "مفتاح " + label + " غير متصل (12 محرك بحث مجاني بدون مفتاح جاهزة الآن!)"));
        }
        return k;
    }

    // ==================== HTTP HELPERS ====================

    private static String httpGet(String url, String[][] headers, int timeoutMs) throws Exception {
        return httpRaw(url, "GET", null, headers, timeoutMs);
    }

    private static String httpJson(String url, String method, JSONObject body, String[][] headers) throws Exception {
        return httpRaw(url, method, body == null ? null : body.toString(), headers, 8500);
    }

    private static String httpRaw(String urlStr, String method, String body, String[][] headers, int timeoutMs) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(urlStr).openConnection();
        con.setConnectTimeout(timeoutMs);
        con.setReadTimeout(timeoutMs);
        con.setInstanceFollowRedirects(true);
        con.setRequestMethod(method);
        con.setRequestProperty("User-Agent", "HeroesGPT/18.0 (Android; KeylessSearch)");
        con.setRequestProperty("Accept", "application/json");
        if (headers != null) for (String[] h : headers) con.setRequestProperty(h[0], h[1]);
        if (body != null) {
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = con.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = con.getResponseCode();
        InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        if (in != null) {
            try {
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            } finally {
                in.close();
            }
        }
        con.disconnect();
        String resp = new String(bo.toByteArray(), StandardCharsets.UTF_8);
        if (code >= 400) {
            String shortMsg = resp.length() > 140 ? resp.substring(0, 140) + "…" : resp;
            throw new Exception("HTTP " + code + (shortMsg.isEmpty() ? "" : " — " + shortMsg));
        }
        return resp;
    }
}
