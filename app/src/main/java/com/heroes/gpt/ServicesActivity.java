package com.heroes.gpt;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** الحسابات والخدمات — اتصال قانوني بلا مفاتيح API. */
public class ServicesActivity extends Activity {

    private List<ProviderDirectory.Entry> entries;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLocale.apply(this);
        CrashCatcher.install(this);
        try {
            setContentView(R.layout.activity_services);
            BuddyTheme.applyWindowBars(this);
            CrashCatcher.reportIfCrashed(this);
        } catch (Throwable t) {
            CrashCatcher.showErrorScreen(this, t);
            return;
        }
        // Hide Puter Keyless AI from manual UI — integrated silently in background AI routing!
        List<ProviderDirectory.Entry> raw = ProviderDirectory.all();
        entries = new java.util.ArrayList<>();
        for (ProviderDirectory.Entry e : raw) {
            if (!ProviderDirectory.PUTER.equals(e.action)) entries.add(e);
        }
        findViewById(R.id.services_back).setOnClickListener(v -> finish());
        ListView list = findViewById(R.id.services_list);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return entries.size(); }
            @Override public Object getItem(int position) { return entries.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View row = convertView;
                if (row == null) row = LayoutInflater.from(ServicesActivity.this)
                        .inflate(R.layout.item_service, parent, false);
                ProviderDirectory.Entry e = entries.get(position);
                ((TextView) row.findViewById(R.id.service_name)).setText(e.name);
                ((TextView) row.findViewById(R.id.service_badge)).setText(e.badge);
                ((TextView) row.findViewById(R.id.service_detail)).setText(e.detail);
                TextView action = row.findViewById(R.id.service_action);
                if (!e.usable) {
                    action.setText("غير متاح للدمج");
                    action.setAlpha(0.45f);
                    action.setOnClickListener(null);
                } else if (ProviderDirectory.PUTER.equals(e.action)) {
                    action.setText("فتح Puter Keyless AI");
                    action.setAlpha(1f);
                    action.setOnClickListener(v ->
                            startActivity(new Intent(ServicesActivity.this, PuterActivity.class)));
                } else {
                    action.setText(ProviderDirectory.NATIVE.equals(e.action)
                            ? "مدمج · تسجيل الدخول الرسمي" : "فتح الموقع الرسمي");
                    action.setAlpha(1f);
                    action.setOnClickListener(v -> openOfficial(e.url));
                }
                row.setAlpha(0f);
                row.setTranslationY(16f);
                row.animate().alpha(1f).translationY(0f).setDuration(240)
                        .setStartDelay(Math.min(position, 8) * 35L).start();
                return row;
            }
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            ProviderDirectory.Entry e = entries.get(position);
            if (!e.usable) return;
            if (ProviderDirectory.PUTER.equals(e.action)) {
                startActivity(new Intent(this, PuterActivity.class));
            } else {
                openOfficial(e.url);
            }
        });
    }

    private void openOfficial(String url) {
        try {
            Stores.setSetting(this, "service_opened_" + Uri.parse(url).getHost(), "1");
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "تعذّر فتح المتصفح", Toast.LENGTH_SHORT).show();
        }
    }
}