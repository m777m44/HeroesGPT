package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * الواجهة الرئيسية الجديدة — تصميم داكن مستوحى من الفيديو المرجعي:
 * شاشة ترحيب (شعار + تحية بخط serif) • شرائح اقتراحات • محرّر رسائل بصف أدوات
 * (إضافة، أدوات ومهارات، وضع التفكير، اختيار النموذج، إرسال/إيقاف) • محادثة ببث حي
 * مع «عملية التفكير» وبطاقات الملفات • درج جانبي (المحادثات/المشاريع/المؤرشفة)
 * • لوحة ملفات مساحة العمل وعارض ملفات.
 */
public class HomeActivity extends Activity {

    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int REQ_FILE = 77;
    private static final int REQ_LOCK = 91;
    private static final int CTX_BUDGET = 14000;
    private static final int LIVE_TAIL = 6000;
    private static final Pattern FENCE =
            Pattern.compile("```([A-Za-z0-9_+\\-.#]*)[ \\t]*([^\\n`]*)\\n([\\s\\S]*?)```");
    private static boolean unlocked = false;

    private final List<ChatStore.Msg> msgs = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private ChatStore.Chat chat;
    private MsgAdapter adapter;
    private Hero agent;
    private boolean busy = false;
    private String lastUserText = null;
    private boolean lastWasTeam = false;
    private String selectedProvider = "auto";
    private volatile Provider lastProvider;
    private String attachName = null;
    private String attachText = null;

    private FrameLayout root;
    private LinearLayout emptyState;
    private LinearLayout titleChip;
    private TextView titleText;
    private TextView greeting;
    private View chipsScroll;
    private ListView list;
    private EditText input;
    private IconView sendBtn;
    private IconView thinkBtn;
    private TextView modelText;
    private LinearLayout attachRow;
    private View scrim;
    private LinearLayout drawer;
    private LinearLayout drawerList;
    private EditText drawerSearch;
    private FrameLayout workspacePanel;
    private FrameLayout viewerPanel;
    private Dialog sheet;
    private int drawerWidth;
    private int drawerMode = 0;
    private String drawerProject = null;
    private String drawerQuery = "";

    // ===== دورة الحياة =====

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashCatcher.install(this);
        try {
            getWindow().setStatusBarColor(Ui.BG);
            getWindow().setNavigationBarColor(Ui.BG);
            buildUi();
            init();
            CrashCatcher.reportIfCrashed(this);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(this, ConsoleActivity.class));
                finish();
            } catch (Throwable ignored) {
                CrashCatcher.showErrorScreen(this, t);
            }
            return;
        }
        try {
            KeyVault.autoRestoreIfEmpty(this);
            Stores.ensureRecommendedFreeProviders(this);
            KeyConfig.refreshFromGithubAsync(this);
        } catch (Throwable ignored) {
        }
        maybeLock();
    }

    @Override
    protected void onDestroy() {
        if (busy) Api.CANCEL.set(true);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (viewerPanel != null && viewerPanel.getVisibility() == View.VISIBLE) {
            hideViewer();
            return;
        }
        if (workspacePanel != null && workspacePanel.getVisibility() == View.VISIBLE) {
            hideWorkspace();
            return;
        }
        if (drawer != null && drawer.getVisibility() == View.VISIBLE) {
            closeDrawer();
            return;
        }
        super.onBackPressed();
    }

    private void init() {
        agent = Hero.make("⚡", "HEROESGPT", "");
        agent.providerId = "auto";
        agent.id = "heroesgpt";
        adapter = new MsgAdapter();
        list.setAdapter(adapter);
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < msgs.size()) {
                Utils.copy(this, msgs.get(position).text);
                toast("تم نسخ الرسالة");
                return true;
            }
            return false;
        });
        refresh();
        updateModelChip();
        updateSendButton();
        updateThinkButton();
        String id = getIntent() == null ? null : getIntent().getStringExtra("chat_id");
        if (id != null) {
            ChatStore.Chat ch = ChatStore.load(this, id);
            if (ch != null) openChat(ch);
        }
    }

    // ===== بناء الواجهة =====

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        LinearLayout main = Ui.col(this);
        main.addView(buildTopBar(), new LinearLayout.LayoutParams(MATCH, dp(60)));

        FrameLayout content = new FrameLayout(this);
        emptyState = buildEmptyState();
        content.addView(emptyState, new FrameLayout.LayoutParams(MATCH, MATCH));
        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setStackFromBottom(true);
        list.setTranscriptMode(ListView.TRANSCRIPT_MODE_ALWAYS_SCROLL);
        list.setVerticalScrollBarEnabled(false);
        list.setClipToPadding(false);
        list.setPadding(0, dp(8), 0, dp(8));
        content.addView(list, new FrameLayout.LayoutParams(MATCH, MATCH));
        main.addView(content, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        chipsScroll = buildChips();
        main.addView(chipsScroll, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout composerWrap = Ui.col(this);
        composerWrap.setPadding(dp(12), dp(6), dp(12), dp(12));
        composerWrap.addView(buildComposer(), new LinearLayout.LayoutParams(MATCH, WRAP));
        main.addView(composerWrap, new LinearLayout.LayoutParams(MATCH, WRAP));

        root.addView(main, new FrameLayout.LayoutParams(MATCH, MATCH));

        scrim = new View(this);
        scrim.setBackgroundColor(0x99000000);
        scrim.setVisibility(View.GONE);
        scrim.setOnClickListener(v -> closeDrawer());
        root.addView(scrim, new FrameLayout.LayoutParams(MATCH, MATCH));

        drawerWidth = Math.min(dp(330), (int) (getResources().getDisplayMetrics().widthPixels * 0.88f));
        drawer = Ui.col(this);
        drawer.setBackgroundColor(0xFF0F0F10);
        drawer.setPadding(dp(14), dp(18), dp(14), dp(14));
        drawer.setVisibility(View.GONE);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(drawerWidth, MATCH);
        dlp.gravity = Gravity.START;
        root.addView(drawer, dlp);

        workspacePanel = new FrameLayout(this);
        workspacePanel.setBackgroundColor(Ui.BG);
        workspacePanel.setVisibility(View.GONE);
        root.addView(workspacePanel, new FrameLayout.LayoutParams(MATCH, MATCH));

        viewerPanel = new FrameLayout(this);
        viewerPanel.setBackgroundColor(Ui.BG);
        viewerPanel.setVisibility(View.GONE);
        root.addView(viewerPanel, new FrameLayout.LayoutParams(MATCH, MATCH));

        setContentView(root);
    }

    private View buildTopBar() {
        LinearLayout bar = Ui.row(this);
        bar.setPadding(dp(14), dp(8), dp(14), dp(8));

        IconView menu = Ui.circleButton(this, "menu", 44, Ui.SURFACE3, Ui.TEXT);
        menu.setContentDescription("القائمة");
        menu.setOnClickListener(v -> openDrawer());
        bar.addView(menu, new LinearLayout.LayoutParams(dp(44), dp(44)));

        titleChip = buildTitleChip();
        bar.addView(titleChip, Ui.lp(this, WRAP, 40, 10, 0, 0, 0));

        View sp = new View(this);
        bar.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        IconView folder = Ui.circleButton(this, "folder", 44, Ui.SURFACE3, Ui.TEXT);
        folder.setContentDescription("ملفات مساحة العمل");
        folder.setOnClickListener(v -> showWorkspace());
        bar.addView(folder, new LinearLayout.LayoutParams(dp(44), dp(44)));
        return bar;
    }

    private LinearLayout buildTitleChip() {
        LinearLayout chip = Ui.row(this);
        chip.setBackground(Ui.ripple(Ui.shape(Ui.SURFACE2, dp(20), Ui.BORDER, dp(1))));
        chip.setPadding(dp(14), 0, dp(10), 0);
        titleText = Ui.text(this, "محادثة جديدة", 15, Ui.TEXT);
        titleText.setSingleLine(true);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        titleText.setMaxWidth(dp(190));
        chip.addView(titleText, new LinearLayout.LayoutParams(WRAP, WRAP));
        chip.addView(Ui.icon(this, "chevron_down", 16, Ui.DIM),
                Ui.lp(this, 16, 16, 6, 0, 0, 0));
        chip.setClickable(true);
        chip.setOnClickListener(v -> showChatMenu(chat));
        return chip;
    }

    private LinearLayout buildEmptyState() {
        LinearLayout box = Ui.col(this);
        box.setGravity(Gravity.CENTER);
        IconView logo = new IconView(this, "logo", Color.WHITE);
        box.addView(logo, new LinearLayout.LayoutParams(dp(64), dp(64)));
        greeting = Ui.text(this, greetingText(), 30, Ui.TEXT);
        greeting.setTypeface(Ui.serif());
        greeting.setGravity(Gravity.CENTER);
        box.addView(greeting, Ui.lp(this, WRAP, WRAP, 0, 18, 0, 0));
        return box;
    }

    private View buildChips() {
        HorizontalScrollView sv = new HorizontalScrollView(this);
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(14), dp(4), dp(14), dp(10));
        row.addView(Ui.chip(this, "code", "برمجة", v -> fillPrompt("اكتب لي كودًا كاملًا لـ ")));
        row.addView(Ui.chip(this, "terminal", "طرفية", v -> fillPrompt("أعطني أوامر الطرفية لـ ")));
        row.addView(Ui.chip(this, "globe", "بحث", v -> fillPrompt("ابحث لي عن ")));
        row.addView(Ui.chip(this, "pencil", "كتابة", v -> fillPrompt("اكتب لي ")));
        sv.addView(row, new HorizontalScrollView.LayoutParams(WRAP, WRAP));
        return sv;
    }

    private View buildComposer() {
        LinearLayout box = Ui.col(this);
        box.setBackground(Ui.shape(Ui.SURFACE2, dp(26), Ui.BORDER, dp(1)));
        box.setPadding(dp(14), dp(12), dp(10), dp(10));

        attachRow = Ui.row(this);
        attachRow.setVisibility(View.GONE);
        box.addView(attachRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        input = new EditText(this);
        input.setBackground(new ColorDrawable(Color.TRANSPARENT));
        input.setHint("راسل HeroesGPT");
        input.setHintTextColor(Ui.DIM);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(16);
        input.setMaxLines(6);
        input.setMinHeight(dp(44));
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setPadding(dp(4), dp(8), dp(4), dp(8));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int a) { }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) { }

            @Override
            public void afterTextChanged(Editable s) {
                updateSendButton();
            }
        });
        box.addView(input, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout ctr = Ui.row(this);
        IconView plus = Ui.circleButton(this, "plus", 40, Ui.SURFACE3, Ui.TEXT);
        plus.setContentDescription("إضافة إلى المحادثة");
        plus.setOnClickListener(v -> showAddSheet());
        ctr.addView(plus, new LinearLayout.LayoutParams(dp(40), dp(40)));

        IconView tools = Ui.circleButton(this, "sliders", 40, Ui.RED_TINT, Ui.RED);
        tools.setContentDescription("الأدوات والمهارات");
        tools.setOnClickListener(v -> showToolsSheet());
        ctr.addView(tools, Ui.lp(this, 40, 40, 8, 0, 0, 0));

        thinkBtn = Ui.circleButton(this, "clock", 40, Ui.RED_TINT, Ui.RED);
        thinkBtn.setContentDescription("وضع التفكير");
        thinkBtn.setOnClickListener(v -> cycleThinking());
        ctr.addView(thinkBtn, Ui.lp(this, 40, 40, 8, 0, 0, 0));

        View sp = new View(this);
        ctr.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout model = Ui.row(this);
        model.setBackground(Ui.ripple(Ui.shape(Ui.SURFACE3, dp(18))));
        model.setPadding(dp(12), 0, dp(8), 0);
        modelText = Ui.text(this, "تلقائي", 13, Ui.TEXT);
        modelText.setSingleLine(true);
        modelText.setMaxWidth(dp(130));
        model.addView(modelText, new LinearLayout.LayoutParams(WRAP, WRAP));
        model.addView(Ui.icon(this, "chevron_down", 14, Ui.DIM), Ui.lp(this, 14, 14, 4, 0, 0, 0));
        model.setClickable(true);
        model.setOnClickListener(v -> showModelsSheet());
        ctr.addView(model, Ui.lp(this, WRAP, 36, 0, 0, 8, 0));

        sendBtn = Ui.circleButton(this, "arrow_up", 40, Ui.SURFACE3, Ui.DIM);
        sendBtn.setOnClickListener(v -> {
            if (busy) stopGeneration();
            else send();
        });
        ctr.addView(sendBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));

        box.addView(ctr, Ui.lp(this, MATCH, WRAP, 0, 6, 0, 0));
        return box;
    }

    private void renderAttachment() {
        attachRow.removeAllViews();
        if (attachText == null) {
            attachRow.setVisibility(View.GONE);
            return;
        }
        attachRow.setVisibility(View.VISIBLE);
        LinearLayout chip = Ui.row(this);
        chip.setBackground(Ui.shape(Ui.SURFACE3, dp(14)));
        chip.setPadding(dp(10), dp(6), dp(8), dp(6));
        chip.addView(Ui.icon(this, "paperclip", 16, Ui.DIM), new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView t = Ui.text(this, attachName, 13, Ui.TEXT);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        t.setMaxWidth(dp(200));
        chip.addView(t, Ui.lp(this, WRAP, WRAP, 6, 0, 0, 0));
        IconView x = Ui.icon(this, "x", 16, Ui.DIM);
        x.setContentDescription("إزالة المرفق");
        x.setPadding(dp(2), dp(2), dp(2), dp(2));
        x.setClickable(true);
        x.setOnClickListener(v -> {
            attachText = null;
            attachName = null;
            renderAttachment();
            updateSendButton();
        });
        chip.addView(x, Ui.lp(this, 20, 20, 4, 0, 0, 0));
        attachRow.addView(chip, Ui.lp(this, WRAP, WRAP, 0, 0, 0, 6));
    }

    // ===== قائمة الرسائل =====

    private class MsgAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return msgs.size();
        }

        @Override
        public Object getItem(int position) {
            return msgs.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            return buildMessageView(position);
        }
    }

    private View buildMessageView(int position) {
        ChatStore.Msg m = msgs.get(position);
        LinearLayout row = Ui.col(this);
        row.setLayoutParams(new AbsListView.LayoutParams(MATCH, WRAP));

        if ("user".equals(m.role)) {
            row.setPadding(dp(16), dp(6), dp(16), dp(6));
            LinearLayout line = Ui.row(this);
            line.setGravity(Gravity.END);
            TextView bubble = Ui.text(this, m.text, 16, Ui.TEXT);
            bubble.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.82f));
            bubble.setLineSpacing(dp(3), 1f);
            bubble.setGravity(Gravity.END);
            bubble.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            line.addView(bubble, new LinearLayout.LayoutParams(WRAP, WRAP));
            row.addView(line, new LinearLayout.LayoutParams(MATCH, WRAP));
            return row;
        }

        row.setPadding(dp(16), dp(12), dp(16), dp(16));
        if (m.thought != null && !m.thought.trim().isEmpty()) {
            row.addView(thoughtBlock(m), Ui.lp(this, MATCH, WRAP, 0, 0, 0, 10));
        }
        if (m.streaming && (m.text == null || m.text.trim().isEmpty())) {
            row.addView(thinkingRow(), new LinearLayout.LayoutParams(MATCH, WRAP));
        } else {
            for (Markdown.Block b : Markdown.blocks(m.text)) {
                if (b.code) {
                    row.addView(codeBlock(b.lang, b.text), Ui.lp(this, MATCH, WRAP, 0, 8, 0, 0));
                } else {
                    TextView t = Ui.text(this, Markdown.inline(b.text), 17, Ui.TEXT);
                    t.setTypeface(Ui.serifBold());
                    t.setLineSpacing(dp(4), 1f);
                    t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
                    row.addView(t, new LinearLayout.LayoutParams(MATCH, WRAP));
                }
            }
        }
        if (!m.files.isEmpty()) {
            row.addView(toolBlock(m), new LinearLayout.LayoutParams(MATCH, WRAP));
            for (String f : m.files) {
                row.addView(fileCard(m, f), Ui.lp(this, MATCH, WRAP, 0, 8, 0, 0));
            }
        }
        if (!m.streaming) row.addView(actionsRow(m, position), new LinearLayout.LayoutParams(MATCH, WRAP));
        return row;
    }

    private View thoughtBlock(final ChatStore.Msg m) {
        LinearLayout box = Ui.col(this);
        LinearLayout head = Ui.row(this);
        head.setPadding(0, dp(4), 0, dp(4));
        head.addView(Ui.icon(this, "clock", 16, Ui.DIM), new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView t = Ui.text(this, "عملية التفكير", 14, Ui.DIM);
        head.addView(t, Ui.lp(this, WRAP, WRAP, 8, 0, 0, 0));
        head.addView(Ui.icon(this, m.thoughtOpen ? "chevron_up" : "chevron_down", 16, Ui.DIM),
                Ui.lp(this, 16, 16, 4, 0, 0, 0));
        head.setOnClickListener(v -> {
            m.thoughtOpen = !m.thoughtOpen;
            adapter.notifyDataSetChanged();
        });
        box.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));
        if (m.thoughtOpen) {
            TextView body = Ui.text(this, m.thought, 14, Ui.DIM);
            body.setBackground(Ui.shape(Ui.SURFACE2, dp(14)));
            body.setPadding(dp(14), dp(12), dp(14), dp(12));
            body.setLineSpacing(dp(3), 1f);
            body.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            box.addView(body, Ui.lp(this, MATCH, WRAP, 0, 6, 0, 0));
        }
        return box;
    }

    private View thinkingRow() {
        LinearLayout r = Ui.row(this);
        ProgressBar pb = new ProgressBar(this);
        pb.setIndeterminate(true);
        pb.setIndeterminateTintList(ColorStateList.valueOf(Ui.DIM));
        r.addView(pb, new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView t = Ui.text(this, "يفكّر...", 14, Ui.DIM);
        r.addView(t, Ui.lp(this, WRAP, WRAP, 8, 0, 0, 0));
        return r;
    }

    private View codeBlock(String lang, String code) {
        LinearLayout box = Ui.col(this);
        box.setBackground(Ui.shape(Ui.CODE_BG, dp(14)));
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        String l = lang == null ? "" : lang.trim();
        if (!l.isEmpty()) {
            TextView tag = Ui.text(this, l, 11, Ui.FAINT);
            tag.setAllCaps(true);
            box.addView(tag, Ui.lp(this, MATCH, WRAP, 0, 0, 0, 6));
        }
        box.addView(scrollCode(code == null ? "" : code.trim()), new LinearLayout.LayoutParams(MATCH, WRAP));
        return box;
    }

    private View scrollCode(CharSequence code) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        TextView tv = Ui.text(this, code, 13, 0xFFD6D6DA);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setLineSpacing(dp(3), 1f);
        tv.setTextDirection(View.TEXT_DIRECTION_LTR);
        hsv.addView(tv, new HorizontalScrollView.LayoutParams(WRAP, WRAP));
        return hsv;
    }

    private View toolBlock(final ChatStore.Msg m) {
        LinearLayout box = Ui.col(this);
        String title = m.files.size() == 1 ? "أنشأ " + m.files.get(0) : "أنشأ " + m.files.size() + " ملفات";
        LinearLayout head = Ui.row(this);
        head.setPadding(0, dp(10), 0, dp(6));
        TextView t = Ui.text(this, title, 14, Ui.DIM);
        head.addView(t, new LinearLayout.LayoutParams(WRAP, WRAP));
        head.addView(Ui.icon(this, m.toolOpen ? "chevron_up" : "chevron_down", 16, Ui.DIM),
                Ui.lp(this, 16, 16, 4, 0, 0, 0));
        head.setOnClickListener(v -> {
            m.toolOpen = !m.toolOpen;
            adapter.notifyDataSetChanged();
        });
        box.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        if (m.toolOpen) {
            for (String f : m.files) {
                LinearLayout r = Ui.row(this);
                r.addView(Ui.icon(this, "pencil", 16, Ui.DIM), new LinearLayout.LayoutParams(dp(16), dp(16)));
                TextView n = Ui.text(this, "أنشأ " + f, 14, Ui.TEXT);
                r.addView(n, Ui.lp(this, WRAP, WRAP, 8, 0, 0, 0));
                box.addView(r, Ui.lp(this, MATCH, WRAP, 0, 4, 0, 8));
            }
            String first = m.files.get(0);
            String content = Workspace.read(this, m.project, first);
            TextView reqLabel = Ui.text(this, "الطلب", 12, Ui.DIM);
            reqLabel.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            box.addView(reqLabel, Ui.lp(this, MATCH, WRAP, 0, 6, 0, 4));
            LinearLayout reqBox = Ui.col(this);
            reqBox.setBackground(Ui.shape(Ui.CODE_BG, dp(14)));
            reqBox.setPadding(dp(14), dp(12), dp(14), dp(12));
            reqBox.addView(scrollCode(Markdown.json(requestJson(first, content))),
                    new LinearLayout.LayoutParams(MATCH, WRAP));
            box.addView(reqBox, Ui.lp(this, MATCH, WRAP, 0, 0, 0, 8));
            TextView resLabel = Ui.text(this, "الاستجابة "
                    + String.format(Locale.US, "%.1fs", Math.max(0.2, m.seconds)), 12, Ui.DIM);
            resLabel.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            box.addView(resLabel, Ui.lp(this, MATCH, WRAP, 0, 4, 0, 4));
            LinearLayout resBox = Ui.col(this);
            resBox.setBackground(Ui.shape(Ui.CODE_BG, dp(14)));
            resBox.setPadding(dp(14), dp(12), dp(14), dp(12));
            resBox.addView(scrollCode("File created successfully: " + first), new LinearLayout.LayoutParams(MATCH, WRAP));
            box.addView(resBox, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        return box;
    }

    private static String requestJson(String name, String content) {
        String c = content == null ? "" : content;
        String preview = c.length() > 160 ? c.substring(0, 160) + "…" : c;
        StringBuilder sb = new StringBuilder("{\n  \"path\": \"").append(name).append("\",\n  \"content\": \"");
        for (int i = 0; i < preview.length(); i++) {
            char ch = preview.charAt(i);
            if (ch == '\\') sb.append("\\\\");
            else if (ch == '"') sb.append("\\\"");
            else if (ch == '\n') sb.append("\\n");
            else if (ch == '\r') sb.append("\\r");
            else if (ch == '\t') sb.append("\\t");
            else if (ch < 0x20) sb.append(' ');
            else sb.append(ch);
        }
        sb.append("\"\n}");
        return sb.toString();
    }

    private View fileCard(final ChatStore.Msg m, final String name) {
        LinearLayout card = Ui.row(this);
        card.setBackground(Ui.ripple(Ui.shape(Ui.SURFACE2, dp(16), Ui.BORDER, dp(1))));
        card.setPadding(dp(14), dp(12), dp(12), dp(12));
        card.addView(Ui.icon(this, "file", 24, Ui.DIM), new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout texts = Ui.col(this);
        TextView n = Ui.text(this, name, 15, Ui.TEXT);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        texts.addView(n, new LinearLayout.LayoutParams(WRAP, WRAP));
        texts.addView(Ui.text(this, "ملف · " + Workspace.ext(name), 12, Ui.DIM),
                new LinearLayout.LayoutParams(WRAP, WRAP));
        LinearLayout.LayoutParams tp = Ui.lp(this, 0, WRAP, 12, 0, 12, 0);
        tp.weight = 1f;
        card.addView(texts, tp);
        TextView open = Ui.text(this, "فتح", 13, Ui.TEXT);
        open.setBackground(Ui.shape(Ui.SURFACE3, dp(10)));
        open.setPadding(dp(14), dp(7), dp(14), dp(7));
        card.addView(open, new LinearLayout.LayoutParams(WRAP, WRAP));
        card.setClickable(true);
        card.setOnClickListener(v -> showViewer(m.project, name));
        return card;
    }

    private View actionsRow(final ChatStore.Msg m, final int position) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, dp(12), 0, 0);
        IconView copy = Ui.icon(this, "copy", 18, Ui.DIM);
        copy.setContentDescription("نسخ");
        copy.setPadding(dp(4), dp(4), dp(4), dp(4));
        copy.setClickable(true);
        copy.setOnClickListener(v -> {
            Utils.copy(this, m.text);
            toast("تم النسخ");
        });
        r.addView(copy, new LinearLayout.LayoutParams(dp(26), dp(26)));
        if (position == msgs.size() - 1) {
            IconView regen = Ui.icon(this, "refresh", 18, Ui.DIM);
            regen.setContentDescription("إعادة توليد");
            regen.setPadding(dp(4), dp(4), dp(4), dp(4));
            regen.setClickable(true);
            regen.setOnClickListener(v -> regenerate());
            r.addView(regen, Ui.lp(this, 26, 26, 6, 0, 0, 0));
        }
        String model = m.model == null || m.model.isEmpty() ? "auto" : m.model;
        TextView t = Ui.text(this, model + " · " + String.format(Locale.US, "%.1fs", m.seconds), 12, Ui.DIM);
        r.addView(t, Ui.lp(this, WRAP, WRAP, 8, 0, 0, 0));
        return r;
    }

    // ===== التحديث العام =====

    private void refresh() {
        boolean empty = msgs.isEmpty();
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        chipsScroll.setVisibility(empty ? View.VISIBLE : View.GONE);
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
        titleChip.setVisibility(empty ? View.GONE : View.VISIBLE);
        titleText.setText(chat == null || chat.title == null || chat.title.isEmpty() ? "محادثة جديدة" : chat.title);
        if (greeting != null) greeting.setText(greetingText());
        if (input != null) input.setHint(empty ? "راسل HeroesGPT" : "ردّ على HeroesGPT...");
        adapter.notifyDataSetChanged();
    }

    private String greetingText() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h < 12 ? "صباح الخير" : "مساء الخير";
    }

    private void updateSendButton() {
        if (sendBtn == null) return;
        if (busy) {
            sendBtn.setIcon("stop");
            sendBtn.setColor(Color.BLACK);
            sendBtn.setBackground(Ui.ripple(Ui.oval(Color.WHITE)));
            sendBtn.setContentDescription("إيقاف");
            return;
        }
        sendBtn.setContentDescription("إرسال");
        boolean has = (input != null && !input.getText().toString().trim().isEmpty()) || attachText != null;
        sendBtn.setIcon("arrow_up");
        if (has) {
            sendBtn.setColor(Color.BLACK);
            sendBtn.setBackground(Ui.ripple(Ui.oval(Color.WHITE)));
        } else {
            sendBtn.setColor(Ui.DIM);
            sendBtn.setBackground(Ui.ripple(Ui.oval(Ui.SURFACE3)));
        }
    }

    private void updateModelChip() {
        if (modelText == null) return;
        if ("auto".equals(selectedProvider)) {
            modelText.setText("تلقائي");
            return;
        }
        for (Provider p : Stores.providers(this)) {
            if (p.id.equals(selectedProvider)) {
                modelText.setText(shortModel(p));
                return;
            }
        }
        selectedProvider = "auto";
        modelText.setText("تلقائي");
    }

    private void updateThinkButton() {
        if (thinkBtn == null) return;
        String m = Orchestrator.currentMode(this);
        thinkBtn.setColor(Orchestrator.MODE_FAST.equals(m) ? Ui.DIM : Ui.RED);
    }

    private void fillPrompt(String text) {
        input.setText(text);
        input.setSelection(input.getText().length());
        input.requestFocus();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ===== الإرسال والبث =====

    private void send() {
        if (busy) return;
        String text = input.getText().toString().trim();
        if (text.isEmpty() && attachText == null) return;
        if (attachText != null) {
            String block = "--- ملف مرفق: " + attachName + " ---\n" + attachText + "\n--- نهاية الملف ---";
            text = text.isEmpty() ? "اقرأ الملف المرفق واشرحه.\n\n" + block : text + "\n\n" + block;
            attachText = null;
            attachName = null;
            renderAttachment();
        }
        input.setText("");

        if (chat == null) {
            chat = ChatStore.newChat();
            chat.title = titleOf(text);
            chat.project = Workspace.currentProject(this);
        }
        lastUserText = text;
        msgs.add(new ChatStore.Msg("user", text));
        ChatStore.Msg a = new ChatStore.Msg("ai", "");
        a.streaming = true;
        a.startedAt = System.currentTimeMillis();
        a.thought = "جارٍ تحليل الطلب…";
        msgs.add(a);
        refresh();

        if (looksLikeTask(text)) {
            lastWasTeam = true;
            runTeam(a, text);
        } else {
            lastWasTeam = false;
            runDirect(a, text);
        }
    }

    private void regenerate() {
        if (busy || lastUserText == null || msgs.isEmpty()) return;
        ChatStore.Msg last = msgs.get(msgs.size() - 1);
        if (!"ai".equals(last.role)) return;
        msgs.remove(msgs.size() - 1);
        ChatStore.Msg a = new ChatStore.Msg("ai", "");
        a.streaming = true;
        a.startedAt = System.currentTimeMillis();
        a.thought = "جارٍ إعادة توليد الإجابة…";
        msgs.add(a);
        refresh();
        if (lastWasTeam) runTeam(a, lastUserText);
        else runDirect(a, lastUserText);
    }

    private void stopGeneration() {
        Api.CANCEL.set(true);
        toast("جارٍ الإيقاف…");
    }

    private static boolean isStopped(Exception e) {
        return String.valueOf(e.getMessage()).contains("GENERATION_STOPPED");
    }

    private static boolean looksLikeTask(String text) {
        String t = text.toLowerCase();
        String[] keys = {"ابني", "ابنِ", "أنشئ", "انشئ", "اصنع", "صمم", "برمج", "اكتب تطبيق",
                "اكتب سكربت", "أنشئ تطبيق", "انشئ تطبيق", "build", "create", "develop",
                "make an app", "write an app", "write a script", "تطبيق ", "موقع ", "سكربت"};
        for (String k : keys) {
            if (t.contains(k)) return true;
        }
        return false;
    }

    private Provider pick(int attempt) {
        Provider p = null;
        if (!"auto".equals(selectedProvider)) {
            for (Provider q : Stores.providers(this)) {
                if (q.id.equals(selectedProvider)) {
                    p = q;
                    break;
                }
            }
        }
        if (p == null) p = Orchestrator.pickProvider(this, agent, attempt);
        lastProvider = p;
        return p;
    }

    private static String shortModel(Provider p) {
        if (p == null) return "auto";
        String m = p.model == null ? "" : p.model.trim();
        if (m.isEmpty()) m = p.name == null ? "" : p.name;
        int slash = m.lastIndexOf('/');
        if (slash >= 0 && slash < m.length() - 1) m = m.substring(slash + 1);
        int dash = m.indexOf(" —");
        if (dash > 0) m = m.substring(0, dash);
        if (m.trim().isEmpty()) m = "auto";
        return m.length() > 22 ? m.substring(0, 22) + "…" : m;
    }

    private String systemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("أنت HeroesGPT ⚡ — وكيل ذكاء اصطناعي متطور يعمل داخل تطبيق HeroesGPT. ");
        sb.append("تردّ بلغة المستخدم نفسها (العربية غالبًا)، بإجابات دقيقة ومنظمة واحترافية بدون حشو. ");
        sb.append("عند كتابة كود، ضعه داخل كتل ``` مع تحديد اللغة واسم الملف في سطر الكتلة (مثال: ```python main.py).");
        if (autoApprove()) sb.append(" نفّذ الخطوات والأوامر مباشرةً دون طلب تأكيد.");
        List<String> skills = selectedSkills();
        if (!skills.isEmpty()) {
            sb.append("\n\nالمهارات المفعّلة لهذه المحادثة:\n");
            for (Object[] s : SourceFiles.bundledSources(this)) {
                if (skills.contains(String.valueOf(s[0]))) sb.append("- ").append(s[1]).append("\n");
            }
        }
        sb.append(styleFor(Orchestrator.currentMode(this)));
        return sb.toString();
    }

    private static String styleFor(String m) {
        if (Orchestrator.MODE_FAST.equals(m)) {
            return "\n\n⚡ أسلوب الرد: سريع ومباشر ودقيق، بدون شروحات طويلة.";
        }
        if (Orchestrator.MODE_DEEP.equals(m)) {
            return "\n\n🧠 أسلوب الرد: تفكير عميق — حلّل بهدوء، خطط خطواتك، أنجز بأعلى جودة، راجع نفسك، ثم أخرج النتيجة النهائية فقط.";
        }
        return "\n\n⚖️ أسلوب الرد: متوازن — فكرة قصيرة قبل الإجابة ثم إنجاز بإيجاز محترف.";
    }

    private String buildContext(String latest) {
        StringBuilder sb = new StringBuilder("المحادثة حتى الآن:\n\n");
        for (int i = 0; i < msgs.size() - 2; i++) {
            ChatStore.Msg m = msgs.get(i);
            if (m.streaming) continue;
            String t = m.text == null ? "" : m.text;
            sb.append("user".equals(m.role) ? "المستخدم: " : "HeroesGPT: ")
              .append(t.length() > 2000 ? t.substring(0, 2000) + "…" : t).append("\n\n");
            if (sb.length() > 12000) break;
        }
        sb.append("المستخدم: ").append(latest).append("\n\nردّ على آخر رسالة للمستخدم ردًّا مباشرًا كـ HeroesGPT.");
        return sb.toString();
    }

    private void runDirect(final ChatStore.Msg a, final String text) {
        busy = true;
        Api.CANCEL.set(false);
        updateSendButton();
        new Thread(() -> {
            String sys = systemPrompt();
            String ctx = buildContext(text);
            String out = null;
            String lastErr = null;
            for (int attempt = 0; attempt < 3 && out == null; attempt++) {
                Provider p = pick(attempt);
                try {
                    out = Api.chatLive(p, sys, ctx, (header, partial) -> {
                        String tail = partial == null ? "" : partial;
                        if (tail.length() > LIVE_TAIL) tail = "…\n" + tail.substring(tail.length() - LIVE_TAIL);
                        final String shown = tail;
                        ui.post(() -> {
                            if (a.streaming) {
                                a.text = shown;
                                adapter.notifyDataSetChanged();
                            }
                        });
                    });
                } catch (Exception e) {
                    if (isStopped(e)) break;
                    lastErr = e.getMessage() == null ? "خطأ غير معروف" : e.getMessage();
                    try {
                        Thread.sleep(1200L * (attempt + 1));
                    } catch (InterruptedException ie) {
                    }
                }
            }
            StringBuilder note = new StringBuilder("وضع التفكير: ").append(modeLabel(Orchestrator.currentMode(this)));
            note.append("\nالمصدر: ").append(lastProvider == null ? "auto" : lastProvider.name);
            if (lastErr != null && out == null) note.append("\nآخر خطأ: ").append(lastErr);
            finishMessage(a, out, lastErr, note.toString());
        }).start();
    }

    private void runTeam(final ChatStore.Msg a, final String goal) {
        busy = true;
        Api.CANCEL.set(false);
        updateSendButton();
        new Thread(() -> {
            List<Hero> heroes = Stores.heroes(this);
            Hero planner = heroes.size() > 0 ? heroes.get(0) : Hero.make("🧠", "المخطط", "");
            Hero builder = heroes.size() > 1 ? heroes.get(1) : Hero.make("🛠", "الباني", "");
            Hero reviewer = heroes.size() > 2 ? heroes.get(heroes.size() - 1) : Hero.make("🎓", "المراجع", "");
            String style = styleFor(Orchestrator.currentMode(this));
            StringBuilder ctx = new StringBuilder("مهمة المستخدم:\n").append(goal).append("\n\n");
            StringBuilder process = new StringBuilder();

            String plan = teamStep(a, planner, "المخطط",
                    "خطط المهمة بدقة: المتطلبات، البنية، الملفات، خطوات التنفيذ. كن مختصرًا ومحترفًا.",
                    goal, ctx, style, process);
            if (plan != null && ctx.length() < CTX_BUDGET) {
                ctx.append("--- الخطة ---\n").append(trim(plan, 3500)).append("\n\n");
            }
            if (Api.CANCEL.get()) {
                finishMessage(a, stoppedText(null, null), null, process.toString());
                return;
            }
            String build = teamStep(a, builder, "الباني",
                    "نفّذ الخطة: اكتب كل الملفات/الكود كاملًا جاهزًا للتشغيل داخل كتل ``` مع تحديد مسار كل ملف.",
                    goal, ctx, style, process);
            if (build != null && ctx.length() < CTX_BUDGET) {
                ctx.append("--- التنفيذ ---\n").append(trim(build, 3500)).append("\n\n");
            }
            if (Api.CANCEL.get()) {
                finishMessage(a, stoppedText(null, build), null, process.toString());
                return;
            }
            String review = teamStep(a, reviewer, "المراجع",
                    "راجع التنفيذ: أخطاء، تحسينات، ملاحظات نهائية قصيرة. إن كان سليمًا قل ذلك.",
                    goal, ctx, style, process);

            StringBuilder out = new StringBuilder();
            if (build != null) {
                if (plan != null && plan.length() <= 1200) out.append("📋 الخطة:\n").append(plan).append("\n\n");
                out.append(build);
                if (review != null && review.length() <= 800) out.append("\n\n🎓 مراجعة نهائية:\n").append(review);
            } else {
                out.append("⚠️ تعذّر إنجاز المهمة — حاول مجددًا");
            }
            finishMessage(a, out.toString(), null, process.toString());
        }).start();
    }

    private static String stoppedText(String plan, String build) {
        StringBuilder sb = new StringBuilder("تم إيقاف التوليد.");
        if (build != null) sb.append("\n\n--- ما أُنجز قبل الإيقاف ---\n").append(build);
        else if (plan != null) sb.append("\n\n--- الخطة ---\n").append(plan);
        return sb.toString();
    }

    private String teamStep(final ChatStore.Msg a, Hero h, final String label, String rolePrompt,
                            String goal, StringBuilder ctx, String style, final StringBuilder process) {
        ui.post(() -> {
            a.thought = process + "⏳ " + label + " يعمل…\n";
            adapter.notifyDataSetChanged();
        });
        StringBuilder prompt = new StringBuilder();
        prompt.append("مهمة المستخدم:\n").append(goal).append("\n\n");
        if (ctx.length() < CTX_BUDGET) prompt.append("سياق العمل:\n").append(ctx).append("\n");
        prompt.append("\nدورك: ").append(rolePrompt)
              .append("\nأنت الآن ").append(h.name).append(" في فريق HeroesGPT الداخلي. أنجز دورك بأعلى جودة وبنفس لغة المستخدم.")
              .append(style);

        String out = null;
        String lastErr = null;
        for (int k = 0; k < 3 && out == null; k++) {
            Provider p = pick(k);
            try {
                out = Api.chatLive(p, h.system, prompt.toString(), null);
            } catch (Exception e) {
                if (isStopped(e)) break;
                lastErr = e.getMessage() == null ? "خطأ غير معروف" : e.getMessage();
                try {
                    Thread.sleep(1200L * (k + 1));
                } catch (InterruptedException ie) {
                }
            }
        }
        if (out != null) process.append("✓ ").append(label).append(":\n").append(trim(out, 1500)).append("\n\n");
        else if (lastErr != null && !Api.CANCEL.get()) {
            process.append("⚠️ ").append(label).append(": ").append(lastErr).append("\n\n");
        }
        return out;
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) + "…\n[اقتُطع جزء لطول النص]" : s;
    }

    private void finishMessage(final ChatStore.Msg a, final String out, final String err, final String thought) {
        ui.post(() -> {
            a.streaming = false;
            a.seconds = (System.currentTimeMillis() - a.startedAt) / 1000.0;
            if (out != null && !out.trim().isEmpty()) a.text = out;
            else if (Api.CANCEL.get()) a.text = "تم إيقاف التوليد.";
            else a.text = "⚠️ " + (err == null ? "تعذّر الحصول على إجابة — حاول مجددًا" : err);
            if (thought != null && !thought.trim().isEmpty()) a.thought = thought;
            a.model = shortModel(lastProvider);
            extractFiles(a);
            busy = false;
            saveChat();
            refresh();
            updateSendButton();
        });
    }

    private void extractFiles(ChatStore.Msg a) {
        if (a.text == null || a.text.isEmpty()) return;
        String project = chat == null ? Workspace.currentProject(this) : chat.project;
        a.project = project;
        Matcher m = FENCE.matcher(a.text);
        int k = 1;
        while (m.find()) {
            String lang = m.group(1) == null ? "" : m.group(1).trim();
            String info = m.group(2) == null ? "" : m.group(2).trim();
            String code = m.group(3) == null ? "" : m.group(3);
            if (code.trim().isEmpty()) continue;
            String name = Markdown.fileName(info, lang, code, k++);
            Workspace.WsFile f = Workspace.save(this, project, name, code);
            if (f != null && !a.files.contains(f.name)) a.files.add(f.name);
        }
    }

    private void saveChat() {
        if (chat == null) return;
        chat.msgs = new ArrayList<>(msgs);
        ChatStore.save(this, chat);
    }

    private static String titleOf(String text) {
        String t = text == null ? "" : text.trim();
        int nl = t.indexOf('\n');
        if (nl > 0) t = t.substring(0, nl);
        if (t.length() > 40) t = t.substring(0, 40) + "…";
        return t.isEmpty() ? "محادثة جديدة" : t;
    }

    private void newChat() {
        if (busy) {
            toast("انتظر انتهاء التوليد أو أوقفه أولًا");
            return;
        }
        chat = null;
        msgs.clear();
        lastUserText = null;
        lastWasTeam = false;
        refresh();
    }

    private void openChat(ChatStore.Chat ch) {
        if (busy) {
            toast("انتظر انتهاء التوليد أو أوقفه أولًا");
            return;
        }
        chat = ch;
        msgs.clear();
        msgs.addAll(ch.msgs);
        lastUserText = null;
        for (int i = msgs.size() - 1; i >= 0; i--) {
            if ("user".equals(msgs.get(i).role)) {
                lastUserText = msgs.get(i).text;
                break;
            }
        }
        refresh();
    }

    // ===== الأغطية السفلية =====

    private void showSheet(String title, View content) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = Ui.col(this);
        box.setBackground(Ui.shapeTop(Ui.SHEET, dp(28)));
        box.setPadding(dp(16), dp(8), dp(16), dp(22));

        View handle = new View(this);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(36), dp(4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        handle.setLayoutParams(hp);
        handle.setBackground(Ui.shape(0xFF3A3A3C, dp(2)));
        box.addView(handle);

        LinearLayout head = Ui.row(this);
        IconView x = Ui.icon(this, "x", 24, Ui.DIM);
        x.setContentDescription("إغلاق");
        x.setPadding(dp(4), dp(4), dp(4), dp(4));
        x.setClickable(true);
        x.setOnClickListener(v -> d.dismiss());
        head.addView(x, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView t = Ui.text(this, title, 17, Ui.TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        head.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        head.addView(new View(this), new LinearLayout.LayoutParams(dp(36), dp(36)));
        box.addView(head, new LinearLayout.LayoutParams(MATCH, dp(48)));

        box.addView(content, new LinearLayout.LayoutParams(MATCH, WRAP));
        d.setContentView(box);
        d.show();
        sheet = d;
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(MATCH, WRAP);
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_Dialog);
        }
        int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.62f);
        content.measure(View.MeasureSpec.makeMeasureSpec(getResources().getDisplayMetrics().widthPixels,
                        View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        if (content.getMeasuredHeight() > maxH) {
            ViewGroup.LayoutParams lp = content.getLayoutParams();
            lp.height = maxH;
            content.setLayoutParams(lp);
        }
    }

    private void dismissSheet() {
        if (sheet != null && sheet.isShowing()) sheet.dismiss();
        sheet = null;
    }

    private LinearLayout sheetRow(String icon, String title, String sub, boolean destructive, View.OnClickListener onClick) {
        LinearLayout r = Ui.row(this);
        r.setPadding(dp(6), dp(12), dp(6), dp(12));
        r.setBackground(Ui.ripple(Ui.shape(Color.TRANSPARENT, dp(14))));
        r.addView(Ui.icon(this, icon, 22, destructive ? Ui.RED : Ui.DIM), new LinearLayout.LayoutParams(dp(22), dp(22)));
        LinearLayout texts = Ui.col(this);
        texts.addView(Ui.text(this, title, 15, destructive ? Ui.RED : Ui.TEXT), new LinearLayout.LayoutParams(WRAP, WRAP));
        if (sub != null && !sub.isEmpty()) {
            texts.addView(Ui.text(this, sub, 12, Ui.DIM), new LinearLayout.LayoutParams(WRAP, WRAP));
        }
        r.addView(texts, Ui.lp(this, 0, WRAP, 14, 0, 0, 0));
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) texts.getLayoutParams();
        p.weight = 1f;
        if (onClick != null) {
            r.setClickable(true);
            r.setOnClickListener(onClick);
        }
        return r;
    }

    private void showAddSheet() {
        LinearLayout box = Ui.col(this);
        LinearLayout tiles = Ui.row(this);
        tiles.addView(tile("camera", "كاميرا", v -> toast("الكاميرا غير مدعومة في الوضع النصي")),
                tileParams(0, 0, 10, 0));
        tiles.addView(tile("image", "صور", v -> toast("الصور غير مدعومة في الوضع النصي")),
                tileParams(0, 0, 10, 0));
        tiles.addView(tile("paperclip", "ملفات", v -> pickFile()), tileParams(0, 0, 0, 0));
        box.addView(tiles, new LinearLayout.LayoutParams(MATCH, WRAP));

        box.addView(Ui.section(this, "استخدم مشروعًا"), new LinearLayout.LayoutParams(MATCH, WRAP));
        String cur = Workspace.currentProject(this);
        for (String p : Workspace.projects(this)) {
            final String pp = p;
            LinearLayout r = sheetRow("folder", projectLabel(p), null, false, v -> {
                Workspace.setCurrentProject(this, pp);
                dismissSheet();
                toast("المشروع الحالي: " + projectLabel(pp));
            });
            if (p.equals(cur)) {
                r.addView(Ui.icon(this, "check", 20, Ui.TEXT), new LinearLayout.LayoutParams(dp(20), dp(20)));
            }
            box.addView(r, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        box.addView(sheetRow("plus", "مشروع جديد", null, false, v -> {
            dismissSheet();
            askNewProject();
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        showSheet("إضافة إلى المحادثة", box);
    }

    private LinearLayout.LayoutParams tileParams(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = Ui.lp(this, 0, dp(70), l, t, r, b);
        p.weight = 1f;
        return p;
    }

    private View tile(String icon, String label, View.OnClickListener onClick) {
        LinearLayout t = Ui.col(this);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.ripple(Ui.shape(Ui.SURFACE2, dp(16))));
        t.addView(Ui.icon(this, icon, 24, Ui.DIM), new LinearLayout.LayoutParams(dp(24), dp(24)));
        t.addView(Ui.text(this, label, 13, Ui.TEXT), Ui.lp(this, WRAP, WRAP, 0, 8, 0, 0));
        t.setClickable(true);
        t.setOnClickListener(onClick);
        return t;
    }

    private static String projectLabel(String p) {
        return Workspace.DEFAULT.equals(p) ? "مساحة العمل الافتراضية" : p;
    }

    private void askNewProject() {
        final EditText et = new EditText(this);
        et.setHint("اسم المشروع");
        et.setTextColor(Ui.TEXT);
        new AlertDialog.Builder(this)
                .setTitle("مشروع جديد")
                .setView(et)
                .setPositiveButton("إنشاء", (d, w) -> {
                    String name = et.getText().toString().trim();
                    if (name.isEmpty()) return;
                    Workspace.addProject(this, name);
                    Workspace.setCurrentProject(this, name);
                    toast("تم إنشاء المشروع: " + name);
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void pickFile() {
        dismissSheet();
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_FILE);
        } catch (Exception e) {
            toast("تعذّر فتح منتقي الملفات");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_LOCK) {
            if (resultCode == RESULT_OK) unlocked = true;
            else moveTaskToBack(true);
            return;
        }
        if (requestCode == REQ_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) {
                    toast("تعذّر قراءة الملف");
                    return;
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                int total = 0;
                while ((n = in.read(buf)) > 0 && total < 60000) {
                    bos.write(buf, 0, n);
                    total += n;
                }
                in.close();
                String text = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                int bad = 0;
                for (int k = 0; k < Math.min(text.length(), 400); k++) {
                    char ch = text.charAt(k);
                    if (ch == 0 || (ch < 9 && ch != 0)) bad++;
                }
                if (bad > 8) {
                    toast("الملف ليس نصيًا — اختر ملفًا نصيًا أو برمجيًا");
                    return;
                }
                attachText = text.length() > 20000 ? text.substring(0, 20000) + "\n…[اقتُطع]" : text;
                attachName = displayName(uri);
                renderAttachment();
                updateSendButton();
                toast("أُرفق الملف: " + attachName);
            } catch (Exception e) {
                toast("تعذّر قراءة الملف");
            }
        }
    }

    private String displayName(Uri uri) {
        String name = null;
        try (android.database.Cursor c = getContentResolver().query(uri,
                new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = c.getString(idx);
            }
        } catch (Exception ignored) {
        }
        if (name == null || name.isEmpty()) name = uri.getLastPathSegment();
        return name == null ? "file.txt" : name;
    }

    private void showModelsSheet() {
        LinearLayout box = Ui.col(this);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout listBox = Ui.col(this);
        sv.addView(listBox, new ScrollView.LayoutParams(MATCH, WRAP));
        listBox.addView(modelRow("auto", "تلقائي", "تدوير تلقائي بين المزوّدات المتاحة",
                "auto".equals(selectedProvider), true), new LinearLayout.LayoutParams(MATCH, WRAP));
        for (Provider p : Stores.providers(this)) {
            boolean usable = p.enabled && p.base != null && !p.base.trim().isEmpty()
                    && (p.noKeyNeeded || (p.key != null && !p.key.trim().isEmpty()));
            listBox.addView(modelRow(p.id, shortModel(p), p.name, p.id.equals(selectedProvider), usable),
                    new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        box.addView(sv, new LinearLayout.LayoutParams(MATCH, dp(380)));
        showSheet("اختر النموذج", box);
    }

    private View modelRow(final String id, final String title, final String sub, boolean selected, final boolean usable) {
        LinearLayout r = Ui.row(this);
        r.setPadding(dp(12), dp(11), dp(12), dp(11));
        r.setBackground(Ui.ripple(Ui.shape(selected ? Ui.SURFACE3 : Color.TRANSPARENT, dp(14))));
        LinearLayout texts = Ui.col(this);
        TextView t = Ui.text(this, title == null || title.isEmpty() ? "—" : title, 15, usable ? Ui.TEXT : Ui.DIM);
        if (usable) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(t, new LinearLayout.LayoutParams(WRAP, WRAP));
        if (sub != null && !sub.isEmpty()) {
            TextView s = Ui.text(this, sub, 12, Ui.FAINT);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(s, new LinearLayout.LayoutParams(WRAP, WRAP));
        }
        LinearLayout.LayoutParams tp = Ui.lp(this, 0, WRAP, 0, 0, 10, 0);
        tp.weight = 1f;
        r.addView(texts, tp);
        if (selected) r.addView(Ui.icon(this, "check", 18, Ui.TEXT), new LinearLayout.LayoutParams(dp(18), dp(18)));
        if (usable) {
            r.setClickable(true);
            r.setOnClickListener(v -> {
                selectedProvider = id;
                updateModelChip();
                dismissSheet();
            });
        }
        return r;
    }

    private List<String> selectedSkills() {
        List<String> out = new ArrayList<>();
        String raw = Stores.setting(this, "t_skills");
        if (raw == null || raw.isEmpty()) return out;
        for (String s : raw.split(",")) {
            if (!s.trim().isEmpty()) out.add(s.trim());
        }
        return out;
    }

    private void saveSkills(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        Stores.setSetting(this, "t_skills", sb.toString());
    }

    private boolean autoApprove() {
        return "1".equals(Stores.setting(this, "t_auto"));
    }

    private void showToolsSheet() {
        LinearLayout box = Ui.col(this);

        LinearLayout r1 = Ui.row(this);
        r1.setPadding(dp(6), dp(10), dp(6), dp(10));
        r1.addView(Ui.icon(this, "shield", 20, Ui.DIM), new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView t1 = Ui.text(this, "الموافقة التلقائية على الأوامر", 15, Ui.TEXT);
        t1.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        LinearLayout.LayoutParams t1p = Ui.lp(this, 0, WRAP, 12, 0, 8, 0);
        t1p.weight = 1f;
        r1.addView(t1, t1p);
        Switch sw = new Switch(this);
        sw.setChecked(autoApprove());
        sw.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        sw.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{Ui.ACCENT, 0xFF3A3A3C}));
        sw.setOnCheckedChangeListener((b, checked) -> Stores.setSetting(this, "t_auto", checked ? "1" : "0"));
        r1.addView(sw, new LinearLayout.LayoutParams(WRAP, WRAP));
        box.addView(r1, new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(Ui.divider(this), new LinearLayout.LayoutParams(MATCH, dp(1)));
        final TextView skillsTitle = Ui.section(this, "مهارات هذه المحادثة");
        box.addView(skillsTitle, new LinearLayout.LayoutParams(MATCH, WRAP));

        final EditText search = new EditText(this);
        search.setBackground(Ui.shape(Ui.SURFACE2, dp(12), Ui.BORDER, dp(1)));
        search.setHint("ابحث في المهارات...");
        search.setHintTextColor(Ui.FAINT);
        search.setTextColor(Ui.TEXT);
        search.setTextSize(14);
        search.setSingleLine(true);
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        search.setCompoundDrawablesWithIntrinsicBounds(Ui.iconDrawable(this, "search", 18, Ui.DIM), null, null, null);
        search.setCompoundDrawablePadding(dp(8));
        box.addView(search, Ui.lp(this, MATCH, WRAP, 0, 4, 0, 8));

        final LinearLayout listBox = Ui.col(this);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(listBox, new ScrollView.LayoutParams(MATCH, WRAP));
        box.addView(sv, new LinearLayout.LayoutParams(MATCH, dp(360)));

        final List<Object[]> skills = SourceFiles.bundledSources(this);
        final List<String> selected = selectedSkills();
        final Runnable[] holder = new Runnable[1];
        Runnable render = () -> {
            listBox.removeAllViews();
            skillsTitle.setText("مهارات هذه المحادثة"
                    + (selected.isEmpty() ? "" : " (" + selected.size() + ")"));
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for (Object[] s : skills) {
                final String file = String.valueOf(s[0]);
                String title = String.valueOf(s[1]);
                long size = s[2] instanceof Number ? ((Number) s[2]).longValue() : 0L;
                if (!q.isEmpty() && !title.toLowerCase(Locale.ROOT).contains(q)
                        && !file.toLowerCase(Locale.ROOT).contains(q)) continue;
                final boolean on = selected.contains(file);
                String desc = "Python · " + String.format(Locale.US, "%.1f KB", size / 1024f) + " · " + file;
                LinearLayout row = Ui.row(this);
                row.setPadding(dp(10), dp(9), dp(10), dp(9));
                row.setBackground(Ui.ripple(Ui.shape(on ? Ui.SURFACE3 : Color.TRANSPARENT, dp(14))));
                row.addView(Ui.icon(this, "book", 20, Ui.DIM), new LinearLayout.LayoutParams(dp(20), dp(20)));
                LinearLayout texts = Ui.col(this);
                TextView tt = Ui.text(this, title, 14, Ui.TEXT);
                tt.setTypeface(Typeface.DEFAULT_BOLD);
                tt.setSingleLine(true);
                tt.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(tt, new LinearLayout.LayoutParams(WRAP, WRAP));
                TextView dd = Ui.text(this, desc, 12, Ui.DIM);
                dd.setSingleLine(true);
                dd.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(dd, new LinearLayout.LayoutParams(WRAP, WRAP));
                LinearLayout.LayoutParams tp = Ui.lp(this, 0, WRAP, 12, 0, 8, 0);
                tp.weight = 1f;
                row.addView(texts, tp);
                if (on) row.addView(Ui.icon(this, "check", 18, Ui.TEXT), new LinearLayout.LayoutParams(dp(18), dp(18)));
                row.setClickable(true);
                row.setOnClickListener(v -> {
                    if (selected.contains(file)) selected.remove(file);
                    else selected.add(file);
                    saveSkills(selected);
                    holder[0].run();
                });
                listBox.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
            }
            if (listBox.getChildCount() == 0) {
                TextView none = Ui.text(this, "لا توجد مهارات مطابقة", 13, Ui.DIM);
                none.setGravity(Gravity.CENTER);
                listBox.addView(none, Ui.lp(this, MATCH, WRAP, 0, 20, 0, 20));
            }
        };
        holder[0] = render;
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int a) { }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) { }

            @Override
            public void afterTextChanged(Editable s) {
                holder[0].run();
            }
        });
        render.run();
        showSheet("الأدوات والمهارات", box);
    }

    private void showChatMenu(final ChatStore.Chat ch) {
        LinearLayout box = Ui.col(this);
        boolean none = ch == null;
        box.addView(sheetRow("pencil", "إعادة تسمية", null, false, none ? null : v -> {
            dismissSheet();
            askRename(ch);
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(sheetRow("pin", ch != null && ch.starred ? "إزالة النجمة" : "تمييز بنجمة", null, false, none ? null : v -> {
            ch.starred = !ch.starred;
            ChatStore.save(this, ch);
            dismissSheet();
            toast(ch.starred ? "تم التمييز بنجمة" : "أُزيلت النجمة");
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(sheetRow("archive", ch != null && ch.archived ? "إلغاء الأرشفة" : "أرشفة", null, false, none ? null : v -> {
            ch.archived = !ch.archived;
            ChatStore.save(this, ch);
            dismissSheet();
            toast(ch.archived ? "نُقلت إلى المؤرشفة" : "أُعيدت إلى المحادثات");
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(sheetRow("download", "تصدير كـ Markdown", null, false, none ? null : v -> {
            dismissSheet();
            Utils.shareText(this, ch.title, ChatStore.exportMarkdown(ch));
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(sheetRow("trash", "حذف", null, true, none ? null : v -> {
            dismissSheet();
            new AlertDialog.Builder(this)
                    .setTitle("حذف المحادثة؟")
                    .setMessage("سيُحذف \"" + ch.title + "\" نهائيًا.")
                    .setPositiveButton("حذف", (d, w) -> {
                        ChatStore.delete(this, ch.id);
                        if (chat != null && ch.id.equals(chat.id)) newChat();
                        if (drawer.getVisibility() == View.VISIBLE) renderDrawerList();
                        toast("حُذفت المحادثة");
                    })
                    .setNegativeButton("إلغاء", null)
                    .show();
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        showSheet(none ? "محادثة جديدة" : ch.title, box);
    }

    private void askRename(final ChatStore.Chat ch) {
        final EditText et = new EditText(this);
        et.setText(ch.title);
        et.setTextColor(Ui.TEXT);
        new AlertDialog.Builder(this)
                .setTitle("إعادة تسمية")
                .setView(et)
                .setPositiveButton("حفظ", (d, w) -> {
                    String name = et.getText().toString().trim();
                    if (name.isEmpty()) return;
                    ch.title = name;
                    ChatStore.save(this, ch);
                    refresh();
                    if (drawer.getVisibility() == View.VISIBLE) renderDrawerList();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void showAccountSheet() {
        LinearLayout box = Ui.col(this);
        String version = "";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        box.addView(sheetRow("user", "HeroesGPT", "الإصدار " + version, false, null),
                new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(sheetRow("key", "المفاتيح والمزوّدون", "أضف مفاتيحك أو اختر المزوّدات", false, v -> {
            dismissSheet();
            startActivity(new Intent(this, ProvidersActivity.class));
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(sheetRow("download", "التحديث", "تحقق من أحدث إصدار", false, v -> {
            dismissSheet();
            startActivity(new Intent(this, UpdateActivity.class));
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(sheetRow("power", "الواجهة الكلاسيكية", "العودة إلى واجهة هيروس الكل", false, v -> {
            dismissSheet();
            startActivity(new Intent(this, ConsoleActivity.class));
        }), new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout lock = Ui.row(this);
        lock.setPadding(dp(6), dp(12), dp(6), dp(12));
        lock.addView(Ui.icon(this, "lock", 22, Ui.DIM), new LinearLayout.LayoutParams(dp(22), dp(22)));
        LinearLayout texts = Ui.col(this);
        texts.addView(Ui.text(this, "قفل التطبيق برمز PIN", 15, Ui.TEXT), new LinearLayout.LayoutParams(WRAP, WRAP));
        texts.addView(Ui.text(this, "يُطلب الرمز عند فتح التطبيق", 12, Ui.DIM), new LinearLayout.LayoutParams(WRAP, WRAP));
        LinearLayout.LayoutParams tp = Ui.lp(this, 0, WRAP, 14, 0, 8, 0);
        tp.weight = 1f;
        lock.addView(texts, tp);
        final Switch sw = new Switch(this);
        sw.setChecked(!Stores.setting(this, "pin").isEmpty());
        sw.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        sw.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{Ui.ACCENT, 0xFF3A3A3C}));
        sw.setOnCheckedChangeListener((b, checked) -> {
            if (checked) {
                askPin();
            } else {
                Stores.setSetting(this, "pin", "");
                toast("تم إلغاء قفل التطبيق");
            }
        });
        lock.addView(sw, new LinearLayout.LayoutParams(WRAP, WRAP));
        box.addView(lock, new LinearLayout.LayoutParams(MATCH, WRAP));
        showSheet("الحساب", box);
    }

    private void askPin() {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        et.setHint("رمز من 4 إلى 8 أرقام");
        et.setTextColor(Ui.TEXT);
        new AlertDialog.Builder(this)
                .setTitle("تعيين رمز القفل")
                .setView(et)
                .setPositiveButton("حفظ", (d, w) -> {
                    String pin = et.getText().toString().trim();
                    if (pin.length() < 4) {
                        toast("الرمز قصير جدًا");
                        return;
                    }
                    Stores.setSetting(this, "pin", pin);
                    toast("تم تفعيل قفل التطبيق");
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void maybeLock() {
        String pin = Stores.setting(this, "pin");
        if (pin.isEmpty() || unlocked) return;
        try {
            startActivityForResult(new Intent(this, LockActivity.class), REQ_LOCK);
        } catch (Exception ignored) {
        }
    }

    private void cycleThinking() {
        String m = Orchestrator.currentMode(this);
        String next = Orchestrator.MODE_FAST.equals(m) ? Orchestrator.MODE_BALANCED
                : Orchestrator.MODE_BALANCED.equals(m) ? Orchestrator.MODE_DEEP : Orchestrator.MODE_FAST;
        Orchestrator.setMode(this, next);
        toast("وضع التفكير: " + modeLabel(next));
        updateThinkButton();
    }

    private static String modeLabel(String m) {
        if (Orchestrator.MODE_FAST.equals(m)) return "سريع";
        if (Orchestrator.MODE_DEEP.equals(m)) return "عميق";
        return "متوازن";
    }

    // ===== الدرج الجانبي =====

    private void openDrawer() {
        renderDrawer();
        drawer.setVisibility(View.VISIBLE);
        scrim.setVisibility(View.VISIBLE);
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(200).start();
        drawer.setTranslationX(-drawerWidth);
        drawer.animate().translationX(0).setDuration(220)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void closeDrawer() {
        if (drawer.getVisibility() != View.VISIBLE) return;
        scrim.animate().alpha(0f).setDuration(180)
                .withEndAction(() -> scrim.setVisibility(View.GONE)).start();
        drawer.animate().translationX(-drawerWidth).setDuration(200)
                .withEndAction(() -> drawer.setVisibility(View.GONE)).start();
    }

    private void renderDrawer() {
        drawer.removeAllViews();

        LinearLayout head = Ui.row(this);
        TextView name = Ui.text(this, "HeroesGPT", 26, Ui.TEXT);
        name.setTypeface(Ui.serif());
        head.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1f));
        IconView compose = Ui.circleButton(this, "compose", 40, Ui.SURFACE3, Ui.TEXT);
        compose.setContentDescription("محادثة جديدة");
        compose.setOnClickListener(v -> {
            closeDrawer();
            newChat();
        });
        head.addView(compose, new LinearLayout.LayoutParams(dp(40), dp(40)));
        drawer.addView(head, Ui.lp(this, MATCH, WRAP, 4, 0, 0, 14));

        List<ChatStore.Chat> all = ChatStore.list(this);
        int active = 0, archived = 0;
        for (ChatStore.Chat c : all) {
            if (c.archived) archived++;
            else active++;
        }
        drawer.addView(drawerNav("chat", "المحادثات", active, drawerMode == 0, v -> {
            drawerMode = 0;
            drawerProject = null;
            renderDrawer();
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        drawer.addView(drawerNav("folder", "المشاريع", Workspace.projects(this).size(), drawerMode == 1, v -> {
            drawerMode = 1;
            drawerProject = null;
            renderDrawer();
        }), new LinearLayout.LayoutParams(MATCH, WRAP));
        drawer.addView(drawerNav("archive", "المؤرشفة", archived, drawerMode == 2, v -> {
            drawerMode = 2;
            drawerProject = null;
            renderDrawer();
        }), new LinearLayout.LayoutParams(MATCH, WRAP));

        String label;
        if (drawerMode == 1) label = "المشاريع";
        else if (drawerMode == 2) label = "المؤرشفة";
        else if (drawerMode == 3) label = drawerProject;
        else label = "الأخيرة";
        drawer.addView(Ui.section(this, label), new LinearLayout.LayoutParams(MATCH, WRAP));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        drawerList = Ui.col(this);
        sv.addView(drawerList, new ScrollView.LayoutParams(MATCH, WRAP));
        drawer.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        drawer.addView(toolsRow(), Ui.lp(this, MATCH, WRAP, 0, 8, 0, 10));

        LinearLayout bottom = Ui.row(this);
        if (drawerSearch == null) {
            drawerSearch = new EditText(this);
            drawerSearch.setBackground(Ui.shape(Ui.SURFACE2, dp(22), Ui.BORDER, dp(1)));
            drawerSearch.setHint("ابحث في محادثاتك...");
            drawerSearch.setHintTextColor(Ui.FAINT);
            drawerSearch.setTextColor(Ui.TEXT);
            drawerSearch.setTextSize(14);
            drawerSearch.setSingleLine(true);
            drawerSearch.setPadding(dp(16), dp(10), dp(16), dp(10));
            drawerSearch.setCompoundDrawablesWithIntrinsicBounds(Ui.iconDrawable(this, "search", 18, Ui.DIM), null, null, null);
            drawerSearch.setCompoundDrawablePadding(dp(8));
            drawerSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int st, int c, int a) { }

                @Override
                public void onTextChanged(CharSequence s, int st, int b, int c) { }

                @Override
                public void afterTextChanged(Editable s) {
                    drawerQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                    renderDrawerList();
                }
            });
        }
        bottom.addView(drawerSearch, new LinearLayout.LayoutParams(0, dp(44), 1f));
        TextView avatar = Ui.text(this, "H", 16, Color.BLACK);
        avatar.setTypeface(Typeface.DEFAULT_BOLD);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(Ui.ripple(Ui.oval(Color.WHITE)));
        avatar.setClickable(true);
        avatar.setOnClickListener(v -> {
            closeDrawer();
            showAccountSheet();
        });
        bottom.addView(avatar, Ui.lp(this, 40, 40, 10, 0, 0, 0));
        drawer.addView(bottom, new LinearLayout.LayoutParams(MATCH, dp(44)));

        renderDrawerList();
    }

    private View drawerNav(String icon, String title, int count, boolean selected, View.OnClickListener onClick) {
        LinearLayout r = Ui.row(this);
        r.setPadding(dp(12), dp(11), dp(12), dp(11));
        r.setBackground(Ui.ripple(Ui.shape(selected ? Ui.SURFACE3 : Color.TRANSPARENT, dp(14))));
        r.addView(Ui.icon(this, icon, 20, Ui.DIM), new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView t = Ui.text(this, title, 15, Ui.TEXT);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        LinearLayout.LayoutParams tp = Ui.lp(this, 0, WRAP, 12, 0, 8, 0);
        tp.weight = 1f;
        r.addView(t, tp);
        if (count > 0) r.addView(Ui.text(this, String.valueOf(count), 13, Ui.DIM), new LinearLayout.LayoutParams(WRAP, WRAP));
        r.setClickable(true);
        r.setOnClickListener(onClick);
        return r;
    }

    private View toolsRow() {
        HorizontalScrollView sv = new HorizontalScrollView(this);
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.row(this);
        row.addView(toolPill("github", "GitHub", GithubActivity.class));
        row.addView(toolPill("library", "المكتبة", LibraryActivity.class));
        row.addView(toolPill("search", "بحث", SearchActivity.class));
        row.addView(toolPill("list", "السجلات", RecordsActivity.class));
        row.addView(toolPill("history", "الذاكرة", MemoryLogActivity.class));
        row.addView(toolPill("key", "المفاتيح", ProvidersActivity.class));
        row.addView(toolPill("download", "التحديث", UpdateActivity.class));
        sv.addView(row, new HorizontalScrollView.LayoutParams(WRAP, WRAP));
        return sv;
    }

    private View toolPill(String icon, String label, final Class<?> target) {
        LinearLayout l = Ui.row(this);
        l.setBackground(Ui.ripple(Ui.shape(Ui.SURFACE2, dp(18), Ui.BORDER, dp(1))));
        l.setPadding(dp(12), dp(8), dp(14), dp(8));
        l.addView(Ui.icon(this, icon, 16, Ui.DIM), new LinearLayout.LayoutParams(dp(16), dp(16)));
        l.addView(Ui.text(this, label, 13, Ui.TEXT), Ui.lp(this, WRAP, WRAP, 6, 0, 0, 0));
        l.setClickable(true);
        l.setOnClickListener(v -> {
            closeDrawer();
            try {
                startActivity(new Intent(this, target));
            } catch (Exception e) {
                toast("تعذّر فتح القسم");
            }
        });
        return l;
    }

    private void renderDrawerList() {
        if (drawerList == null) return;
        drawerList.removeAllViews();
        List<ChatStore.Chat> all = ChatStore.list(this);

        if (drawerMode == 1) {
            for (String p : Workspace.projects(this)) {
                final String pp = p;
                int n = 0;
                for (ChatStore.Chat c : all) {
                    if (!c.archived && p.equals(c.project)) n++;
                }
                LinearLayout r = Ui.row(this);
                r.setPadding(dp(12), dp(11), dp(12), dp(11));
                r.setBackground(Ui.ripple(Ui.shape(Color.TRANSPARENT, dp(14))));
                r.addView(Ui.icon(this, "folder", 18, Ui.DIM), new LinearLayout.LayoutParams(dp(18), dp(18)));
                TextView t = Ui.text(this, projectLabel(p), 15, Ui.TEXT);
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams tp = Ui.lp(this, 0, WRAP, 10, 0, 8, 0);
                tp.weight = 1f;
                r.addView(t, tp);
                r.addView(Ui.text(this, n + " · " + Workspace.count(this, p) + " ملف", 12, Ui.DIM),
                        new LinearLayout.LayoutParams(WRAP, WRAP));
                r.setClickable(true);
                r.setOnClickListener(v -> {
                    drawerMode = 3;
                    drawerProject = pp;
                    renderDrawer();
                });
                drawerList.addView(r, new LinearLayout.LayoutParams(MATCH, WRAP));
            }
            return;
        }

        boolean showArchived = drawerMode == 2;
        boolean found = false;
        for (ChatStore.Chat c : all) {
            if (c.archived != showArchived) continue;
            if (drawerMode == 3 && !c.project.equals(drawerProject)) continue;
            String title = c.title == null ? "" : c.title;
            if (!drawerQuery.isEmpty() && !title.toLowerCase(Locale.ROOT).contains(drawerQuery)) continue;
            found = true;
            final ChatStore.Chat cc = c;
            boolean selected = chat != null && chat.id.equals(c.id);
            LinearLayout r = Ui.row(this);
            r.setPadding(dp(12), dp(11), dp(6), dp(11));
            r.setBackground(Ui.ripple(Ui.shape(selected ? Ui.SURFACE3 : Color.TRANSPARENT, dp(14))));
            TextView t = Ui.text(this, (c.starred ? "★ " : "") + (title.isEmpty() ? "محادثة" : title), 15, Ui.TEXT);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            LinearLayout.LayoutParams tp = Ui.lp(this, 0, WRAP, 0, 0, 6, 0);
            tp.weight = 1f;
            r.addView(t, tp);
            IconView more = Ui.icon(this, "more", 20, Ui.DIM);
            more.setContentDescription("خيارات المحادثة");
            more.setPadding(dp(4), dp(4), dp(4), dp(4));
            more.setClickable(true);
            more.setOnClickListener(v -> showChatMenu(cc));
            r.addView(more, new LinearLayout.LayoutParams(dp(30), dp(30)));
            r.setClickable(true);
            r.setOnClickListener(v -> {
                closeDrawer();
                openChat(cc);
            });
            drawerList.addView(r, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        if (!found) {
            TextView none = Ui.text(this, drawerQuery.isEmpty() ? "لا توجد محادثات بعد" : "لا نتائج", 13, Ui.FAINT);
            none.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            none.setPadding(dp(12), dp(10), dp(12), dp(10));
            drawerList.addView(none, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
    }

    // ===== مساحة العمل وعارض الملفات =====

    private void showWorkspace() {
        renderWorkspace();
        workspacePanel.setVisibility(View.VISIBLE);
        workspacePanel.setAlpha(0f);
        workspacePanel.animate().alpha(1f).setDuration(160).start();
    }

    private void hideWorkspace() {
        workspacePanel.animate().alpha(0f).setDuration(140)
                .withEndAction(() -> workspacePanel.setVisibility(View.GONE)).start();
    }

    private void renderWorkspace() {
        workspacePanel.removeAllViews();
        LinearLayout box = Ui.col(this);
        box.setPadding(dp(16), dp(14), dp(16), dp(10));

        LinearLayout head = Ui.row(this);
        head.addView(Ui.icon(this, "folder", 20, Ui.TEXT), new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView title = Ui.text(this, "ملفات مساحة العمل", 17, Ui.TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, Ui.lp(this, WRAP, WRAP, 10, 0, 0, 0));
        String project = Workspace.currentProject(this);
        TextView sub = Ui.text(this, projectLabel(project), 13, Ui.DIM);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(sub, Ui.lp(this, WRAP, WRAP, 6, 0, 0, 0));
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        IconView refresh = Ui.icon(this, "refresh", 22, Ui.DIM);
        refresh.setContentDescription("تحديث");
        refresh.setPadding(dp(5), dp(5), dp(5), dp(5));
        refresh.setClickable(true);
        refresh.setOnClickListener(v -> renderWorkspace());
        head.addView(refresh, new LinearLayout.LayoutParams(dp(34), dp(34)));
        IconView close = Ui.icon(this, "x", 22, Ui.DIM);
        close.setContentDescription("إغلاق");
        close.setPadding(dp(5), dp(5), dp(5), dp(5));
        close.setClickable(true);
        close.setOnClickListener(v -> hideWorkspace());
        head.addView(close, Ui.lp(this, 34, 34, 6, 0, 0, 0));
        box.addView(head, new LinearLayout.LayoutParams(MATCH, dp(44)));
        box.addView(Ui.divider(this), new LinearLayout.LayoutParams(MATCH, dp(1)));

        List<Workspace.WsFile> files = Workspace.list(this, project);
        if (files.isEmpty()) {
            TextView empty = Ui.text(this, "لا ملفات بعد. ستظهر هنا الملفات التي ينشئها الوكيل.", 14, Ui.DIM);
            empty.setGravity(Gravity.CENTER);
            box.addView(empty, Ui.lp(this, MATCH, WRAP, 0, 44, 0, 0));
        } else {
            ScrollView sv = new ScrollView(this);
            sv.setVerticalScrollBarEnabled(false);
            LinearLayout listBox = Ui.col(this);
            for (Workspace.WsFile f : files) {
                final Workspace.WsFile ff = f;
                LinearLayout r = Ui.row(this);
                r.setBackground(Ui.ripple(Ui.shape(Ui.SURFACE2, dp(14))));
                r.setPadding(dp(14), dp(12), dp(14), dp(12));
                r.addView(Ui.icon(this, "file", 22, Ui.DIM), new LinearLayout.LayoutParams(dp(22), dp(22)));
                LinearLayout texts = Ui.col(this);
                TextView n = Ui.text(this, f.name, 15, Ui.TEXT);
                n.setTypeface(Typeface.DEFAULT_BOLD);
                n.setSingleLine(true);
                n.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                texts.addView(n, new LinearLayout.LayoutParams(WRAP, WRAP));
                texts.addView(Ui.text(this, "ملف · " + Workspace.ext(f.name) + " · " + Workspace.sizeLabel(f.content), 12, Ui.DIM),
                        new LinearLayout.LayoutParams(WRAP, WRAP));
                LinearLayout.LayoutParams tp = Ui.lp(this, 0, WRAP, 12, 0, 0, 0);
                tp.weight = 1f;
                r.addView(texts, tp);
                r.setClickable(true);
                r.setOnClickListener(v -> showViewer(ff.project, ff.name));
                listBox.addView(r, Ui.lp(this, MATCH, WRAP, 0, 8, 0, 0));
            }
            sv.addView(listBox, new ScrollView.LayoutParams(MATCH, WRAP));
            box.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        }
        workspacePanel.addView(box, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private void showViewer(final String project, final String name) {
        viewerPanel.removeAllViews();
        final String content = Workspace.read(this, project, name);
        LinearLayout box = Ui.col(this);
        box.setPadding(dp(10), dp(12), dp(10), dp(10));

        LinearLayout head = Ui.row(this);
        IconView back = Ui.icon(this, "chevron_left", 24, Ui.TEXT);
        back.setContentDescription("رجوع");
        back.setPadding(dp(5), dp(5), dp(5), dp(5));
        back.setClickable(true);
        back.setOnClickListener(v -> hideViewer());
        head.addView(back, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView title = Ui.text(this, name, 16, Ui.TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        LinearLayout.LayoutParams tp = Ui.lp(this, 0, WRAP, 6, 0, 8, 0);
        tp.weight = 1f;
        head.addView(title, tp);
        head.addView(viewerAction("copy", "نسخ", v -> {
            Utils.copy(this, content);
            toast("تم نسخ الملف");
        }), new LinearLayout.LayoutParams(dp(34), dp(34)));
        head.addView(viewerAction("download", "تنزيل", v -> Utils.shareText(this, name, content)),
                new LinearLayout.LayoutParams(dp(34), dp(34)));
        head.addView(viewerAction("trash", "حذف", v -> new AlertDialog.Builder(this)
                .setTitle("حذف الملف؟")
                .setMessage("سيُحذف \"" + name + "\" من مساحة العمل.")
                .setPositiveButton("حذف", (d, w) -> {
                    Workspace.delete(this, project, name);
                    hideViewer();
                    if (workspacePanel.getVisibility() == View.VISIBLE) renderWorkspace();
                    toast("حُذف الملف");
                })
                .setNegativeButton("إلغاء", null)
                .show()), new LinearLayout.LayoutParams(dp(34), dp(34)));
        head.addView(viewerAction("x", "إغلاق", v -> hideViewer()), new LinearLayout.LayoutParams(dp(34), dp(34)));
        box.addView(head, new LinearLayout.LayoutParams(MATCH, dp(44)));
        box.addView(Ui.divider(this), new LinearLayout.LayoutParams(MATCH, dp(1)));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        TextView body = Ui.text(this, numbered(content), 13, 0xFFD6D6DA);
        body.setTypeface(Typeface.MONOSPACE);
        body.setLineSpacing(dp(4), 1f);
        body.setTextDirection(View.TEXT_DIRECTION_LTR);
        hsv.addView(body, new HorizontalScrollView.LayoutParams(WRAP, WRAP));
        sv.addView(hsv, new ScrollView.LayoutParams(MATCH, WRAP));
        box.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        viewerPanel.addView(box, new FrameLayout.LayoutParams(MATCH, MATCH));
        viewerPanel.setVisibility(View.VISIBLE);
        viewerPanel.setAlpha(0f);
        viewerPanel.animate().alpha(1f).setDuration(160).start();
    }

    private View viewerAction(String icon, String desc, View.OnClickListener onClick) {
        IconView v = Ui.icon(this, icon, 22, Ui.DIM);
        v.setContentDescription(desc);
        v.setPadding(dp(5), dp(5), dp(5), dp(5));
        v.setClickable(true);
        v.setOnClickListener(onClick);
        return v;
    }

    private void hideViewer() {
        viewerPanel.animate().alpha(0f).setDuration(140)
                .withEndAction(() -> viewerPanel.setVisibility(View.GONE)).start();
    }

    private static CharSequence numbered(String content) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        String[] lines = (content == null ? "" : content).replace("\r\n", "\n").split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String num = String.valueOf(i + 1);
            while (num.length() < 4) num = " " + num;
            int st = sb.length();
            sb.append(num).append("  ");
            int en = sb.length();
            sb.setSpan(new ForegroundColorSpan(Ui.FAINT), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append(lines[i]);
            if (i < lines.length - 1) sb.append('\n');
        }
        return sb;
    }
}
