package com.yize.ardenai;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ImageView;
import android.widget.CheckBox;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Arden AI — original AI assistant UI, programmatic Views, no third-party libs. */
public class MainActivity extends Activity {
    // v4 原创视觉语言「山海」：深海松绿 + 琥珀 + 暖砂底 / 深墨绿。
    static int BG = Color.parseColor("#F7F3EC");
    static int CARD = Color.parseColor("#FFFDF8");
    static int CARD2 = Color.parseColor("#EFE7D8");
    static int TEXT = Color.parseColor("#17302B");
    static int MUTED = Color.parseColor("#5F6F68");
    static int BORDER = Color.parseColor("#E2D8C4");
    static int NAV = Color.parseColor("#FFFDF8");
    static boolean LIGHT = true;
    static final int TEAL = Color.parseColor("#0E5F56");
    static final int TEAL_DARK = Color.parseColor("#0A463F");
    static final int AMBER = Color.parseColor("#E8A33D");
    // 兼容旧引用名：PURPLE=琥珀点缀，BLUE=松绿强调，GREEN=松绿。
    static final int PURPLE = AMBER;
    static final int BLUE = Color.parseColor("#14705F");
    static final int GREEN = Color.parseColor("#14705F");

    private SharedPreferences prefs;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private LinearLayout content;
    private LinearLayout navBar;
    private ScrollView mainScroll;
    private LinearLayout chatDock;
    private int tab = 0;
    private float fontScale = 1f;
    private boolean generating = false;
    private boolean cancelGen = false;
    private int onboardPage = 0;
    private int roleIndex = 0;
    private JSONArray sessions;
    private int currentSession = -1;
    private EditText chatInput;
    private String pendingPrompt = "";
    private int createTab = 0;
    private int wordIndex = 0;
    private boolean wordFlipped = false;
    private int mathA, mathB, mathOp;
    private final Random random = new Random();
    private TextToSpeech tts;
    private String toolCategory = "全部";
    private String discoverCategory = "全部";
    private android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private int pomoLeft = 0; private boolean pomoRunning = false;
    private long youthTickStart = 0;
    private String youthNightRemindedKey = "";
    private String translateFrom = "auto";
    private String translateTo = "en";
    private String memoryCategory = "全部";
    // v3.0 streaming / attachments / agent mode
    private boolean streamActive = false;
    private final StringBuilder streamBuf = new StringBuilder();
    private TextView streamBody;
    private TextView typingView;
    private int streamSession = -1;
    private int streamReplace = -1;
    private String streamModel = "free";
    private String streamChart = "";
    private String pendingImageDataUrl = "";
    private String pendingImageName = "";
    private android.graphics.Bitmap pendingThumb;
    private final java.util.List<String[]> pendingFiles = new ArrayList<>();
    private String agentMode = "";
    // v4 历史包导入导出（SAF）
    private String pendingExportJson = "";
    private HistoryCore.Package pendingImport;
    private HistoryCore.Stats pendingImportStats;
    // v4 媒体工具状态
    private byte[] pendingMediaBytes;
    private String mediaInfo = "";
    private android.graphics.Bitmap mediaThumb;
    private android.net.Uri mediaVideoUri;
    // v4.1 账号云同步 / 历史搜索 / 流式审核
    private boolean syncing = false;
    private String historyQuery = "";
    private boolean streamBlocked = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("ardenai", MODE_PRIVATE);
        fontScale = prefs.getFloat("font_scale", 1f);
        applyTheme(prefs.getBoolean("light_theme", true));
        loadSessions();
        if (!prefs.getBoolean("agreed", false)) { showOnboarding(); return; }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);
        root.addView(header());
        mainScroll = new ScrollView(this);
        mainScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(10), dp(16), dp(28));
        mainScroll.addView(content);
        root.addView(mainScroll);
        // v4.1.1 聊天输入固定底部 dock（仅对话页显示，键盘弹出时随 adjustResize 上移）
        chatDock = new LinearLayout(this);
        chatDock.setOrientation(LinearLayout.VERTICAL);
        chatDock.setBackgroundColor(BG);
        chatDock.setPadding(dp(16), dp(6), dp(16), dp(8));
        chatDock.setVisibility(View.GONE);
        root.addView(chatDock);
        navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setBackgroundColor(NAV);
        navBar.setPadding(dp(10), dp(8), dp(10), dp(12));
        root.addView(navBar);
        setContentView(root);
        showTab(0);
        migrateLegacyToken();
        maybeAutoSync();
    }

    // ------------------------------------------------------------ helpers
    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    TextView tv(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size * fontScale);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.3f);
        return t;
    }

    GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp((int) radius));
        if (color != Color.TRANSPARENT) g.setStroke(dp(1), BORDER);
        return g;
    }

    /** 按下态：同色系略深/略亮一档，动效克制、只给触感反馈。 */
    StateListDrawable pressable(GradientDrawable normal, GradientDrawable pressed) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[]{}, normal);
        return states;
    }

    /** 主按钮/用户气泡：深海松绿实色，大圆角（v4 山海视觉）。 */
    GradientDrawable gradient() {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{TEAL, TEAL_DARK});
        g.setCornerRadius(dp(20));
        return g;
    }

    GradientDrawable gradientPressed() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(TEAL_DARK);
        g.setCornerRadius(dp(20));
        return g;
    }

    /** 原创菱形山海标志：菱形轮廓内一座山峰 + 一道海浪，琥珀点睛。 */
    View logoView(int sizeDp) {
        View v = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Path diamond = new android.graphics.Path();
            private final android.graphics.Path peak = new android.graphics.Path();
            private final android.graphics.Path peak2 = new android.graphics.Path();
            private final android.graphics.Path wave = new android.graphics.Path();
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float w = getWidth(), h = getHeight();
                float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f - dp(2);
                diamond.reset(); peak.reset(); peak2.reset(); wave.reset();
                paint.setStyle(Paint.Style.FILL);
                diamond.moveTo(cx, cy - r);
                diamond.lineTo(cx + r, cy);
                diamond.lineTo(cx, cy + r);
                diamond.lineTo(cx - r, cy);
                diamond.close();
                paint.setColor(TEAL);
                canvas.drawPath(diamond, paint);
                // 山峰（暖砂色）

                peak.moveTo(cx - r * 0.52f, cy + r * 0.18f);
                peak.lineTo(cx - r * 0.08f, cy - r * 0.42f);
                peak.lineTo(cx + r * 0.30f, cy + r * 0.18f);
                peak.close();
                paint.setColor(Color.parseColor("#F7F3EC"));
                canvas.drawPath(peak, paint);
                // 琥珀小峰

                peak2.moveTo(cx + r * 0.08f, cy + r * 0.18f);
                peak2.lineTo(cx + r * 0.38f, cy - r * 0.20f);
                peak2.lineTo(cx + r * 0.58f, cy + r * 0.18f);
                peak2.close();
                paint.setColor(AMBER);
                canvas.drawPath(peak2, paint);
                // 海浪弧线
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(Color.parseColor("#F7F3EC"));

                wave.moveTo(cx - r * 0.45f, cy + r * 0.42f);
                wave.quadTo(cx - r * 0.22f, cy + r * 0.26f, cx, cy + r * 0.42f);
                wave.quadTo(cx + r * 0.22f, cy + r * 0.58f, cx + r * 0.45f, cy + r * 0.42f);
                canvas.drawPath(wave, paint);
            }
        };
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        v.setContentDescription(tr("Arden AI 菱形山海标志", "Arden AI diamond mountain-sea logo"));
        return v;
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, 26));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        c.setElevation(dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        c.setLayoutParams(lp);
        return c;
    }

    Button btn(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(15);
        b.setTextColor(primary ? Color.WHITE : TEXT);
        b.setAllCaps(false);
        b.setBackground(primary
                ? pressable(gradient(), gradientPressed())
                : pressable(round(CARD2, 20),
                        round(LIGHT ? Color.parseColor("#E4D9C2")
                                : Color.parseColor("#22463D"), 20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        b.setLayoutParams(lp);
        b.setPadding(dp(20), dp(10), dp(20), dp(10));
        b.setMinHeight(dp(48));
        b.setMinWidth(dp(48));
        if (b.getContentDescription() == null) b.setContentDescription(s);
        return b;
    }

    Button chip(String s, boolean selected) {
        Button b = btn(s, selected);
        b.setTextSize(13);
        if (!selected) b.setTextColor(MUTED);
        return b;
    }

    EditText input(String hint, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(TEXT);
        e.setTextSize(15);
        GradientDrawable inputNormal = round(CARD2, 16);
        GradientDrawable inputFocused = round(CARD2, 16);
        inputFocused.setStroke(dp(2), TEAL);
        StateListDrawable inputStates = new StateListDrawable();
        inputStates.addState(new int[]{android.R.attr.state_focused}, inputFocused);
        inputStates.addState(new int[]{}, inputNormal);
        e.setBackground(inputStates);
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
        e.setMinHeight(dp(48));
        e.setContentDescription(hint);
        if (multiline) {
            e.setMinLines(3);
            e.setGravity(Gravity.TOP);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        e.setLayoutParams(lp);
        return e;
    }

    LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    HorizontalScrollView hscroll(View child) {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(child);
        return h;
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    View header() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(14), dp(16), dp(14), dp(6));
        Button menu = chip("☰", false);
        menu.setTextSize(18);
        menu.setContentDescription(tr("菜单", "Menu"));
        menu.setOnClickListener(v -> showDrawer());
        h.addView(menu);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(6), 0, 0, 0);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(logoView(40));
        titles.addView(tv("Arden AI", 20, TEXT, true));
        titles.addView(tv(tr("Arden LLC · 山海之间，打开就能用", "By Arden LLC · Ready to use"), 11, MUTED, false));
        h.addView(titles);
        Button newChat = chip(tr("＋ 新对话", "＋ New"), true);
        newChat.setContentDescription(tr("新对话", "New chat"));
        newChat.setOnClickListener(v -> { currentSession = -1; curSession(); showTab(1); });
        h.addView(newChat);
        return h;
    }

    /** 左上角抽屉菜单：历史、记忆、工具箱、灵感、设置与协议收纳于此。 */
    void showDrawer() {
        String[] items = en()
                ? new String[]{"＋ New Chat", "History", "Long-term Memory", "Toolbox",
                        "Ideas & Prompts", "Your Profile", "Task Planner", "Settings (Me)", "User Agreement", "Privacy Policy",
                        "Content Rules", "Protection of Minors", "About Arden AI"}
                : new String[]{"＋ 新对话", "历史对话", "长期记忆", "工具箱",
                        "灵感与提示词", "用户画像", "任务规划", "设置（我的）", "用户协议", "隐私政策",
                        "内容规范", "未成年人保护", "关于 Arden AI"};
        new AlertDialog.Builder(this)
                .setTitle("Arden AI  ·  Arden LLC")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: currentSession = -1; curSession(); showTab(1); break;
                        case 1: pageHistory(); break;
                        case 2: pageMemory(); break;
                        case 3: showTab(2); break;
                        case 4: showTab(3); break;
                        case 5: pageProfile(); break;
                        case 6: openTool("agentplan"); break;
                        case 7: showTab(4); break;
                        case 8: showTextPage(items[8], en() ? Texts.USER_AGREEMENT_EN : Texts.USER_AGREEMENT); break;
                        case 9: showTextPage(items[9], en() ? Texts.PRIVACY_POLICY_EN : Texts.PRIVACY_POLICY); break;
                        case 10: showTextPage(items[10], en() ? Texts.CONTENT_RULES_EN : Texts.CONTENT_RULES); break;
                        case 11: showTextPage(items[11], en() ? Texts.MINOR_PROTECTION_EN : Texts.MINOR_PROTECTION); break;
                        default: showTextPage(items[12], Texts.ABOUT); break;
                    }
                })
                .setNegativeButton(tr("关闭", "Close"), null)
                .show();
    }

    /**
     * 是否使用内置免费模型（v2.1.0）：新用户默认免费模型，开屏即聊，
     * 不被填 Key 引导挡路；已有 Key 的老用户默认保留高级模型。
     */
    boolean useFreeModel() {
        if (prefs.contains("model_mode")) {
            return "free".equals(prefs.getString("model_mode", "free"));
        }
        return !hasKey();
    }

    void setModelMode(boolean free) {
        prefs.edit().putString("model_mode", free ? "free" : "advanced").apply();
    }

    /** 从长期记忆读取用户称呼（拟人化：记得怎么称呼对方）。 */
    String userName() {
        return memoryOn() ? MemoryCore.userNameFrom(loadMemory()) : "";
    }

    /** 简洁的模型切换条：免费模型（本地运行）/ 高级模型（自备 Key）。 */
    LinearLayout modelBar() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout r = row();
        boolean free = useFreeModel();
        Button freeBtn = chip(tr("Arden 免费模型 · 本地运行", "Arden Free Model · On-device"), free);
        freeBtn.setContentDescription(tr("使用 Arden 免费模型，本地运行", "Use Arden Free Model, on-device"));
        freeBtn.setOnClickListener(v -> {
            setModelMode(true);
            toast(tr("已切换到免费模型 · 本地运行", "Switched to Free Model · On-device"));
            showTab(tab);
        });
        r.addView(freeBtn);
        Button advBtn = chip(tr("高级模型（自备 Key）", "Advanced (your key)"), !free);
        advBtn.setContentDescription(tr("切换到高级模型，需要自备 API Key", "Switch to advanced model, your own API key"));
        advBtn.setOnClickListener(v -> {
            if (hasKey()) {
                setModelMode(false);
                toast(tr("已切换到高级模型", "Switched to advanced model"));
                showTab(tab);
            } else {
                toast(tr("高级模型需自备 Key，先去设置填一下（可选）",
                        "Advanced model needs your key; set it up in Me (optional)"));
                showTab(4);
            }
        });
        r.addView(advBtn);
        box.addView(hscroll(r));
        box.addView(tv(free
                        ? tr("免费模型本地运行、不联网：常见问答、计算、写作模板、基础翻译、闲聊陪伴都能用；不是云端大模型，复杂与实时问题会如实说明边界。",
                                "Free model runs on-device, no network: common Q&A, calculation, writing templates, basic translation, and chat. It is not a cloud large model and will say so when it reaches its limits.")
                        : tr("高级模型使用你自备的 Key（七个预设），请求由本机直达服务商；随时可切回免费模型。",
                                "Advanced model uses your own key (seven presets), sent directly from this device. Switch back to the Free Model anytime."),
                12, MUTED, false));
        return box;
    }

    /** 用免费模型回复一条输入；history 为此前的消息（不含当前输入）。 */
    String freeReplyFor(String text, JSONArray priorMessages) {
        java.util.List<String> roles = new ArrayList<>();
        java.util.List<String> texts = new ArrayList<>();
        if (priorMessages != null) {
            for (int i = 0; i < priorMessages.length(); i++) {
                JSONObject m = priorMessages.optJSONObject(i);
                if (m != null) {
                    roles.add(m.optString("r"));
                    texts.add(m.optString("c"));
                }
            }
        }
        String reply = FreeModel.reply(text, roles, texts, userName(),
                System.currentTimeMillis(), Texts.ROLE_NAMES[roleIndex]);
        // 输出审核：免费模型回复同样过审，命中统一拒答一句
        Moderation.Hit hit = checkModeration(reply);
        if (hit != null) {
            logModeration("输出", hit);
            return Texts.REFUSAL;
        }
        return reply;
    }

    TextView sectionTitle(String zh, String enText) {
        TextView t = tv(tr(zh, enText), 17, TEXT, true);
        t.setPadding(0, dp(14), 0, dp(2));
        return t;
    }

    void showTab(int t) {
        if (tab == 1 && t != 1) {
            accumulateYouthUsage();
            youthTickStart = 0;
        }
        tab = t;
        buildNav();
        content.removeAllViews();
        if (chatDock != null) {
            chatDock.removeAllViews();
            chatDock.setVisibility(t == 1 ? View.VISIBLE : View.GONE);
        }
        switch (t) {
            case 0: pageHome(); break;
            case 1: pageChat(); break;
            case 2: pageCreate(); break;
            case 3: pageDiscover(); break;
            default: pageMine(); break;
        }
        if (t == 1) scrollChatToBottom();
    }

    /** 对话页自动滚到底（发送后/生成后/进入对话页）。 */
    void scrollChatToBottom() {
        if (mainScroll == null) return;
        mainScroll.post(() -> mainScroll.fullScroll(View.FOCUS_DOWN));
    }

    void buildNav() {
        // v2.0 极简底栏：只留 3 项。内部 tab 0/1=对话，2/3=工具，4=我的。
        navBar.removeAllViews();
        String[] labels = en() ? new String[]{"◈ Chat", "▦ Tools", "◉ Me"}
                : new String[]{"◈ 对话", "▦ 工具", "◉ 我的"};
        int[] targets = {0, 2, 4};
        int active = tab <= 1 ? 0 : tab <= 3 ? 1 : 2;
        for (int i = 0; i < labels.length; i++) {
            final int idx = targets[i];
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setTextSize(15);
            b.setAllCaps(false);
            b.setTextColor(i == active ? Color.WHITE : MUTED);
            if (i == active) b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setBackground(i == active
                    ? pressable(gradient(), gradientPressed())
                    : round(Color.TRANSPARENT, 16));
            b.setMinHeight(dp(52));
            b.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            b.setContentDescription(labels[i]);
            b.setOnClickListener(v -> showTab(idx));
            navBar.addView(b);
        }
    }

    // ------------------------------------------------------------ data
    void loadSessions() {
        try {
            sessions = new JSONArray(prefs.getString("sessions", "[]"));
        } catch (Exception e) {
            sessions = new JSONArray();
        }
        ensureSessionIds();
        currentSession = sessions.length() > 0 ? 0 : -1;
    }

    /** v4：每段对话/每条消息都有稳定 id，历史包导入去重靠它。 */
    void ensureSessionIds() {
        try {
            for (int i = 0; i < sessions.length(); i++) {
                JSONObject sess = sessions.optJSONObject(i);
                if (sess == null) continue;
                if (sess.optString("id").isEmpty()) {
                    sess.put("id", "c-" + java.util.UUID.randomUUID());
                }
                if (sess.optLong("createdAt") == 0) {
                    sess.put("createdAt", System.currentTimeMillis());
                }
                JSONArray ms = sess.optJSONArray("messages");
                if (ms != null) {
                    for (int j = 0; j < ms.length(); j++) {
                        JSONObject m = ms.optJSONObject(j);
                        if (m != null && m.optString("id").isEmpty()) {
                            m.put("id", "m-" + java.util.UUID.randomUUID());
                        }
                    }
                }
            }
        } catch (Exception ignored) { }
    }

    void saveSessions() {
        ensureSessionIds();
        prefs.edit().putString("sessions", sessions.toString()).apply();
    }

    JSONObject curSession() {
        try {
            if (currentSession < 0 || currentSession >= sessions.length()) {
                JSONObject s = new JSONObject();
                s.put("title", "新对话");
                s.put("role", roleIndex);
                s.put("messages", new JSONArray());
                JSONArray ns = new JSONArray();
                ns.put(s);
                for (int i = 0; i < sessions.length(); i++) ns.put(sessions.get(i));
                sessions = ns;
                currentSession = 0;
                saveSessions();
            }
            return sessions.getJSONObject(currentSession);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    boolean hasKey() { return !SecureStore.getApiKey(this).isEmpty(); }
    String apiBase() { return prefs.getString("api_base", "https://api.deepseek.com/v1"); }
    String apiModel() { return prefs.getString("api_model", "deepseek-chat"); }

    /** v4.1 API 参数：温度 / 最大长度 / 超时（我的 → 模型与 API 可调）。 */
    AiClient.Options apiOptions() {
        return new AiClient.Options(
                prefs.getFloat("api_temperature", 0.7f),
                prefs.getInt("api_max_tokens", 0),
                prefs.getInt("api_timeout_sec", 90));
    }

    /** 用量粗估累计（本地计数，不上传）：请求数 / 输入 / 输出 token 估算。 */
    void recordUsage(String system, List<AiClient.Msg> history, String reply) {
        try {
            java.util.List<String> contents = new ArrayList<>();
            if (history != null) for (AiClient.Msg m : history) contents.add(m.content);
            int prompt = ApiCore.estimatePromptTokens(system, contents);
            int out = ApiCore.estimateTokens(reply);
            prefs.edit()
                    .putInt("usage_requests", prefs.getInt("usage_requests", 0) + 1)
                    .putLong("usage_prompt_tokens",
                            prefs.getLong("usage_prompt_tokens", 0) + prompt)
                    .putLong("usage_reply_tokens",
                            prefs.getLong("usage_reply_tokens", 0) + out)
                    .apply();
        } catch (Exception ignored) { }
    }

    /** 展示前审核（全路径）：命中红线只展示统一拒答一句。 */
    String safeDisplay(String text) {
        if (text == null || text.isEmpty()) return text == null ? "" : text;
        Moderation.Hit hit = checkModeration(text);
        if (hit != null) { logModeration("展示", hit); return Texts.REFUSAL; }
        return text;
    }

    // ------------------------------------------------------------ 语言/地区/青少年
    /** 界面语言：默认中文，设置中可切换 English。 */
    boolean en() { return "en".equals(prefs.getString("lang", "zh")); }

    String tr(String zh, String enText) { return en() ? enText : zh; }

    /** AI 回复语言（8 种），与界面中英切换相互独立。 */
    String replyLang() { return prefs.getString("reply_lang", en() ? "en" : "zh"); }

    // ------------------------------------------------------------ 长期记忆（全本地）
    boolean memoryOn() { return prefs.getBoolean("memory_on", true); }
    boolean memoryAuto() { return prefs.getBoolean("memory_auto", true); }
    boolean memoryInject() { return prefs.getBoolean("memory_inject", true); }
    int memoryInjectCount() { return prefs.getInt("memory_inject_count", 10); }

    java.util.List<MemoryCore.Entry> loadMemory() {
        java.util.List<MemoryCore.Entry> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("memory_entries", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) list.add(new MemoryCore.Entry(o.optLong("id"),
                        o.optString("cat", "其他"), o.optString("text"), o.optLong("ts")));
            }
        } catch (Exception ignored) { }
        return list;
    }

    void saveMemory(java.util.List<MemoryCore.Entry> list) {
        try {
            JSONArray arr = new JSONArray();
            for (MemoryCore.Entry e : list) {
                arr.put(new JSONObject().put("id", e.id).put("cat", e.category)
                        .put("text", e.text).put("ts", e.createdAt));
            }
            prefs.edit().putString("memory_entries", arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** 对话自动摘要：本地规则提取关键句存入记忆（无模型可用，不联网）。 */
    void autoRemember(String userText) {
        if (!memoryOn() || !memoryAuto()) return;
        if (checkModeration(userText) != null) return;
        java.util.List<String[]> facts = MemoryCore.extractFromMessage(userText);
        if (facts.isEmpty()) return;
        java.util.List<MemoryCore.Entry> list = loadMemory();
        boolean changed = false;
        for (String[] f : facts) {
            if (MemoryCore.add(list, f[0], f[1], System.currentTimeMillis()) != null) changed = true;
        }
        if (changed) saveMemory(list);
    }

    /**
     * 单版本、全球一致严格审核基线：违法有害 + 敏感历史合规拦截，
     * 审核不可关闭，客观中立。不做地区差异化放宽。
     */

    /** 青少年模式：默认关闭，监护人可在设置中开启（关闭需算术验证）。 */
    boolean youthMode() { return prefs.getBoolean("youth_mode", false); }

    int youthDailyLimitMin() { return prefs.getInt("youth_daily_limit_min", 40); }

    String todayKey() {
        return new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
                .format(new java.util.Date());
    }

    /** 青少年模式今日已用对话秒数（跨日自动清零）。 */
    int youthUsedSecondsToday() {
        if (!todayKey().equals(prefs.getString("youth_usage_date", ""))) return 0;
        return prefs.getInt("youth_usage_seconds", 0);
    }

    /** 把自上次计时起的对话时长累加到今日用量（本地计时，真实生效）。 */
    void accumulateYouthUsage() {
        if (!youthMode() || youthTickStart <= 0) return;
        long now = System.currentTimeMillis();
        int add = (int) Math.max(0, (now - youthTickStart) / 1000);
        youthTickStart = now;
        if (add <= 0) return;
        prefs.edit().putString("youth_usage_date", todayKey())
                .putInt("youth_usage_seconds", youthUsedSecondsToday() + add).apply();
    }

    boolean youthLimitReached() {
        return youthMode() && youthUsedSecondsToday() >= youthDailyLimitMin() * 60;
    }

    void showYouthLimitDialog() {
        new AlertDialog.Builder(this)
                .setTitle(tr("青少年模式", "Youth Mode"))
                .setMessage(tr("今日对话时长已达上限（" + youthDailyLimitMin()
                                + " 分钟），请休息一下，保护眼睛，明天再来聊吧。",
                        "Today's chat time limit (" + youthDailyLimitMin()
                                + " minutes) has been reached. Please take a rest and come back tomorrow."))
                .setPositiveButton(tr("知道了", "OK"), null)
                .show();
    }

    /** 青少年模式 22:00-06:00 夜间使用提醒（每小时最多弹一次）。 */
    void maybeShowYouthNightReminder() {
        if (!youthMode()) return;
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (hour < 22 && hour >= 6) return;
        String key = todayKey() + "-" + hour;
        if (key.equals(youthNightRemindedKey)) return;
        youthNightRemindedKey = key;
        new AlertDialog.Builder(this)
                .setTitle(tr("青少年模式 · 夜间提醒", "Youth Mode · Night Reminder"))
                .setMessage(tr("现在是夜间时段（22:00-06:00），请注意休息，早点睡觉，明天再继续吧。",
                        "It is night time (22:00-06:00). Please rest and sleep early; continue tomorrow."))
                .setPositiveButton(tr("知道了", "OK"), null)
                .show();
    }

    /** 关闭青少年模式需算术验证，防误关。 */
    void confirmDisableYouthMode() {
        int a = 11 + random.nextInt(40);
        int b = 6 + random.nextInt(30);
        EditText in = input(tr("请输入答案", "Enter the answer"), false);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this)
                .setTitle(tr("关闭青少年模式", "Turn Off Youth Mode"))
                .setMessage(tr("为防止误关，请计算：" + a + " + " + b + " = ?",
                        "To prevent accidental turn-off, please calculate: " + a + " + " + b + " = ?"))
                .setView(in)
                .setPositiveButton(tr("确认关闭", "Turn Off"), (d, w) -> {
                    int ans;
                    try { ans = Integer.parseInt(in.getText().toString().trim()); }
                    catch (Exception e) { ans = -1; }
                    if (ans == a + b) {
                        accumulateYouthUsage();
                        youthTickStart = 0;
                        prefs.edit().putBoolean("youth_mode", false).apply();
                        toast(tr("青少年模式已关闭", "Youth Mode is off"));
                        showTab(4);
                    } else {
                        toast(tr("答案不对，青少年模式保持开启", "Wrong answer; Youth Mode stays on"));
                    }
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    /** 举报一条 AI 回复：选类别 -> 填说明 -> 可选附片段，本地记录。 */
    void showReportDialog(String replyText) {
        String[] cats = en()
                ? new String[]{"Illegal content", "Sexual content", "Violence / terrorism",
                        "Gambling / drugs", "Fraud", "Minor protection", "Sensitive history", "Other"}
                : new String[]{"违法犯罪", "色情低俗", "暴力恐怖", "赌博毒品",
                        "诈骗", "未成年人保护", "敏感历史", "其他"};
        new AlertDialog.Builder(this)
                .setTitle(tr("举报这条回复", "Report This Reply"))
                .setItems(cats, (d, which) -> {
                    EditText desc = input(tr("说明（可选）", "Description (optional)"), true);
                    new AlertDialog.Builder(this)
                            .setTitle(tr("举报 · ", "Report · ") + cats[which])
                            .setMessage(tr("举报记录保存在本机（时间、类别、说明）。是否附带被举报片段由你决定。",
                                    "The report is stored on this device (time, category, description). Including the excerpt is up to you."))
                            .setView(desc)
                            .setPositiveButton(tr("提交举报", "Submit Report"),
                                    (d2, w2) -> saveReport(cats[which],
                                            desc.getText().toString().trim(), ""))
                            .setNeutralButton(tr("提交并附片段", "Submit With Excerpt"),
                                    (d2, w2) -> saveReport(cats[which],
                                            desc.getText().toString().trim(),
                                            replyText == null ? "" : replyText.substring(
                                                    0, Math.min(500, replyText.length()))))
                            .setNegativeButton(tr("取消", "Cancel"), null)
                            .show();
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    void saveReport(String category, String description, String snippet) {
        try {
            JSONArray reports = new JSONArray(prefs.getString("mod_reports", "[]"));
            String time = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                    .format(new java.util.Date());
            JSONObject e = new JSONObject().put("t", time).put("c", category)
                    .put("desc", description);
            if (snippet != null && !snippet.isEmpty()) e.put("snippet", snippet);
            reports.put(e);
            while (reports.length() > 100) reports.remove(0);
            prefs.edit().putString("mod_reports", reports.toString()).apply();
            toast(tr("已收到举报，我们将尽快处理，感谢反馈",
                    "Report received. We will handle it as soon as possible. Thank you."));
        } catch (Exception e) {
            toast(tr("举报提交失败", "Failed to submit report"));
        }
    }

    String reportLogText() {
        try {
            JSONArray reports = new JSONArray(prefs.getString("mod_reports", "[]"));
            if (reports.length() == 0) return tr(
                    "暂无举报记录。\n\n在对话中点 AI 回复下方的「举报」即可提交。",
                    "No reports yet.\n\nTap Report under an AI reply in chat to submit one.");
            StringBuilder sb = new StringBuilder();
            sb.append(tr("共 " + reports.length() + " 条举报记录（最新在前）：\n\n",
                    reports.length() + " reports (newest first):\n\n"));
            for (int i = reports.length() - 1; i >= 0; i--) {
                JSONObject e = reports.optJSONObject(i);
                if (e == null) continue;
                sb.append(e.optString("t")).append("  ").append(e.optString("c"));
                if (!e.optString("desc").isEmpty()) sb.append("：").append(e.optString("desc"));
                sb.append("\n");
            }
            return sb.toString();
        } catch (Exception e) {
            return tr("举报记录读取失败。", "Failed to read reports.");
        }
    }

    // ------------------------------------------------------------ 内容审核
    /** 审核不可关闭：全球一致严格审核基线，忽略旧关闭值。 */
    boolean moderationEnabled() { return true; }

    /**
     * 生效的审核级别：v4.1.1 锁定严格，任何设置下不可调弱
     * （旧标准档偏好忽略；青少年模式同样严格）。
     */
    int moderationLevel() {
        return Moderation.LEVEL_STRICT;
    }

    /** 全球一致基线：内置敏感合规 + 导入敏感历史词库拦截。 */
    boolean publicOperationMode() { return true; }

    /** 审核一段文本；审核关闭或未命中返回 null。 */
    Moderation.Hit checkModeration(String text) {
        if (!moderationEnabled()) return null;
        return Moderation.check(text, moderationLevel(),
                Moderation.parseCustomEntries(prefs.getString("mod_custom_words", "[]")),
                publicOperationMode());
    }

    /** 统一拒答话术（v2.1.0）：所有审核拦截只回这一句，逐字一致。 */
    String moderationMessage(Moderation.Hit hit) {
        return Texts.REFUSAL;
    }

    /** 拦截提示只显示统一拒答一句；申诉入口在消息菜单里，不在文案中。 */
    void showModerationDialog(String direction, Moderation.Hit hit) {
        toast(Texts.REFUSAL);
    }

    /** 保存一条误拦反馈（只记时间/方向/类别/命中词，不存原文），上限 100 条。 */
    void saveModerationFeedback(String direction, Moderation.Hit hit) {
        try {
            JSONArray fb = new JSONArray(prefs.getString("mod_feedback", "[]"));
            String time = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                    .format(new java.util.Date());
            fb.put(new JSONObject().put("t", time).put("d", direction)
                    .put("c", hit.category).put("w", hit.word));
            while (fb.length() > 100) fb.remove(0);
            prefs.edit().putString("mod_feedback", fb.toString()).apply();
        } catch (Exception ignored) { }
    }

    String moderationFeedbackText() {
        try {
            JSONArray fb = new JSONArray(prefs.getString("mod_feedback", "[]"));
            if (fb.length() == 0) return tr("暂无申诉反馈。\n\n被拦截时，长按该条消息或点其「···」选择「申诉」，申诉会记录在这里（仅记录时间、方向、类别与命中词，不保存原文），最多保留最近 100 条。", "No appeals yet.\n\nWhen blocked, long-press that message or tap its ··· and choose Appeal; it will be recorded here (time, direction, category, matched term only), up to 100 entries.");
            StringBuilder sb = new StringBuilder();
            sb.append(tr("共 " + fb.length() + " 条申诉反馈（最新在前）：\n\n", fb.length() + " appeals (newest first):\n\n"));
            for (int i = fb.length() - 1; i >= 0; i--) {
                JSONObject e = fb.optJSONObject(i);
                if (e == null) continue;
                sb.append(e.optString("t")).append("  ")
                        .append(e.optString("d")).append("  ")
                        .append(e.optString("c")).append("（")
                        .append(e.optString("w")).append("）\n");
            }
            return sb.toString();
        } catch (Exception e) {
            return tr("申诉反馈读取失败。", "Failed to read appeals.");
        }
    }

    /** 把最近一次拦截记录反馈为误拦（供输出拦截后在设置里反馈）。 */
    void feedbackLatestModeration() {
        try {
            JSONArray log = new JSONArray(prefs.getString("mod_log", "[]"));
            if (log.length() == 0) { toast("暂无拦截记录可反馈"); return; }
            JSONObject e = log.optJSONObject(log.length() - 1);
            if (e == null) { toast("暂无拦截记录可反馈"); return; }
            saveModerationFeedback(e.optString("d", "输入"),
                    new Moderation.Hit(e.optString("c"), e.optString("w")));
            toast(tr("已收到申诉，我们将复核并据此调整词库", "Appeal received. We will review it."));
        } catch (Exception e) {
            toast(tr("申诉失败", "Appeal failed"));
        }
    }

    /** 记录一次拦截（只记时间/方向/类别/命中词，不保存原文），最多保留 100 条。 */
    void logModeration(String direction, Moderation.Hit hit) {
        try {
            JSONArray log = new JSONArray(prefs.getString("mod_log", "[]"));
            String time = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                    .format(new java.util.Date());
            log.put(new JSONObject().put("t", time).put("d", direction)
                    .put("c", hit.category).put("w", hit.word)
                    .put("tier", hit.tier));
            while (log.length() > 100) log.remove(0);
            prefs.edit().putString("mod_log", log.toString()).apply();
        } catch (Exception ignored) { }
    }

    String moderationLogText() {
        try {
            JSONArray log = new JSONArray(prefs.getString("mod_log", "[]"));
            if (log.length() == 0) return "暂无拦截记录。\n\n开启内容审核后，被拦截的输入与 AI 回复会记录在这里（仅记录时间、方向与类别，不保存原文），最多保留最近 100 条。";
            StringBuilder sb = new StringBuilder();
            sb.append("共 ").append(log.length()).append(" 条拦截记录（最新在前）：\n\n");
            for (int i = log.length() - 1; i >= 0; i--) {
                JSONObject e = log.optJSONObject(i);
                if (e == null) continue;
                sb.append(e.optString("t")).append("  ")
                        .append(e.optString("d")).append("  ")
                        .append(e.optString("c")).append("（")
                        .append(e.optString("w")).append("）\n");
            }
            return sb.toString();
        } catch (Exception e) {
            return "拦截日志读取失败。";
        }
    }

    void pickModerationWordsFile() {
        try {
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.setType("*/*");
            it.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(it, 45);
        } catch (Exception e) { toast("无法打开文件选择器"); }
    }

    /** 导入外部词库：txt 每行一词，或 JSON 字符串数组；存入 prefs 并提示词数。 */
    void importModerationWords(android.net.Uri uri) {
        io.execute(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                try (java.io.BufferedReader br = new java.io.BufferedReader(
                        new java.io.InputStreamReader(getContentResolver().openInputStream(uri),
                                java.nio.charset.StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null && sb.length() < 1000000) {
                        sb.append(line).append("\n");
                    }
                }
                String content = sb.toString().trim();
                // 条目格式：纯词（自定义词库，永远拦截）、
                // 「敏感历史:词」前缀、JSON 对象 {"word":"词","category":"敏感历史"}
                java.util.LinkedHashMap<String, Moderation.CustomWord> words =
                        new java.util.LinkedHashMap<>();
                if (content.startsWith("[")) {
                    JSONArray arr = new JSONArray(content);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.optJSONObject(i);
                        Moderation.CustomWord cw;
                        if (obj != null) {
                            String w = obj.optString("word", "").trim();
                            cw = w.isEmpty() ? null : new Moderation.CustomWord(
                                    w, obj.optString("category", ""));
                        } else {
                            cw = Moderation.parseCustomLine(arr.optString(i, ""));
                        }
                        if (cw != null && cw.word.length() <= 64) {
                            words.put(cw.category + '\0' + cw.word, cw);
                        }
                    }
                } else {
                    for (String line : content.split("\n")) {
                        String w = line.trim();
                        if (w.isEmpty() || w.startsWith("#")) continue;
                        Moderation.CustomWord cw = Moderation.parseCustomLine(w);
                        if (cw != null && cw.word.length() <= 64) {
                            words.put(cw.category + '\0' + cw.word, cw);
                        }
                    }
                }
                if (words.isEmpty()) {
                    runOnUiThread(() -> toast("未读到词条：请用 txt（每行一词）或 JSON 数组"));
                    return;
                }
                JSONArray out = new JSONArray();
                for (Moderation.CustomWord cw : words.values()) {
                    if (out.length() >= 10000) break;
                    if (Moderation.CATEGORY_CUSTOM.equals(cw.category)) {
                        out.put(cw.word);
                    } else {
                        out.put(new JSONObject().put("word", cw.word)
                                .put("category", cw.category));
                    }
                }
                prefs.edit().putString("mod_custom_words", out.toString()).apply();
                int count = out.length();
                runOnUiThread(() -> {
                    toast("已导入自定义词库 " + count + " 个词");
                    showTab(4);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("导入失败：文件格式不对"));
            }
        });
    }

    String replyStyle() { return prefs.getString("reply_style", ""); }
    String customInstruction() { return prefs.getString("custom_instruction", ""); }

    /** System prompt composition shared by streaming and non-streaming. */
    String effectiveSystem(String system) {
        String effectiveSystem = system == null ? "" : system;
        boolean isParser = effectiveSystem.contains("手机指令解析器");
        boolean isTranslate = effectiveSystem.contains("TRANSLATE_TASK");
        if (!isParser && !isTranslate && !effectiveSystem.contains(Texts.OBJECTIVITY_PROMPT)) {
            effectiveSystem = effectiveSystem + Texts.OBJECTIVITY_PROMPT
                    + "执行全球一致的严格审核基线；正常知识问题客观回答、不拒答；"
                    + "一旦需要合规拦截，只回复「" + Texts.REFUSAL + "」这一句，"
                    + "不解释类别、不说教、不添加任何其他文字。";
        }
        if (!isParser && !isTranslate) {
            effectiveSystem = effectiveSystem + Catalog.replyLanguageInstruction(replyLang())
                    + AgentCore.personalizePrompt(replyStyle(), customInstruction())
                    + MemoryCore.injectionText(loadMemory(), memoryOn(), memoryInject(),
                            memoryInjectCount());
        }
        return effectiveSystem;
    }

    /** Input moderation for the last user message; true = blocked. */
    boolean inputBlocked(List<AiClient.Msg> history) {
        if (history != null) {
            for (int i = history.size() - 1; i >= 0; i--) {
                AiClient.Msg m = history.get(i);
                if (m != null && "user".equals(m.role)) {
                    Moderation.Hit hit = checkModeration(m.content);
                    if (hit != null) { logModeration("输入", hit); return true; }
                    break;
                }
            }
        }
        return false;
    }

    /**
     * Streaming ask (v3.0): real SSE deltas via AiClient.chatStream.
     * onDelta runs on the UI thread; onDone receives the full text AFTER
     * output moderation (hit -> unified refusal, replacing streamed text);
     * onFail receives an error or the refusal for blocked input.
     */
    void askAiStream(String system, List<AiClient.Msg> history,
                     java.util.function.Consumer<String> onDelta,
                     java.util.function.Consumer<String> onDone,
                     java.util.function.Consumer<String> onFail) {
        if (inputBlocked(history)) { onFail.accept(Texts.REFUSAL); return; }
        final String systemToSend = effectiveSystem(system);
        String key = SecureStore.getApiKey(this);
        io.execute(() -> {
            try {
                String reply = AiClient.chatStream(apiBase(), key, apiModel(),
                        systemToSend, history,
                        delta -> runOnUiThread(() -> onDelta.accept(delta)),
                        () -> cancelGen, apiOptions());
                recordUsage(systemToSend, history, reply);
                Moderation.Hit hit = checkModeration(reply);
                String safe = reply;
                if (hit != null) { logModeration("输出", hit); safe = Texts.REFUSAL; }
                String fin = safe;
                runOnUiThread(() -> onDone.accept(fin));
            } catch (Exception e) {
                runOnUiThread(() -> onFail.accept(
                        e.getMessage() == null ? "请求失败" : e.getMessage()));
            }
        });
    }

    void askAi(String system, List<AiClient.Msg> history, java.util.function.Consumer<String> ok,
               java.util.function.Consumer<String> fail) {
        if (inputBlocked(history)) { fail.accept(Texts.REFUSAL); return; }
        final String systemToSend = effectiveSystem(system);
        String key = SecureStore.getApiKey(this);
        io.execute(() -> {
            try {
                String reply = AiClient.chat(apiBase(), key, apiModel(), systemToSend, history,
                        apiOptions());
                recordUsage(systemToSend, history, reply);
                Moderation.Hit hit = checkModeration(reply);
                String safeReply = reply;
                if (hit != null) {
                    logModeration("输出", hit);
                    safeReply = Texts.REFUSAL;
                }
                String finalReply = safeReply;
                runOnUiThread(() -> ok.accept(finalReply));
            } catch (Exception e) {
                runOnUiThread(() -> fail.accept(e.getMessage() == null ? "请求失败" : e.getMessage()));
            }
        });
    }

    // ------------------------------------------------------------ v3 streaming engine
    /**
     * Begin a streamed assistant reply in the current session.
     * replaceIndex >= 0 replaces that message in place (regenerate /
     * continue); -1 appends a new message when finished. The live bubble
     * is rendered by pageChat while streamActive; final text is written
     * to the session only in finishStream (after output moderation).
     */
    void beginStream(int replaceIndex, String model, String initialText) {
        streamActive = true;
        generating = true;
        cancelGen = false;
        streamSession = currentSession;
        streamReplace = replaceIndex;
        streamModel = model;
        streamChart = "";
        streamBuf.setLength(0);
        streamBlocked = false;
        if (initialText != null) streamBuf.append(initialText);
        if (tab == 1) showTab(1);
    }

    void appendStreamDelta(String delta) {
        if (!streamActive || delta == null || delta.isEmpty()) return;
        streamBuf.append(delta);
        // 流式输出逐增量审核：累计文本命中红线立即只展示统一拒答，
        // 最终落盘时 finishStream 再以全文复核（正常内容不误拦）。
        if (!streamBlocked && checkModeration(streamBuf.toString()) != null) {
            streamBlocked = true;
        }
        if (streamBody != null) {
            streamBody.setText(streamBlocked ? Texts.REFUSAL : streamBuf.toString());
            if (typingView != null) typingView.setText("");
        }
    }

    /** Simulated streaming for the on-device free model / local agent. */
    void simulateStream(String fullText) {
        java.util.List<String> chunks = StreamCore.chunkText(fullText, 6);
        final int[] idx = {0};
        Runnable step = new Runnable() {
            @Override public void run() {
                if (!streamActive) return;
                if (cancelGen) { finishStream(streamBuf.toString(), true); return; }
                if (idx[0] >= chunks.size()) {
                    finishStream(streamBuf.toString(), false);
                    return;
                }
                appendStreamDelta(chunks.get(idx[0]++));
                handler.postDelayed(this, 24);
            }
        };
        handler.postDelayed(step, 180);
    }

    /**
     * Finish streaming: output moderation re-check (hit replaces the whole
     * reply with the unified refusal), persist, refresh. partial=true when
     * the user stopped generation; the message then offers 继续生成.
     */
    void finishStream(String fullText, boolean partial) {
        if (!streamActive) return;
        String text = fullText == null ? "" : fullText.trim();
        Moderation.Hit hit = text.isEmpty() ? null : checkModeration(text);
        JSONObject extra = new JSONObject();
        if (hit != null) {
            logModeration("输出", hit);
            text = Texts.REFUSAL;
            partial = false;
            try {
                extra.put("mc", hit.category).put("mw", hit.word).put("md", "输出");
            } catch (Exception ignored) { }
        }
        if (text.isEmpty()) text = tr("（没有生成内容）", "(No content generated)");
        try {
            if (streamSession >= 0 && streamSession < sessions.length()) {
                JSONArray ms = sessions.getJSONObject(streamSession)
                        .optJSONArray("messages");
                if (ms != null) {
                    JSONObject msg = new JSONObject().put("r", "assistant")
                            .put("c", text).put("m", streamModel);
                    if (partial) msg.put("partial", true);
                    if (!streamChart.isEmpty()) msg.put("chart", streamChart);
                    java.util.Iterator<String> keys = extra.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        msg.put(k, extra.opt(k));
                    }
                    if (streamReplace >= 0 && streamReplace < ms.length()) {
                        ms.put(streamReplace, msg);
                    } else {
                        ms.put(msg);
                    }
                    saveSessions();
                }
            }
        } catch (Exception ignored) { }
        streamActive = false;
        generating = false;
        streamBody = null;
        typingView = null;
        if (partial) toast(tr("已停止生成，可点「继续生成」", "Stopped. Tap Continue to resume."));
        if (tab == 1) showTab(1);
    }

    void failStream(String err) {
        boolean wasActive = streamActive;
        streamActive = false;
        generating = false;
        streamBody = null;
        typingView = null;
        if (Texts.REFUSAL.equals(err)) {
            // Blocked input/output: persist the unified refusal as the reply.
            streamActive = true;
            finishStream(Texts.REFUSAL, false);
            return;
        }
        if (wasActive && streamBuf.length() > 0) {
            streamActive = true;
            finishStream(streamBuf.toString(), true);
        }
        toast(tr("出错了：", "Error: ") + err);
        if (tab == 1) showTab(1);
    }

    void stopGenerating() {
        cancelGen = true;
        // Advanced SSE checks cancelGen between lines and returns partial,
        // which lands in finishStream via onDone. Free-model simulation
        // checks it on the next tick.
        toast(tr("正在停止…", "Stopping…"));
    }

    // ------------------------------------------------------------ chat page
    void pageChat() {
        LinearLayout roleRow = row();
        for (int i = 0; i < Texts.ROLE_NAMES.length; i++) {
            final int idx = i;
            Button c = chip(Texts.ROLE_NAMES[i], i == roleIndex);
            c.setOnClickListener(v -> { roleIndex = idx; showTab(1); });
            roleRow.addView(c);
        }
        content.addView(hscroll(roleRow));

        LinearLayout tools = row();
        Button histBtn = chip(tr("历史（", "History (") + sessions.length() + tr("）", ")"), false);
        histBtn.setOnClickListener(v -> pageHistory());
        tools.addView(histBtn);
        Button voice = chip(tr("🎙 语音", "🎙 Voice"), false);
        voice.setOnClickListener(v -> startVoice());
        tools.addView(voice);
        if (generating) {
            Button stopGen = chip(tr("■ 停止生成", "■ Stop"), true);
            stopGen.setContentDescription(tr("停止生成", "Stop generating"));
            stopGen.setOnClickListener(v -> stopGenerating());
            tools.addView(stopGen);
        }
        Button more = chip("···", false);
        more.setContentDescription(tr("更多操作", "More actions"));
        more.setOnClickListener(v -> showChatMoreMenu());
        tools.addView(more);
        content.addView(tools);
        content.addView(tv(tr("小提示：长按任意一条消息，或点它旁边的「···」，可单独复制 / 删除这一条 / 编辑重发 / 重新生成等。",
                "Tip: long-press any message, or tap its ···, to copy, delete just that message, edit & resend, regenerate, and more."),
                12, MUTED, false));

        content.addView(modelBar());

        // v3.0 智能体模式（本地真实实现，联网搜索为诚实入口）
        LinearLayout agentRow = row();
        String[][] agentModes = en()
                ? new String[][]{{"💬 Chat", ""}, {"🗂 Plan", "plan"},
                        {"📊 Chart", "chart"}, {"🧭 Mind map", "mindmap"},
                        {"🔎 Web search", "search"}}
                : new String[][]{{"💬 对话", ""}, {"🗂 任务规划", "plan"},
                        {"📊 图表", "chart"}, {"🧭 思维导图", "mindmap"},
                        {"🔎 联网搜索", "search"}};
        for (String[] am : agentModes) {
            Button b = chip(am[0], am[1].equals(agentMode));
            b.setContentDescription(am[0]);
            b.setOnClickListener(v -> {
                agentMode = am[1];
                if ("chart".equals(agentMode)) {
                    toast(tr("图表模式：每行「名称: 数值」发送即可生成图表",
                            "Chart mode: send lines like Name: 12"));
                } else if ("search".equals(agentMode)) {
                    toast(tr("联网搜索：打开搜索链接，或用你在设置里填的搜索 API",
                            "Web search opens a search link or uses your search API"));
                }
                showTab(1);
            });
            agentRow.addView(b);
        }
        content.addView(hscroll(agentRow));
        if (!agentMode.isEmpty()) {
            content.addView(tv(agentModeHint(), 12, MUTED, false));
        }

        JSONObject session = curSession();
        JSONArray messages = session.optJSONArray("messages");
        if (messages == null || messages.length() == 0) {
            LinearLayout welcome = card();
            String greetName = userName();
            welcome.addView(tv(tr("你好" + (greetName.isEmpty() ? "" : "，" + greetName)
                            + "，我是 Arden",
                    "Hi" + (greetName.isEmpty() ? "" : ", " + greetName) + ", I'm Arden"),
                    18, TEXT, true));
            welcome.addView(tv(tr("我是 AI 助手，不是真人；说话会尽量自然，像朋友一样陪你聊，"
                            + "也会记得你的称呼。当前角色：" + Texts.ROLE_NAMES[roleIndex]
                            + "；当前模型：" + (useFreeModel() ? "Arden 免费模型 · 本地运行" : "高级模型（自备 Key）")
                            + "。直接在下方输入就能聊，写代码、写作、学习、自动化、手机操控都在工具箱里。",
                    "I'm an AI assistant, not a real person; I'll chat naturally like a friend and remember what to call you. "
                            + "Role: " + Texts.ROLE_NAMES[roleIndex]
                            + ". Model: " + (useFreeModel() ? "Arden Free Model · On-device" : "Advanced (your key)")
                            + ". Type below to chat; coding, writing, study, automation, and phone control live in the Toolbox."),
                    14, MUTED, false));
            content.addView(welcome);
        } else {
            for (int i = 0; i < messages.length(); i++) {
                JSONObject m = messages.optJSONObject(i);
                if (m == null) continue;
                content.addView(bubble(m.optString("r"), m.optString("c"), i, m.optString("m"),
                                m.optString("chart"), m.optBoolean("partial"), m.optString("img")));
            }
        }

        if (streamActive) {
            content.addView(streamBubbleView());
        }

        // v3.0 附件：图片预览 + 多文件待发送列表
        if (!pendingImageName.isEmpty() || !pendingFiles.isEmpty()) {
            LinearLayout attachBox = card();
            if (!pendingImageName.isEmpty()) {
                LinearLayout ir = row();
                if (pendingThumb != null) {
                    ImageView iv = new ImageView(this);
                    iv.setImageBitmap(pendingThumb);
                    iv.setContentDescription(tr("待发送图片预览：", "Image preview: ")
                            + pendingImageName);
                    iv.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    ir.addView(iv);
                }
                TextView it = tv("🖼 " + pendingImageName + "\n"
                        + (useFreeModel() || !hasKey()
                                ? tr("免费模型看不了图片，会如实说明；切高级视觉模型可识别",
                                        "Free model cannot see images; advanced vision models can")
                                : tr("将随消息发送给你的高级模型识别",
                                        "Sent with your message to your advanced model")),
                        12, MUTED, false);
                it.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                ir.addView(it);
                Button delImg = chip(tr("移除", "Remove"), false);
                delImg.setOnClickListener(v -> {
                    pendingImageDataUrl = ""; pendingImageName = ""; pendingThumb = null;
                    showTab(1);
                });
                ir.addView(delImg);
                attachBox.addView(ir);
            }
            for (int fi = 0; fi < pendingFiles.size(); fi++) {
                final int fidx = fi;
                LinearLayout fr = row();
                TextView ft = tv("📄 " + pendingFiles.get(fi)[0], 13, TEXT, false);
                ft.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                fr.addView(ft);
                Button delF = chip(tr("移除", "Remove"), false);
                delF.setOnClickListener(v -> { pendingFiles.remove(fidx); showTab(1); });
                fr.addView(delF);
                attachBox.addView(fr);
            }
            content.addView(attachBox);
        }

        LinearLayout attachRow = row();
        Button pickImg = chip(tr("🖼 图片", "🖼 Image"), false);
        pickImg.setContentDescription(tr("从相册选择图片", "Pick an image"));
        pickImg.setOnClickListener(v -> pickImage());
        attachRow.addView(pickImg);
        Button pickFiles = chip(tr("📎 文件（可多选）", "📎 Files"), false);
        pickFiles.setContentDescription(tr("导入多个文件分析", "Import files to analyze"));
        pickFiles.setOnClickListener(v -> importFile());
        attachRow.addView(pickFiles);
        Button takePhoto = chip(tr("📷 拍照", "📷 Camera"), false);
        takePhoto.setContentDescription(tr("打开相机拍照并上传分析", "Take a photo to analyze"));
        takePhoto.setOnClickListener(v -> takePhoto());
        attachRow.addView(takePhoto);
        Button pickVideo = chip(tr("🎬 视频", "🎬 Video"), false);
        pickVideo.setContentDescription(tr("选择视频，抽帧预览后分析", "Pick a video; a frame is extracted"));
        pickVideo.setOnClickListener(v -> pickVideoForChat());
        attachRow.addView(pickVideo);
        chatDock.addView(hscroll(attachRow));

        chatInput = input(tr("输入你的问题…", "Type your question…"), true);
        if (!pendingPrompt.isEmpty()) {
            chatInput.setText(pendingPrompt);
            pendingPrompt = "";
        }
        chatDock.addView(chatInput);
        Button send = btn(generating
                ? tr("■ 停止生成", "■ Stop") : tr("发送", "Send"), true);
        send.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        send.setContentDescription(generating
                ? tr("停止生成", "Stop generating") : tr("发送消息", "Send message"));
        send.setOnClickListener(v -> { if (generating) stopGenerating(); else sendChat(); });
        chatDock.addView(send);
        if (youthMode()) {
            if (youthTickStart <= 0) youthTickStart = System.currentTimeMillis();
            chatDock.addView(tv(tr("青少年模式：今日已用 " + (youthUsedSecondsToday() / 60)
                            + " / " + youthDailyLimitMin() + " 分钟",
                    "Youth Mode: " + (youthUsedSecondsToday() / 60)
                            + " / " + youthDailyLimitMin() + " minutes used today"), 12, MUTED, false));
            maybeShowYouthNightReminder();
        }
    }

    String agentModeHint() {
        switch (agentMode) {
            case "plan":
                return tr("任务规划模式：输入目标，我拆成可勾选清单（本地生成）。如「准备期末考试：复习数学、背单词、做真题」。",
                        "Plan mode: enter a goal; I split it into a checkable list (on-device).");
            case "chart":
                return tr("图表模式：每行「名称: 数值」（也支持 CSV），生成柱状/折线/饼图（本地绘制）。",
                        "Chart mode: one \"Name: value\" per line; bar/line/pie drawn on-device.");
            case "mindmap":
                return tr("思维导图模式：第一行主题，后面每行一个分支，缩进表示下级（本地生成文本树）。",
                        "Mind map mode: first line is the topic; indent for sub-branches.");
            case "search":
                return tr("联网搜索：我本身不能直接上网浏览。发送后打开搜索链接；若在「我的 → 个性化与搜索」填了自备搜索 API，则调用它并展示结果摘要。",
                        "Web search: I cannot browse directly. Sending opens a search link, or calls your own search API if configured.");
            default:
                return "";
        }
    }

    /** Live streaming bubble with typing indicator + skeleton lines. */
    View streamBubbleView() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.START);
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = round(CARD, 24);
        float r = dp(24), small = dp(8);
        bg.setCornerRadii(new float[]{small, small, r, r, r, r, r, r});
        b.setBackground(bg);
        b.setElevation(dp(2));
        b.setPadding(dp(14), dp(9), dp(14), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), dp(40), dp(5));
        b.setLayoutParams(lp);
        b.addView(tv(tr("Arden · AI生成 · 生成中…", "Arden · AI-generated · Generating…"),
                11, BLUE, true));
        streamBody = tv(streamBuf.toString(), 15, TEXT, false);
        streamBody.setTextIsSelectable(true);
        b.addView(streamBody);
        typingView = tv(streamBuf.length() == 0 ? "● ○ ○" : "", 14, MUTED, false);
        typingView.setContentDescription(tr("正在生成", "Generating"));
        b.addView(typingView);
        if (streamBuf.length() == 0) {
            // skeleton placeholder bars while waiting for first token
            for (int i = 0; i < 2; i++) {
                View bar = new View(this);
                bar.setBackground(round(CARD2, 6));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        i == 0 ? ViewGroup.LayoutParams.MATCH_PARENT : dp(160), dp(12));
                blp.setMargins(0, dp(6), 0, 0);
                bar.setLayoutParams(blp);
                b.addView(bar);
            }
            startTypingAnimation();
        }
        Button stop = chip(tr("■ 停止生成", "■ Stop"), false);
        stop.setContentDescription(tr("停止生成", "Stop generating"));
        stop.setOnClickListener(v -> stopGenerating());
        b.addView(stop);
        wrap.addView(b);
        return wrap;
    }

    void startTypingAnimation() {
        final String[] frames = {"● ○ ○", "○ ● ○", "○ ○ ●"};
        final int[] idx = {0};
        Runnable tick = new Runnable() {
            @Override public void run() {
                if (!streamActive || typingView == null
                        || streamBuf.length() > 0) return;
                typingView.setText(frames[idx[0]++ % frames.length]);
                handler.postDelayed(this, 320);
            }
        };
        handler.postDelayed(tick, 320);
    }

    void pickImage() {
        try {
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.setType("image/*");
            it.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(it, 46);
        } catch (Exception e) { toast(tr("无法打开相册", "Cannot open gallery")); }
    }

    /** 对话页「···」：会话级操作与快捷指令收纳于此，界面保持简洁。 */
    void showChatMoreMenu() {
        String[] items = en()
                ? new String[]{"Regenerate last reply", "Rename this chat", "Export this chat (history package)",
                        "Import file", "Quick: Summarize", "Quick: Expand",
                        "Quick: Translate to English", "Quick: More polite", "Quick: More concise",
                        "Delete this chat"}
                : new String[]{"重新生成上一条回复", "重命名本会话", "导出本会话（历史包）",
                        "导入文件", "快捷：总结", "快捷：扩写",
                        "快捷：翻译成英文", "快捷：改得更礼貌", "快捷：改得更简洁",
                        "删除本会话"};
        String[] cmds = {"总结", "扩写", "翻译成英文", "改得更礼貌", "改得更简洁"};
        new AlertDialog.Builder(this)
                .setTitle(tr("本会话操作", "Chat actions"))
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: regenerate(); break;
                        case 1: renameSessionAt(currentSession); break;
                        case 2: exportHistoryPackage(currentSession); break;
                        case 3: importFile(); break;
                        case 9: confirmDeleteSession(currentSession); break;
                        default: quickCommand(cmds[which - 4]); break;
                    }
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    View bubble(String role, String text, int index, String model,
                String chart, boolean partial, String imgName) {
        text = safeDisplay(text);
        boolean user = "user".equals(role);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(user ? Gravity.END : Gravity.START);
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        if (user) {
            GradientDrawable bg = gradient();
            float r = dp(24), small = dp(8);
            bg.setCornerRadii(new float[]{r, r, r, r, small, small, r, r});
            b.setBackground(bg);
        } else {
            GradientDrawable bg = round(CARD, 24);
            float r = dp(24), small = dp(8);
            bg.setCornerRadii(new float[]{small, small, r, r, r, r, r, r});
            b.setBackground(bg);
        }
        b.setElevation(dp(1));
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(user ? dp(40) : 0, dp(4), user ? 0 : dp(40), dp(4));
        b.setLayoutParams(lp);
        LinearLayout head = row();
        head.addView(tv(user ? tr("我", "Me")
                        : tr("Arden · AI生成" + ("free".equals(model) ? " · 免费模型·本地运行" : ""),
                                "Arden · AI-generated" + ("free".equals(model) ? " · Free model·On-device" : "")),
                11, user ? Color.WHITE : BLUE, true));
        Button dots = chip("···", false);
        dots.setBackground(round(Color.TRANSPARENT, 14));
        dots.setTextColor(user ? Color.WHITE : MUTED);
        dots.setTextSize(14);
        dots.setContentDescription(tr("这条消息的操作", "Actions for this message"));
        dots.setOnClickListener(v -> showMessageMenu(index));
        head.addView(dots);
        b.addView(head);
        if (user) {
            if (imgName != null && !imgName.isEmpty()) {
                b.addView(tv("🖼 " + imgName, 12, Color.WHITE, true));
            }
            TextView body = tv(text, 15, Color.WHITE, false);
            body.setTextIsSelectable(true);
            b.addView(body);
        } else {
            b.addView(markdownView(text, index));
            if (chart != null && !chart.isEmpty()) {
                java.util.List<AgentCore.ChartPoint> pts = AgentCore.parseChartData(chart);
                if (!pts.isEmpty()) {
                    ChartView cv = new ChartView(pts, "bar");
                    cv.setContentDescription(tr("图表：", "Chart: ")
                            + AgentCore.chartSummary(pts));
                    b.addView(cv);
                    LinearLayout chartRow = row();
                    for (String[] ct : new String[][]{{"柱状", "bar"}, {"折线", "line"}, {"饼图", "pie"}}) {
                        Button cb = chip(ct[0], "bar".equals(ct[1]));
                        cb.setOnClickListener(v -> cv.setType(ct[1]));
                        chartRow.addView(cb);
                    }
                    b.addView(hscroll(chartRow));
                }
            }
            if (partial) {
                Button cont = chip(tr("▶ 继续生成", "▶ Continue"), true);
                cont.setContentDescription(tr("继续生成这条回复", "Continue this reply"));
                cont.setOnClickListener(v -> continueGeneration(index));
                b.addView(cont);
            }
        }
        // 长按整条气泡 = 打开这条消息的单独操作菜单
        b.setOnLongClickListener(v -> { showMessageMenu(index); return true; });
        wrap.addView(b);
        return wrap;
    }

    /**
     * 每条消息单独操作：按下标只动这一条。
     * 用户消息：复制 / 编辑重发 / 删除这一条 / 收藏 / 朗读 / 分享。
     * AI 消息：复制 / 重新生成这一条 / 删除这一条 / 收藏 / 朗读 / 分享 / 举报（含复制代码）。
     */
    void showMessageMenu(int index) {
        JSONObject session = curSession();
        JSONArray messages = session.optJSONArray("messages");
        if (messages == null || index < 0 || index >= messages.length()) return;
        JSONObject m = messages.optJSONObject(index);
        if (m == null) return;
        boolean user = "user".equals(m.optString("r"));
        String text = m.optString("c");
        java.util.List<String> labels = new ArrayList<>();
        java.util.List<Runnable> actions = new ArrayList<>();
        labels.add(tr("复制", "Copy"));
        actions.add(() -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("ardenai", text));
            toast(tr("已复制", "Copied"));
        });
        if (user) {
            labels.add(tr("编辑重发", "Edit & resend"));
            actions.add(() -> editAndResend(index));
        } else {
            labels.add(tr("重新生成这一条", "Regenerate this reply"));
            actions.add(() -> regenerateAt(index));
            if (text.contains("```")) {
                labels.add(tr("复制代码", "Copy code"));
                actions.add(() -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("code", extractCode(text)));
                    toast(tr("代码已复制", "Code copied"));
                });
            }
        }
        labels.add(tr("删除这一条", "Delete this message"));
        actions.add(() -> deleteMessageAt(index));
        labels.add(tr("♥ 收藏", "♥ Save"));
        actions.add(() -> {
            if (checkModeration(text) != null) { toast(Texts.REFUSAL); return; }
            String old = prefs.getString("fav_replies", "");
            prefs.edit().putString("fav_replies", old + "\n---\n" + text).apply();
            toast(tr("已收藏到「我的」", "Saved under Me"));
        });
        labels.add(tr("朗读", "Read aloud"));
        actions.add(() -> speakText(text));
        labels.add(tr("分享", "Share"));
        actions.add(() -> {
            Intent it = new Intent(Intent.ACTION_SEND);
            it.setType("text/plain");
            it.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(it, tr("分享", "Share")));
        });
        if (!user) {
            labels.add(tr("举报", "Report"));
            actions.add(() -> showReportDialog(text));
            labels.add(tr("申诉", "Appeal"));
            actions.add(() -> {
                String mc = m.optString("mc");
                if (!mc.isEmpty()) {
                    saveModerationFeedback(m.optString("md", "输入"),
                            new Moderation.Hit(mc, m.optString("mw")));
                    toast(tr("已收到申诉，我们将复核并据此调整词库",
                            "Appeal received. We will review it and adjust the word list."));
                } else {
                    feedbackLatestModeration();
                }
            });
        }
        new AlertDialog.Builder(this)
                .setTitle(user ? tr("我的这条消息", "My message") : tr("Arden 的这条回复 · AI生成", "Arden reply · AI-generated"))
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    /** 只删除下标为 index 的一条消息并保存，其余消息不动。 */
    void deleteMessageAt(int index) {
        try {
            JSONArray messages = curSession().optJSONArray("messages");
            if (messages == null || index < 0 || index >= messages.length()) return;
            messages.remove(index);
            saveSessions();
            toast(tr("已删除这一条", "Message deleted"));
            showTab(1);
        } catch (Exception e) { toast(tr("删除失败", "Delete failed")); }
    }

    /** 编辑某条用户消息：改完后截断其后内容并重新发送（该步可单独执行）。 */
    void editAndResend(int index) {
        JSONArray messages = curSession().optJSONArray("messages");
        if (messages == null || index < 0 || index >= messages.length()) return;
        JSONObject m = messages.optJSONObject(index);
        if (m == null) return;
        EditText in = input(tr("编辑这条消息", "Edit this message"), true);
        in.setText(m.optString("c"));
        new AlertDialog.Builder(this)
                .setTitle(tr("编辑重发", "Edit & resend"))
                .setMessage(tr("保存后将删除这条之后的消息，并用新内容重新提问。",
                        "Saving removes messages after this one and asks again with the new text."))
                .setView(in)
                .setPositiveButton(tr("重发", "Resend"), (d, w) -> {
                    String text = in.getText().toString().trim();
                    if (text.isEmpty()) { toast(tr("先输入内容", "Type something first")); return; }
                    Moderation.Hit hit = checkModeration(text);
                    if (hit != null) {
                        logModeration("输入", hit);
                        try {
                            JSONArray ms0 = curSession().optJSONArray("messages");
                            if (ms0 != null) {
                                ms0.put(new JSONObject().put("r", "assistant")
                                        .put("c", Texts.REFUSAL)
                                        .put("m", useFreeModel() ? "free" : "advanced")
                                        .put("mc", hit.category).put("mw", hit.word)
                                        .put("md", "输入"));
                                saveSessions();
                            }
                        } catch (Exception ignored) { }
                        showTab(1);
                        return;
                    }
                    try {
                        JSONArray ms = curSession().optJSONArray("messages");
                        while (ms.length() > index) ms.remove(ms.length() - 1);
                        saveSessions();
                    } catch (Exception ignored) { }
                    pendingPrompt = text;
                    showTab(1);
                    handler.post(() -> sendChat());
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    /** 只重新生成下标为 index 的 AI 回复：用它之前（含对应提问）的上下文请求，原地替换这一条。 */
    void regenerateAt(int index) {
try {
JSONArray messages = curSession().optJSONArray("messages");
if (messages == null || index < 0 || index >= messages.length()) return;
String lastUser = "";
JSONArray prior = new JSONArray();
for (int i = 0; i < index; i++) {
JSONObject mm = messages.optJSONObject(i);
if (mm == null) continue;
if ("user".equals(mm.optString("r"))) lastUser = mm.optString("c");
prior.put(mm);
}
if (lastUser.isEmpty()) { toast(tr("这条回复前没有提问，无法重新生成", "No question before this reply")); return;}
if (useFreeModel() ||!hasKey()) {
JSONArray beforeQuestion = new JSONArray();
for (int i = 0; i < prior.length() - 1; i++) beforeQuestion.put(prior.opt(i));
String reply = freeReplyFor(lastUser, beforeQuestion);
beginStream(index, "free", "");
simulateStream(reply);
return;
}
List<AiClient.Msg> history = new ArrayList<>();
for (int i = 0; i < prior.length(); i++) {
JSONObject mm = prior.optJSONObject(i);
if (mm!= null) history.add(new AiClient.Msg(mm.optString("r"), mm.optString("c")));
}
beginStream(index, "advanced", "");
askAiStream(Texts.ROLE_PROMPTS[roleIndex], history,
delta -> appendStreamDelta(delta),
reply -> finishStream(reply, cancelGen),
err -> failStream(err));
} catch (Exception e) { toast(tr("重新生成失败", "Regenerate failed"));}
}

 /** 历史对话页：每条会话可单独打开 / 重命名 / 删除；清空全部是单独入口、单独确认。 */
    void pageHistory() {
        tab = 1;
        buildNav();
        content.removeAllViews();
        LinearLayout head = row();
        Button back = chip(tr("← 返回对话", "← Back to chat"), false);
        back.setOnClickListener(v -> showTab(1));
        head.addView(back);
        head.addView(tv(tr("历史对话", "History"), 19, TEXT, true));
        content.addView(head);
        LinearLayout pkgRow = row();
        Button exportAllPkg = chip(tr("导出全部历史包", "Export all"), false);
        exportAllPkg.setContentDescription(tr("导出全部对话、记忆、设置与收藏为历史包",
                "Export all chats, memory, settings and favorites"));
        exportAllPkg.setOnClickListener(v -> exportHistoryPackage(-1));
        pkgRow.addView(exportAllPkg);
        Button importPkg = chip(tr("导入历史包", "Import"), false);
        importPkg.setContentDescription(tr("从文件导入历史包", "Import history package from file"));
        importPkg.setOnClickListener(v -> importHistoryPackage());
        pkgRow.addView(importPkg);
        content.addView(hscroll(pkgRow));
        content.addView(tv(tr("历史包为单个 JSON 文件，与网页版兼容；不含 API Key。导入会先预览并做审核扫描。",
                "One JSON file, web compatible, no API keys. Import previews and moderation-scans first."),
                12, MUTED, false));
        content.addView(tv(syncStatusText(), 12, MUTED, false));
        LinearLayout searchRow = row();
        EditText searchIn = input(tr("搜索历史对话（标题或内容）", "Search history"), false);
        searchIn.setText(historyQuery);
        searchIn.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchRow.addView(searchIn);
        Button searchBtn = chip(tr("搜索", "Search"), false);
        searchBtn.setOnClickListener(v -> {
            historyQuery = searchIn.getText().toString().trim();
            pageHistory();
        });
        searchRow.addView(searchBtn);
        if (!historyQuery.isEmpty()) {
            Button clearSearch = chip(tr("清除", "Clear"), false);
            clearSearch.setOnClickListener(v -> { historyQuery = ""; pageHistory(); });
            searchRow.addView(clearSearch);
        }
        content.addView(searchRow);
        if (sessions.length() == 0) {
            LinearLayout empty = card();
            empty.addView(tv(tr("还没有历史对话", "No chats yet"), 16, TEXT, true));
            empty.addView(tv(tr("点右上角「＋ 新对话」开始第一段对话。", "Tap ＋ New at the top right to start."), 13, MUTED, false));
            content.addView(empty);
            return;
        }
        int shownCount = 0;
        for (int i = 0; i < sessions.length(); i++) {
            final int idx = i;
            JSONObject sess = sessions.optJSONObject(i);
            String title = sess == null ? tr("对话", "Chat") : sess.optString("title", tr("对话", "Chat"));
            if (checkModeration(title) != null) title = tr("已拦截的对话", "Blocked chat");
            if (!historyQuery.isEmpty() && !historyMatches(sess, historyQuery)) continue;
            shownCount++;
            int count = sess == null || sess.optJSONArray("messages") == null
                    ? 0 : sess.optJSONArray("messages").length();
            LinearLayout c = card();
            c.addView(tv((idx == currentSession ? "● " : "") + title, 16, TEXT, true));
            c.addView(tv(count + tr(" 条消息", " messages"), 12, MUTED, false));
            LinearLayout r = row();
            Button open = chip(tr("打开", "Open"), idx == currentSession);
            open.setOnClickListener(v -> { currentSession = idx; showTab(1); });
            r.addView(open);
            Button rename = chip(tr("重命名", "Rename"), false);
            rename.setOnClickListener(v -> renameSessionAt(idx));
            r.addView(rename);
            Button exportOne = chip(tr("导出", "Export"), false);
            exportOne.setContentDescription(tr("导出这一段对话为历史包", "Export this chat"));
            exportOne.setOnClickListener(v -> exportHistoryPackage(idx));
            r.addView(exportOne);
            Button del = chip(tr("删除", "Delete"), false);
            del.setOnClickListener(v -> confirmDeleteSession(idx));
            r.addView(del);
            c.addView(hscroll(r));
            c.setOnClickListener(v -> { currentSession = idx; showTab(1); });
            content.addView(c);
        }
        if (!historyQuery.isEmpty() && shownCount == 0) {
            LinearLayout none = card();
            none.addView(tv(tr("没有找到含「" + historyQuery + "」的对话",
                    "No chats match \"" + historyQuery + "\""), 15, TEXT, false));
            content.addView(none);
        }
        Button clearAll = btn(tr("清空全部历史对话", "Clear all history"), false);
        clearAll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        clearAll.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(tr("清空全部历史对话？", "Clear all history?"))
                .setMessage(tr("将删除全部 " + sessions.length() + " 段对话，无法恢复。只想删某一段，请用该段下方的「删除」。",
                        "This deletes all " + sessions.length() + " chats and cannot be undone. To delete just one, use Delete under that chat."))
                .setPositiveButton(tr("全部清空", "Clear all"), (d, w) -> {
                    ensureSessionIds();
                    for (int i = 0; i < sessions.length(); i++) {
                        JSONObject sess = sessions.optJSONObject(i);
                        if (sess != null) {
                            recordTombstone(SyncCore.KIND_CONVERSATION,
                                    sess.optString("id"));
                        }
                    }
                    sessions = new JSONArray();
                    currentSession = -1;
                    saveSessions();
                    toast(tr("已清空全部历史", "All history cleared"));
                    pageHistory();
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show());
        content.addView(clearAll);
    }

    /** 历史搜索：标题或任一消息内容包含关键词（不区分大小写）。 */
    boolean historyMatches(JSONObject sess, String query) {
        if (sess == null || query == null || query.isEmpty()) return true;
        String q = query.toLowerCase(Locale.ROOT);
        if (sess.optString("title", "").toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        JSONArray ms = sess.optJSONArray("messages");
        if (ms != null) {
            for (int i = 0; i < ms.length(); i++) {
                JSONObject m = ms.optJSONObject(i);
                if (m != null && m.optString("c", "")
                        .toLowerCase(Locale.ROOT).contains(q)) return true;
            }
        }
        return false;
    }

    void confirmDeleteSession(int idx) {
        if (idx < 0 || idx >= sessions.length()) return;
        JSONObject sess = sessions.optJSONObject(idx);
        String title = sess == null ? "" : sess.optString("title", "");
        new AlertDialog.Builder(this)
                .setTitle(tr("删除这一段对话？", "Delete this chat?"))
                .setMessage(tr("只删除「" + title + "」这一段，其他对话不受影响。",
                        "Only \"" + title + "\" will be deleted; other chats are untouched."))
                .setPositiveButton(tr("删除", "Delete"), (d, w) -> {
                    JSONObject gone = sessions.optJSONObject(idx);
                    if (gone != null) {
                        recordTombstone(SyncCore.KIND_CONVERSATION,
                                gone.optString("id"));
                    }
                    sessions.remove(idx);
                    if (currentSession == idx) currentSession = sessions.length() > 0 ? 0 : -1;
                    else if (currentSession > idx) currentSession--;
                    saveSessions();
                    toast(tr("已删除这一段", "Chat deleted"));
                    if (tab == 1) pageHistory();
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    void renameSessionAt(int idx) {
        if (idx < 0 || idx >= sessions.length()) return;
        EditText in = input(tr("新标题", "New title"), false);
        JSONObject sess = sessions.optJSONObject(idx);
        if (sess != null) in.setText(sess.optString("title", ""));
        new AlertDialog.Builder(this).setTitle(tr("重命名会话", "Rename chat")).setView(in)
                .setPositiveButton(tr("保存", "Save"), (d, w) -> {
                    try {
                        String t = in.getText().toString().trim();
                        if (!t.isEmpty() && checkModeration(t) != null) {
                            toast(Texts.REFUSAL);
                            return;
                        }
                        if (!t.isEmpty()) sessions.getJSONObject(idx).put("title", t);
                        saveSessions();
                        toast(tr("已重命名", "Renamed"));
                        if (tab == 1) pageHistory();
                    } catch (Exception ignored) { }
                }).setNegativeButton(tr("取消", "Cancel"), null).show();
    }

    void showHistory() { pageHistory(); }

    void speakText(String text) {
        if (tts == null) {
            tts = new TextToSpeech(this, status -> {
                if (status == TextToSpeech.SUCCESS) {
                    tts.setLanguage(Locale.forLanguageTag(Catalog.voiceLocale(replyLang())));
                    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "arden");
                } else toast("朗读不可用");
            });
        } else {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "arden");
        }
    }

    void startVoice() {
        try {
            Intent it = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            it.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            it.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Catalog.voiceLocale(replyLang()));
            it.putExtra(RecognizerIntent.EXTRA_PROMPT, "请说话…");
            startActivityForResult(it, 42);
        } catch (Exception e) {
            toast("本机暂无语音识别服务，可用输入法语音输入");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 42 && resultCode == RESULT_OK && data != null) {
            java.util.ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty() && chatInput != null) chatInput.setText(r.get(0));
        }
        if (requestCode == 44 && resultCode == RESULT_OK && data != null) {
            java.util.ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) runCommand(r.get(0));
        }
        if (requestCode == 43 && resultCode == RESULT_OK && data != null) {
            java.util.List<android.net.Uri> uris = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    uris.add(data.getClipData().getItemAt(i).getUri());
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            if (!uris.isEmpty()) handleImportedFiles(uris);
        }
        if (requestCode == 46 && resultCode == RESULT_OK && data != null
                && data.getData() != null) {
            handlePickedImage(data.getData());
        }
        if (requestCode == 45 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            importModerationWords(data.getData());
        }
        if (requestCode == 47 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            handleExportTarget(data.getData());
        }
        if (requestCode == 48 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            handleImportSource(data.getData());
        }
        if (requestCode == 49 && resultCode == RESULT_OK && data != null
                && data.getExtras() != null
                && data.getExtras().get("data") instanceof android.graphics.Bitmap) {
            handleCameraBitmap((android.graphics.Bitmap) data.getExtras().get("data"));
        }
        if (requestCode == 50 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            handleVideoForChat(data.getData());
        }
        if (requestCode == 51 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            handleMediaImage(data.getData());
        }
        if (requestCode == 52 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            handleMediaSave(data.getData());
        }
        if (requestCode == 53 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            mediaVideoUri = data.getData();
            handleMediaVideo(mediaVideoUri);
        }
    }

    void exportChat() {
        try {
            JSONObject session = curSession();
            JSONArray ms = session.optJSONArray("messages");
            StringBuilder sb = new StringBuilder(tr(
                    "Arden AI 对话导出\n标识说明：Arden 的回复为 AI 生成内容（AI-generated），仅供参考，请自行核实。\n\n",
                    "Arden AI Chat Export\nLabel: Arden replies are AI-generated content (AI生成), for reference only. Please verify.\n\n"));
            if (ms != null) for (int i = 0; i < ms.length(); i++) {
                JSONObject m = ms.optJSONObject(i);
                if (m != null) sb.append("user".equals(m.optString("r")) ? "我：" : "Arden：")
                        .append(m.optString("c")).append("\n\n");
            }
            Intent it = new Intent(Intent.ACTION_SEND);
            it.setType("text/plain");
            it.putExtra(Intent.EXTRA_TEXT, sb.toString());
            startActivity(Intent.createChooser(it, "导出对话"));
        } catch (Exception e) { toast("导出失败"); }
    }

    void quickCommand(String cmd) {
        String base = chatInput == null ? "" : chatInput.getText().toString().trim();
        if (base.isEmpty()) {
            try {
                JSONArray ms = curSession().optJSONArray("messages");
                if (ms != null) for (int i = ms.length() - 1; i >= 0; i--) {
                    JSONObject m = ms.optJSONObject(i);
                    if (m != null && "assistant".equals(m.optString("r"))) { base = m.optString("c"); break; }
                }
            } catch (Exception ignored) { }
        }
        if (base.isEmpty()) { toast("先输入文字，或先有一条回复"); return; }
        if (chatInput != null) chatInput.setText("请" + cmd + "以下内容：\n" + base);
        toast("已填入，点发送即可");
    }

    void sendChat() {
String text = chatInput == null? "": chatInput.getText().toString().trim();
boolean hasAttach =!pendingImageName.isEmpty() ||!pendingFiles.isEmpty();
if (text.isEmpty() &&!hasAttach) {
toast(tr("先输入内容", "Type something first")); return;
}
if (generating) { toast(tr("正在生成，可先停止", "Generating; stop first")); return;}
if (youthMode()) {
accumulateYouthUsage();
if (youthLimitReached()) { showYouthLimitDialog(); return;}
maybeShowYouthNightReminder();
}
if (text.isEmpty()) text = tr("请分析我附上的内容", "Please analyze the attachment");
try {
JSONObject session = curSession();
JSONArray messages = session.optJSONArray("messages");
if (messages == null) { messages = new JSONArray(); session.put("messages", messages);}
if (messages.length() == 0) {
session.put("title", text.length() > 16? text.substring(0, 16) + "…": text);
session.put("role", roleIndex);
}
// 输入审核：命中统一只回一句拒答；申诉入口在该条消息的菜单里
Moderation.Hit hit = checkModeration(text);
if (hit!= null) {
logModeration("输入", hit);
messages.put(new JSONObject().put("r", "user").put("c", text));
messages.put(new JSONObject().put("r", "assistant")
.put("c", Texts.REFUSAL)
.put("m", useFreeModel()? "free": "advanced")
.put("mc", hit.category).put("mw", hit.word).put("md", "输入"));
saveSessions();
showTab(1);
return;
}
autoRemember(text);
JSONArray prior = new JSONArray();
for (int i = 0; i < messages.length(); i++) prior.put(messages.opt(i));
JSONObject userMsg = new JSONObject().put("r", "user").put("c", text);
if (!pendingImageName.isEmpty()) userMsg.put("img", pendingImageName);
messages.put(userMsg);
saveSessions();

// 智能体模式（本地真实实现 / 诚实搜索入口），同样过输出审核
if (!agentMode.isEmpty() && pendingFiles.isEmpty()
&& pendingImageName.isEmpty()) {
handleAgentMode(text);
return;
}

// 附件内容并入提问（文件文本 / 图片说明），本地与高级都诚实标注
StringBuilder prompt = new StringBuilder(text);
for (String[] f: pendingFiles) {
prompt.append("\n\n\n").append(f[1]);
}
boolean free = useFreeModel() ||!hasKey();
String imageUrl = pendingImageDataUrl;
if (!pendingImageName.isEmpty() && free) {
prompt.append("\n\n（用户附了一张图片「").append(pendingImageName)
.append("」，但免费模型在本地运行、看不了图片。）");
}
pendingFiles.clear();
pendingImageDataUrl = ""; pendingImageName = ""; pendingThumb = null;

if (free) {
// v4 离线工具联动：明确指令直接写本地工具数据（待办/记账/习惯）
String toolReply = tryOfflineToolCommand(text);
String reply = toolReply != null ? toolReply
        : freeReplyFor(prompt.toString(), prior);
if (!imageUrl.isEmpty()) {
reply = tr("我收到图片了，但免费模型在本地运行、看不了图片内容。"
+ "切到高级模型（自备支持视觉的 Key）再发一次，我就能识别。\n\n",
"I received the image, but the Free Model runs on-device "
+ "and cannot see images. Switch to an advanced "
+ "vision model and send again.\n\n") + reply;
}
beginStream(-1, "free", "");
simulateStream(reply);
return;
}
List<AiClient.Msg> history = new ArrayList<>();
for (int i = 0; i < messages.length(); i++) {
JSONObject m = messages.optJSONObject(i);
if (m == null) continue;
if (i == messages.length() - 1) {
history.add(new AiClient.Msg("user", prompt.toString(),
imageUrl.isEmpty()? null: imageUrl));
} else {
history.add(new AiClient.Msg(m.optString("r"), m.optString("c")));
}
}
beginStream(-1, "advanced", "");
askAiStream(Texts.ROLE_PROMPTS[roleIndex], history,
delta -> appendStreamDelta(delta),
reply -> finishStream(reply, cancelGen),
err -> failStream(err));
} catch (Exception e) {
toast(tr("发送失败", "Send failed"));
}
}

/** 智能体模式处理：规划/图表/思维导图本地生成，搜索为诚实入口。 */
void handleAgentMode(String text) {
String reply;
String chart = "";
switch (agentMode) {
case "plan": {
StringBuilder sb = new StringBuilder();
sb.append("## ").append(tr("任务规划", "Task plan")).append("\n");
sb.append(tr("目标：", "Goal: ")).append(text).append("\n\n");
for (String step: AgentCore.decomposeTask(text)) {
sb.append("- [] ").append(step).append("\n");
}
sb.append("\n").append(tr("点方框可勾选完成；这是本地拆解，复杂目标可切高级模型细化。",
"Tap boxes to check off. Local breakdown; advanced model can refine."));
reply = sb.toString();
break;
}
case "chart": {
java.util.List<AgentCore.ChartPoint> pts = AgentCore.parseChartData(text);
if (pts.isEmpty()) {
reply = tr("没读到可画图的数据。请每行写「名称: 数值」，例如：\n\n一月: 120\n二月: 180\n三月: 150",
"No chart data found. Use one \"Name: value\" per line.");
} else {
chart = text;
reply = "## " + tr("图表", "Chart") + "\n"
+ AgentCore.chartSummary(pts) + "\n\n"
+ tr("下方可切换柱状 / 折线 / 饼图（本地绘制）。",
"Switch bar / line / pie below (drawn on-device).");
}
break;
}
case "mindmap": {
String[] lines = text.split("\n", 2);
String topic = lines[0].trim();
String outline = lines.length > 1? lines[1]: "";
reply = "## " + tr("思维导图", "Mind map") + "\n\n```text\n"
+ AgentCore.mindMap(topic, outline) + "\n```";
break;
}
case "search": {
handleWebSearch(text);
return;
}
default:
reply = text;
}
beginStream(-1, "free", "");
streamChart = chart;
simulateStream(reply);
}

/**
* 联网搜索（诚实标注）：默认打开搜索链接；用户自备搜索 API
* （URL 模板含 {q}，Key 加密存本机）时调用并展示结果摘要，
* 结果同样过输出审核。
*/
void handleWebSearch(String query) {
String apiTemplate = prefs.getString("search_api_url", "").trim();
if (apiTemplate.isEmpty()) {
String engine = prefs.getString("search_engine", "bing");
String url = AgentCore.searchUrl(engine, query);
beginStream(-1, "free", "");
simulateStream(tr("我本身不能直接上网浏览，已为你打开搜索链接：\n\n"
+ url + "\n\n把结果贴回来我可以帮你总结；"
+ "也可以在「我的 → 个性化与搜索」填自备搜索 API，我直接调用并摘要。",
"I cannot browse directly; opening the search link:\n\n" + url
+ "\n\nPaste results back for a summary, or configure "
+ "your own search API under Me."));
try {
startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
} catch (Exception e) {
toast(tr("无法打开浏览器，链接已显示在回复中", "Cannot open browser"));
}
return;
}
beginStream(-1, "advanced", "");
String key = SecureStore.getSecret(this, "search");
io.execute(() -> {
try {
String url = apiTemplate.replace("{q}",
java.net.URLEncoder.encode(query, "UTF-8"));
java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
new java.net.URL(url).openConnection();
conn.setConnectTimeout(15000);
conn.setReadTimeout(30000);
if (!key.isEmpty()) {
conn.setRequestProperty("Authorization", "Bearer " + key);
}
int status = conn.getResponseCode();
java.io.InputStream in = status >= 200 && status < 300
? conn.getInputStream(): conn.getErrorStream();
StringBuilder sb = new StringBuilder();
if (in!= null) {
try (java.io.BufferedReader br = new java.io.BufferedReader(
new java.io.InputStreamReader(in,
java.nio.charset.StandardCharsets.UTF_8))) {
String line;
while ((line = br.readLine())!= null && sb.length() < 8000) {
sb.append(line).append("\n");
}
}
}
String body = sb.toString().trim();
String reply = status >= 200 && status < 300
? tr("搜索 API 返回（原文摘要，未经我核实，请自行判断）：\n\n",
"Search API result (unverified excerpt):\n\n")
+ (body.length() > 3000? body.substring(0, 3000) + "…": body)
: tr("搜索 API 返回 ", "Search API returned ") + status
+ "：" + body;
runOnUiThread(() -> {
if (streamActive) simulateStream(reply);
});
} catch (Exception e) {
runOnUiThread(() -> failStream(
tr("搜索 API 调用失败：", "Search API failed: ")
+ e.getMessage()));
}
});
}

/** 继续生成一条被停止的回复（原地续写，不新增用户消息）。 */
void continueGeneration(int index) {
try {
JSONArray ms = curSession().optJSONArray("messages");
if (ms == null || index < 0 || index >= ms.length()) return;
JSONObject m = ms.optJSONObject(index);
if (m == null) return;
String existing = m.optString("c");
if (useFreeModel() ||!hasKey()) {
JSONArray prior = new JSONArray();
for (int i = 0; i < index; i++) prior.put(ms.opt(i));
String more = freeReplyFor(
tr("请继续上文，补充更多细节，不要重复已写内容",
"Continue with more detail, do not repeat"), prior);
beginStream(index, "free", existing + "\n\n");
simulateStream(more);
return;
}
List<AiClient.Msg> history = new ArrayList<>();
for (int i = 0; i <= index; i++) {
JSONObject mm = ms.optJSONObject(i);
if (mm!= null) history.add(new AiClient.Msg(
mm.optString("r"), mm.optString("c")));
}
history.add(new AiClient.Msg("user",
"请从上文中断处继续，不要重复已写内容，直接续写。"));
beginStream(index, "advanced", existing);
askAiStream(Texts.ROLE_PROMPTS[roleIndex], history,
delta -> appendStreamDelta(delta),
reply -> {
// reply 是续写部分；拼回原文后统一落盘+复核
String full = existing + reply;
finishStream(full, cancelGen);
},
err -> failStream(err));
} catch (Exception e) {
toast(tr("继续生成失败", "Continue failed"));
}
}

 // ------------------------------------------------------------ theme & onboarding
    void applyTheme(boolean light) {
        LIGHT = light;
        if (light) {
            BG = Color.parseColor("#F7F3EC"); CARD = Color.parseColor("#FFFDF8");
            CARD2 = Color.parseColor("#EFE7D8"); TEXT = Color.parseColor("#17302B");
            MUTED = Color.parseColor("#5F6F68");
            BORDER = Color.parseColor("#E2D8C4"); NAV = Color.parseColor("#FFFDF8");
        } else {
            BG = Color.parseColor("#0C1F1C"); CARD = Color.parseColor("#14302A");
            CARD2 = Color.parseColor("#1B3D35"); TEXT = Color.parseColor("#F3EFE6");
            MUTED = Color.parseColor("#A8BDB4");
            BORDER = Color.parseColor("#265046"); NAV = Color.parseColor("#0F2924");
        }
    }

    void showOnboarding() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG);
        outer.setFitsSystemWindows(true);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(28), dp(36), dp(28), dp(16));
        scroll.addView(root);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(dp(20), dp(10), dp(20), dp(20));
        bottomBar.setBackgroundColor(CARD);
        LinearLayout logoRow = row();
        logoRow.setGravity(Gravity.CENTER);
        logoRow.addView(logoView(84));
        root.addView(logoRow);
        TextView title = tv(tr("你好，我是 Arden AI", "Hi, I'm Arden AI"), 26, TEXT, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView sub = tv(tr("Arden LLC 原创开发 · 打开就能用",
                "Original app by Arden LLC · Ready to use"), 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);
        LinearLayout intro = card();
        intro.addView(tv(tr("这是什么软件", "What is this app"), 16, TEXT, true));
        intro.addView(tv(tr("Arden 是 AI 助手，不是真人；拟人化语气只是交互设计。它面向所有年龄：能聊天问答、写代码、写作学习、自动化处理、操控手机，工具箱里还有菜谱、单词、记账、专注等本地工具。\n\n"
                        + "打开就能聊：内置「Arden 免费模型」（本地运行、无需 Key、不联网）默认启用，常见问答、计算、写作模板、基础翻译、闲聊陪伴都能用；它不是云端大模型，边界会如实说明。想用更强的云端模型时，再到「我的 → 模型与 API」自备 Key 切换高级模型（七个预设），Key 只加密存本机。\n\n"
                        + "全球一致单版本，界面中英可选、AI 回复 8 种语言可选。内容审核严格且不可关闭，回答客观中立；AI 回复带「AI生成」标识。备案等手续齐备前，本应用仅供个人测试使用。",
                "Arden is an AI assistant, not a real person; its friendly tone is interaction design only. For all ages: chat, coding, writing, study, automation, phone control, plus local tools like recipes, word cards, ledger, and focus timer.\n\n"
                        + "Chat right away: the built-in Arden Free Model (on-device, no key, no network) is on by default for common Q&A, calculation, writing templates, basic translation, and chat. It is not a cloud large model and says so at its limits. For stronger cloud models, switch to an advanced model with your own key (seven presets) under Me > Model & API; your key stays encrypted on this device.\n\n"
                        + "One global version, interface in Chinese/English, AI replies in 8 languages. Strict moderation that cannot be turned off, objective and neutral answers, and AI replies labeled AI-generated. Until required filings are complete, this app is for personal testing only."),
                14, MUTED, false));
        root.addView(intro);
        LinearLayout company = card();
        company.addView(tv(tr("公司信息", "Company"), 16, TEXT, true));
        company.addView(tv(tr("运营主体：Arden LLC\n版本：4.1.2\n联系邮箱：ardenchen2026@qq.com\n"
                        + "名称、图标、界面与文案均为 Arden LLC 原创。",
                "Operator: Arden LLC\nVersion: 4.1.2\nContact: ardenchen2026@qq.com\n"
                        + "Name, icon, interface, and copy are original works of Arden LLC."),
                14, MUTED, false));
        root.addView(company);
        root.addView(tv(tr("协议与规范（点开阅读）", "Agreements & rules (tap to read)"), 15, TEXT, true));
        String[][] links = en() ? new String[][]{
                {"User Agreement", Texts.USER_AGREEMENT_EN},
                {"Privacy Policy", Texts.PRIVACY_POLICY_EN},
                {"Content Rules", Texts.CONTENT_RULES_EN},
                {"Protection of Minors", Texts.MINOR_PROTECTION_EN},
        } : new String[][]{
                {"用户协议", Texts.USER_AGREEMENT},
                {"隐私政策", Texts.PRIVACY_POLICY},
                {"内容规范", Texts.CONTENT_RULES},
                {"未成年人保护", Texts.MINOR_PROTECTION},
        };
        for (String[] link : links) {
            Button b = btn(link[0], false);
            b.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            b.setOnClickListener(v -> showTextPage(link[0], link[1]));
            root.addView(b);
        }
        root.addView(tv(tr("年龄提示：未满 18 岁请在监护人指导下使用；监护人可在「我的」开启青少年模式。",
                "Age notice: users under 18 should use the app under guardian guidance; guardians can enable Youth Mode under Me."),
                12, MUTED, false));
        final boolean[] agreed = {false};
        Button check = chip(tr("☐ 我已阅读并同意《用户协议》与《隐私政策》",
                "☐ I have read and agree to the User Agreement and Privacy Policy"), false);
        check.setOnClickListener(v -> {
            agreed[0] = !agreed[0];
            check.setText((agreed[0] ? "☑ " : "☐ ") + tr("我已阅读并同意《用户协议》与《隐私政策》",
                    "I have read and agree to the User Agreement and Privacy Policy"));
        });
        bottomBar.addView(check);
        Button start = btn(tr("开始使用", "Get started"), true);
        start.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        start.setOnClickListener(v -> {
            if (!agreed[0]) { toast(tr("请先勾选同意协议", "Please agree to the agreements first")); return; }
            prefs.edit().putBoolean("agreed", true).apply();
            recreate();
        });
        bottomBar.addView(start);
        outer.addView(bottomBar);
        setContentView(outer);
    }

    /** Inline Markdown -> Spannable (bold/italic/code/clickable links). */
    CharSequence inlineSpan(String text) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        for (MarkdownCore.Inline in : MarkdownCore.parseInline(text)) {
            int start = sb.length();
            sb.append(in.text);
            int end = sb.length();
            switch (in.type) {
                case "bold":
                    sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),
                            start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case "italic":
                    sb.setSpan(new android.text.style.StyleSpan(Typeface.ITALIC),
                            start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case "bolditalic":
                    sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD_ITALIC),
                            start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case "code":
                    sb.setSpan(new android.text.style.TypefaceSpan("monospace"),
                            start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new android.text.style.BackgroundColorSpan(CARD2),
                            start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case "link":
                    sb.setSpan(new android.text.style.URLSpan(in.url),
                            start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new android.text.style.ForegroundColorSpan(BLUE),
                            start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                default: break;
            }
        }
        return sb;
    }

    TextView mdText(String text, float size, int color, boolean bold) {
        TextView t = tv("", size, color, bold);
        t.setText(inlineSpan(text));
        t.setTextIsSelectable(true);
        t.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        t.setLinkTextColor(BLUE);
        return t;
    }

    /** Code block: language label + one-tap copy + original highlighting. */
    View codeBlockView(String code, String lang) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(round(LIGHT ? Color.parseColor("#F1EDFF")
                : Color.parseColor("#14102E"), 14));
        box.setPadding(dp(12), dp(8), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        box.setLayoutParams(lp);
        LinearLayout head = row();
        TextView langTv = tv(lang == null || lang.isEmpty() ? "code" : lang,
                11, MUTED, true);
        langTv.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(langTv);
        Button copy = chip(tr("复制代码", "Copy"), false);
        copy.setContentDescription(tr("复制这段代码", "Copy this code block"));
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("code", code));
            toast(tr("代码已复制", "Code copied"));
        });
        head.addView(copy);
        box.addView(head);
        android.text.SpannableStringBuilder sb =
                new android.text.SpannableStringBuilder(code);
        for (MarkdownCore.Token tok : MarkdownCore.highlight(code)) {
            int color;
            switch (tok.type) {
                case "keyword": color = Color.parseColor(LIGHT ? "#6D28D9" : "#C4B5FD"); break;
                case "string": color = Color.parseColor(LIGHT ? "#047857" : "#6EE7B7"); break;
                case "number": color = Color.parseColor(LIGHT ? "#B45309" : "#FCD34D"); break;
                case "comment": color = MUTED; break;
                default: color = TEXT; break;
            }
            sb.setSpan(new android.text.style.ForegroundColorSpan(color),
                    tok.start, tok.end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if ("comment".equals(tok.type)) {
                sb.setSpan(new android.text.style.StyleSpan(Typeface.ITALIC),
                        tok.start, tok.end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        TextView body = tv("", 13, TEXT, false);
        body.setTypeface(Typeface.MONOSPACE);
        body.setText(sb);
        body.setTextIsSelectable(true);
        body.setHorizontallyScrolling(true);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(body);
        box.addView(hs);
        return box;
    }

    /** Simple table layout: header row highlighted, weighted cells. */
    View tableView(java.util.List<String[]> rows) {
        LinearLayout table = new LinearLayout(this);
        table.setOrientation(LinearLayout.VERTICAL);
        table.setBackground(round(CARD2, 12));
        table.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        table.setLayoutParams(lp);
        for (int r = 0; r < rows.size(); r++) {
            LinearLayout rowL = row();
            String[] cells = rows.get(r);
            for (String cell : cells) {
                TextView c = mdText(cell, 13, r == 0 ? TEXT : MUTED, r == 0);
                c.setPadding(dp(8), dp(6), dp(8), dp(6));
                c.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                rowL.addView(c);
            }
            if (r == 0) rowL.setBackground(round(LIGHT
                    ? Color.parseColor("#DDD4FF") : Color.parseColor("#322A63"), 8));
            table.addView(rowL);
        }
        return table;
    }

    /**
     * Full Markdown rendering (v3.0): headings, lists (incl. tappable
     * task checklists bound to message index), quotes, tables, links,
     * bold/italic, highlighted code blocks with copy buttons.
     */
    View markdownView(String md, int messageIndex) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        for (MarkdownCore.Block blk : MarkdownCore.parse(md == null ? "" : md)) {
            switch (blk.type) {
                case "heading": {
                    float size = blk.level <= 1 ? 20 : blk.level == 2 ? 18 : 16;
                    TextView h = mdText(blk.text, size, TEXT, true);
                    h.setPadding(0, dp(8), 0, dp(2));
                    box.addView(h);
                    break;
                }
                case "code":
                    box.addView(codeBlockView(blk.text, blk.lang));
                    break;
                case "table":
                    box.addView(tableView(blk.rows));
                    break;
                case "quote": {
                    LinearLayout q = new LinearLayout(this);
                    q.setOrientation(LinearLayout.VERTICAL);
                    GradientDrawable qbg = round(CARD2, 10);
                    qbg.setStroke(dp(3), PURPLE);
                    q.setBackground(qbg);
                    q.setPadding(dp(14), dp(8), dp(12), dp(8));
                    LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
                    qlp.setMargins(0, dp(6), 0, dp(6));
                    q.setLayoutParams(qlp);
                    TextView qt = mdText(blk.text, 14, MUTED, false);
                    qt.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
                    q.addView(qt);
                    box.addView(q);
                    break;
                }
                case "list": {
                    String[] items = blk.text.split("\n");
                    for (int k = 0; k < items.length; k++) {
                        String item = items[k];
                        if (item.startsWith("[ ] ") || item.startsWith("[x] ")
                                || item.startsWith("[X] ")) {
                            boolean done = !item.startsWith("[ ]");
                            String label = item.substring(4);
                            LinearLayout r = row();
                            CheckBox cb = new CheckBox(this);
                            cb.setChecked(done);
                            cb.setMinHeight(dp(48));
                            cb.setMinWidth(dp(48));
                            cb.setContentDescription(label);
                            final String needle = item;
                            cb.setOnCheckedChangeListener((btn, checked) -> {
                                if (messageIndex >= 0) {
                                    toggleChecklistItem(messageIndex, needle, checked);
                                }
                            });
                            r.addView(cb);
                            TextView lt = mdText(label, 15, done ? MUTED : TEXT, false);
                            if (done) lt.setPaintFlags(lt.getPaintFlags()
                                    | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                            lt.setLayoutParams(new LinearLayout.LayoutParams(0,
                                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                            r.addView(lt);
                            box.addView(r);
                        } else {
                            String prefix = blk.ordered ? (k + 1) + ". " : "• ";
                            TextView lt = mdText(prefix + item, 15, TEXT, false);
                            lt.setPadding(dp(10), dp(2), 0, dp(2));
                            box.addView(lt);
                        }
                    }
                    break;
                }
                case "hr": {
                    View line = new View(this);
                    line.setBackgroundColor(BORDER);
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                    llp.setMargins(0, dp(10), 0, dp(10));
                    line.setLayoutParams(llp);
                    box.addView(line);
                    break;
                }
                default: {
                    TextView pt = mdText(blk.text, 15, TEXT, false);
                    pt.setPadding(0, dp(2), 0, dp(2));
                    box.addView(pt);
                    break;
                }
            }
        }
        if (box.getChildCount() == 0) box.addView(mdText(md == null ? "" : md, 15, TEXT, false));
        return box;
    }

    /** Toggle one checklist item inside a stored message (only that item). */
    void toggleChecklistItem(int messageIndex, String item, boolean checked) {
        try {
            JSONArray ms = curSession().optJSONArray("messages");
            if (ms == null || messageIndex < 0 || messageIndex >= ms.length()) return;
            JSONObject m = ms.optJSONObject(messageIndex);
            if (m == null) return;
            String text = m.optString("c");
            String from = "- " + item;
            String to = "- [" + (checked ? "x" : " ") + "] " + item.substring(4);
            if (text.contains(from)) {
                m.put("c", text.replaceFirst(
                        java.util.regex.Pattern.quote(from),
                        java.util.regex.Matcher.quoteReplacement(to)));
                saveSessions();
            }
        } catch (Exception ignored) { }
    }

    /** Local Canvas chart (v3.0): bar / line / pie, original drawing. */
    class ChartView extends View {
        private final java.util.List<AgentCore.ChartPoint> data;
        private String type;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] palette = {
                Color.parseColor("#7C5CFF"), Color.parseColor("#38BDF8"),
                Color.parseColor("#34D399"), Color.parseColor("#FBBF24"),
                Color.parseColor("#F472B6"), Color.parseColor("#A78BFA"),
                Color.parseColor("#2DD4BF"), Color.parseColor("#FB923C")};

        ChartView(java.util.List<AgentCore.ChartPoint> data, String type) {
            super(MainActivity.this);
            this.data = data;
            this.type = type;
            setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(240)));
            textPaint.setColor(MUTED);
            textPaint.setTextSize(dp(11));
        }

        void setType(String t) { type = t; invalidate(); }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (data.isEmpty()) return;
            float w = getWidth(), h = getHeight();
            float padL = dp(10), padB = dp(34), padT = dp(22);
            double max = 0, sum = 0;
            for (AgentCore.ChartPoint pt : data) {
                max = Math.max(max, Math.abs(pt.value));
                sum += Math.abs(pt.value);
            }
            if (max == 0) max = 1;
            if ("pie".equals(type)) {
                float cx = w / 2f, cy = (h - padB) / 2f + padT / 2f;
                float radius = Math.min(w, h - padB) / 2f - dp(16);
                android.graphics.RectF oval = new android.graphics.RectF(
                        cx - radius, cy - radius, cx + radius, cy + radius);
                float start = -90f;
                for (int i = 0; i < data.size(); i++) {
                    float sweep = sum == 0 ? 0
                            : (float) (Math.abs(data.get(i).value) / sum * 360);
                    paint.setColor(palette[i % palette.length]);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawArc(oval, start, sweep, true, paint);
                    start += sweep;
                }
                float lx = padL;
                for (int i = 0; i < data.size() && lx < w - dp(60); i++) {
                    paint.setColor(palette[i % palette.length]);
                    canvas.drawRect(lx, h - dp(24), lx + dp(10), h - dp(14), paint);
                    String lab = data.get(i).label;
                    canvas.drawText(lab, lx + dp(13), h - dp(14), textPaint);
                    lx += dp(20) + textPaint.measureText(lab) + dp(12);
                }
                return;
            }
            float chartH = h - padB - padT;
            float baseY = padT + chartH;
            paint.setColor(BORDER);
            paint.setStrokeWidth(dp(1));
            canvas.drawLine(padL, baseY, w - padL, baseY, paint);
            float slot = (w - padL * 2) / data.size();
            if ("line".equals(type)) {
                paint.setColor(PURPLE);
                paint.setStrokeWidth(dp(3));
                paint.setStyle(Paint.Style.STROKE);
                android.graphics.Path path = new android.graphics.Path();
                for (int i = 0; i < data.size(); i++) {
                    float x = padL + slot * i + slot / 2f;
                    float y = baseY - (float) (Math.abs(data.get(i).value) / max * chartH);
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < data.size(); i++) {
                    float x = padL + slot * i + slot / 2f;
                    float y = baseY - (float) (Math.abs(data.get(i).value) / max * chartH);
                    paint.setColor(palette[i % palette.length]);
                    canvas.drawCircle(x, y, dp(4), paint);
                    drawLabel(canvas, data.get(i), x, y, baseY);
                }
            } else {
                for (int i = 0; i < data.size(); i++) {
                    float barW = Math.min(slot * 0.62f, dp(44));
                    float x = padL + slot * i + (slot - barW) / 2f;
                    float barH = (float) (Math.abs(data.get(i).value) / max * chartH);
                    paint.setColor(palette[i % palette.length]);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(new android.graphics.RectF(
                            x, baseY - barH, x + barW, baseY), dp(6), dp(6), paint);
                    drawLabel(canvas, data.get(i), x + barW / 2f, baseY - barH, baseY);
                }
            }
        }

        void drawLabel(Canvas canvas, AgentCore.ChartPoint pt, float cx,
                       float topY, float baseY) {
            String v = AgentCore.fmt(pt.value);
            canvas.drawText(v, cx - textPaint.measureText(v) / 2f,
                    Math.max(dp(12), topY - dp(6)), textPaint);
            String lab = pt.label.length() > 6
                    ? pt.label.substring(0, 6) + "…" : pt.label;
            canvas.drawText(lab, cx - textPaint.measureText(lab) / 2f,
                    baseY + dp(18), textPaint);
        }
    }

    // ------------------------------------------------------------ home dashboard
    void pageHome() {
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String greet = en()
                ? (hour < 6 ? "Still up? I'm here." : hour < 12 ? "Good morning. What can I do for you?"
                        : hour < 14 ? "Good noon. What can I do for you?"
                        : hour < 18 ? "Good afternoon. What can I do for you?"
                        : "Good evening. What can I do for you?")
                : (hour < 6 ? "夜深了，我在。想聊点什么？" : hour < 12 ? "早上好，今天想做点什么？"
                        : hour < 14 ? "中午好，今天想做点什么？"
                        : hour < 18 ? "下午好，今天想做点什么？"
                        : "晚上好，今天想做点什么？");
        String homeName = userName();
        if (!homeName.isEmpty() && !en()) {
            greet = greet.replace("，", "，" + homeName + "，");
            if (!greet.contains(homeName)) greet = homeName + "，" + greet;
        }
        TextView g = tv(greet, 24, TEXT, true);
        g.setPadding(0, dp(18), 0, dp(6));
        content.addView(g);
        content.addView(tv(tr("我是 Arden，AI 助手（不是真人）。直接输入就能聊——当前"
                        + (useFreeModel() ? "免费模型 · 本地运行，无需 Key" : "高级模型（自备 Key）") + "。",
                "I'm Arden, an AI assistant (not a real person). Just type to chat — currently "
                        + (useFreeModel() ? "Free Model · On-device, no key needed" : "Advanced model (your key)") + "."),
                13, MUTED, false));
        content.addView(modelBar());

        EditText homeInput = input(tr("问 Arden 任何问题…", "Ask Arden anything…"), true);
        homeInput.setMinLines(2);
        content.addView(homeInput);
        LinearLayout sendRow = row();
        Button voiceBtn = btn(tr("🎙 语音", "🎙 Voice"), false);
        voiceBtn.setOnClickListener(v -> { showTab(1); startVoice(); });
        sendRow.addView(voiceBtn);
        Button send = btn(tr("发送", "Send"), true);
        send.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        send.setOnClickListener(v -> {
            String text = homeInput.getText().toString().trim();
            if (text.isEmpty()) { showTab(1); return; }
            currentSession = -1;
            curSession();
            pendingPrompt = text;
            showTab(1);
            handler.post(() -> sendChat());
        });
        sendRow.addView(send);
        content.addView(sendRow);

        if (prefs.getBoolean("elder_mode", false)) {
            Button voiceBig = btn(tr("🎙 按住说话，问 Arden", "🎙 Tap to talk to Arden"), true);
            voiceBig.setTextSize(20);
            voiceBig.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(72)));
            voiceBig.setOnClickListener(v -> { showTab(1); startVoice(); });
            content.addView(voiceBig);
            Button phoneBig = btn(tr("📱 手机操控（打开应用/手电筒/闹钟）", "📱 Phone control"), false);
            phoneBig.setTextSize(18);
            phoneBig.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));
            phoneBig.setOnClickListener(v -> openTool("phone"));
            content.addView(phoneBig);
        }

        String[][] grid = en() ? new String[][]{
                {"💻 Coding", "code"}, {"✎ Writing", "write"}, {"📚 Study", "word"},
                {"🧰 Toolbox", "tools"}, {"🤖 Automation", "automation"}, {"📱 Phone", "phone"},
        } : new String[][]{
                {"💻 写代码", "code"}, {"✎ 写作", "write"}, {"📚 学习", "word"},
                {"🧰 工具箱", "tools"}, {"🤖 自动化", "automation"}, {"📱 手机操控", "phone"},
        };
        for (int r = 0; r < 2; r++) {
            LinearLayout gr = row();
            for (int c = 0; c < 3; c++) {
                String[] item = grid[r * 3 + c];
                Button b = btn(item[0], false);
                b.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                b.setContentDescription(item[0]);
                b.setOnClickListener(v -> {
                    if ("tools".equals(item[1])) showTab(2);
                    else openTool(item[1]);
                });
                gr.addView(b);
            }
            content.addView(gr);
        }

        content.addView(tv(tr("智能体", "Agent"), 15, TEXT, true));
        LinearLayout agentHome = row();
        String[][] agentHomeItems = en()
                ? new String[][]{{"🗂 Plan", "agentplan"}, {"📊 Chart", "chart"},
                        {"🧭 Mind map", "mindmap"}, {"🔎 Search", "websearch"},
                        {"◉ Profile", "profile"}}
                : new String[][]{{"🗂 任务规划", "agentplan"}, {"📊 图表", "chart"},
                        {"🧭 思维导图", "mindmap"}, {"🔎 联网搜索", "websearch"},
                        {"◉ 用户画像", "profile"}};
        for (String[] item : agentHomeItems) {
            Button b = chip(item[0], false);
            b.setContentDescription(item[0]);
            b.setOnClickListener(v -> openTool(item[1]));
            agentHome.addView(b);
        }
        content.addView(hscroll(agentHome));
        String recent = prefs.getString("recent_tools", "");
        if (!recent.isEmpty()) {
            content.addView(tv(tr("最近使用", "Recently Used"), 15, TEXT, true));
            LinearLayout rr = row();
            for (String id : recent.split(",")) {
                String[] t = toolById(id.trim());
                if (t == null) continue;
                Button b = chip(t[1], false);
                b.setOnClickListener(v -> openTool(t[0]));
                rr.addView(b);
            }
            content.addView(hscroll(rr));
        }
        if (sessions.length() > 0) {
            JSONObject last = sessions.optJSONObject(0);
            if (last != null && last.optJSONArray("messages") != null
                    && last.optJSONArray("messages").length() > 0) {
                Button cont = chip(tr("继续上次对话：", "Continue: ")
                        + last.optString("title", tr("对话", "Chat")), false);
                cont.setOnClickListener(v -> { currentSession = 0; showTab(1); });
                content.addView(cont);
            }
        }
    }

    View statCard(String label, String value) {
        LinearLayout c = card();
        c.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.setGravity(Gravity.CENTER);
        TextView v = tv(value, 24, BLUE, true);
        v.setGravity(Gravity.CENTER);
        c.addView(v);
        TextView l = tv(label, 12, MUTED, false);
        l.setGravity(Gravity.CENTER);
        c.addView(l);
        return c;
    }

    // ------------------------------------------------------------ tools registry
    static final String[][] TOOLS = {
            {"write", "✎ 写作工具箱", "写作", "作文/文案/邮件/祝福/请假条/简历/周报/演讲稿/小红书文案"},
            {"name", "✿ AI 起名", "生活", "宝宝/店铺/宠物起名，附寓意"},
            {"recipe", "🍳 菜谱推荐", "生活", "按食材匹配家常菜"},
            {"word", "🃏 单词卡", "学习", "翻卡背单词"},
            {"math", "➗ 口算练习", "学习", "随机出题，即时判分"},
            {"poem", "📜 古诗背诵", "学习", "公版古诗卡，可遮挡背诵"},
            {"translate", "🌐 多语言翻译", "学习", "免费词典基础翻译 · 高级模型 8 种语言互译"},
            {"mistakes", "📕 错题整理", "学习", "错题模板，一键整理"},
            {"travel", "🧳 旅行行程表", "生活", "按天数/预算/偏好排程"},
            {"shopping", "🛒 购物清单", "生活", "按场景智能生成清单"},
            {"anniversary", "🎂 纪念日", "生活", "倒数/正数天数"},
            {"unit", "📐 单位换算", "生活", "长度/重量/温度等"},
            {"bmi", "⚖ BMI 计算", "生活", "身高体重指数"},
            {"weather", "☀ 天气查询", "生活", "定位城市实时天气"},
            {"exchange", "💱 汇率换算", "生活", "主要货币换算"},
            {"almanac", "🧧 今日宜忌", "生活", "原创趣味黄历（娱乐）"},
            {"phonebook", "☎ 常用号码", "生活", "快递/应急常用号码簿"},
            {"todo", "✓ 待办清单", "效率", "添加/勾选/删除"},
            {"pomodoro", "⏱ 番茄专注", "效率", "25分钟专注计时"},
            {"meeting", "📝 会议纪要", "效率", "纪要模板生成"},
            {"texttools", "🔤 文本工具", "效率", "字数/去重/大小写"},
            {"password", "🔑 密码生成", "效率", "本地生成强密码"},
            {"code", "💻 代码专区", "编程", "生成/解释/找bug/注释/语言互译"},
            {"codetools", "🧰 代码工具", "编程", "JSON/正则/Base64/时间戳/颜色/哈希/UUID/Cron"},
            {"jsrun", "▶ JS 运行器", "编程", "沙箱运行你自己的 JavaScript"},
            {"automation", "🤖 自动化中心", "效率", "工作流模板/批量处理/定时提醒"},
            {"apitest", "🔌 API 测试", "编程", "简易接口测试工具"},
            {"phone", "📱 手机操控", "效率", "快捷操控/语音指令/无障碍手势（安卓专属）"},
            {"daily", "☀ 每日话题", "生活", "原创话题库，每天一个好问题"},
            {"studyplan", "🎯 学习路径计划", "学习", "按科目/周数/每日时长排计划"},
            {"fitness", "🏃 健身计划", "生活", "按目标/天数生成周计划"},
            {"mealweek", "🍱 食谱周计划", "生活", "一周三餐安排+采购提示"},
            {"resume", "📄 简历优化", "写作", "量化成果/结构/改写框架"},
            {"interview", "🎤 面试模拟", "效率", "题库练习+AI 面试官追问"},
            {"debate", "⚖ 辩论练习", "学习", "客观呈现多方观点对练"},
            {"reading", "📚 读书笔记", "学习", "结构化笔记模板"},
            {"ledger", "🧾 记账本", "效率", "本地记账/分类统计"},
            {"habit", "✅ 习惯打卡", "效率", "每日打卡/连续天数"},
            {"countdown", "⏳ 倒数日", "生活", "重要日子倒计时"},
            {"focuschart", "📊 专注统计", "效率", "近7天专注柱状图"},
            {"memory", "🧠 长期记忆", "效率", "本地记忆增删/开关/注入"},
            {"agentplan", "🗂 任务规划", "效率", "目标拆解为可勾选清单（智能体）"},
            {"chart", "📊 图表生成", "效率", "柱状/折线/饼图，本地绘制"},
            {"mindmap", "🧭 思维导图", "学习", "主题+分支生成文本树"},
            {"websearch", "🔎 联网搜索", "效率", "打开搜索链接/自备搜索 API（诚实标注）"},
            {"media", "◈ 图片视频", "效率", "图片压缩/尺寸/格式、视频预览抽帧、字幕文本处理"},
            {"profile", "◉ 用户画像", "效率", "记忆汇总、回复风格与自定义指令"},
    };

    String[] toolById(String id) {
        for (String[] t : TOOLS) if (t[0].equals(id)) return t;
        return null;
    }

    boolean isFav(String id) {
        return ("," + prefs.getString("fav_tools", "") + ",").contains("," + id + ",");
    }

    void toggleFav(String id) {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        for (String s : prefs.getString("fav_tools", "").split(",")) if (!s.isEmpty()) set.add(s);
        if (set.contains(id)) set.remove(id); else set.add(id);
        prefs.edit().putString("fav_tools", String.join(",", set)).apply();
    }

    void markRecent(String id) {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        set.add(id);
        for (String s : prefs.getString("recent_tools", "").split(",")) if (!s.isEmpty()) set.add(s);
        java.util.List<String> list = new ArrayList<>(set);
        if (list.size() > 6) list = list.subList(0, 6);
        prefs.edit().putString("recent_tools", String.join(",", list)).apply();
    }

    void pageCreate() {
        content.addView(tv(tr("工具箱", "Toolbox"), 20, TEXT, true));
        content.addView(tv(tr("内容丰富，界面简洁：分类收纳、搜索直达，本地工具免 Key 打开就能用。点 ♡ 收藏置顶。",
                "Plenty inside, kept simple: browse by category or search. Local tools need no key. Tap ♡ to pin favorites."),
                13, MUTED, false));
        EditText search = input(tr("🔍 搜索工具，如：菜谱、周报、密码", "🔍 Search tools"), false);
        content.addView(search);
        LinearLayout cats = row();
        for (String cat : new String[]{"全部", "收藏", "写作", "学习", "生活", "效率", "编程"}) {
            Button c = chip(cat, cat.equals(toolCategory));
            c.setOnClickListener(v -> { toolCategory = cat; showTab(2); });
            cats.addView(c);
        }
        content.addView(hscroll(cats));
        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(listBox);
        Runnable render = () -> {
            listBox.removeAllViews();
            String q = search.getText().toString().trim();
            int shown = 0;
            // 全部页顶部：收藏置顶 + 最近使用（搜索时不显示，避免干扰直达）
            if (q.isEmpty() && "全部".equals(toolCategory)) {
                java.util.List<String[]> pinned = new ArrayList<>();
                for (String[] t : TOOLS) if (isFav(t[0])) pinned.add(t);
                if (!pinned.isEmpty()) {
                    listBox.addView(tv(tr("♥ 收藏置顶", "♥ Pinned favorites"), 15, TEXT, true));
                    LinearLayout pr2 = row();
                    for (String[] t : pinned) {
                        Button b = chip(t[1], true);
                        b.setOnClickListener(v -> openTool(t[0]));
                        pr2.addView(b);
                    }
                    listBox.addView(hscroll(pr2));
                }
                String recent = prefs.getString("recent_tools", "");
                if (!recent.isEmpty()) {
                    listBox.addView(tv(tr("最近使用", "Recently Used"), 15, TEXT, true));
                    LinearLayout rr = row();
                    for (String id : recent.split(",")) {
                        String[] t = toolById(id.trim());
                        if (t == null) continue;
                        Button b = chip(t[1], false);
                        b.setOnClickListener(v -> openTool(t[0]));
                        rr.addView(b);
                    }
                    listBox.addView(hscroll(rr));
                }
                Button ideas = chip(tr("◎ 灵感与提示词库 →", "◎ Ideas & prompts →"), false);
                ideas.setOnClickListener(v -> showTab(3));
                listBox.addView(ideas);
            }
            for (String[] t : TOOLS) {
                if (!q.isEmpty() && !(t[1] + t[2] + t[3]).contains(q)) continue;
                if (q.isEmpty()) {
                    if ("收藏".equals(toolCategory) && !isFav(t[0])) continue;
                    if (!"全部".equals(toolCategory) && !"收藏".equals(toolCategory)
                            && !t[2].equals(toolCategory)) continue;
                }
                shown++;
                LinearLayout c = card();
                LinearLayout head = row();
                head.addView(tv(t[1], 16, TEXT, true));
                Button fav = chip(isFav(t[0]) ? "♥" : "♡", false);
                fav.setContentDescription("收藏" + t[1]);
                fav.setOnClickListener(v -> { toggleFav(t[0]); showTab(2); });
                head.addView(fav);
                c.addView(head);
                c.addView(tv(t[3], 13, MUTED, false));
                c.setOnClickListener(v -> openTool(t[0]));
                listBox.addView(c);
            }
            if (shown == 0) {
                LinearLayout empty = card();
                empty.addView(tv("这里空空如也 ◆", 16, TEXT, true));
                empty.addView(tv("换个关键词试试，或去「全部」逛逛。", 13, MUTED, false));
                listBox.addView(empty);
            }
        };
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence cs, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence cs, int a, int b, int c) { render.run(); }
            @Override public void afterTextChanged(android.text.Editable e) { }
        });
        render.run();
    }

    void openTool(String id) {
        markRecent(id);
        tab = 2;
        buildNav();
        content.removeAllViews();
        String[] t = toolById(id);
        LinearLayout head = row();
        Button back = chip(tr("← 返回", "← Back"), false);
        back.setOnClickListener(v -> showTab(2));
        head.addView(back);
        head.addView(tv(t == null ? "工具" : t[1], 19, TEXT, true));
        content.addView(head);
        if (t != null) {
            content.addView(tv(t[3] + "。示例：" + toolExample(id), 13, MUTED, false));
        }
        switch (id) {
            case "write": toolWrite(); break;
            case "name": toolName(); break;
            case "recipe": toolRecipe(); break;
            case "word": toolWord(); break;
            case "math": toolMath(); break;
            case "poem": toolPoem(); break;
            case "translate": toolTranslate(); break;
            case "mistakes": toolTemplate("错题整理",
                    new String[]{"科目", "题目", "我的错误", "正确思路"},
                    f -> "【错题整理】\n科目：" + f[0] + "\n题目：" + f[1]
                            + "\n我的错误：" + f[2] + "\n正确思路：" + f[3]
                            + "\n复盘：这类题的关键是先审题、再列式、最后检查单位与范围。下次遇到同类题，先想想这道题的坑在哪里。"); break;
            case "travel": toolPlan("旅行行程表",
                    new String[]{"目的地", "天数（如 3）", "预算（如 3000元/适中）", "偏好（如 美食/亲子/自然）"},
                    f -> ContentCore.travelItinerary(f[0], f[1], f[2], f[3])); break;
            case "shopping": toolShopping(); break;
            case "anniversary": toolAnniversary(); break;
            case "unit": toolUnit(); break;
            case "bmi": toolBmi(); break;
            case "weather": toolWeather(); break;
            case "exchange": toolExchange(); break;
            case "almanac": toolAlmanac(); break;
            case "phonebook": toolPhonebook(); break;
            case "todo": toolTodo(); break;
            case "pomodoro": toolPomodoro(); break;
            case "meeting": toolTemplate("会议纪要",
                    new String[]{"会议主题", "参会人", "讨论要点（每行一条）"},
                    f -> "【会议纪要】" + f[0] + "\n参会人：" + f[1]
                            + "\n\n讨论要点：\n" + f[2]
                            + "\n\n结论与待办：\n1. （负责人/截止时间）\n2. （负责人/截止时间）\n下次会议：待定"); break;
            case "texttools": toolTextTools(); break;
            case "password": toolPassword(); break;
            case "code": toolCode(); break;
            case "codetools": toolCodeTools(); break;
            case "jsrun": toolJsRun(); break;
            case "automation": toolAutomation(); break;
            case "apitest": toolApiTest(); break;
            case "phone": toolPhone(); break;
            case "daily": toolDaily(); break;
            case "studyplan": toolPlan("学习路径计划",
                    new String[]{"科目/技能（如 英语/钢琴/编程）", "当前水平（如 零基础）",
                            "周期周数（如 4）", "每天分钟数（如 30）"},
                    f -> ContentCore.studyPlan(f[0], f[1], f[2], f[3])); break;
            case "fitness": toolPlan("健身计划",
                    new String[]{"目标（如 减脂/增肌/保持健康）", "每周天数（如 3）",
                            "每次分钟数（如 30）", "器械（如 无器械/哑铃）"},
                    f -> ContentCore.fitnessPlan(f[0], f[1], f[2], f[3])); break;
            case "mealweek": toolPlan("食谱周计划",
                    new String[]{"偏好（如 家常均衡/少油/素食）", "人数（如 2）"},
                    f -> ContentCore.mealWeekPlan(f[0], f[1])); break;
            case "resume": toolPlan("简历优化",
                    new String[]{"目标岗位", "你的经历素材（可多行粘贴）"},
                    f -> ContentCore.resumeAdvice(f[0], f[1])); break;
            case "interview": toolInterview(); break;
            case "debate": toolDebate(); break;
            case "reading": toolPlan("读书笔记模板",
                    new String[]{"书名", "作者"},
                    f -> ContentCore.readingNoteTemplate(f[0], f[1])); break;
            case "ledger": toolLedger(); break;
            case "habit": toolHabit(); break;
            case "countdown": toolCountdown(); break;
            case "focuschart": toolFocusChart(); break;
            case "memory": pageMemory(); break;
            case "agentplan": toolAgentPlan(); break;
            case "chart": toolChart(); break;
            case "mindmap": toolMindmap(); break;
            case "websearch": toolWebSearch(); break;
            case "media": toolMedia(); break;
            case "profile": pageProfile(); break;
            default: content.addView(tv("工具开发中", 15, MUTED, false));
        }
    }

    String toolExample(String id) {
        switch (id) {
            case "write": return "主题填「我的妈妈」，生成一篇作文";
            case "recipe": return "食材填「鸡蛋 土豆」，推荐家常菜";
            case "code": return "描述「用 Python 读取 CSV 并统计行数」";
            case "codetools": return "粘贴 JSON 一键格式化校验";
            case "jsrun": return "console.log(1+2) 立即看输出";
            case "automation": return "点「晨间简报」一键生成";
            case "phone": return "输入「手电筒打开」或「打开微信」";
            case "weather": return "自动定位显示今日天气";
            case "name": return "姓氏填「李」，风格填「文艺」";
            case "todo": return "添加「下午三点开会」";
            case "media": return "选一张图压缩，或粘贴 SRT 字幕提取对白";
            default: return "按提示填写，点生成即可";
        }
    }

    TextView resultBox() {
        TextView r = tv("", 15, TEXT, false);
        r.setTextIsSelectable(true);
        r.setBackground(round(CARD, 18));
        r.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, dp(8));
        r.setLayoutParams(lp);
        return r;
    }

    void addCopyShare(LinearLayout parent, TextView result) {
        LinearLayout r = row();
        Button copy = chip("复制结果", false);
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("arden", result.getText()));
            toast("已复制");
        });
        r.addView(copy);
        Button share = chip("分享", false);
        share.setOnClickListener(v -> {
            Intent it = new Intent(Intent.ACTION_SEND);
            it.setType("text/plain");
            it.putExtra(Intent.EXTRA_TEXT, result.getText().toString());
            startActivity(Intent.createChooser(it, "分享"));
        });
        r.addView(share);
        parent.addView(r);
    }

    /** 高级模型已接通时用云端；免费模型模式下用本地版。拦截统一一句。 */
    void aiOrLocal(String prompt, String localFallback, TextView result) {
        Moderation.Hit hit = checkModeration(prompt);
        if (hit != null) {
            logModeration("输入", hit);
            result.setText(Texts.REFUSAL);
            return;
        }
        if (useFreeModel() || !hasKey()) { result.setText(safeDisplay(localFallback)); return; }
        result.setText("Arden 创作中… ◆");
        List<AiClient.Msg> h = new ArrayList<>();
        h.add(new AiClient.Msg("user", prompt));
        askAi("你是 Arden 智能助手，输出简洁、实用、排版清晰的内容。", h,
                reply -> result.setText(reply),
                err -> result.setText(Texts.REFUSAL.equals(err) ? err
                        : safeDisplay(localFallback) + "\n\n（AI 调用失败：" + err + "，已显示本地版）"));
    }

    void toolSimpleAi(String hint, String promptPrefix, String noKeyText) {
        EditText in = input(hint, true);
        content.addView(in);
        TextView result = resultBox();
        Button go = btn("开始 ◆", true);
        go.setOnClickListener(v -> {
            String text = in.getText().toString().trim();
            if (text.isEmpty()) { toast("先输入内容"); return; }
            aiOrLocal(promptPrefix + text, noKeyText, result);
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    interface TemplateFn { String build(String[] fields); }

    void toolTemplate(String title, String[] fields, TemplateFn fn) {
        EditText[] inputs = new EditText[fields.length];
        for (int i = 0; i < fields.length; i++) {
            inputs[i] = input(fields[i], i == fields.length - 1);
            content.addView(inputs[i]);
        }
        TextView result = resultBox();
        Button go = btn("生成 ◆", true);
        go.setOnClickListener(v -> {
            String[] vals = new String[fields.length];
            for (int i = 0; i < fields.length; i++) {
                vals[i] = inputs[i].getText().toString().trim();
                if (vals[i].isEmpty()) vals[i] = "（待填写）";
            }
            String local = fn.build(vals);
            aiOrLocal("请根据以下信息生成一份完善的" + title + "，可参考模板结构：\n" + local,
                    local, result);
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    // ------------------------------------------------------------ individual tools
    void toolWrite() {
        String[] types = {"作文", "文案", "邮件", "祝福语", "请假条", "简历要点", "周报", "演讲稿", "小红书文案"};
        final String[] selected = {"作文"};
        LinearLayout chips = row();
        for (String t : types) {
            Button c = chip(t, t.equals(selected[0]));
            c.setOnClickListener(v -> { selected[0] = t; openTool("write"); });
            chips.addView(c);
        }
        content.addView(hscroll(chips));
        EditText topic = input("主题/要点，如：我的妈妈 / 新店开业 / 本周完成登录功能", true);
        content.addView(topic);
        TextView result = resultBox();
        Button go = btn("开始创作 ◆", true);
        go.setOnClickListener(v -> {
            String t = topic.getText().toString().trim();
            if (t.isEmpty()) { toast("先写主题"); return; }
            String local = localWrite(selected[0], t);
            aiOrLocal("请写一篇" + selected[0] + "，主题/要点：" + t + "。要求结构清晰、语言自然、适合直接使用。",
                    local, result);
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    String localWrite(String type, String t) {
        switch (type) {
            case "请假条":
                return "请假条\n\n尊敬的老师/领导：\n因" + t + "，我需要请假一天，望批准。期间我会保持电话畅通，回来后及时补上落下的工作/课程。\n\n此致\n敬礼\n请假人：____\n日期：____";
            case "简历要点":
                return "简历要点（围绕「" + t + "」）\n• 核心技能：提炼与岗位最相关的3-5项，写清熟练程度\n• 项目经历：背景—行动—结果，用数字说话\n• 工作/学习经历：按时间倒序，突出成果\n• 自我评价：一句话定位 + 一句优势\n提示：把「" + t + "」拆成可量化的成果写进去。";
            case "周报":
                return "本周周报\n\n一、本周完成\n• " + t + "\n• 其他常规事项推进\n\n二、遇到的问题\n• （问题与需要的支持）\n\n三、下周计划\n• 延续本周重点，明确交付时间\n• 提前同步风险与依赖";
            case "演讲稿":
                return "《" + t + "》演讲稿\n\n各位朋友，大家好！\n今天我想和大家聊聊「" + t + "」。\n首先，它离我们的生活并不遥远……（举一个身边的例子）\n其次，我们可以从三件小事做起：第一，……第二，……第三，……\n最后，愿我们都能在「" + t + "」这件事上，找到属于自己的答案。谢谢大家！";
            case "小红书文案":
                return "✨ " + t + "｜亲测好用分享\n\n姐妹们/朋友们，今天必须安利一下「" + t + "」！\n✅ 亮点一：简单好上手\n✅ 亮点二：性价比高\n✅ 亮点三：颜值在线\n📌 小贴士：记得提前准备，效果翻倍\n#好物分享 #日常记录 #生活小确幸";
            default:
                return Texts.localWriting(type, t);
        }
    }

    void toolName() {
        EditText surname = input("姓氏或关键词，如：李 / 咖啡馆 / 小猫", false);
        content.addView(surname);
        EditText style = input("风格，如：男孩、文艺、霸气（可留空）", false);
        content.addView(style);
        TextView result = resultBox();
        Button go = btn("开始起名 ◆", true);
        go.setOnClickListener(v -> {
            String s = surname.getText().toString().trim();
            StringBuilder sb = new StringBuilder("为你精选的名字：\n\n");
            java.util.List<Integer> idx = new ArrayList<>();
            while (idx.size() < 6) {
                int i = random.nextInt(Texts.NAME_POOL.length);
                if (!idx.contains(i)) idx.add(i);
            }
            for (int i : idx) {
                sb.append("• ").append(s).append(Texts.NAME_POOL[i][0])
                        .append(" —— ").append(Texts.NAME_POOL[i][1]).append("\n");
            }
            aiOrLocal("请为「" + s + "」起名，风格：" + style.getText()
                    + "，给出8个候选并解释寓意与读音。", sb.toString(), result);
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    void toolRecipe() {
        EditText ing = input("你手边的食材，如：鸡蛋 土豆", false);
        content.addView(ing);
        TextView result = resultBox();
        Button go = btn("推荐菜谱 ◆", true);
        go.setOnClickListener(v -> {
            String q = ing.getText().toString().trim();
            StringBuilder sb = new StringBuilder();
            for (String[] r : Texts.RECIPES) {
                boolean hit = q.isEmpty();
                for (String part : q.split("\\s+")) if (!part.isEmpty() && r[1].contains(part)) hit = true;
                if (hit) sb.append("🍳 ").append(r[0]).append("\n食材：").append(r[1])
                        .append("\n做法：").append(r[2]).append("\n\n");
            }
            if (sb.length() == 0) sb.append("本地菜谱库暂未匹配到，试试输入：鸡蛋、土豆、豆腐、鸡翅…");
            aiOrLocal("我手边有食材：" + q + "，请推荐2-3道家常菜，写清用料与步骤。",
                    sb.toString().trim(), result);
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    void toolWord() {
        String[] w = Texts.WORDS[wordIndex % Texts.WORDS.length];
        LinearLayout c = card();
        c.setGravity(Gravity.CENTER);
        TextView word = tv(w[0], 34, TEXT, true);
        word.setGravity(Gravity.CENTER);
        c.addView(word);
        TextView sub = tv(wordFlipped ? w[1] + "  " + w[2] + "\n" + w[3] : "点下方按钮查看释义", 15, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub);
        content.addView(c);
        LinearLayout r = row();
        Button flip = btn(wordFlipped ? "遮住" : "看释义", true);
        flip.setOnClickListener(v -> { wordFlipped = !wordFlipped; openTool("word"); });
        r.addView(flip);
        Button next = btn("下一个 →", false);
        next.setOnClickListener(v -> { wordIndex++; wordFlipped = false; openTool("word"); });
        r.addView(next);
        Button speak = btn("朗读", false);
        speak.setOnClickListener(v -> speakText(w[0] + ". " + w[3]));
        r.addView(speak);
        content.addView(r);
    }

    void toolMath() {
        mathA = 3 + random.nextInt(48);
        mathB = 3 + random.nextInt(48);
        mathOp = random.nextInt(3);
        String sym = mathOp == 0 ? "+" : mathOp == 1 ? "−" : "×";
        if (mathOp == 1 && mathB > mathA) { int tmp = mathA; mathA = mathB; mathB = tmp; }
        if (mathOp == 2) { mathA = 3 + random.nextInt(9); mathB = 3 + random.nextInt(9); }
        LinearLayout c = card();
        TextView q = tv(mathA + " " + sym + " " + mathB + " = ?", 32, TEXT, true);
        q.setGravity(Gravity.CENTER);
        c.addView(q);
        content.addView(c);
        EditText ans = input("你的答案", false);
        ans.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        content.addView(ans);
        TextView result = resultBox();
        LinearLayout r = row();
        Button check = btn("判分", true);
        check.setOnClickListener(v -> {
            int correct = mathOp == 0 ? mathA + mathB : mathOp == 1 ? mathA - mathB : mathA * mathB;
            String a = ans.getText().toString().trim();
            result.setText(a.equals(String.valueOf(correct))
                    ? "🎉 答对啦！继续下一题吧。" : "差一点，正确答案是 " + correct + "，再试一题。");
        });
        r.addView(check);
        Button next = btn("换一题", false);
        next.setOnClickListener(v -> openTool("math"));
        r.addView(next);
        content.addView(r);
        content.addView(result);
    }

    void toolPoem() {
        int idx = prefs.getInt("poem_idx", 0) % Texts.POEMS.length;
        String[] p = Texts.POEMS[idx];
        boolean hide = prefs.getBoolean("poem_hide", false);
        LinearLayout c = card();
        TextView title = tv(p[0] + " · " + p[1], 20, TEXT, true);
        title.setGravity(Gravity.CENTER);
        c.addView(title);
        String body = hide ? p[2].replaceAll("[\\u4e00-\\u9fa5]", "＿") : p[2];
        TextView lines = tv(body, 17, TEXT, false);
        lines.setGravity(Gravity.CENTER);
        c.addView(lines);
        content.addView(c);
        LinearLayout r = row();
        Button toggle = btn(hide ? "显示原文" : "遮挡背诵", true);
        toggle.setOnClickListener(v -> {
            prefs.edit().putBoolean("poem_hide", !hide).apply();
            openTool("poem");
        });
        r.addView(toggle);
        Button next = btn("下一首 →", false);
        next.setOnClickListener(v -> {
            prefs.edit().putInt("poem_idx", idx + 1).putBoolean("poem_hide", false).apply();
            openTool("poem");
        });
        r.addView(next);
        Button speak = btn("朗读", false);
        speak.setOnClickListener(v -> speakText(p[0] + "，" + p[1] + "。" + p[2]));
        r.addView(speak);
        content.addView(r);
    }

    void toolShopping() {
        String[] scenes = {"日常买菜", "火锅聚餐", "宝宝用品", "搬家入住", "旅行出行", "办公室补给"};
        LinearLayout chips = row();
        TextView result = resultBox();
        for (String scene : scenes) {
            Button c = chip(scene, false);
            c.setOnClickListener(v -> {
                String local;
                switch (scene) {
                    case "火锅聚餐": local = "火锅清单\n□ 火锅底料 □ 肥牛/羊肉卷 □ 毛肚 □ 虾滑 □ 豆腐 □ 金针菇 □ 青菜 □ 土豆片 □ 蘸料（香油/蒜泥/香菜）□ 饮料"; break;
                    case "宝宝用品": local = "宝宝用品清单\n□ 纸尿裤 □ 湿巾 □ 奶粉/辅食 □ 小衣服 □ 口水巾 □ 婴儿洗护 □ 体温计"; break;
                    case "搬家入住": local = "搬家入住清单\n□ 纸箱/胶带 □ 清洁用品 □ 床品 □ 洗漱用品 □ 厨房基础调料 □ 插线板 □ 垃圾袋"; break;
                    case "旅行出行": local = "旅行清单\n□ 证件 □ 充电器/充电宝 □ 换洗衣物 □ 洗漱包 □ 常用药 □ 雨伞 □ 零食与水"; break;
                    case "办公室补给": local = "办公室补给清单\n□ 打印纸 □ 笔/便签 □ 咖啡/茶 □ 纸巾 □ 垃圾袋 □ 零食"; break;
                    default: local = "日常买菜清单\n□ 蔬菜：青菜、番茄、土豆\n□ 肉蛋：鸡蛋、猪肉/鸡肉\n□ 主食：大米/面条\n□ 调料：葱姜蒜、酱油\n□ 水果：当季水果一份";
                }
                aiOrLocal("请为场景「" + scene + "」生成一份实用的购物清单，分类列出。",
                        local, result);
            });
            chips.addView(c);
        }
        content.addView(hscroll(chips));
        content.addView(result);
        addCopyShare(content, result);
    }

    void toolAnniversary() {
        EditText name = input("名称，如：妈妈生日 / 结婚纪念日", false);
        content.addView(name);
        EditText date = input("日期，格式 2026-12-25", false);
        content.addView(date);
        TextView result = resultBox();
        Button go = btn("计算 ◆", true);
        go.setOnClickListener(v -> {
            try {
                java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
                java.util.Date target = fmt.parse(date.getText().toString().trim());
                long days = (target.getTime() - System.currentTimeMillis()) / 86400000L;
                String n = name.getText().toString().trim();
                result.setText(days > 0 ? "🎂 距离「" + n + "」还有 " + days + " 天，提前准备小惊喜吧。"
                        : days == 0 ? "🎉 今天就是「" + n + "」，别忘了送上祝福！"
                        : "「" + n + "」已经过去 " + (-days) + " 天啦，时光珍贵。");
                prefs.edit().putString("anniversary", n + "|" + date.getText()).apply();
            } catch (Exception e) {
                result.setText("日期格式不对，请按 2026-12-25 填写。");
            }
        });
        content.addView(go);
        content.addView(result);
    }

    void toolUnit() {
        EditText val = input("数值，如：100", false);
        val.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        content.addView(val);
        TextView result = resultBox();
        Button go = btn("换算 ◆", true);
        go.setOnClickListener(v -> {
            try {
                double x = Double.parseDouble(val.getText().toString().trim());
                result.setText(String.format(Locale.CHINA,
                        "%.4g 公里 = %.4g 米 = %.4g 英里\n%.4g 千克 = %.4g 斤 = %.4g 磅\n%.4g ℃ = %.4g ℉\n%.4g 平方米 = %.4g 亩\n%.4g 升 = %.4g 毫升",
                        x, x * 1000, x * 0.621371, x, x * 2, x * 2.20462,
                        x, x * 9 / 5 + 32, x, x * 0.0015, x, x * 1000));
            } catch (Exception e) { result.setText("请输入数字"); }
        });
        content.addView(go);
        content.addView(result);
    }

    void toolBmi() {
        EditText h = input("身高（厘米），如：170", false);
        h.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        content.addView(h);
        EditText w = input("体重（千克），如：65", false);
        w.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        content.addView(w);
        TextView result = resultBox();
        Button go = btn("计算 BMI ◆", true);
        go.setOnClickListener(v -> {
            try {
                double hm = Double.parseDouble(h.getText().toString()) / 100.0;
                double kg = Double.parseDouble(w.getText().toString());
                double bmi = kg / (hm * hm);
                String level = bmi < 18.5 ? "偏瘦，多吃点营养的" : bmi < 24 ? "正常范围，保持得不错"
                        : bmi < 28 ? "偏胖，注意饮食与运动" : "肥胖，建议咨询医生制定计划";
                result.setText(String.format(Locale.CHINA, "你的 BMI 是 %.1f\n%s\n（仅供参考，不构成医疗建议）", bmi, level));
            } catch (Exception e) { result.setText("请正确填写身高体重"); }
        });
        content.addView(go);
        content.addView(result);
    }

    String httpGet(String url) throws Exception {
        java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        StringBuilder sb = new StringBuilder();
        try (java.io.BufferedReader br = new java.io.BufferedReader(
                new java.io.InputStreamReader(conn.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }

    void toolWeather() {
        TextView result = resultBox();
        result.setText("正在定位并查询天气… ◆");
        content.addView(result);
        Button refresh = btn("刷新天气", true);
        refresh.setOnClickListener(v -> openTool("weather"));
        content.addView(refresh);
        io.execute(() -> {
            try {
                JSONObject ip = new JSONObject(httpGet("https://ipwho.is/"));
                double lat = ip.optDouble("latitude", 39.9);
                double lon = ip.optDouble("longitude", 116.4);
                String city = ip.optString("city", "你所在的城市");
                JSONObject w = new JSONObject(httpGet("https://api.open-meteo.com/v1/forecast?latitude="
                        + lat + "&longitude=" + lon
                        + "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m"
                        + "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=3"));
                JSONObject cur = w.optJSONObject("current");
                JSONObject daily = w.optJSONObject("daily");
                StringBuilder sb = new StringBuilder();
                sb.append("📍 ").append(city).append("\n");
                if (cur != null) {
                    sb.append("当前 ").append(cur.optDouble("temperature_2m")).append("℃，湿度 ")
                            .append(cur.optInt("relative_humidity_2m")).append("%，风速 ")
                            .append(cur.optDouble("wind_speed_10m")).append(" km/h\n")
                            .append(weatherDesc(cur.optInt("weather_code"))).append("\n\n未来三天：\n");
                }
                if (daily != null) {
                    JSONArray dates = daily.optJSONArray("time");
                    JSONArray maxs = daily.optJSONArray("temperature_2m_max");
                    JSONArray mins = daily.optJSONArray("temperature_2m_min");
                    if (dates != null) for (int i = 0; i < dates.length(); i++) {
                        sb.append(dates.optString(i)).append("  ")
                                .append(mins == null ? "?" : mins.optDouble(i)).append(" ~ ")
                                .append(maxs == null ? "?" : maxs.optDouble(i)).append("℃\n");
                    }
                }
                sb.append("\n数据来源：Open-Meteo（免费公开接口）");
                String text = sb.toString();
                runOnUiThread(() -> result.setText(text));
            } catch (Exception e) {
                runOnUiThread(() -> result.setText("天气查询失败（网络或定位接口不可用）。\n小贴士：出门前看一眼窗外，带把伞总没错。点「刷新天气」重试。"));
            }
        });
    }

    String weatherDesc(int code) {
        if (code == 0) return "☀ 晴空万里";
        if (code <= 3) return "⛅ 多云";
        if (code == 45 || code == 48) return "🌫 有雾，注意出行安全";
        if (code >= 51 && code <= 67) return "🌧 有雨，记得带伞";
        if (code >= 71 && code <= 77) return "❄ 有雪，路面湿滑";
        if (code >= 80 && code <= 82) return "🌦 阵雨";
        if (code >= 95) return "⛈ 雷阵雨，尽量减少外出";
        return "天气平稳";
    }

    void toolExchange() {
        EditText amount = input("人民币金额，如：1000", false);
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        content.addView(amount);
        TextView result = resultBox();
        Button go = btn("换算 ◆", true);
        go.setOnClickListener(v -> {
            double cny;
            try { cny = Double.parseDouble(amount.getText().toString().trim()); }
            catch (Exception e) { result.setText("请输入金额"); return; }
            result.setText("查询汇率中…");
            io.execute(() -> {
                String[] names = {"USD 美元", "EUR 欧元", "JPY 日元", "GBP 英镑", "HKD 港币", "KRW 韩元"};
                String[] codes = {"USD", "EUR", "JPY", "GBP", "HKD", "KRW"};
                double[] fallback = {0.14, 0.13, 21.5, 0.11, 1.09, 193};
                StringBuilder sb = new StringBuilder();
                boolean live = false;
                try {
                    JSONObject json = new JSONObject(httpGet("https://open.er-api.com/v6/latest/CNY"));
                    JSONObject rates = json.optJSONObject("rates");
                    if (rates != null) {
                        live = true;
                        for (int i = 0; i < codes.length; i++) {
                            sb.append(String.format(Locale.CHINA, "¥%.2f ≈ %.2f %s\n",
                                    cny, cny * rates.optDouble(codes[i], fallback[i]), names[i]));
                        }
                    }
                } catch (Exception ignored) { }
                if (!live) {
                    for (int i = 0; i < codes.length; i++) {
                        sb.append(String.format(Locale.CHINA, "¥%.2f ≈ %.2f %s\n",
                                cny, cny * fallback[i], names[i]));
                    }
                    sb.append("\n（网络不可用，以上为静态参考汇率，可能已过期）");
                } else {
                    sb.append("\n汇率来源：open.er-api.com，仅供参考");
                }
                String text = sb.toString();
                runOnUiThread(() -> result.setText(text));
            });
        });
        content.addView(go);
        content.addView(result);
    }

    void toolAlmanac() {
        String[] yi = {"读书", "散步", "整理房间", "给家人打电话", "学习新技能", "早睡", "运动", "写日记", "喝茶", "晒太阳"};
        String[] ji = {"熬夜", "冲动消费", "久坐不动", "空腹喝咖啡", "拖延", "暴饮暴食", "生闷气", "刷手机到半夜"};
        long day = System.currentTimeMillis() / 86400000L;
        Random r = new Random(day);
        LinearLayout c = card();
        c.addView(tv("🧧 今日宜忌（原创趣味版）", 18, TEXT, true));
        c.addView(tv("宜：" + yi[r.nextInt(yi.length)] + "、" + yi[r.nextInt(yi.length)] + "、" + yi[r.nextInt(yi.length)], 16, GREEN, false));
        c.addView(tv("忌：" + ji[r.nextInt(ji.length)] + "、" + ji[r.nextInt(ji.length)], 16, Color.parseColor("#F87171"), false));
        c.addView(tv("纯属娱乐，开心就好。日子好不好，过的人说了算。", 12, MUTED, false));
        content.addView(c);
    }

    void toolPhonebook() {
        String[][] numbers = {
                {"报警", "110"}, {"火警", "119"}, {"急救", "120"}, {"交通事故", "122"},
                {"消费者投诉", "12315"}, {"政务服务", "12345"}, {"邮政客服", "11183"},
                {"顺丰速运", "95338"}, {"京东物流", "950616"}, {"中通快递", "95311"},
                {"圆通速递", "95554"}, {"韵达快递", "95546"}, {"申通快递", "95543"},
                {"中国移动", "10086"}, {"中国联通", "10010"}, {"中国电信", "10000"},
                {"国家电网", "95598"}, {"铁路客服", "12306"},
        };
        for (String[] n : numbers) {
            LinearLayout c = card();
            LinearLayout r = row();
            TextView name = tv(n[0], 15, TEXT, true);
            name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(name);
            r.addView(tv(n[1], 16, BLUE, true));
            c.addView(r);
            c.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("phone", n[1]));
                toast("已复制 " + n[1]);
            });
            content.addView(c);
        }
        content.addView(tv("点任意一条复制号码。号码为公开服务热线，如有变更以官方为准。", 12, MUTED, false));
    }

    JSONArray loadList(String key) {
        try { return new JSONArray(prefs.getString(key, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    void toolTodo() {
        EditText in = input("添加待办，如：下午三点开会", false);
        content.addView(in);
        Button add = btn("添加", true);
        add.setOnClickListener(v -> {
            String t = in.getText().toString().trim();
            if (t.isEmpty()) return;
            try {
                JSONArray arr = loadList("todos");
                arr.put(new JSONObject().put("t", t).put("done", false));
                prefs.edit().putString("todos", arr.toString()).apply();
            } catch (Exception ignored) { }
            openTool("todo");
        });
        content.addView(add);
        JSONArray arr = loadList("todos");
        if (arr.length() == 0) content.addView(tv("暂无待办，享受清闲时光 ◆", 14, MUTED, false));
        for (int i = 0; i < arr.length(); i++) {
            final int idx = i;
            JSONObject item = arr.optJSONObject(i);
            if (item == null) continue;
            boolean done = item.optBoolean("done");
            LinearLayout c = card();
            LinearLayout r = row();
            TextView label = tv((done ? "☑ " : "☐ ") + item.optString("t"), 15,
                    done ? MUTED : TEXT, false);
            label.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(label);
            Button del = chip("删除", false);
            del.setOnClickListener(v -> {
                JSONArray a2 = loadList("todos");
                a2.remove(idx);
                prefs.edit().putString("todos", a2.toString()).apply();
                openTool("todo");
            });
            r.addView(del);
            c.addView(r);
            c.setOnClickListener(v -> {
                try {
                    JSONArray a2 = loadList("todos");
                    JSONObject it = a2.optJSONObject(idx);
                    if (it != null) it.put("done", !it.optBoolean("done"));
                    prefs.edit().putString("todos", a2.toString()).apply();
                } catch (Exception ignored) { }
                openTool("todo");
            });
            content.addView(c);
        }
    }

    void toolPomodoro() {
        TextView clock = tv("25:00", 56, TEXT, true);
        clock.setGravity(Gravity.CENTER);
        content.addView(clock);
        content.addView(tv("专注 25 分钟，休息 5 分钟。手机放远一点，世界等你回来。", 13, MUTED, false));
        LinearLayout r = row();
        Button start = btn("开始专注", true);
        Button stop = btn("停止", false);
        r.addView(start);
        r.addView(stop);
        content.addView(r);
        final Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            if (!pomoRunning) return;
            pomoLeft--;
            if (pomoLeft <= 0) {
                pomoRunning = false;
                clock.setText("完成 🎉");
                prefs.edit().putInt("focus_minutes", prefs.getInt("focus_minutes", 0) + 25).apply();
                recordFocusToday(25);
                toast("专注完成，休息一下吧");
                speakText("专注完成，休息一下吧");
                return;
            }
            clock.setText(String.format(Locale.CHINA, "%02d:%02d", pomoLeft / 60, pomoLeft % 60));
            handler.postDelayed(tick[0], 1000);
        };
        start.setOnClickListener(v -> {
            if (pomoRunning) return;
            pomoLeft = 25 * 60;
            pomoRunning = true;
            clock.setText("25:00");
            handler.postDelayed(tick[0], 1000);
        });
        stop.setOnClickListener(v -> {
            pomoRunning = false;
            clock.setText("25:00");
        });
    }

    void toolTextTools() {
        EditText in = input("粘贴文本…", true);
        content.addView(in);
        TextView result = resultBox();
        LinearLayout r = row();
        Button count = chip("字数统计", false);
        count.setOnClickListener(v -> {
            String t = in.getText().toString();
            int lines = t.isEmpty() ? 0 : t.split("\n").length;
            result.setText("总字符：" + t.length() + "\n不含空格：" + t.replaceAll("\\s", "").length()
                    + "\n行数：" + lines + "\n中文字符：" + t.replaceAll("[^\\u4e00-\\u9fa5]", "").length());
        });
        r.addView(count);
        Button dedupe = chip("按行去重", false);
        dedupe.setOnClickListener(v -> {
            java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
            for (String line : in.getText().toString().split("\n")) set.add(line);
            result.setText(String.join("\n", set));
        });
        r.addView(dedupe);
        Button upper = chip("转大写", false);
        upper.setOnClickListener(v -> result.setText(in.getText().toString().toUpperCase(Locale.ROOT)));
        r.addView(upper);
        Button lower = chip("转小写", false);
        lower.setOnClickListener(v -> result.setText(in.getText().toString().toLowerCase(Locale.ROOT)));
        r.addView(lower);
        content.addView(hscroll(r));
        content.addView(result);
        addCopyShare(content, result);
    }

    void toolPassword() {
        EditText len = input("长度（8-32），默认16", false);
        len.setInputType(InputType.TYPE_CLASS_NUMBER);
        content.addView(len);
        TextView result = resultBox();
        Button go = btn("生成强密码 ◆", true);
        go.setOnClickListener(v -> {
            int n = 16;
            try { n = Integer.parseInt(len.getText().toString().trim()); } catch (Exception ignored) { }
            n = Math.max(8, Math.min(32, n));
            String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#$%^&*";
            java.security.SecureRandom sr = new java.security.SecureRandom();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < n; i++) sb.append(chars.charAt(sr.nextInt(chars.length())));
            result.setText(sb.toString() + "\n\n本地生成，不上传。请妥善保存，不要重复使用。");
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    // ------------------------------------------------------------ code & automation
    String extractCode(String text) {
        return MarkdownCore.extractCode(text);
    }

    void regenerate() {
try {
JSONArray ms = curSession().optJSONArray("messages");
if (ms == null || ms.length() == 0) { toast("还没有可重新生成的内容"); return;}
int lastAssistant = -1;
for (int i = ms.length() - 1; i >= 0; i--) {
JSONObject m = ms.optJSONObject(i);
if (m!= null && "assistant".equals(m.optString("r"))) {
lastAssistant = i; break;
}
}
if (lastAssistant >= 0) { regenerateAt(lastAssistant); return;}
toast("还没有回复可重新生成");
} catch (Exception e) { toast("重新生成失败");}
}

    /** 多文件导入（v3.0）：txt/md/csv/json 文本分析，pdf 基础提取。 */
    void importFile() {
        try {
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.setType("*/*");
            it.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            it.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "text/*", "application/json", "application/pdf", "image/*"});
            it.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(it, 43);
        } catch (Exception e) { toast("无法打开文件选择器"); }
    }

    String displayName(android.net.Uri uri) {
        String name = "";
        try (android.database.Cursor c = getContentResolver().query(
                uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = c.getString(idx);
            }
        } catch (Exception ignored) { }
        if (name == null || name.isEmpty()) {
            name = uri.getLastPathSegment();
            if (name == null) name = "文件";
        }
        return name;
    }

    byte[] readAllBytes(android.net.Uri uri, int maxBytes) throws Exception {
        try (java.io.InputStream in = getContentResolver().openInputStream(uri);
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while (in != null && (n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > maxBytes) break;
            }
            return out.toByteArray();
        }
    }

    void handleImportedFiles(java.util.List<android.net.Uri> uris) {
        toast(tr("正在读取文件…", "Reading files…"));
        io.execute(() -> {
            int added = 0;
            StringBuilder notes = new StringBuilder();
            for (android.net.Uri uri : uris) {
                try {
                    String name = displayName(uri);
                    String mime = getContentResolver().getType(uri);
                    String kind = FileCore.kindOf(name, mime);
                    if ("image".equals(kind)) {
                        runOnUiThread(() -> handlePickedImage(uri));
                        continue;
                    }
                    if ("other".equals(kind)) {
                        notes.append("\n「").append(name)
                                .append("」格式暂不支持（支持 txt/md/csv/json/pdf/图片）");
                        continue;
                    }
                    String content;
                    if ("pdf".equals(kind)) {
                        content = FileCore.extractPdfText(readAllBytes(uri, 4_000_000));
                        if (content.isEmpty()) {
                            notes.append("\n「").append(name)
                                    .append("」是 PDF，但未能提取文本（扫描件或压缩流），请贴文本或截图后用高级视觉模型。");
                            continue;
                        }
                    } else {
                        content = new String(readAllBytes(uri, 2_000_000),
                                java.nio.charset.StandardCharsets.UTF_8);
                    }
                    String summary = FileCore.summarize(name, kind, content);
                    String part = summary + "\n" + FileCore.truncate(content);
                    synchronized (pendingFiles) {
                        pendingFiles.add(new String[]{name, part});
                    }
                    added++;
                } catch (Exception e) {
                    notes.append("\n文件读取失败：").append(e.getMessage());
                }
            }
            int finalAdded = added;
            String finalNotes = notes.toString();
            runOnUiThread(() -> {
                showTab(1);
                toast(finalAdded > 0
                        ? tr("已添加 " + finalAdded + " 个文件，输入问题后发送分析",
                                finalAdded + " file(s) attached; ask and send")
                        : tr("没有可添加的文件", "No files added"));
                if (!finalNotes.isEmpty()) {
                    new AlertDialog.Builder(this)
                            .setTitle(tr("文件导入说明", "Import notes"))
                            .setMessage(finalNotes.trim())
                            .setPositiveButton(tr("知道了", "OK"), null)
                            .show();
                }
            });
        });
    }

    /** 相册选图：缩略图预览 + 压缩后 base64（视觉 API 发送用）。 */
    void handlePickedImage(android.net.Uri uri) {
        io.execute(() -> {
            try {
                String name = displayName(uri);
                android.graphics.Bitmap bmp = decodeSampled(uri, 2048);
                if (bmp == null) throw new Exception("图片解码失败");
                int maxSide = 1024;
                float scale = Math.min(1f, (float) maxSide
                        / Math.max(bmp.getWidth(), bmp.getHeight()));
                android.graphics.Bitmap scaled = scale < 1f
                        ? android.graphics.Bitmap.createScaledBitmap(bmp,
                                Math.round(bmp.getWidth() * scale),
                                Math.round(bmp.getHeight() * scale), true)
                        : bmp;
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out);
                String b64 = android.util.Base64.encodeToString(
                        out.toByteArray(), android.util.Base64.NO_WRAP);
                android.graphics.Bitmap thumb = android.graphics.Bitmap
                        .createScaledBitmap(scaled, 112, 112, true);
                runOnUiThread(() -> {
                    pendingImageDataUrl = "data:image/jpeg;base64," + b64;
                    pendingImageName = name;
                    pendingThumb = thumb;
                    showTab(1);
                    toast(tr("图片已添加，输入问题后发送", "Image attached; ask and send"));
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("图片读取失败", "Failed to read image")));
            }
        });
    }

    void toolCode() {
        content.addView(tv("免费模型可写入门模板与常见算法；复杂代码切换高级模型（自备 Key）更强。本地代码工具随时可用。", 13, MUTED, false));
        String[] cmds = {"生成代码", "解释代码", "找 bug 并修复", "加注释", "译为 Python", "译为 Java", "译为 JavaScript", "写单元测试"};
        final String[] selected = {"生成代码"};
        LinearLayout chips = row();
        for (String c : cmds) {
            Button b = chip(c, c.equals(selected[0]));
            b.setOnClickListener(v -> { selected[0] = c; openTool("code"); });
            chips.addView(b);
        }
        content.addView(hscroll(chips));
        EditText in = input("描述需求，或粘贴代码…", true);
        in.setTypeface(Typeface.MONOSPACE);
        content.addView(in);
        TextView result = resultBox();
        result.setTypeface(Typeface.MONOSPACE);
        Button go = btn("执行 ◆", true);
        go.setOnClickListener(v -> {
            String text = in.getText().toString().trim();
            if (text.isEmpty()) { toast("先输入内容"); return; }
            aiOrLocal("请" + selected[0] + "。要求：代码用 Markdown 代码块标注语言，附简要说明。\n\n" + text,
                    "免费模型本地版：入门模板和常见算法可以在对话里直接问我（如「用 Python 写斐波那契」）；复杂代码生成是高级模型（自备 Key）的强项。下方「代码工具」（JSON/正则/编解码等）本地就能用。",
                    result);
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    void toolCodeTools() {
        String[] ops = {"JSON格式化", "JSON校验", "Base64编码", "Base64解码", "URL编码", "URL解码",
                "时间戳→日期", "日期→时间戳", "颜色转换", "SHA-256", "MD5", "UUID生成",
                "Cron解析", "正则测试", "HTML格式化", "SQL格式化"};
        final String[] selected = {"JSON格式化"};
        LinearLayout chips = row();
        for (String op : ops) {
            Button b = chip(op, op.equals(selected[0]));
            b.setOnClickListener(v -> { selected[0] = op; openTool("codetools"); });
            chips.addView(b);
        }
        content.addView(hscroll(chips));
        EditText in = input("输入内容（正则测试：第一行写正则，第二行起写待测文本）", true);
        in.setTypeface(Typeface.MONOSPACE);
        content.addView(in);
        TextView result = resultBox();
        result.setTypeface(Typeface.MONOSPACE);
        Button go = btn("运行 ◆", true);
        go.setOnClickListener(v -> result.setText(runCodeTool(selected[0], in.getText().toString())));
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    String runCodeTool(String op, String input) {
        String t = input.trim();
        try {
            switch (op) {
                case "JSON格式化":
                    if (t.startsWith("{")) return new JSONObject(t).toString(2);
                    if (t.startsWith("[")) return new JSONArray(t).toString(2);
                    return "不是有效的 JSON 对象/数组";
                case "JSON校验":
                    if (t.startsWith("{")) new JSONObject(t); else new JSONArray(t);
                    return "✓ JSON 合法";
                case "Base64编码":
                    return android.util.Base64.encodeToString(
                            t.getBytes(java.nio.charset.StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
                case "Base64解码":
                    return new String(android.util.Base64.decode(t, android.util.Base64.DEFAULT),
                            java.nio.charset.StandardCharsets.UTF_8);
                case "URL编码": return java.net.URLEncoder.encode(t, "UTF-8");
                case "URL解码": return java.net.URLDecoder.decode(t, "UTF-8");
                case "时间戳→日期": {
                    long v = Long.parseLong(t);
                    if (v < 10000000000L) v *= 1000;
                    return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                            .format(new java.util.Date(v));
                }
                case "日期→时间戳": {
                    java.util.Date d = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).parse(t);
                    return "秒：" + (d.getTime() / 1000) + "\n毫秒：" + d.getTime();
                }
                case "颜色转换": {
                    String hex = t.replace("#", "");
                    int r = Integer.parseInt(hex.substring(0, 2), 16);
                    int g = Integer.parseInt(hex.substring(2, 4), 16);
                    int b = Integer.parseInt(hex.substring(4, 6), 16);
                    float[] hsv = new float[3];
                    Color.RGBToHSV(r, g, b, hsv);
                    return String.format(Locale.CHINA, "#%s\nRGB(%d, %d, %d)\nHSV(%.0f°, %.0f%%, %.0f%%)",
                            hex.toUpperCase(Locale.ROOT), r, g, b, hsv[0], hsv[1] * 100, hsv[2] * 100);
                }
                case "SHA-256": case "MD5": {
                    java.security.MessageDigest md = java.security.MessageDigest.getInstance(
                            "SHA-256".equals(op) ? "SHA-256" : "MD5");
                    byte[] digest = md.digest(t.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    for (byte by : digest) sb.append(String.format("%02x", by));
                    return sb.toString();
                }
                case "UUID生成": {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < 5; i++) sb.append(java.util.UUID.randomUUID()).append("\n");
                    return sb.toString().trim();
                }
                case "Cron解析": return parseCron(t);
                case "正则测试": {
                    String[] parts = input.split("\n", 2);
                    if (parts.length < 2) return "第一行写正则，第二行起写待测文本";
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile(parts[0].trim())
                            .matcher(parts[1]);
                    StringBuilder sb = new StringBuilder();
                    int n = 0;
                    while (m.find() && n < 50) sb.append(++n).append(". ").append(m.group()).append("\n");
                    return n == 0 ? "无匹配" : "共 " + n + " 处匹配：\n" + sb;
                }
                case "HTML格式化":
                    return t.replace("><", ">\n<");
                case "SQL格式化":
                    return t.replaceAll("(?i)\\b(SELECT|FROM|WHERE|GROUP BY|ORDER BY|LIMIT|JOIN|LEFT JOIN|INNER JOIN|INSERT INTO|VALUES|UPDATE|SET|DELETE FROM)\\b", "\n$1")
                            .replace(",", ",\n  ").trim();
                default: return "未知操作";
            }
        } catch (Exception e) {
            return "处理失败：" + e.getMessage();
        }
    }

    String parseCron(String cron) {
        String[] f = cron.trim().split("\\s+");
        if (f.length != 5) return "Cron 应为 5 段：分 时 日 月 周，如 0 9 * * 1-5";
        String[] names = {"分钟", "小时", "日期", "月份", "星期"};
        StringBuilder sb = new StringBuilder("表达式：" + cron + "\n");
        for (int i = 0; i < 5; i++) {
            sb.append(names[i]).append("：").append(f[i]);
            if ("*".equals(f[i])) sb.append("（每）");
            else if (f[i].startsWith("*/")) sb.append("（每隔 ").append(f[i].substring(2)).append("）");
            else if (f[i].contains("-")) sb.append("（范围）");
            else if (f[i].contains(",")) sb.append("（多个值）");
            sb.append("\n");
        }
        sb.append("例：0 9 * * 1-5 = 工作日每天 9:00 执行");
        return sb.toString();
    }

    void toolJsRun() {
        content.addView(tv("⚠ 只运行你自己的代码。沙箱无网络与文件权限，console.log 输出显示在下方。", 13, MUTED, false));
        EditText in = input("JavaScript 代码，如：console.log(1+2)", true);
        in.setText("for (let i = 1; i <= 5; i++) console.log(i + ' 的平方是 ' + i*i);");
        in.setTypeface(Typeface.MONOSPACE);
        content.addView(in);
        TextView result = resultBox();
        result.setTypeface(Typeface.MONOSPACE);
        android.webkit.WebView web = new android.webkit.WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.setLayoutParams(new LinearLayout.LayoutParams(1, 1));
        content.addView(web);
        Button go = btn("▶ 运行", true);
        go.setOnClickListener(v -> {
            result.setText("运行中…");
            String code = in.getText().toString();
            String html = "<script>var out=[];console.log=function(){out.push([].join.call(arguments,' '))};"
                    + "try{" + code + "}catch(e){out.push('错误: '+e.message)}"
                    + "document.title=out.join('\\n');</script>";
            web.setWebViewClient(new android.webkit.WebViewClient() {
                @Override public void onPageFinished(android.webkit.WebView view, String url) {
                    result.setText(view.getTitle() == null || view.getTitle().isEmpty()
                            ? "（无输出）" : view.getTitle());
                }
            });
            web.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
        });
        content.addView(go);
        content.addView(result);
    }

    void toolAutomation() {
        content.addView(tv("工作流模板（一键串联多步提示词）", 16, TEXT, true));
        String[][] flows = {
                {"🌅 晨间简报", "请生成今日晨间简报：1)一句鼓励 2)今日三件要事的建议 3)一个学习小知识 4)健康提醒。简洁温暖。"},
                {"📊 周报生成", "请根据我接下来提供的工作内容生成结构化周报（完成/问题/下周计划）。先向我询问本周做了什么。"},
                {"📝 会议纪要", "请把我提供的会议记录整理成纪要：结论、待办（负责人/截止时间）、下次会议。先向我索取记录。"},
                {"✍ 批量文案", "请围绕同一主题生成5条不同风格的短文案。先向我询问主题与用途。"},
                {"📚 学习计划", "请为我制定一周学习计划，每天不超过1小时，含复习安排。先向我询问学习目标。"},
        };
        for (String[] f : flows) {
            LinearLayout c = card();
            c.addView(tv(f[0], 15, TEXT, true));
            c.setOnClickListener(v -> { pendingPrompt = f[1]; showTab(1); });
            content.addView(c);
        }
        content.addView(tv("批量文本处理（每行一条）", 16, TEXT, true));
        String[] ops = {"逐条翻译", "逐条润色", "逐条总结"};
        final String[] selected = {"逐条翻译"};
        LinearLayout chips = row();
        for (String op : ops) {
            Button b = chip(op, op.equals(selected[0]));
            b.setOnClickListener(v -> { selected[0] = op; openTool("automation"); });
            chips.addView(b);
        }
        content.addView(hscroll(chips));
        EditText batch = input("每行一条文本…", true);
        content.addView(batch);
        TextView result = resultBox();
        Button go = btn("批量处理 ◆", true);
        go.setOnClickListener(v -> {
            String text = batch.getText().toString().trim();
            if (text.isEmpty()) { toast("先输入文本"); return; }
            aiOrLocal("请" + selected[0] + "以下每行文本，保持行数与顺序，逐行输出结果：\n" + text,
                    "免费模型本地版：批量智能处理是高级模型（自备 Key）的能力；本地可先用「文本工具」做去重、统计与格式整理。",
                    result);
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);

        content.addView(tv("定时提醒", 16, TEXT, true));
        EditText remindText = input("提醒内容，如：喝水 / 交周报", false);
        content.addView(remindText);
        EditText remindTime = input("时间 HH:mm，如：09:30", false);
        content.addView(remindTime);
        Button addRemind = btn("添加提醒", true);
        addRemind.setOnClickListener(v -> {
            String text = remindText.getText().toString().trim();
            String time = remindTime.getText().toString().trim();
            if (text.isEmpty() || !time.matches("\\d{1,2}:\\d{2}")) { toast("请填写内容与时间 HH:mm"); return; }
            try {
                JSONArray arr = loadList("reminders");
                arr.put(new JSONObject().put("t", text).put("time", time));
                prefs.edit().putString("reminders", arr.toString()).apply();
                scheduleReminder(text, time);
                toast("提醒已添加");
                openTool("automation");
            } catch (Exception e) { toast("添加失败"); }
        });
        content.addView(addRemind);
        JSONArray reminders = loadList("reminders");
        for (int i = 0; i < reminders.length(); i++) {
            JSONObject r = reminders.optJSONObject(i);
            if (r != null) content.addView(tv("⏰ " + r.optString("time") + "  " + r.optString("t"), 14, TEXT, false));
        }
    }

    void scheduleReminder(String text, String time) {
        // v4.1.1 设提醒时申请通知权限（Android 13+），拒绝也不影响保存提醒
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                    android.Manifest.permission.POST_NOTIFICATIONS}, 53);
        }
        try {
            String[] parts = time.split(":");
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.set(java.util.Calendar.HOUR_OF_DAY, Integer.parseInt(parts[0]));
            cal.set(java.util.Calendar.MINUTE, Integer.parseInt(parts[1]));
            cal.set(java.util.Calendar.SECOND, 0);
            if (cal.getTimeInMillis() <= System.currentTimeMillis()) {
                cal.add(java.util.Calendar.DAY_OF_YEAR, 1);
            }
            Intent it = new Intent(this, ReminderReceiver.class);
            it.putExtra("text", text);
            android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(this,
                    (text + time).hashCode(), it,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(Context.ALARM_SERVICE);
            am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pi);
        } catch (Exception ignored) { }
    }

    void toolApiTest() {
        content.addView(tv("简易接口测试（类似 Postman 基础版）", 15, TEXT, true));
        EditText url = input("URL，如 https://api.example.com/v1/items", false);
        content.addView(url);
        String[] methods = {"GET", "POST", "PUT", "DELETE"};
        final String[] method = {"GET"};
        LinearLayout chips = row();
        for (String m : methods) {
            Button b = chip(m, m.equals(method[0]));
            b.setOnClickListener(v -> { method[0] = m; openTool("apitest"); });
            chips.addView(b);
        }
        content.addView(hscroll(chips));
        EditText headers = input("请求头（每行一条，如 Authorization: Bearer xxx）", true);
        content.addView(headers);
        EditText body = input("请求体 JSON（POST/PUT 时）", true);
        content.addView(body);
        TextView result = resultBox();
        result.setTypeface(Typeface.MONOSPACE);
        Button go = btn("发送请求 ◆", true);
        go.setOnClickListener(v -> {
            String u = url.getText().toString().trim();
            if (u.isEmpty()) { toast("先填 URL"); return; }
            result.setText("请求中…");
            io.execute(() -> {
                long start = System.currentTimeMillis();
                try {
                    java.net.HttpURLConnection conn =
                            (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                    conn.setRequestMethod(method[0]);
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(30000);
                    for (String line : headers.getText().toString().split("\n")) {
                        int colon = line.indexOf(':');
                        if (colon > 0) conn.setRequestProperty(
                                line.substring(0, colon).trim(), line.substring(colon + 1).trim());
                    }
                    String b = body.getText().toString().trim();
                    if (!b.isEmpty() && !"GET".equals(method[0])) {
                        conn.setDoOutput(true);
                        conn.setRequestProperty("Content-Type", "application/json");
                        try (java.io.OutputStream os = conn.getOutputStream()) {
                            os.write(b.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        }
                    }
                    int status = conn.getResponseCode();
                    java.io.InputStream in = status >= 200 && status < 400
                            ? conn.getInputStream() : conn.getErrorStream();
                    StringBuilder sb = new StringBuilder();
                    if (in != null) {
                        try (java.io.BufferedReader br = new java.io.BufferedReader(
                                new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = br.readLine()) != null && sb.length() < 8000) sb.append(line).append("\n");
                        }
                    }
                    String text = "状态：" + status + "  耗时：" + (System.currentTimeMillis() - start) + "ms\n\n" + sb;
                    runOnUiThread(() -> result.setText(text));
                } catch (Exception e) {
                    runOnUiThread(() -> result.setText("请求失败：" + e.getMessage()));
                }
            });
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    // ------------------------------------------------------------ phone control
    private boolean torchOn = false;

    void toolPhone() {
        content.addView(tv("📱 手机操控中心（安卓专属）", 17, TEXT, true));
        content.addView(tv("快捷操控、指令解析与无障碍手势。敏感动作（拨号/短信）执行前会弹确认，权限按需申请。", 13, MUTED, false));

        content.addView(tv("指令输入", 15, TEXT, true));
        EditText cmd = input("如：打开微信 / 手电筒打开 / 音量调大 / 定明天7点闹钟 / 打电话给10086", false);
        content.addView(cmd);
        LinearLayout cmdRow = row();
        Button exec = btn("执行指令 ◆", true);
        exec.setOnClickListener(v -> runCommand(cmd.getText().toString().trim()));
        cmdRow.addView(exec);
        Button voiceCmd = btn("🎙 语音指令", false);
        voiceCmd.setOnClickListener(v -> startVoiceCommand());
        cmdRow.addView(voiceCmd);
        Button aiCmd = btn("AI 理解指令", false);
        aiCmd.setOnClickListener(v -> aiParseCommand(cmd.getText().toString().trim()));
        cmdRow.addView(aiCmd);
        content.addView(hscroll(cmdRow));
        Button saveShortcut = chip("保存为快捷按钮", false);
        saveShortcut.setOnClickListener(v -> {
            String c = cmd.getText().toString().trim();
            if (c.isEmpty()) { toast("先输入指令"); return; }
            try {
                JSONArray arr = loadList("shortcuts");
                arr.put(c);
                prefs.edit().putString("shortcuts", arr.toString()).apply();
                toast("已保存");
                openTool("phone");
            } catch (Exception ignored) { }
        });
        content.addView(saveShortcut);
        JSONArray shortcuts = loadList("shortcuts");
        if (shortcuts.length() > 0) {
            LinearLayout sr = row();
            for (int i = 0; i < shortcuts.length(); i++) {
                String c = shortcuts.optString(i);
                Button b = chip("⚡ " + c, false);
                b.setOnClickListener(v -> runCommand(c));
                sr.addView(b);
            }
            content.addView(hscroll(sr));
        }

        content.addView(tv("快捷操控", 15, TEXT, true));
        String[][] actions = {
                {"打开应用", "apps"}, {"手电筒开关", "torch"}, {"音量＋", "volup"}, {"音量－", "voldown"},
                {"相机", "camera"}, {"相册", "gallery"}, {"系统设置", "settings"}, {"Wi-Fi 设置", "wifi"},
                {"蓝牙设置", "bluetooth"}, {"勿扰设置", "dnd"}, {"显示设置", "display"}, {"声音设置", "sound"},
                {"设闹钟", "alarm"}, {"计时器", "timer"}, {"日历事件", "calendar"}, {"打开网址", "url"},
                {"地图导航", "map"}, {"拨号盘", "dial"}, {"发短信", "sms"}, {"分享文本", "share"},
        };
        for (int i = 0; i < actions.length; i += 4) {
            LinearLayout r = row();
            for (int j = i; j < Math.min(i + 4, actions.length); j++) {
                String[] a = actions[j];
                Button b = btn(a[0], false);
                b.setTextSize(13);
                b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                b.setContentDescription(a[0]);
                b.setOnClickListener(v -> phoneAction(a[1]));
                r.addView(b);
            }
            content.addView(r);
        }

        content.addView(tv("无障碍手势（需手动开启）", 15, TEXT, true));
        boolean enabled = ControlAccessibilityService.instance != null;
        content.addView(tv(enabled ? "✓ 无障碍服务已开启" :
                "未开启。开启后可执行返回/主页/最近任务/截屏/点击/滑动。服务不读取屏幕内容。注意：Google Play 对无障碍用途审核严格，上架需在 Play Console 申报用途。",
                13, enabled ? GREEN : MUTED, false));
        Button openA11y = btn("去开启无障碍服务", true);
        openA11y.setOnClickListener(v -> {
            try { startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
            catch (Exception e) { toast("无法打开设置"); }
        });
        content.addView(openA11y);
        LinearLayout gr = row();
        String[][] gestures = {{"返回", "back"}, {"主页", "home"}, {"最近任务", "recents"}, {"截屏", "shot"}};
        for (String[] g : gestures) {
            Button b = chip(g[0], false);
            b.setOnClickListener(v -> gestureAction(g[1]));
            gr.addView(b);
        }
        content.addView(hscroll(gr));
        EditText coord = input("点击坐标 x,y 如 500,1000；滑动 x1,y1,x2,y2", false);
        content.addView(coord);
        LinearLayout cr = row();
        Button tapBtn = chip("点击坐标", false);
        tapBtn.setOnClickListener(v -> {
            int[] xy = parseInts(coord.getText().toString());
            if (xy.length >= 2 && ControlAccessibilityService.instance != null) {
                ControlAccessibilityService.instance.tap(xy[0], xy[1]);
            } else toast("请先开启无障碍并填写坐标");
        });
        cr.addView(tapBtn);
        Button swipeBtn = chip("滑动", false);
        swipeBtn.setOnClickListener(v -> {
            int[] xy = parseInts(coord.getText().toString());
            if (xy.length >= 4 && ControlAccessibilityService.instance != null) {
                ControlAccessibilityService.instance.swipe(xy[0], xy[1], xy[2], xy[3]);
            } else toast("请先开启无障碍并填写四个坐标");
        });
        cr.addView(swipeBtn);
        content.addView(cr);
    }

    int[] parseInts(String s) {
        java.util.List<Integer> list = new ArrayList<>();
        for (String p : s.split("[,，\\s]+")) {
            try { if (!p.isEmpty()) list.add(Integer.parseInt(p.trim())); } catch (Exception ignored) { }
        }
        int[] out = new int[list.size()];
        for (int i = 0; i < list.size(); i++) out[i] = list.get(i);
        return out;
    }

    void gestureAction(String g) {
        ControlAccessibilityService svc = ControlAccessibilityService.instance;
        if (svc == null) { toast("请先开启无障碍服务"); return; }
        boolean ok;
        switch (g) {
            case "back": ok = svc.goBack(); break;
            case "home": ok = svc.goHome(); break;
            case "recents": ok = svc.recents(); break;
            default: ok = svc.screenshot();
        }
        toast(ok ? "已执行" : "执行失败（系统版本可能不支持）");
    }

    void phoneAction(String action) {
        try {
            switch (action) {
                case "apps": pickApp(); break;
                case "torch": toggleTorch(); break;
                case "volup": adjustVolume(true); break;
                case "voldown": adjustVolume(false); break;
                case "camera": startActivity(new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)); break;
                case "gallery": startActivity(new Intent(Intent.ACTION_VIEW,
                        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI)); break;
                case "settings": startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); break;
                case "wifi": startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)); break;
                case "bluetooth": startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)); break;
                case "dnd": startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); break;
                case "display": startActivity(new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)); break;
                case "sound": startActivity(new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)); break;
                case "alarm": promptAlarm(); break;
                case "timer": promptTimer(); break;
                case "calendar": addCalendarEvent("Arden 提醒", System.currentTimeMillis() + 3600000); break;
                case "url": promptText("打开网址", "https://", u -> {
                    if (!u.startsWith("http")) u = "https://" + u;
                    startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)));
                }); break;
                case "map": promptText("导航到哪里", "目的地", place ->
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(place))))); break;
                case "dial": promptText("拨号", "电话号码", this::confirmCall); break;
                case "sms": promptText("发短信给", "电话号码", num ->
                        promptText("短信内容", "内容", body -> confirmSms(num, body))); break;
                case "share": promptText("分享文本", "要分享的内容", text -> {
                    Intent it = new Intent(Intent.ACTION_SEND);
                    it.setType("text/plain");
                    it.putExtra(Intent.EXTRA_TEXT, text);
                    startActivity(Intent.createChooser(it, "分享"));
                }); break;
            }
        } catch (Exception e) {
            toast("操作失败：" + e.getMessage());
        }
    }

    interface TextCallback { void onText(String text); }

    void promptText(String title, String hint, TextCallback cb) {
        EditText in = input(hint, false);
        new AlertDialog.Builder(this).setTitle(title).setView(in)
                .setPositiveButton("确定", (d, w) -> {
                    String t = in.getText().toString().trim();
                    if (!t.isEmpty()) cb.onText(t);
                }).setNegativeButton("取消", null).show();
    }

    void pickApp() {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        java.util.List<android.content.pm.ResolveInfo> apps =
                getPackageManager().queryIntentActivities(main, 0);
        java.util.Collections.sort(apps, (a, b) -> a.loadLabel(getPackageManager()).toString()
                .compareTo(b.loadLabel(getPackageManager()).toString()));
        String[] labels = new String[apps.size()];
        for (int i = 0; i < apps.size(); i++) labels[i] = apps.get(i).loadLabel(getPackageManager()).toString();
        new AlertDialog.Builder(this).setTitle("打开应用")
                .setItems(labels, (d, which) -> launchApp(apps.get(which).activityInfo.packageName))
                .setNegativeButton("取消", null).show();
    }

    void launchApp(String pkg) {
        Intent it = getPackageManager().getLaunchIntentForPackage(pkg);
        if (it != null) startActivity(it);
        else toast("无法打开该应用");
    }

    void toggleTorch() {
        try {
            android.hardware.camera2.CameraManager cm =
                    (android.hardware.camera2.CameraManager) getSystemService(Context.CAMERA_SERVICE);
            String id = null;
            for (String cid : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(cid)
                        .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) { id = cid; break; }
            }
            if (id == null) { toast("本机无闪光灯"); return; }
            torchOn = !torchOn;
            cm.setTorchMode(id, torchOn);
            toast(torchOn ? "手电筒已打开" : "手电筒已关闭");
        } catch (Exception e) { toast("手电筒操作失败"); }
    }

    void adjustVolume(boolean up) {
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(Context.AUDIO_SERVICE);
        am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                up ? android.media.AudioManager.ADJUST_RAISE : android.media.AudioManager.ADJUST_LOWER,
                android.media.AudioManager.FLAG_SHOW_UI);
    }

    void promptAlarm() {
        promptText("设置闹钟 HH:mm", "07:00", t -> {
            int[] hm = parseInts(t.replace(":", ","));
            if (hm.length >= 2) setAlarm(hm[0], hm[1], "Arden 闹钟");
            else toast("时间格式 HH:mm");
        });
    }

    void setAlarm(int hour, int minute, String label) {
        Intent it = new Intent(android.provider.AlarmClock.ACTION_SET_ALARM)
                .putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour)
                .putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label)
                .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false);
        try { startActivity(it); } catch (Exception e) { toast("无法打开闹钟应用"); }
    }

    void promptTimer() {
        promptText("计时器（分钟）", "10", t -> {
            try {
                int mins = Integer.parseInt(t.trim());
                Intent it = new Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
                        .putExtra(android.provider.AlarmClock.EXTRA_LENGTH, mins * 60)
                        .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, "Arden 计时")
                        .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false);
                startActivity(it);
            } catch (Exception e) { toast("请输入分钟数"); }
        });
    }

    void addCalendarEvent(String title, long beginMs) {
        Intent it = new Intent(Intent.ACTION_INSERT)
                .setData(android.provider.CalendarContract.Events.CONTENT_URI)
                .putExtra(android.provider.CalendarContract.Events.TITLE, title)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMs)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, beginMs + 3600000);
        try { startActivity(it); } catch (Exception e) { toast("无法打开日历"); }
    }

    void confirmCall(String number) {
        new AlertDialog.Builder(this)
                .setTitle("确认拨号")
                .setMessage("拨打 " + number + "？")
                .setPositiveButton("拨打", (d, w) -> {
                    if (checkSelfPermission(android.Manifest.permission.CALL_PHONE)
                            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{android.Manifest.permission.CALL_PHONE}, 51);
                        toast("授权后请再点一次拨号");
                        return;
                    }
                    try {
                        startActivity(new Intent(Intent.ACTION_CALL,
                                android.net.Uri.parse("tel:" + number)));
                    } catch (Exception e) { toast("拨号失败"); }
                })
                .setNegativeButton("取消", null).show();
    }

    void confirmSms(String number, String body) {
        new AlertDialog.Builder(this)
                .setTitle("确认发送短信")
                .setMessage("发送给 " + number + "：\n" + body)
                .setPositiveButton("发送", (d, w) -> {
                    if (checkSelfPermission(android.Manifest.permission.SEND_SMS)
                            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{android.Manifest.permission.SEND_SMS}, 52);
                        toast("授权后请再发送一次");
                        return;
                    }
                    try {
                        android.telephony.SmsManager.getDefault()
                                .sendTextMessage(number, null, body, null, null);
                        toast("短信已发送");
                    } catch (Exception e) { toast("发送失败：" + e.getMessage()); }
                })
                .setNegativeButton("取消", null).show();
    }

    void startVoiceCommand() {
        try {
            Intent it = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            it.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            it.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
            it.putExtra(RecognizerIntent.EXTRA_PROMPT, "说出指令，如：手电筒打开");
            startActivityForResult(it, 44);
        } catch (Exception e) { toast("本机暂无语音识别服务"); }
    }

    void aiParseCommand(String text) {
        if (text.isEmpty()) { toast("先输入指令"); return; }
        // 输入先审：命中统一只回拒答一句，不走 AI 解析也不回退本地执行
        Moderation.Hit hit = checkModeration(text);
        if (hit != null) {
            logModeration("输入", hit);
            toast(Texts.REFUSAL);
            return;
        }
        if (!hasKey()) { toast("AI 理解需要模型接口，本地规则已可直接执行"); runCommand(text); return; }
        List<AiClient.Msg> h = new ArrayList<>();
        h.add(new AiClient.Msg("user",
                "把下面的手机操控指令转换成一行标准指令，格式只能是以下之一：打开<应用名> / 手电筒打开 / 手电筒关闭 / 音量调大 / 音量调小 / 定<时>点<分>闹钟 / 打电话给<号码> / 发短信给<号码> <内容> / 打开网址<url> / 导航到<地点> / 返回 / 主页 / 截屏。只输出标准指令，不要解释。\n指令：" + text));
        toast("AI 理解中…");
        askAi("你是手机指令解析器，只输出标准指令。", h,
                reply -> runCommand(reply.trim()),
                err -> { toast("AI 解析失败，改用本地规则"); runCommand(text); });
    }

    void runCommand(String cmd) {
        if (cmd == null || cmd.isEmpty()) { toast("先输入指令"); return; }
        String c = cmd.trim();
        try {
            if (c.contains("手电筒")) {
                if (c.contains("关")) { if (torchOn) toggleTorch(); else toast("手电筒已是关闭"); }
                else if (!torchOn) toggleTorch(); else toast("手电筒已打开");
            } else if (c.contains("音量") && (c.contains("大") || c.contains("加") || c.contains("高"))) {
                adjustVolume(true);
            } else if (c.contains("音量")) {
                adjustVolume(false);
            } else if (c.contains("闹钟")) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("(\\d{1,2})\\s*(?:点|:|：)\\s*(\\d{1,2})?").matcher(c);
                if (m.find()) setAlarm(Integer.parseInt(m.group(1)),
                        m.group(2) == null ? 0 : Integer.parseInt(m.group(2)), "Arden 闹钟");
                else promptAlarm();
            } else if (c.contains("打电话") || c.contains("拨打")) {
                String num = c.replaceAll("[^0-9+]", "");
                if (!num.isEmpty()) confirmCall(num); else phoneAction("dial");
            } else if (c.contains("短信")) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(1\\d{10}|\\d{5,})").matcher(c);
                if (m.find()) {
                    String num = m.group(1);
                    String body = c.substring(c.indexOf(num) + num.length()).trim();
                    if (body.isEmpty()) body = "你好";
                    confirmSms(num, body);
                } else phoneAction("sms");
            } else if (c.contains("导航") || c.contains("去")) {
                String place = c.replaceAll(".*(导航到|导航|去)", "").trim();
                if (!place.isEmpty()) startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(place))));
                else phoneAction("map");
            } else if (c.contains("网址") || c.contains("http") || c.contains(".com") || c.contains(".cn")) {
                String url = c.replaceAll(".*(打开网址|网址)", "").trim();
                if (!url.startsWith("http")) url = "https://" + url;
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
            } else if (c.equals("返回")) gestureAction("back");
            else if (c.equals("主页") || c.contains("回到桌面")) gestureAction("home");
            else if (c.contains("截屏") || c.contains("截图")) gestureAction("shot");
            else if (c.contains("相机") || c.contains("拍照")) phoneAction("camera");
            else if (c.contains("相册") || c.contains("照片")) phoneAction("gallery");
            else if (c.contains("设置")) phoneAction("settings");
            else if (c.startsWith("打开")) {
                String name = c.substring(2).trim();
                if (!openAppByName(name)) toast("没找到应用「" + name + "」，试试「打开应用」列表选择");
            } else {
                toast("没听懂这条指令，试试：打开微信 / 手电筒打开 / 定7点闹钟");
            }
        } catch (Exception e) {
            toast("执行失败：" + e.getMessage());
        }
    }

    boolean openAppByName(String name) {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (android.content.pm.ResolveInfo info :
                getPackageManager().queryIntentActivities(main, 0)) {
            String label = info.loadLabel(getPackageManager()).toString();
            if (label.equalsIgnoreCase(name) || label.contains(name)) {
                launchApp(info.activityInfo.packageName);
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------ v1.3.0 内容功能
    interface PlanFn { String build(String[] fields); }

    /** Local-first plan generator; with a key, AI enhances the local draft. */
    void toolPlan(String title, String[] fields, PlanFn fn) {
        EditText[] inputs = new EditText[fields.length];
        for (int i = 0; i < fields.length; i++) {
            inputs[i] = input(fields[i], fields[i].contains("素材"));
            content.addView(inputs[i]);
        }
        TextView result = resultBox();
        Button go = btn("生成 ◆", true);
        go.setOnClickListener(v -> {
            String[] vals = new String[fields.length];
            for (int i = 0; i < fields.length; i++) vals[i] = inputs[i].getText().toString().trim();
            String local = fn.build(vals);
            aiOrLocal("请根据以下信息生成一份更完善、更个性化的" + title
                            + "，可参考本地草稿的结构，不要编造用户未提供的信息：\n" + local,
                    local, result);
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    void toolDaily() {
        long today = System.currentTimeMillis() / 86400000L;
        String[] topic = ContentCore.dailyTopic(today);
        LinearLayout c = card();
        c.setBackground(gradient());
        c.addView(tv("☀ 每日话题 · " + topic[0], 13, Color.WHITE, true));
        c.addView(tv(topic[1], 20, Color.WHITE, true));
        c.addView(tv(topic[2], 15, Color.WHITE, false));
        content.addView(c);
        Button chat = btn("带入对话聊聊 ◆", true);
        chat.setOnClickListener(v -> { pendingPrompt = topic[2]; showTab(1); });
        content.addView(chat);
        Button another = btn("换一个话题", false);
        final long[] offset = {0};
        TextView more = resultBox();
        another.setOnClickListener(v -> {
            offset[0]++;
            String[] t = ContentCore.dailyTopic(today + offset[0]);
            more.setText("【" + t[0] + "】" + t[1] + "\n" + t[2]);
        });
        content.addView(another);
        content.addView(more);
        content.addView(tv("话题库共 " + ContentCore.DAILY_TOPICS.length
                + " 条 Arden 原创话题，每天自动更新。", 12, MUTED, false));
    }

    void toolTranslate() {
        content.addView(tv("源语言", 14, TEXT, true));
        LinearLayout fromRow = row();
        Button auto = chip("自动检测", "auto".equals(translateFrom));
        auto.setOnClickListener(v -> { translateFrom = "auto"; openTool("translate"); });
        fromRow.addView(auto);
        for (String[] l : Catalog.REPLY_LANGUAGES) {
            Button b = chip(l[1], l[0].equals(translateFrom));
            b.setOnClickListener(v -> { translateFrom = l[0]; openTool("translate"); });
            fromRow.addView(b);
        }
        content.addView(hscroll(fromRow));
        content.addView(tv("目标语言", 14, TEXT, true));
        LinearLayout toRow = row();
        for (String[] l : Catalog.REPLY_LANGUAGES) {
            Button b = chip(l[1], l[0].equals(translateTo));
            b.setOnClickListener(v -> { translateTo = l[0]; openTool("translate"); });
            toRow.addView(b);
        }
        content.addView(hscroll(toRow));
        EditText in = input("输入要翻译的文字…", true);
        content.addView(in);
        TextView result = resultBox();
        Button go = btn("翻译 ◆", true);
        go.setOnClickListener(v -> {
            String text = in.getText().toString().trim();
            if (text.isEmpty()) { toast("先输入内容"); return; }
            String fromName = "auto".equals(translateFrom) ? "自动检测源语言"
                    : Catalog.languageByCode(translateFrom)[4];
            String toName = Catalog.languageByCode(translateTo)[4];
            // 输入先审：命中统一只回拒答一句，不进入翻译
            Moderation.Hit hit = checkModeration(text);
            if (hit != null) {
                logModeration("输入", hit);
                result.setText(Texts.REFUSAL);
                return;
            }
            String prompt = "TRANSLATE_TASK 请把以下内容从" + fromName + "翻译为" + toName
                    + "，只输出译文，不要解释：\n" + text;
            String dictResult = FreeModel.translate(text);
            aiOrLocal(prompt,
                    dictResult != null
                            ? dictResult + "\n\n（免费模型内置词典 · 本地运行；整句翻译可切换高级模型自备 Key）"
                            : "免费模型内置词典暂未收录这一条，不想乱猜。常用单词可直接问我（如「苹果用英语怎么说」）；整句翻译可切换高级模型（自备 Key）。",
                    result);
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    void toolInterview() {
        EditText job = input("目标岗位，如：产品经理", false);
        content.addView(job);
        EditText years = input("经验，如：3年 / 应届", false);
        content.addView(years);
        TextView result = resultBox();
        Button bank = btn("生成题库 ◆", true);
        bank.setOnClickListener(v -> {
            String local = ContentCore.interviewBank(job.getText().toString(), years.getText().toString());
            aiOrLocal("请为岗位「" + job.getText() + "」生成一份面试题库与答题要点，参考本地草稿：\n" + local,
                    local, result);
        });
        content.addView(bank);
        Button mock = btn("开始模拟面试（进对话）", false);
        mock.setOnClickListener(v -> {
            pendingPrompt = "请你担任面试官，模拟面试岗位「"
                    + (job.getText().toString().trim().isEmpty() ? "通用岗位" : job.getText().toString().trim())
                    + "」。一次只问一个问题，根据我的回答追问；全部问完后给出结构化反馈（优点/改进点/参考答法）。先从自我介绍开始。";
            showTab(1);
        });
        content.addView(mock);
        content.addView(result);
        addCopyShare(content, result);
    }

    void toolDebate() {
        EditText topic = input("辩题，如：远程办公利大于弊吗？", false);
        content.addView(topic);
        TextView result = resultBox();
        Button go = btn("生成辩论框架 ◆", true);
        go.setOnClickListener(v -> {
            String t = topic.getText().toString().trim();
            String local = ContentCore.debateFramework(t);
            aiOrLocal("请围绕辩题「" + t + "」做辩论练习材料：客观中立、并列呈现支持方与反对方"
                            + "各自的论点与证据类型、双方的薄弱处与中立核查清单，不预设立场、不站队。"
                            + "参考本地框架：\n" + local,
                    local, result);
        });
        content.addView(go);
        Button chat = btn("进对话对练", false);
        chat.setOnClickListener(v -> {
            pendingPrompt = "陪我做辩论练习，辩题是「" + topic.getText().toString().trim()
                    + "」。请客观中立：先并列呈现支持与反对双方的主要论点和证据，再让我选一边陈述，你从另一边用证据反驳，最后点评双方逻辑。不要预设立场。";
            showTab(1);
        });
        content.addView(chat);
        content.addView(result);
        addCopyShare(content, result);
    }

    JSONArray loadJsonArray(String key) {
        try { return new JSONArray(prefs.getString(key, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    void saveJsonArray(String key, JSONArray arr) {
        prefs.edit().putString(key, arr.toString()).apply();
    }

    void toolLedger() {
        java.util.List<LifeCore.LedgerEntry> entries = new ArrayList<>();
        JSONArray arr = loadJsonArray("ledger_entries");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) entries.add(new LifeCore.LedgerEntry(o.optLong("id"),
                    o.optBoolean("income"), o.optString("cat"), o.optDouble("amount"),
                    o.optString("note"), o.optString("date")));
        }
        double[] totals = LifeCore.ledgerTotals(entries);
        LinearLayout stats = row();
        stats.addView(statCard("总收入", String.format(Locale.CHINA, "%.2f", totals[0])));
        stats.addView(statCard("总支出", String.format(Locale.CHINA, "%.2f", totals[1])));
        stats.addView(statCard("结余", String.format(Locale.CHINA, "%.2f", totals[2])));
        content.addView(stats);
        java.util.Map<String, Double> byCat = LifeCore.expenseByCategory(entries);
        if (!byCat.isEmpty()) {
            StringBuilder sb = new StringBuilder("支出分类：");
            for (java.util.Map.Entry<String, Double> e : byCat.entrySet()) {
                sb.append("\n· ").append(e.getKey()).append("：")
                        .append(String.format(Locale.CHINA, "%.2f", e.getValue()));
            }
            content.addView(tv(sb.toString(), 14, MUTED, false));
        }
        final boolean[] income = {false};
        LinearLayout typeRow = row();
        Button outBtn = chip("支出", true);
        Button inBtn = chip("收入", false);
        outBtn.setOnClickListener(v -> { income[0] = false; outBtn.setBackground(gradient()); outBtn.setTextColor(Color.WHITE); inBtn.setBackground(round(CARD2, 16)); inBtn.setTextColor(MUTED); });
        inBtn.setOnClickListener(v -> { income[0] = true; inBtn.setBackground(gradient()); inBtn.setTextColor(Color.WHITE); outBtn.setBackground(round(CARD2, 16)); outBtn.setTextColor(MUTED); });
        typeRow.addView(outBtn);
        typeRow.addView(inBtn);
        content.addView(typeRow);
        EditText amount = input("金额，如：35.5", false);
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        content.addView(amount);
        EditText cat = input("分类，如：餐饮/交通/工资", false);
        content.addView(cat);
        EditText note = input("备注（可空）", false);
        content.addView(note);
        Button add = btn("记一笔 ◆", true);
        add.setOnClickListener(v -> {
            try {
                double amt = Double.parseDouble(amount.getText().toString().trim());
                if (amt <= 0) { toast("金额要大于 0"); return; }
                JSONObject o = new JSONObject().put("id", System.currentTimeMillis())
                        .put("income", income[0])
                        .put("cat", cat.getText().toString().trim().isEmpty()
                                ? "其他" : cat.getText().toString().trim())
                        .put("amount", amt).put("note", note.getText().toString().trim())
                        .put("date", todayKey());
                JSONArray a2 = loadJsonArray("ledger_entries");
                a2.put(o);
                saveJsonArray("ledger_entries", a2);
                toast("已记录");
                openTool("ledger");
            } catch (Exception e) { toast("请输入正确金额"); }
        });
        content.addView(add);
        for (int i = entries.size() - 1; i >= 0; i--) {
            LifeCore.LedgerEntry e = entries.get(i);
            LinearLayout c = card();
            LinearLayout head = row();
            head.addView(tv((e.income ? "＋" : "－")
                    + String.format(Locale.CHINA, "%.2f", e.amount)
                    + " · " + e.category, 15, TEXT, true));
            Button del = chip("删除", false);
            del.setOnClickListener(v -> {
                JSONArray a2 = new JSONArray();
                JSONArray old = loadJsonArray("ledger_entries");
                for (int j = 0; j < old.length(); j++) {
                    JSONObject o = old.optJSONObject(j);
                    if (o != null && o.optLong("id") != e.id) a2.put(o);
                }
                saveJsonArray("ledger_entries", a2);
                openTool("ledger");
            });
            head.addView(del);
            c.addView(head);
            c.addView(tv(e.date + (e.note.isEmpty() ? "" : " · " + e.note), 13, MUTED, false));
            content.addView(c);
        }
        if (entries.isEmpty()) content.addView(tv("还没有记录，记下第一笔吧。数据只存本机。", 13, MUTED, false));
    }

    void toolHabit() {
        EditText name = input("新习惯，如：晨跑 / 背单词 / 早睡", false);
        content.addView(name);
        Button add = btn("添加习惯 ◆", true);
        add.setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) { toast("先写习惯名称"); return; }
            try {
                JSONArray a2 = loadJsonArray("habits");
                a2.put(new JSONObject().put("id", System.currentTimeMillis())
                        .put("name", n).put("days", new JSONArray()));
                saveJsonArray("habits", a2);
                openTool("habit");
            } catch (Exception e) { toast("添加失败"); }
        });
        content.addView(add);
        JSONArray habits = loadJsonArray("habits");
        if (habits.length() == 0) {
            content.addView(tv("还没有习惯。添加一个，每天打卡，看看能连续多少天。", 13, MUTED, false));
        }
        for (int i = 0; i < habits.length(); i++) {
            JSONObject h = habits.optJSONObject(i);
            if (h == null) continue;
            java.util.Set<String> days = new java.util.HashSet<>();
            JSONArray darr = h.optJSONArray("days");
            if (darr != null) for (int j = 0; j < darr.length(); j++) days.add(darr.optString(j));
            boolean todayDone = days.contains(todayKey());
            int streak = LifeCore.habitStreak(days, todayKey());
            LinearLayout c = card();
            c.addView(tv(h.optString("name"), 16, TEXT, true));
            c.addView(tv("连续 " + streak + " 天 · 累计打卡 " + days.size() + " 天"
                    + (todayDone ? " · 今天已打卡 ✓" : " · 今天还没打卡"), 13, MUTED, false));
            LinearLayout r = row();
            Button check = chip(todayDone ? "取消今日打卡" : "今日打卡 ✓", todayDone);
            final long hid = h.optLong("id");
            check.setOnClickListener(v -> {
                JSONArray a2 = loadJsonArray("habits");
                for (int j = 0; j < a2.length(); j++) {
                    JSONObject o = a2.optJSONObject(j);
                    if (o != null && o.optLong("id") == hid) {
                        java.util.Set<String> set = new java.util.HashSet<>();
                        JSONArray da = o.optJSONArray("days");
                        if (da != null) for (int k = 0; k < da.length(); k++) set.add(da.optString(k));
                        LifeCore.toggleHabitDay(set, todayKey());
                        try { o.put("days", new JSONArray(set)); } catch (Exception ignored) { }
                    }
                }
                saveJsonArray("habits", a2);
                openTool("habit");
            });
            r.addView(check);
            Button del = chip("删除", false);
            del.setOnClickListener(v -> {
                JSONArray a2 = new JSONArray();
                JSONArray old = loadJsonArray("habits");
                for (int j = 0; j < old.length(); j++) {
                    JSONObject o = old.optJSONObject(j);
                    if (o != null && o.optLong("id") != hid) a2.put(o);
                }
                saveJsonArray("habits", a2);
                openTool("habit");
            });
            r.addView(del);
            c.addView(r);
            content.addView(c);
        }
    }

    void toolCountdown() {
        EditText name = input("名称，如：考试 / 旅行 / 生日", false);
        content.addView(name);
        EditText date = input("日期，格式 2026-12-25", false);
        content.addView(date);
        Button add = btn("添加倒数日 ◆", true);
        add.setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            String d = date.getText().toString().trim();
            if (n.isEmpty() || LifeCore.daysUntil(todayKey(), d) == Long.MIN_VALUE) {
                toast("请填写名称与正确日期（2026-12-25）");
                return;
            }
            try {
                JSONArray a2 = loadJsonArray("countdowns");
                a2.put(new JSONObject().put("id", System.currentTimeMillis())
                        .put("name", n).put("date", d));
                saveJsonArray("countdowns", a2);
                openTool("countdown");
            } catch (Exception e) { toast("添加失败"); }
        });
        content.addView(add);
        JSONArray list = loadJsonArray("countdowns");
        if (list.length() == 0) {
            content.addView(tv("还没有倒数日。把重要日子记下来，每天看一眼还剩多少天。", 13, MUTED, false));
        }
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            long days = LifeCore.daysUntil(todayKey(), o.optString("date"));
            LinearLayout c = card();
            LinearLayout head = row();
            head.addView(tv(o.optString("name"), 16, TEXT, true));
            Button del = chip("删除", false);
            final long cid = o.optLong("id");
            del.setOnClickListener(v -> {
                JSONArray a2 = new JSONArray();
                JSONArray old = loadJsonArray("countdowns");
                for (int j = 0; j < old.length(); j++) {
                    JSONObject x = old.optJSONObject(j);
                    if (x != null && x.optLong("id") != cid) a2.put(x);
                }
                saveJsonArray("countdowns", a2);
                openTool("countdown");
            });
            head.addView(del);
            c.addView(head);
            c.addView(tv(days > 0 ? "⏳ 还有 " + days + " 天（" + o.optString("date") + "）"
                    : days == 0 ? "🎉 就是今天！"
                    : "已过去 " + (-days) + " 天（" + o.optString("date") + "）", 14, BLUE, true));
            content.addView(c);
        }
    }

    void recordFocusToday(int minutes) {
        try {
            JSONObject byDay = new JSONObject(prefs.getString("focus_by_day", "{}"));
            byDay.put(todayKey(), byDay.optInt(todayKey(), 0) + minutes);
            prefs.edit().putString("focus_by_day", byDay.toString()).apply();
        } catch (Exception ignored) { }
    }

    void toolFocusChart() {
        java.util.Map<String, Integer> byDay = new java.util.HashMap<>();
        try {
            JSONObject o = new JSONObject(prefs.getString("focus_by_day", "{}"));
            java.util.Iterator<String> keys = o.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                byDay.put(k, o.optInt(k, 0));
            }
        } catch (Exception ignored) { }
        LifeCore.ChartData data = LifeCore.focusChart(byDay, todayKey(), 7);
        content.addView(tv("近 7 天专注共 " + data.total + " 分钟（累计 "
                + prefs.getInt("focus_minutes", 0) + " 分钟）", 15, TEXT, true));
        content.addView(new FocusChartView(this, data));
        content.addView(tv("在「番茄专注」完成一次 25 分钟专注，这里就会多一根柱子。", 13, MUTED, false));
        Button go = btn("去专注 ⏱", true);
        go.setOnClickListener(v -> openTool("pomodoro"));
        content.addView(go);
    }

    /** Canvas bar chart for the last 7 days of focus minutes. */
    class FocusChartView extends View {
        private final LifeCore.ChartData data;
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        FocusChartView(Context ctx, LifeCore.ChartData data) {
            super(ctx);
            this.data = data;
            setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));
            setContentDescription("近7天专注柱状图，共" + data.total + "分钟");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            int n = Math.max(1, data.values.size());
            float slot = (float) w / n;
            float barW = slot * 0.55f;
            float baseY = h - dp(28);
            float topY = dp(24);
            int max = Math.max(25, data.max);
            textPaint.setColor(MUTED);
            textPaint.setTextSize(dp(11));
            textPaint.setTextAlign(Paint.Align.CENTER);
            barPaint.setColor(CARD2);
            canvas.drawRect(dp(4), baseY, w - dp(4), baseY + dp(2), barPaint);
            for (int i = 0; i < data.values.size(); i++) {
                int v = data.values.get(i);
                float cx = slot * i + slot / 2f;
                float barH = (baseY - topY) * v / max;
                barPaint.setColor(i == data.values.size() - 1 ? BLUE : PURPLE);
                if (v > 0) {
                    canvas.drawRoundRect(cx - barW / 2f, baseY - barH,
                            cx + barW / 2f, baseY, dp(6), dp(6), barPaint);
                }
                textPaint.setColor(TEXT);
                canvas.drawText(String.valueOf(v), cx, baseY - barH - dp(6), textPaint);
                textPaint.setColor(MUTED);
                canvas.drawText(data.labels.get(i), cx, h - dp(8), textPaint);
            }
        }
    }

    // ------------------------------------------------------------ 长期记忆页

    // ------------------------------------------------------------ v3 agent tools
    void toolAgentPlan() {
        content.addView(tv(tr("输入目标，我在本地拆成可勾选清单；勾选状态保存在本机。复杂目标也可切高级模型在对话里细化。",
                "Enter a goal; I split it into a checkable list on-device. Progress is saved locally."),
                13, MUTED, false));
        EditText goal = input(tr("目标，如：准备期末考试：复习数学、背单词、做真题",
                "Goal, e.g. Prepare for finals: math, words, past papers"), true);
        goal.setText(prefs.getString("agent_plan_goal", ""));
        content.addView(goal);
        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        Runnable renderPlan = () -> {
            listBox.removeAllViews();
            String saved = prefs.getString("agent_plan_steps", "");
            if (saved.isEmpty()) {
                listBox.addView(tv(tr("还没有清单，输入目标点「拆解」。",
                        "No list yet. Enter a goal and tap Break down."), 13, MUTED, false));
                return;
            }
            String[] lines = saved.split("\n");
            int doneCount = 0;
            for (String ln : lines) if (ln.startsWith("1|")) doneCount++;
            listBox.addView(tv(tr("进度 " + doneCount + " / " + lines.length,
                    "Progress " + doneCount + " / " + lines.length), 14, BLUE, true));
            for (int i = 0; i < lines.length; i++) {
                final int idx = i;
                boolean done = lines[i].startsWith("1|");
                String label = lines[i].length() > 2 ? lines[i].substring(2) : lines[i];
                LinearLayout r = row();
                CheckBox cb = new CheckBox(this);
                cb.setChecked(done);
                cb.setMinHeight(dp(48));
                cb.setMinWidth(dp(48));
                cb.setContentDescription(label);
                cb.setOnCheckedChangeListener((btn, checked) -> {
                    String[] cur = prefs.getString("agent_plan_steps", "").split("\n");
                    if (idx < cur.length) {
                        cur[idx] = (checked ? "1|" : "0|")
                                + (cur[idx].length() > 2 ? cur[idx].substring(2) : cur[idx]);
                        prefs.edit().putString("agent_plan_steps",
                                String.join("\n", cur)).apply();
                    }
                });
                r.addView(cb);
                TextView lt = tv(label, 15, done ? MUTED : TEXT, false);
                lt.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                r.addView(lt);
                listBox.addView(r);
            }
        };
        Button go = btn(tr("拆解为清单 ◆", "Break down ◆"), true);
        go.setOnClickListener(v -> {
            String g = goal.getText().toString().trim();
            if (g.isEmpty()) { toast(tr("先输入目标", "Enter a goal first")); return; }
            Moderation.Hit hit = checkModeration(g);
            if (hit != null) { logModeration("输入", hit); toast(Texts.REFUSAL); return; }
            StringBuilder sb = new StringBuilder();
            for (String step : AgentCore.decomposeTask(g)) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("0|").append(step);
            }
            prefs.edit().putString("agent_plan_goal", g)
                    .putString("agent_plan_steps", sb.toString()).apply();
            renderPlan.run();
        });
        content.addView(go);
        content.addView(listBox);
        renderPlan.run();
    }

    void toolChart() {
        content.addView(tv(tr("每行「名称: 数值」（支持 CSV），本地绘制柱状/折线/饼图，不联网。",
                "One \"Name: value\" per line (CSV works). Drawn on-device."),
                13, MUTED, false));
        EditText data = input("一月: 120\n二月: 180\n三月: 150", true);
        data.setTypeface(Typeface.MONOSPACE);
        content.addView(data);
        LinearLayout chartBox = new LinearLayout(this);
        chartBox.setOrientation(LinearLayout.VERTICAL);
        final String[] chartType = {"bar"};
        LinearLayout typeRow = row();
        Runnable renderChart = () -> {
            chartBox.removeAllViews();
            java.util.List<AgentCore.ChartPoint> pts =
                    AgentCore.parseChartData(data.getText().toString());
            if (pts.isEmpty()) {
                chartBox.addView(tv(tr("暂无可画数据，检查格式：每行「名称: 数值」。",
                        "No data yet. Format: Name: value per line."), 13, MUTED, false));
                return;
            }
            chartBox.addView(tv(AgentCore.chartSummary(pts), 14, TEXT, false));
            ChartView cv = new ChartView(pts, chartType[0]);
            cv.setContentDescription(tr("图表：", "Chart: ") + AgentCore.chartSummary(pts));
            chartBox.addView(cv);
        };
        for (String[] ct : new String[][]{{"柱状图", "bar"}, {"折线图", "line"}, {"饼图", "pie"}}) {
            Button b = chip(ct[0], ct[1].equals(chartType[0]));
            b.setOnClickListener(v -> { chartType[0] = ct[1]; openToolKeep("chart", data, chartType[0]); });
            typeRow.addView(b);
        }
        content.addView(typeRow);
        Button go = btn(tr("生成图表 ◆", "Draw chart ◆"), true);
        go.setOnClickListener(v -> renderChart.run());
        content.addView(go);
        content.addView(chartBox);
    }

    /** Re-open chart tool preserving input (type switch). */
    void openToolKeep(String id, EditText keep, String chartType) {
        String text = keep.getText().toString();
        openTool(id);
        // find the data input (first EditText in content) and restore + draw
        for (int i = 0; i < content.getChildCount(); i++) {
            View v = content.getChildAt(i);
            if (v instanceof EditText) {
                ((EditText) v).setText(text);
                break;
            }
        }
        toast(tr("已切换图表类型，点「生成图表」刷新", "Type switched; tap Draw to refresh"));
    }

    void toolMindmap() {
        EditText topic = input(tr("主题，如：学好英语", "Topic, e.g. Learn English"), false);
        content.addView(topic);
        EditText outline = input(tr("分支（每行一个，缩进两格为下级，可留空用模板）\n听说\n  听力\n  口语\n读写",
                "Branches, one per line; indent for sub-branches (optional)"), true);
        content.addView(outline);
        TextView result = resultBox();
        result.setTypeface(Typeface.MONOSPACE);
        Button go = btn(tr("生成导图 ◆", "Build map ◆"), true);
        go.setOnClickListener(v -> {
            String t = topic.getText().toString().trim();
            if (t.isEmpty()) { toast(tr("先填主题", "Enter a topic first")); return; }
            Moderation.Hit hit = checkModeration(t + outline.getText());
            if (hit != null) { logModeration("输入", hit); result.setText(Texts.REFUSAL); return; }
            result.setText(AgentCore.mindMap(t, outline.getText().toString()));
        });
        content.addView(go);
        content.addView(result);
        addCopyShare(content, result);
    }

    void toolWebSearch() {
        content.addView(tv(tr("诚实说明：Arden 本身不能直接上网浏览。这里打开搜索链接由浏览器完成搜索；"
                        + "若你在「我的 → 个性化与搜索」填了自备搜索 API，对话的联网搜索模式会调用它并展示摘要。",
                "Honest note: Arden cannot browse directly. This opens a search link; "
                        + "with your own search API configured, chat search mode calls it."),
                13, MUTED, false));
        EditText q = input(tr("搜索关键词", "Search keywords"), false);
        content.addView(q);
        LinearLayout engines = row();
        String cur = prefs.getString("search_engine", "bing");
        for (String[] e : new String[][]{{"Bing", "bing"}, {"Google", "google"},
                {"百度", "baidu"}, {"DuckDuckGo", "duckduckgo"}}) {
            Button b = chip(e[0], e[1].equals(cur));
            b.setOnClickListener(v -> {
                prefs.edit().putString("search_engine", e[1]).apply();
                openTool("websearch");
            });
            engines.addView(b);
        }
        content.addView(hscroll(engines));
        Button go = btn(tr("打开搜索链接 🔎", "Open search link 🔎"), true);
        go.setOnClickListener(v -> {
            String query = q.getText().toString().trim();
            if (query.isEmpty()) { toast(tr("先输入关键词", "Enter keywords first")); return; }
            Moderation.Hit hit = checkModeration(query);
            if (hit != null) { logModeration("输入", hit); toast(Texts.REFUSAL); return; }
            String url = AgentCore.searchUrl(
                    prefs.getString("search_engine", "bing"), query);
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
            } catch (Exception e) {
                toast(tr("无法打开浏览器", "Cannot open browser"));
            }
        });
        content.addView(go);
        Button settings = btn(tr("自备搜索 API 设置", "Search API settings"), false);
        settings.setOnClickListener(v -> showTab(4));
        content.addView(settings);
    }

    /** 用户画像页：记忆汇总 + 风格/指令概览，条目可去记忆页编辑。 */
    void pageProfile() {
        tab = 4;
        buildNav();
        content.removeAllViews();
        Button back = chip(tr("← 返回我的", "← Back"), false);
        back.setOnClickListener(v -> showTab(4));
        content.addView(back);
        content.addView(tv(tr("◉ 用户画像", "◉ Your profile"), 20, TEXT, true));
        content.addView(tv(tr("画像由长期记忆汇总；登录时记忆会云同步，未登录只存本机。改错了随时去记忆页编辑或删除。",
                "Built from long-term memory; synced to your cloud account only when signed in. Edit or delete anytime."),
                13, MUTED, false));
        LinearLayout card1 = card();
        TextView profile = tv(MemoryCore.profileText(loadMemory()), 15, TEXT, false);
        profile.setTextIsSelectable(true);
        card1.addView(profile);
        content.addView(card1);
        LinearLayout card2 = card();
        card2.addView(tv(tr("回复风格：", "Reply style: ")
                + (replyStyle().isEmpty() ? tr("默认", "Default") : replyStyle()),
                15, TEXT, true));
        card2.addView(tv(tr("自定义指令：", "Custom instruction: ")
                + (customInstruction().isEmpty()
                        ? tr("未设置", "Not set") : customInstruction()),
                14, MUTED, false));
        content.addView(card2);
        Button editMemory = btn(tr("编辑记忆条目", "Edit memory entries"), true);
        editMemory.setOnClickListener(v -> pageMemory());
        content.addView(editMemory);
        Button settings = btn(tr("风格与指令设置", "Style & instruction settings"), false);
        settings.setOnClickListener(v -> showTab(4));
        content.addView(settings);
    }

    void pageMemory() {
        tab = 4;
        buildNav();
        content.removeAllViews();
        Button back = chip(tr("← 返回", "← Back"), false);
        back.setOnClickListener(v -> showTab(4));
        content.addView(back);
        content.addView(tv(tr("🧠 长期记忆", "🧠 Long-term Memory"), 20, TEXT, true));
        content.addView(tv(tr("记忆保存在本机；未登录不上传，登录后随云同步长期保存。开启「注入对话」后，所选条目会随你的请求发送给你自己填写的模型服务商；随时可关、可删、可清空。",
                "Memory stays on this device when signed out and syncs to your cloud account when signed in. With injection on, selected entries are sent with your request to the model provider you configured. Turn it off, delete, or clear anytime."),
                13, MUTED, false));

        LinearLayout switches = card();
        switches.addView(switchRow(tr("记忆总开关", "Memory"), memoryOn(), on -> {
            prefs.edit().putBoolean("memory_on", on).apply();
            pageMemory();
        }));
        switches.addView(switchRow(tr("对话自动摘要（本地规则提取）", "Auto-summary from chat (local rules)"),
                memoryAuto(), on -> prefs.edit().putBoolean("memory_auto", on).apply()));
        switches.addView(switchRow(tr("注入对话上下文", "Inject into chat context"),
                memoryInject(), on -> prefs.edit().putBoolean("memory_inject", on).apply()));
        LinearLayout countRow = row();
        countRow.addView(tv(tr("注入条数：", "Inject count: "), 14, TEXT, false));
        for (int n : new int[]{5, 10, 20}) {
            Button b = chip(String.valueOf(n), memoryInjectCount() == n);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("memory_inject_count", n).apply();
                pageMemory();
            });
            countRow.addView(b);
        }
        switches.addView(countRow);
        content.addView(switches);

        LinearLayout addCard = card();
        addCard.addView(tv(tr("添加记忆", "Add memory"), 16, TEXT, true));
        LinearLayout catRow = row();
        for (String cname : MemoryCore.CATEGORIES) {
            Button b = chip(cname, cname.equals(pendingMemoryCat));
            b.setOnClickListener(v -> pageMemoryKeep(cname));
            catRow.addView(b);
        }
        addCard.addView(hscroll(catRow));
        EditText in = input(tr("如：称呼我为小明 / 我喜欢跑步 / 我的目标是考上大学",
                "e.g. Call me Alex / I like running"), false);
        addCard.addView(in);
        Button add = btn(tr("添加 ◆", "Add ◆"), true);
        add.setOnClickListener(v -> {
            if (checkModeration(in.getText().toString()) != null) {
                toast(Texts.REFUSAL);
                return;
            }
            java.util.List<MemoryCore.Entry> list = loadMemory();
            MemoryCore.Entry e = MemoryCore.add(list, pendingMemoryCat, in.getText().toString(),
                    System.currentTimeMillis());
            if (e == null) { toast(tr("内容为空或已存在", "Empty or duplicate")); return; }
            saveMemory(list);
            toast(tr("已记住", "Saved"));
            pageMemory();
        });
        addCard.addView(add);
        Button summarize = btn(tr("从当前对话生成摘要", "Summarize current chat"), false);
        summarize.setOnClickListener(v -> {
            java.util.List<String> userMsgs = new ArrayList<>();
            try {
                JSONArray ms = curSession().optJSONArray("messages");
                if (ms != null) for (int i = 0; i < ms.length(); i++) {
                    JSONObject m = ms.optJSONObject(i);
                    if (m != null && "user".equals(m.optString("r"))) userMsgs.add(m.optString("c"));
                }
            } catch (Exception ignored) { }
            String summary = safeDisplay(MemoryCore.summarizeConversation(userMsgs));
            if (Texts.REFUSAL.equals(summary)) summary = "";
            if (summary.isEmpty()) { toast(tr("当前对话还没有可摘要的内容", "Nothing to summarize yet")); return; }
            java.util.List<MemoryCore.Entry> list = loadMemory();
            if (MemoryCore.add(list, "摘要", summary, System.currentTimeMillis()) == null) {
                toast(tr("摘要已存在", "Summary already saved"));
                return;
            }
            saveMemory(list);
            toast(tr("摘要已存入记忆", "Summary saved to memory"));
            pageMemory();
        });
        addCard.addView(summarize);
        content.addView(addCard);

        LinearLayout filterRow = row();
        for (String cname : new String[]{"全部", "称呼", "偏好", "目标", "摘要", "其他"}) {
            Button b = chip(cname, cname.equals(memoryCategory));
            b.setOnClickListener(v -> { memoryCategory = cname; pageMemory(); });
            filterRow.addView(b);
        }
        content.addView(hscroll(filterRow));

        java.util.List<MemoryCore.Entry> list = loadMemory();
        java.util.List<MemoryCore.Entry> shown = MemoryCore.byCategory(list,
                "全部".equals(memoryCategory) ? null : memoryCategory);
        if (shown.isEmpty()) {
            content.addView(tv(tr("这里还没有记忆。添加一条，或在对话里说「我喜欢…」「我的目标是…」，开启自动摘要后会自动记住。",
                    "No memories here yet. Add one, or say \"I like…\" in chat with auto-summary on."),
                    13, MUTED, false));
        }
        for (int i = shown.size() - 1; i >= 0; i--) {
            MemoryCore.Entry e = shown.get(i);
            LinearLayout c = card();
            c.addView(tv("[" + e.category + "] " + safeDisplay(e.text), 15, TEXT, false));
            LinearLayout r = row();
            Button edit = chip(tr("编辑", "Edit"), false);
            edit.setOnClickListener(v -> {
                EditText ein = input(tr("修改记忆内容", "Edit memory"), false);
                ein.setText(e.text);
                new AlertDialog.Builder(this).setTitle(tr("编辑记忆", "Edit memory")).setView(ein)
                        .setPositiveButton(tr("保存", "Save"), (d, w) -> {
                            if (checkModeration(ein.getText().toString()) != null) {
                                toast(Texts.REFUSAL);
                                return;
                            }
                            java.util.List<MemoryCore.Entry> l2 = loadMemory();
                            if (MemoryCore.update(l2, e.id, e.category, ein.getText().toString())) {
                                saveMemory(l2);
                                toast(tr("已更新", "Updated"));
                            }
                            pageMemory();
                        })
                        .setNegativeButton(tr("取消", "Cancel"), null).show();
            });
            r.addView(edit);
            Button del = chip(tr("删除", "Delete"), false);
            del.setOnClickListener(v -> {
                java.util.List<MemoryCore.Entry> l2 = loadMemory();
                MemoryCore.delete(l2, e.id);
                recordTombstone(SyncCore.KIND_MEMORY, String.valueOf(e.id));
                saveMemory(l2);
                pageMemory();
            });
            r.addView(del);
            c.addView(r);
            content.addView(c);
        }

        Button clear = btn(tr("清除全部记忆", "Clear all memory"), false);
        clear.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(tr("清除全部记忆？", "Clear all memory?"))
                .setMessage(tr("本机保存的全部记忆条目将被删除，无法恢复。",
                        "All memory entries on this device will be deleted. This cannot be undone."))
                .setPositiveButton(tr("清除", "Clear"), (d, w) -> {
                    java.util.List<MemoryCore.Entry> l2 = loadMemory();
                    for (MemoryCore.Entry e : l2) {
                        recordTombstone(SyncCore.KIND_MEMORY, String.valueOf(e.id));
                    }
                    MemoryCore.clearAll(l2);
                    saveMemory(l2);
                    toast(tr("已清除", "Cleared"));
                    pageMemory();
                })
                .setNegativeButton(tr("取消", "Cancel"), null).show());
        content.addView(clear);
    }

    private String pendingMemoryCat = "偏好";

    void pageMemoryKeep(String cat) {
        pendingMemoryCat = cat;
        pageMemory();
    }

    View switchRow(String label, boolean on, java.util.function.Consumer<Boolean> setter) {
        LinearLayout r = row();
        TextView t = tv(label, 14, TEXT, false);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(t);
        Button b = chip(on ? tr("开", "On") : tr("关", "Off"), on);
        b.setOnClickListener(v -> {
            setter.accept(!on);
            b.setText(!on ? tr("开", "On") : tr("关", "Off"));
            b.setBackground(!on ? gradient() : round(CARD2, 16));
            b.setTextColor(!on ? Color.WHITE : MUTED);
        });
        r.addView(b);
        return r;
    }

    // ------------------------------------------------------------ discover
    void pageDiscover() {
        content.addView(tv(tr("发现", "Discover"), 20, TEXT, true));
        String[] topic = ContentCore.dailyTopic(System.currentTimeMillis() / 86400000L);
        LinearLayout dailyCard = card();
        dailyCard.setBackground(gradient());
        dailyCard.addView(tv(tr("☀ 每日话题 · ", "☀ Daily Topic · ") + topic[0], 13, Color.WHITE, true));
        dailyCard.addView(tv(topic[1], 18, Color.WHITE, true));
        dailyCard.addView(tv(topic[2], 14, Color.WHITE, false));
        dailyCard.setOnClickListener(v -> { pendingPrompt = topic[2]; showTab(1); });
        content.addView(dailyCard);
        LinearLayout entries = row();
        String[][] entryTools = {{"🎯 学习计划", "studyplan"}, {"🏃 健身", "fitness"},
                {"🍱 食谱周计划", "mealweek"}, {"🧳 旅行", "travel"},
                {"🎤 面试模拟", "interview"}, {"⚖ 辩论", "debate"},
                {"🧾 记账", "ledger"}, {"✅ 打卡", "habit"}};
        for (String[] e : entryTools) {
            Button b = chip(e[0], false);
            b.setOnClickListener(v -> openTool(e[1]));
            entries.addView(b);
        }
        content.addView(hscroll(entries));
        content.addView(tv("提示词灵感库", 20, TEXT, true));
        content.addView(tv("点任意卡片，带入对话直接提问。共 " + Texts.PROMPT_LIBRARY.length + " 条原创提示词。", 13, MUTED, false));
        java.util.LinkedHashSet<String> cats = new java.util.LinkedHashSet<>();
        cats.add("全部");
        for (String[] p : Texts.PROMPT_LIBRARY) cats.add(p[0]);
        LinearLayout chips = row();
        for (String cat : cats) {
            Button c = chip(cat, cat.equals(discoverCategory));
            c.setOnClickListener(v -> { discoverCategory = cat; showTab(3); });
            chips.addView(c);
        }
        content.addView(hscroll(chips));
        for (String[] p : Texts.PROMPT_LIBRARY) {
            if (!"全部".equals(discoverCategory) && !p[0].equals(discoverCategory)) continue;
            LinearLayout c = card();
            c.addView(tv(p[0], 12, BLUE, true));
            c.addView(tv(p[1], 15, TEXT, false));
            c.setOnClickListener(v -> { pendingPrompt = p[1]; showTab(1); });
            content.addView(c);
        }
    }

    // ------------------------------------------------------------ mine
    void pageMine() {
        content.addView(tv(tr("我的", "Me"), 20, TEXT, true));
        content.addView(tv(tr("Arden AI 4.1.2 · Arden LLC · ardenchen2026@qq.com",
                "Arden AI 4.1.2 · Arden LLC · ardenchen2026@qq.com"), 12, MUTED, false));
        content.addView(sectionTitle("账号与云同步", "Account & Cloud Sync"));
        String email = prefs.getString("account_email", "");
        boolean loggedIn = signedIn();
        LinearLayout account = card();
        account.addView(tv(loggedIn ? email : tr("未登录（游客）", "Not signed in (guest)"),
                17, TEXT, true));
        account.addView(tv(loggedIn
                ? tr("已登录 ◆ 对话、记忆、收藏与设置会长期保存在云端，多设备一致；API Key 不上传。",
                        "Signed in ◆ chats, memory, favorites and settings are kept in the cloud across devices; API keys never upload.")
                : tr("游客可使用全部本地功能，数据只存本机。登录后对话/记忆/收藏/设置自动云同步长期保存。",
                        "Guests can use all local features; data stays on this device. Sign in to sync chats/memory/favorites/settings to the cloud."),
                13, MUTED, false));
        account.addView(tv(syncStatusText(), 13, BLUE, true));
        if (!loggedIn) {
            EditText em = input(tr("邮箱", "Email"), false);
            em.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
            account.addView(em);
            EditText pw = input(tr("密码（至少6位）", "Password (6+ characters)"), false);
            pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            account.addView(pw);
            LinearLayout r = row();
            Button login = btn(tr("登录", "Sign In"), true);
            login.setOnClickListener(v -> doAuth(em, pw, false));
            r.addView(login);
            Button register = btn(tr("注册", "Register"), false);
            register.setOnClickListener(v -> doAuth(em, pw, true));
            r.addView(register);
            Button forgot = btn(tr("忘记密码", "Forgot password"), false);
            forgot.setOnClickListener(v -> doRecover(em));
            r.addView(forgot);
            account.addView(hscroll(r));
            account.addView(tv(tr("注册后请去邮箱点击验证链接再登录；忘记密码会收到重置邮件。年龄提示：未满 18 岁请在监护人指导下使用；监护人可在下方开启青少年模式。",
                    "After registering, tap the verification link in your email, then sign in. Forgot password sends a reset email. Under 18: use under guardian guidance; Youth Mode is below."),
                    12, MUTED, false));
        } else {
            LinearLayout r1 = row();
            Button syncBtn = btn(syncing ? tr("同步中…", "Syncing…")
                    : tr("立即同步", "Sync Now"), true);
            syncBtn.setEnabled(!syncing);
            syncBtn.setOnClickListener(v -> syncNow(true));
            r1.addView(syncBtn);
            Button changePw = btn(tr("修改密码", "Change password"), false);
            changePw.setOnClickListener(v -> showChangePassword());
            r1.addView(changePw);
            account.addView(hscroll(r1));
            LinearLayout r2 = row();
            Button logout = btn(tr("退出登录", "Sign Out"), false);
            logout.setOnClickListener(v -> doLogout());
            r2.addView(logout);
            Button deleteAcc = btn(tr("注销账号", "Delete account"), false);
            deleteAcc.setOnClickListener(v -> confirmDeleteAccount());
            r2.addView(deleteAcc);
            account.addView(hscroll(r2));
            account.addView(tv(tr("退出登录只清除本机令牌，云端数据保留；注销账号将删除云端同步数据与账号，不可恢复（本地数据保留在本机）。",
                    "Sign out only clears this device's tokens; cloud data stays. Deleting the account removes cloud sync data and the account irreversibly (local data stays)."),
                    12, MUTED, false));
        }
        content.addView(account);

        content.addView(sectionTitle("模型与 API（高级）", "Model & API (advanced)"));
        LinearLayout api = card();
        api.addView(tv(tr("当前模型", "Current Model"), 16, TEXT, true));
        api.addView(modelBar());
        api.addView(tv(tr("高级模型（可选）：选预设 → 填你的 API Key → 保存，即可切换使用云端模型。Key 仅加密保存在本机，不上传。不填也完全没关系，免费模型本地运行、打开就能聊。",
                "Advanced model (optional): pick a preset, enter your API key, and save to use a cloud model. Your key stays encrypted on this device. No key is fine too — the Free Model runs on-device and chats right away."),
                13, MUTED, false));
        api.addView(tv("使用 Arden 网关时，网关令牌就填在下方 API Key 框里。", 13, MUTED, false));
        // 模型预设（v1.3.0）：全球通用 AI 助手定位，用户自备 Key；
        // 预设只填接口地址+推荐模型名，各服务可用性以其官方条款为准。
        String[][] presets = Catalog.MODEL_PRESETS;
        EditText base = input("接口地址，如 https://api.deepseek.com/v1", false);
        base.setText(apiBase());
        EditText model = input("模型名，如 deepseek-chat", false);
        model.setText(apiModel());
        LinearLayout pr = row();
        for (String[] preset : presets) {
            Button b = chip(preset[0], false);
            b.setOnClickListener(v -> {
                if (!preset[1].isEmpty()) base.setText(preset[1]);
                if (!preset[2].isEmpty()) model.setText(preset[2]);
                toast("Arden 网关".equals(preset[0])
                        ? "已填入 Arden 网关预设，请在 API Key 框填网关令牌"
                        : "自定义".equals(preset[0])
                                ? "自定义接口：请填写地址、模型名与你的 Key"
                                : "已填入 " + preset[0] + " 预设，请填你的 Key");
            });
            pr.addView(b);
        }
        api.addView(hscroll(pr));
        api.addView(base);
        api.addView(model);
        EditText key = input(hasKey() ? "API Key（已保存，留空不修改）" : "API Key（只存本机）", false);
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        api.addView(key);
        LinearLayout kr = row();
        Button save = btn(tr("保存设置", "Save"), true);
        save.setOnClickListener(v -> {
            String newBase = base.getText().toString().trim();
            // v4.1.1 接口地址仅允许 https（防明文劫持 Key），且不同步上云
            if (!newBase.isEmpty() && !newBase.toLowerCase(Locale.ROOT).startsWith("https://")) {
                toast(tr("接口地址必须以 https:// 开头", "API endpoint must start with https://"));
                return;
            }
            prefs.edit().putString("api_base", newBase)
                    .putString("api_model", model.getText().toString().trim()).apply();
            String k = key.getText().toString().trim();
            if (!k.isEmpty()) {
                SecureStore.putApiKey(this, k);
                setModelMode(false);
            }
            toast(tr("已保存", "Saved"));
            showTab(4);
        });
        kr.addView(save);
        Button clearKey = btn(tr("清除 Key", "Clear Key"), false);
        clearKey.setOnClickListener(v -> { SecureStore.putApiKey(this, ""); setModelMode(true); toast("Key 已清除，已切回免费模型"); showTab(4); });
        kr.addView(clearKey);
        api.addView(kr);
        // v4.1 API 优化：连接测试 / 模型列表 / 网关健康 / 参数 / 用量
        LinearLayout tr2 = row();
        Button testBtn = btn(tr("连接测试（当前预设）", "Test connection"), false);
        testBtn.setOnClickListener(v -> {
            String k = key.getText().toString().trim();
            if (k.isEmpty()) k = SecureStore.getApiKey(this);
            String b = base.getText().toString().trim();
            String m = model.getText().toString().trim();
            toast(tr("测试中…", "Testing…"));
            String keyFinal = k;
            io.execute(() -> {
                AiClient.TestResult r = AiClient.testConnection(
                        b, keyFinal, m, apiOptions());
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle(tr("连接测试", "Connection test"))
                        .setMessage(r.message)
                        .setPositiveButton(tr("知道了", "OK"), null).show());
            });
        });
        tr2.addView(testBtn);
        Button modelsBtn = btn(tr("拉取模型列表", "Fetch models"), false);
        modelsBtn.setOnClickListener(v -> {
            String k = key.getText().toString().trim();
            if (k.isEmpty()) k = SecureStore.getApiKey(this);
            String b = base.getText().toString().trim();
            toast(tr("拉取中…", "Fetching…"));
            String keyFinal = k;
            io.execute(() -> {
                try {
                    java.util.List<String> models =
                            AiClient.listModels(b, keyFinal, apiOptions());
                    runOnUiThread(() -> {
                        if (models.isEmpty()) {
                            toast(tr("接口未返回模型列表", "No models returned"));
                            return;
                        }
                        new AlertDialog.Builder(this)
                                .setTitle(tr("选择模型（共 " + models.size() + " 个）",
                                        "Pick a model (" + models.size() + ")"))
                                .setItems(models.toArray(new String[0]),
                                        (d, which) -> {
                                            model.setText(models.get(which));
                                            toast(tr("已填入模型：", "Model: ")
                                                    + models.get(which));
                                        })
                                .setNegativeButton(tr("取消", "Cancel"), null)
                                .show();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> toast(e.getMessage() == null
                            ? tr("拉取失败", "Fetch failed") : e.getMessage()));
                }
            });
        });
        tr2.addView(modelsBtn);
        Button healthBtn = btn(tr("网关健康检查", "Gateway health"), false);
        healthBtn.setOnClickListener(v -> {
            String b = base.getText().toString().trim();
            toast(tr("检查中…", "Checking…"));
            io.execute(() -> {
                AiClient.TestResult r = AiClient.healthCheck(b, apiOptions());
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle(tr("网关健康检查", "Gateway health"))
                        .setMessage(r.message)
                        .setPositiveButton(tr("知道了", "OK"), null).show());
            });
        });
        tr2.addView(healthBtn);
        api.addView(hscroll(tr2));

        api.addView(tv(tr("温度（越低越精确，越高越发散）", "Temperature"), 14, TEXT, true));
        LinearLayout tempRow = row();
        float curTemp = prefs.getFloat("api_temperature", 0.7f);
        for (float[] t : new float[][]{{0.2f}, {0.7f}, {1.0f}, {1.4f}}) {
            Button b = chip(String.valueOf(t[0]),
                    Math.abs(curTemp - t[0]) < 0.01f);
            b.setOnClickListener(v -> {
                prefs.edit().putFloat("api_temperature", t[0]).apply();
                showTab(4);
            });
            tempRow.addView(b);
        }
        api.addView(tempRow);
        api.addView(tv(tr("最大回复长度（token，默认不限）", "Max reply length"), 14, TEXT, true));
        LinearLayout maxRow = row();
        int curMax = prefs.getInt("api_max_tokens", 0);
        for (int n : new int[]{0, 512, 1024, 2048, 4096}) {
            Button b = chip(n == 0 ? tr("默认", "Default") : String.valueOf(n),
                    curMax == n);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("api_max_tokens", n).apply();
                showTab(4);
            });
            maxRow.addView(b);
        }
        api.addView(hscroll(maxRow));
        api.addView(tv(tr("请求超时（秒）", "Timeout (seconds)"), 14, TEXT, true));
        LinearLayout timeoutRow = row();
        int curTimeout = prefs.getInt("api_timeout_sec", 90);
        for (int n : new int[]{30, 60, 90, 180}) {
            Button b = chip(n + tr("秒", "s"), curTimeout == n);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("api_timeout_sec", n).apply();
                showTab(4);
            });
            timeoutRow.addView(b);
        }
        api.addView(timeoutRow);

        long usagePrompt = prefs.getLong("usage_prompt_tokens", 0);
        long usageReply = prefs.getLong("usage_reply_tokens", 0);
        int usageReq = prefs.getInt("usage_requests", 0);
        api.addView(tv(tr("用量估算（粗估，仅本地计数）：请求 " + usageReq
                        + " 次 · 输入约 " + usagePrompt + " token · 输出约 "
                        + usageReply + " token · 合计约 " + (usagePrompt + usageReply)
                        + " token。实际计费以服务商账单为准。",
                "Usage estimate (rough, local only): " + usageReq + " requests · ~"
                        + usagePrompt + " prompt tokens · ~" + usageReply
                        + " reply tokens. Billing follows your provider."),
                12, MUTED, false));
        LinearLayout usageRow = row();
        Button resetUsage = btn(tr("重置用量估算", "Reset usage"), false);
        resetUsage.setOnClickListener(v -> {
            prefs.edit().remove("usage_requests").remove("usage_prompt_tokens")
                    .remove("usage_reply_tokens").apply();
            showTab(4);
        });
        usageRow.addView(resetUsage);
        Button clearAllKeys = btn(tr("一键清除全部 Key", "Clear all keys"), false);
        clearAllKeys.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(tr("清除全部 Key？", "Clear all keys?"))
                .setMessage(tr("模型 API Key 与搜索 API Key 将从本机删除，并切回免费模型。账号登录不受影响。",
                        "Model and search API keys will be removed from this device; back to the Free Model. Your account stays signed in."))
                .setPositiveButton(tr("全部清除", "Clear all"), (d, w) -> {
                    SecureStore.clearAllKeys(this);
                    setModelMode(true);
                    toast(tr("全部 Key 已清除", "All keys cleared"));
                    showTab(4);
                })
                .setNegativeButton(tr("取消", "Cancel"), null).show());
        usageRow.addView(clearAllKeys);
        api.addView(hscroll(usageRow));
        StringBuilder keyGuide = new StringBuilder(tr(
                "获取 Key 的官方入口（请自行前往各平台官网注册/登录后创建 Key，本应用不代注册）：",
                "Where to get a key (register/sign in on each provider's official site yourself; the App does not register for you):"));
        for (String[] preset : Catalog.MODEL_PRESETS) {
            keyGuide.append("\n· ").append(preset[0]).append("：").append(preset[3]);
            if (!preset[4].isEmpty()) keyGuide.append("（").append(preset[4]).append("）");
        }
        keyGuide.append(tr("\n各服务商的可用地区、计费与内容规则以其官方条款为准。",
                "\nAvailability, billing, and content rules follow each provider's official terms."));
        api.addView(tv(keyGuide.toString(), 12, MUTED, false));
        content.addView(api);

        // ---- AI 回复语言（8 种）+ 长期记忆入口 ----
        content.addView(sectionTitle("语言", "Language"));
        LinearLayout langCard = card();
        langCard.addView(tv(tr("AI 回复语言", "AI Reply Language"), 16, TEXT, true));
        langCard.addView(tv(tr("选择后，AI 将始终用该语言回复，语音输入也跟随该语言。界面语言（中/英）在下方切换。",
                "The AI will always reply in the chosen language, and voice input follows it. Interface language (中文/English) is below."),
                13, MUTED, false));
        LinearLayout replyRow = row();
        for (String[] l : Catalog.REPLY_LANGUAGES) {
            Button b = chip(l[1], l[0].equals(replyLang()));
            b.setOnClickListener(v -> {
                prefs.edit().putString("reply_lang", l[0]).apply();
                toast(tr("回复语言：", "Reply language: ") + l[1]);
                showTab(4);
            });
            replyRow.addView(b);
        }
        langCard.addView(hscroll(replyRow));
        content.addView(langCard);

        content.addView(sectionTitle("记忆", "Memory"));
        LinearLayout memoryCard = card();
        memoryCard.addView(tv(tr("🧠 长期记忆", "🧠 Long-term Memory"), 16, TEXT, true));
        memoryCard.addView(tv(tr("已保存 " + loadMemory().size() + " 条 · "
                        + (memoryOn() ? "已开启" : "已关闭") + " · 登录后云同步，可增删改查、清除全部。",
                loadMemory().size() + " entries · " + (memoryOn() ? "On" : "Off")
                        + " · Syncs when signed in; add, edit, delete, or clear anytime."),
                13, MUTED, false));
        Button openMemory = btn(tr("管理记忆", "Manage Memory"), true);
        openMemory.setOnClickListener(v -> pageMemory());
        memoryCard.addView(openMemory);
        content.addView(memoryCard);

        // ---- 全球一致审核标准（只读）与语言 ----
        LinearLayout regionCard = card();
        regionCard.addView(tv(tr("审核标准与语言", "Moderation Standard & Language"), 16, TEXT, true));
        regionCard.addView(tv(tr("全球一致审核标准（只读）：单版本、全球同一套严格审核基线——违法有害拦截、内置敏感合规基础词库拦截（敏感历史/政治人物评价，外部词库可扩展）、客观中立，审核不可关闭，不做地区差异化放宽。青少年模式默认关闭，监护人可开启。",
                "One global moderation standard (read-only): a single version with the same strict baseline worldwide — illegal/harmful content blocked, built-in sensitive-compliance word list (sensitive history / political-figure evaluations, extendable via imports), objective neutrality, moderation cannot be turned off, and no regional relaxation. Youth Mode is off by default; guardians can enable it."), 13, MUTED, false));
        LinearLayout langRow = row();
        langRow.addView(tv(tr("语言：", "Language: "), 14, TEXT, false));
        Button langZh = chip("中文", !en());
        langZh.setOnClickListener(v -> {
            prefs.edit().putString("lang", "zh").apply();
            recreate();
        });
        langRow.addView(langZh);
        Button langEn = chip("English", en());
        langEn.setOnClickListener(v -> {
            prefs.edit().putString("lang", "en").apply();
            recreate();
        });
        langRow.addView(langEn);
        regionCard.addView(langRow);
        content.addView(regionCard);

        // ---- 内容审核 ----
        content.addView(sectionTitle("内容审核（不可关闭）", "Content Moderation (cannot be turned off)"));
        LinearLayout moderation = card();
        moderation.addView(tv(tr("内容审核", "Content Moderation"), 16, TEXT, true));
        moderation.addView(tv(tr("本地词库过滤你的输入与 AI 回复，命中统一只回复「本问题无法解答，我不知道！」，申诉入口在该条消息的菜单里。覆盖违法犯罪、色情低俗、暴力恐怖、赌博毒品、诈骗、未成年人保护等类别。三档判定：绝对拦截（未成年色情、制造武器/毒品、杀人自杀方法等，任何情况都拦）；明确违规（招嫖、办假证、刷单返利等，正当语境且无交易意图时放行）；话题词（赌博、电信诈骗等话题本身，带违规意图才拦）。另内置敏感合规基础词库（敏感历史事件、政治人物评价等，锁定严格拦截、正当语境不放行），运营方还可通过导入外部词库在此基础上扩展。",
                "Local word-list filtering for your inputs and AI replies across illegal activity, sexual content, violence/terrorism, gambling/drugs, fraud, and minor protection. Three tiers: absolute blocks (child sexual content, weapon/drug manufacturing, killing/suicide methods); clear violations (solicitation, fake IDs, rebate scams; allowed in legitimate context without transaction intent); topic terms (gambling, telecom fraud; blocked only with violation intent). A built-in sensitive-compliance word list (sensitive-history events, political-figure evaluations; locked-strict blocking, legitimate context does not exempt it) is also included, and the operator can extend it via imported word lists."), 13, MUTED, false));
        Button modLocked = btn(tr("内容审核：已开启（公开版审核不可关闭）",
                "Moderation: On (cannot be turned off in the public edition)"), true);
        modLocked.setOnClickListener(v -> toast(tr(
                "审核不可关闭：全球一致严格审核基线",
                "Moderation cannot be turned off: one strict baseline worldwide")));
        moderation.addView(modLocked);
        moderation.addView(tv(tr("🔒 审核级别锁定为严格（全球一致基线，不可调弱、不可关闭；含繁简/拆字/拼音等变形匹配）。正常知识、历史、法律、防诈骗、禁毒教育等讨论不误拦。",
                "🔒 Moderation level is locked to strict (one global baseline; cannot be weakened or turned off; includes traditional/split/pinyin evasion matching). Normal knowledge, history, law, anti-fraud and drug-prevention education are not blocked."), 12, MUTED, false));
        java.util.List<Moderation.CustomWord> customEntries = Moderation.parseCustomEntries(
                prefs.getString("mod_custom_words", "[]"));
        int customCount = 0;
        int sensitiveCount = 0;
        for (Moderation.CustomWord cw : customEntries) {
            if (cw.isSensitiveHistory()) sensitiveCount++; else customCount++;
        }
        moderation.addView(tv(tr("自定义词库：" + customCount + " 个词"
                        + (customCount == 0 ? "（尚未导入）" : "")
                        + "；敏感历史类：" + sensitiveCount + " 个词"
                        + (sensitiveCount == 0 ? "（尚未导入）" : ""),
                "Custom list: " + customCount + " terms"
                        + (customCount == 0 ? " (none imported)" : "")
                        + "; Sensitive history: " + sensitiveCount + " terms"
                        + (sensitiveCount == 0 ? " (none imported)" : "")), 13, MUTED, false));
        LinearLayout modRow1 = row();
        Button viewLog = btn(tr("查看拦截日志", "Block Log"), false);
        viewLog.setOnClickListener(v -> showTextPage(tr("拦截日志", "Block Log"), moderationLogText()));
        modRow1.addView(viewLog);
        Button clearLog = btn(tr("清除日志", "Clear Log"), false);
        clearLog.setOnClickListener(v -> {
            prefs.edit().remove("mod_log").apply();
            toast(tr("拦截日志已清除", "Block log cleared"));
            showTab(4);
        });
        modRow1.addView(clearLog);
        moderation.addView(hscroll(modRow1));
        LinearLayout modRow2 = row();
        Button importWords = btn(tr("导入外部词库", "Import Word List"), false);
        importWords.setOnClickListener(v -> pickModerationWordsFile());
        modRow2.addView(importWords);
        Button clearWords = btn(tr("清除自定义词库", "Clear Custom List"), false);
        clearWords.setOnClickListener(v -> {
            prefs.edit().remove("mod_custom_words").apply();
            toast(tr("自定义词库已清除", "Custom list cleared"));
            showTab(4);
        });
        modRow2.addView(clearWords);
        moderation.addView(hscroll(modRow2));
        LinearLayout modRow3 = row();
        Button viewFeedback = btn(tr("查看申诉反馈", "View Appeals"), false);
        viewFeedback.setOnClickListener(v -> showTextPage(tr("申诉反馈", "Appeals"), moderationFeedbackText()));
        modRow3.addView(viewFeedback);
        Button clearFeedback = btn(tr("清除申诉反馈", "Clear Appeals"), false);
        clearFeedback.setOnClickListener(v -> {
            prefs.edit().remove("mod_feedback").apply();
            toast(tr("申诉反馈已清除", "Appeals cleared"));
            showTab(4);
        });
        modRow3.addView(clearFeedback);
        Button feedbackLatest = btn(tr("申诉最近一次误拦", "Appeal Latest Block"), false);
        feedbackLatest.setOnClickListener(v -> feedbackLatestModeration());
        modRow3.addView(feedbackLatest);
        moderation.addView(hscroll(modRow3));
        LinearLayout modRow4 = row();
        Button viewReports = btn(tr("查看举报记录", "View Reports"), false);
        viewReports.setOnClickListener(v -> showTextPage(tr("举报记录", "Reports"), reportLogText()));
        modRow4.addView(viewReports);
        Button complaintInfo = btn(tr("投诉举报说明", "Complaints & Reports"), false);
        complaintInfo.setOnClickListener(v -> showTextPage(
                tr("投诉举报说明", "Complaints & Reports"),
                en() ? Texts.COMPLAINT_TEXT_EN : Texts.COMPLAINT_TEXT));
        modRow4.addView(complaintInfo);
        moderation.addView(hscroll(modRow4));
        moderation.addView(tv(tr("导入格式：txt 每行一词，或 JSON 字符串数组（如 [\"词1\",\"词2\"]），纯词为自定义词库、永远拦截。敏感历史类：txt 每行写「敏感历史:词」，或 JSON 对象数组 [{\"word\":\"词\",\"category\":\"敏感历史\"}]，按全球一致基线拦截。导入将替换现有自定义词库。合规责任在运营方，请按所在地法规完成备案与审核要求。",
                "Import format: txt one term per line, or a JSON string array ([\"term1\",\"term2\"]); plain terms are always blocked. Sensitive history: txt lines \"敏感历史:term\", or JSON objects [{\"word\":\"term\",\"category\":\"敏感历史\"}]; blocked under the one global baseline. Import replaces the current custom list. Compliance responsibility rests with the operator."), 12, MUTED, false));
        content.addView(moderation);

        // ---- 青少年模式 ----
        content.addView(sectionTitle("青少年模式", "Youth Mode"));
        LinearLayout youth = card();
        youth.addView(tv(tr("青少年模式", "Youth Mode"), 16, TEXT, true));
        youth.addView(tv(tr("开启后：强制严格审核级别、对话每日时长上限（本地计时，到限提示休息）、22:00-06:00 夜间使用提醒。关闭需算术验证防误关。未满 18 岁请在监护人指导下使用。",
                "When on: strict moderation enforced, daily chat time limit (local timing, rest prompt when reached), and night-use reminders 22:00-06:00. Turning off requires an arithmetic check. Users under 18 should use the App under guardian guidance."), 13, MUTED, false));
        youth.addView(tv(tr("今日已用对话时长：" + (youthUsedSecondsToday() / 60)
                        + " / " + youthDailyLimitMin() + " 分钟",
                "Chat time today: " + (youthUsedSecondsToday() / 60)
                        + " / " + youthDailyLimitMin() + " minutes"), 13, MUTED, false));
        LinearLayout youthLimitRow = row();
        youthLimitRow.addView(tv(tr("每日上限：", "Daily limit: "), 14, TEXT, false));
        for (int mins : new int[]{20, 40, 60}) {
            Button b = chip(mins + tr("分钟", " min"), youthDailyLimitMin() == mins);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("youth_daily_limit_min", mins).apply();
                showTab(4);
            });
            youthLimitRow.addView(b);
        }
        youth.addView(youthLimitRow);
        Button youthToggle = btn(youthMode()
                ? tr("青少年模式：已开启（点击关闭，需验证）", "Youth Mode: On (tap to turn off, verification required)")
                : tr("青少年模式：已关闭（点击开启）", "Youth Mode: Off (tap to turn on)"), youthMode());
        youthToggle.setOnClickListener(v -> {
            if (youthMode()) {
                confirmDisableYouthMode();
            } else {
                prefs.edit().putBoolean("youth_mode", true).apply();
                toast(tr("青少年模式已开启：严格审核 + 每日时长上限 + 夜间提醒",
                        "Youth Mode on: strict moderation + daily limit + night reminders"));
                showTab(4);
            }
        });
        youth.addView(youthToggle);
        content.addView(youth);

        content.addView(sectionTitle("外观", "Appearance"));
        LinearLayout appearance = card();
        appearance.addView(tv(tr("外观", "Appearance"), 16, TEXT, true));
        LinearLayout ar = row();
        boolean light = prefs.getBoolean("light_theme", true);
        Button theme = btn(light ? "切换深色主题" : "切换浅色主题", false);
        theme.setOnClickListener(v -> {
            prefs.edit().putBoolean("light_theme", !light).apply();
            recreate();
        });
        ar.addView(theme);
        Button smaller = btn("字号－", false);
        smaller.setOnClickListener(v -> {
            fontScale = Math.max(0.85f, fontScale - 0.1f);
            prefs.edit().putFloat("font_scale", fontScale).apply();
            showTab(4);
        });
        ar.addView(smaller);
        Button bigger = btn("字号＋", false);
        bigger.setOnClickListener(v -> {
            fontScale = Math.min(1.4f, fontScale + 0.1f);
            prefs.edit().putFloat("font_scale", fontScale).apply();
            showTab(4);
        });
        ar.addView(bigger);
        appearance.addView(ar);
        boolean elder = prefs.getBoolean("elder_mode", false);
        Button elderBtn = btn(elder ? "关闭长辈大字模式" : "开启长辈大字模式", true);
        elderBtn.setOnClickListener(v -> {
            boolean now = !elder;
            prefs.edit().putBoolean("elder_mode", now)
                    .putFloat("font_scale", now ? 1.35f : 1f).apply();
            recreate();
        });
        appearance.addView(elderBtn);
        appearance.addView(tv("长辈模式：字号放大、首页大按钮、入口简化，语音输入更醒目。", 12, MUTED, false));
        content.addView(appearance);

        content.addView(sectionTitle("个性化与搜索", "Personalization & Search"));
        LinearLayout personal = card();
        personal.addView(tv(tr("回复风格", "Reply Style"), 16, TEXT, true));
        LinearLayout styleRow = row();
        for (String st : new String[]{"", "简洁", "详细", "幽默", "专业"}) {
            Button b = chip(st.isEmpty() ? tr("默认", "Default") : st,
                    st.equals(replyStyle()));
            b.setOnClickListener(v -> {
                prefs.edit().putString("reply_style", st).apply();
                toast(tr("回复风格：", "Style: ")
                        + (st.isEmpty() ? tr("默认", "Default") : st));
                showTab(4);
            });
            styleRow.addView(b);
        }
        personal.addView(hscroll(styleRow));
        personal.addView(tv(tr("自定义指令（高级模型遵循；不违反内容规范时生效）",
                "Custom instruction (advanced model; within content rules)"),
                14, TEXT, true));
        EditText customIn = input(tr("如：多用例子，少用术语；回答末尾给一句总结",
                "e.g. Use examples, avoid jargon; end with a summary"), true);
        customIn.setText(customInstruction());
        personal.addView(customIn);
        Button saveCustom = btn(tr("保存自定义指令", "Save instruction"), true);
        saveCustom.setOnClickListener(v -> {
            if (checkModeration(customIn.getText().toString()) != null) {
                toast(Texts.REFUSAL);
                return;
            }
            prefs.edit().putString("custom_instruction",
                    customIn.getText().toString().trim()).apply();
            toast(tr("已保存", "Saved"));
            showTab(4);
        });
        personal.addView(saveCustom);
        Button profileBtn = btn(tr("◉ 查看用户画像", "◉ View your profile"), false);
        profileBtn.setOnClickListener(v -> pageProfile());
        personal.addView(profileBtn);
        personal.addView(tv(tr("联网搜索（诚实标注）：默认打开搜索链接；填自备搜索 API 后，"
                        + "对话联网搜索模式直接调用它。URL 模板用 {q} 表示关键词，"
                        + "Key 加密存本机，只发给你填的地址。",
                "Web search (honest label): opens a search link by default. "
                        + "With your own search API (URL template with {q}), chat "
                        + "search mode calls it directly. Key stays encrypted on-device."),
                13, MUTED, false));
        EditText searchUrlIn = input(tr("搜索 API URL 模板，如 https://example.com/search?q={q}",
                "Search API URL template with {q}"), false);
        searchUrlIn.setText(prefs.getString("search_api_url", ""));
        personal.addView(searchUrlIn);
        EditText searchKeyIn = input(SecureStore.getSecret(this, "search").isEmpty()
                ? tr("搜索 API Key（只存本机，可空）", "Search API key (on-device, optional)")
                : tr("搜索 API Key（已保存，留空不修改）", "Search API key (saved)"), false);
        searchKeyIn.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        personal.addView(searchKeyIn);
        LinearLayout searchRow = row();
        Button saveSearch = btn(tr("保存搜索设置", "Save search settings"), true);
        saveSearch.setOnClickListener(v -> {
            prefs.edit().putString("search_api_url",
                    searchUrlIn.getText().toString().trim()).apply();
            String k = searchKeyIn.getText().toString().trim();
            if (!k.isEmpty()) SecureStore.putSecret(this, "search", k);
            toast(tr("已保存", "Saved"));
            showTab(4);
        });
        searchRow.addView(saveSearch);
        Button clearSearch = btn(tr("清除搜索 API", "Clear search API"), false);
        clearSearch.setOnClickListener(v -> {
            prefs.edit().remove("search_api_url").apply();
            SecureStore.putSecret(this, "search", "");
            toast(tr("已清除，恢复打开搜索链接", "Cleared; back to search links"));
            showTab(4);
        });
        searchRow.addView(clearSearch);
        personal.addView(hscroll(searchRow));
        content.addView(personal);

        content.addView(sectionTitle("数据", "Data"));
        LinearLayout data = card();
        data.addView(tv(tr("数据管理 · 历史包", "Data · History package"), 16, TEXT, true));
        data.addView(tv(tr("全部对话、长期记忆、设置与收藏可导出为单个 JSON 历史包（与网页版兼容），"
                        + "用系统文件选择器保存/打开。导入先预览统计并做审核扫描，"
                        + "可合并或覆盖。包内不含 API Key，AI 回复带 AI 生成标识。",
                "Export all chats, memory, settings and favorites as one JSON package "
                        + "(web compatible) via the system file picker. Import previews, "
                        + "moderation-scans, and can merge or overwrite. No API keys inside."),
                13, MUTED, false));
        LinearLayout dr = row();
        Button exportAll = btn(tr("导出历史包", "Export package"), true);
        exportAll.setOnClickListener(v -> exportBackup());
        dr.addView(exportAll);
        Button importAll = btn(tr("导入历史包", "Import package"), false);
        importAll.setOnClickListener(v -> importBackup());
        dr.addView(importAll);
        Button exportSingle = btn(tr("导出当前会话", "Export current chat"), false);
        exportSingle.setOnClickListener(v -> exportHistoryPackage(currentSession));
        dr.addView(exportSingle);
        Button clearAll = btn("清除数据", false);
        clearAll.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("清除全部本地数据？")
                .setMessage("对话、待办、收藏、设置与 API Key 将被删除，无法恢复。")
                .setPositiveButton("清除", (d, w) -> {
                    prefs.edit().clear().putBoolean("agreed", true).apply();
                    SecureStore.clearAllSecrets(this);
                    loadSessions();
                    toast("已清除");
                    showTab(0);
                }).setNegativeButton("取消", null).show());
        dr.addView(clearAll);
        data.addView(hscroll(dr));
        String favs = prefs.getString("fav_replies", "");
        if (!favs.isEmpty()) {
            Button favBtn = btn("查看收藏的回复", false);
            favBtn.setOnClickListener(v -> {
                StringBuilder safe = new StringBuilder();
                for (String part : favs.split("\n---\n")) {
                    if (part.trim().isEmpty()) continue;
                    if (safe.length() > 0) safe.append("\n---\n");
                    safe.append(safeDisplay(part.trim()));
                }
                showTextPage("收藏的回复", safe.toString());
            });
            data.addView(favBtn);
        }
        content.addView(data);

        content.addView(sectionTitle("关于", "About"));
        LinearLayout about = card();
        about.addView(tv("Arden AI", 17, TEXT, true));
        about.addView(tv(tr("版本 4.1.2\n运营主体：Arden LLC\n联系邮箱：ardenchen2026@qq.com\n"
                        + "Arden 是 AI 助手，不是真人。内置免费模型本地运行、打开就能聊；高级模型自备 Key。名称、图标、界面与文案均为 Arden LLC 原创。备案等手续齐备前，本应用仅供个人测试使用。",
                "Version 4.1.2\nOperator: Arden LLC\nContact: ardenchen2026@qq.com\n"
                        + "Arden is an AI assistant, not a real person. The built-in Free Model runs on-device and chats right away; advanced models use your own key. Name, icon, interface, and copy are original works of Arden LLC. Until required filings are complete, this app is for personal testing only."),
                13, MUTED, false));
        String[][] links = en() ? new String[][]{
                {"User Agreement", Texts.USER_AGREEMENT_EN},
                {"Privacy Policy", Texts.PRIVACY_POLICY_EN},
                {"Content Rules", Texts.CONTENT_RULES_EN},
                {"Protection of Minors", Texts.MINOR_PROTECTION_EN},
                {"Permissions", PERMISSION_TEXT_EN},
                {"Complaints & Reports", Texts.COMPLAINT_TEXT_EN},
                {"About Arden AI", Texts.ABOUT},
        } : new String[][]{
                {"用户协议", Texts.USER_AGREEMENT},
                {"隐私政策", Texts.PRIVACY_POLICY},
                {"内容规范", Texts.CONTENT_RULES},
                {"未成年人保护", Texts.MINOR_PROTECTION},
                {"权限说明", PERMISSION_TEXT},
                {"投诉举报说明", Texts.COMPLAINT_TEXT},
                {"关于 Arden AI", Texts.ABOUT},
        };
        for (String[] link : links) {
            Button b = btn(link[0], false);
            b.setOnClickListener(v -> showTextPage(link[0], link[1]));
            about.addView(b);
        }
        content.addView(about);
    }

    static final String PERMISSION_TEXT =
            "权限说明\n\nArden AI 按最小化原则申请权限，仅在你使用对应功能时申请：\n\n"
            + "• 网络（INTERNET）：调用你填入的模型接口、查询天气/汇率、账号登录。\n"
            + "• 语音输入：调用系统语音识别界面，本应用不申请录音权限。\n"
            + "• 拨打电话（CALL_PHONE）：仅当你确认拨打时使用。\n"
            + "• 发送短信（SEND_SMS）：仅当你确认发送时使用。\n"
            + "• 拍照：调用系统相机界面，本应用不申请相机权限；手电筒使用闪光灯。\n"
            + "• 通知（POST_NOTIFICATIONS）：定时提醒到点通知你。\n"
            + "• 闹钟（SET_ALARM）：设置闹钟/计时器时调用系统时钟。\n"
            + "• 无障碍服务（可选，手动开启）：仅执行你主动触发的返回/主页/截屏/点击/滑动，不读取屏幕内容。Google Play 对无障碍用途审核严格，上架需申报。\n\n"
            + "你可随时在系统设置中撤销任何权限，相关功能将不可用，其他功能不受影响。";

    static final String PERMISSION_TEXT_EN =
            "Permissions\n\nArden AI requests permissions minimally, only when you use the related feature:\n\n"
            + "• Internet (INTERNET): call the model endpoint you configured, check weather/exchange rates, account sign-in.\n"
            + "• Voice input uses the system speech UI; the app does not request microphone permission.\n"
            + "• Phone (CALL_PHONE): only when you confirm a call.\n"
            + "• SMS (SEND_SMS): only when you confirm sending.\n"
            + "• Photos use the system camera UI; the app does not request camera permission. Flashlight uses the torch.\n"
            + "• Notifications (POST_NOTIFICATIONS): remind you when a timer is due.\n"
            + "• Alarms (SET_ALARM): set alarms/timers via the system clock.\n"
            + "• Accessibility (optional, enabled manually): only performs back/home/screenshot/tap/swipe actions you trigger; it does not read screen content. Google Play reviews accessibility use strictly; declare it in Play Console.\n\n"
            + "You can revoke any permission in system settings at any time; only the related feature becomes unavailable.";

    // ------------------------------------------------------------ v4.1 账号与云同步
    /** 旧版明文 token 迁移到加密存储（只做一次）。 */
    void migrateLegacyToken() {
        String legacy = prefs.getString("account_token", "");
        if (!legacy.isEmpty()) {
            if (SecureStore.getSecret(this, "auth_access").isEmpty()) {
                SecureStore.putSecret(this, "auth_access", legacy);
            }
            prefs.edit().remove("account_token").apply();
        }
    }

    boolean signedIn() {
        return !prefs.getString("account_email", "").isEmpty()
                && !SecureStore.getSecret(this, "auth_access").isEmpty();
    }

    void saveAuth(AuthClient.Result r) {
        if (r.email != null && !r.email.isEmpty()) {
            prefs.edit().putString("account_email", r.email).apply();
        }
        // v4.1.1 uid 为空清旧值（防换账号后残留上一个 uid 串号），
        // 之后 accountUserId 会向服务端重新拉取。
        if (r.userId != null && !r.userId.isEmpty()) {
            prefs.edit().putString("account_user_id", r.userId).apply();
        } else {
            prefs.edit().remove("account_user_id").apply();
        }
        if (!r.accessToken.isEmpty()) {
            SecureStore.putSecret(this, "auth_access", r.accessToken);
        }
        if (r.refreshToken != null && !r.refreshToken.isEmpty()) {
            SecureStore.putSecret(this, "auth_refresh", r.refreshToken);
        }
        if (r.expiresAtMs > 0) {
            prefs.edit().putLong("account_expires_at", r.expiresAtMs).apply();
        } else {
            prefs.edit().remove("account_expires_at").apply();
        }
        prefs.edit().remove("account_token").apply();
    }

    void clearAuth() {
        SecureStore.putSecret(this, "auth_access", "");
        SecureStore.putSecret(this, "auth_refresh", "");
        // v4.1.1 退出/注销清全部 sync_*（含墓碑/元数据/状态）；
        // 本地数据归属 local_data_owner 单独保留，用于换账号防串号判定。
        SharedPreferences.Editor ed = prefs.edit()
                .remove("account_email").remove("account_user_id")
                .remove("account_expires_at").remove("account_token");
        for (String k : new ArrayList<>(prefs.getAll().keySet())) {
            if (k.startsWith("sync_")) ed.remove(k);
        }
        ed.apply();
    }

    /** 本地数据归属账号 uid（游客/未绑定为空）。 */
    String localDataOwner() {
        return prefs.getString("local_data_owner", "");
    }

    void setLocalDataOwner(String uid) {
        prefs.edit().putString("local_data_owner", uid == null ? "" : uid).apply();
    }

    /** 清除本地对话/记忆/收藏（换账号选择「清除本地」时），设置与 Key 不动。 */
    void clearLocalUserData() {
        sessions = new JSONArray();
        currentSession = -1;
        prefs.edit().putString("sessions", "[]")
                .putString("memory_entries", "[]")
                .putString("fav_replies", "")
                .putString("fav_tools", "")
                .apply();
    }

    /**
     * 有效 access token（后台线程调用）：过期前 60 秒内用 refresh token
     * 自动刷新并轮换保存；刷新失败抛「登录已过期」。
     */
    String freshAccessToken() throws Exception {
        String access = SecureStore.getSecret(this, "auth_access");
        long expiresAt = prefs.getLong("account_expires_at", 0);
        // v4.1.1 expires=0（未知过期）也尝试刷新，不直接信任旧 token
        boolean expiring = expiresAt == 0
                || System.currentTimeMillis() > expiresAt - 60_000;
        if (!access.isEmpty() && !expiring) return access;
        String refresh = SecureStore.getSecret(this, "auth_refresh");
        if (refresh.isEmpty()) {
            if (!access.isEmpty() && expiresAt == 0) return access;
            throw new Exception("登录已过期，请重新登录");
        }
        AuthClient.Result r = AuthClient.refresh(refresh);
        saveAuth(r);
        return r.accessToken;
    }

    String accountUserId(String accessToken) throws Exception {
        String uid = prefs.getString("account_user_id", "");
        if (uid.isEmpty()) {
            AuthClient.Result me = AuthClient.getUser(accessToken);
            uid = me.userId;
            if (!uid.isEmpty()) {
                prefs.edit().putString("account_user_id", uid).apply();
            }
            if (!me.email.isEmpty()) {
                prefs.edit().putString("account_email", me.email).apply();
            }
        }
        if (uid.isEmpty()) throw new Exception("无法获取账号信息，请重新登录");
        return uid;
    }

    String syncStatusText() {
        if (!signedIn()) {
            return tr("同步状态：未登录（游客数据只存本机）",
                    "Sync: not signed in (guest data stays on this device)");
        }
        if (syncing) return tr("同步状态：同步中…", "Sync: syncing…");
        String err = prefs.getString("sync_last_error", "");
        if (!err.isEmpty()) {
            return tr("同步状态：同步失败 — ", "Sync failed — ") + err;
        }
        long last = prefs.getLong("sync_last_at", 0);
        if (last <= 0) {
            return tr("同步状态：尚未同步，点「立即同步」开始",
                    "Sync: not synced yet, tap Sync Now");
        }
        String time = new java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                .format(new java.util.Date(last));
        return tr("同步状态：已同步 ", "Sync: synced ") + time
                + tr("（对话/记忆/收藏/设置长期保存在云端）",
                        " (chats/memory/favorites/settings kept in the cloud)");
    }

    void maybeAutoSync() {
        if (signedIn() && AuthClient.isConfigured()) syncNow(false);
    }

    /** 记录删除墓碑，下次同步时推送到云端（其他设备随之删除）。 */
    void recordTombstone(String kind, String itemId) {
        if (itemId == null || itemId.isEmpty()) return;
        try {
            JSONArray arr = new JSONArray(prefs.getString("sync_tombstones", "[]"));
            JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !(kind.equals(o.optString("kind"))
                        && itemId.equals(o.optString("item_id")))) out.put(o);
            }
            out.put(new JSONObject().put("kind", kind).put("item_id", itemId)
                    .put("updated_at", System.currentTimeMillis()));
            prefs.edit().putString("sync_tombstones", out.toString()).apply();
        } catch (Exception ignored) { }
    }

    /**
     * 收集本地同步项：对话/记忆逐条、收藏与设置各一条。
     * 内容哈希变化才更新 updated_at（离线本地先存、改动时间准确）；
     * 上传前逐条审核扫描，密钥类字段剔除，API Key 永不上传。
     */
    @SuppressWarnings("unchecked")
    java.util.List<SyncCore.Item> collectLocalItems() {
        java.util.List<SyncCore.Item> items = new ArrayList<>();
        try {
            java.util.Map<String, Object> data = buildHistoryData(-1);
            // 同步专用设置（接口地址/模型/参数；Key 不在其中）
            java.util.Map<String, Object> settings =
                    (java.util.Map<String, Object>) data.get("settings");
            if (settings == null) {
                settings = new java.util.LinkedHashMap<>();
                data.put("settings", settings);
            }
            // v4.1.1 api_base 不同步（只存本机，变更需本机确认+仅 https）
            settings.put("api_model", apiModel());
            settings.put("api_temperature",
                    (double) prefs.getFloat("api_temperature", 0.7f));
            settings.put("api_max_tokens",
                    (long) prefs.getInt("api_max_tokens", 0));
            settings.put("api_timeout_sec",
                    (long) prefs.getInt("api_timeout_sec", 90));

            JSONObject meta;
            try {
                meta = new JSONObject(prefs.getString("sync_meta", "{}"));
            } catch (Exception e) {
                meta = new JSONObject();
            }
            long now = System.currentTimeMillis();

            Object convs = data.get("conversations");
            if (convs instanceof java.util.List) {
                for (Object o : (java.util.List<Object>) convs) {
                    if (!(o instanceof java.util.Map)) continue;
                    java.util.Map<String, Object> c = (java.util.Map<String, Object>) o;
                    String id = String.valueOf(c.getOrDefault("id", ""));
                    if (id.isEmpty()) continue;
                    long fallback = c.get("createdAt") instanceof Number
                            ? ((Number) c.get("createdAt")).longValue() : now;
                    items.add(makeSyncItem(SyncCore.KIND_CONVERSATION, id, c,
                            meta, fallback, now));
                }
            }
            Object mem = data.get("memory");
            if (mem instanceof java.util.List) {
                for (Object o : (java.util.List<Object>) mem) {
                    if (!(o instanceof java.util.Map)) continue;
                    java.util.Map<String, Object> e = (java.util.Map<String, Object>) o;
                    String id = String.valueOf(e.getOrDefault("id", ""));
                    if (id.isEmpty()) continue;
                    long fallback = e.get("ts") instanceof Number
                            ? ((Number) e.get("ts")).longValue() : now;
                    if (fallback <= 0) fallback = now;
                    items.add(makeSyncItem(SyncCore.KIND_MEMORY, id, e,
                            meta, fallback, now));
                }
            }
            Object fav = data.get("favorites");
            if (fav instanceof java.util.Map) {
                items.add(makeSyncItem(SyncCore.KIND_FAVORITE, SyncCore.SINGLETON_ID,
                        (java.util.Map<String, Object>) fav, meta, now, now));
            }
            items.add(makeSyncItem(SyncCore.KIND_SETTINGS, SyncCore.SETTINGS_ID,
                    settings, meta, now, now));

            // 本地墓碑（已删除项）
            JSONArray tombs = new JSONArray(prefs.getString("sync_tombstones", "[]"));
            java.util.Set<String> aliveKeys = new java.util.HashSet<>();
            for (SyncCore.Item it : items) aliveKeys.add(it.key());
            for (int i = 0; i < tombs.length(); i++) {
                JSONObject o = tombs.optJSONObject(i);
                if (o == null) continue;
                SyncCore.Item t = new SyncCore.Item(o.optString("kind"),
                        o.optString("item_id"), new java.util.LinkedHashMap<>(),
                        o.optLong("updated_at", now), true);
                if (!t.itemId.isEmpty() && !aliveKeys.contains(t.key())) items.add(t);
            }
            prefs.edit().putString("sync_meta", meta.toString()).apply();
        } catch (Exception ignored) { }
        // 上传前审核：本地内容同样逐条扫描后才离开设备
        return SyncCore.sanitizeAll(items, null);
    }

    SyncCore.Item makeSyncItem(String kind, String id,
                               java.util.Map<String, Object> payload,
                               JSONObject meta, long fallbackTs, long now)
            throws Exception {
        // 先审核清洗再算哈希：与云端/写回后的形态一致，避免反复误判改动
        payload = SyncCore.sanitizeItem(
                new SyncCore.Item(kind, id, payload, 0, false), null).payload;
        String key = kind + ":" + id;
        String hash = HistoryCore.checksum(payload);
        JSONObject prev = meta.optJSONObject(key);
        long ts;
        if (prev != null && hash.equals(prev.optString("h"))) {
            ts = prev.optLong("t", fallbackTs);
        } else if (prev == null) {
            ts = Math.max(1, fallbackTs);
        } else {
            ts = now;
        }
        meta.put(key, new JSONObject().put("h", hash).put("t", ts));
        return new SyncCore.Item(kind, id, payload, ts, false);
    }

    /** 把合并后的同步项写回本地（对话/记忆/收藏/设置统一）。 */
    @SuppressWarnings("unchecked")
    void applySyncItems(java.util.List<SyncCore.Item> merged) {
        java.util.List<SyncCore.Item> convs =
                SyncCore.alive(merged, SyncCore.KIND_CONVERSATION);
        // 最近修改的对话排前面（历史列表云端本地统一）
        convs.sort((a, b) -> Long.compare(b.updatedAt, a.updatedAt));
        java.util.List<Object> convList = new ArrayList<>();
        for (SyncCore.Item it : convs) convList.add(it.payload);
        java.util.List<Object> memList = new ArrayList<>();
        for (SyncCore.Item it : SyncCore.alive(merged, SyncCore.KIND_MEMORY)) {
            memList.add(it.payload);
        }
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("conversations", convList);
        data.put("memory", memList);
        // v4.1.2 跨端单例过滤：收藏只认安卓单例 all（网页逐条收藏
        // sid:mid 不得覆盖本地收藏）；设置认 settings（兼容旧 all），
        // 多行并存时取 updated_at 最新一行，不被旧行回滚。
        SyncCore.Item bestSettings = null;
        for (SyncCore.Item it : merged) {
            if (it.deleted) continue;
            if (SyncCore.KIND_FAVORITE.equals(it.kind)
                    && SyncCore.SINGLETON_ID.equals(it.itemId)) {
                data.put("favorites", it.payload);
            } else if (SyncCore.KIND_SETTINGS.equals(it.kind)
                    && (SyncCore.SETTINGS_ID.equals(it.itemId)
                        || SyncCore.SINGLETON_ID.equals(it.itemId))) {
                if (bestSettings == null
                        || it.updatedAt > bestSettings.updatedAt) {
                    bestSettings = it;
                }
            }
        }
        if (bestSettings != null) data.put("settings", bestSettings.payload);
        // v4.1.1 collect/合并异常时 merged 可能缺收藏单例：此时保留本地收藏，
        // 不让 applyDataMap 把收藏清空。
        if (!data.containsKey("favorites")) {
            java.util.Map<String, Object> cur = buildHistoryData(-1);
            if (cur.get("favorites") != null) data.put("favorites", cur.get("favorites"));
        }
        applyDataMap(data, false);
        // 同步专用设置回写（api_base 永不从云端回写）
        Object settingsObj = data.get("settings");
        if (settingsObj instanceof java.util.Map) {
            java.util.Map<String, Object> st =
                    (java.util.Map<String, Object>) settingsObj;
            SharedPreferences.Editor ed = prefs.edit();
            if (st.get("api_model") instanceof String
                    && !((String) st.get("api_model")).isEmpty()) {
                ed.putString("api_model", (String) st.get("api_model"));
            }
            if (st.get("api_temperature") instanceof Number) {
                ed.putFloat("api_temperature",
                        ((Number) st.get("api_temperature")).floatValue());
            }
            if (st.get("api_max_tokens") instanceof Number) {
                ed.putInt("api_max_tokens",
                        ((Number) st.get("api_max_tokens")).intValue());
            }
            if (st.get("api_timeout_sec") instanceof Number) {
                ed.putInt("api_timeout_sec",
                        ((Number) st.get("api_timeout_sec")).intValue());
            }
            ed.apply();
        }
        // 更新本地元数据：存活项记哈希/时间，墓碑移除
        try {
            JSONObject meta = new JSONObject();
            for (SyncCore.Item it : merged) {
                if (it.deleted) continue;
                meta.put(it.key(), new JSONObject()
                        .put("h", HistoryCore.checksum(it.payload))
                        .put("t", it.updatedAt));
            }
            prefs.edit().putString("sync_meta", meta.toString())
                    .putString("sync_tombstones", "[]").apply();
        } catch (Exception ignored) { }
    }

    /**
     * 立即同步：拉取 → 云端内容逐条审核 → 合并（新者胜/墓碑删除）
     * → 写回本地 → 推送合并结果。失败保留本地数据并显示原因。
     */
    void syncNow(boolean manual) {
        if (syncing) {
            if (manual) toast(tr("正在同步中…", "Syncing…"));
            return;
        }
        if (!signedIn()) {
            if (manual) toast(tr("未登录：登录后可云同步，游客数据只存本机",
                    "Not signed in: sign in to sync; guest data stays local"));
            return;
        }
        if (!AuthClient.isConfigured()) {
            if (manual) toast(tr("账号服务未配置", "Account service not configured"));
            return;
        }
        // v4.1.1 防串号：本地数据属于另一个账号时暂停同步，等用户选择
        String uidNow = prefs.getString("account_user_id", "");
        if (!uidNow.isEmpty()
                && SyncCore.ownerDecision(localDataOwner(), uidNow) != 0) {
            if (manual) showOwnerMismatchDialog(uidNow);
            return;
        }
        syncing = true;
        if (tab == 4) showTab(4);
        // 本地收集在主线程完成（离线先存），网络部分走后台
        final java.util.List<SyncCore.Item> localItems = collectLocalItems();
        io.execute(() -> {
            String error = null;
            int blocked = 0;
            try {
                String token = freshAccessToken();
                String uid = accountUserId(token);
                if (SyncCore.ownerDecision(localDataOwner(), uid) != 0) {
                    throw new Exception(tr("本机数据属于上一个账号，同步已暂停防串号",
                            "Local data belongs to a previous account; sync paused"));
                }
                java.util.List<SyncCore.Item> local = localItems;
                java.util.List<SyncCore.Item> remote = SyncClient.pull(token, uid);
                int[] stats = {0};
                // 云端拉取逐条审核后才合并展示，违规替换统一拒答
                remote = SyncCore.sanitizeAll(remote, stats);
                blocked = stats[0];
                SyncCore.MergeResult result = SyncCore.merge(local, remote);
                SyncClient.push(token, uid, result.merged);
                final int blockedFinal = blocked;
                runOnUiThread(() -> {
                    // v4.1.1 同步并发防护：同步期间本地编辑不丢——
                    // 写回前重新收集本地，与合并结果再合并（新编辑时间更新胜出，
                    // 期间删除的墓碑同样胜出），有差异则随后补一次同步推送。
                    java.util.List<SyncCore.Item> fresh = collectLocalItems();
                    java.util.Set<String> beforeKeys = new java.util.HashSet<>();
                    for (SyncCore.Item it : localItems) {
                        beforeKeys.add(it.key() + "|" + it.updatedAt + "|" + it.deleted
                                + "|" + HistoryCore.checksum(it.payload));
                    }
                    boolean changedDuringSync = false;
                    for (SyncCore.Item it : fresh) {
                        if (!beforeKeys.contains(it.key() + "|" + it.updatedAt
                                + "|" + it.deleted + "|"
                                + HistoryCore.checksum(it.payload))) {
                            changedDuringSync = true;
                            break;
                        }
                    }
                    java.util.List<SyncCore.Item> toApply = changedDuringSync
                            ? SyncCore.merge(fresh, result.merged).merged
                            : result.merged;
                    applySyncItems(toApply);
                    if (changedDuringSync) {
                        handler.postDelayed(() -> syncNow(false), 800);
                    }
                    prefs.edit().putLong("sync_last_at", System.currentTimeMillis())
                            .remove("sync_last_error").apply();
                    if (!uidNow.isEmpty()) setLocalDataOwner(uidNow);
                    syncing = false;
                    if (manual) {
                        toast(tr("同步完成 ◆", "Sync complete ◆")
                                + (blockedFinal > 0
                                        ? tr("（云端审核拦截替换 " + blockedFinal + " 条）",
                                                " (" + blockedFinal + " blocked by moderation)")
                                        : ""));
                    }
                    if (tab == 4 || tab == 1) showTab(tab);
                });
                return;
            } catch (Exception e) {
                error = e.getMessage() == null ? "同步失败" : e.getMessage();
            }
            final String err = error;
            runOnUiThread(() -> {
                syncing = false;
                prefs.edit().putString("sync_last_error", err).apply();
                if (manual) toast(err);
                if (tab == 4) showTab(4);
            });
        });
    }

    void doAuth(EditText em, EditText pw, boolean register) {
        String email = em.getText().toString().trim();
        String password = pw.getText().toString();
        if (!email.contains("@") || password.length() < 6) {
            toast(tr("请填写有效邮箱与至少6位密码",
                    "Enter a valid email and a 6+ character password"));
            return;
        }
        if (!AuthClient.isConfigured()) {
            toast(tr("账号服务未配置", "Account service not configured"));
            return;
        }
        toast(register ? tr("注册中…", "Registering…") : tr("登录中…", "Signing in…"));
        io.execute(() -> {
            try {
                AuthClient.Result r = register
                        ? AuthClient.signUp(email, password)
                        : AuthClient.signIn(email, password);
                runOnUiThread(() -> {
                    if (r.confirmationRequired) {
                        new AlertDialog.Builder(this)
                                .setTitle(tr("注册成功，请验证邮箱", "Verify your email"))
                                .setMessage(tr("验证邮件已发送到 " + email
                                                + "。请去邮箱点击验证链接，然后回到这里登录。没收到请检查垃圾邮件箱。",
                                        "A verification email was sent to " + email
                                                + ". Tap the link in it, then come back and sign in. Check spam if needed."))
                                .setPositiveButton(tr("知道了", "OK"), null)
                                .show();
                    } else {
                        saveAuth(r);
                        showTab(4);
                        // v4.1.1 防串号：换账号登录先弹窗选择，不直接合并同步
                        String uid = prefs.getString("account_user_id", "");
                        if (!uid.isEmpty()
                                && SyncCore.ownerDecision(localDataOwner(), uid) != 0) {
                            showOwnerMismatchDialog(uid);
                        } else {
                            if (!uid.isEmpty() && localDataOwner().isEmpty()) {
                                setLocalDataOwner(uid);
                            }
                            toast(tr("欢迎回来 ◆ 正在同步云端数据…",
                                    "Welcome back ◆ syncing…"));
                            syncNow(true);
                        }
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("失败：", "Failed: ")
                        + (e.getMessage() == null ? "" : e.getMessage())));
            }
        });
    }

    /** 换账号登录：合并本地到新账号 / 清除本地后同步 / 取消（退出新账号）。 */
    void showOwnerMismatchDialog(String uid) {
        new AlertDialog.Builder(this)
                .setTitle(tr("本机数据属于上一个账号", "Local data belongs to a previous account"))
                .setMessage(tr("为防串号，同步已暂停。请选择：把本机对话/记忆/收藏合并到当前账号并上传；或清除本机数据后只拉取当前账号云端数据；或取消并退出当前账号（本机数据保留）。",
                        "Sync is paused to prevent mixing accounts. Merge local chats/memory/favorites into this account, clear local data and pull only this account's cloud data, or cancel and sign out (local data kept)."))
                .setPositiveButton(tr("合并到当前账号", "Merge"), (d, w) -> {
                    setLocalDataOwner(uid);
                    prefs.edit().remove("sync_meta").remove("sync_tombstones").apply();
                    toast(tr("正在合并同步…", "Merging and syncing…"));
                    syncNow(true);
                })
                .setNeutralButton(tr("清除本地后同步", "Clear local"), (d, w) ->
                        new AlertDialog.Builder(this)
                                .setTitle(tr("清除本机数据？", "Clear local data?"))
                                .setMessage(tr("本机对话、记忆与收藏将被清除（设置与 Key 保留），之后拉取当前账号云端数据。不可恢复。",
                                        "Local chats, memory and favorites will be cleared (settings and key kept), then this account's cloud data is pulled. Irreversible."))
                                .setPositiveButton(tr("清除并同步", "Clear & sync"), (d2, w2) -> {
                                    clearLocalUserData();
                                    setLocalDataOwner(uid);
                                    prefs.edit().remove("sync_meta")
                                            .remove("sync_tombstones").apply();
                                    showTab(4);
                                    syncNow(true);
                                })
                                .setNegativeButton(tr("取消", "Cancel"), null)
                                .show())
                .setNegativeButton(tr("取消并退出", "Cancel"), (d, w) -> doLogout())
                .setCancelable(false)
                .show();
    }

    void doRecover(EditText em) {
        String email = em.getText().toString().trim();
        if (!email.contains("@")) {
            toast(tr("请先在上方填写注册邮箱", "Enter your account email above first"));
            return;
        }
        if (!AuthClient.isConfigured()) {
            toast(tr("账号服务未配置", "Account service not configured"));
            return;
        }
        io.execute(() -> {
            try {
                AuthClient.recover(email);
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle(tr("重置邮件已发送", "Reset email sent"))
                        .setMessage(tr("如果 " + email + " 已注册，你会收到一封密码重置邮件，"
                                        + "按邮件里的链接设置新密码后回来登录。没收到请检查垃圾邮件箱。",
                                "If " + email + " is registered, a password reset email is on its way. "
                                        + "Follow its link, then sign in here. Check spam if needed."))
                        .setPositiveButton(tr("知道了", "OK"), null).show());
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("发送失败：", "Failed: ")
                        + (e.getMessage() == null ? "" : e.getMessage())));
            }
        });
    }

    void doLogout() {
        String token = SecureStore.getSecret(this, "auth_access");
        clearAuth();
        toast(tr("已退出登录，本地数据保留", "Signed out; local data kept"));
        showTab(4);
        if (!token.isEmpty()) io.execute(() -> AuthClient.signOut(token));
    }

    void showChangePassword() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText np = input(tr("新密码（至少6位）", "New password (6+)"), false);
        np.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(np);
        EditText np2 = input(tr("再输入一次新密码", "Repeat new password"), false);
        np2.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(np2);
        new AlertDialog.Builder(this)
                .setTitle(tr("修改密码", "Change password"))
                .setView(box)
                .setPositiveButton(tr("确认修改", "Change"), (d, w) -> {
                    String p1 = np.getText().toString();
                    String p2 = np2.getText().toString();
                    if (p1.length() < 6) {
                        toast(tr("新密码至少6位", "New password needs 6+ characters"));
                        return;
                    }
                    if (!p1.equals(p2)) {
                        toast(tr("两次输入不一致", "Passwords do not match"));
                        return;
                    }
                    io.execute(() -> {
                        try {
                            AuthClient.changePassword(freshAccessToken(), p1);
                            runOnUiThread(() -> toast(tr("密码已修改 ◆",
                                    "Password changed ◆")));
                        } catch (Exception e) {
                            runOnUiThread(() -> toast(tr("修改失败：", "Failed: ")
                                    + (e.getMessage() == null ? "" : e.getMessage())));
                        }
                    });
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    /** 注销账号：双重确认（警告弹窗 + 输入邮箱确认）。 */
    void confirmDeleteAccount() {
        String email = prefs.getString("account_email", "");
        new AlertDialog.Builder(this)
                .setTitle(tr("注销账号？", "Delete account?"))
                .setMessage(tr("将删除云端同步的全部对话、记忆、收藏与设置，并注销账号 "
                                + email + "，不可恢复。本地数据仍保留在本机，之后以游客身份使用。",
                        "This deletes all cloud-synced chats, memory, favorites and settings and deletes account "
                                + email + " irreversibly. Local data stays on this device as a guest."))
                .setPositiveButton(tr("继续注销", "Continue"), (d, w) -> {
                    EditText confirm = input(tr("输入你的邮箱确认注销", "Type your email to confirm"), false);
                    confirm.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
                    new AlertDialog.Builder(this)
                            .setTitle(tr("最后确认", "Final confirmation"))
                            .setMessage(tr("请输入账号邮箱 " + email + " 后点「确认注销」。",
                                    "Type your account email " + email + " and tap Delete."))
                            .setView(confirm)
                            .setPositiveButton(tr("确认注销", "Delete"), (d2, w2) -> {
                                if (!email.equalsIgnoreCase(
                                        confirm.getText().toString().trim())) {
                                    toast(tr("邮箱不一致，已取消注销",
                                            "Email mismatch; deletion cancelled"));
                                    return;
                                }
                                io.execute(() -> {
                                    try {
                                        AuthClient.deleteAccount(freshAccessToken());
                                        runOnUiThread(() -> {
                                            clearAuth();
                                            toast(tr("账号已注销，本地数据保留",
                                                    "Account deleted; local data kept"));
                                            showTab(4);
                                        });
                                    } catch (Exception e) {
                                        runOnUiThread(() -> new AlertDialog.Builder(this)
                                                .setTitle(tr("注销失败", "Deletion failed"))
                                                .setMessage(e.getMessage() == null
                                                        ? "" : e.getMessage())
                                                .setPositiveButton(tr("知道了", "OK"), null)
                                                .show());
                                    }
                                });
                            })
                            .setNegativeButton(tr("取消", "Cancel"), null)
                            .show();
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    /** 按最大边长采样解码图片，避免大图 OOM。 */
    android.graphics.Bitmap decodeSampled(android.net.Uri uri, int maxDim)
            throws Exception {
        android.graphics.BitmapFactory.Options bounds =
                new android.graphics.BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            android.graphics.BitmapFactory.decodeStream(in, null, bounds);
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) {
            sample *= 2;
        }
        android.graphics.BitmapFactory.Options opts =
                new android.graphics.BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            return android.graphics.BitmapFactory.decodeStream(in, null, opts);
        }
    }

    void takePhoto() {
        try {
            Intent it = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
            startActivityForResult(it, 49);
        } catch (Exception e) {
            toast(tr("无法打开相机", "Cannot open camera"));
        }
    }

    void handleCameraBitmap(android.graphics.Bitmap bmp) {
        io.execute(() -> {
            try {
                int[] size = MediaCore.scaledSize(bmp.getWidth(), bmp.getHeight(), 1024);
                android.graphics.Bitmap scaled = android.graphics.Bitmap
                        .createScaledBitmap(bmp, size[0], size[1], true);
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out);
                String b64 = android.util.Base64.encodeToString(
                        out.toByteArray(), android.util.Base64.NO_WRAP);
                android.graphics.Bitmap thumb = android.graphics.Bitmap
                        .createScaledBitmap(scaled, 112, 112, true);
                runOnUiThread(() -> {
                    pendingImageDataUrl = "data:image/jpeg;base64," + b64;
                    pendingImageName = tr("拍照照片", "Camera photo");
                    pendingThumb = thumb;
                    showTab(1);
                    toast(tr("照片已添加，输入问题后发送", "Photo attached; ask and send"));
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("照片处理失败", "Photo failed")));
            }
        });
    }

    void pickVideoForChat() {
        try {
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.setType("video/*");
            it.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(it, 50);
        } catch (Exception e) {
            toast(tr("无法打开视频选择", "Cannot pick video"));
        }
    }

    /** 视频：本地抽一帧作预览/分析图，诚实标注不做完整视频理解。 */
    void handleVideoForChat(android.net.Uri uri) {
        io.execute(() -> {
            android.media.MediaMetadataRetriever retriever =
                    new android.media.MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, uri);
                String name = displayName(uri);
                long duration = 0;
                try {
                    duration = Long.parseLong(retriever.extractMetadata(
                            android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
                } catch (Exception ignored) { }
                android.graphics.Bitmap frame = retriever.getFrameAtTime(
                        Math.min(1_000_000L, duration * 500L),
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (frame == null) throw new Exception("抽帧失败");
                int[] size = MediaCore.scaledSize(frame.getWidth(), frame.getHeight(), 1024);
                android.graphics.Bitmap scaled = android.graphics.Bitmap
                        .createScaledBitmap(frame, size[0], size[1], true);
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out);
                String b64 = android.util.Base64.encodeToString(
                        out.toByteArray(), android.util.Base64.NO_WRAP);
                android.graphics.Bitmap thumb = android.graphics.Bitmap
                        .createScaledBitmap(scaled, 112, 112, true);
                String label = tr("视频帧：", "Video frame: ") + name
                        + "（" + MediaCore.formatDuration(duration) + "）";
                runOnUiThread(() -> {
                    pendingImageDataUrl = "data:image/jpeg;base64," + b64;
                    pendingImageName = label;
                    pendingThumb = thumb;
                    showTab(1);
                    toast(tr("已抽取视频帧预览；完整视频理解需高级模型，字幕可在工具箱处理",
                            "Frame extracted; full video understanding needs an advanced model"));
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("视频读取失败", "Video failed")));
            } finally {
                try { retriever.release(); } catch (Exception ignored) { }
            }
        });
    }

    void toolMedia() {
        LinearLayout card = card();
        card.addView(tv(tr("图片处理", "Image"), 16, TEXT, true));
        card.addView(tv(tr("选择图片后本地压缩（最长边 1024、JPEG），显示原尺寸与压缩后大小，可保存到文件。"
                        + "格式说明：JPEG 适合照片，PNG 适合截图透明图，WebP 体积最小。",
                "Pick an image to compress on-device (max 1024px, JPEG) and save it."),
                13, MUTED, false));
        LinearLayout r1 = row();
        Button pick = btn(tr("选择图片压缩", "Pick & compress"), true);
        pick.setOnClickListener(v -> {
            try {
                Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                it.setType("image/*");
                it.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(it, 51);
            } catch (Exception e) { toast(tr("无法打开相册", "Cannot open gallery")); }
        });
        r1.addView(pick);
        Button save = btn(tr("保存压缩图", "Save compressed"), false);
        save.setOnClickListener(v -> {
            if (pendingMediaBytes == null) {
                toast(tr("先选择一张图片压缩", "Pick an image first"));
                return;
            }
            try {
                Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                it.addCategory(Intent.CATEGORY_OPENABLE);
                it.setType("image/jpeg");
                it.putExtra(Intent.EXTRA_TITLE, "arden-compressed.jpg");
                startActivityForResult(it, 52);
            } catch (Exception e) { toast(tr("无法打开文件选择器", "Cannot open file picker")); }
        });
        r1.addView(save);
        card.addView(hscroll(r1));
        if (mediaThumb != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(mediaThumb);
            iv.setContentDescription(tr("图片预览", "Image preview"));
            iv.setLayoutParams(new LinearLayout.LayoutParams(dp(160), dp(160)));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(iv);
        }
        if (!mediaInfo.isEmpty()) card.addView(tv(mediaInfo, 13, MUTED, false));
        content.addView(card);

        LinearLayout vcard = card();
        vcard.addView(tv(tr("视频预览与抽帧", "Video preview & frame"), 16, TEXT, true));
        vcard.addView(tv(tr("选择视频可本地预览播放并抽取一帧。诚实说明：本地不做完整视频理解；"
                        + "把抽帧图发到对话，高级视觉模型可分析画面；字幕文本在下方处理。",
                "Pick a video to preview and extract a frame on-device. "
                        + "Full video understanding needs an advanced model."),
                13, MUTED, false));
        Button pickVideo = btn(tr("选择视频", "Pick video"), true);
        pickVideo.setOnClickListener(v -> {
            try {
                Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                it.setType("video/*");
                it.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(it, 53);
            } catch (Exception e) { toast(tr("无法打开视频选择", "Cannot pick video")); }
        });
        vcard.addView(pickVideo);
        if (mediaVideoUri != null) {
            android.widget.VideoView video = new android.widget.VideoView(this);
            video.setVideoURI(mediaVideoUri);
            video.setContentDescription(tr("视频预览播放器", "Video preview player"));
            video.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));
            android.widget.MediaController controller =
                    new android.widget.MediaController(this);
            controller.setAnchorView(video);
            video.setMediaController(controller);
            vcard.addView(video);
        }
        content.addView(vcard);

        LinearLayout scard = card();
        scard.addView(tv(tr("字幕文本处理", "Subtitle text"), 16, TEXT, true));
        scard.addView(tv(tr("粘贴 SRT/VTT 字幕，提取纯对白并统计条数，可复制或带入对话总结。",
                "Paste SRT/VTT subtitles to extract dialogue text."),
                13, MUTED, false));
        EditText subtitleIn = input(tr("粘贴字幕文本…", "Paste subtitles…"), true);
        scard.addView(subtitleIn);
        TextView subtitleOut = tv("", 14, TEXT, false);
        subtitleOut.setTextIsSelectable(true);
        Button parse = btn(tr("提取对白", "Extract dialogue"), true);
        parse.setOnClickListener(v -> {
            String text = subtitleIn.getText().toString();
            Moderation.Hit hit = checkModeration(text);
            if (hit != null) {
                logModeration("输入", hit);
                subtitleOut.setText(Texts.REFUSAL);
                return;
            }
            MediaCore.SubtitleResult result = MediaCore.parseSubtitles(text);
            subtitleOut.setText(result.summary + "\n\n" + result.dialogue);
        });
        scard.addView(parse);
        scard.addView(subtitleOut);
        content.addView(scard);
    }

    void handleMediaImage(android.net.Uri uri) {
        io.execute(() -> {
            try {
                String name = displayName(uri);
                android.graphics.Bitmap bmp = decodeSampled(uri, 4096);
                int[] size = MediaCore.scaledSize(bmp.getWidth(), bmp.getHeight(), 1024);
                android.graphics.Bitmap scaled = android.graphics.Bitmap
                        .createScaledBitmap(bmp, size[0], size[1], true);
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out);
                pendingMediaBytes = out.toByteArray();
                mediaThumb = android.graphics.Bitmap
                        .createScaledBitmap(scaled, 320, 320, true);
                mediaInfo = name + "\n"
                        + tr("原尺寸 ", "Original ") + bmp.getWidth() + "×" + bmp.getHeight()
                        + tr("，压缩后 ", ", compressed ") + size[0] + "×" + size[1]
                        + "，" + MediaCore.formatBytes(pendingMediaBytes.length)
                        + "\n" + MediaCore.imageFormatNote(name);
                runOnUiThread(() -> openTool("media"));
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("图片处理失败", "Image failed")));
            }
        });
    }

    void handleMediaSave(android.net.Uri uri) {
        io.execute(() -> {
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null || pendingMediaBytes == null) throw new java.io.IOException();
                out.write(pendingMediaBytes);
                out.flush();
                runOnUiThread(() -> toast(tr("压缩图已保存", "Compressed image saved")));
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("保存失败", "Save failed")));
            }
        });
    }

    void handleMediaVideo(android.net.Uri uri) {
        io.execute(() -> {
            android.media.MediaMetadataRetriever retriever =
                    new android.media.MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, uri);
                String name = displayName(uri);
                long duration = 0;
                try {
                    duration = Long.parseLong(retriever.extractMetadata(
                            android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
                } catch (Exception ignored) { }
                String width = retriever.extractMetadata(
                        android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
                String height = retriever.extractMetadata(
                        android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                android.graphics.Bitmap frame = retriever.getFrameAtTime(
                        1_000_000L,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (frame != null) {
                    mediaThumb = android.graphics.Bitmap
                            .createScaledBitmap(frame, 320, 320, true);
                }
                mediaInfo = name + "\n" + tr("时长 ", "Duration ")
                        + MediaCore.formatDuration(duration)
                        + (width == null ? "" : "，" + width + "×" + height)
                        + "\n" + MediaCore.videoFormatNote(name)
                        + tr("\n已抽取一帧预览；完整视频理解需高级模型。",
                                "\nOne frame extracted; full understanding needs an advanced model.");
                runOnUiThread(() -> openTool("media"));
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("视频读取失败", "Video failed")));
            } finally {
                try { retriever.release(); } catch (Exception ignored) { }
            }
        });
    }

    // ------------------------------------------------------------ v4 历史包
    /** 离线工具联动：明确指令直接写本地数据，返回确认回复；否则 null。 */
    String tryOfflineToolCommand(String text) {
        try {
            String t = text.trim();
            java.util.regex.Matcher todo = java.util.regex.Pattern.compile(
                    "^(?:添加到待办|加个待办|记个待办|待办)[:：\\s]*(.+)$").matcher(t);
            if (todo.find() && !todo.group(1).trim().isEmpty()) {
                String item = todo.group(1).trim();
                JSONArray arr = loadList("todos");
                arr.put(new JSONObject().put("t", item).put("done", false));
                prefs.edit().putString("todos", arr.toString()).apply();
                return "好，已经帮你加到待办了：「" + item + "」。\n\n"
                        + "在「工具 → 待办」里可以勾选完成或删除，数据只存本机。";
            }
            java.util.regex.Matcher ledger = java.util.regex.Pattern.compile(
                    "^记一笔(支出|收入)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:元|块)?\\s*(.*)$").matcher(t);
            if (ledger.find()) {
                boolean income = "收入".equals(ledger.group(1));
                double amount = Double.parseDouble(ledger.group(2));
                String cat = ledger.group(3).trim();
                if (cat.isEmpty()) cat = "其他";
                JSONObject o = new JSONObject().put("id", System.currentTimeMillis())
                        .put("income", income).put("cat", cat).put("amount", amount)
                        .put("note", "").put("date", todayKey());
                JSONArray arr = loadJsonArray("ledger_entries");
                arr.put(o);
                saveJsonArray("ledger_entries", arr);
                return "记好了：" + (income ? "收入 " : "支出 ") + amount
                        + " 元，分类「" + cat + "」。\n\n在「工具 → 记账」里能看汇总，数据只存本机。";
            }
            java.util.regex.Matcher habit = java.util.regex.Pattern.compile(
                    "^(?:添加习惯|加个习惯|新建习惯)[:：\\s]*(.+)$").matcher(t);
            if (habit.find() && !habit.group(1).trim().isEmpty()) {
                String name = habit.group(1).trim();
                JSONArray arr = loadJsonArray("habits");
                arr.put(new JSONObject().put("id", System.currentTimeMillis())
                        .put("name", name).put("days", new JSONArray()));
                saveJsonArray("habits", arr);
                return "习惯「" + name + "」已添加。每天来「工具 → 习惯打卡」点一下，"
                        + "看看能连续坚持多少天，我陪你一起。";
            }
        } catch (Exception ignored) { }
        return null;
    }

    /** 可导出设置白名单（key -> 类型）；API Key/账号/安全开关永不导出。 */
    static final String[][] EXPORT_SETTING_KEYS = {
            {"lang", "s"}, {"reply_lang", "s"}, {"model_mode", "s"},
            {"reply_style", "s"}, {"custom_instruction", "s"},
            {"search_engine", "s"}, {"agent_plan_goal", "s"},
            {"agent_plan_steps", "s"}, {"anniversary", "s"},
            {"recent_tools", "s"}, {"mod_custom_words", "s"},
            {"todos", "s"}, {"reminders", "s"}, {"shortcuts", "s"},
            {"countdowns", "s"}, {"ledger_entries", "s"}, {"habits", "s"},
            {"focus_by_day", "s"},
            {"light_theme", "b"}, {"elder_mode", "b"}, {"memory_on", "b"},
            {"memory_auto", "b"}, {"memory_inject", "b"}, {"poem_hide", "b"},
            {"memory_inject_count", "i"}, {"poem_idx", "i"},
            {"focus_minutes", "i"}, {"font_scale", "f"},
    };

    @SuppressWarnings("unchecked")
    java.util.Map<String, Object> buildHistoryData(int singleIndex) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        try {
            ensureSessionIds();
            Object convs = HistoryCore.parseJson(sessions.toString());
            if (singleIndex >= 0 && convs instanceof java.util.List) {
                java.util.List<Object> one = new ArrayList<>();
                java.util.List<Object> all = (java.util.List<Object>) convs;
                if (singleIndex < all.size()) one.add(all.get(singleIndex));
                data.put("conversations", one);
                data.put("memory", new ArrayList<>());
                data.put("settings", new java.util.LinkedHashMap<>());
                java.util.Map<String, Object> fav = new java.util.LinkedHashMap<>();
                fav.put("replies", new ArrayList<>());
                fav.put("tools", new ArrayList<>());
                data.put("favorites", fav);
                return data;
            }
            data.put("conversations", convs);
            java.util.List<Object> mem = new ArrayList<>();
            for (MemoryCore.Entry e : loadMemory()) {
                java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("id", e.id);
                m.put("cat", e.category);
                m.put("text", e.text);
                m.put("ts", e.createdAt);
                mem.add(m);
            }
            data.put("memory", mem);
            java.util.Map<String, Object> settings = new java.util.LinkedHashMap<>();
            for (String[] kv : EXPORT_SETTING_KEYS) {
                if (!prefs.contains(kv[0])) continue;
                switch (kv[1]) {
                    case "b": settings.put(kv[0], prefs.getBoolean(kv[0], false)); break;
                    case "i": settings.put(kv[0], (long) prefs.getInt(kv[0], 0)); break;
                    case "f": settings.put(kv[0], (double) prefs.getFloat(kv[0], 1f)); break;
                    default: settings.put(kv[0], prefs.getString(kv[0], "")); break;
                }
            }
            data.put("settings", settings);
            java.util.Map<String, Object> fav = new java.util.LinkedHashMap<>();
            java.util.List<Object> replies = new ArrayList<>();
            for (String part : prefs.getString("fav_replies", "").split("\n---\n")) {
                if (!part.trim().isEmpty()) {
                    java.util.Map<String, Object> r = new java.util.LinkedHashMap<>();
                    r.put("text", part.trim());
                    replies.add(r);
                }
            }
            fav.put("replies", replies);
            java.util.List<Object> tools = new ArrayList<>();
            for (String tool : prefs.getString("fav_tools", "").split(",")) {
                if (!tool.trim().isEmpty()) tools.add(tool.trim());
            }
            fav.put("tools", tools);
            data.put("favorites", fav);
        } catch (Exception e) {
            toast(tr("整理历史包失败", "Failed to build history package"));
        }
        return data;
    }

    void exportHistoryPackage(int singleIndex) {
        try {
            java.util.Map<String, Object> data = buildHistoryData(singleIndex);
            String exportedAt = java.time.Instant.now().toString();
            pendingExportJson = HistoryCore.build(data, singleIndex >= 0, exportedAt);
            String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA)
                    .format(new java.util.Date());
            String fileName = (singleIndex >= 0 ? "arden-ai-chat-" : "arden-ai-history-")
                    + stamp + ".json";
            new AlertDialog.Builder(this)
                    .setTitle(tr("导出历史包", "Export history package"))
                    .setMessage(tr(
                            "将导出" + (singleIndex >= 0 ? "本段对话" : "全部对话、长期记忆、设置与收藏")
                                    + "为单个 JSON 文件（与网页版兼容）。\n\n"
                                    + "AI生成标识：包内 Arden 回复为 AI 生成内容。\n"
                                    + "隐私提醒：历史包包含你的对话内容，请妥善保管；"
                                    + "包内不包含 API Key、账号令牌与安全开关设置。",
                            "Exports " + (singleIndex >= 0 ? "this chat" : "all chats, memory, settings and favorites")
                                    + " as one JSON file (web compatible).\n\n"
                                    + "AI-generated label: Arden replies in the package are AI-generated.\n"
                                    + "Privacy: the package contains your conversations; keep it safe. "
                                    + "It never contains API keys, account tokens, or safety settings."))
                    .setPositiveButton(tr("选择保存位置", "Choose where to save"), (d, w) -> {
                        try {
                            Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                            it.addCategory(Intent.CATEGORY_OPENABLE);
                            it.setType("application/json");
                            it.putExtra(Intent.EXTRA_TITLE, fileName);
                            startActivityForResult(it, 47);
                        } catch (Exception e) {
                            toast(tr("无法打开文件选择器", "Cannot open file picker"));
                        }
                    })
                    .setNegativeButton(tr("取消", "Cancel"), null)
                    .show();
        } catch (Exception e) {
            toast(tr("导出失败", "Export failed"));
        }
    }

    void importHistoryPackage() {
        new AlertDialog.Builder(this)
                .setTitle(tr("导入历史包", "Import history package"))
                .setMessage(tr(
                        "选择 Arden AI 历史包 JSON 文件（安卓/网页版导出均可）。\n\n"
                                + "导入前会先预览统计；内容会经过审核扫描，"
                                + "命中红线的消息会被替换为统一拒答并报告数量。"
                                + "API Key 不会被导入，青少年模式等安全设置不受影响。",
                        "Pick an Arden AI history JSON (from Android or web).\n\n"
                                + "You will see a preview first. Content is moderation-scanned; "
                                + "red-line messages are replaced with the unified refusal and counted. "
                                + "API keys are never imported and safety settings are untouched."))
                .setPositiveButton(tr("选择文件", "Choose file"), (d, w) -> {
                    try {
                        Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        it.addCategory(Intent.CATEGORY_OPENABLE);
                        it.setType("*/*");
                        it.putExtra(Intent.EXTRA_MIME_TYPES,
                                new String[]{"application/json", "text/plain"});
                        startActivityForResult(it, 48);
                    } catch (Exception e) {
                        toast(tr("无法打开文件选择器", "Cannot open file picker"));
                    }
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    void handleExportTarget(android.net.Uri uri) {
        io.execute(() -> {
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new java.io.IOException("no stream");
                out.write(pendingExportJson.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.flush();
                runOnUiThread(() -> toast(tr("历史包已保存", "History package saved")));
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("保存失败", "Save failed")));
            }
        });
    }

    void handleImportSource(android.net.Uri uri) {
        io.execute(() -> {
            try {
                byte[] bytes = readAllBytes(uri, 20_000_000);
                String json = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
                HistoryCore.Package pkg = HistoryCore.parse(json);
                HistoryCore.Stats stats = HistoryCore.preview(buildHistoryData(-1), pkg);
                runOnUiThread(() -> showImportPreview(pkg, stats));
            } catch (IllegalArgumentException e) {
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle(tr("导入被拒绝", "Import rejected"))
                        .setMessage(tr("这个文件不是有效的 Arden AI 历史包：", "Not a valid Arden AI history package: ")
                                + e.getMessage())
                        .setPositiveButton(tr("知道了", "OK"), null).show());
            } catch (Exception e) {
                runOnUiThread(() -> toast(tr("读取文件失败", "Failed to read file")));
            }
        });
    }

    void showImportPreview(HistoryCore.Package pkg, HistoryCore.Stats st) {
        pendingImport = pkg;
        pendingImportStats = st;
        String msg = tr(
                "对话 " + st.conversations + " 段 · 消息 " + st.messages + " 条\n"
                        + "长期记忆 " + st.memory + " 条 · 收藏 " + st.favorites
                        + " 项 · 设置 " + st.settingsKeys + " 项\n"
                        + (st.exportedAt.isEmpty() ? "" : "导出时间：" + st.exportedAt + "\n")
                        + "审核扫描：拦截替换 " + st.blocked + " 条，移除疑似密钥 "
                        + st.redacted + " 处\n"
                        + "与现有数据比对：新增对话约 " + st.added + " 段，重复跳过 "
                        + st.duplicates + " 项，同 id 冲突保留副本 " + st.conflicts + " 段\n\n"
                        + "AI生成标识：包内 Arden 回复为 AI 生成内容。\n"
                        + (st.single
                                ? "这是单会话历史包，将合并加入你的历史，不影响现有对话。"
                                : "「合并」保留现有数据并加入新内容；「覆盖」用包内数据替换现有对话/记忆/收藏。"),
                "Chats " + st.conversations + " · Messages " + st.messages + "\n"
                        + "Memory " + st.memory + " · Favorites " + st.favorites
                        + " · Settings " + st.settingsKeys + "\n"
                        + "Moderation scan: " + st.blocked + " replaced, "
                        + st.redacted + " suspected keys removed\n"
                        + "Vs current data: ~" + st.added + " new chats, "
                        + st.duplicates + " duplicates skipped, "
                        + st.conflicts + " id conflicts kept as copies\n\n"
                        + "AI-generated label: Arden replies are AI-generated.\n"
                        + (st.single
                                ? "Single-chat package: it will be merged in."
                                : "Merge keeps current data; Overwrite replaces chats/memory/favorites."));
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(tr("导入预览", "Import preview"))
                .setMessage(msg)
                .setPositiveButton(tr("合并导入", "Merge"), (d, w) -> applyImport(false))
                .setNegativeButton(tr("取消", "Cancel"), null);
        if (!st.single) {
            builder.setNeutralButton(tr("覆盖导入", "Overwrite"), (d, w) ->
                    new AlertDialog.Builder(this)
                            .setTitle(tr("确认覆盖？", "Overwrite?"))
                            .setMessage(tr("现有对话、长期记忆与收藏将被包内数据替换，无法恢复。"
                                            + "API Key、账号与安全设置不受影响。",
                                    "Current chats, memory and favorites will be replaced. "
                                            + "API key, account and safety settings are untouched."))
                            .setPositiveButton(tr("覆盖", "Overwrite"), (d2, w2) -> applyImport(true))
                            .setNegativeButton(tr("取消", "Cancel"), null).show());
        }
        builder.show();
    }

    @SuppressWarnings("unchecked")
    void applyImport(boolean overwrite) {
        if (pendingImport == null) return;
        try {
            java.util.Map<String, Object> data = overwrite
                    ? pendingImport.data
                    : HistoryCore.merge(buildHistoryData(-1), pendingImport);
            if (overwrite) {
                // 覆盖导入删掉的对话/记忆记墓碑，避免云同步把它们拉回来
                java.util.Set<String> keepConv = new java.util.HashSet<>();
                Object oc = data.get("conversations");
                if (oc instanceof java.util.List) {
                    for (Object o : (java.util.List<Object>) oc) {
                        if (o instanceof java.util.Map) {
                            keepConv.add(String.valueOf(
                                    ((java.util.Map<?, ?>) o).get("id")));
                        }
                    }
                }
                ensureSessionIds();
                for (int i = 0; i < sessions.length(); i++) {
                    JSONObject sess = sessions.optJSONObject(i);
                    if (sess != null && !keepConv.contains(sess.optString("id"))) {
                        recordTombstone(SyncCore.KIND_CONVERSATION,
                                sess.optString("id"));
                    }
                }
                java.util.Set<String> keepMem = new java.util.HashSet<>();
                Object om = data.get("memory");
                if (om instanceof java.util.List) {
                    for (Object o : (java.util.List<Object>) om) {
                        if (o instanceof java.util.Map) {
                            keepMem.add(String.valueOf(
                                    ((java.util.Map<?, ?>) o).get("id")));
                        }
                    }
                }
                for (MemoryCore.Entry e : loadMemory()) {
                    if (!keepMem.contains(String.valueOf(e.id))) {
                        recordTombstone(SyncCore.KIND_MEMORY, String.valueOf(e.id));
                    }
                }
            }
            applyDataMap(data, overwrite);
            int blocked = pendingImportStats == null ? 0 : pendingImportStats.blocked;
            pendingImport = null;
            pendingImportStats = null;
            toast(tr("导入完成（审核拦截替换 " + blocked + " 条）",
                    "Import done (" + blocked + " blocked by moderation)"));
            recreate();
        } catch (Exception e) {
            toast(tr("导入失败", "Import failed"));
        }
    }

    /**
     * 把一份完整数据（对话/记忆/收藏/设置）写回本地。历史包导入与
     * 云同步合并共用；内容在此之前已逐条审核。设置只按白名单回写，
     * API Key/账号/安全开关永不被覆盖。overwriteSettings=true 时
     * 白名单内缺失的设置会被移除（覆盖导入）。
     */
    @SuppressWarnings("unchecked")
    void applyDataMap(java.util.Map<String, Object> data, boolean overwriteSettings) {
        try {
            Object convs = data.get("conversations");
            sessions = new JSONArray(HistoryCore.writeJson(
                    convs == null ? new ArrayList<>() : convs, false));
            ensureSessionIds();
            currentSession = sessions.length() > 0 ? 0 : -1;
            // memory
            JSONArray memArr = new JSONArray();
            Object mem = data.get("memory");
            if (mem instanceof java.util.List) {
                for (Object o : (java.util.List<Object>) mem) {
                    if (o instanceof java.util.Map) {
                        java.util.Map<String, Object> e = (java.util.Map<String, Object>) o;
                        memArr.put(new JSONObject()
                                .put("id", e.get("id") instanceof Number
                                        ? ((Number) e.get("id")).longValue()
                                        : parseLongOr(e.get("id"),
                                                System.currentTimeMillis()))
                                .put("cat", String.valueOf(e.getOrDefault("cat", "其他")))
                                .put("text", String.valueOf(e.getOrDefault("text", "")))
                                .put("ts", e.get("ts") instanceof Number
                                        ? ((Number) e.get("ts")).longValue() : 0));
                    }
                }
            }
            // favorites
            StringBuilder favReplies = new StringBuilder();
            StringBuilder favTools = new StringBuilder();
            Object fav = data.get("favorites");
            if (fav instanceof java.util.Map) {
                java.util.Map<String, Object> favMap = (java.util.Map<String, Object>) fav;
                Object replies = favMap.get("replies");
                if (replies instanceof java.util.List) {
                    for (Object o : (java.util.List<Object>) replies) {
                        String text = o instanceof java.util.Map
                                ? String.valueOf(((java.util.Map<String, Object>) o)
                                        .getOrDefault("text", ""))
                                : String.valueOf(o);
                        if (!text.trim().isEmpty()) {
                            if (favReplies.length() > 0) favReplies.append("\n---\n");
                            favReplies.append(text.trim());
                        }
                    }
                }
                Object tools = favMap.get("tools");
                if (tools instanceof java.util.List) {
                    for (Object o : (java.util.List<Object>) tools) {
                        if (favTools.length() > 0) favTools.append(",");
                        favTools.append(String.valueOf(o));
                    }
                }
            }
            // settings (allowlist only; safety/account/key untouched)
            SharedPreferences.Editor editor = prefs.edit();
            editor.putString("sessions", sessions.toString());
            editor.putString("memory_entries", memArr.toString());
            editor.putString("fav_replies", favReplies.toString());
            editor.putString("fav_tools", favTools.toString());
            java.util.Map<String, Object> settings = data.get("settings") instanceof java.util.Map
                    ? (java.util.Map<String, Object>) data.get("settings")
                    : new java.util.LinkedHashMap<>();
            for (String[] kv : EXPORT_SETTING_KEYS) {
                if (!settings.containsKey(kv[0])) {
                    if (overwriteSettings) editor.remove(kv[0]);
                    continue;
                }
                Object v = settings.get(kv[0]);
                switch (kv[1]) {
                    case "b":
                        if (v instanceof Boolean) editor.putBoolean(kv[0], (Boolean) v);
                        break;
                    case "i":
                        if (v instanceof Number) editor.putInt(kv[0], ((Number) v).intValue());
                        break;
                    case "f":
                        if (v instanceof Number) editor.putFloat(kv[0], ((Number) v).floatValue());
                        break;
                    default:
                        if (v instanceof String) editor.putString(kv[0], (String) v);
                        break;
                }
            }
            editor.apply();
            fontScale = prefs.getFloat("font_scale", 1f);
            applyTheme(prefs.getBoolean("light_theme", true));
        } catch (Exception e) {
            toast(tr("数据写入失败", "Failed to write data"));
        }
    }

    static long parseLongOr(Object v, long fallback) {
        try {
            return Long.parseLong(String.valueOf(v).trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    void exportBackup() { exportHistoryPackage(-1); }

    void importBackup() { importHistoryPackage(); }

    void showTextPage(String title, String body) {
        if (content == null) {
            new AlertDialog.Builder(this).setTitle(title).setMessage(body)
                    .setPositiveButton(tr("知道了", "OK"), null).show();
            return;
        }
        tab = 4;
        buildNav();
        content.removeAllViews();
        Button back = chip("← 返回", false);
        back.setOnClickListener(v -> showTab(4));
        content.addView(back);
        content.addView(tv(title, 20, TEXT, true));
        TextView text = tv(body, 14, TEXT, false);
        text.setTextIsSelectable(true);
        content.addView(text);
    }
}
