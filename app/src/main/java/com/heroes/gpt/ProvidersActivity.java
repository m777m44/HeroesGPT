package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class ProvidersActivity extends Activity {

    private List<Provider> providers;
    private ProviderAdapter adapter;

    private static final String[] PRESET_NAMES = {
            "Pollinations — مجاني بلا مفتاح",
            "Groq — مجاني فائق السرعة",
            "Cerebras — مجاني (1M يوميًا)",
            "Hugging Face — مجاني",
            "Mistral — مجاني (La Plateforme)",
            "Cohere — تجربة مجانية",
            "Gemini — Google AI Studio",
            "OpenRouter — نماذج :free",
            "BazaarLink — 130 نموذجًا",
            "Together AI — 5$ رصيد مجاني",
            "Fireworks AI — رصيد مجاني",
            "DeepInfra — رصيد مجاني",
            "NVIDIA NIM — تجربة مجانية",
            "SambaNova — مجاني",
            "OpenCode Zen — Nemotron 3.5 مجاني",
            "OpenCode Zen — Big Pickle مجاني",
            "FreeModel — نماذج مجانية (1M+ توكن)",
            "LLM7.io — مجاني بلا مفتاح",
            "Z AI — GLM مجاني",
            "ModelScope — مجاني (2000 نداء يوميًا)",
            "SiliconFlow — نماذج مجانية",
            "Kilo Code — بوابة مجانية",
            "DeepSeek",
            "مخصص"
    };
    private static final String[] PRESET_BASES = {
            "https://text.pollinations.ai/openai",
            "https://api.groq.com/openai/v1",
            "https://api.cerebras.ai/v1",
            "https://router.huggingface.co/v1",
            "https://api.mistral.ai/v1",
            "https://api.cohere.ai/compatibility/v1",
            "https://generativelanguage.googleapis.com/v1beta/openai",
            "https://openrouter.ai/api/v1",
            "https://api.bazaarlink.ai/v1",
            "https://api.together.xyz/v1",
            "https://api.fireworks.ai/inference/v1",
            "https://api.deepinfra.com/v1/openai",
            "https://integrate.api.nvidia.com/v1",
            "https://api.sambanova.ai/v1",
            "https://opencode.ai/zen/v1",
            "https://opencode.ai/zen/v1",
            "https://freemodel.in/v1",
            "https://api.llm7.io/v1",
            "https://open.bigmodel.cn/api/paas/v4",
            "https://api-inference.modelscope.cn/v1",
            "https://api.siliconflow.cn/v1",
            "https://api.kilo.ai/api/gateway",
            "https://api.deepseek.com",
            ""
    };
    private static final String[] PRESET_MODELS = {
            "openai",
            "llama-3.3-70b-versatile",
            "llama-3.3-70b",
            "meta-llama/Llama-3.3-70B-Instruct",
            "mistral-small-latest",
            "command-r7b-12-2024",
            "gemini-3.8-flash",
            "google/gemma-4-31b-it:free",
            "glm-4.7-flash",
            "meta-llama/Llama-3.3-70B-Instruct-Turbo",
            "accounts/fireworks/models/llama-v3p3-70b-instruct",
            "meta-llama/Llama-3.3-70B-Instruct",
            "meta/llama-3.3-70b-instruct",
            "Meta-Llama-3.3-70B-Instruct",
            "nemotron-3.5-super-vl-free",
            "big-pickle",
            "",
            "",
            "glm-4.7-flash",
            "Qwen/Qwen2.5-7B-Instruct",
            "Qwen/Qwen2.5-7B-Instruct",
            "",
            "deepseek-chat",
            ""
    };
    private static final boolean[] PRESET_NOKEY = {true,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false};

    private static final String[] PRESET_KEYURLS = {
            "https://enter.pollinations.ai/?ref=classic",
            "https://console.groq.com/keys",
            "https://cloud.cerebras.ai",
            "https://huggingface.co/settings/tokens",
            "https://console.mistral.ai/api-keys",
            "https://dashboard.cohere.com/api-keys",
            "https://aistudio.google.com/api-keys",
            "https://openrouter.ai/settings/keys",
            "https://bazaarlink.ai/keys",
            "https://api.together.ai/settings/api-keys",
            "https://fireworks.ai/account/api-keys",
            "https://deepinfra.com/dash/keys",
            "https://build.nvidia.com",
            "https://cloud.sambanova.ai/apis",
            "https://opencode.ai/auth",
            "https://opencode.ai/auth",
            "https://freemodel.in",
            "https://llm7.io",
            "https://open.bigmodel.cn/usercenter/apikeys",
            "https://modelscope.cn/my/myaccesstoken",
            "https://cloud.siliconflow.cn/account/ak",
            "https://kilo.ai/settings",
            "https://platform.deepseek.com/api_keys",
            ""
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BuddyTheme.applyWindowBars(this);
        setContentView(R.layout.activity_providers);
        View backBtn = findViewById(R.id.providers_back);
        if (backBtn != null) backBtn.setOnClickListener(v -> finish());
        reloadDeduplicated();
        adapter = new ProviderAdapter();
        ((ListView) findViewById(R.id.provider_list)).setAdapter(adapter);
        KeyVault.autoRestoreIfEmpty(this);
    }

    private void reloadDeduplicated() {
        providers = ProviderLoadBalancer.deduplicateAndConsolidate(Stores.providers(this));
        Stores.saveProviders(this, providers);
        TextView badge = findViewById(R.id.providers_count_badge);
        if (badge != null) {
            int readyCount = 0;
            for (Provider p : providers) {
                if (p.noKeyNeeded || ProviderLoadBalancer.keyCount(p) > 0) readyCount++;
            }
            badge.setText(providers.size() + " unified · " + readyCount + " ready · Auto-Routing ✓");
        }
    }

    public void onVault(View v) {
        String fp = KeyVault.fingerprint(this);
        String msg = getString(R.string.vault_msg)
                + (fp.isEmpty() ? "\n\n" + getString(R.string.vault_no_keys)
                                : "\n\n" + getString(R.string.vault_fp, fp));
        ThemeWrapper.dialog(this)
                .setTitle(R.string.vault_title)
                .setMessage(msg)
                .setPositiveButton(R.string.vault_upload, (d, w) -> vaultRun(true))
                .setNeutralButton(R.string.vault_restore, (d, w) -> vaultRun(false))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void vaultRun(final boolean upload) {
        final android.app.ProgressDialog pd = new android.app.ProgressDialog(this);
        pd.setMessage(getString(upload ? R.string.vault_uploading : R.string.vault_restoring));
        pd.setCancelable(false);
        ThemeWrapper.style(pd, this);
        pd.show();
        new Thread(() -> {
            String result;
            try {
                result = upload ? KeyVault.upload(this) : KeyVault.restore(this);
                if (!upload) {
                    runOnUiThread(() -> {
                        reloadDeduplicated();
                        adapter.notifyDataSetChanged();
                    });
                }
            } catch (Exception e) {
                result = "⚠ " + e.getMessage();
            }
            final String shown = result;
            runOnUiThread(() -> {
                try { pd.dismiss(); } catch (Exception ignored) { }
                ThemeWrapper.dialog(this)
                        .setTitle(upload ? R.string.vault_title : R.string.vault_restore)
                        .setMessage(shown)
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            });
        }).start();
    }

    public void onQuickImport(View v) {
        View box = LayoutInflater.from(this).inflate(R.layout.dialog_quick_keys, null);
        final EditText input = box.findViewById(R.id.qk_input);
        ThemeWrapper.dialog(this)
                .setTitle(R.string.qk_title)
                .setMessage(R.string.qk_msg)
                .setView(box)
                .setPositiveButton(R.string.qk_apply, (d, w) -> {
                    String text = input.getText().toString();
                    int n = applyKeys(text);
                    if (n == 0) {
                        Toast.makeText(this, R.string.qk_none, Toast.LENGTH_LONG).show();
                    } else {
                        Stores.saveProviders(this, providers);
                        reloadDeduplicated();
                        adapter.notifyDataSetChanged();
                        Toast.makeText(this, getString(R.string.qk_done, n),
                                Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private String findProviderBase(String part) {
        for (Provider p : providers) {
            if (p.base != null && p.base.contains(part)) return p.id;
        }
        return null;
    }

    private int applyKeys(String text) {
        int count = 0;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("[A-Za-z0-9_\\.\\-]{20,}").matcher(text);
        while (m.find()) {
            String t = m.group().trim();
            String target = null;
            if (t.startsWith("sk-or-v1")) target = findProviderBase("openrouter.ai");
            else if (t.startsWith("sk-bl")) target = findProviderBase("bazaarlink.ai");
            else if (t.startsWith("sk-apx")) target = findProviderBase("api.apinex.bond");
            else if (t.startsWith("sk_") || t.startsWith("sk-")) target = findProviderBase("pollinations.ai");
            else if (t.startsWith("AQ.")) target = findProviderBase("generativelanguage");
            else if (t.startsWith("AIzaSy")) target = findProviderBase("generativelanguage");
            else if (t.startsWith("gsk_")) target = findProviderBase("groq.com");
            else if (t.startsWith("hf_")) target = findProviderBase("huggingface");
            else continue;
            if (target == null) continue;
            for (Provider p : providers) {
                if (p.id.equals(target)) {
                    // Merge multiple fallback keys into a SINGLE unified provider card!
                    if (ProviderLoadBalancer.mergeKeyInto(p, t)) count++;
                    break;
                }
            }
        }
        return count;
    }

    /** Explicit opt-in: this is an independent service, not Google's official API. */
    public void onGateway(View v) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint(AppLocale.t(this, "Gateway API key", "مفتاح بوابة Gemini"));
        new AlertDialog.Builder(this)
                .setTitle("Gemini Gateway · apigemini.xo.je")
                .setMessage(AppLocale.t(this,
                        "Independent third-party gateway, not an official Google service. If enabled, your prompts and key will be sent to it automatically when used. Only enable it if you trust its operator. The key is encrypted on this device.",
                        "هذه بوابة مستقلة وليست خدمة Google رسمية. عند تفعيلها قد تُرسل إليها رسائلك ومفتاحك تلقائيًا. فعّلها فقط إذا كنت تثق بمشغّلها. يُشفّر المفتاح على الجهاز."))
                .setView(input)
                .setPositiveButton(AppLocale.t(this, "Enable", "تفعيل"), (d, w) -> {
                    String key = input.getText().toString().trim();
                    if (key.isEmpty()) { Toast.makeText(this, AppLocale.t(this, "Enter a key", "أدخل المفتاح"), Toast.LENGTH_SHORT).show(); return; }
                    new Thread(() -> {
                        try {
                            GatewayKeyStore.save(getApplicationContext(), key);
                            runOnUiThread(() -> Toast.makeText(this, AppLocale.t(this, "Gateway enabled", "تم تفعيل البوابة"), Toast.LENGTH_SHORT).show());
                        } catch (Exception e) {
                            runOnUiThread(() -> Toast.makeText(this, AppLocale.t(this, "Could not securely save the key", "تعذّر حفظ المفتاح بأمان"), Toast.LENGTH_LONG).show());
                        }
                    }, "gateway-config").start();
                })
                .setNeutralButton(AppLocale.t(this, "Disable", "إلغاء التفعيل"), (d, w) -> new Thread(() -> {
                    try { GatewayKeyStore.clear(getApplicationContext()); } catch (Exception ignored) { }
                }, "gateway-disable").start())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public void onAddProvider(View v) {
        ThemeWrapper.dialog(this)
                .setTitle(R.string.choose_preset)
                .setItems(PRESET_NAMES, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Provider candidate = Provider.make(PRESET_NAMES[w], PRESET_BASES[w],
                                PRESET_MODELS[w], "", PRESET_NOKEY[w], PRESET_KEYURLS[w]);
                        String gk = ProviderLoadBalancer.groupKey(candidate);
                        // Reuse existing card when adding another key/preset for the same provider family
                        if (!gk.startsWith("custom:")) {
                            for (Provider ex : providers) {
                                if (gk.equals(ProviderLoadBalancer.groupKey(ex))) {
                                    Toast.makeText(ProvidersActivity.this,
                                            "موجود مسبقًا — يمكنك إضافة عدة مفاتيح احتياطية (مفتاح بكل سطر)",
                                            Toast.LENGTH_SHORT).show();
                                    editProvider(ex);
                                    return;
                                }
                            }
                        }
                        providers.add(candidate);
                        Stores.saveProviders(ProvidersActivity.this, providers);
                        reloadDeduplicated();
                        adapter.notifyDataSetChanged();
                        editProvider(candidate);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void editProvider(final Provider p) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_provider, null);
        final EditText name = dialogView.findViewById(R.id.edit_pname);
        final EditText base = dialogView.findViewById(R.id.edit_base);
        final EditText model = dialogView.findViewById(R.id.edit_model);
        final EditText key = dialogView.findViewById(R.id.edit_key);
        name.setText(p.name);
        base.setText(p.base);
        model.setText(p.model);
        key.setText(p.key);
        dialogView.findViewById(R.id.paste_key_btn).setOnClickListener(v -> {
            String clip = Utils.paste(this);
            if (clip.isEmpty()) {
                Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_SHORT).show();
            } else {
                key.setText(clip.trim());
                key.setSelection(clip.trim().length());
                Toast.makeText(this, R.string.key_pasted, Toast.LENGTH_SHORT).show();
            }
        });
        View keyBtn = dialogView.findViewById(R.id.get_key_btn);
        keyBtn.setVisibility(p.keyUrl == null || p.keyUrl.isEmpty() ? View.GONE : View.VISIBLE);
        keyBtn.setOnClickListener(v -> Utils.openUrl(this, p.keyUrl));
        ThemeWrapper.dialog(this)
                .setTitle(R.string.edit_provider)
                .setView(dialogView)
                .setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        p.name = name.getText().toString().trim().isEmpty()
                                ? p.name : name.getText().toString().trim();
                        p.base = base.getText().toString().trim();
                        p.model = model.getText().toString().trim();
                        p.key = key.getText().toString().trim();
                        Stores.saveProviders(ProvidersActivity.this, providers);
                        reloadDeduplicated();
                        adapter.notifyDataSetChanged();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private class ProviderAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return providers.size();
        }

        @Override
        public Object getItem(int position) {
            return providers.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(final int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = LayoutInflater.from(ProvidersActivity.this)
                        .inflate(R.layout.item_provider, parent, false);
            }
            final Provider p = providers.get(position);
            TextView name = row.findViewById(R.id.provider_name);
            TextView status = row.findViewById(R.id.provider_status);
            View copyBtn = row.findViewById(R.id.provider_copy);
            View keyBtn = row.findViewById(R.id.provider_key);

            name.setText(p.name);
            int keyCnt = ProviderLoadBalancer.keyCount(p);
            int poolCnt = ProviderLoadBalancer.endpointPoolSize(p);
            boolean ready = p.noKeyNeeded || keyCnt > 0;
            status.setText(ProviderLoadBalancer.statusBadge(p));
            status.setTextColor(ready ? BuddyTheme.ok(ProvidersActivity.this)
                    : BuddyTheme.textDim(ProvidersActivity.this));
            TextView poolPill = row.findViewById(R.id.provider_pool_pill);
            if (poolPill != null) {
                if (poolCnt > 1 || keyCnt > 1) {
                    poolPill.setVisibility(View.VISIBLE);
                    poolPill.setText(keyCnt > 1 ? ("↻ " + keyCnt + " KEYS") : ("↻ " + poolCnt + " AUTO"));
                    poolPill.setTextColor(BuddyTheme.accent(ProvidersActivity.this));
                    poolPill.setBackground(BuddyTheme.round(
                            BuddyTheme.withAlpha(BuddyTheme.accent(ProvidersActivity.this), 26),
                            BuddyTheme.withAlpha(BuddyTheme.accent(ProvidersActivity.this), 95),
                            BuddyTheme.dp(ProvidersActivity.this, 99),
                            BuddyTheme.dp(ProvidersActivity.this, 1)));
                } else {
                    poolPill.setVisibility(View.GONE);
                }
            }
            row.setBackground(BuddyTheme.round(
                    BuddyTheme.surface(ProvidersActivity.this),
                    ready ? BuddyTheme.withAlpha(BuddyTheme.accent(ProvidersActivity.this), 62)
                          : BuddyTheme.border(ProvidersActivity.this),
                    BuddyTheme.dp(ProvidersActivity.this, 16),
                    BuddyTheme.dp(ProvidersActivity.this, 1)));

            copyBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Utils.copy(ProvidersActivity.this,
                            p.name + "\n" + p.base + "\n" + p.model + "\n" + p.key);
                    Toast.makeText(ProvidersActivity.this, R.string.copied, Toast.LENGTH_SHORT).show();
                }
            });
            boolean hasKeyUrl = p.keyUrl != null && !p.keyUrl.isEmpty();
            keyBtn.setVisibility(hasKeyUrl ? View.VISIBLE : View.GONE);
            ViewGroup.LayoutParams clp = copyBtn.getLayoutParams();
            if (clp instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) clp).setMarginStart(
                        hasKeyUrl ? BuddyTheme.dp(ProvidersActivity.this, 8) : 0);
                copyBtn.setLayoutParams(clp);
            }
            keyBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Utils.openUrl(ProvidersActivity.this, p.keyUrl);
                }
            });

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    editProvider(p);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    ThemeWrapper.dialog(ProvidersActivity.this)
                            .setTitle(p.name)
                            .setItems(new CharSequence[]{getString(R.string.delete),
                                            getString(R.string.copy_key), getString(R.string.get_free_key)},
                                    new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface d, int w) {
                                            if (w == 0) {
                                                providers.remove(position);
                                                Stores.saveProviders(ProvidersActivity.this, providers);
                                                reloadDeduplicated();
                                                adapter.notifyDataSetChanged();
                                            } else if (w == 1) {
                                                Utils.copy(ProvidersActivity.this, p.key);
                                                Toast.makeText(ProvidersActivity.this,
                                                        p.key.isEmpty() ? R.string.key_empty : R.string.key_copied,
                                                        Toast.LENGTH_SHORT).show();
                                            } else {
                                                Utils.openUrl(ProvidersActivity.this, p.keyUrl);
                                            }
                                        }
                                    })
                            .setNegativeButton(R.string.cancel, null)
                            .show();
                    return true;
                }
            });
            return row;
        }
    }
}
