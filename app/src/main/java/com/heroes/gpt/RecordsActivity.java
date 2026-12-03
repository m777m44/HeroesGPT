package com.heroes.gpt;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * السجلات 🗂 — شاشة موحّدة لكل الجلسات المحفوظة (نفس فكرة لوحة Vibe الجانبية):
 * شريط بحث + زر «محادثة جديدة» + تبويبات (الكل / 📌 مثبت) + قائمة سجلات
 * مع تثبيت، فتح، نسخ، تصدير، حذف.
 */
public class RecordsActivity extends Activity {

    private final List<Stores.SavedChat> shown = new ArrayList<>();
    private RecordsAdapter adapter;
    private String query = "";
    private boolean onlyPinned = false;
    private TextView tabAll, tabPinned, empty;
    private final SimpleDateFormat df =
            new SimpleDateFormat("d MMM yyyy • HH:mm", new Locale("ar"));

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashCatcher.install(this);
        try {
            setContentView(R.layout.activity_records);
            CrashCatcher.reportIfCrashed(this);
        } catch (Throwable t) {
            CrashCatcher.showErrorScreen(this, t);
            return;
        }

        TextView title = findViewById(R.id.rec_title);
        title.setShadowLayer(22, 0, 0, 0x99D77757);

        findViewById(R.id.rec_back).setOnClickListener(v -> finish());
        findViewById(R.id.rec_new).setOnClickListener(v -> finish()); // محادثة جديدة = عودة للكونسول

        EditText search = findViewById(R.id.rec_search);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c2) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c2) { }
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim();
                reload();
            }
        });

        tabAll = findViewById(R.id.rec_tab_all);
        tabPinned = findViewById(R.id.rec_tab_pinned);
        tabAll.setOnClickListener(v -> { onlyPinned = false; restyleTabs(); reload(); });
        tabPinned.setOnClickListener(v -> { onlyPinned = true; restyleTabs(); reload(); });

        empty = findViewById(R.id.rec_empty);
        ListView lv = findViewById(R.id.rec_list);
        adapter = new RecordsAdapter();
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((p, v, pos, id) -> openRecord(pos));
        lv.setOnItemLongClickListener((p, v, pos, id) -> { recordActions(pos); return true; });

        reload();
    }

    private void restyleTabs() {
        // النشط: خلفية accent ونص داكن — غير النشط: سطح 2 ونص خافت
        tabAll.setBackgroundResource(onlyPinned
                ? R.drawable.bg_pill_off : R.drawable.bg_pill_on);
        tabAll.setTextColor(onlyPinned ? 0xFF999999 : 0xFF07070B);
        tabPinned.setBackgroundResource(onlyPinned
                ? R.drawable.bg_pill_on : R.drawable.bg_pill_off);
        tabPinned.setTextColor(onlyPinned ? 0xFF07070B : 0xFF999999);
    }

    private boolean isPinned(Stores.SavedChat sc) {
        return "1".equals(Stores.setting(this, "rec_pin_" + sc.id));
    }

    private void reload() {
        shown.clear();
        List<Stores.SavedChat> all = Stores.chats(this);
        for (Stores.SavedChat sc : all) {
            if (onlyPinned && !isPinned(sc)) continue;
            if (!query.isEmpty()
                    && !sc.title.toLowerCase().contains(query.toLowerCase())
                    && !sc.preview.toLowerCase().contains(query.toLowerCase())) continue;
            shown.add(sc);
        }
        // المثبّت أولاً ثم الأحدث
        shown.sort((a, b) -> {
            int pa = isPinned(a) ? 0 : 1, pb = isPinned(b) ? 0 : 1;
            if (pa != pb) return pa - pb;
            return Long.compare(b.createdAt, a.createdAt);
        });
        adapter.notifyDataSetChanged();
        empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openRecord(int pos) {
        final Stores.SavedChat sc = shown.get(pos);
        TextView tv = new TextView(this);
        tv.setText(sc.text);
        tv.setTextIsSelectable(true);
        tv.setPadding(48, 40, 48, 24);
        tv.setTextSize(14f);
        tv.setTextColor(0xFFEDEBE6);
        new android.app.AlertDialog.Builder(this)
                .setTitle(sc.title)
                .setView(tv)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private void recordActions(int pos) {
        final Stores.SavedChat sc = shown.get(pos);
        boolean pinned = isPinned(sc);
        List<String> opts = new ArrayList<>();
        opts.add(pinned ? getString(R.string.records_unpin) : getString(R.string.records_pin));
        opts.add(getString(R.string.search_copy));
        opts.add(getString(R.string.records_export));
        opts.add(getString(R.string.records_delete));
        new android.app.AlertDialog.Builder(this)
                .setTitle(sc.title)
                .setItems(opts.toArray(new String[0]), (d, w) -> {
                    String c = opts.get(w);
                    if (c.equals(getString(R.string.records_pin))) {
                        Stores.setSetting(this, "rec_pin_" + sc.id, "1");
                        Toast.makeText(this, "📌 " + getString(R.string.records_pinned_done), Toast.LENGTH_SHORT).show();
                        reload();
                    } else if (c.equals(getString(R.string.records_unpin))) {
                        Stores.setSetting(this, "rec_pin_" + sc.id, "");
                        Toast.makeText(this, getString(R.string.records_unpinned_done), Toast.LENGTH_SHORT).show();
                        reload();
                    } else if (c.equals(getString(R.string.search_copy))) {
                        Utils.copy(this, sc.text);
                        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
                    } else if (c.equals(getString(R.string.records_export))) {
                        Intent i = new Intent(Intent.ACTION_SEND);
                        i.setType("text/plain");
                        i.putExtra(Intent.EXTRA_SUBJECT, sc.title);
                        i.putExtra(Intent.EXTRA_TEXT, sc.text);
                        startActivity(Intent.createChooser(i, getString(R.string.records_export)));
                    } else {
                        Stores.deleteChat(this, sc.id);
                        Toast.makeText(this, R.string.records_deleted, Toast.LENGTH_SHORT).show();
                        reload();
                    }
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private class RecordsAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int position) { return shown.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = getLayoutInflater().inflate(R.layout.item_record, parent, false);
            }
            Stores.SavedChat sc = shown.get(position);
            TextView title = v.findViewById(R.id.rec_item_title);
            TextView preview = v.findViewById(R.id.rec_item_preview);
            TextView date = v.findViewById(R.id.rec_item_date);
            title.setText((isPinned(sc) ? "📌 " : "") + sc.title);
            preview.setText(sc.preview == null ? "" : sc.preview);
            date.setText(df.format(new Date(sc.createdAt)));
            return v;
        }
    }
}
