package com.heroes.gpt;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * تحويل Markdown مبسّط للرسائل: كتل كود ``` + نص عادي مع (**عريض**) و(`كود`) و[روابط](url).
 */
public final class Markdown {

    public static final class Block {
        public final boolean code;
        public final String lang;
        public final String text;

        Block(boolean code, String lang, String text) {
            this.code = code;
            this.lang = lang == null ? "" : lang;
            this.text = text == null ? "" : text;
        }
    }

    private static final Pattern JSON_STRING = Pattern.compile("\"([^\"\\\\]|\\\\.)*\"");

    private Markdown() { }

    /** يقسّم النص إلى كتل: نص عادي أو كتل كود. */
    public static List<Block> blocks(String src) {
        List<Block> out = new ArrayList<>();
        if (src == null || src.isEmpty()) return out;
        String s = src.replace("\r\n", "\n");
        int i = 0;
        while (i < s.length()) {
            int start = s.indexOf("```", i);
            if (start < 0) {
                addText(out, s.substring(i));
                break;
            }
            int lineStart = s.lastIndexOf('\n', start) + 1;
            if (s.substring(lineStart, start).trim().isEmpty()) {
                addText(out, s.substring(i, lineStart));
                int nl = s.indexOf('\n', start);
                if (nl < 0) {
                    addText(out, s.substring(start));
                    break;
                }
                String info = s.substring(start + 3, nl).trim();
                int end = s.indexOf("```", nl + 1);
                if (end < 0) {
                    out.add(new Block(true, info, s.substring(nl + 1)));
                    break;
                }
                out.add(new Block(true, info, s.substring(nl + 1, end)));
                i = end + 3;
                int nl2 = s.indexOf('\n', i);
                if (nl2 >= 0) i = nl2 + 1;
            } else {
                int next = s.indexOf("```", start + 3);
                if (next < 0) {
                    addText(out, s.substring(i));
                    break;
                }
                addText(out, s.substring(i, next + 3));
                i = next + 3;
            }
        }
        return out;
    }

    private static void addText(List<Block> out, String t) {
        if (t != null && !t.trim().isEmpty()) out.add(new Block(false, "", t.trim()));
    }

    /** ينظّف سطرًا: العناوين والقوائم النقطية. */
    public static String cleanLine(String line) {
        String t = line;
        int h = 0;
        while (h < t.length() && t.charAt(h) == '#') h++;
        if (h > 0 && h < t.length() && t.charAt(h) == ' ') t = t.substring(h + 1);
        if (t.matches("^\\s*[-*+]\\s+.*")) t = t.replaceFirst("^\\s*[-*+]\\s+", "• ");
        return t;
    }

    /** يحوّل النص العادي (بعد تنظيف الأسطر) إلى نص منسّق. */
    public static CharSequence inline(String src) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (src == null) return sb;
        String s = src.replace("\r\n", "\n");
        StringBuilder cleaned = new StringBuilder();
        String[] lines = s.split("\n", -1);
        for (int k = 0; k < lines.length; k++) {
            cleaned.append(cleanLine(lines[k]));
            if (k < lines.length - 1) cleaned.append('\n');
        }
        s = cleaned.toString();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '`') {
                int j = s.indexOf('`', i + 1);
                if (j > i) {
                    int st = sb.length();
                    sb.append(s, i + 1, j);
                    int en = sb.length();
                    sb.setSpan(new TypefaceSpan("monospace"), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new ForegroundColorSpan(Ui.RED), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new BackgroundColorSpan(Ui.SURFACE2), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = j + 1;
                    continue;
                }
            } else if (c == '*' && i + 1 < s.length() && s.charAt(i + 1) == '*') {
                int j = s.indexOf("**", i + 2);
                if (j > i) {
                    int st = sb.length();
                    sb.append(s, i + 2, j);
                    int en = sb.length();
                    sb.setSpan(new StyleSpan(Typeface.BOLD), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = j + 2;
                    continue;
                }
            } else if (c == '[') {
                int close = s.indexOf(']', i + 1);
                if (close > i && close + 1 < s.length() && s.charAt(close + 1) == '(') {
                    int end = s.indexOf(')', close + 2);
                    if (end > close) {
                        int st = sb.length();
                        sb.append(s, i + 1, close);
                        int en = sb.length();
                        sb.setSpan(new ForegroundColorSpan(0xFF9EC5FF), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.setSpan(new UnderlineSpan(), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        i = end + 1;
                        continue;
                    }
                }
            }
            sb.append(c);
            i++;
        }
        return sb;
    }

    /** تلوين كتل JSON: المفاتيح بالأبيض والقيم النصية بالأخضر. */
    public static CharSequence json(String src) {
        SpannableStringBuilder sb = new SpannableStringBuilder(src == null ? "" : src);
        Matcher m = JSON_STRING.matcher(sb.toString());
        while (m.find()) {
            int st = m.start(), en = m.end();
            int k = en;
            while (k < sb.length() && sb.charAt(k) == ' ') k++;
            boolean key = k < sb.length() && sb.charAt(k) == ':';
            sb.setSpan(new ForegroundColorSpan(key ? 0xFFE6E6EA : 0xFF8BD49C), st, en,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    /** اسم ملف مقترح من معلومات الكتلة. */
    public static String fileName(String info, String lang, String code, int index) {
        String name = "";
        if (info != null && !info.trim().isEmpty()) {
            Matcher m = Pattern.compile("([\\w\\-./]+\\.[A-Za-z0-9]{1,8})").matcher(info);
            if (m.find()) {
                name = m.group(1);
                int slash = name.lastIndexOf('/');
                if (slash >= 0) name = name.substring(slash + 1);
            } else {
                name = info.trim().replaceAll("[^A-Za-z0-9_\\-.]", "");
            }
        }
        if (name.isEmpty() && code != null) {
            Matcher m = Pattern.compile("(?m)^\\s*(?://|#|<!--)\\s*(?:file:\\s*)?([\\w\\-./]+\\.[A-Za-z0-9]{1,8})")
                    .matcher(code.length() > 300 ? code.substring(0, 300) : code);
            if (m.find()) {
                name = m.group(1);
                int slash = name.lastIndexOf('/');
                if (slash >= 0) name = name.substring(slash + 1);
            }
        }
        if (name.isEmpty()) {
            String base;
            String l = lang == null ? "" : lang.toLowerCase();
            if (l.contains("html")) base = "index";
            else if (l.contains("css")) base = "styles";
            else if (l.contains("json")) base = "data";
            else if (l.contains("java") || l.contains("kotlin")) base = "Main";
            else if (l.contains("js") || l.contains("ts")) base = "main";
            else if (l.contains("py")) base = "script";
            else if (l.contains("sh") || l.contains("bash")) base = "run";
            else base = "note";
            name = base + "_" + index + SourceFiles.langToExt(lang, code);
        }
        return name;
    }
}
