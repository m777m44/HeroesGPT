package com.heroes.gpt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts classic inline scripts for a non-executing WebView syntax check. */
public final class WebScriptDiagnostics {
    public static final class Script {
        public final String source;
        public final int startLine;
        Script(String source, int startLine) { this.source = source; this.startLine = startLine; }
    }
    public static final class Extraction {
        public final List<Script> scripts = new ArrayList<>();
        public int skipped;
    }
    private static final Pattern SCRIPT = Pattern.compile("(?is)<script\\b([^>]*)>([\\s\\S]*?)</script\\s*>");
    private static final Pattern SRC = Pattern.compile("(?i)(?:^|\\s)src\\s*=");
    private static final Pattern TYPE = Pattern.compile("(?i)(?:^|\\s)type\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    private WebScriptDiagnostics() {}

    public static Extraction extract(String text, String ext) {
        Extraction out = new Extraction();
        if (text == null) return out;
        String e = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        if (e.equals("js") || e.equals("cjs")) {
            out.scripts.add(new Script(text, 1));
            return out;
        }
        if (!e.equals("html") && !e.equals("htm")) return out;
        Matcher m = SCRIPT.matcher(text);
        while (m.find()) {
            String attrs = m.group(1);
            Matcher type = TYPE.matcher(attrs);
            String kind = "";
            if (type.find()) {
                kind = (type.group(1) != null ? type.group(1) : type.group(2) != null ? type.group(2) : type.group(3)).trim().toLowerCase(Locale.ROOT);
            }
            if (SRC.matcher(attrs).find() || (!kind.isEmpty() && !kind.equals("text/javascript") && !kind.equals("application/javascript"))) {
                out.skipped++;
                continue;
            }
            int line = 1;
            for (int i = 0; i < m.start(2); i++) if (text.charAt(i) == '\n') line++;
            out.scripts.add(new Script(m.group(2), line));
        }
        return out;
    }
}
