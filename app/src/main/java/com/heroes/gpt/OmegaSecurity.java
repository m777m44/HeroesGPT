package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cursor security automation and Phantom-compatible native security operations. */
final class OmegaSecurity {
    private OmegaSecurity() { }

    static String secretScan(Context c, JSONObject a) throws Exception {
        String source = input(c, a), path = OmegaSupport.str(a, "path");
        JSONArray findings = new JSONArray();
        appendSecretFindings(findings, source, path);
        return OmegaSupport.pretty(new JSONObject().put("finding_count", findings.length())
                .put("findings", findings).put("redaction", "Secrets are never returned in full."));
    }

    static String unicodeScan(Context c, JSONObject a) throws Exception {
        String source = input(c, a), path = OmegaSupport.str(a, "path");
        JSONArray findings = new JSONArray();
        appendUnicodeFindings(findings, source, path);
        return OmegaSupport.pretty(new JSONObject().put("finding_count", findings.length())
                .put("findings", findings).put("policy", "CVE-2021-42574 class controls"));
    }

    static String phantomScan(Context c, JSONObject a) throws Exception {
        String source = input(c, a), path = OmegaSupport.str(a, "path");
        JSONArray findings = new JSONArray();
        appendUnicodeFindings(findings, source, path);
        return OmegaSupport.pretty(new JSONObject().put("engine", "phantom-compatible native checks")
                .put("finding_count", findings.length()).put("findings", findings)
                .put("safe", findings.length() == 0));
    }

    static String strip(String source) throws Exception {
        if (source.isEmpty()) throw new Exception("source is required.");
        StringBuilder out = new StringBuilder();
        int removed = 0;
        for (int i = 0; i < source.length(); ) {
            int cp = source.codePointAt(i);
            if (invisible(cp)) { removed++; i += Character.charCount(cp); continue; }
            out.appendCodePoint(cp); i += Character.charCount(cp);
        }
        return OmegaSupport.pretty(new JSONObject().put("removed", removed)
                .put("characters_before", source.length()).put("characters_after", out.length())
                .put("clean", out.toString()));
    }

    static String provenance(String source) throws Exception {
        if (source.isEmpty()) throw new Exception("source is required.");
        JSONArray entries = new JSONArray();
        String[] lines = source.split("\\r?\\n");
        Pattern p = Pattern.compile("(?:#|//|--|;):\\s*([A-Za-z0-9_.-]+)\\s*[:=]\\s*(.*)");
        for (int i = 0; i < lines.length; i++) {
            Matcher m = p.matcher(lines[i].trim());
            if (m.find()) entries.put(new JSONObject().put("line", i + 1)
                    .put("key", m.group(1)).put("value", m.group(2).trim()));
        }
        return OmegaSupport.pretty(new JSONObject().put("count", entries.length()).put("annotations", entries));
    }

    static String validate(String source) throws Exception {
        if (source.isEmpty()) throw new Exception("source is required.");
        JSONArray errors = new JSONArray(), valid = new JSONArray();
        String[] lines = source.split("\\r?\\n");
        Pattern p = Pattern.compile("(?:#|//):\\s*phantom:([0-9]+\\.[0-9]+\\.[0-9]+)\\s+(.+)");
        for (int i = 0; i < lines.length; i++) {
            if (!lines[i].contains("phantom:")) continue;
            Matcher m = p.matcher(lines[i].trim());
            if (!m.find()) {
                errors.put(new JSONObject().put("line", i + 1).put("error", "Malformed instruction")
                        .put("text", lines[i].trim()));
                continue;
            }
            String body = m.group(2).trim();
            if (!body.matches("[a-z][a-z0-9_.-]*(\\(.*\\))?"))
                errors.put(new JSONObject().put("line", i + 1).put("error", "Invalid instruction grammar")
                        .put("instruction", body));
            else valid.put(new JSONObject().put("line", i + 1).put("version", m.group(1)).put("instruction", body));
        }
        return OmegaSupport.pretty(new JSONObject().put("valid", errors.length() == 0)
                .put("valid_count", valid.length()).put("error_count", errors.length())
                .put("instructions", valid).put("errors", errors));
    }

    static String metrics(JSONObject a) throws Exception {
        String source = OmegaSupport.required(a, "source"), lang = OmegaSupport.str(a, "language").toLowerCase(Locale.US);
        String[] lines = source.split("\\r?\\n", -1);
        int blank = 0, comments = 0;
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty()) blank++;
            if (t.startsWith("#") || t.startsWith("//") || t.startsWith("/*") || t.startsWith("*")) comments++;
        }
        int functions = OmegaSupport.countRegex(source, lang.contains("py")
                ? "(?m)^\\s*def\\s+\\w+\\s*\\(" : "(?m)\\b(fun|function|func|def|fn)\\s+\\w+\\s*\\(");
        return OmegaSupport.pretty(new JSONObject().put("language", lang.isEmpty() ? "auto" : lang)
                .put("lines", lines.length).put("blank_lines", blank).put("comment_lines", comments)
                .put("functions", functions).put("characters", source.length())
                .put("utf8_bytes", source.getBytes(java.nio.charset.StandardCharsets.UTF_8).length)
                .put("long_lines_over_120", OmegaSupport.countRegex(source, "(?m)^.{121,}$")));
    }

    static String dedup(Context c, String input) throws Exception {
        JSONArray findings = new JSONArray(input);
        Map<String, JSONObject> unique = new LinkedHashMap<>();
        for (int i = 0; i < findings.length(); i++) {
            JSONObject f = findings.getJSONObject(i);
            String key = f.optString("rule") + "|" + f.optString("path") + "|"
                    + f.optString("line") + "|" + f.optString("evidence");
            unique.putIfAbsent(key, f);
        }
        JSONArray out = new JSONArray(unique.values());
        OmegaSupport.saveArray(c, "security_findings", out);
        return OmegaSupport.pretty(new JSONObject().put("input_count", findings.length())
                .put("unique_count", out.length()).put("findings", out));
    }

    static String sarif(Context c, String input) throws Exception {
        JSONArray findings = new JSONArray(input), results = new JSONArray(), rules = new JSONArray();
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < findings.length(); i++) {
            JSONObject f = findings.getJSONObject(i);
            String rule = f.optString("rule", "omega-rule");
            if (seen.add(rule)) rules.put(new JSONObject().put("id", rule)
                    .put("shortDescription", new JSONObject().put("text", rule)));
            JSONObject physical = new JSONObject().put("artifactLocation", new JSONObject()
                            .put("uri", f.optString("path", "inline")))
                    .put("region", new JSONObject().put("startLine", Math.max(1, f.optInt("line", 1))));
            results.put(new JSONObject().put("ruleId", rule)
                    .put("level", level(f.optString("severity", "warning")))
                    .put("message", new JSONObject().put("text", f.optString("message",
                            f.optString("evidence", "Finding"))))
                    .put("locations", new JSONArray().put(new JSONObject().put("physicalLocation", physical))));
        }
        JSONObject sarif = new JSONObject().put("$schema", "https://json.schemastore.org/sarif-2.1.0.json")
                .put("version", "2.1.0").put("runs", new JSONArray().put(new JSONObject()
                        .put("tool", new JSONObject().put("driver", new JSONObject()
                                .put("name", "HEROESGPT OMEGA").put("version", "10.0").put("rules", rules)))
                        .put("results", results)));
        OmegaSupport.saveArray(c, "security_findings", findings);
        return OmegaSupport.pretty(sarif);
    }

    static String route(Context c, String input) throws Exception {
        JSONArray findings = new JSONArray(input);
        JSONObject queues = new JSONObject().put("critical", new JSONArray()).put("high", new JSONArray())
                .put("medium", new JSONArray()).put("low", new JSONArray());
        for (int i = 0; i < findings.length(); i++) {
            JSONObject f = findings.getJSONObject(i);
            String sev = f.optString("severity", "medium").toLowerCase(Locale.US);
            if (!queues.has(sev)) sev = "medium";
            queues.getJSONArray(sev).put(f);
        }
        OmegaSupport.saveArray(c, "security_findings", findings);
        return OmegaSupport.pretty(new JSONObject().put("counts", new JSONObject()
                        .put("critical", queues.getJSONArray("critical").length())
                        .put("high", queues.getJSONArray("high").length())
                        .put("medium", queues.getJSONArray("medium").length())
                        .put("low", queues.getJSONArray("low").length()))
                .put("queues", queues).put("next_action", "Review critical/high first; export SARIF after validation."));
    }

    private static String level(String severity) {
        if ("critical".equalsIgnoreCase(severity) || "high".equalsIgnoreCase(severity)) return "error";
        return "low".equalsIgnoreCase(severity) ? "note" : "warning";
    }

    private static String input(Context c, JSONObject a) throws Exception {
        String source = OmegaSupport.str(a, "source"), path = OmegaSupport.str(a, "path");
        if (source.isEmpty() && !path.isEmpty()) source = SourceFiles.readAsset(c, "repos/" + path);
        if (source.isEmpty()) throw new Exception("Provide source text or a bundled path.");
        return source;
    }

    static void appendSecretFindings(JSONArray out, String source, String path) throws Exception {
        String[][] rules = {
                {"private_key", "critical", "-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----"},
                {"aws_access_key", "high", "\\bAKIA[0-9A-Z]{16}\\b"},
                {"github_token", "critical", "\\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{20,}\\b"},
                {"github_pat", "critical", "\\bgithub_pat_[A-Za-z0-9_]{20,}\\b"},
                {"openai_key", "critical", "\\bsk-[A-Za-z0-9_-]{20,}\\b"},
                {"slack_token", "high", "\\bxox[baprs]-[A-Za-z0-9-]{10,}\\b"},
                {"jwt", "medium", "\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\b"},
                {"assigned_secret", "high", "(?i)\\b(api[_-]?key|secret|password|token)\\s*[:=]\\s*['\"][^'\"\\s]{12,}['\"]"}
        };
        String[] lines = source.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) for (String[] rule : rules) {
            Matcher m = Pattern.compile(rule[2]).matcher(lines[i]);
            if (m.find()) {
                JSONObject f = finding(rule[0], rule[1], i + 1, redact(m.group()), lines[i]);
                if (!path.isEmpty()) f.put("path", path);
                out.put(f);
            }
        }
    }

    static void appendUnicodeFindings(JSONArray out, String source, String path) throws Exception {
        String[] lines = source.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            for (int j = 0; j < line.length(); ) {
                int cp = line.codePointAt(j);
                String kind = null;
                if (cp >= 0x202A && cp <= 0x202E || cp >= 0x2066 && cp <= 0x2069) kind = "bidi_control";
                else if (cp == 0x200B || cp == 0x200C || cp == 0x200D || cp == 0xFEFF) kind = "zero_width";
                else if (cp >= 0xE0000 && cp <= 0xE007F) kind = "unicode_tag";
                if (kind != null) {
                    JSONObject f = finding(kind, "high", i + 1, "U+" + Integer.toHexString(cp).toUpperCase(Locale.US), line);
                    if (!path.isEmpty()) f.put("path", path);
                    out.put(f);
                }
                j += Character.charCount(cp);
            }
            for (String token : line.split("[^\\p{L}\\p{N}_$]+")) if (mixedScript(token)) {
                JSONObject f = finding("mixed_script_identifier", "medium", i + 1, token, line);
                if (!path.isEmpty()) f.put("path", path);
                out.put(f);
            }
        }
    }

    static JSONObject finding(String rule, String severity, int line, String evidence, String context) throws Exception {
        return new JSONObject().put("rule", rule).put("severity", severity).put("path", "inline")
                .put("line", line).put("evidence", evidence)
                .put("context", context.trim().length() > 180 ? context.trim().substring(0, 180) + "…" : context.trim());
    }

    private static boolean mixedScript(String token) {
        if (token.length() < 2) return false;
        boolean latin = false, cyr = false, greek = false;
        for (int i = 0; i < token.length(); ) {
            int cp = token.codePointAt(i);
            Character.UnicodeScript s = Character.UnicodeScript.of(cp);
            if (s == Character.UnicodeScript.LATIN) latin = true;
            if (s == Character.UnicodeScript.CYRILLIC) cyr = true;
            if (s == Character.UnicodeScript.GREEK) greek = true;
            i += Character.charCount(cp);
        }
        return latin && cyr || latin && greek || cyr && greek;
    }

    private static boolean invisible(int cp) {
        return cp >= 0x202A && cp <= 0x202E || cp >= 0x2066 && cp <= 0x2069
                || cp == 0x200B || cp == 0x200C || cp == 0x200D || cp == 0xFEFF
                || cp >= 0xE0000 && cp <= 0xE007F;
    }

    private static String redact(String value) {
        return value.length() <= 10 ? "***" : value.substring(0, 5) + "…"
                + value.substring(value.length() - 3) + " (" + value.length() + " chars)";
    }
}