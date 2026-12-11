package com.heroes.gpt;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v30 — a small JSON reader and writer with no Android dependency.
 *
 * The agent core added in v30 (tool blocks, MCP client, deployment clients, custom tools) is
 * plain Java so that the JVM test suite can run it; {@code org.json} only exists on the device.
 * Objects are {@link LinkedHashMap}, arrays are {@link ArrayList}, numbers are {@link Long} or
 * {@link Double}, plus {@link String}, {@link Boolean} and {@code null}.
 */
public final class MiniJson {

    private MiniJson() { }

    /** Thrown for text that is not JSON. */
    public static final class ParseException extends RuntimeException {
        public ParseException(String message) { super(message); }
    }

    private static final int MAX_DEPTH = 200;

    // ------------------------------------------------------------------ reading

    public static Object parse(String text) {
        if (text == null) throw new ParseException("empty input");
        Reader r = new Reader(text);
        r.skipSpace();
        Object v = r.value(0);
        r.skipSpace();
        if (r.pos < r.s.length()) throw new ParseException("unexpected text at " + r.pos);
        return v;
    }

    /** The object in {@code text}, or null when the text is not a JSON object. */
    public static Map<String, Object> parseObject(String text) {
        try {
            Object v = parse(text);
            return asObject(v);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static final class Reader {
        final String s;
        int pos;

        Reader(String s) { this.s = s; }

        void skipSpace() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '\uFEFF') pos++;
                else break;
            }
        }

        Object value(int depth) {
            if (depth > MAX_DEPTH) throw new ParseException("nested too deep");
            if (pos >= s.length()) throw new ParseException("unexpected end");
            char c = s.charAt(pos);
            if (c == '{') return object(depth);
            if (c == '[') return array(depth);
            if (c == '"') return string();
            if (s.startsWith("true", pos)) { pos += 4; return Boolean.TRUE; }
            if (s.startsWith("false", pos)) { pos += 5; return Boolean.FALSE; }
            if (s.startsWith("null", pos)) { pos += 4; return null; }
            return number();
        }

        Map<String, Object> object(int depth) {
            Map<String, Object> out = new LinkedHashMap<>();
            pos++;
            skipSpace();
            if (pos < s.length() && s.charAt(pos) == '}') { pos++; return out; }
            while (true) {
                skipSpace();
                if (pos >= s.length() || s.charAt(pos) != '"') throw new ParseException("key expected at " + pos);
                String key = string();
                skipSpace();
                if (pos >= s.length() || s.charAt(pos) != ':') throw new ParseException("':' expected at " + pos);
                pos++;
                skipSpace();
                out.put(key, value(depth + 1));
                skipSpace();
                if (pos >= s.length()) throw new ParseException("unexpected end");
                char c = s.charAt(pos++);
                if (c == '}') return out;
                if (c != ',') throw new ParseException("',' expected at " + (pos - 1));
            }
        }

        List<Object> array(int depth) {
            List<Object> out = new ArrayList<>();
            pos++;
            skipSpace();
            if (pos < s.length() && s.charAt(pos) == ']') { pos++; return out; }
            while (true) {
                skipSpace();
                out.add(value(depth + 1));
                skipSpace();
                if (pos >= s.length()) throw new ParseException("unexpected end");
                char c = s.charAt(pos++);
                if (c == ']') return out;
                if (c != ',') throw new ParseException("',' expected at " + (pos - 1));
            }
        }

        String string() {
            StringBuilder sb = new StringBuilder();
            pos++;
            while (true) {
                if (pos >= s.length()) throw new ParseException("unterminated string");
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c != '\\') { sb.append(c); continue; }
                if (pos >= s.length()) throw new ParseException("unterminated escape");
                char e = s.charAt(pos++);
                switch (e) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        if (pos + 4 > s.length()) throw new ParseException("bad \\u escape");
                        try {
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        } catch (NumberFormatException ex) {
                            throw new ParseException("bad \\u escape");
                        }
                        pos += 4;
                        break;
                    default: sb.append(e);
                }
            }
        }

        Object number() {
            int start = pos;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') pos++;
                else break;
            }
            if (start == pos) throw new ParseException("unexpected character at " + pos);
            String n = s.substring(start, pos);
            try {
                if (n.indexOf('.') < 0 && n.indexOf('e') < 0 && n.indexOf('E') < 0) return Long.parseLong(n);
                return Double.parseDouble(n);
            } catch (NumberFormatException e) {
                throw new ParseException("bad number " + n);
            }
        }
    }

    // ------------------------------------------------------------------ writing

    public static String write(Object value) {
        StringBuilder sb = new StringBuilder();
        write(sb, value);
        return sb.toString();
    }

    private static void write(StringBuilder sb, Object v) {
        if (v == null) {
            sb.append("null");
        } else if (v instanceof String) {
            quote(sb, (String) v);
        } else if (v instanceof Number || v instanceof Boolean) {
            if (v instanceof Double && (((Double) v).isNaN() || ((Double) v).isInfinite())) sb.append("null");
            else sb.append(v);
        } else if (v instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                if (!first) sb.append(',');
                first = false;
                quote(sb, String.valueOf(e.getKey()));
                sb.append(':');
                write(sb, e.getValue());
            }
            sb.append('}');
        } else if (v instanceof Iterable) {
            sb.append('[');
            boolean first = true;
            for (Object o : (Iterable<?>) v) {
                if (!first) sb.append(',');
                first = false;
                write(sb, o);
            }
            sb.append(']');
        } else {
            quote(sb, String.valueOf(v));
        }
    }

    public static String quote(String s) {
        StringBuilder sb = new StringBuilder();
        quote(sb, s);
        return sb.toString();
    }

    private static void quote(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20 || c == '\u2028' || c == '\u2029') {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    // ------------------------------------------------------------------ access helpers

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asObject(Object v) {
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> asArray(Object v) {
        return v instanceof List ? (List<Object>) v : null;
    }

    public static Map<String, Object> obj(Map<String, Object> o, String key) {
        return o == null ? null : asObject(o.get(key));
    }

    public static List<Object> arr(Map<String, Object> o, String key) {
        return o == null ? null : asArray(o.get(key));
    }

    public static String str(Map<String, Object> o, String key) {
        return str(o, key, "");
    }

    public static String str(Map<String, Object> o, String key, String fallback) {
        if (o == null) return fallback;
        Object v = o.get(key);
        if (v == null) return fallback;
        if (v instanceof String) return (String) v;
        if (v instanceof Number || v instanceof Boolean) return String.valueOf(v);
        return fallback;
    }

    public static long num(Map<String, Object> o, String key, long fallback) {
        if (o == null) return fallback;
        Object v = o.get(key);
        if (v instanceof Number) return ((Number) v).longValue();
        if (v instanceof String) {
            try { return Long.parseLong(((String) v).trim()); } catch (NumberFormatException e) { return fallback; }
        }
        return fallback;
    }

    public static boolean bool(Map<String, Object> o, String key, boolean fallback) {
        if (o == null) return fallback;
        Object v = o.get(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) return "true".equalsIgnoreCase((String) v);
        return fallback;
    }

    /** Value at a dot path such as {@code result.0.id}; null when any step is missing. */
    public static Object path(Object root, String dotPath) {
        Object cur = root;
        if (dotPath == null || dotPath.isEmpty()) return cur;
        for (String part : dotPath.split("\\.")) {
            if (cur instanceof Map) {
                cur = ((Map<?, ?>) cur).get(part);
            } else if (cur instanceof List) {
                try {
                    int i = Integer.parseInt(part);
                    List<?> l = (List<?>) cur;
                    cur = i >= 0 && i < l.size() ? l.get(i) : null;
                } catch (NumberFormatException e) {
                    return null;
                }
            } else {
                return null;
            }
        }
        return cur;
    }

    /** A new object from alternating keys and values. */
    public static Map<String, Object> object(Object... keysAndValues) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keysAndValues.length; i += 2) {
            out.put(String.valueOf(keysAndValues[i]), keysAndValues[i + 1]);
        }
        return out;
    }
}
