package com.heroes.gpt;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * v28 — the skills sheet. Every skill of {@link SkillCatalog} has a {@link GlowSwitch}
 * (turquoise = on, red = off). Skills are on by default; the assistant picks the matching ones
 * for each request by itself, so the user only switches off what they do not want used.
 */
public final class SkillsSheet {

    private static final String KEY_DISABLED = "skills_disabled";
    private static final String KEY_AUTO = "skills_auto";

    private SkillsSheet() { }

    /** Ids of the skills the user switched off. */
    public static Set<String> disabled(Context c) {
        return SkillCatalog.parseDisabled(Stores.setting(c, KEY_DISABLED));
    }

    /** False when the user switched the whole skills system off. */
    public static boolean autoMode(Context c) {
        return !"0".equals(Stores.setting(c, KEY_AUTO));
    }

    /** The system-prompt block for a request; empty when skills are off or nothing matches. */
    public static String promptFor(Context c, String userPrompt) {
        try {
            if (!autoMode(c)) return "";
            return SkillCatalog.promptBlock(SkillCatalog.autoSelect(userPrompt, disabled(c), 8));
        } catch (Throwable t) {
            return "";
        }
    }

    /** Names of the skills picked for a request, for the reasoning trace. */
    public static String pickedNames(Context c, String userPrompt) {
        try {
            if (!autoMode(c)) return "";
            StringBuilder sb = new StringBuilder();
            for (SkillCatalog.Skill s : SkillCatalog.autoSelect(userPrompt, disabled(c), 8)) {
                if (s.always) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append(s.id);
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** A list entry: a category header or a skill. */
    private static final class Row {
        final String category;
        final SkillCatalog.Skill skill;
        Row(String category, SkillCatalog.Skill skill) { this.category = category; this.skill = skill; }
    }

    public static void show(final Activity act, final Runnable onChanged) {
        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final boolean arabic = AppLocale.isArabic(act);
        final int text = BuddyTheme.text(act);
        final int dim = BuddyTheme.textDim(act);
        final int acc = BuddyTheme.accent(act);
        final Set<String> off = disabled(act);

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ThemeWrapper.panelPx(act, dp(act, 26), true));
        root.setPadding(dp(act, 16), dp(act, 10), dp(act, 16), dp(act, 8));

        View handle = new View(act);
        handle.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(dim, 90), 0, dp(act, 99), 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(act, 42), dp(act, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(act, 10);
        root.addView(handle, hlp);

        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(act);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(act);
        title.setText(AppLocale.t(act, "Skills", "المهارات"));
        title.setTextColor(text);
        title.setTextSize(18f);
        title.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
        final TextView sub = new TextView(act);
        sub.setTextColor(dim);
        sub.setTextSize(11.5f);
        titles.addView(title);
        titles.addView(sub);
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView autoLabel = new TextView(act);
        autoLabel.setText(AppLocale.t(act, "Automatic", "تلقائي"));
        autoLabel.setTextColor(dim);
        autoLabel.setTextSize(12f);
        autoLabel.setPadding(0, 0, dp(act, 6), 0);
        head.addView(autoLabel);
        final GlowSwitch auto = new GlowSwitch(act);
        auto.setChecked(autoMode(act));
        auto.setContentDescription(AppLocale.t(act, "Use skills automatically", "استخدام المهارات تلقائيًا"));
        head.addView(auto);
        root.addView(head);
        TextView references = new TextView(act);
        references.setText(AppLocale.t(act, "Browse 1,000+ offline reference playbooks  ›", "تصفح أكثر من 1000 مرجع محلي  ›"));
        references.setTextColor(acc);
        references.setTextSize(12f);
        references.setPadding(dp(act, 4), dp(act, 10), dp(act, 4), dp(act, 10));
        references.setOnClickListener(v -> { dialog.dismiss(); SkillReferenceSheet.show(act); });
        root.addView(references);

        final Runnable updateSub = () -> sub.setText(arabic
                ? ("مفعّل " + SkillCatalog.enabledCount(off) + " من " + SkillCatalog.size()
                + " · يختار الذكاء المناسب منها لكل طلب")
                : (SkillCatalog.enabledCount(off) + " of " + SkillCatalog.size()
                + " on · the assistant picks the matching ones per request"));
        updateSub.run();

        final EditText search = new EditText(act);
        search.setHint(AppLocale.t(act, "Search skills", "ابحث في المهارات"));
        search.setSingleLine(true);
        search.setTextSize(14f);
        search.setTextColor(text);
        search.setHintTextColor(BuddyTheme.textFaint(act));
        search.setBackground(Glass.chip(act, dp(act, 14), false));
        search.setPadding(dp(act, 14), dp(act, 10), dp(act, 14), dp(act, 10));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(act, 12);
        slp.bottomMargin = dp(act, 8);
        root.addView(search, slp);

        final List<Row> rows = new ArrayList<>();
        final ListView list = new ListView(act);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(0);
        list.setVerticalScrollBarEnabled(false);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setCacheColorHint(Color.TRANSPARENT);

        final Runnable save = () -> {
            Stores.setSetting(act, KEY_DISABLED, SkillCatalog.joinDisabled(off));
            updateSub.run();
            if (onChanged != null) onChanged.run();
        };

        final BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return rows.size(); }
            @Override public Object getItem(int position) { return rows.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public int getViewTypeCount() { return 2; }
            @Override public int getItemViewType(int position) { return rows.get(position).skill == null ? 0 : 1; }
            @Override public boolean isEnabled(int position) { return false; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                final Row row = rows.get(position);
                if (row.skill == null) return headerView(row, convertView);
                return skillView(row.skill, convertView);
            }

            private View headerView(final Row row, View convertView) {
                LinearLayout v = (LinearLayout) convertView;
                TextView name;
                TextView toggle;
                if (v == null) {
                    v = new LinearLayout(act);
                    v.setOrientation(LinearLayout.HORIZONTAL);
                    v.setGravity(Gravity.CENTER_VERTICAL);
                    v.setPadding(dp(act, 2), dp(act, 14), dp(act, 2), dp(act, 6));
                    name = new TextView(act);
                    name.setTextColor(acc);
                    name.setTextSize(11f);
                    name.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
                    name.setLetterSpacing(0.05f);
                    v.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    toggle = new TextView(act);
                    toggle.setTextSize(11f);
                    toggle.setTextColor(dim);
                    toggle.setPadding(dp(act, 10), dp(act, 5), dp(act, 10), dp(act, 5));
                    toggle.setBackground(Glass.chip(act, dp(act, 99), false));
                    v.addView(toggle);
                } else {
                    name = (TextView) v.getChildAt(0);
                    toggle = (TextView) v.getChildAt(1);
                }
                final List<SkillCatalog.Skill> in = SkillCatalog.inCategory(row.category);
                int on = 0;
                for (SkillCatalog.Skill s : in) if (!off.contains(s.id)) on++;
                name.setText(SkillCatalog.categoryTitle(row.category, arabic).toUpperCase() + "  " + on + "/" + in.size());
                final boolean allOn = on == in.size();
                toggle.setText(allOn
                        ? AppLocale.t(act, "Turn all off", "إيقاف الكل")
                        : AppLocale.t(act, "Turn all on", "تشغيل الكل"));
                toggle.setOnClickListener(x -> {
                    for (SkillCatalog.Skill s : in) {
                        if (allOn) off.add(s.id);
                        else off.remove(s.id);
                    }
                    save.run();
                    notifyDataSetChanged();
                });
                return v;
            }

            private View skillView(final SkillCatalog.Skill skill, View convertView) {
                LinearLayout v = (LinearLayout) convertView;
                TextView name, desc;
                GlowSwitch sw;
                if (v == null) {
                    v = new LinearLayout(act);
                    v.setOrientation(LinearLayout.HORIZONTAL);
                    v.setGravity(Gravity.CENTER_VERTICAL);
                    v.setPadding(dp(act, 12), dp(act, 9), dp(act, 8), dp(act, 9));
                    LinearLayout col = new LinearLayout(act);
                    col.setOrientation(LinearLayout.VERTICAL);
                    name = new TextView(act);
                    name.setTextColor(text);
                    name.setTextSize(13.5f);
                    name.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
                    name.setSingleLine(true);
                    desc = new TextView(act);
                    desc.setTextColor(dim);
                    desc.setTextSize(11.5f);
                    desc.setMaxLines(2);
                    col.addView(name);
                    col.addView(desc);
                    v.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    sw = new GlowSwitch(act);
                    v.addView(sw);
                } else {
                    LinearLayout col = (LinearLayout) v.getChildAt(0);
                    name = (TextView) col.getChildAt(0);
                    desc = (TextView) col.getChildAt(1);
                    sw = (GlowSwitch) v.getChildAt(1);
                }
                name.setText(skill.id);
                desc.setText(skill.desc);
                sw.setOnChangeListener(null);
                sw.setChecked(!off.contains(skill.id));
                sw.setContentDescription(skill.id);
                sw.setOnChangeListener((view, checked) -> {
                    if (checked) off.remove(skill.id);
                    else off.add(skill.id);
                    save.run();
                    // Refresh the "n/m" of the category header without rebuilding switches mid-animation.
                    list.postDelayed(this::notifyDataSetChanged, 220L);
                });
                return v;
            }
        };

        final Runnable fill = () -> {
            rows.clear();
            String q = search.getText().toString().trim();
            List<SkillCatalog.Skill> hits = SkillCatalog.search(q);
            for (String cat : SkillCatalog.CATEGORIES) {
                boolean headerAdded = false;
                for (SkillCatalog.Skill s : hits) {
                    if (!s.category.equals(cat)) continue;
                    if (!headerAdded) { rows.add(new Row(cat, null)); headerAdded = true; }
                    rows.add(new Row(cat, s));
                }
            }
            adapter.notifyDataSetChanged();
        };
        list.setAdapter(adapter);
        fill.run();
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { fill.run(); }
        });

        auto.setOnChangeListener((view, checked) -> {
            Stores.setSetting(act, KEY_AUTO, checked ? "1" : "0");
            list.setAlpha(checked ? 1f : 0.45f);
            if (onChanged != null) onChanged.run();
        });
        list.setAlpha(autoMode(act) ? 1f : 0.45f);

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, act, 0.5f, 28);
            int h = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.84f);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, h);
            w.setGravity(Gravity.BOTTOM);
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
    }

    private static int dp(Context c, float v) {
        return BuddyTheme.dp(c, v);
    }
}
