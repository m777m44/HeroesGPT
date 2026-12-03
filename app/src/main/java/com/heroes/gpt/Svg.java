package com.heroes.gpt;

import android.graphics.Path;

/**
 * مُحلّل مسارات مبسّط للأيقونات — يدعم:
 * M L H V C S Q T Z (المطلقة والنسبية) + O (دائرة) + E (قوس دائري بالدرجات).
 * بلا أي اعتماديات خارجية، لتبقى الأيقونات خفيفة ودقيقة.
 */
public final class Svg {

    private Svg() { }

    private static final String CMDS = "MmLlHhVvCcSsQqTtZzOE";

    public static void parse(String d, Path out) {
        if (d == null || d.isEmpty() || out == null) return;
        Scan s = new Scan(d);
        char cmd = 0;
        float cx = 0, cy = 0, sx = 0, sy = 0;
        float c2x = 0, c2y = 0, qx = 0, qy = 0;
        boolean hadC = false, hadQ = false;
        while (s.i < d.length()) {
            s.skipSep();
            if (s.i >= d.length()) break;
            char ch = d.charAt(s.i);
            if (CMDS.indexOf(ch) >= 0) {
                cmd = ch;
                s.i++;
                if (cmd == 'Z' || cmd == 'z') {
                    out.close();
                    cx = sx;
                    cy = sy;
                    cmd = 0;
                    hadC = false;
                    hadQ = false;
                    continue;
                }
            } else if (cmd == 'M') {
                cmd = 'L';
            } else if (cmd == 'm') {
                cmd = 'l';
            } else if (cmd == 0) {
                s.i++;
                continue;
            }
            switch (cmd) {
                case 'M': {
                    float x = s.num(), y = s.num();
                    out.moveTo(x, y);
                    cx = sx = x;
                    cy = sy = y;
                    hadC = false;
                    hadQ = false;
                    break;
                }
                case 'm': {
                    float x = cx + s.num(), y = cy + s.num();
                    out.moveTo(x, y);
                    cx = sx = x;
                    cy = sy = y;
                    hadC = false;
                    hadQ = false;
                    break;
                }
                case 'L': {
                    float x = s.num(), y = s.num();
                    out.lineTo(x, y);
                    cx = x;
                    cy = y;
                    hadC = false;
                    hadQ = false;
                    break;
                }
                case 'l': {
                    cx += s.num();
                    cy += s.num();
                    out.lineTo(cx, cy);
                    hadC = false;
                    hadQ = false;
                    break;
                }
                case 'H': {
                    cx = s.num();
                    out.lineTo(cx, cy);
                    hadC = false;
                    hadQ = false;
                    break;
                }
                case 'h': {
                    cx += s.num();
                    out.lineTo(cx, cy);
                    hadC = false;
                    hadQ = false;
                    break;
                }
                case 'V': {
                    cy = s.num();
                    out.lineTo(cx, cy);
                    hadC = false;
                    hadQ = false;
                    break;
                }
                case 'v': {
                    cy += s.num();
                    out.lineTo(cx, cy);
                    hadC = false;
                    hadQ = false;
                    break;
                }
                case 'C': {
                    float x1 = s.num(), y1 = s.num(), x2 = s.num(), y2 = s.num(), x = s.num(), y = s.num();
                    out.cubicTo(x1, y1, x2, y2, x, y);
                    c2x = x2;
                    c2y = y2;
                    cx = x;
                    cy = y;
                    hadC = true;
                    hadQ = false;
                    break;
                }
                case 'c': {
                    float x1 = cx + s.num(), y1 = cy + s.num();
                    float x2 = cx + s.num(), y2 = cy + s.num();
                    float x = cx + s.num(), y = cy + s.num();
                    out.cubicTo(x1, y1, x2, y2, x, y);
                    c2x = x2;
                    c2y = y2;
                    cx = x;
                    cy = y;
                    hadC = true;
                    hadQ = false;
                    break;
                }
                case 'S': {
                    float x1 = hadC ? 2 * cx - c2x : cx, y1 = hadC ? 2 * cy - c2y : cy;
                    float x2 = s.num(), y2 = s.num(), x = s.num(), y = s.num();
                    out.cubicTo(x1, y1, x2, y2, x, y);
                    c2x = x2;
                    c2y = y2;
                    cx = x;
                    cy = y;
                    hadC = true;
                    hadQ = false;
                    break;
                }
                case 's': {
                    float x1 = hadC ? 2 * cx - c2x : cx, y1 = hadC ? 2 * cy - c2y : cy;
                    float x2 = cx + s.num(), y2 = cy + s.num();
                    float x = cx + s.num(), y = cy + s.num();
                    out.cubicTo(x1, y1, x2, y2, x, y);
                    c2x = x2;
                    c2y = y2;
                    cx = x;
                    cy = y;
                    hadC = true;
                    hadQ = false;
                    break;
                }
                case 'Q': {
                    float x1 = s.num(), y1 = s.num(), x = s.num(), y = s.num();
                    out.quadTo(x1, y1, x, y);
                    qx = x1;
                    qy = y1;
                    cx = x;
                    cy = y;
                    hadQ = true;
                    hadC = false;
                    break;
                }
                case 'q': {
                    float x1 = cx + s.num(), y1 = cy + s.num();
                    float x = cx + s.num(), y = cy + s.num();
                    out.quadTo(x1, y1, x, y);
                    qx = x1;
                    qy = y1;
                    cx = x;
                    cy = y;
                    hadQ = true;
                    hadC = false;
                    break;
                }
                case 'T': {
                    float x1 = hadQ ? 2 * cx - qx : cx, y1 = hadQ ? 2 * cy - qy : cy;
                    float x = s.num(), y = s.num();
                    out.quadTo(x1, y1, x, y);
                    qx = x1;
                    qy = y1;
                    cx = x;
                    cy = y;
                    hadQ = true;
                    hadC = false;
                    break;
                }
                case 't': {
                    float x1 = hadQ ? 2 * cx - qx : cx, y1 = hadQ ? 2 * cy - qy : cy;
                    float x = cx + s.num(), y = cy + s.num();
                    out.quadTo(x1, y1, x, y);
                    qx = x1;
                    qy = y1;
                    cx = x;
                    cy = y;
                    hadQ = true;
                    hadC = false;
                    break;
                }
                case 'O': {
                    float ox = s.num(), oy = s.num(), r = s.num();
                    out.addCircle(ox, oy, r, Path.Direction.CW);
                    hadC = false;
                    hadQ = false;
                    break;
                }
                case 'E': {
                    float ex = s.num(), ey = s.num(), r = s.num(), a0 = s.num(), a1 = s.num();
                    float[] end = arc(out, ex, ey, r, a0, a1);
                    cx = sx = end[0];
                    cy = sy = end[1];
                    hadC = false;
                    hadQ = false;
                    break;
                }
                default:
                    s.i++;
                    break;
            }
        }
    }

    /** قوس دائري من الزاوية a0 إلى a1 (بالدرجات، الاتجاه الموجب = مع عقارب الساعة على الشاشة). */
    private static float[] arc(Path out, float cx, float cy, float r, float a0, float a1) {
        double start = Math.toRadians(a0);
        double total = Math.toRadians(a1 - a0);
        int segs = (int) Math.ceil(Math.abs(total) / (Math.PI / 2.0) - 1e-9);
        if (segs < 1) segs = 1;
        double delta = total / segs;
        double k = 4.0 / 3.0 * Math.tan(delta / 4.0);
        double x0 = cx + r * Math.cos(start);
        double y0 = cy + r * Math.sin(start);
        out.moveTo((float) x0, (float) y0);
        double ex = x0, ey = y0;
        for (int s = 0; s < segs; s++) {
            double t0 = start + s * delta;
            double t1 = t0 + delta;
            double c0 = Math.cos(t0), s0 = Math.sin(t0);
            double c1 = Math.cos(t1), s1 = Math.sin(t1);
            double p1x = cx + r * (c0 - k * s0);
            double p1y = cy + r * (s0 + k * c0);
            double p2x = cx + r * (c1 + k * s1);
            double p2y = cy + r * (s1 - k * c1);
            ex = cx + r * c1;
            ey = cy + r * s1;
            out.cubicTo((float) p1x, (float) p1y, (float) p2x, (float) p2y, (float) ex, (float) ey);
        }
        return new float[]{(float) ex, (float) ey};
    }

    /** ماسح أرقام متسامح: يفصل الأرقام الملتصقة مثل «10.5.6-.2». */
    private static final class Scan {
        final String d;
        int i;

        Scan(String d) {
            this.d = d;
        }

        void skipSep() {
            while (i < d.length()) {
                char c = d.charAt(i);
                if (c == ' ' || c == ',' || c == '\n' || c == '\r' || c == '\t') i++;
                else break;
            }
        }

        float num() {
            skipSep();
            int start = i;
            if (i < d.length() && (d.charAt(i) == '+' || d.charAt(i) == '-')) i++;
            while (i < d.length() && d.charAt(i) >= '0' && d.charAt(i) <= '9') i++;
            if (i < d.length() && d.charAt(i) == '.') {
                i++;
                while (i < d.length() && d.charAt(i) >= '0' && d.charAt(i) <= '9') i++;
            }
            // الأسّ بالصيغة «1e-5» فقط — أما «E» الكبيرة فهي أمر القوس المخصّص.
            if (i < d.length() && d.charAt(i) == 'e') {
                int save = i;
                i++;
                if (i < d.length() && (d.charAt(i) == '+' || d.charAt(i) == '-')) i++;
                if (i < d.length() && d.charAt(i) >= '0' && d.charAt(i) <= '9') {
                    while (i < d.length() && d.charAt(i) >= '0' && d.charAt(i) <= '9') i++;
                } else {
                    i = save;
                }
            }
            if (i == start) {
                i++; // تجنّب الحلقة اللانهائية عند إدخال غير صالح
                return 0f;
            }
            try {
                return Float.parseFloat(d.substring(start, i));
            } catch (Exception e) {
                return 0f;
            }
        }
    }
}
