package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Optional reference playbooks; separate from the existing executable skills switches. */
final class SkillReferenceSheet {
    private static final String KEY = "selected_reference_skills";
    private SkillReferenceSheet() {}
    static List<String> selected(Context ctx) {
        List<String> result = new ArrayList<>();
        for (String s : Stores.setting(ctx, KEY).split(",")) {
            if (!s.trim().isEmpty() && result.size() < 3) result.add(s.trim());
        }
        return result;
    }
    static void show(Activity act) {
        final Set<String> chosen = new LinkedHashSet<>(selected(act));
        final List<SkillLibrary.Entry> catalog = new ArrayList<>();
        final List<SkillLibrary.Entry> filtered = new ArrayList<>();
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * act.getResources().getDisplayMetrics().density + .5f);
        box.setPadding(pad, 0, pad, 0);
        TextView note = new TextView(act);
        note.setText(AppLocale.t(act, "Offline reference text, not executable tools. Choose up to 3.",
                "نصوص مرجعية محلية وليست أدوات تنفيذ. اختر حتى 3."));
        box.addView(note);
        EditText search = new EditText(act);
        search.setSingleLine(true);
        search.setHint(AppLocale.t(act, "Search references", "بحث في المراجع"));
        box.addView(search);
        ListView list = new ListView(act);
        box.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (360 * act.getResources().getDisplayMetrics().density + .5f)));
        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return filtered.size(); }
            @Override public Object getItem(int position) { return filtered.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View old, ViewGroup parent) {
                View row = old == null ? act.getLayoutInflater().inflate(R.layout.item_skill, parent, false) : old;
                SkillLibrary.Entry e = filtered.get(position);
                ((TextView) row.findViewById(R.id.skill_name)).setText(e.name);
                ((TextView) row.findViewById(R.id.skill_desc)).setText(e.description);
                row.findViewById(R.id.skill_check).setVisibility(chosen.contains(e.name) ? View.VISIBLE : View.INVISIBLE);
                return row;
            }
        };
        list.setAdapter(adapter);
        Runnable filter = () -> {
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            filtered.clear();
            for (SkillLibrary.Entry e : catalog) {
                if (q.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(q)
                        || e.description.toLowerCase(Locale.ROOT).contains(q)) filtered.add(e);
            }
            note.setText(AppLocale.t(act, catalog.size() + " references · " + chosen.size() + " selected (max 3)",
                    catalog.size() + " مرجع · المختار " + chosen.size() + " (حتى 3)"));
            adapter.notifyDataSetChanged();
        };
        list.setOnItemClickListener((p, v, position, id) -> {
            String name = filtered.get(position).name;
            if (chosen.contains(name)) chosen.remove(name);
            else if (chosen.size() < 3) chosen.add(name);
            else Toast.makeText(act, AppLocale.t(act, "Choose up to 3", "اختر حتى 3"), Toast.LENGTH_SHORT).show();
            filter.run();
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { filter.run(); }
        });
        AlertDialog dialog = new AlertDialog.Builder(act)
                .setTitle(AppLocale.t(act, "Design & coding references", "مراجع التصميم والبرمجة"))
                .setView(box)
                .setPositiveButton(R.string.save, (d, w) -> Stores.setSetting(act, KEY, String.join(",", chosen)))
                .setNegativeButton(R.string.cancel, null).create();
        dialog.show();
        new Thread(() -> {
            List<SkillLibrary.Entry> loaded = SkillLibrary.catalog(act.getApplicationContext());
            act.runOnUiThread(() -> {
                if (!dialog.isShowing() || act.isFinishing()) return;
                catalog.addAll(loaded); filter.run();
            });
        }, "skill-references").start();
    }
}
