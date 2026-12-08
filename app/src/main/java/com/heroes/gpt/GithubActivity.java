package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.List;

/**
 * v8.3 — مركز GitHub الكامل بتصميم تطبيق Vibe AI:
 * شريط تدرّج متحرك، مستودعات بذاكرة فورية (cache-first)، شبكة/قائمة، بحث،
 * نجمة/Fork/فروع، رفع مع فحص أسرار وقوالب كومِت، نقاط XP وإنجازات وخريطة حرارية،
 * احتفال Confetti، والسجل المذكّر الذي يتذكر كل شيء.
 */
public class GithubActivity extends Activity {

    private static final int REQ_PICK_FILES = 9101;
    private static final int REQ_PICK_FOLDER = 9102;

    private LinearLayout loginPanel;
    private LinearLayout accountPanel;
    private LinearLayout reposBox;
    private TextView whoami;
    private TextView repoShow;
    private TextView xpText;
    private TextView statsText;
    private ProgressBar xpBar;
    private EditText tokenInput;
    private EditText searchInput;

    private final List<Github.Repo> repos = new java.util.ArrayList<>();
    private List<Github.Entry> pendingEntries;
    private String pendingPrefix = "HeroesGPT/uploads";
    private boolean grid = false;
    private int sortMode = 0; // 0=الأحدث، 1=النجوم، 2=الاسم
    private volatile boolean lastRefreshFailed = false;
    private ConnectivityManager.NetworkCallback netCallback;
    private boolean netRegistered = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashCatcher.install(this);
        setContentView(R.layout.activity_github);
        loginPanel = findViewById(R.id.gh_login_panel);
        accountPanel = findViewById(R.id.gh_account_panel);
        reposBox = findViewById(R.id.gh_repo_list);
        whoami = findViewById(R.id.gh_whoami);
        repoShow = findViewById(R.id.gh_repo_show);
        xpText = findViewById(R.id.gh_xp_text);
        statsText = findViewById(R.id.gh_stats_text);
        xpBar = findViewById(R.id.gh_xp_bar);
        tokenInput = findViewById(R.id.gh_token_input);
        searchInput = findViewById(R.id.gh_search);

        // v8.4 — الشريط الجانبي الأيسر: كل الأزرار داخل درج منزلق
        final android.view.View drawer = findViewById(R.id.gh_drawer);
        final android.view.View scrim = findViewById(R.id.gh_scrim);
        drawer.post(() -> drawer.setTranslationX(-drawer.getWidth()));
        findViewById(R.id.gh_menu_btn).setOnClickListener(v -> {
            scrim.setVisibility(View.VISIBLE);
            drawer.animate().translationX(0f).setDuration(220).start();
        });
        android.view.View.OnClickListener hideDrawer = v -> {
            drawer.animate().translationX(-drawer.getWidth()).setDuration(200)
                    .withEndAction(() -> scrim.setVisibility(View.GONE)).start();
        };
        scrim.setOnClickListener(hideDrawer);
        findViewById(R.id.gh_close_drawer).setOnClickListener(hideDrawer);
        findViewById(R.id.gh_toggle_btn2).setOnClickListener(v -> {
            grid = !grid;
            Stores.setSetting(this, "gh_grid", grid ? "1" : "");
            renderRepos();
            hideDrawer.onClick(v);
        });
        findViewById(R.id.gh_sort_btn).setOnClickListener(v -> {
            sortMode = (sortMode + 1) % 3;
            String label = sortMode == 1 ? getString(R.string.gh_sort_stars)
                    : sortMode == 2 ? getString(R.string.gh_sort_name)
                    : getString(R.string.gh_sort_updated);
            Toast.makeText(this, getString(R.string.gh_sort_applied, label), Toast.LENGTH_SHORT).show();
            renderRepos();
        });
        TextView drawerVer = findViewById(R.id.gh_drawer_version);
        drawerVer.setText("HeroesGPT v" + Updater.currentVersionName(this) + " • " + getString(R.string.gh_drawer_tagline));

        findViewById(R.id.gh_login_btn).setOnClickListener(v -> login());
        findViewById(R.id.gh_open_config).setOnClickListener(v ->
                Utils.openUrl(this, Github.CONFIG_URL));
        findViewById(R.id.gh_logout_btn).setOnClickListener(v -> {
            Stores.setSetting(this, "gh_token", "");
            Stores.setSetting(this, "gh_login", "");
            Stores.setSetting(this, "gh_repo", "");
            refresh();
            Toast.makeText(this, R.string.gh_logged_out, Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.gh_new_repo).setOnClickListener(v -> newRepo());
        findViewById(R.id.gh_browse).setOnClickListener(v -> browse());
        findViewById(R.id.gh_push_last).setOnClickListener(v -> pushLastRun());
        findViewById(R.id.gh_build).setOnClickListener(v -> buildApk());
        findViewById(R.id.gh_open_web).setOnClickListener(v -> openRepoWeb());
        findViewById(R.id.gh_upload_files).setOnClickListener(v -> pickFiles());
        findViewById(R.id.gh_upload_folder).setOnClickListener(v -> pickFolder());
        findViewById(R.id.gh_mem_btn).setOnClickListener(v ->
                startActivity(new Intent(this, MemoryLogActivity.class)));
        findViewById(R.id.gh_ach_btn).setOnClickListener(v -> showAchievements());
        findViewById(R.id.gh_toggle_btn).setOnClickListener(v -> {
            grid = !grid;
            Stores.setSetting(this, "gh_grid", grid ? "1" : "");
            renderRepos();
        });
        findViewById(R.id.gh_refresh_btn).setOnClickListener(v -> refreshRepos(true));
        searchInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c2) { }
            public void onTextChanged(CharSequence s, int a, int b, int c2) { renderRepos(); }
            public void afterTextChanged(android.text.Editable s) { }
        });

        grid = !Stores.setting(this, "gh_grid").isEmpty();

        // ذاكرة فورية — المستودعات تظهر قبل أي اتصال (cache-first)
        repos.addAll(loadCache());
        renderRepos();

        refresh();
        if (!Stores.setting(this, "gh_token").isEmpty()) refreshRepos(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerNetRetry();
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterNetRetry();
    }

    /** إعادة المحاولة تلقائيًا عند عودة الاتصال (NetworkCallback كما في المصدر) */
    private void registerNetRetry() {
        if (netRegistered) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;
            netCallback = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network network) {
                    if (lastRefreshFailed
                            && !Stores.setting(GithubActivity.this, "gh_token").isEmpty()) {
                        runOnUiThread(() -> refreshRepos(false));
                    }
                }
            };
            cm.registerNetworkCallback(
                    new android.net.NetworkRequest.Builder()
                            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                    netCallback);
            netRegistered = true;
        } catch (Exception ignored) { }
    }

    private void unregisterNetRetry() {
        if (!netRegistered) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null && netCallback != null) cm.unregisterNetworkCallback(netCallback);
        } catch (Exception ignored) { }
        netRegistered = false;
    }

    // ================= واجهة الحساب والنقاط =================

    private void refresh() {
        String token = Stores.setting(this, "gh_token");
        String login = Stores.setting(this, "gh_login");
        String repo = Stores.setting(this, "gh_repo");
        loginPanel.setVisibility(token.isEmpty() ? View.VISIBLE : View.GONE);
        accountPanel.setVisibility(token.isEmpty() ? View.GONE : View.VISIBLE);
        whoami.setText(login.isEmpty() ? "..." : getString(R.string.gh_welcome, login));
        repoShow.setText(repo.isEmpty() ? getString(R.string.gh_no_repo)
                : getString(R.string.gh_linked_repo, repo));

        int level = Gamification.level(this);
        int into = Gamification.xp(this);
        int need = Gamification.xpForLevel(level);
        xpBar.setMax(need);
        xpBar.setProgress(into);
        xpText.setText(getString(R.string.gh_xp_line, Gamification.rank(this), level, into, need));
        statsText.setText(getString(R.string.gh_stats_line,
                Gamification.uploads(this), Gamification.totalFiles(this),
                Gamification.streak(this), Gamification.earnedCount(this)));
    }

    // ================= المستودعات: ذاكرة + شبكة =================

    private File cacheFile() {
        File dir = new File(getFilesDir(), "data");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "gh_repos_cache.json");
    }

    private List<Github.Repo> loadCache() {
        List<Github.Repo> out = new java.util.ArrayList<>();
        try {
            File f = cacheFile();
            if (!f.exists()) return out;
            FileInputStream fi = new FileInputStream(f);
            byte[] buf = new byte[(int) Math.min(f.length(), 2L * 1024 * 1024)];
            int n = fi.read(buf);
            fi.close();
            if (n <= 0) return out;
            JSONArray a = new JSONArray(new String(buf, 0, n, "UTF-8"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Github.Repo r = new Github.Repo();
                r.fullName = o.optString("full_name", "");
                r.description = o.optString("description", "");
                r.isPrivate = o.optBoolean("private", false);
                r.stars = o.optLong("stars", 0);
                if (!r.fullName.isEmpty()) out.add(r);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private void saveCache(List<Github.Repo> list) {
        try {
            JSONArray a = new JSONArray();
            for (Github.Repo r : list) {
                JSONObject o = new JSONObject();
                o.put("full_name", r.fullName);
                o.put("description", r.description == null ? "" : r.description);
                o.put("private", r.isPrivate);
                o.put("stars", r.stars);
                a.put(o);
            }
            FileOutputStream fo = new FileOutputStream(cacheFile());
            fo.write(a.toString().getBytes("UTF-8"));
            fo.close();
        } catch (Exception ignored) { }
    }

    private void refreshRepos(final boolean manual) {
        final String token = Stores.setting(this, "gh_token");
        if (token.isEmpty()) return;
        new Thread(() -> {
            try {
                List<Github.Repo> all = Github.myReposAll(token);
                repos.clear();
                repos.addAll(all);
                saveCache(all);
                lastRefreshFailed = false;
                runOnUiThread(this::renderRepos);
            } catch (Exception e) {
                lastRefreshFailed = true;
                if (manual) {
                    runOnUiThread(() -> Toast.makeText(this,
                            getString(R.string.gh_repos_failed,
                                    e.getMessage() == null ? "خطأ" : e.getMessage()),
                            Toast.LENGTH_LONG).show());
                }
            }
        }).start();
    }

    private void renderRepos() {
        if (reposBox == null) return;
        reposBox.removeAllViews();
        if (repos.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.gh_no_repos);
            empty.setTextColor(Color.parseColor("#999999"));
            empty.setTextSize(13);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(24), 0, dp(24));
            reposBox.addView(empty);
            return;
        }
        String q = searchInput.getText().toString().trim().toLowerCase();
        List<Github.Repo> shown = new java.util.ArrayList<>();
        for (Github.Repo r : repos) {
            if (q.isEmpty() || r.fullName.toLowerCase().contains(q)
                    || (r.description != null && r.description.toLowerCase().contains(q))) {
                shown.add(r);
            }
        }
        if (sortMode == 1) {
            java.util.Collections.sort(shown, (a, b) -> Long.compare(b.stars, a.stars));
        } else if (sortMode == 2) {
            java.util.Collections.sort(shown, (a, b) -> a.fullName.compareToIgnoreCase(b.fullName));
        }
        if (shown.isEmpty()) {
            TextView none = new TextView(this);
            none.setText(R.string.search_no_results);
            none.setTextColor(Color.parseColor("#999999"));
            none.setTextSize(13);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(16), 0, dp(16));
            reposBox.addView(none);
            return;
        }
        if (!grid) {
            for (Github.Repo r : shown) reposBox.addView(repoCard(r));
        } else {
            int i = 0;
            while (i < shown.size()) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                Github.Repo a = shown.get(i++);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(0, dp(4), dp(4), dp(4));
                row.addView(repoCard(a), lp);
                if (i < shown.size()) {
                    Github.Repo b = shown.get(i++);
                    LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    lp2.setMargins(dp(4), dp(4), 0, dp(4));
                    row.addView(repoCard(b), lp2);
                } else {
                    View spacer = new View(this);
                    spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 0, 1f));
                    row.addView(spacer);
                }
                reposBox.addView(row);
            }
        }
    }

    @Override
    public void onBackPressed() {
        android.view.View drawer = findViewById(R.id.gh_drawer);
        android.view.View scrim = findViewById(R.id.gh_scrim);
        if (scrim.getVisibility() == View.VISIBLE) {
            drawer.animate().translationX(-drawer.getWidth()).setDuration(200)
                    .withEndAction(() -> scrim.setVisibility(View.GONE)).start();
            return;
        }
        super.onBackPressed();
    }

    private View repoCard(final Github.Repo r) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));

        TextView name = new TextView(this);
        name.setText((r.isPrivate ? "🔒 " : "") + r.fullName);
        name.setTextColor(Color.parseColor("#D77757"));
        name.setTextSize(14);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setMaxLines(1);
        card.addView(name);

        TextView desc = new TextView(this);
        String d = r.description == null || r.description.isEmpty()
                ? getString(R.string.gh_no_desc) : r.description;
        desc.setText(d);
        desc.setTextColor(Color.parseColor("#999999"));
        desc.setTextSize(12);
        desc.setMaxLines(2);
        card.addView(desc);

        TextView meta = new TextView(this);
        meta.setText("★ " + r.stars + (r.isPrivate ? "  •  " + getString(R.string.gh_private) : ""));
        meta.setTextColor(Color.parseColor("#E8A88C"));
        meta.setTextSize(11);
        meta.setPadding(0, dp(3), 0, 0);
        card.addView(meta);

        card.setOnClickListener(v -> repoActions(r));
        return card;
    }

    // ================= قائمة إجراءات المستودع =================

    private void repoActions(final Github.Repo r) {
        busy(R.string.gh_checking, (dlg) -> {
            final String token = Stores.setting(this, "gh_token");
            final boolean starred = Github.isStarred(token, r.fullName);
            dlg.dismiss();
            runOnUiThread(() -> {
                String[] items = new String[]{
                        getString(R.string.gh_set_current),
                        starred ? getString(R.string.gh_unstar) : getString(R.string.gh_star),
                        getString(R.string.gh_fork),
                        getString(R.string.gh_new_branch),
                        getString(R.string.gh_upload_here),
                        getString(R.string.gh_open_web)
                };
                new AlertDialog.Builder(this)
                        .setTitle(r.fullName)
                        .setItems(items, (d2, which) -> {
                            if (which == 0) {
                                Stores.setSetting(this, "gh_repo", r.fullName);
                                refresh();
                                Toast.makeText(this,
                                        getString(R.string.gh_linked_repo, r.fullName),
                                        Toast.LENGTH_SHORT).show();
                            } else if (which == 1) {
                                toggleStar(token, r.fullName, !starred);
                            } else if (which == 2) {
                                doFork(token, r.fullName);
                            } else if (which == 3) {
                                newBranchDialog(token, r.fullName);
                            } else if (which == 4) {
                                Stores.setSetting(this, "gh_repo", r.fullName);
                                refresh();
                                pickFiles();
                            } else {
                                Utils.openUrl(this, "https://github.com/" + r.fullName);
                            }
                        })
                        .setNegativeButton(R.string.close, null)
                        .show();
            });
        });
    }

    private void toggleStar(final String token, final String repo, final boolean star) {
        busy(star ? R.string.gh_starring : R.string.gh_unstarring, (dlg) -> {
            Exception[] err = {null};
            try { Github.setStar(token, repo, star); } catch (Exception e) { err[0] = e; }
            final Exception e0 = err[0];
            dlg.dismiss();
            runOnUiThread(() -> {
                if (e0 != null) toastErr(e0);
                else {
                    MemoryLog.log(this, "repo", star ? "⭐" : "☆",
                            (star ? "نجمة: " : "أُزيلت النجمة: ") + repo,
                            "", "https://github.com/" + repo);
                    Toast.makeText(this, star ? R.string.gh_starred_ok : R.string.gh_unstarred_ok,
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void doFork(final String token, final String repo) {
        busy(R.string.gh_forking, (dlg) -> {
            Exception[] err = {null};
            final String[] created = {""};
            try { created[0] = Github.fork(token, repo); } catch (Exception e) { err[0] = e; }
            final Exception e0 = err[0];
            dlg.dismiss();
            runOnUiThread(() -> {
                if (e0 != null) toastErr(e0);
                else {
                    MemoryLog.log(this, "repo", "🍴", "Fork: " + repo + " → " + created[0],
                            "", "https://github.com/" + created[0]);
                    Toast.makeText(this, getString(R.string.gh_forked_ok, created[0]),
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void newBranchDialog(final String token, final String repo) {
        View box = getLayoutInflater().inflate(R.layout.dialog_branch, null);
        final EditText nameIn = box.findViewById(R.id.br_name);
        final EditText fromIn = box.findViewById(R.id.br_from);
        fromIn.setText(Github.defaultBranch(token, repo));
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.gh_new_branch_title, repo))
                .setView(box)
                .setPositiveButton(R.string.gh_create, (d, w) -> {
                    final String name = nameIn.getText().toString().trim();
                    final String from = fromIn.getText().toString().trim();
                    if (name.isEmpty() || from.isEmpty()) {
                        Toast.makeText(this, R.string.gh_need_branch_names, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    busy(R.string.gh_branching, (dlg) -> {
                        Exception[] err = {null};
                        try { Github.createBranch(token, repo, name, from); } catch (Exception e) { err[0] = e; }
                        final Exception e0 = err[0];
                        dlg.dismiss();
                        runOnUiThread(() -> {
                            if (e0 != null) toastErr(e0);
                            else {
                                MemoryLog.log(this, "repo", "🌿",
                                        "فرع جديد: " + repo + " ← " + name,
                                        "", "https://github.com/" + repo);
                                Toast.makeText(this, getString(R.string.gh_branch_ok, name),
                                        Toast.LENGTH_SHORT).show();
                            }
                        });
                    });
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    // ================= إنشاء مستودع =================

    private void newRepo() {
        final String token = Stores.setting(this, "gh_token");
        if (token.isEmpty()) {
            Toast.makeText(this, R.string.gh_need_token, Toast.LENGTH_SHORT).show();
            return;
        }
        View box = getLayoutInflater().inflate(R.layout.dialog_new_repo, null);
        final EditText nameIn = box.findViewById(R.id.nr_name);
        final EditText descIn = box.findViewById(R.id.nr_desc);
        final CheckBox privIn = box.findViewById(R.id.nr_private);
        new AlertDialog.Builder(this)
                .setTitle(R.string.gh_new_repo)
                .setView(box)
                .setPositiveButton(R.string.gh_create, (d, w) -> {
                    final String name = nameIn.getText().toString().trim();
                    final String desc = descIn.getText().toString().trim();
                    final boolean priv = privIn.isChecked();
                    if (name.isEmpty()) {
                        Toast.makeText(this, R.string.gh_repo_name_hint, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    busy(R.string.gh_creating, (dlg) -> {
                        Exception[] err = {null};
                        final String[] full = {""};
                        try {
                            full[0] = Github.createRepo(token, name, desc, priv);
                            Stores.setSetting(this, "gh_repo", full[0]);
                        } catch (Exception e) { err[0] = e; }
                        final Exception e0 = err[0];
                        dlg.dismiss();
                        runOnUiThread(() -> {
                            if (e0 != null) toastErr(e0);
                            else {
                                MemoryLog.log(this, "repo", "✨", "إنشاء مستودع: " + full[0],
                                        desc, "https://github.com/" + full[0]);
                                refresh();
                                refreshRepos(false);
                                Toast.makeText(this, getString(R.string.gh_created, full[0]),
                                        Toast.LENGTH_LONG).show();
                            }
                        });
                    });
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    // ================= رفع الملفات: SAF + فحص أسرار + قوالب كومِت =================

    private void pickFiles() {
        if (Stores.setting(this, "gh_repo").isEmpty()) {
            Toast.makeText(this, R.string.gh_pick_repo_first, Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(i, REQ_PICK_FILES);
        } catch (Exception e) {
            Toast.makeText(this, R.string.save_failed_picker, Toast.LENGTH_LONG).show();
        }
    }

    private void pickFolder() {
        if (Stores.setting(this, "gh_repo").isEmpty()) {
            Toast.makeText(this, R.string.gh_pick_repo_first, Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        try {
            startActivityForResult(i, REQ_PICK_FOLDER);
        } catch (Exception e) {
            Toast.makeText(this, R.string.save_failed_picker, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        List<android.net.Uri> uris = new java.util.ArrayList<>();
        if (requestCode == REQ_PICK_FILES) {
            if (data.getData() != null) uris.add(data.getData());
            android.content.ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) {
                    android.net.Uri u = clip.getItemAt(i).getUri();
                    if (u != null) uris.add(u);
                }
            }
        } else if (requestCode == REQ_PICK_FOLDER) {
            if (data.getData() != null) uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        if (uris.size() > AppLimits.MAX_RECEIVED_FILES) {
            Toast.makeText(this, "Maximum is " + AppLimits.MAX_RECEIVED_FILES
                    + " files; extra files were ignored", Toast.LENGTH_LONG).show();
            uris = new java.util.ArrayList<>(uris.subList(0, AppLimits.MAX_RECEIVED_FILES));
        }
        for (android.net.Uri u : uris) {
            try {
                final int takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
                getContentResolver().takePersistableUriPermission(u, takeFlags);
            } catch (Exception ignored) { }
        }
        if (requestCode == REQ_PICK_FOLDER) uploadFolder(uris.get(0));
        else uploadPicked(uris);
    }

    /** قراءة الملفات المختارة من SAF في الخلفية ثم عرض قالب الكومِت */
    private void uploadPicked(final List<android.net.Uri> uris) {
        busy(R.string.gh_reading, (dlg) -> {
            List<Github.Entry> files = new java.util.ArrayList<>();
            StringBuilder skipped = new StringBuilder();
            for (android.net.Uri u : uris) {
                try {
                    String name = queryName(u);
                    if (name == null || name.isEmpty()) name = "file_" + files.size();
                    if (querySize(u) > 32L * 1024 * 1024) {
                        throw new java.io.IOException("File exceeds 32 MiB: " + name);
                    }
                    byte[] bytes = readAll(u);
                    if (bytes == null) { skipped.append(name).append("، "); continue; }
                    Github.Entry e = new Github.Entry();
                    e.path = name;
                    e.bytes = bytes;
                    e.content = bytesToText(bytes, name); // text secret scan, without altering uploaded bytes
                    enforceUploadBudget(files, bytes.length);
                    files.add(e);
                } catch (Exception ex) {
                    skipped.append(ex.getMessage()).append("، ");
                }
            }
            if (skipped.length() > 0) files.clear(); // do not silently upload a subset
            final List<Github.Entry> got = files;
            final String skippedS = skipped.toString();
            dlg.dismiss();
            runOnUiThread(() -> {
                if (got.isEmpty()) {
                    Toast.makeText(this, getString(R.string.gh_no_text_files, skippedS),
                            Toast.LENGTH_LONG).show();
                } else {
                    pendingEntries = got;
                    pendingPrefix = "HeroesGPT/uploads";
                    showCommitDialog();
                }
            });
        });
    }

    private void uploadFolder(final android.net.Uri treeUri) {
        busy(R.string.gh_reading, (dlg) -> {
            List<Github.Entry> files = new java.util.ArrayList<>();
            StringBuilder logSb = new StringBuilder();
            try {
                android.net.Uri doc = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri,
                        android.provider.DocumentsContract.getTreeDocumentId(treeUri));
                walkFolder(doc, doc, "", files, logSb, 0);
            } catch (Exception ex) {
                files.clear(); // refuse a partial folder upload
                logSb.append("قراءة المجلد: ").append(ex.getMessage());
            }
            final List<Github.Entry> got = files;
            final String logS = logSb.toString();
            dlg.dismiss();
            runOnUiThread(() -> {
                if (got.isEmpty()) {
                    Toast.makeText(this, getString(R.string.gh_no_text_files, logS),
                            Toast.LENGTH_LONG).show();
                } else {
                    pendingEntries = got;
                    pendingPrefix = "HeroesGPT/folder";
                    showCommitDialog();
                }
            });
        });
    }

    /** قوالب الكومِت (feat:/fix:/docs:/chore:) مع رسالة مقترحة ذكية */
    private void showCommitDialog() {
        if (pendingEntries == null || pendingEntries.isEmpty()) return;
        List<String> paths = new java.util.ArrayList<>();
        for (Github.Entry e : pendingEntries) paths.add(e.path);
        String suggested = SecurityScan.suggestCommitMessage(paths);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(0));

        final EditText msgIn = new EditText(this);
        msgIn.setText(suggested);
        msgIn.setTextColor(Color.parseColor("#EDEBE6"));
        msgIn.setHintTextColor(Color.parseColor("#999999"));
        msgIn.setTextSize(14);
        msgIn.setMaxLines(3);
        msgIn.setBackgroundResource(R.drawable.bg_input);
        msgIn.setPadding(dp(12), dp(10), dp(12), dp(10));
        box.addView(msgIn);

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        chips.setLayoutParams(clp);
        String[] templates = {"feat:", "fix:", "docs:", "chore:"};
        for (final String t : templates) {
            Button chip = new Button(this);
            chip.setText(t);
            chip.setTextSize(12);
            chip.setTextColor(Color.parseColor("#E8A88C"));
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setAllCaps(false);
            chip.setPadding(dp(10), dp(2), dp(10), dp(2));
            chip.setOnClickListener(v -> {
                String cur = msgIn.getText().toString().trim();
                String body = cur;
                int sp = cur.indexOf(' ');
                if (sp > 0) body = cur.substring(sp + 1);
                msgIn.setText(t + " " + body);
                msgIn.setSelection(msgIn.getText().length());
            });
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            chipLp.setMargins(dp(2), 0, dp(2), 0);
            chips.addView(chip, chipLp);
        }
        box.addView(chips);

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.gh_commit_title, pendingEntries.size()))
                .setView(box)
                .setPositiveButton(R.string.gh_continue, (d, w) -> {
                    final String msg = msgIn.getText().toString().trim();
                    scanThenUpload(msg.isEmpty() ? suggested : msg);
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    /** فحص الأسرار قبل الرفع — تحذير قبل المتابعة (كما في SecurityUtils) */
    private void scanThenUpload(final String message) {
        busy(R.string.gh_scanning, (dlg) -> {
            final java.util.Map<String, String> sensitive =
                    SecurityScan.findSensitive(pendingEntries);
            dlg.dismiss();
            runOnUiThread(() -> {
                if (sensitive.isEmpty()) {
                    startUpload(message);
                    return;
                }
                StringBuilder sb = new StringBuilder();
                sb.append(getString(R.string.gh_scan_warn_intro));
                sb.append("\n\n");
                int n = 0;
                for (java.util.Map.Entry<String, String> e : sensitive.entrySet()) {
                    if (++n > 12) { sb.append("…"); break; }
                    sb.append("⚠ ").append(e.getKey()).append("\n   ").append(e.getValue()).append("\n");
                }
                new AlertDialog.Builder(this)
                        .setTitle(R.string.gh_scan_title)
                        .setMessage(sb.toString())
                        .setPositiveButton(R.string.gh_upload_anyway, (d2, w2) -> startUpload(message))
                        .setNegativeButton(R.string.close, null)
                        .show();
            });
        });
    }

    private void startUpload(final String message) {
        final List<Github.Entry> files = pendingEntries;
        final String prefix = pendingPrefix;
        pendingEntries = null;
        busy(R.string.pushing, (dlg) -> {
            final String repo = Stores.setting(this, "gh_repo");
            final String token = Stores.setting(this, "gh_token");
            String result;
            int uploaded = 0, failed = 0;
            Exception err = null;
            try {
                Github.CommitResult cr = Github.commitAll(token, repo, files, prefix,
                        "HeroesGPT: " + message, null);
                result = cr.log.toString().trim();
                uploaded = cr.uploaded;
                failed = cr.failed;
            } catch (Exception ex) {
                err = ex;
                result = "⚠ " + (ex.getMessage() == null ? "خطأ" : ex.getMessage());
            }
            final String res = result;
            final int up = uploaded, fail = failed;
            final Exception e0 = err;
            dlg.dismiss();
            runOnUiThread(() -> {
                String branch = Stores.setting(this, "gh_branch");
                if (branch.isEmpty()) branch = "main";
                MemoryLog.logUpload(this, repo, branch, up, fail, "https://github.com/" + repo);
                if (e0 == null && up > 0) {
                    int levelsGained = Gamification.awardUpload(this, up);
                    ConfettiView.celebrate(this, levelsGained > 0 ? 160 : 80);
                    if (levelsGained > 0) {
                        Toast.makeText(this,
                                getString(R.string.gh_level_up, Gamification.level(this)),
                                Toast.LENGTH_LONG).show();
                    }
                    MemoryLog.log(this, "achievement", "🏆",
                            "رفع ناجح +" + Gamification.xpForUpload(up) + " XP",
                            getString(R.string.gh_xp_line, Gamification.rank(this),
                                    Gamification.level(this), Gamification.xp(this),
                                    Gamification.xpForLevel(Gamification.level(this))), "");
                }
                refresh();
                showPushResult(res);
            });
        });
    }

    // ================= الإنجازات 🏆 =================

    private void showAchievements() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(12), dp(18), dp(0));

        int level = Gamification.level(this);
        int into = Gamification.xp(this);
        int need = Gamification.xpForLevel(level);

        TextView head = new TextView(this);
        head.setText(getString(R.string.gh_ach_head, Gamification.rank(this), level));
        head.setTextColor(Color.parseColor("#D77757"));
        head.setTextSize(16);
        head.setTypeface(null, android.graphics.Typeface.BOLD);
        head.setGravity(Gravity.CENTER);
        root.addView(head);

        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
        plp.topMargin = dp(10);
        pb.setLayoutParams(plp);
        pb.setMax(need);
        pb.setProgress(into);
        pb.getProgressDrawable().setColorFilter(
                Color.parseColor("#D77757"), android.graphics.PorterDuff.Mode.SRC_IN);
        root.addView(pb);

        TextView xpLine = new TextView(this);
        xpLine.setText(into + " / " + need + " XP  •  🔥 " + Gamification.streak(this) + " "
                + getString(R.string.gh_days_streak));
        xpLine.setTextColor(Color.parseColor("#999999"));
        xpLine.setTextSize(12);
        xpLine.setGravity(Gravity.CENTER);
        xpLine.setPadding(0, dp(6), 0, dp(6));
        root.addView(xpLine);

        // الخريطة الحرارية: 14 أسبوعًا × 7 أيام
        TextView heatTitle = new TextView(this);
        heatTitle.setText(R.string.gh_heatmap_title);
        heatTitle.setTextColor(Color.parseColor("#EDEBE6"));
        heatTitle.setTextSize(13);
        heatTitle.setPadding(0, dp(8), 0, dp(4));
        root.addView(heatTitle);

        java.util.Map<Long, Integer> heat = Gamification.heatmap(this);
        long today = System.currentTimeMillis() / 86400000L;
        for (int week = 13; week >= 0; week--) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int day = 6; day >= 0; day--) {
                long cell = today - (week * 7L + day);
                View sq = new View(this);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(11), dp(11));
                slp.setMargins(1, 1, 1, 1);
                sq.setLayoutParams(slp);
                Integer files = heat.get(cell);
                int color;
                if (files == null) color = Color.parseColor("#1B1B22");
                else if (files <= 2) color = Color.parseColor("#5A3423");
                else if (files <= 8) color = Color.parseColor("#8A4A2E");
                else if (files <= 20) color = Color.parseColor("#D77757");
                else color = Color.parseColor("#E8A88C");
                sq.setBackgroundColor(color);
                row.addView(sq);
            }
            root.addView(row);
        }

        TextView achTitle = new TextView(this);
        achTitle.setText(getString(R.string.gh_ach_list_title,
                Gamification.earnedCount(this), 12));
        achTitle.setTextColor(Color.parseColor("#EDEBE6"));
        achTitle.setTextSize(13);
        achTitle.setPadding(0, dp(12), 0, dp(4));
        root.addView(achTitle);

        for (Gamification.Achievement a : Gamification.achievements(this)) {
            TextView tv = new TextView(this);
            tv.setText((a.earned ? "✅ " : "⬜ ") + a.title + " — " + a.desc);
            tv.setTextColor(a.earned ? Color.parseColor("#EDEBE6") : Color.parseColor("#777777"));
            tv.setTextSize(12);
            tv.setPadding(0, dp(2), 0, dp(2));
            root.addView(tv);
        }

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(root);
        new AlertDialog.Builder(this)
                .setTitle(R.string.gh_ach_title)
                .setView(sv)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    // ================= أدوات سابقة محفوظة =================

    private void showPushResult(final String result) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.push_done_title)
                .setMessage(result)
                .setPositiveButton(R.string.open_repo, (d2, w2) ->
                        Utils.openUrl(this, "https://github.com/" + Stores.setting(this, "gh_repo")))
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void openRepoWeb() {
        String repo = Stores.setting(this, "gh_repo");
        if (repo.isEmpty()) {
            Toast.makeText(this, R.string.gh_pick_repo_first, Toast.LENGTH_SHORT).show();
            return;
        }
        Utils.openUrl(this, "https://github.com/" + repo);
    }

    private void browse() {
        final String token = Stores.setting(this, "gh_token");
        final String repo = Stores.setting(this, "gh_repo");
        if (repo.isEmpty()) {
            Toast.makeText(this, R.string.gh_pick_repo_first, Toast.LENGTH_LONG).show();
            return;
        }
        openDir(token, repo, "");
    }

    private void openDir(final String token, final String repo, final String dir) {
        busy(R.string.gh_loading_files, (dlg) -> {
            Exception[] err = {null};
            final List<Github.GFile>[] found = new List[1];
            try { found[0] = Github.listPath(token, repo, dir); }
            catch (Exception e) { err[0] = e; }
            final Exception e0 = err[0];
            dlg.dismiss();
            runOnUiThread(() -> {
                if (e0 != null) {
                    ghError(e0);
                    return;
                }
                List<Github.GFile> files = found[0];
                if (files == null || files.isEmpty()) {
                    Toast.makeText(this, R.string.gh_empty_repo, Toast.LENGTH_SHORT).show();
                    return;
                }
                String[] names = new String[files.size()];
                for (int i = 0; i < files.size(); i++) {
                    Github.GFile f = files.get(i);
                    names[i] = (f.type.equals("dir") ? "📁 " : "📄 ") + f.name;
                }
                new AlertDialog.Builder(this)
                        .setTitle(dir.isEmpty() ? repo : dir)
                        .setItems(names, (d, w) -> {
                            Github.GFile f = files.get(w);
                            if (f.type.equals("dir")) openDir(token, repo, f.path);
                            else viewRemoteFile(token, repo, f.path);
                        })
                        .setNegativeButton(R.string.close, null)
                        .show();
            });
        });
    }

    private void viewRemoteFile(final String token, final String repo, final String path) {
        busy(R.string.gh_loading_file, (dlg) -> {
            Exception[] err = {null};
            final String[] content = {""};
            try { content[0] = Github.fileContent(token, repo, path); }
            catch (Exception e) { err[0] = e; }
            final Exception e0 = err[0];
            dlg.dismiss();
            runOnUiThread(() -> {
                if (e0 != null) {
                    ghError(e0);
                    return;
                }
                View box = getLayoutInflater().inflate(R.layout.dialog_file_view, null);
                ((TextView) box.findViewById(R.id.file_path)).setText(path);
                ((TextView) box.findViewById(R.id.file_body)).setText(content[0]);
                new AlertDialog.Builder(this)
                        .setView(box)
                        .setPositiveButton(R.string.copy, (d, w) -> {
                            Utils.copy(this, content[0]);
                            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton(R.string.close, null)
                        .show();
            });
        });
    }

    private void pushLastRun() {
        final String token = Stores.setting(this, "gh_token");
        final String repo = Stores.setting(this, "gh_repo");
        if (repo.isEmpty()) {
            Toast.makeText(this, R.string.gh_pick_repo_first, Toast.LENGTH_LONG).show();
            return;
        }
        List<Stores.Run> runs = Stores.runs(this);
        if (runs.isEmpty()) {
            Toast.makeText(this, R.string.no_runs_yet, Toast.LENGTH_SHORT).show();
            return;
        }
        pushRun(token, repo, runs.get(0));
    }

    private void pushRun(final String token, final String repo, final Stores.Run run) {
        busy(R.string.pushing, (dlg) -> {
            String result;
            int up = 0, fail = 0;
            List<Github.Entry> files = ProjectFiles.extract(run);
            if (files.isEmpty()) {
                Github.Entry e = new Github.Entry();
                e.path = "REPORT_" + run.id + ".md";
                StringBuilder sb = new StringBuilder("🎯 ").append(run.goal).append("\n\n");
                for (int i = 0; i < run.heroes.size(); i++) {
                    sb.append(run.heroes.get(i).emoji).append(" ")
                      .append(run.heroes.get(i).name).append(":\n")
                      .append(run.results.get(i).output).append("\n\n");
                }
                e.content = sb.toString();
                files.add(e);
            }
            try {
                String msg = "feat: " + run.goal.substring(0, Math.min(run.goal.length(), 80));
                Github.CommitResult cr = Github.commitAll(token, repo, files,
                        "HeroesGPT/" + run.id, msg, null);
                result = cr.log.toString().trim();
                up = cr.uploaded;
                fail = cr.failed;
            } catch (Exception ex) {
                result = "⚠ " + (ex.getMessage() == null ? "خطأ" : ex.getMessage());
            }
            final int fUp = up, fFail = fail;
            dlg.dismiss();
            final String shown = result;
            runOnUiThread(() -> {
                MemoryLog.logUpload(this, repo, "main", fUp, fFail, "https://github.com/" + repo);
                if (fUp > 0) {
                    int levels = Gamification.awardUpload(this, fUp);
                    ConfettiView.celebrate(this, levels > 0 ? 160 : 80);
                }
                refresh();
                new AlertDialog.Builder(this)
                        .setTitle(R.string.push_done_title)
                        .setMessage(shown)
                        .setPositiveButton(R.string.open_repo, (d2, w2) ->
                                Utils.openUrl(this, "https://github.com/" + repo))
                        .setNegativeButton(R.string.close, null)
                        .show();
            });
        });
    }

    private void buildApk() {
        final String token = Stores.setting(this, "gh_token");
        final String repo = Stores.setting(this, "gh_repo");
        if (repo.isEmpty()) {
            Toast.makeText(this, R.string.gh_pick_repo_first, Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.gh_build_title)
                .setMessage(getString(R.string.gh_build_msg, repo))
                .setPositiveButton(R.string.build, (d, w) -> {
                    new Thread(() -> {
                        try {
                            Github.dispatchBuild(token, repo, "apk-build.yml", "main");
                            MemoryLog.log(this, "repo", "⚙️",
                                    "بناء APK سحابي: " + repo, "",
                                    "https://github.com/" + repo + "/actions");
                        } catch (Exception ignored) { }
                    }).start();
                    Toast.makeText(this, R.string.gh_build_started, Toast.LENGTH_LONG).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void ghError(Exception e) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.gh_error_title)
                .setMessage(e.getMessage() == null ? "خطأ" : e.getMessage())
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private void toastErr(Exception e) {
        Toast.makeText(this, e.getMessage() == null ? "خطأ" : e.getMessage(),
                Toast.LENGTH_LONG).show();
    }

    private void login() {
        final String token = tokenInput.getText().toString().trim();
        if (token.isEmpty()) {
            Toast.makeText(this, R.string.gh_need_token, Toast.LENGTH_SHORT).show();
            return;
        }
        busy(R.string.gh_checking, (dlg) -> {
            Exception[] err = {null};
            final String[] loginName = {""};
            try {
                loginName[0] = Github.validateToken(token);
                Stores.setSetting(this, "gh_token", token);
                Stores.setSetting(this, "gh_login", loginName[0]);
            } catch (Exception e) {
                err[0] = e;
            }
            final Exception e0 = err[0];
            dlg.dismiss();
            runOnUiThread(() -> {
                if (e0 != null) {
                    new AlertDialog.Builder(this)
                            .setTitle(R.string.gh_login_failed)
                            .setMessage(e0.getMessage() == null ? "خطأ" : e0.getMessage())
                            .setPositiveButton(R.string.close, null)
                            .show();
                } else {
                    tokenInput.setText("");
                    MemoryLog.log(this, "login", "🐙",
                            "تسجيل دخول GitHub: " + loginName[0], "", "");
                    refresh();
                    refreshRepos(false);
                    Toast.makeText(this, getString(R.string.gh_welcome, loginName[0]),
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    // ================= بنية تحتية مشتركة =================

    private interface Busy {
        void run(AlertDialog dlg);
    }

    private void busy(int msgRes, Busy body) {
        View box = getLayoutInflater().inflate(R.layout.dialog_wait, null);
        ((TextView) box.findViewById(R.id.wait_msg)).setText(msgRes);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(box)
                .setCancelable(true)
                .show();
        new Thread(() -> body.run(dlg)).start();
    }

    /** تجوّل يعيد الملفات النصية داخل المجلد (عمق محدود لحماية الذاكرة). */
    private void walkFolder(android.net.Uri treeDoc, android.net.Uri dirUri, String prefix,
                            List<Github.Entry> files, StringBuilder logSb, int depth) throws Exception {
        if (depth > 20 || files.size() > 4000) throw new java.io.IOException("Folder exceeds upload depth or file count limit");
        android.net.Uri childrenUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(
                treeDoc, android.provider.DocumentsContract.getDocumentId(dirUri));
        android.database.Cursor c = getContentResolver().query(childrenUri,
                new String[]{android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE},
                null, null, null);
        if (c == null) return;
        while (c.moveToNext()) {
            String docId = c.getString(0);
            String name = c.getString(1);
            String mime = c.getString(2);
            if (name == null) continue;
            android.net.Uri child = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeDoc, docId);
            if (android.provider.DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                if (name.equals(".git")) continue;
                walkFolder(treeDoc, child, prefix + name + "/", files, logSb, depth + 1);
            } else {
                try {
                    byte[] bytes = readAll(child);
                    if (bytes == null) throw new java.io.IOException("Unable to read file");
                    Github.Entry e = new Github.Entry();
                    e.path = prefix + name;
                    e.bytes = bytes;
                    e.content = isTextFile(name, mime) ? bytesToText(bytes, name) : null;
                    enforceUploadBudget(files, bytes.length);
                    files.add(e);
                } catch (Exception error) { throw new java.io.IOException("Cannot read " + prefix + name, error); }
            }
        }
        c.close();
    }

    private static boolean isTextFile(String name, String mime) {
        if (mime != null && (mime.startsWith("text/") || mime.contains("json") || mime.contains("xml"))) return true;
        String n = name.toLowerCase();
        String[] exts = {".py", ".js", ".java", ".kt", ".json", ".txt", ".md", ".xml", ".html",
                ".css", ".csv", ".yaml", ".yml", ".sh", ".gradle", ".ts", ".c", ".cpp", ".h", ".rs", ".go"};
        for (String x : exts) if (n.endsWith(x)) return true;
        return false;
    }

    private static String bytesToText(byte[] bytes, String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".zip") || n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                || n.endsWith(".pdf") || n.endsWith(".mp4") || n.endsWith(".mp3") || n.endsWith(".apk")) {
            return null; // ثنائيات غير مدعومة في رفع النصوص — تجاوز آمن
        }
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void enforceUploadBudget(List<Github.Entry> files, int size) throws java.io.IOException {
        long total = size;
        for (Github.Entry e : files) if (e.bytes != null) total += e.bytes.length;
        if (total > 64L * 1024 * 1024) throw new java.io.IOException("Selected files exceed the 64 MiB upload memory limit");
    }

    private byte[] readAll(android.net.Uri u) throws Exception {
        java.io.InputStream in = getContentResolver().openInputStream(u);
        if (in == null) return null;
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            if ((long) bo.size() + n > 32L * 1024 * 1024) {
                in.close();
                throw new java.io.IOException("File exceeds the 32 MiB in-memory upload limit");
            }
            bo.write(buf, 0, n);
        }
        in.close();
        return bo.toByteArray();
    }

    private long querySize(android.net.Uri u) {
        android.database.Cursor c = null;
        try {
            c = getContentResolver().query(u, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.SIZE);
                if (idx >= 0 && !c.isNull(idx)) return c.getLong(idx);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return -1;
    }

    private String queryName(android.net.Uri u) {
        android.database.Cursor c = null;
        try {
            c = getContentResolver().query(u, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) return c.getString(idx);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
