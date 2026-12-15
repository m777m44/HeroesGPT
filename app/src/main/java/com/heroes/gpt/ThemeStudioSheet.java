package com.heroes.gpt;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Interactive bottom-sheet Theme & Design Studio for HEROESGPT v13.
 * Lets users switch live across all 16 multi-source color presets,
 * Dark / Light / System mode, 4 surfaces, 4 card shapes,
 * 4 animated 60fps backgrounds, and 3 animation speeds.
 */
public final class ThemeStudioSheet {

    private ThemeStudioSheet() {}

    public static void show(Activity activity, Runnable onChanged) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);

        Runnable[] rebuildRef = new Runnable[1];
        rebuildRef[0] = () -> {
            container.removeAllViews();
            int bg = BuddyTheme.surfaceSolid(activity);
            int border = BuddyTheme.border(activity);
            int text = BuddyTheme.text(activity);
            int dim = BuddyTheme.textDim(activity);
            int acc = BuddyTheme.accent(activity);

            GradientDrawable sheetBg = new GradientDrawable();
            sheetBg.setColor(bg);
            float topR = BuddyTheme.dp(activity, 26);
            sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0, 0, 0, 0});
            sheetBg.setStroke(BuddyTheme.dp(activity, 1), border);
            container.setBackground(ThemeWrapper.panelPx(activity, (int) topR, true));

            // Handle pill
            View handle = new View(activity);
            handle.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(dim, 90), 0, BuddyTheme.dp(activity, 99), 0));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    BuddyTheme.dp(activity, 42), BuddyTheme.dp(activity, 4));
            hlp.gravity = Gravity.CENTER_HORIZONTAL;
            hlp.topMargin = BuddyTheme.dp(activity, 10);
            hlp.bottomMargin = BuddyTheme.dp(activity, 8);
            container.addView(handle, hlp);

            // Header
            LinearLayout head = new LinearLayout(activity);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(dp(activity, 18), dp(activity, 6), dp(activity, 14), dp(activity, 10));

            LinearLayout titleCol = new LinearLayout(activity);
            titleCol.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(activity);
            title.setText(AppLocale.t(activity, "🎨 Themes & backgrounds", "🎨 المظاهر والخلفيات"));
            title.setTextColor(text);
            title.setTextSize(17f);
            title.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
            TextView sub = new TextView(activity);
            sub.setText(AppLocale.isArabic(activity)
                    ? (BuddyTheme.PRESETS.length + " مظهرًا · خلفيات وصور · فقاعات ثلاثية الأبعاد")
                    : (BuddyTheme.PRESETS.length + " themes · wallpapers and your own picture · 3D bubbles"));
            sub.setTextColor(dim);
            sub.setTextSize(11.5f);
            titleCol.addView(title);
            titleCol.addView(sub);
            head.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView close = new TextView(activity);
            close.setText(AppLocale.t(activity, "✓ Done", "✓ تم"));
            close.setTextColor(Color.WHITE);
            close.setTextSize(12f);
            close.setTypeface(null, Typeface.BOLD);
            close.setPadding(dp(activity, 14), dp(activity, 8), dp(activity, 14), dp(activity, 8));
            close.setBackground(BuddyTheme.gradientRound(acc, BuddyTheme.accent2(activity), 0, dp(activity, 99), 0));
            close.setOnClickListener(v -> dialog.dismiss());
            head.addView(close);
            container.addView(head);

            ScrollView scroll = new ScrollView(activity);
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout body = new LinearLayout(activity);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(activity, 16), dp(activity, 4), dp(activity, 16), dp(activity, 24));

            // Color mode row (Auto / Light / Dark)
            body.addView(sectionLabel(activity, AppLocale.t(activity, "APPEARANCE · MODE", "المظهر · الوضع")));
            String[] modes = {"system", "light", "dark"};
            String[] modeLabels = AppLocale.isArabic(activity)
                    ? new String[]{"📱 تلقائي", "☀️ فاتح", "🌙 داكن"}
                    : new String[]{"Auto", "Light", "Dark"};
            body.addView(segmentRow(activity, modes, modeLabels, BuddyTheme.getMode(activity), val -> {
                BuddyTheme.setMode(activity, val);
                BuddyTheme.applyWindowBars(activity);
                if (onChanged != null) onChanged.run();
                rebuildRef[0].run();
            }));

            // Floating Buddy quick toggle row
            boolean bubbleOn = FloatingBubbleService.isRunning();
            LinearLayout buddyRow = new LinearLayout(activity);
            buddyRow.setOrientation(LinearLayout.HORIZONTAL);
            buddyRow.setGravity(Gravity.CENTER_VERTICAL);
            buddyRow.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
            buddyRow.setBackground(BuddyTheme.round(
                    BuddyTheme.surface2(activity),
                    bubbleOn ? BuddyTheme.withAlpha(acc, 160) : border,
                    dp(activity, 14), dp(activity, 1)));
            LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            brlp.topMargin = dp(activity, 10);

            LinearLayout bTextCol = new LinearLayout(activity);
            bTextCol.setOrientation(LinearLayout.VERTICAL);
            TextView bTitle = new TextView(activity);
            bTitle.setText(AppLocale.t(activity, "Floating Buddy", "البطل العائم فوق التطبيقات"));
            bTitle.setTextColor(text);
            bTitle.setTextSize(12.5f);
            bTitle.setTypeface(BuddyTheme.sansBold(activity), Typeface.BOLD);
            TextView bSub = new TextView(activity);
            bSub.setText(AppLocale.t(activity,
                    "Show the quick overlay assistant above other apps",
                    "إظهار فقاعة المساعد السريع فوق جميع التطبيقات"));
            bSub.setTextColor(dim);
            bSub.setTextSize(10.5f);
            bTextCol.addView(bTitle);
            bTextCol.addView(bSub);
            buddyRow.addView(bTextCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView bToggle = new TextView(activity);
            bToggle.setText(bubbleOn ? AppLocale.t(activity, "ON", "مفعّل") : AppLocale.t(activity, "OFF", "إيقاف"));
            bToggle.setTextColor(bubbleOn ? Color.WHITE : dim);
            bToggle.setTextSize(10.5f);
            bToggle.setTypeface(BuddyTheme.sansBold(activity), Typeface.BOLD);
            bToggle.setGravity(Gravity.CENTER);
            bToggle.setPadding(dp(activity, 12), dp(activity, 5), dp(activity, 12), dp(activity, 5));
            bToggle.setBackground(bubbleOn
                    ? BuddyTheme.gradientRound(acc, BuddyTheme.accent2(activity), 0, dp(activity, 99), 0)
                    : BuddyTheme.round(BuddyTheme.surface(activity), border, dp(activity, 99), dp(activity, 1)));
            buddyRow.addView(bToggle);
            buddyRow.setOnClickListener(v -> {
                if (FloatingBubbleService.isRunning()) {
                    FloatingBubbleService.stop(activity);
                } else if (!FloatingBubbleService.canShowOverlay(activity)) {
                    android.widget.Toast.makeText(activity, AppLocale.t(activity,
                            "Enable 'Display over other apps' to show the floating bubble",
                            "فعّل صلاحية الظهور فوق التطبيقات لإظهار البطل العائم"), android.widget.Toast.LENGTH_LONG).show();
                    activity.startActivity(new android.content.Intent(activity, BuddyControlActivity.class));
                } else {
                    FloatingBubbleService.start(activity, false);
                }
                rebuildRef[0].run();
                if (activity.getWindow() != null) {
                    activity.getWindow().getDecorView().postDelayed(() -> {
                        if (!activity.isFinishing() && dialog.isShowing()) rebuildRef[0].run();
                    }, 350L);
                }
            });
            body.addView(buddyRow, brlp);

            // v28: chat wallpaper (bundled pictures, gradients, or a picture from the gallery)
            body.addView(sectionLabel(activity, AppLocale.t(activity,
                    "CHAT BACKGROUND · 3D BUBBLES OVER IT", "خلفية المحادثة · فوقها فقاعات ثلاثية الأبعاد")));
            body.addView(buildWallpaperStrip(activity, () -> {
                if (onChanged != null) onChanged.run();
                rebuildRef[0].run();
            }));

            // v28: All Source Themes, one family at a time
            String activeId = BuddyTheme.getPreset(activity).id;
            final java.util.List<String> families = new java.util.ArrayList<>();
            final java.util.Map<String, java.util.List<BuddyTheme.Preset>> byFamily = new java.util.LinkedHashMap<>();
            java.util.Set<String> generated = new java.util.HashSet<>(ThemeCatalog.families());
            for (BuddyTheme.Preset pr : BuddyTheme.PRESETS) {
                String fam = generated.contains(pr.sourceTag) ? pr.sourceTag : FAMILY_CLASSIC;
                java.util.List<BuddyTheme.Preset> list = byFamily.get(fam);
                if (list == null) {
                    list = new java.util.ArrayList<>();
                    byFamily.put(fam, list);
                    families.add(fam);
                }
                list.add(pr);
                if (pr.id.equals(activeId) && selectedFamily == null) selectedFamily = fam;
            }
            if (selectedFamily == null || !byFamily.containsKey(selectedFamily)) selectedFamily = families.get(0);

            body.addView(sectionLabel(activity, AppLocale.t(activity,
                    "ALL SOURCE THEMES (" + BuddyTheme.PRESETS.length + ")",
                    "معرض كل الثيمات · ALL SOURCE THEMES (" + BuddyTheme.PRESETS.length + ")")));

            android.widget.HorizontalScrollView famScroll = new android.widget.HorizontalScrollView(activity);
            famScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout famRow = new LinearLayout(activity);
            famRow.setOrientation(LinearLayout.HORIZONTAL);
            boolean arabic = AppLocale.isArabic(activity);
            for (final String fam : families) {
                boolean sel = fam.equals(selectedFamily);
                TextView chip = new TextView(activity);
                String label = FAMILY_CLASSIC.equals(fam)
                        ? (arabic ? "الأساسية" : "Classic") : ThemeCatalog.familyTitle(fam, arabic);
                chip.setText(label + " " + byFamily.get(fam).size());
                chip.setTextSize(11.5f);
                chip.setSingleLine(true);
                chip.setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
                chip.setTextColor(sel ? Color.WHITE : dim);
                chip.setPadding(dp(activity, 12), dp(activity, 7), dp(activity, 12), dp(activity, 7));
                chip.setBackground(sel
                        ? BuddyTheme.gradientRound(acc, BuddyTheme.accent2(activity), 0, dp(activity, 99), 0)
                        : BuddyTheme.round(BuddyTheme.surface2(activity), BuddyTheme.border(activity),
                        dp(activity, 99), dp(activity, 1)));
                chip.setOnClickListener(v -> {
                    selectedFamily = fam;
                    rebuildRef[0].run();
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = dp(activity, 6);
                famRow.addView(chip, clp);
            }
            famScroll.addView(famRow);
            LinearLayout.LayoutParams fslp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fslp.bottomMargin = dp(activity, 10);
            body.addView(famScroll, fslp);

            java.util.List<BuddyTheme.Preset> shown = byFamily.get(selectedFamily);
            for (int i = 0; i < shown.size(); i += 2) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(activity, 10);

                final BuddyTheme.Preset leftP = shown.get(i);
                View left = buildPresetCard(activity, leftP,
                        leftP.id.equals(activeId), () -> {
                            BuddyTheme.setPreset(activity, leftP.id);
                            BuddyTheme.applyWindowBars(activity);
                            if (onChanged != null) onChanged.run();
                            rebuildRef[0].run();
                        });
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                llp.rightMargin = dp(activity, 5);
                row.addView(left, llp);

                if (i + 1 < shown.size()) {
                    final BuddyTheme.Preset rightP = shown.get(i + 1);
                    View right = buildPresetCard(activity, rightP, rightP.id.equals(activeId), () -> {
                        BuddyTheme.setPreset(activity, rightP.id);
                        BuddyTheme.applyWindowBars(activity);
                        if (onChanged != null) onChanged.run();
                        rebuildRef[0].run();
                    });
                    LinearLayout.LayoutParams rclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    rclp.leftMargin = dp(activity, 5);
                    row.addView(right, rclp);
                } else {
                    row.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));
                }
                body.addView(row, rlp);
            }

            // Keep the scroll position across a rebuild (picking a theme rebuilds the sheet).
            final int keepY = lastScrollY;
            scroll.post(() -> scroll.scrollTo(0, keepY));
            scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> lastScrollY = y);
            scroll.addView(body);
            int maxH = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.72f);
            container.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, maxH));
        };

        openRebuild = new java.lang.ref.WeakReference<>(rebuildRef[0]);
        lastScrollY = 0;
        selectedFamily = null;
        rebuildRef[0].run();
        dialog.setContentView(container);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, activity, 0.5f, 22);
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.getAttributes().windowAnimations = android.R.style.Animation_InputMethod;
        }
        dialog.show();
    }

    /** Request code of the gallery picker for a custom chat background. */
    public static final int REQ_WALLPAPER = 7428;
    private static final String FAMILY_CLASSIC = "Classic";
    private static String selectedFamily;
    private static int lastScrollY;
    private static java.lang.ref.WeakReference<Runnable> openRebuild;

    /**
     * Call from the host activity's {@code onActivityResult}.
     *
     * @return true when the result belonged to the wallpaper picker
     */
    public static boolean handleActivityResult(final Activity act, int requestCode, int resultCode,
                                               android.content.Intent data, final Runnable onChanged) {
        if (requestCode != REQ_WALLPAPER) return false;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        final android.net.Uri uri = data.getData();
        final android.content.Context app = act.getApplicationContext();
        new Thread(() -> {
            final boolean ok = ChatWallpaper.importCustom(app, uri);
            act.runOnUiThread(() -> {
                if (act.isFinishing()) return;
                android.widget.Toast.makeText(act, ok
                        ? AppLocale.t(act, "Background set from your gallery.", "تم ضبط الخلفية من معرضك.")
                        : AppLocale.t(act, "Could not read that picture.", "تعذّرت قراءة هذه الصورة."),
                        android.widget.Toast.LENGTH_SHORT).show();
                if (!ok) return;
                if (onChanged != null) onChanged.run();
                Runnable r = openRebuild == null ? null : openRebuild.get();
                if (r != null) r.run();
            });
        }, "wallpaper-import").start();
        return true;
    }

    private static View buildWallpaperStrip(final Activity act, final Runnable onPicked) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(act);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final String current = ChatWallpaper.current(act);
        boolean arabic = AppLocale.isArabic(act);
        final int tw = dp(act, 74), th = dp(act, 118);

        row.addView(wallTile(act, AppLocale.t(act, "Bubbles only", "فقاعات فقط"), "◎",
                new int[]{BuddyTheme.surface2(act), BuddyTheme.surface(act), BuddyTheme.surface2(act)},
                ThemeCatalog.WALL_NONE.equals(current), null, false, () -> {
                    ChatWallpaper.set(act, ThemeCatalog.WALL_NONE);
                    onPicked.run();
                }));
        row.addView(wallTile(act, AppLocale.t(act, "From gallery", "من المعرض"), "＋",
                new int[]{BuddyTheme.accent(act), BuddyTheme.accent2(act), BuddyTheme.accent(act)},
                false, null, false, () -> {
                    try {
                        android.content.Intent pick = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
                        pick.setType("image/*");
                        pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                        act.startActivityForResult(pick, REQ_WALLPAPER);
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(act, AppLocale.t(act, "No gallery app found.",
                                "لا يوجد تطبيق معرض."), android.widget.Toast.LENGTH_SHORT).show();
                    }
                }));
        if (ThemeCatalog.WALL_CUSTOM.equals(current)
                || new java.io.File(act.getFilesDir(), "wallpaper_custom.jpg").exists()) {
            row.addView(wallTile(act, AppLocale.t(act, "My picture", "صورتي"), "",
                    new int[]{0xFF333340, 0xFF55556A, 0xFF333340},
                    ThemeCatalog.WALL_CUSTOM.equals(current), null, true, () -> {
                        ChatWallpaper.set(act, ThemeCatalog.WALL_CUSTOM);
                        onPicked.run();
                    }));
        }
        for (final ThemeCatalog.Wallpaper w : ThemeCatalog.wallpapers()) {
            String cat = ThemeCatalog.wallpaperCategoryTitle(w.category, arabic);
            row.addView(wallTile(act, (arabic ? w.nameAr : w.name) + "\n" + cat, "",
                    new int[]{w.c1, w.c2, w.c3}, w.id.equals(current), w, false, () -> {
                        ChatWallpaper.set(act, w.id);
                        onPicked.run();
                    }));
        }
        hs.addView(row);
        return hs;
    }

    private static View wallTile(final Activity act, String label, String glyph, int[] colors, boolean selected,
                                 final ThemeCatalog.Wallpaper picture, final boolean custom, final Runnable onClick) {
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        final int tw = dp(act, 74), th = dp(act, 112);

        android.widget.FrameLayout frame = new android.widget.FrameLayout(act);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        bg.setCornerRadius(dp(act, 14));
        final android.widget.ImageView img = new android.widget.ImageView(act);
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        img.setBackground(bg);
        img.setClipToOutline(true);
        frame.addView(img, new android.widget.FrameLayout.LayoutParams(tw, th));
        if (glyph != null && !glyph.isEmpty()) {
            TextView g = new TextView(act);
            g.setText(glyph);
            g.setTextSize(22f);
            g.setTextColor(Color.WHITE);
            g.setGravity(Gravity.CENTER);
            frame.addView(g, new android.widget.FrameLayout.LayoutParams(tw, th));
        }
        View ring = new View(act);
        ring.setBackground(BuddyTheme.round(Color.TRANSPARENT,
                selected ? BuddyTheme.accent(act) : BuddyTheme.withAlpha(BuddyTheme.border(act), 200),
                dp(act, 14), dp(act, selected ? 3 : 1)));
        frame.addView(ring, new android.widget.FrameLayout.LayoutParams(tw, th));
        col.addView(frame, new LinearLayout.LayoutParams(tw, th));

        TextView name = new TextView(act);
        name.setText((selected ? "✓ " : "") + label);
        name.setTextSize(10f);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setTextColor(selected ? BuddyTheme.accent(act) : BuddyTheme.textDim(act));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(tw + dp(act, 6), ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(act, 4);
        col.addView(name, nlp);

        if (picture != null && !picture.asset.isEmpty() || custom) {
            final android.content.Context app = act.getApplicationContext();
            new Thread(() -> {
                final android.graphics.Bitmap bmp = custom
                        ? ChatWallpaper.customThumb(app, tw, th)
                        : ChatWallpaper.thumb(app, picture, tw, th);
                if (bmp != null) img.post(() -> img.setImageBitmap(bmp));
            }, "wallpaper-thumb").start();
        }
        col.setContentDescription(label.replace('\n', ' '));
        col.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(act, 8);
        col.setLayoutParams(lp);
        return col;
    }

    private static View buildPresetCard(Activity act, BuddyTheme.Preset p, boolean selected, Runnable onClick) {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(act, 9), dp(act, 9), dp(act, 9), dp(act, 9));
        boolean previewLight = "light".equals(p.defaultMode);
        int bgFill = previewLight ? p.lightBg : p.darkBg;
        int surfaceFill = previewLight ? 0xFFFFFFFF : BuddyTheme.blend(bgFill, 0xFFFFFFFF, 0.08f);
        int stroke = selected ? p.accent1 : (previewLight ? 0xFFCBC8C0 : p.darkBorder);
        card.setBackground(BuddyTheme.round(bgFill, stroke, dp(act, 16), dp(act, selected ? 2 : 1)));

        // Mini phone-frame chat preview mockup
        LinearLayout phone = new LinearLayout(act);
        phone.setOrientation(LinearLayout.VERTICAL);
        phone.setPadding(dp(act, 7), dp(act, 6), dp(act, 7), dp(act, 6));
        phone.setBackground(BuddyTheme.round(
                BuddyTheme.blend(bgFill, p.accent1, previewLight ? 0.04f : 0.06f),
                BuddyTheme.withAlpha(stroke, 120), dp(act, 11), dp(act, 1)));

        // Tiny top bar inside phone frame
        LinearLayout bar = new LinearLayout(act);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView tag = new TextView(act);
        tag.setText(p.liveChroma ? "✨ LIVE" : p.sourceTag);
        tag.setTextColor(previewLight ? 0xFF3E3B36 : 0xFFCFCFD8);
        tag.setTextSize(8.2f);
        tag.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        bar.addView(tag, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View dot = new View(act);
        dot.setBackground(BuddyTheme.round(p.accent1, p.accent3, dp(act, 99), dp(act, 1)));
        bar.addView(dot, new LinearLayout.LayoutParams(dp(act, 8), dp(act, 8)));
        phone.addView(bar);

        // Mini user bubble (aligned right)
        View userMsg = new View(act);
        userMsg.setBackground(BuddyTheme.gradientRound(p.accent1, p.accent2, 0, dp(act, 6), 0));
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(dp(act, 56), dp(act, 9));
        ulp.gravity = Gravity.END;
        ulp.topMargin = dp(act, 7);
        phone.addView(userMsg, ulp);

        // Mini AI response lines (aligned left)
        View aiMsg = new View(act);
        aiMsg.setBackground(BuddyTheme.round(surfaceFill,
                BuddyTheme.withAlpha(stroke, 90), dp(act, 6), dp(act, 1)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(act, 76), dp(act, 11));
        alp.gravity = Gravity.START;
        alp.topMargin = dp(act, 5);
        phone.addView(aiMsg, alp);

        // Mini composer pill at bottom of phone frame
        LinearLayout comp = new LinearLayout(act);
        comp.setOrientation(LinearLayout.HORIZONTAL);
        comp.setGravity(Gravity.CENTER_VERTICAL);
        comp.setPadding(dp(act, 5), dp(act, 2), dp(act, 2), dp(act, 2));
        comp.setBackground(BuddyTheme.round(surfaceFill,
                BuddyTheme.withAlpha(stroke, 110), dp(act, 99), dp(act, 1)));
        View hint = new View(act);
        hint.setBackground(BuddyTheme.round(
                BuddyTheme.withAlpha(previewLight ? 0xFF000000 : 0xFFFFFFFF, 40), 0, dp(act, 99), 0));
        comp.addView(hint, new LinearLayout.LayoutParams(0, dp(act, 3), 1f));
        View send = new View(act);
        send.setBackground(BuddyTheme.round(p.accent1, 0, dp(act, 99), 0));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(act, 9), dp(act, 9));
        slp.leftMargin = dp(act, 4);
        comp.addView(send, slp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 15));
        clp.topMargin = dp(act, 6);
        phone.addView(comp, clp);

        card.addView(phone, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Name & Arabic subtitle
        TextView name = new TextView(act);
        name.setText((selected ? "✓ " : "") + p.name);
        name.setTextColor(previewLight ? 0xFF161618 : 0xFFF3F0EA);
        name.setTextSize(12.5f);
        name.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
        name.setSingleLine(true);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(act, 7);
        card.addView(name, nlp);

        TextView ar = new TextView(act);
        ar.setText(p.nameAr);
        ar.setTextColor(previewLight ? 0xFF5D5954 : 0xFF9F9C96);
        ar.setTextSize(10.5f);
        ar.setSingleLine(true);
        card.addView(ar);

        card.setOnClickListener(v -> {
            v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(70)
                    .withEndAction(() -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(90).start();
                        onClick.run();
                    }).start();
        });
        return card;
    }

    private interface Pick { void onPick(String value); }

    private static View segmentRow(Activity act, String[] values, String[] labels, String current, Pick cb) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int acc = BuddyTheme.accent(act);
        int s2 = BuddyTheme.surface2(act);
        int border = BuddyTheme.border(act);
        int text = BuddyTheme.text(act);
        int dim = BuddyTheme.textDim(act);
        int rad = dp(act, BuddyTheme.pillRadiusDp(act) == 9 ? 9 : 14);

        for (int i = 0; i < values.length; i++) {
            final String val = values[i];
            boolean sel = val.equals(current);
            TextView b = new TextView(act);
            b.setText(labels[i]);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setTextSize(11f);
            b.setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
            b.setTextColor(sel ? Color.WHITE : dim);
            b.setPadding(dp(act, 4), dp(act, 8), dp(act, 4), dp(act, 8));
            b.setBackground(sel
                    ? BuddyTheme.gradientRound(acc, BuddyTheme.accent2(act), 0, rad, 0)
                    : BuddyTheme.round(s2, border, rad, dp(act, 1)));
            b.setOnClickListener(v -> cb.onPick(val));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(act, 36), 1f);
            if (i > 0) lp.leftMargin = dp(act, 6);
            row.addView(b, lp);
        }
        return row;
    }

    private static TextView sectionLabel(Activity act, String text) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(BuddyTheme.accent(act));
        tv.setTextSize(10f);
        tv.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        tv.setLetterSpacing(0.06f);
        tv.setPadding(dp(act, 2), dp(act, 14), dp(act, 2), dp(act, 6));
        return tv;
    }

    private static int dp(Activity act, float dp) {
        return BuddyTheme.dp(act, dp);
    }
}
