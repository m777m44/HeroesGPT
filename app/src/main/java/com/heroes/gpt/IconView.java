package com.heroes.gpt;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * أيقونة مرسومة بالكود (خطوط ناعمة 24×24) — تُلوَّن وتُقاس برمجيًا دون ملفات XML.
 * الجدول: {الاسم، مسار الخطوط، مسار التعبئة}.
 */
public class IconView extends View {

    private static final String[][] ICONS = {
            {"menu", "M4 7h10M4 12h16", ""},
            {"folder", "M20 20Q22 20 22 18V8Q22 6 20 6H12.1Q11 6 10.4 5.1L9.6 3.9Q9.1 3 7.9 3H4Q2 3 2 5v13Q2 20 4 20Z", ""},
            {"plus", "M5 12h14M12 5v14", ""},
            {"arrow_up", "M12 19V5M5 12l7-7 7 7", ""},
            {"stop", "", "M8.6 8h6.8Q16 8 16 8.6v6.8Q16 16 15.4 16H8.6Q8 16 8 15.4V8.6Q8 8 8.6 8Z"},
            {"sliders", "M21 4h-7M10 4H3M21 12h-9M8 12H3M21 20h-5M12 20H3M14 2v4M8 10v4M16 18v4", ""},
            {"clock", "O12 12 9M12 7v5l3.5 2", ""},
            {"chevron_down", "M6 9l6 6 6-6", ""},
            {"chevron_up", "M6 15l6-6 6 6", ""},
            {"chevron_left", "M15 18l-6-6 6-6", ""},
            {"chevron_right", "M9 18l6-6-6-6", ""},
            {"x", "M18 6L6 18M6 6l12 12", ""},
            {"search", "O11 11 7M20 20l-4.2-4.2", ""},
            {"copy", "M10 8h8Q20 8 20 10v8Q20 20 18 20h-8Q8 20 8 18v-8Q8 8 10 8ZM4 16Q2 16 2 14V5Q2 3 4 3h9Q15 3 15 5", ""},
            {"refresh", "E12 12 9 0 270L18.7 5.7L21 8M21 3v5h-5", ""},
            {"book", "M12 7v14M3 18Q2 18 2 17V4Q2 3 3 3h5Q12 3 12 7Q12 3 16 3h5Q22 3 22 4v13Q22 18 21 18h-6Q12 18 12 21Q12 18 6 18Z", ""},
            {"shield", "M12 2.2Q14 4 20 5v7Q20 18.5 12 22Q4 18.5 4 12V5Q10 4 12 2.2ZM9 12l2 2 4-4", ""},
            {"camera", "M14.5 4h-5L7 7H5Q3 7 3 9v9Q3 20 5 20h14Q21 20 21 18V9Q21 7 19 7h-2L14.5 4ZO12 13 3.2", ""},
            {"image", "M5 3h14Q21 3 21 5v14Q21 21 19 21H5Q3 21 3 19V5Q3 3 5 3ZO8.5 8.5 1.5M21 15l-3.1-3.1Q16.5 10.5 15.1 11.9L6 21", ""},
            {"paperclip", "M20.5 11l-8.3 8.3Q8.5 23 4.8 19.3Q1 15.5 4.8 11.8l8.5-8.5Q16 0.5 19 3.5Q22 6.5 19.3 9.3l-8.5 8.5Q9 19.5 7.3 17.8Q5.5 16 7.3 14.3l7.5-7.5", ""},
            {"pencil", "M16.5 3.5Q19 1 21 3Q23 5 20.5 7.5L7.5 20.5L2 22l1.5-5.5ZM15 5l4 4", ""},
            {"pin", "M12 17v5M9 10.8Q8 11.8 6.8 12.4l-1.8.9Q4 13.8 4 15.2V16h16v-.8Q20 13.8 19 13.3l-1.8-.9Q16 11.8 15 10.8V7Q16 7 16 5Q16 3 14 3h-4Q8 3 8 5Q8 7 9 7Z", ""},
            {"download", "M21 15v3Q21 20 19 20H5Q3 20 3 18v-3M7 10l5 5 5-5M12 15V3", ""},
            {"trash", "M3 6h18M19 6v12Q19 20 17 20H7Q5 20 5 18V6M8 6V4Q8 2 10 2h4Q16 2 16 4v2M10 11v5M14 11v5", ""},
            {"chat", "M21 15Q21 17 19 17H8l-5 4V5Q3 3 5 3h14Q21 3 21 5Z", ""},
            {"archive", "M3 3h18v5H3ZM5 8v10Q5 20 7 20h10Q19 20 19 18V8M10 12h4", ""},
            {"code", "M16 18l6-6-6-6M8 6l-6 6 6 6", ""},
            {"terminal", "M4 17l6-6-6-6M12 19h8", ""},
            {"globe", "O12 12 9M12 3Q8 7.5 8 12Q8 16.5 12 21Q16 16.5 16 12Q16 7.5 12 3ZM3 12h18", ""},
            {"file", "M14 2H7Q5 2 5 4v16Q5 22 7 22h10Q19 22 19 20V7ZM14 2v5h5M9 13h6M9 17h6", ""},
            {"check", "M20 6L9 17l-5-5", ""},
            {"compose", "M12 3H6Q4 3 4 5v13Q4 20 6 20h13Q21 20 21 18v-6M18.4 2.6Q19.8 1.2 21.2 2.6Q22.6 4 21.2 5.4L12 14.6l-4 1 1-4Z", ""},
            {"more", "", "O5 12 1.3O12 12 1.3O19 12 1.3"},
            {"star", "M12 2.5l2.9 6l6.6.9l-4.8 4.6l1.2 6.5L12 17.4l-5.9 3.1l1.2-6.5L2.5 9.4l6.6-.9Z", ""},
            {"key", "O7.5 15.5 4.5M10.7 12.3L20 3M17 6l3 3M14 9l2 2", ""},
            {"settings", "M20 7h-9M14 17H5O17 7 3O7 17 3", ""},
            {"github", "", "M12 1C5.9 1 1 5.9 1 12c0 4.9 3.2 9 7.6 10.5.6.1.8-.2.8-.6v-2c-3.1.7-3.8-1.5-3.8-1.5-.5-1.3-1.2-1.6-1.2-1.6-1-.7.1-.7.1-.7 1.1.1 1.7 1.1 1.7 1.1 1 1.7 2.6 1.2 3.2.9.1-.7.4-1.2.7-1.5-2.5-.3-5.1-1.2-5.1-5.5 0-1.2.4-2.2 1.1-3-.1-.3-.5-1.5.1-3 0 0 .9-.3 3 1.1l5.5 0c2.1-1.4 3-1.1 3-1.1.6 1.5.2 2.7.1 3 .7.8 1.1 1.8 1.1 3 0 4.3-2.6 5.2-5.1 5.5.4.3.8 1 .8 2.1v3.1c0 .3.2.7.8.6L23 12c0-6.1-4.9-11-11-11Z"},
            {"library", "M4 4v16M8 8v12M12 6v14M16 6l4 14", ""},
            {"history", "E12 12 9 180 -90L5.3 5.7L3 8M3 3v5h5M12 7v5l4 2", ""},
            {"lock", "M6 11h12Q19 11 19 12v7Q19 20 18 20H6Q5 20 5 19v-7Q5 11 6 11ZM8 11V8Q8 4 12 4Q16 4 16 8v3", ""},
            {"user", "O12 8 4M4 21Q4 16 12 16Q20 16 20 21", ""},
            {"list", "M8 6h13M8 12h13M8 18h13M3.5 6h.01M3.5 12h.01M3.5 18h.01", ""},
            {"power", "M12 3v9 E12 12 9 -40 220", ""},
            {"sparkle", "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8ZM19 16l.7 2.3L22 19l-2.3.7L19 22l-.7-2.3L16 19l2.3-.7Z", ""},
    };

    /** ذراع واحد من الشعار (منحنى S) — يُكرَّر 6 مرات بدوران 60°. */
    private static final String LOGO_ARM = "M12 10.6C9.6 9.3 14.4 7.5 12 4.3";

    private String name = "";
    private int color = 0xFFFFFFFF;
    private float strokeWidth = 1.9f;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public IconView(Context c) {
        super(c);
    }

    public IconView(Context c, String name, int color) {
        super(c);
        this.name = name == null ? "" : name;
        this.color = color;
    }

    public IconView setIcon(String n) {
        this.name = n == null ? "" : n;
        invalidate();
        return this;
    }

    public IconView setColor(int c) {
        this.color = c;
        invalidate();
        return this;
    }

    public IconView setStroke(float w) {
        this.strokeWidth = w;
        invalidate();
        return this;
    }

    private static String[] find(String n) {
        for (String[] d : ICONS) {
            if (d[0].equals(n)) return d;
        }
        return null;
    }

    @Override
    protected void onMeasure(int w, int h) {
        int d = (int) (getResources().getDisplayMetrics().density * 24 + 0.5f);
        setMeasuredDimension(resolveSize(d, w), resolveSize(d, h));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int pl = getPaddingLeft(), pt = getPaddingTop();
        int pr = getPaddingRight(), pb = getPaddingBottom();
        int aw = w - pl - pr, ah = h - pt - pb;
        if (aw <= 0 || ah <= 0) return;
        float s = Math.min(aw, ah) / 24f;
        canvas.save();
        canvas.translate(pl + (aw - 24f * s) / 2f, pt + (ah - 24f * s) / 2f);
        canvas.scale(s, s);

        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);

        if ("logo".equals(name)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.3f);
            path.reset();
            Svg.parse(LOGO_ARM, path);
            for (int i = 0; i < 6; i++) {
                canvas.save();
                canvas.rotate(i * 60f, 12f, 12f);
                canvas.drawPath(path, paint);
                canvas.restore();
            }
            canvas.restore();
            return;
        }

        String[] def = find(name);
        if (def != null) {
            if (!def[1].isEmpty()) {
                path.reset();
                Svg.parse(def[1], path);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(strokeWidth);
                canvas.drawPath(path, paint);
            }
            if (!def[2].isEmpty()) {
                path.reset();
                Svg.parse(def[2], path);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(path, paint);
            }
        }
        canvas.restore();
    }
}
