package com.jj.musechat;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.UnderlineSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.ArrayList;
import java.util.Set;

public class ChatActivity extends Activity {
    static final String BASE = com.kilon.agentvscreen.BuildConfig.MUSE_RELAY_BASE;
    LinearLayout list;
    ScrollView scroll;
    EditText input;
    Button micBtn;
    Button actionBtn;
    SpeechRecognizer recognizer;
    String pendingKind = null, pendingWho = null, pendingContent = null;
    java.util.List<String[]> pendingMatches = null;
    String pendingSearch = null;
    boolean pendingConfirm = false;
    boolean listening = false;
    Handler ui = new Handler(Looper.getMainLooper());
    long lastId = 0;
    Set<Long> seenIds = new HashSet<Long>();
    Map<String, TextView> statusByCid = new HashMap<String, TextView>();
    Map<String, Button[]> apprBtns = new HashMap<String, Button[]>();
    Map<String, String> apprResults = new HashMap<String, String>();
    MediaRecorder recorder;
    File recFile;
    boolean recording = false;
    MediaPlayer player;
    boolean initialLoad = true;
    boolean stickBottom = true;
    FrameLayout rootView;
    View drawerView;

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    GradientDrawable bg(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        return d;
    }

    GradientDrawable grad(String c1, String c2, int radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{Color.parseColor(c1), Color.parseColor(c2)});
        d.setCornerRadius(dp(radius));
        return d;
    }

    GradientDrawable gradStroke(String c1, String c2, int radius, String stroke) {
        GradientDrawable d = grad(c1, c2, radius);
        d.setStroke(dp(1), Color.parseColor(stroke));
        return d;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        rootView = root;
        // Match the original Agent-VScreen (miuix, brand violet #7B6CFF) palette.
        GradientDrawable rootBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.parseColor("#F6F5FB"), Color.parseColor("#EFEDF8")});
        root.setBackground(rootBg);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setPadding(dp(8), dp(10), dp(12), dp(4));
        // Settings button top-left: opens the left half-screen drawer.
        GearView gear = new GearView(this);
        gear.setContentDescription("设置");
        gear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { toggleDrawer(); }
        });
        titleRow.addView(gear, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = new TextView(this);
        title.setText("Muse隧道");
        title.setTextColor(Color.parseColor("#0E1220")); title.setTextSize(19);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(titleRow);

        scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(4), dp(12), dp(116));
        scroll.addView(list);
        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            public void onScrollChange(View v, int x, int y, int ox, int oy) {
                if (!initialLoad) stickBottom = nearBottom();
            }
        });
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout barWrap = new LinearLayout(this);
        barWrap.setOrientation(LinearLayout.HORIZONTAL);
        barWrap.setPadding(0, 0, 0, 0);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        bar.setBackground(gradStroke("#F2FFFFFF", "#E6FFFFFF", 28, "#1A7B6CFF"));
        bar.setElevation(dp(14));

        Button plus = mkBtn("+", "#E9E6FA");
        plus.setTextSize(24);
        plus.setPadding(0, 0, 0, dp(2));
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startActivityForResult(i, 1);
            }
        });
        bar.addView(plus, new LinearLayout.LayoutParams(dp(42), dp(42)));

        input = new EditText(this);
        input.setHint("发消息给 Muse");
        input.setHintTextColor(Color.parseColor("#8A8FA3"));
        input.setTextColor(Color.parseColor("#0E1220")); input.setTextSize(16);
        input.setBackground(gradStroke("#F1EFFA", "#ECE9F8", 22, "#147B6CFF"));
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        input.setMaxLines(4);
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));

        actionBtn = mkBtn("\uD83C\uDFA4", "#7B6CFF");
        actionBtn.setTextSize(18);
        actionBtn.setPadding(0, 0, 0, 0);
        actionBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String text = input.getText().toString().trim();
                if (text.length() > 0) {
                    input.setText("");
                    sendText(text);
                } else if (recording || listening) {
                    stopVoice();
                } else {
                    startVoice();
                }
            }
        });
        bar.addView(actionBtn, new LinearLayout.LayoutParams(dp(42), dp(42)));
        micBtn = actionBtn;
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) { updateActionBtn(); }
        });
        updateActionBtn();
        barWrap.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(-1, -2);
        barLp.gravity = Gravity.BOTTOM;
        barLp.leftMargin = dp(12); barLp.rightMargin = dp(12); barLp.bottomMargin = dp(12);
        root.addView(barWrap, barLp);
        setContentView(root);

        // Permissions are owned by Agent-VScreen setup (one place, no duplicate
        // requests from the chat layer); first entry shows the guide instead.
        try { startService(new Intent(this, NotifyService.class)); } catch (Exception e) { }
        maybeShowFirstGuide();

        poll(); autoUpdateCheck();
        ui.postDelayed(new Runnable() {
            public void run() { poll(); ui.postDelayed(this, 3000); }
        }, 3000);
    }

    // ---- left settings drawer (half screen, original interface inside) ----
    void openMainPage(String page) {
        hideDrawer();
        Intent i = new Intent();
        i.setClassName(getPackageName(), "com.kilon.agentvscreen.ui.MainActivity");
        if (page != null) i.putExtra("page", page);
        startActivity(i);
    }
    void toggleDrawer() { if (drawerView != null) hideDrawer(); else showDrawer(); }
    void hideDrawer() {
        if (drawerView != null && rootView != null) rootView.removeView(drawerView);
        drawerView = null;
    }
    TextView drawerRow(LinearLayout panel, String text, final Runnable act) {
        TextView tv = new TextView(this);
        tv.setText(text); tv.setTextSize(16);
        tv.setTextColor(Color.parseColor("#0E1220"));
        tv.setPadding(dp(18), dp(14), dp(18), dp(14));
        tv.setBackground(bg(Color.WHITE, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        panel.addView(tv, lp);
        tv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { act.run(); }
        });
        return tv;
    }
    void showDrawer() {
        if (rootView == null) return;
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.parseColor("#660E1220"));
        overlay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { hideDrawer(); }
        });
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(28), dp(16), dp(16));
        panel.setBackground(grad("#FFFFFF", "#F4F2FC", 0));
        panel.setElevation(dp(16));
        panel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { }
        });
        TextView head = new TextView(this);
        head.setText("设置");
        head.setTextSize(22); head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setTextColor(Color.parseColor("#0E1220"));
        panel.addView(head);
        TextView sub = new TextView(this);
        sub.setText("权限与连接只在 Agent-VScreen 里设置一次，聊天直接走本机通道，不填令牌。\n当前特权：" + ShizukuShell.statusText());
        sub.setTextSize(13); sub.setTextColor(Color.parseColor("#6B7186"));
        sub.setPadding(0, dp(6), 0, dp(8));
        panel.addView(sub);
        drawerRow(panel, "连接与权限指引", new Runnable() { public void run() { openMainPage("SETUP"); } });
        drawerRow(panel, "现在（副屏状态）", new Runnable() { public void run() { openMainPage("HOME"); } });
        drawerRow(panel, "接入（智能体 / MCP）", new Runnable() { public void run() { openMainPage("CONNECT"); } });
        drawerRow(panel, "记录", new Runnable() { public void run() { openMainPage("RECORDS"); } });
        drawerRow(panel, "Agent-VScreen 设置", new Runnable() { public void run() { openMainPage("SETTINGS"); } });
        drawerRow(panel, "指令设置（本地指令 / 模型 / 导入）", new Runnable() { public void run() {
            hideDrawer(); startActivity(new Intent(ChatActivity.this, ChatSettingsActivity.class));
        } });
        int w = getResources().getDisplayMetrics().widthPixels / 2;
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(w, -1);
        plp.gravity = Gravity.START;
        overlay.addView(panel, plp);
        drawerView = overlay;
        rootView.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    }
    void maybeShowFirstGuide() {
        android.content.SharedPreferences sp = getSharedPreferences("muse_ui", MODE_PRIVATE);
        if (sp.getBoolean("guide_shown", false)) return;
        sp.edit().putBoolean("guide_shown", true).apply();
        new android.app.AlertDialog.Builder(this)
            .setTitle("连接设置指引")
            .setMessage("以后打开应用直接进聊天界面。\n\n1. 点左上角设置，打开「连接与权限指引」，按 Agent-VScreen 向导完成一次授权（Shizuku/Stellar、无障碍、悬浮窗、通知等）。\n2. 授权只做一次：聊天与副屏共用同一套权限，本机直连，不用填令牌或配置文件。\n3. 原 Agent-VScreen 界面都在左侧设置抽屉里。")
            .setPositiveButton("去连接设置", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) { openMainPage("SETUP"); }
            })
            .setNegativeButton("知道了", null)
            .show();
    }

    Button mkBtn(String text, String color) {
        Button b = new Button(this);
        b.setText(text); b.setTextColor(Color.WHITE); b.setTextSize(15);
        String c2 = color;
        if ("#0ad06a".equals(color) || "#06a855".equals(color)) { color = "#34D399"; c2 = "#10B981"; }
        else if ("#7B6CFF".equals(color)) { color = "#7B6CFF"; c2 = "#6C5CE7"; }
        else if ("#E9E6FA".equals(color) || "#3a424c".equals(color) || "#262c34".equals(color)) { color = "#E9E6FA"; c2 = "#DDD7F7"; b.setTextColor(Color.parseColor("#0E1220")); }
        else if ("#c0392b".equals(color)) { color = "#d93a30"; c2 = "#b3261e"; }
        b.setBackground(grad(color, c2, 22));
        b.setElevation(dp(5));
        b.setPadding(dp(14), 0, dp(14), 0);
        return b;
    }

    String fmtTs(long ts) {
        return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date(ts));
    }

    boolean nearBottom() {
        if (scroll == null || list == null) return true;
        int remain = list.getHeight() - (scroll.getScrollY() + scroll.getHeight());
        return remain < dp(240);
    }
    void scrollBottom() { scrollBottom(false); }
    void scrollBottom(boolean force) {
        if (!force && !initialLoad && !stickBottom) return;
        stickBottom = true;
        scroll.post(new Runnable() { public void run() { scroll.fullScroll(View.FOCUS_DOWN); } });
        scroll.postDelayed(new Runnable() { public void run() { scroll.fullScroll(View.FOCUS_DOWN); } }, 120);
    }

    // ---- message rendering ----
    TextView addBubble(String from, long ts, String status) {
        boolean mine = "jj".equals(from);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(mine ? Gravity.END : Gravity.START);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-1, -2);
        wp.topMargin = dp(10);
        list.addView(wrap, wp);

        TextView time = new TextView(this);
        time.setText(fmtTs(ts));
        time.setTextColor(Color.parseColor("#8a929c")); time.setTextSize(11);
        time.setPadding(dp(4), 0, dp(4), dp(2));
        time.setGravity(mine ? Gravity.END : Gravity.START);
        wrap.addView(time, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout bubble = new LinearLayout(this);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setBackground(mine ? grad("#7B6CFF", "#6C5CE7", 18) : grad("#FFFFFF", "#FBFAFF", 18));
        bubble.setElevation(dp(5));
        bubble.setPadding(dp(15), dp(11), dp(15), dp(11));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.leftMargin = mine ? dp(60) : 0; bp.rightMargin = mine ? 0 : dp(60);
        wrap.addView(bubble, bp);
        wrap.setTag(bubble);

        if (status != null) {
            TextView st = new TextView(this);
            st.setText(status); st.setTextColor(Color.parseColor("#8a929c")); st.setTextSize(11);
            st.setPadding(dp(4), dp(2), dp(4), 0);
            st.setGravity(mine ? Gravity.END : Gravity.START);
            wrap.addView(st, new LinearLayout.LayoutParams(-1, -2));
            bubble.setTag(st);
        }
        scrollBottom();
        return null;
    }

    LinearLayout lastBubble() {
        View wrap = list.getChildAt(list.getChildCount() - 1);
        return (LinearLayout) wrap.getTag();
    }

    TextView bubbleText(LinearLayout bubble, String text) { return bubbleText(bubble, text, false); }

    TextView bubbleText(LinearLayout bubble, String text, final boolean mine) {
        TextView tv = new TextView(this);
        tv.setTextColor(mine ? Color.WHITE : Color.parseColor("#0E1220")); tv.setTextSize(16);
        if (text == null) text = "";
        SpannableString ss = new SpannableString(text);
        java.util.regex.Matcher mt = java.util.regex.Pattern.compile("(https?://|www\\.)[^\\s<>\"'\\u4e00-\\u9fff\\u3000-\\u303f\\uff00-\\uffef]+").matcher(text);
        boolean has = false;
        while (mt.find()) {
            int st = mt.start(), en = mt.end();
            while (en > st && "，。；、）】》".indexOf(text.charAt(en - 1)) >= 0) en--;
            String raw = text.substring(st, en); final String url = raw.startsWith("www.") ? "https://" + raw : raw;
            ss.setSpan(new ClickableSpan() {
                public void onClick(View v) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) {}
                }
                public void updateDrawState(android.text.TextPaint ds) {
                    ds.setColor(Color.parseColor(mine ? "#FFE082" : "#6C5CE7")); ds.setUnderlineText(true);
                }
            }, st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new UnderlineSpan(), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new ForegroundColorSpan(Color.parseColor(mine ? "#FFE082" : "#6C5CE7")), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new StyleSpan(Typeface.BOLD), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            has = true;
        }
        tv.setText(ss);
        if (has) { tv.setMovementMethod(LinkMovementMethod.getInstance()); tv.setLinkTextColor(Color.parseColor(mine ? "#FFE082" : "#6C5CE7")); }
        bubble.addView(tv);
        return tv;
    }

    void addMessage(final JSONObject m) {
        try {
            long id = m.optLong("id", 0);
            String cid = m.optString("cid", "");
            if (id > 0) {
                if (seenIds.contains(id)) return;
                seenIds.add(id);
                if (id > lastId) lastId = id;
            }
            if (cid.length() > 0 && statusByCid.containsKey(cid)) {
                TextView st = statusByCid.get(cid);
                if (st != null) st.setText("已送达");
                return;
            }
            String from = m.optString("from", "muse");
            String kind = m.optString("kind", "");
            if ("command_result".equals(kind) || "command".equals(kind)) return; // internal, never shown as chat
            String text = m.optString("text", "");

            if ("approval_result".equals(kind)) {
                String aid = m.optString("approvalId", "");
                apprResults.put(aid, m.optString("result", ""));
                markApproval(aid, m.optString("result", ""));
            }
            addBubble(from, id > 0 ? id : System.currentTimeMillis(), null);
            LinearLayout bubble = lastBubble();

            if ("approval".equals(kind)) {
                bubbleText(bubble, text, "jj".equals(from));
                final String aid = m.optString("approvalId", "");
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(10), 0, 0);
                final Button ok = mkBtn("批准", "#0ad06a");
                final Button no = mkBtn("拒绝", "#3a424c");
                LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, dp(42), 1f);
                LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, dp(42), 1f);
                p2.leftMargin = dp(8);
                row.addView(ok, p1); row.addView(no, p2);
                bubble.addView(row, new LinearLayout.LayoutParams(dp(240), -2));
                apprBtns.put(aid, new Button[]{ok, no});
                ok.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { chooseApproval(aid, "approve", text); }
                });
                no.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { chooseApproval(aid, "reject", text); }
                });
                String prev = apprResults.get(aid);
                if (prev != null) markApproval(aid, prev);
            } else if ("file".equals(kind) && m.optString("fileId", "").length() > 0) {
                final String url = BASE + "/file/" + m.optString("fileId");
                final String mime = m.optString("mime", "");
                final String name = m.optString("name", "文件");
                if (mime.startsWith("image/")) {
                    final ImageView iv = new ImageView(this);
                    iv.setAdjustViewBounds(true);
                    bubble.addView(iv, new LinearLayout.LayoutParams(dp(180), -2));
                    loadImage(url, iv);
                    iv.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { openUrl(url); }
                    });
                } else if (mime.startsWith("audio/")) {
                    TextView tv = bubbleText(bubble, "▶ 语音（点击播放）");
                    tv.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { playAudio(url); }
                    });
                } else {
                    TextView tv = bubbleText(bubble, "📎 " + name + "（点击下载）");
                    tv.setPaintFlags(tv.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
                    tv.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { download(url, name); }
                    });
                }
                if (text.length() > 0) bubbleText(bubble, text, "jj".equals(from));
            } else if ("command".equals(kind)) {
                bubbleText(bubble, "⚙️ 指令：" + (text.length() > 0 ? text : m.optString("action", "") + " " + m.optString("target", "")), "jj".equals(from));
            } else if ("command_result".equals(kind)) {
                bubbleText(bubble, "✅ " + text, "jj".equals(from));
            } else {
                bubbleText(bubble, text, "jj".equals(from));
            }
            scrollBottom();
        } catch (Exception e) { }
    }

    void markApproval(String aid, String result) {
        Button[] bs = apprBtns.get(aid);
        if (bs == null) return;
        bs[0].setEnabled(false); bs[1].setEnabled(false);
        bs[0].setAlpha(0.45f); bs[1].setAlpha(0.45f);
        if ("approve".equals(result)) { bs[0].setText("已批准"); bs[0].setAlpha(1f); }
        else if ("reject".equals(result)) { bs[1].setText("已拒绝"); bs[1].setAlpha(1f); }
    }

    void chooseApproval(final String aid, final String result, final String text) {
        apprResults.put(aid, result);
        markApproval(aid, result);
        new Thread(new Runnable() { public void run() {
            try {
                JSONObject body = new JSONObject();
                body.put("from", "jj"); body.put("kind", "approval_result");
                body.put("approvalId", aid); body.put("result", result);
                body.put("text", ("approve".equals(result) ? "批准：" : "拒绝：") + text);
                postJson("/send", body);
            } catch (Exception e) { }
        } }).start();
    }

    // ---- sending ----
    String newCid() { return Long.toString(System.currentTimeMillis(), 36) + Math.random(); }


    // ---- local fast commands v12: multi-step plans run on the phone ----
    // A plan is a list of steps {type, arg, label}. If ANY segment cannot be
    // parsed locally, nothing runs locally and the original text is sent to
    // Muse as a normal message (no local bubble, no duplicate).
    java.util.List<String[]> parseLocalPlan(String text) {
        String t = text.trim().replaceAll("[。！!？?]+$", "");
        if (t.length() == 0 || t.length() > 120) return null;
        // local answers
        if (t.matches("现在几点|几点了|现在时间")) return plan1("answer_time", "", "报时");
        if (t.matches("今天几号|今天星期几|今天日期|几号了")) return plan1("answer_date", "", "报日期");
        if (t.matches("电量|还剩多少电|电池电量|手机电量")) return plan1("answer_battery", "", "查电量");
        if (t.contains("天气") && !t.matches(".*(北京|上海|广州|深圳|太原|西安|成都|重庆|武汉|南京|杭州).*")) {
            int days = 1;
            if (t.contains("一周") || t.contains("七天") || t.contains("7天")) days = 7;
            else if (t.contains("三天") || t.contains("3天")) days = 3;
            else if (t.contains("后天")) days = -2;
            else if (t.contains("明天") || t.contains("明日")) days = -1;
            return plan1("weather", String.valueOf(days), "查天气");
        }
        String norm = t.replace("再点", "，点").replace("再打开", "，打开").replace("再输入", "，输入")
                       .replace("再发送", "，发送").replace("再滑", "，滑").replace("再播放", "，播放")
                       .replaceAll("点赞点红心", "点赞，点红心").replaceAll("点赞点爱心", "点赞，点爱心");
        String[] segs = norm.split("，|,|、|；|;|并且|并|然后|接着|之后");
        java.util.List<String[]> steps = new java.util.ArrayList<String[]>();
        for (String seg : segs) {
            String g = seg.trim();
            if (g.length() == 0) continue;
            if (!parseSegment(g, steps)) return null;
        }
        return steps.isEmpty() ? null : steps;
    }
    String[] st(String type, String arg, String label) { return new String[]{type, arg, label}; }
    java.util.List<String[]> plan1(String type, String arg, String label) {
        java.util.List<String[]> l = new java.util.ArrayList<String[]>();
        l.add(st(type, arg, label));
        return l;
    }
    boolean parseSegment(String g, java.util.List<String[]> steps) {
        java.util.regex.Matcher m;
        if (g.contains("点赞") || g.contains("点个赞")) { steps.add(st("clickdesc", "赞", "点赞")); if (g.contains("红心") || g.contains("爱心")) steps.add(st("clickdesc", "喜欢", "点红心")); return true; }
        if (g.contains("红心") || g.contains("爱心") || g.matches("点喜欢")) { steps.add(st("clickdesc", "喜欢", "点红心")); return true; }
        if (g.matches("点收藏|收藏")) { steps.add(st("clickdesc", "收藏", "收藏")); return true; }
        if (g.matches("点关注|关注")) { steps.add(st("clickdesc", "关注", "关注")); return true; }
        if (g.matches("点评论|打开评论")) { steps.add(st("clickdesc", "评论", "评论")); return true; }
        if (g.matches("点分享|分享")) { steps.add(st("clickdesc", "分享", "分享")); return true; }
        if (g.equals("发送")) { steps.add(st("clicktext", "发送", "发送")); return true; }
        if (g.matches("返回|后退")) { steps.add(st("key", "KEYCODE_BACK", "返回")); return true; }
        if (g.matches("主页|回桌面|回到桌面|回到主页|返回桌面")) { steps.add(st("key", "KEYCODE_HOME", "主页")); return true; }
        if (g.matches("最近任务|多任务")) { steps.add(st("key", "KEYCODE_APP_SWITCH", "最近任务")); return true; }
        if (g.matches("截屏|截图|截个屏|截张图")) { steps.add(st("key", "KEYCODE_SYSRQ", "截屏")); return true; }
        if (g.matches("锁屏|锁上屏幕|息屏")) { steps.add(st("key", "KEYCODE_POWER", "锁屏")); return true; }
        if (g.matches("亮屏|唤醒")) { steps.add(st("key", "KEYCODE_WAKEUP", "亮屏")); return true; }
        if (g.matches("通知栏|下拉通知")) { steps.add(st("shell", "cmd statusbar expand-notifications", "通知栏")); return true; }
        if (g.matches("收起通知|关闭通知栏")) { steps.add(st("shell", "cmd statusbar collapse", "收起通知")); return true; }
        if (g.matches("下一条")) { steps.add(st("swipe", "up", "下一条")); return true; }
        if (g.matches("上一条")) { steps.add(st("swipe", "down", "上一条")); return true; }
        if (g.matches("播放音乐|放歌")) { steps.add(st("key", "KEYCODE_MEDIA_PLAY", "播放音乐")); return true; }
        if (g.matches("亮度调高|调高亮度")) { steps.add(st("shell", "b=$(settings get system screen_brightness); settings put system screen_brightness $((b+40>255?255:b+40))", "亮度调高")); return true; }
        if (g.matches("亮度调低|调低亮度")) { steps.add(st("shell", "b=$(settings get system screen_brightness); settings put system screen_brightness $((b-40<10?10:b-40))", "亮度调低")); return true; }
        if (g.matches("打开WiFi|打开wifi|打开WIFI|开WiFi|把WiFi打开|把wifi打开")) { steps.add(st("shell", "svc wifi enable", "打开WiFi")); return true; }
        if (g.matches("关闭WiFi|关闭wifi|关闭WIFI|关WiFi|把WiFi关掉|关掉WiFi|关掉wifi")) { steps.add(st("shell", "svc wifi disable", "关闭WiFi")); return true; }
        if (g.matches("打开蓝牙|开蓝牙")) { steps.add(st("shell", "svc bluetooth enable", "打开蓝牙")); return true; }
        if (g.matches("关闭蓝牙|关蓝牙")) { steps.add(st("shell", "svc bluetooth disable", "关闭蓝牙")); return true; }
        if (g.matches("锁定方向|方向锁定")) { steps.add(st("shell", "settings put system accelerometer_rotation 0", "锁定方向")); return true; }
        if (g.matches("自动旋转|取消方向锁定")) { steps.add(st("shell", "settings put system accelerometer_rotation 1", "自动旋转")); return true; }
        if (g.matches("播放|暂停")) { steps.add(st("key", "KEYCODE_MEDIA_PLAY_PAUSE", "播放/暂停")); return true; }
        if (g.matches("下一首|下首")) { steps.add(st("key", "KEYCODE_MEDIA_NEXT", "下一首")); return true; }
        if (g.matches("上一首|上首")) { steps.add(st("key", "KEYCODE_MEDIA_PREVIOUS", "上一首")); return true; }
        if (g.matches("音量加|加大音量|音量调高|调高音量|声音大一点")) { steps.add(st("key", "KEYCODE_VOLUME_UP", "音量加")); return true; }
        if (g.matches("音量减|减小音量|音量调低|调低音量|声音小一点")) { steps.add(st("key", "KEYCODE_VOLUME_DOWN", "音量减")); return true; }
        if (g.matches("静音")) { steps.add(st("key", "KEYCODE_VOLUME_MUTE", "静音")); return true; }
        if (g.matches("打开手电筒|手电筒开|开手电|打开手电")) { steps.add(st("torch", "1", "手电筒开")); return true; }
        if (g.matches("关闭手电筒|手电筒关|关手电|关闭手电")) { steps.add(st("torch", "0", "手电筒关")); return true; }
        if (g.matches("上滑|往上滑|向上滑")) { steps.add(st("swipe", "up", "上滑")); return true; }
        if (g.matches("下滑|往下滑|向下滑")) { steps.add(st("swipe", "down", "下滑")); return true; }
        if (g.matches("左滑|往左滑")) { steps.add(st("swipe", "left", "左滑")); return true; }
        if (g.matches("右滑|往右滑")) { steps.add(st("swipe", "right", "右滑")); return true; }
        m = java.util.regex.Pattern.compile("^等待(\\d+)秒$").matcher(g);
        if (m.matches()) { steps.add(st("wait", m.group(1), "等" + m.group(1) + "秒")); return true; }
        m = java.util.regex.Pattern.compile("^搜索(.+)$").matcher(g);
        if (m.matches()) {
            steps.add(st("clicktext", "搜索", "点搜索"));
            steps.add(st("wait", "1", "等1秒"));
            steps.add(st("input", m.group(1).trim(), "输入「" + m.group(1).trim() + "」"));
            return true;
        }
        m = java.util.regex.Pattern.compile("^输入(.+)$").matcher(g);
        if (m.matches()) { steps.add(st("input", m.group(1).trim(), "输入")); return true; }
        m = java.util.regex.Pattern.compile("^(?:点文字|点击文字)[:：](.+)$").matcher(g);
        if (m.matches()) { steps.add(st("clicktext", m.group(1).trim(), "点文字「" + m.group(1).trim() + "」")); return true; }
        m = java.util.regex.Pattern.compile("^(?:点图标|点击图标)[:：](.+)$").matcher(g);
        if (m.matches()) {
            String ic = m.group(1).trim();
            if (ic.contains("表情")) steps.add(st("tapratio", "0.830,0.966", "点表情图标"));
            else steps.add(st("clickdesc", ic, "点图标「" + ic + "」"));
            return true;
        }
        m = java.util.regex.Pattern.compile("^点([^赞红心收藏关注评论分享].{0,11})$").matcher(g);
        if (m.matches() && !g.startsWith("点赞")) { steps.add(st("clicktext", m.group(1).trim(), "点「" + m.group(1).trim() + "」")); return true; }
        m = java.util.regex.Pattern.compile("^点击\\s*(\\d+)\\s*[,，]\\s*(\\d+)$").matcher(g);
        if (m.matches()) { steps.add(st("tap", m.group(1) + "," + m.group(2), "点击坐标")); return true; }
        m = java.util.regex.Pattern.compile("^点击(.+)$").matcher(g);
        if (m.matches()) { steps.add(st("clicktext", m.group(1).trim(), "点「" + m.group(1).trim() + "」")); return true; }
        m = java.util.regex.Pattern.compile("^播放(.+)$").matcher(g);
        if (m.matches()) {
            String app = m.group(1).trim();
            steps.add(st("openname", app, "打开" + app));
            steps.add(st("wait", "2", "等2秒"));
            steps.add(st("clickdesc_soft", "播放", "点播放"));
            steps.add(st("key", "KEYCODE_MEDIA_PLAY", "播放"));
            return true;
        }
        m = java.util.regex.Pattern.compile("^(?:打开|启动|运行)(.+)$").matcher(g);
        if (m.matches()) { steps.add(st("openname", m.group(1).trim(), "打开" + m.group(1).trim())); return true; }
        m = java.util.regex.Pattern.compile("^(?:关闭|退出)(.+)$").matcher(g);
        if (m.matches()) { steps.add(st("closename", m.group(1).trim(), "关闭" + m.group(1).trim())); return true; }
        m = java.util.regex.Pattern.compile("^拨打(\\d+)$").matcher(g);
        if (m.matches()) { steps.add(st("dial", m.group(1), "拨打")); return true; }
        m = java.util.regex.Pattern.compile("^复制(.+)$").matcher(g);
        if (m.matches()) { steps.add(st("copy", m.group(1).trim(), "复制")); return true; }
        if (g.startsWith("http://") || g.startsWith("https://")) { steps.add(st("url", g, "打开链接")); return true; }
        return false;
    }
    boolean tryLocalCommand(String text) {
        java.util.List<String[]> steps = parseLocalPlan(text);
        if (steps == null) return false;
        // A lone 打开/启动/运行X goes to the virtual screen by default
        // (no prefix needed); multi-step plans stay local main-screen.
        if (steps.size() == 1 && "openname".equals(steps.get(0)[0])) return false;
        jjBubble(text.trim());
        final java.util.List<String[]> plan = steps;
        new Thread(new Runnable() { public void run() { runLocalPlan(plan); } }).start();
        return true;
    }
    void runLocalPlan(java.util.List<String[]> steps) { runLocalPlan(steps, null); }
    void runLocalPlan(java.util.List<String[]> steps, final String skillId) {
        final String f = runLocalPlanSync(steps);
        if (skillId != null) {
            final boolean retired = SkillStore.record(ChatActivity.this, skillId, f == null);
            if (retired) ui.post(new Runnable() { public void run() {
                museBubble("技能最近 3 次失败 2 次，已自动停用。修好后说「启用技能」加技能名可恢复。");
            } });
        }
    }
    String runLocalPlanSync(java.util.List<String[]> steps) {
        final long start = System.currentTimeMillis();
        String fail = null;
        StringBuilder planLog = new StringBuilder("本地计划：");
        for (String[] stp : steps) planLog.append(" [").append(stp[0]).append("] ").append(stp[2]).append(";");
        appendOpLog(planLog.toString());
        for (String[] s : steps) {
            try {
                String type = s[0], arg = s[1];
                if ("open".equals(type) || "openname".equals(type) || "closename".equals(type)) {
                    String pkg = "open".equals(type) ? arg : packageForApp(arg);
                    if (pkg == null) { fail = s[2] + "（没找到应用）"; break; }
                    boolean ok;
                    if ("closename".equals(type)) {
                        ok = shellLocal("am force-stop " + pkg);
                    } else if ("com.tencent.mm".equals(pkg)) {
                        // System-level: clear-top straight to WeChat home.
                        ok = shellLocal("am start -n com.tencent.mm/.ui.LauncherUI -f 0x04000000");
                    } else {
                        ok = shellLocal("am start -n $(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "
                                + pkg + " | tail -1)");
                        if (!ok) {
                            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); ok = true; }
                        }
                    }
                    if (!ok) { fail = s[2]; break; }
                    Thread.sleep(steps.size() > 1 ? 1800 : 300);
                } else if ("wait".equals(type)) Thread.sleep(Long.parseLong(arg) * 1000);
                else if ("key".equals(type)) { if (!shellLocal("input keyevent " + arg)) { fail = s[2]; break; } Thread.sleep(150); }
                else if ("shell".equals(type)) { if (!shellLocal(arg)) { fail = s[2]; break; } Thread.sleep(150); }
                else if ("tap".equals(type)) { String[] xy = arg.split(","); if (!shellLocal("input tap " + xy[0] + " " + xy[1])) { fail = s[2]; break; } Thread.sleep(250); }
                else if ("swipe".equals(type)) {
                    int[] wh = shellScreenSize();
                    int w = wh[0], h = wh[1]; String cmd;
                    if ("up".equals(arg)) cmd = "input swipe " + w/2 + " " + (h*3/4) + " " + w/2 + " " + (h/4) + " 300";
                    else if ("down".equals(arg)) cmd = "input swipe " + w/2 + " " + (h/4) + " " + w/2 + " " + (h*3/4) + " 300";
                    else if ("left".equals(arg)) cmd = "input swipe " + (w*3/4) + " " + h/2 + " " + (w/4) + " " + h/2 + " 300";
                    else cmd = "input swipe " + (w/4) + " " + h/2 + " " + (w*3/4) + " " + h/2 + " 300";
                    if (!shellLocal(cmd)) { fail = s[2]; break; } Thread.sleep(400);
                }
                else if ("weather".equals(type)) { localWeather(Integer.parseInt(arg)); }
                else if ("tapratio".equals(type)) {
                    int[] wh = shellScreenSize();
                    String[] xy = arg.split(",");
                    int x = (int) (wh[0] * Double.parseDouble(xy[0]));
                    int y = (int) (wh[1] * Double.parseDouble(xy[1]));
                    if (!shellLocal("input tap " + x + " " + y)) { fail = s[2] + "（Shizuku/Stellar 未连接）"; break; }
                    Thread.sleep(300);
                }
                else if ("wechatsend".equals(type)) {
                    String[] wc = arg.split("\t", 2);
                    String err = wechatSendShell(wc[0], wc.length > 1 ? wc[1] : "");
                    postWxLog();
                    if (err != null) { fail = err; break; }
                }
                else if ("wechatemoji".equals(type)) {
                    String[] wc = arg.split("\t", 2);
                    String err = wechatEmojiFlow(wc[0], wc.length > 1 ? wc[1] : wc[0]);
                    postWxLog();
                    if (err != null) { fail = err; break; }
                }
                else if ("wechataction".equals(type)) {
                    String[] wc = arg.split("\t", 3);
                    String err = wechatActionShell(wc[0], wc.length > 1 ? wc[1] : "", wc.length > 2 ? wc[2] : "");
                    postWxLog();
                    if (err != null) { fail = err; break; }
                }
                else if ("wechatsearch".equals(type)) {
                    // System-level only: clear-top to WeChat home, shell taps,
                    // ADB keyboard broadcast. No accessibility simulation.
                    String prevIme = shellOut("settings get secure default_input_method");
                    shellOut("ime enable com.android.adbkeyboard/.AdbIME");
                    shellOut("ime set com.android.adbkeyboard/.AdbIME");
                    shellOut("am start -n com.tencent.mm/.ui.LauncherUI -f 0x04000000");
                    Thread.sleep(1500);
                    int[] wh = shellScreenSize();
                    shellOut("input tap " + (int) (wh[0] * 0.830) + " " + (int) (wh[1] * 0.079));
                    Thread.sleep(900);
                    shellOut("input tap " + (int) (wh[0] * 0.450) + " " + (int) (wh[1] * 0.079));
                    Thread.sleep(300);
                    adbInput(arg);
                    Thread.sleep(700);
                    restoreIme(prevIme);
                }
                else if ("clicktext".equals(type) || "clickdesc".equals(type) || "clickdesc_soft".equals(type) || "input".equals(type)) {
                    // System-level only: uiautomator dump via shell for bounds,
                    // ADB keyboard broadcast for text. No accessibility.
                    boolean ok = false;
                    if ("input".equals(type)) {
                        String prevIme = shellOut("settings get secure default_input_method");
                        shellOut("ime enable com.android.adbkeyboard/.AdbIME");
                        shellOut("ime set com.android.adbkeyboard/.AdbIME");
                        Thread.sleep(250);
                        adbInput(arg);
                        restoreIme(prevIme);
                        ok = true;
                    } else if (dumpStage()) {
                        ok = tapDumpNode(arg, 600);
                    }
                    if (!ok && !"clickdesc_soft".equals(type)) { fail = s[2]; break; }
                    Thread.sleep(300);
                }
                else if ("url".equals(type)) { Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(arg)); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
                else if ("dial".equals(type)) { Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + arg)); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
                else if ("copy".equals(type)) {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("muse", arg));
                }
                else if ("torch".equals(type)) {
                    android.hardware.camera2.CameraManager cm = (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
                    cm.setTorchMode(cm.getCameraIdList()[0], "1".equals(arg));
                }
                else if (type.startsWith("answer_")) { localAnswer(type); }
                else { fail = s[2] + "（未知步骤 " + type + "）"; break; }
            } catch (Exception e) { fail = s[2]; break; }
        }
        final String f = fail;
        final long ms = System.currentTimeMillis() - start;
        appendOpLog("本地计划结果：" + (f == null ? "完成" : "停在 " + f) + "（" + ms + "ms）");
        ui.post(new Runnable() { public void run() {
            toast(f == null ? "本地执行完成（" + ms + "ms）" : "本地执行停在：" + f);
        } });
        return f;
    }
    int[] shellScreenSize() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = dm.widthPixels, h = dm.heightPixels;
        String wm = shellOut("wm size");
        if (wm != null) {
            java.util.regex.Matcher mm = java.util.regex.Pattern.compile("(\\d+)x(\\d+)").matcher(wm);
            if (mm.find()) { w = Integer.parseInt(mm.group(1)); h = Integer.parseInt(mm.group(2)); }
        }
        return new int[]{w, h};
    }
    void restoreIme(String prevIme) {
        if (prevIme == null) return;
        java.util.regex.Matcher im = java.util.regex.Pattern.compile("([\\w.]+/[\\w.$]+)").matcher(prevIme);
        if (im.find() && !im.group(1).contains("adbkeyboard"))
            shellOut("ime set " + im.group(1));
    }
    // Find the green 发送 button by pixels from a system screencap.
    // Returns {cx, cy, minX, minY, maxX, maxY, count} or null.
    int[] findGreenSendButton(int w, int h) { return findGreenSendButton(w, h, 0.92); }
    int[] findGreenSendButton(int w, int h, double yFrom) {
        try {
            shellOut("screencap -p /sdcard/muse_wx.png");
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeFile("/sdcard/muse_wx.png");
            if (bmp == null) return null;
            int bw = bmp.getWidth(), bh = bmp.getHeight();
            int minX = bw, minY = bh, maxX = -1, maxY = -1, count = 0;
            for (int y = (int) (bh * yFrom); y < bh; y++) {
                for (int x = (int) (bw * 0.82); x < bw; x++) {
                    int px = bmp.getPixel(x, y);
                    int r = android.graphics.Color.red(px);
                    int g = android.graphics.Color.green(px);
                    int b = android.graphics.Color.blue(px);
                    if (g > 150 && r < 120 && b < 140 && g > r + 60) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                        count++;
                    }
                }
            }
            bmp.recycle();
            if (count < 3000 || maxX < 0) return null;
            int bwBtn = maxX - minX + 1, bhBtn = maxY - minY + 1;
            if (bwBtn < 100 || bwBtn > 280 || bhBtn < 60 || bhBtn > 200) return null;
            int cx = (minX + maxX) / 2 * w / bw;
            int cy = (minY + maxY) / 2 * h / bh;
            return new int[]{cx, cy, minX, minY, maxX, maxY, count};
        } catch (Exception e) { return null; }
    }
    String shellOut(String cmd) {
        if (ShizukuShell.binderAlive() && ShizukuShell.granted()) return ShizukuShell.exec(cmd, 15000);
        return null;
    }
    // Shell-driven WeChat send: accessibility tree is empty in WeChat on
    // this phone, so use Shizuku shell taps + uiautomator dump bounds.
    java.util.Map<String, double[]> loadCoordScript() {
        java.util.Map<String, double[]> map = new java.util.HashMap<String, double[]>();
        String text = null;
        try {
            java.io.File f = new java.io.File(getFilesDir(), "wechat_coords.txt");
            if (f.exists()) text = new String(readBytes(new java.io.FileInputStream(f)), "UTF-8");
            else text = new String(readBytes(getAssets().open("wechat_coords.txt")), "UTF-8");
        } catch (Exception e) { }
        if (text != null) {
            for (String line : text.split("\n")) {
                line = line.trim();
                if (line.length() == 0 || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq < 0) continue;
                String[] v = line.substring(eq + 1).split(",");
                if (v.length < 2) continue;
                try {
                    map.put(line.substring(0, eq).trim(), new double[]{
                        Double.parseDouble(v[0].trim()), Double.parseDouble(v[1].trim()),
                        v.length > 2 ? Double.parseDouble(v[2].trim()) : 800});
                } catch (Exception e) { }
            }
        }
        return map;
    }
    void tapCoord(java.util.Map<String, double[]> script, int w, int h, String name,
                  double defRx, double defRy, long defWait) throws Exception {
        double[] c = script.get(name);
        double rx = c != null ? c[0] : defRx;
        double ry = c != null ? c[1] : defRy;
        long wait = Math.min(c != null ? (long) c[2] : defWait, 1100);
        wxlog("tap " + name + " " + (int) (w * rx) + "," + (int) (h * ry));
        shellOut("input tap " + (int) (w * rx) + " " + (int) (h * ry));
        Thread.sleep(wait);
    }
    // Page confirmation via uiautomator dump. ShizukuShell.exec truncates
    // output at 3000 chars, so never cat the whole XML: dump to a file and
    // grep only the small piece needed. Returns false when the dump is
    // unusable (empty/blocked); callers then fall back to 32.1 coords.
    boolean dumpStage() {
        String rot = null;
        try {
            String r = shellOut("settings get system accelerometer_rotation");
            if (r != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("([01])\\s*$").matcher(r.trim());
                if (m.find()) rot = m.group(1);
            }
        } catch (Exception e) { }
        shellOut("rm -f /sdcard/muse_wx.xml; uiautomator dump /sdcard/muse_wx.xml >/dev/null 2>&1");
        if (rot != null) shellOut("settings put system accelerometer_rotation " + rot);
        String wc = shellOut("wc -c < /sdcard/muse_wx.xml 2>/dev/null");
        if (wc == null) return false;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(wc);
        long size = 0;
        while (m.find()) { try { size = Long.parseLong(m.group(1)); } catch (Exception e) { } }
        return size > 500;
    }
    boolean dumpHas(String fixed) {
        if (fixed == null || fixed.length() == 0) return false;
        String safe = fixed.replace("'", "").replace("\"", "");
        if (safe.length() == 0) return false;
        String out = shellOut("grep -F -c -- '" + safe + "' /sdcard/muse_wx.xml 2>/dev/null");
        if (out == null) return false;
        String[] lines = out.trim().split("\n");
        try { return Integer.parseInt(lines[lines.length - 1].trim()) > 0; }
        catch (Exception e) { return false; }
    }
    boolean tapDumpNode(String text, long wait) throws Exception {
        String safeText = text.replace("'", "");
        String out = shellOut("grep -oE '(text|content-desc)=\"" + safeText + "\"[^>]*bounds=\"[^\"]*\"' /sdcard/muse_wx.xml 2>/dev/null | head -1");
        if (out == null) return false;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
            "bounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"").matcher(out);
        if (!m.find()) return false;
        int x = (Integer.parseInt(m.group(1)) + Integer.parseInt(m.group(3))) / 2;
        int y = (Integer.parseInt(m.group(2)) + Integer.parseInt(m.group(4))) / 2;
        shellOut("input tap " + x + " " + y);
        Thread.sleep(wait);
        return true;
    }
    // Per JJ: open app, confirm page ONCE, then run the fixed coordinate
    // steps in order from that page's step. No re-confirming, for speed.
    // Steps: 1 search icon, 2 search input+paste who, 3 first result,
    // 4 profile 发消息, 5 msg input+paste content, 6 send.
    StringBuilder wxLog = new StringBuilder();
    void wxlog(String m) {
        wxLog.append(new java.text.SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(new java.util.Date()))
             .append(" ").append(m).append("\n");
    }
    // Operation log: internal + external files dir so Settings can show
    // it and Muse can read it via shell when needed. Local only.
    void appendOpLog(String text) {
        String entry = "---- " + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new java.util.Date()) + "\n" + text + "\n";
        try {
            java.io.FileOutputStream fos = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "wechat-send.log"), true);
            fos.write(entry.getBytes("UTF-8")); fos.close();
        } catch (Exception e) { }
        try {
            java.io.File dir = getExternalFilesDir(null);
            if (dir != null) {
                java.io.FileOutputStream fos = new java.io.FileOutputStream(new java.io.File(dir, "logs.txt"), true);
                fos.write(entry.getBytes("UTF-8")); fos.close();
            }
        } catch (Exception e) { }
    }
    void postWxLog() {
        // Local only (JJ 2026-12-13): no server round-trip for WeChat
        // sending. Log stays on the phone; result shown in-app.
        final String log = wxLog.toString();
        appendOpLog(log);
        final boolean ok = log.contains("greenBtn=gone");
        ui.post(new Runnable() { public void run() {
            museBubble(ok ? "微信已发送（本地直发，未经服务器）"
                          : "微信发送未确认成功，日志已存本地");
        } });
    }
    void adbInput(String text) throws Exception {
        String esc = text.replace("'", "'\\''");
        shellOut("am broadcast -a ADB_INPUT_TEXT --es msg '" + esc + "'");
        Thread.sleep(400);
    }
    // Open a WeChat chat by system shell: clear-top home, search by
    // WeChat ID, first result, profile 发消息. Caller handles IME.
    void wechatOpenChat(String who, int w, int h, java.util.Map<String, double[]> script) throws Exception {
        shellOut("am start -n com.tencent.mm/.ui.LauncherUI -f 0x04000000");
        Thread.sleep(1500);
        wxlog("home act=" + shellOut("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -2"));
        tapCoord(script, w, h, "search_icon", 0.83, 0.079, 1800);
        tapCoord(script, w, h, "search_input", 0.45, 0.079, 600);
        shellOut("input keyevent 123");
        shellOut("am broadcast -a ADB_CLEAR_TEXT >/dev/null 2>&1");
        adbInput(who);
        Thread.sleep(1100);
        tapCoord(script, w, h, "first_result", 0.50, 0.210, 2200);
        tapCoord(script, w, h, "profile_msg", 0.50, 0.516, 2500);
    }
    // Video/voice call and red packet via the chat + panel (system shell).
    // Red packet stops before payment password: JJ enters it himself.
    String wechatActionShell(String who, String action, String amount) throws Exception {
        if (shellOut("echo ok") == null) return "微信操作（Shizuku/Stellar 未连接或未授权）";
        int[] wh = shellScreenSize();
        int w = wh[0], h = wh[1];
        java.util.Map<String, double[]> script = loadCoordScript();
        wxLog = new StringBuilder();
        wxlog("start action=" + action + " amount=" + amount + " screen=" + w + "x" + h);
        String prevIme = shellOut("settings get secure default_input_method");
        shellOut("ime enable com.android.adbkeyboard/.AdbIME");
        shellOut("ime set com.android.adbkeyboard/.AdbIME");
        Thread.sleep(300);
        wechatOpenChat(who, w, h, script);
        restoreIme(prevIme);
        // Tap + to open the panel (screenshot-measured on JJ's phone).
        wxlog("tap plus " + (int) (w * 0.939) + "," + (int) (h * 0.966));
        shellOut("input tap " + (int) (w * 0.939) + " " + (int) (h * 0.966));
        Thread.sleep(800);
        if ("video".equals(action) || "voice".equals(action)) {
            wxlog("tap video-call icon " + (int) (w * 0.618) + "," + (int) (h * 0.723));
            shellOut("input tap " + (int) (w * 0.618) + " " + (int) (h * 0.723));
            Thread.sleep(900);
            // Choice sheet: try dump bounds first, fallback fixed rows.
            String label = "video".equals(action) ? "视频通话" : "语音通话";
            boolean tapped = dumpStage() && tapDumpNode(label, 1500);
            if (!tapped) {
                double ry = "video".equals(action) ? 0.800 : 0.875;
                wxlog("tap choice fallback " + label + " " + (int) (w * 0.5) + "," + (int) (h * ry));
                shellOut("input tap " + (int) (w * 0.5) + " " + (int) (h * ry));
                Thread.sleep(800);
            }
            wxlog("after call act=" + shellOut("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -2"));
            wxlog("greenBtn=gone(call-started)");
            return null;
        }
        if ("redpacket".equals(action)) {
            wxlog("tap redpacket icon " + (int) (w * 0.136) + "," + (int) (h * 0.852));
            shellOut("input tap " + (int) (w * 0.136) + " " + (int) (h * 0.852));
            Thread.sleep(1500);
            if (amount != null && amount.length() > 0) {
                // Amount field on the red-packet page; input via ADB IME,
                // then STOP: JJ taps 塞钱进红包 and enters payment
                // password himself.
                shellOut("ime set com.android.adbkeyboard/.AdbIME");
                Thread.sleep(250);
                shellOut("input tap " + (int) (w * 0.70) + " " + (int) (h * 0.205));
                Thread.sleep(500);
                adbInput(amount);
                Thread.sleep(300);
                restoreIme(prevIme);
            }
            wxlog("after redpacket act=" + shellOut("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -2"));
            wxlog("greenBtn=gone(redpacket-page)");
            return null;
        }
        return "未知微信动作 " + action;
    }
    // Random emoji (builtin skill): open the chat, tap the emoji icon,
    // tap one cell at random in the emoji panel, then tap 发送.
    // Panel coordinates are ESTIMATES pending on-phone calibration
    // (待校准): override via private wechat_coords.txt keys emoji_icon /
    // emoji_cell_tl. Grid step 0.117 x 0.070, 8 cols x 3 rows.
    String wechatEmojiShell(String who) throws Exception {
        if (shellOut("echo ok") == null) return "随机表情（Shizuku/Stellar 未连接或未授权）";
        int[] wh = shellScreenSize();
        int w = wh[0], h = wh[1];
        java.util.Map<String, double[]> script = loadCoordScript();
        wxLog = new StringBuilder();
        wxlog("start emoji who=" + who + " screen=" + w + "x" + h);
        String prevIme = shellOut("settings get secure default_input_method");
        shellOut("ime enable com.android.adbkeyboard/.AdbIME");
        shellOut("ime set com.android.adbkeyboard/.AdbIME");
        Thread.sleep(300);
        wechatOpenChat(who, w, h, script);
        restoreIme(prevIme);
        tapCoord(script, w, h, "emoji_icon", 0.830, 0.966, 900);
        double[] tl = script.get("emoji_cell_tl");
        double tlx = tl != null ? tl[0] : 0.090;
        double tly = tl != null ? tl[1] : 0.735;
        int col = (int) (Math.random() * 8);
        int row = (int) (Math.random() * 3);
        int ex = (int) (w * (tlx + col * 0.117));
        int ey = (int) (h * (tly + row * 0.070));
        wxlog("tap random emoji cell col=" + col + " row=" + row + " " + ex + "," + ey);
        shellOut("input tap " + ex + " " + ey);
        Thread.sleep(700);
        int[] btn = findGreenSendButton(w, h, 0.80);
        int sx, sy;
        if (btn != null) {
            sx = btn[0]; sy = btn[1];
            wxlog("emoji sendBtn pixels centre=" + sx + "," + sy);
        } else {
            sx = (int) (w * 0.912); sy = (int) (h * 0.948);
            wxlog("emoji sendBtn pixels not found, fallback centre=" + sx + "," + sy);
        }
        shellOut("input swipe " + sx + " " + sy + " " + sx + " " + sy + " 120");
        Thread.sleep(700);
        int[] btnAfter = findGreenSendButton(w, h, 0.80);
        wxlog("after emoji send greenBtn=" + (btnAfter == null ? "gone(input cleared)" : "still-present"));
        wxlog("after emoji act=" + shellOut("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -2"));
        return btnAfter == null ? null : "随机表情发送未确认（发送按钮还在，坐标待校准）";
    }

    // ---- semantic anchors (副屏 act, JJ 2026-12-13) ----
    // Skill steps may write 点文字:发送 / 点图标:表情 / 点编号:3.
    // Execution prefers Agent-VScreen act (OCR text / numbered icon
    // elements); local coordinate/dump tap is only the fallback.
    String[] semanticStep(String step) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(?:点文字|点击文字)[:：](.+)$").matcher(step.trim());
        if (m.matches()) return new String[]{"text", m.group(1).trim()};
        m = java.util.regex.Pattern.compile("^(?:点图标|点击图标)[:：](.+)$").matcher(step.trim());
        if (m.matches()) return new String[]{"icon", m.group(1).trim()};
        m = java.util.regex.Pattern.compile("^(?:点编号|点击编号)[:：]#?(\\d+)$").matcher(step.trim());
        if (m.matches()) return new String[]{"num", m.group(1)};
        return null;
    }
    // Returns null on success, failure text otherwise.
    String runSemanticStep(String step) {
        String[] sem = semanticStep(step);
        if (sem == null) return "步骤认不出：" + step;
        String actStep = "num".equals(sem[0]) ? "tap #" + sem[1] : "tap " + sem[1];
        VScreenClient.Result r = VScreenClient.act(this, actStep);
        appendOpLog("语义锚点 " + step + " -> act " + actStep + " : " + r.code
                + (r.stepsText.length() > 0 ? " " + r.stepsText : ""));
        if (r.ok) return null;
        // Fallback: local main-screen tap (dump text / known icon coord).
        if ("text".equals(sem[0]) || "icon".equals(sem[0])) {
            java.util.List<String[]> plan = parseLocalPlan(step);
            if (plan != null) {
                String f = runLocalPlanSync(plan);
                if (f == null) return null;
            }
        }
        return step + "（副屏 " + r.code + "，本地降级也没点中）";
    }
    // Find a numbered element whose text/desc/label contains key.
    JSONObject findElement(JSONArray els, String key) {
        if (els == null) return null;
        for (int i = 0; i < els.length(); i++) {
            JSONObject e = els.optJSONObject(i);
            if (e == null) continue;
            String all = e.optString("text") + " " + e.optString("desc")
                    + " " + e.optString("label") + " " + e.optString("name");
            if (all.contains(key)) return e;
        }
        return null;
    }
    // Random emoji, virtual-screen semantic flow first (launch 微信 ->
    // tap recipient text -> tap 表情 icon -> random panel cell ->
    // tap 发送 text). Any pre-send failure falls back to the main-
    // screen coordinate flow with a bubble note; a send tap whose
    // outcome is unknown never falls back (no double send).
    // Confirm dialog already shown by caller; call/payment rules same.
    String wechatEmojiFlow(String search, String display) throws Exception {
        wxLog = new StringBuilder();
        wxlog("start emoji vscreen search=" + search + " display=" + display);
        String fb = null;
        if (!VScreenClient.configured(this)) fb = "副屏未配置令牌";
        VScreenClient.Result r = null;
        if (fb == null) {
            r = VScreenClient.run(this, "launch 微信");
            wxlog("launch 微信 " + r.code + " " + r.stepsText);
            if (!r.ok) fb = "副屏打开微信失败 " + r.code;
        }
        if (fb == null) {
            r = VScreenClient.act(this, "tap " + display);
            wxlog("tap recipient " + r.code + " " + r.stepsText);
            if (!r.ok) {
                // Not in chat list: search by 微信号/手机号/name.
                VScreenClient.Result r2 = VScreenClient.act(this, "tap 搜索");
                if (r2.ok) r2 = VScreenClient.act(this, "type " + search);
                if (r2.ok) {
                    VScreenClient.Result lk = VScreenClient.look(this);
                    JSONObject e = findElement(lk.elements, display);
                    if (e == null) e = findElement(lk.elements, search);
                    if (e != null && e.optInt("n", 0) > 0)
                        r2 = VScreenClient.act(this, "tap #" + e.optInt("n"));
                    else r2 = null;
                }
                if (r2 == null || !r2.ok) fb = "副屏没找到联系人「" + display + "」";
                else wxlog("tap recipient via search ok");
            }
        }
        int sw = 0, sh = 0;
        if (fb == null) {
            r = VScreenClient.act(this, "tap 表情");
            wxlog("tap 表情图标 " + r.code + " " + r.stepsText);
            if (!r.ok) {
                VScreenClient.Result lk = VScreenClient.look(this);
                sw = lk.screenW; sh = lk.screenH;
                JSONObject e = findElement(lk.elements, "表情");
                if (e != null && e.optInt("n", 0) > 0)
                    r = VScreenClient.act(this, "tap #" + e.optInt("n"));
                if (!r.ok && sw > 0 && sh > 0)
                    r = VScreenClient.act(this, "tap " + (int) (sw * 0.830) + " " + (int) (sh * 0.966));
                if (!r.ok) fb = "副屏没点中表情图标 " + r.code;
            }
        }
        if (fb == null) {
            VScreenClient.Result lk = VScreenClient.look(this);
            if (lk.screenW > 0) { sw = lk.screenW; sh = lk.screenH; }
            java.util.List<Integer> cells = new java.util.ArrayList<Integer>();
            if (lk.elements != null && sh > 0) {
                for (int i = 0; i < lk.elements.length(); i++) {
                    JSONObject e = lk.elements.optJSONObject(i);
                    if (e == null || e.optInt("n", 0) <= 0) continue;
                    int y = e.optInt("y", 0);
                    String tx = e.optString("text");
                    if (y > sh * 0.62 && e.optBoolean("clickable", true)
                            && tx.length() <= 2 && !"发送".equals(tx))
                        cells.add(e.optInt("n"));
                }
            }
            wxlog("emoji panel cells=" + cells.size() + " screen=" + sw + "x" + sh);
            if (cells.size() >= 4) {
                int n = cells.get((int) (Math.random() * cells.size()));
                r = VScreenClient.act(this, "tap #" + n);
            } else if (sw > 0 && sh > 0) {
                int col = (int) (Math.random() * 8), row = (int) (Math.random() * 3);
                r = VScreenClient.act(this, "tap " + (int) (sw * (0.090 + col * 0.117))
                        + " " + (int) (sh * (0.735 + row * 0.070)));
            } else r = null;
            if (r == null || !r.ok) fb = "副屏随机点表情失败" + (r == null ? "" : " " + r.code);
        }
        if (fb != null) {
            final String note = fb;
            wxlog("fallback main-screen: " + note);
            ui.post(new Runnable() { public void run() {
                museBubble(note + "，已降级主屏坐标流程发随机表情。");
            } });
            return wechatEmojiShell(search);
        }
        r = VScreenClient.act(this, "tap 发送");
        wxlog("tap 发送 " + r.code + " " + r.stepsText);
        if (r.ok) return null;
        VScreenClient.Result lk = VScreenClient.look(this);
        if (findElement(lk.elements, "发送") == null) {
            wxlog("send button gone, assume sent (sticker direct-send?)");
            return null;
        }
        return "随机表情副屏发送未确认（" + r.code + "），不降级重发防重复";
    }
    String wechatSendShell(String who, String content) throws Exception {
        if (shellOut("echo ok") == null) return "微信发送（Shizuku/Stellar 未连接或未授权）";
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = dm.widthPixels, h = dm.heightPixels;
        String wm = shellOut("wm size");
        if (wm != null) {
            java.util.regex.Matcher mm = java.util.regex.Pattern.compile("(\\d+)x(\\d+)").matcher(wm);
            if (mm.find()) { w = Integer.parseInt(mm.group(1)); h = Integer.parseInt(mm.group(2)); }
        }
        java.util.Map<String, double[]> script = loadCoordScript();
        // Switch to ADB keyboard in background before running steps.
        wxLog = new StringBuilder();
        wxlog("start who=" + who + " content=" + content + " screen=" + w + "x" + h);
        String prevIme = shellOut("settings get secure default_input_method");
        wxlog("prevIme=" + prevIme);
        shellOut("ime enable com.android.adbkeyboard/.AdbIME");
        shellOut("ime set com.android.adbkeyboard/.AdbIME");
        Thread.sleep(300);
        // Bring WeChat home directly via clear-top intent (tested 2026-12-13).
        shellOut("am start -n com.tencent.mm/.ui.LauncherUI -f 0x04000000");
        Thread.sleep(1500);
        int step = 1;
        String act = shellOut("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -2");
        wxlog("home act=" + act);
        if (step <= 1) { wxlog("tap search_icon"); tapCoord(script, w, h, "search_icon", 0.83, 0.079, 1800); }
        if (step <= 2) {
            tapCoord(script, w, h, "search_input", 0.45, 0.079, 600);
            shellOut("input keyevent 123");
            shellOut("am broadcast -a ADB_CLEAR_TEXT >/dev/null 2>&1");
            adbInput(who);
            Thread.sleep(1100);
        }
        if (step <= 3) tapCoord(script, w, h, "first_result", 0.50, 0.210, 2200);
        if (step <= 4) tapCoord(script, w, h, "profile_msg", 0.50, 0.516, 2500);
        if (step <= 5) {
            wxlog("tap msg_input direct " + (int) (w * 0.449) + "," + (int) (h * 0.966));
            shellOut("input tap " + (int) (w * 0.449) + " " + (int) (h * 0.966));
            Thread.sleep(500);
            shellOut("input keyevent 123");
            shellOut("am broadcast -a ADB_CLEAR_TEXT >/dev/null 2>&1");
            adbInput(content);
            Thread.sleep(500);
        }
        // Tap 发送: locate the green button by system screencap pixels;
        // fallback to screenshot-measured centre 0.912,0.948.
        // Never press back (it exits the chat when keyboard is not up).
        String imeShown = shellOut("dumpsys input_method | grep -E 'mInputShown|mShowRequested' | head -2");
        wxlog("imeShown=" + imeShown);
        int[] btn = findGreenSendButton(w, h);
        int sx, sy;
        if (btn != null) {
            sx = btn[0]; sy = btn[1];
            wxlog("sendBtn pixels bbox=" + btn[2] + "," + btn[3] + "-" + btn[4] + "," + btn[5]
                    + " count=" + btn[6] + " centre=" + sx + "," + sy);
        } else {
            double sendRy = (imeShown != null && imeShown.contains("mInputShown=true")) ? 0.948 : 0.966;
            sx = (int) (w * 0.912); sy = (int) (h * sendRy);
            wxlog("sendBtn pixels not found, fallback centre=" + sx + "," + sy);
        }
        wxlog("tap send direct " + sx + "," + sy);
        shellOut("input swipe " + sx + " " + sy + " " + sx + " " + sy + " 120");
        Thread.sleep(700);
        int[] btnAfter = findGreenSendButton(w, h);
        wxlog("after send greenBtn=" + (btnAfter == null ? "gone(input cleared)" : "still-present"));
        String act2 = shellOut("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -2");
        wxlog("after send act=" + act2);
        if (prevIme != null) {
            java.util.regex.Matcher im = java.util.regex.Pattern.compile("([\\w.]+/[\\w.$]+)").matcher(prevIme);
            if (im.find() && !im.group(1).contains("adbkeyboard"))
                shellOut("ime set " + im.group(1));
        }
        return null;
    }
    String packageForApp(String name) {
        java.util.Map<String, String> known = new java.util.HashMap<String, String>();
        known.put("微信", "com.tencent.mm"); known.put("抖音", "com.ss.android.ugc.aweme");
        known.put("番茄小说", "com.dragon.read"); known.put("番茄", "com.dragon.read");
        known.put("支付宝", "com.eg.android.AlipayGphone"); known.put("淘宝", "com.taobao.taobao");
        known.put("京东", "com.jingdong.app.mall"); known.put("拼多多", "com.xunmeng.pinduoduo");
        known.put("美团", "com.sankuai.meituan"); known.put("高德地图", "com.autonavi.minimap");
        known.put("百度地图", "com.baidu.BaiduMap"); known.put("QQ", "com.tencent.mobileqq");
        known.put("哔哩哔哩", "tv.danmaku.bili"); known.put("B站", "tv.danmaku.bili");
        known.put("小红书", "com.xingin.xhs"); known.put("微博", "com.sina.weibo");
        known.put("设置", "com.android.settings"); known.put("相机", "com.android.camera");
        known.put("相册", "com.miui.gallery"); known.put("浏览器", "com.android.browser");
        if (known.containsKey(name)) return known.get(name);
        try {
            for (android.content.pm.ApplicationInfo ai : getPackageManager().getInstalledApplications(0)) {
                String label = String.valueOf(getPackageManager().getApplicationLabel(ai));
                if (label.equals(name)) return ai.packageName;
            }
        } catch (Exception e) { }
        return null;
    }
    boolean shellLocal(String shell) {
        if (ShizukuShell.binderAlive() && ShizukuShell.granted()) {
            String r = ShizukuShell.exec(shell, 8000);
            return r != null && r.startsWith("exit=0");
        }
        return false;
    }
    void localAnswer(final String type) {
        String ans;
        java.util.Calendar c = java.util.Calendar.getInstance();
        if ("answer_time".equals(type)) ans = String.format(Locale.CHINA, "现在 %02d:%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE), c.get(java.util.Calendar.SECOND));
        else if ("answer_date".equals(type)) {
            String[] wk = {"日","一","二","三","四","五","六"};
            ans = "今天 " + c.get(java.util.Calendar.YEAR) + "年" + (c.get(java.util.Calendar.MONTH)+1) + "月" + c.get(java.util.Calendar.DAY_OF_MONTH) + "日，星期" + wk[c.get(java.util.Calendar.DAY_OF_WEEK)-1];
        } else {
            Intent bi = registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int level = bi == null ? -1 : bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
            int scale = bi == null ? 100 : bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
            ans = level < 0 ? "读不到电量" : "电量 " + (level * 100 / scale) + "%";
        }
        final String a = ans;
        ui.post(new Runnable() { public void run() {
            addBubble("muse", System.currentTimeMillis(), null);
            bubbleText(lastBubble(), a, false);
            scrollBottom();
        } });
    }

    void localWeather(int days) {
        String ans;
        try {
            String url = "https://api.open-meteo.com/v1/forecast?latitude=37.746&longitude=112.737"
                + "&current=temperature_2m,weather_code,wind_speed_10m"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
                + "&timezone=Asia%2FShanghai&forecast_days=7";
            JSONObject j = Util.getJson(url, 10000);
            JSONObject cur = j.getJSONObject("current");
            JSONObject d = j.getJSONObject("daily");
            JSONArray dates = d.getJSONArray("time"), codes = d.getJSONArray("weather_code");
            JSONArray tmax = d.getJSONArray("temperature_2m_max"), tmin = d.getJSONArray("temperature_2m_min");
            JSONArray pop = d.getJSONArray("precipitation_probability_max");
            StringBuilder sb = new StringBuilder();
            if (days == 1) {
                sb.append("榆次现在约").append(Math.round(cur.getDouble("temperature_2m"))).append("℃，")
                  .append(wmo(cur.getInt("weather_code"))).append("，风速约")
                  .append(Math.round(cur.getDouble("wind_speed_10m"))).append("km/h。今天")
                  .append(wmo(codes.getInt(0))).append("，")
                  .append(Math.round(tmin.getDouble(0))).append("~").append(Math.round(tmax.getDouble(0))).append("℃");
                if (!pop.isNull(0)) sb.append("，降水概率").append(pop.getInt(0)).append("%");
                sb.append("。");
            } else {
                int from = days < 0 ? -days : 0;
                int to = days < 0 ? from + 1 : Math.min(days, dates.length());
                sb.append(days < 0 ? (days == -1 ? "榆次明天" : "榆次后天") : "榆次未来" + days + "天").append("：\n");
                String[] wk = {"周日","周一","周二","周三","周四","周五","周六"};
                for (int i = from; i < to; i++) {
                    java.util.Calendar cal = java.util.Calendar.getInstance();
                    cal.add(java.util.Calendar.DAY_OF_MONTH, i);
                    sb.append(dates.getString(i).substring(5).replace("-", "月")).append("日 ")
                      .append(wk[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1]).append(" ")
                      .append(wmo(codes.getInt(i))).append("，")
                      .append(Math.round(tmin.getDouble(i))).append("~").append(Math.round(tmax.getDouble(i))).append("℃");
                    if (!pop.isNull(i) && pop.getInt(i) > 0) sb.append("，降水").append(pop.getInt(i)).append("%");
                    if (i < to - 1) sb.append("\n");
                }
            }
            ans = sb.toString();
        } catch (Exception e) {
            ans = "本地天气查询失败（网络或接口问题），这条已转给 Muse 处理。";
            final String orig = "查询榆次天气";
            ui.post(new Runnable() { public void run() { sendTextInternal(orig); } });
        }
        final String a = ans;
        ui.post(new Runnable() { public void run() {
            addBubble("muse", System.currentTimeMillis(), null);
            bubbleText(lastBubble(), a, false);
            scrollBottom();
        } });
    }
    String wmo(int code) {
        if (code == 0) return "晴";
        if (code <= 2) return "多云";
        if (code == 3) return "阴";
        if (code == 45 || code == 48) return "雾";
        if (code >= 51 && code <= 57) return "毛毛雨";
        if (code >= 61 && code <= 67) return "雨";
        if (code >= 71 && code <= 77) return "雪";
        if (code >= 80 && code <= 82) return "阵雨";
        if (code == 85 || code == 86) return "阵雪";
        if (code >= 95) return "雷阵雨";
        return "多云";
    }
    void museBubble(String text) {
        addBubble("muse", System.currentTimeMillis(), null);
        bubbleText(lastBubble(), text, false);
        scrollBottom();
    }
    void jjBubble(String text) {
        stickBottom = true;
        addBubble("jj", System.currentTimeMillis(), "本地执行");
        bubbleText(lastBubble(), text, true);
        scrollBottom();
    }

    // ---- local WeChat contacts index ----
    java.util.List<String[]> loadContacts() {
        java.util.List<String[]> list = new java.util.ArrayList<String[]>();
        try {
            java.io.InputStream is;
            java.io.File f = new java.io.File(getFilesDir(), "contacts.txt");
            if (f.exists()) is = new java.io.FileInputStream(f);
            else is = getAssets().open("contacts.txt");
            String txt = new String(readBytes(is), "UTF-8");
            for (String ln : txt.split("\n")) {
                if (ln.trim().startsWith("#")) continue;
                String[] parts = ln.split("\t", -1);
                if (parts.length >= 2 && parts[0].trim().length() > 0) {
                    String[] c = new String[5];
                    for (int i = 0; i < 5; i++) c[i] = i < parts.length ? parts[i].trim() : "";
                    list.add(c);
                }
            }
        } catch (Exception e) { }
        return list;
    }
    // contact fields: [display, keywords, wechatId, phone, nickname]
    java.util.List<String[]> resolveWho(String who) {
        java.util.List<String[]> exact = new java.util.ArrayList<String[]>();
        java.util.List<String[]> fuzzy = new java.util.ArrayList<String[]>();
        String digits = who.replaceAll("[^0-9]", "");
        for (String[] c : loadContacts()) {
            boolean isExact = c[0].equals(who) || c[2].equalsIgnoreCase(who) || c[4].equals(who)
                    || (digits.length() >= 7 && c[3].replaceAll("[^0-9]", "").endsWith(digits));
            boolean hit = isExact;
            for (String k : c[1].split(",")) {
                k = k.trim();
                if (k.equals(who)) { isExact = true; hit = true; break; }
                if (k.length() > 0 && (k.contains(who) || who.contains(k))) hit = true;
            }
            if (!hit && (c[0].contains(who) || c[4].contains(who))) hit = true;
            if (isExact) exact.add(c);
            else if (hit) fuzzy.add(c);
        }
        return exact.isEmpty() ? fuzzy : exact;
    }
    String contactDesc(String[] c) {
        StringBuilder sb = new StringBuilder(c[0]);
        if (c[4].length() > 0 && !c[4].equals(c[0])) sb.append("（昵称").append(c[4]).append("）");
        if (c[2].length() > 0) sb.append(" 微信号:").append(c[2]);
        String ph = c[3].replaceAll("[^0-9]", "");
        if (ph.length() >= 4) sb.append(" 手机尾号:").append(ph.substring(ph.length() - 4));
        return sb.toString();
    }
    String searchTermOf(String[] c) {
        // Search by WeChat ID first: display names may contain symbols
        // that search cannot match accurately.
        if (c.length > 2 && c[2].trim().length() > 0) return c[2].trim();
        if (c.length > 3 && c[3].trim().length() > 0) return c[3].trim();
        return c[0].trim();
    }
    String normalizeWechatContent(String content) {
        if (content == null) return null;
        String c = content.trim();
        java.util.regex.Matcher em = java.util.regex.Pattern.compile("^(?:一个|个)?(.{1,6}?)表情包?$").matcher(c);
        if (em.matches() && !"随机".equals(em.group(1))) return "[" + em.group(1) + "]";
        if (c.matches("(一个|个)?随机表情包?")) {
            String[] emojis = {"😀", "😂", "🥰", "✨", "🦊", "🌈", "🍀", "🎉", "😎", "🤗", "[偷笑]", "[抱拳]", "[强]", "[玫瑰]"};
            return emojis[(int) (Math.random() * emojis.length)];
        }
        return c;
    }
    void askWechatConfirm(String whoRaw, String contentRaw) {
        if (contentRaw != null && contentRaw.trim().matches("(?:一个|个)?随机表情包?")) {
            askEmojiConfirm(whoRaw);
            return;
        }
        final String content = normalizeWechatContent(contentRaw);
        java.util.List<String[]> matches = resolveWho(whoRaw);
        pendingKind = "wechat"; pendingContent = content;
        if (matches.size() > 1) {
            pendingMatches = matches; pendingWho = null;
            StringBuilder sb = new StringBuilder("本地索引里「" + whoRaw + "」对上 " + matches.size() + " 个，发给哪个？回序号：\n");
            for (int i = 0; i < matches.size(); i++) sb.append(i + 1).append(". ").append(contactDesc(matches.get(i))).append("\n");
            museBubble(sb.toString().trim());
            return;
        }
        pendingMatches = null;
        if (matches.size() == 1) {
            String[] c = matches.get(0);
            pendingWho = c[0]; pendingSearch = searchTermOf(c); pendingConfirm = true;
            museBubble("本地索引对上：" + contactDesc(c) + "。准备用微信发送：\n" + content);
            showWechatConfirmDialog(contactDesc(c), content);
        } else {
            pendingWho = whoRaw; pendingSearch = whoRaw; pendingConfirm = true;
            museBubble("本地索引里没找到「" + whoRaw + "」，仍可按这个名字/微信号/手机号去微信搜索发送。内容：\n" + content);
            showWechatConfirmDialog(whoRaw + "（索引外）", content);
        }
    }
    void showWechatConfirmDialog(final String whoDesc, final String content) {
        ui.postDelayed(new Runnable() { public void run() { showWechatConfirmDialogNow(whoDesc, content); } }, 200);
    }
    void showWechatConfirmDialogNow(String whoDesc, String content) {
        new android.app.AlertDialog.Builder(this)
            .setTitle("确认发送微信？")
            .setMessage("发给：" + whoDesc + "\n内容：" + content)
            .setPositiveButton("确认发送", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) { executePendingWechat(); }
            })
            .setNegativeButton("取消", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    pendingConfirm = false; pendingKind = null; pendingWho = null; pendingContent = null; pendingSearch = null;
                    museBubble("好，已取消，不发了。");
                }
            })
            .show();
    }
    // Builtin 随机表情 skill entry: confirm dialog first, then the
    // emoji-panel flow on the main screen (WeChat send rule unchanged).
    void askEmojiConfirm(String whoRaw) {
        java.util.List<String[]> matches = resolveWho(whoRaw);
        pendingKind = "emoji";
        pendingContent = "随机表情（微信表情面板随机点一个发送）";
        if (matches.size() > 1) {
            pendingMatches = matches; pendingWho = null;
            StringBuilder sb = new StringBuilder("本地索引里「" + whoRaw + "」对上 " + matches.size() + " 个，发给哪个？回序号：\n");
            for (int i = 0; i < matches.size(); i++) sb.append(i + 1).append(". ").append(contactDesc(matches.get(i))).append("\n");
            museBubble(sb.toString().trim());
            return;
        }
        pendingMatches = null;
        if (matches.size() == 1) {
            String[] c = matches.get(0);
            pendingWho = c[0]; pendingSearch = searchTermOf(c); pendingConfirm = true;
            museBubble("本地索引对上：" + contactDesc(c) + "。准备用微信发送随机表情。");
            showWechatConfirmDialog(contactDesc(c), pendingContent);
        } else {
            pendingWho = whoRaw; pendingSearch = whoRaw; pendingConfirm = true;
            museBubble("本地索引里没找到「" + whoRaw + "」，仍可按这个名字/微信号/手机号去微信搜索发送随机表情。");
            showWechatConfirmDialog(whoRaw + "（索引外）", pendingContent);
        }
    }
    void askWechatAction(String whoRaw, String action, String amount) {
        java.util.List<String[]> matches = resolveWho(whoRaw);
        String whoDesc = whoRaw, search = whoRaw;
        if (matches.size() == 1) { whoDesc = contactDesc(matches.get(0)); search = searchTermOf(matches.get(0)); }
        else if (matches.size() > 1) {
            StringBuilder sb = new StringBuilder("本地索引里「" + whoRaw + "」对上 " + matches.size() + " 个，请说清全名再发指令。");
            museBubble(sb.toString());
            return;
        }
        final String fSearch = search;
        String title = "video".equals(action) ? "确认视频通话？" : "voice".equals(action) ? "确认语音通话？" : "确认发红包？";
        String msg = "对象：" + whoDesc + ("redpacket".equals(action) ? "\n金额：" + amount + " 元（支付密码你自己输）" : "");
        jjBubble(title.replace("确认", "").replace("？", "") + " " + whoRaw);
        new android.app.AlertDialog.Builder(this)
            .setTitle(title).setMessage(msg)
            .setPositiveButton("确认", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    java.util.List<String[]> steps = new java.util.ArrayList<String[]>();
                    steps.add(st("wechataction", fSearch + "\t" + action + "\t" + (amount == null ? "" : amount), "微信操作"));
                    new Thread(new Runnable() { public void run() { runLocalPlan(steps); } }).start();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }
    void executePendingWechat() {
        String who = pendingSearch != null ? pendingSearch : pendingWho;
        String display = pendingWho != null ? pendingWho : who;
        String content = pendingContent;
        String kind = pendingKind;
        pendingConfirm = false; pendingKind = null; pendingWho = null; pendingContent = null; pendingSearch = null;
        if (who == null || content == null) return;
        final java.util.List<String[]> steps = new java.util.ArrayList<String[]>();
        if ("emoji".equals(kind)) {
            steps.add(st("wechatemoji", who + "\t" + display, "随机表情"));
            new Thread(new Runnable() { public void run() {
                runLocalPlan(steps, SkillStore.BUILTIN_EMOJI_ID);
            } }).start();
            return;
        }
        steps.add(st("wechatsend", who + "\t" + content, "微信发送"));
        new Thread(new Runnable() { public void run() { runLocalPlan(steps); } }).start();
    }
    // Incomplete commands: ask locally instead of guessing or forwarding.
    // "媳妇随机表情" -> who=媳妇 content=随机表情 via contact index prefix;
    // no split found -> who only, ask content.
    boolean resolveExact(String cand) {
        for (String[] c : loadContacts()) {
            if (c[0].equals(cand) || c[4].equals(cand) || c[2].equalsIgnoreCase(cand)) return true;
            for (String k : c[1].split(",")) if (k.trim().equals(cand)) return true;
        }
        return false;
    }
    void askWhoContent(String rest) {
        String bestWho = null; int bestLen = 0;
        for (int len = 1; len <= Math.min(8, rest.length() - 1); len++) {
            String cand = rest.substring(0, len);
            if (resolveExact(cand) && len > bestLen) { bestWho = cand; bestLen = len; }
        }
        if (bestWho != null) { askWechatConfirm(bestWho, rest.substring(bestLen).trim()); return; }
        pendingKind = "wechat"; pendingWho = rest; pendingContent = null;
        museBubble("发给「" + rest + "」什么内容？直接回内容就行，我确认后再发送。");
    }
    boolean tryClarify(String text) {
        String t = text.trim();
        if (pendingMatches != null && ("wechat".equals(pendingKind) || "emoji".equals(pendingKind))) {
            jjBubble(t);
            String[] picked = null;
            try {
                int idx = Integer.parseInt(t) - 1;
                if (idx >= 0 && idx < pendingMatches.size()) picked = pendingMatches.get(idx);
            } catch (Exception e) {
                for (String[] c : pendingMatches) if (c[0].equals(t) || c[0].contains(t) || c[2].equalsIgnoreCase(t)) picked = c;
            }
            if (picked == null) { museBubble("没对上，回序号就行，比如回「1」。"); return true; }
            pendingMatches = null; pendingWho = picked[0]; pendingSearch = searchTermOf(picked); pendingConfirm = true;
            museBubble("准备用微信发给：" + contactDesc(picked) + "\n" + pendingContent);
            showWechatConfirmDialog(contactDesc(picked), pendingContent);
            return true;
        }
        if (pendingConfirm) {
            if (t.matches("是|确认|发送|好|对|可以|发吧")) {
                jjBubble(t);
                executePendingWechat();
                return true;
            }
            if (t.matches("否|取消|不发|算了")) {
                jjBubble(t); pendingConfirm = false; pendingKind = null; pendingWho = null; pendingContent = null;
                museBubble("好，已取消，不发了。");
                return true;
            }
            museBubble("刚才那条微信还没确认：回复「确认」我才发送，回复「取消」就不发。");
            return true;
        }
        if ("redpacket".equals(pendingKind)) {
            java.util.regex.Matcher mm2 = java.util.regex.Pattern.compile("^(\\d+(?:\\.\\d{1,2})?)\\s*元?$").matcher(t);
            if (mm2.matches()) {
                String who = pendingWho; pendingKind = null; pendingWho = null;
                askWechatAction(who, "redpacket", mm2.group(1));
                return true;
            }
            museBubble("回金额就行，比如「20」或「20元」。");
            return true;
        }
        if ("wechat".equals(pendingKind)) {
            if (t.matches("^(发微信给|微信给|给).+(发微信消息|发微信|发消息)$") || t.matches("微信发消息|发微信|发消息")) {
                pendingKind = null; pendingWho = null; pendingContent = null; pendingConfirm = false;
                return tryClarify(t);
            }
            jjBubble(t);
            String who = pendingWho, content = null;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(?:给|发给)(.+?)(?:发|说|，|,|：|:)(.+)$").matcher(t);
            if (m.matches()) { who = m.group(1).trim(); content = m.group(2).trim(); }
            else if (t.contains("：") || t.contains(":")) {
                String[] parts = t.split("：|:", 2); who = parts[0].trim(); content = parts[1].trim();
            } else if (who != null) content = t;
            if (who == null || who.length() == 0 || content == null || content.length() == 0) {
                museBubble("还差一点：发给谁、发什么内容？比如回我「给媳妇发：我到家了」。");
                return true;
            }
            askWechatConfirm(who, content);
            return true;
        }
        if (t.matches("截图加索引|加索引|添加联系人索引|截图添加联系人")) {
            jjBubble(t);
            museBubble("把微信联系人详细资料页截图发到这里（点左下角 + 选图片），并说明别名，比如「这是我媳妇」。我识别备注/昵称/微信号/手机号后，自动加入本地索引，不用手动填。");
            return true;
        }
        // 随机表情 builtin skill (emoji panel, confirm first)
        java.util.regex.Matcher em = java.util.regex.Pattern.compile("^(?:打开微信)?给(.+?)(?:送|发)(?:一个|个)?随机表情包?$").matcher(t);
        if (em.matches()) { jjBubble(t); askEmojiConfirm(em.group(1).trim()); return true; }
        em = java.util.regex.Pattern.compile("^(?:发|送)(?:一个|个)?随机表情包?给(.+)$").matcher(t);
        if (em.matches()) { jjBubble(t); askEmojiConfirm(em.group(1).trim()); return true; }
        // 微信视频/语音通话、红包 (local, system shell, no server)
        java.util.regex.Matcher am = java.util.regex.Pattern.compile("^(?:微信)?给(.+?)(?:打)?(视频电话|视频通话|语音电话|语音通话)$").matcher(t);
        if (am.matches()) { askWechatAction(am.group(1).trim(), am.group(2).startsWith("视频") ? "video" : "voice", ""); return true; }
        am = java.util.regex.Pattern.compile("^(视频通话|语音通话|视频电话|语音电话)(?:给)?(.+)$").matcher(t);
        if (am.matches()) { askWechatAction(am.group(2).trim(), am.group(1).startsWith("视频") ? "video" : "voice", ""); return true; }
        am = java.util.regex.Pattern.compile("^(?:微信)?给(.+?)发红包\\s*(\\d+(?:\\.\\d{1,2})?)?\\s*元?$").matcher(t);
        if (am.matches()) {
            if (am.group(2) == null) { jjBubble(t); pendingKind = "redpacket"; pendingWho = am.group(1).trim(); museBubble("发给「" + pendingWho + "」多少元红包？直接回金额。"); }
            else askWechatAction(am.group(1).trim(), "redpacket", am.group(2));
            return true;
        }
        am = java.util.regex.Pattern.compile("^发红包给(.+?)\\s*(\\d+(?:\\.\\d{1,2})?)?\\s*元?$").matcher(t);
        if (am.matches()) {
            if (am.group(2) == null) { jjBubble(t); pendingKind = "redpacket"; pendingWho = am.group(1).trim(); museBubble("发给「" + pendingWho + "」多少元红包？直接回金额。"); }
            else askWechatAction(am.group(1).trim(), "redpacket", am.group(2));
            return true;
        }
        // 我发消息Y / 给X发消息Y / 用微信给X发消息Y (local, not relay)
        java.util.regex.Matcher mm = java.util.regex.Pattern.compile("^我发(?:微信)?消息(.+)$").matcher(t);
        if (mm.matches()) { jjBubble(t); askWechatConfirm("我", mm.group(1).trim()); return true; }
        mm = java.util.regex.Pattern.compile("^(?:用微信)?给(.+?)发(?:微信)?消息(.+)$").matcher(t);
        if (mm.matches()) { jjBubble(t); askWechatConfirm(mm.group(1).trim(), mm.group(2).trim()); return true; }
        java.util.regex.Matcher sm = java.util.regex.Pattern.compile("^(?:微信)?给(.+?)发送(?:微信)?消息(.+)$").matcher(t);
        if (sm.matches()) { jjBubble(t); askWechatConfirm(sm.group(1).trim(), sm.group(2).trim()); return true; }
        sm = java.util.regex.Pattern.compile("^发送(?:微信)?(?:消息)?给我(.+)$").matcher(t);
        if (sm.matches()) { jjBubble(t); askWechatConfirm("我", sm.group(1).trim()); return true; }
        sm = java.util.regex.Pattern.compile("^(?:微信发送消息|发送微信消息|发送消息)(?:给我|给自己|给本人)?(.+)$").matcher(t);
        if (sm.matches()) { jjBubble(t); askWechatConfirm("我", sm.group(1).trim()); return true; }
        sm = java.util.regex.Pattern.compile("^微信发消息(.+)$").matcher(t);
        if (sm.matches()) { jjBubble(t); askWechatConfirm("我", sm.group(1).trim()); return true; }
        java.util.regex.Matcher sw = java.util.regex.Pattern.compile("^发送微信给我(.+)$").matcher(t);
        if (sw.matches()) { jjBubble(t); askWechatConfirm("我", sw.group(1).trim()); return true; }
        // 用微信给X发Y / 用微信发Y给X / 给X发微信Y / 给X发Y (local, not relay)
        java.util.regex.Matcher um = java.util.regex.Pattern.compile("^用微信给(.+?)发(.+)$").matcher(t);
        if (um.matches()) { jjBubble(t); askWechatConfirm(um.group(1).trim(), um.group(2).trim()); return true; }
        um = java.util.regex.Pattern.compile("^用微信发(.+?)给(.+)$").matcher(t);
        if (um.matches()) { jjBubble(t); askWechatConfirm(um.group(2).trim(), um.group(1).trim()); return true; }
        um = java.util.regex.Pattern.compile("^给(.+?)发微信(.+)$").matcher(t);
        if (um.matches()) { jjBubble(t); askWechatConfirm(um.group(1).trim(), um.group(2).trim()); return true; }
        um = java.util.regex.Pattern.compile("^给(我|媳妇|自己|本人)发(.+)$").matcher(t);
        if (um.matches()) { jjBubble(t); askWechatConfirm(um.group(1).trim(), um.group(2).trim()); return true; }
        java.util.regex.Matcher gm = java.util.regex.Pattern.compile("^(?:微信给|给)(.+?)微信发(.+)$").matcher(t);
        if (gm.matches()) { jjBubble(t); askWechatConfirm(gm.group(1).trim(), gm.group(2).trim()); return true; }
        java.util.regex.Matcher hm = java.util.regex.Pattern.compile("^微信给(.+?)发(?!送)(.+)$").matcher(t);
        if (hm.matches()) { jjBubble(t); askWhoContent(hm.group(1).trim() + hm.group(2).trim()); return true; }
        java.util.regex.Matcher fm = java.util.regex.Pattern.compile("^发(?:微信)?消息给(.+?)[，,：:](.+)$").matcher(t);
        if (fm.matches()) { jjBubble(t); askWechatConfirm(fm.group(1).trim(), fm.group(2).trim()); return true; }
        java.util.regex.Matcher nm = java.util.regex.Pattern.compile("^发微信发消息给(.+)$").matcher(t);
        if (nm.matches()) { jjBubble(t); askWhoContent(nm.group(1).trim()); return true; }
        java.util.regex.Matcher wm = java.util.regex.Pattern.compile("^(?:微信)?给(.+?)发(?:微信)?(?:消息)?(?:说|，|,|：|:)(.+)$").matcher(t);
        if (!wm.matches()) wm = java.util.regex.Pattern.compile("^微信发消息给(.+?)(?:，|,|：|:)(.+)$").matcher(t);
        if (wm.matches()) {
            jjBubble(t);
            askWechatConfirm(wm.group(1).trim(), wm.group(2).trim());
            return true;
        }
        java.util.regex.Matcher cm = java.util.regex.Pattern.compile("^(?:发微信给|给)(.+?)(?:发微信消息|发微信|发消息)?(?:说|，|,|：|:)(.+)$").matcher(t);
        if (cm.matches() && (t.contains("微信") || t.contains("发消息"))) {
            jjBubble(t); askWechatConfirm(cm.group(1).trim(), cm.group(2).trim()); return true;
        }
        java.util.regex.Matcher im = java.util.regex.Pattern.compile("^(?:发微信给|微信给|给)(.+?)(?:发微信消息|发微信|发消息)$").matcher(t);
        if (im.matches()) {
            jjBubble(t);
            pendingKind = "wechat"; pendingWho = im.group(1).trim(); pendingContent = null;
            museBubble("发给「" + pendingWho + "」什么内容？直接回内容就行，我确认后再发送。");
            return true;
        }
        java.util.regex.Matcher om = java.util.regex.Pattern.compile("^(?:发微信给|发消息给|发微信)(.+)$").matcher(t);
        if (om.matches() && !om.group(1).trim().matches("消息|发消息")) {
            jjBubble(t);
            askWhoContent(om.group(1).trim());
            return true;
        }
        if (t.matches("微信发消息|发微信|微信发消息给我|发消息|微信")) {
            jjBubble(t);
            pendingKind = "wechat"; pendingWho = null; pendingContent = null;
            museBubble("发给谁、发什么内容？比如回我「给媳妇发：我到家了」，我确认后再发送。");
            return true;
        }
        if (t.matches("打开|启动|运行")) { jjBubble(t); museBubble("打开什么应用？比如「打开微信」。"); return true; }
        if (t.matches("(?:打开|启动|运行)(?:什么|哪个).*")) { jjBubble(t); museBubble("打开什么应用？比如「打开微信」。"); return true; }
        if (t.matches("打电话|拨打电话")) { jjBubble(t); museBubble("打给谁？把号码发我，比如「拨打 13800000000」。"); return true; }
        return false;
    }
    // ---- MVP1 local brain: skill library + teach/learn loop ----
    // Routing (JJ 2026-12-13): tryClarify (WeChat/call/red-packet main
    // screen) -> skill library -> local commands -> virtual screen
    // (natural phrasing, no prefix) -> cloud Muse. Questions/chat are
    // never intercepted.
    boolean isQuestion(String t) {
        return t.contains("什么") || t.contains("怎么") || t.contains("为什么")
                || t.contains("谁") || t.contains("哪里") || t.contains("哪个")
                || t.endsWith("吗") || t.endsWith("？") || t.endsWith("?")
                || t.endsWith("呢");
    }
    // App name from a natural launch phrase, or null. Prefixes are
    // optional: 打开X / 帮我打开X / 把X打开 / 副屏打开X all launch on
    // the virtual screen by default.
    String launchAppOf(String t) {
        String s = t.trim().replaceFirst("^(?:用副屏|副屏|后台|帮我|请|麻烦)", "");
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(?:打开|启动|运行|开启)(.+)$").matcher(s);
        String app = null;
        if (m.matches()) app = m.group(1).trim();
        if (app == null) {
            m = java.util.regex.Pattern.compile("^把(.+?)打开$").matcher(s);
            if (m.matches()) app = m.group(1).trim();
        }
        if (app == null || app.length() == 0 || app.length() > 16) return null;
        if (app.contains("的") || app.contains("了") || app.contains("吧")
                || app.contains("啊") || app.contains("并") || app.contains("然后")
                || app.contains("，") || app.contains(",") || isQuestion(app)) return null;
        return app;
    }
    boolean trySkill(String text) {
        String t = text.trim().replaceAll("[。！!]+$", "");
        if (t.length() == 0 || t.length() > 200) return false;
        if (t.matches("我的技能|技能列表|查看技能|有哪些技能")) {
            jjBubble(t); listSkills(); return true;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(删除|停用|启用)技能(.+)$").matcher(t);
        if (m.matches()) { jjBubble(t); askSkillManage(m.group(1), m.group(2).trim()); return true; }
        String[] taught = parseTeach(t);
        if (taught != null) { jjBubble(t); askTeachConfirm(taught[0], taught[1], taught[2]); return true; }
        if (isQuestion(t)) return false;
        JSONArray arr = SkillStore.load(this);
        JSONObject best = null; String bestSlot = ""; int bestLen = -1;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject sk = arr.optJSONObject(i);
            if (sk == null) continue;
            JSONArray trs = sk.optJSONArray("triggers");
            if (trs == null) continue;
            for (int j = 0; j < trs.length(); j++) {
                String tr = trs.optString(j);
                if (tr.length() < 2 || tr.length() <= bestLen) continue;
                String slot = null;
                if (t.equals(tr) || t.matches("(?:帮我|请|麻烦)?" + java.util.regex.Pattern.quote(tr) + "(?:一下|吧|啊)?"))
                    slot = "";
                else if (t.startsWith(tr)) {
                    String rest = t.substring(tr.length()).trim()
                            .replaceFirst("^(?:一下|吧|啊|，|,|：|:)", "").trim();
                    if (rest.length() > 0 && rest.length() <= 30) slot = rest;
                }
                if (slot != null) { best = sk; bestSlot = slot; bestLen = tr.length(); }
            }
        }
        if (best == null) return false;
        jjBubble(t);
        if ("retired".equals(best.optString("status"))) {
            museBubble("技能「" + best.optString("name") + "」已停用（失败太多或手动停用）。说「启用技能"
                    + best.optString("name") + "」可恢复，或重新教我。");
            return true;
        }
        executeSkill(best, bestSlot);
        return true;
    }
    void listSkills() {
        JSONArray arr = SkillStore.load(this);
        StringBuilder sb = new StringBuilder("我的技能（" + arr.length() + " 个）：\n");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject sk = arr.optJSONObject(i);
            if (sk == null) continue;
            sb.append(i + 1).append(". ").append(sk.optString("name"))
              .append(" [").append(SkillStore.statusLabel(sk.optString("status"))).append("]")
              .append(" 成功").append(sk.optInt("success"))
              .append(" 失败").append(sk.optInt("fail"));
            String desc = sk.optString("desc");
            if (desc.length() > 0) sb.append("\n   ").append(desc);
            if (i < arr.length() - 1) sb.append("\n");
        }
        sb.append("\n教新技能：记住：触发词就是第一步，然后第二步。删除：删除技能+名字。");
        museBubble(sb.toString());
    }
    void askSkillManage(final String op, final String name) {
        JSONArray arr = SkillStore.load(this);
        final JSONObject sk = SkillStore.findByNameOrTrigger(arr, name);
        if (sk == null) { museBubble("没找到技能「" + name + "」。说「我的技能」看列表。"); return; }
        final String skillName = sk.optString("name");
        String msg = "删除".equals(op) && sk.optBoolean("builtin")
                ? "「" + skillName + "」是预置技能，删除会改为停用。确认？"
                : "确认" + op + "技能「" + skillName + "」？";
        new android.app.AlertDialog.Builder(this)
            .setTitle(op + "技能").setMessage(msg)
            .setPositiveButton("确认", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    JSONArray a = SkillStore.load(ChatActivity.this);
                    JSONObject s2 = SkillStore.findById(a, sk.optString("id"));
                    if (s2 == null) return;
                    try {
                        if ("删除".equals(op) && !s2.optBoolean("builtin")) {
                            JSONArray kept = new JSONArray();
                            for (int i = 0; i < a.length(); i++) {
                                JSONObject o = a.optJSONObject(i);
                                if (o != null && !sk.optString("id").equals(o.optString("id"))) kept.put(o);
                            }
                            SkillStore.save(ChatActivity.this, kept);
                        } else {
                            s2.put("status", "启用".equals(op) ? "trial" : "retired");
                            if ("启用".equals(op)) s2.put("recent", "");
                            SkillStore.save(ChatActivity.this, a);
                        }
                    } catch (Exception e) { }
                    museBubble("好，技能「" + skillName + "」已" + op + "。");
                }
            })
            .setNegativeButton("取消", null).show();
    }
    // Teaching capture: 记住：X就是Y / 教你：X，Y / 以后我说X，你就Y /
    // correction 不对，X应该是Y. Returns {trigger, body, kind} or null.
    String[] parseTeach(String t) {
        String[][] pats = {
            {"^(?:记住|记一下|学习)[：:]?\\s*(.+?)就是(.+)$", "示教"},
            {"^以后我说(.+?)[，,]你就(.+)$", "示教"},
            {"^以后(.+?)就是(.+)$", "示教"},
            {"^(?:不对|错了|纠正)[，,：:]?\\s*(.+?)(?:应该是|是)(.+)$", "纠正"},
            {"^教你[：:]?\\s*(.+?)[：:，,](.+)$", "示教"},
            {"^记住[：:]?\\s*(.+?)是(.+)$", "示教"},
        };
        for (String[] p : pats) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(p[0]).matcher(t);
            if (m.matches()) {
                String trigger = m.group(1).trim();
                String body = m.group(2).trim();
                if (trigger.length() >= 1 && trigger.length() <= 20 && body.length() >= 2)
                    return new String[]{trigger, body, p[1]};
            }
        }
        return null;
    }
    java.util.List<String> splitTeachSteps(String body) {
        java.util.List<String> steps = new java.util.ArrayList<String>();
        for (String seg : body.split("然后|接着|之后|；|;|，|,")) {
            String g = seg.trim().replaceFirst("^(?:先|再)", "").trim();
            if (g.length() > 0) steps.add(g);
        }
        return steps;
    }
    // WeChat step inside a taught skill: {kind, who, extra} or null.
    // kind: emoji/send/video/voice/redpacket. Always confirm-gated.
    String[] wechatStepKind(String step) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(?:打开微信)?给(.+?)(?:送|发)(?:一个|个)?随机表情包?$").matcher(step);
        if (m.matches()) return new String[]{"emoji", m.group(1).trim(), ""};
        m = java.util.regex.Pattern.compile("^(?:微信)?给(.+?)(?:打)?(视频电话|视频通话|语音电话|语音通话)$").matcher(step);
        if (m.matches()) return new String[]{m.group(2).startsWith("视频") ? "video" : "voice", m.group(1).trim(), ""};
        m = java.util.regex.Pattern.compile("^(?:微信)?给(.+?)发红包\\s*(\\d+(?:\\.\\d{1,2})?)\\s*元$").matcher(step);
        if (m.matches()) return new String[]{"redpacket", m.group(1).trim(), m.group(2)};
        m = java.util.regex.Pattern.compile("^(?:用微信)?给(.+?)发(?:微信)?(?:消息)?[：:]?(.+)$").matcher(step);
        if (m.matches() && !m.group(2).trim().matches("红包.*"))
            return new String[]{"send", m.group(1).trim(), m.group(2).trim()};
        return null;
    }
    boolean dispatchableStep(String step) {
        return semanticStep(step) != null || wechatStepKind(step) != null || launchAppOf(step) != null
                || step.matches("^(?:副屏|后台)执行.+") || step.startsWith("副屏段:")
                || parseLocalPlan(step) != null;
    }
    void askTeachConfirm(final String trigger, final String body, final String kind) {
        final boolean aliasEmoji = (body.contains("随机表情") || trigger.contains("随机表情"))
                && (body.contains("表情面板") || body.contains("随机点") || body.contains("微信表情"));
        final java.util.List<String> steps = splitTeachSteps(body);
        boolean executable = !steps.isEmpty();
        if (executable) for (String stp : steps)
            if (!dispatchableStep(stp.replace("{参数}", "测试").replace("{slot}", "测试"))) executable = false;
        final boolean fExec = executable;
        StringBuilder msg = new StringBuilder();
        msg.append("触发词：「").append(trigger).append("」\n");
        if (aliasEmoji) msg.append("做法：同预置技能「随机表情」（微信表情面板随机点一个发送），「")
                .append(trigger).append("」存为它的别名。");
        else if (fExec) {
            msg.append("步骤（试用期，成功 2 次转正）：");
            for (int i = 0; i < steps.size(); i++)
                msg.append("\n").append(i + 1).append(". ").append(steps.get(i));
        } else msg.append("我还拆不出可执行步骤，先存为草稿笔记：").append(body)
                .append("\n想让我自动执行，教法比如：记住：").append(trigger).append("就是打开抖音，然后点签到");
        new android.app.AlertDialog.Builder(this)
            .setTitle(kind + "学习：记住这个技能？").setMessage(msg.toString())
            .setPositiveButton("确认保存", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    saveTaughtSkill(trigger, body, steps, fExec, aliasEmoji);
                }
            })
            .setNegativeButton("取消", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    museBubble("好，没保存。");
                }
            }).show();
    }
    void saveTaughtSkill(String trigger, String body, java.util.List<String> steps,
                         boolean executable, boolean aliasEmoji) {
        JSONArray arr = SkillStore.load(this);
        try {
            if (aliasEmoji) {
                JSONObject b = SkillStore.findById(arr, SkillStore.BUILTIN_EMOJI_ID);
                JSONArray trs = b.optJSONArray("triggers");
                boolean has = false;
                for (int i = 0; i < trs.length(); i++) if (trigger.equals(trs.optString(i))) has = true;
                if (!has) trs.put(trigger);
                b.put("triggers", trs);
                if ("retired".equals(b.optString("status"))) { b.put("status", "active"); b.put("recent", ""); }
                SkillStore.save(this, arr);
                museBubble("记住了：「" + trigger + "」就是随机表情。下次说「给媳妇发" + trigger + "」或「" + trigger + "给媳妇」我直接执行。");
                return;
            }
            JSONObject sk = SkillStore.findByNameOrTrigger(arr, trigger);
            if (sk == null) {
                sk = new JSONObject();
                sk.put("id", "skill-" + Long.toString(System.currentTimeMillis(), 36));
                sk.put("name", trigger);
                JSONArray trs = new JSONArray(); trs.put(trigger);
                sk.put("triggers", trs);
                sk.put("builtin", false);
                sk.put("success", 0); sk.put("fail", 0);
                arr.put(sk);
            }
            JSONArray sa = new JSONArray();
            if (executable) for (String stp : steps) sa.put(stp);
            sk.put("steps", sa);
            sk.put("desc", body);
            sk.put("slots", body.contains("{参数}") || body.contains("{slot}") ? "参数" : "");
            sk.put("status", executable ? "trial" : "draft");
            sk.put("recent", "");
            SkillStore.save(this, arr);
            museBubble(executable
                    ? "记住了（试用期）：说「" + trigger + "」我按步骤执行，成功 2 次转正；近 3 次失败 2 次自动停用。"
                    : "记住了（草稿笔记）：说「" + trigger + "」我会复述做法；教我步骤后可自动执行。");
        } catch (Exception e) {
            museBubble("保存技能失败：" + e.getMessage());
        }
    }
    void executeSkill(final JSONObject skill, final String slot) {
        final String id = skill.optString("id");
        final String name = skill.optString("name");
        if (SkillStore.BUILTIN_EMOJI_ID.equals(id)) {
            String who = slot == null ? "" : slot.replaceFirst("^(?:给|送给|发给)", "").trim();
            if (who.length() == 0) {
                museBubble("发给谁？比如「给媳妇发随机表情」。");
                return;
            }
            askEmojiConfirm(who);
            return;
        }
        JSONArray sa = skill.optJSONArray("steps");
        if ("draft".equals(skill.optString("status")) || sa == null || sa.length() == 0) {
            museBubble("我记的「" + name + "」：" + skill.optString("desc")
                    + "\n（草稿，还不会自动执行。教我步骤：记住：" + name + "就是第一步，然后第二步）");
            return;
        }
        final java.util.List<String> steps = new java.util.ArrayList<String>();
        for (int i = 0; i < sa.length(); i++) steps.add(sa.optString(i));
        appendOpLog("技能执行：" + name + " slot=" + slot);
        new Thread(new Runnable() { public void run() {
            String fail = null;
            boolean dispatchedConfirm = false;
            for (String raw : steps) {
                String step = raw.replace("{参数}", slot == null ? "" : slot)
                                 .replace("{slot}", slot == null ? "" : slot).trim();
                if (VScreenClient.isPayment(step) && !step.contains("红包")) {
                    fail = "支付/转账步骤不自动执行，请在主屏手动确认";
                    break;
                }
                final String[] wk = wechatStepKind(step);
                if (wk != null) {
                    ui.post(new Runnable() { public void run() {
                        if ("emoji".equals(wk[0])) askEmojiConfirm(wk[1]);
                        else if ("send".equals(wk[0])) askWechatConfirm(wk[1], wk[2]);
                        else askWechatAction(wk[1], wk[0], wk[2]);
                    } });
                    dispatchedConfirm = true;
                    break;
                }
                if (step.startsWith("副屏段:")) {
                    // M3: replay a teach segment; slot words fill {1}… in order.
                    String seg = step.substring(4).trim();
                    String use = "use " + seg;
                    if (slot != null && slot.trim().length() > 0)
                        use += " " + slot.trim();
                    VScreenClient.Result r = VScreenClient.run(ChatActivity.this,
                            "act " + VScreenClient.quote(use));
                    if (!r.ok) { fail = r.summary(); break; }
                    continue;
                }
                if (semanticStep(step) != null) {
                    String f = runSemanticStep(step);
                    if (f != null) { fail = f; break; }
                    continue;
                }
                java.util.regex.Matcher am = java.util.regex.Pattern
                        .compile("^(?:副屏|后台)执行(.+)$").matcher(step);
                String app = launchAppOf(step);
                if (am.matches()) {
                    VScreenClient.Result r = VScreenClient.run(ChatActivity.this, "act " + am.group(1).trim());
                    if (!r.ok) { fail = r.summary(); break; }
                } else if (app != null && parseLocalPlan(step) != null
                        && parseLocalPlan(step).size() == 1) {
                    VScreenClient.Result r = VScreenClient.run(ChatActivity.this, "launch " + app);
                    if (!r.ok) {
                        if ("NOT_CONFIGURED".equals(r.code) || "OFFLINE".equals(r.code)) {
                            String f = runLocalPlanSync(plan1("openname", app, "打开" + app));
                            if (f != null) { fail = f; break; }
                        } else { fail = r.summary(); break; }
                    }
                } else {
                    java.util.List<String[]> plan = parseLocalPlan(step);
                    if (plan == null) { fail = "步骤认不出：" + step; break; }
                    // Semantic anchor first: a lone 点X step goes to the
                    // virtual screen act tap (OCR/icon), local dump tap
                    // is only the fallback.
                    if (plan.size() == 1 && ("clicktext".equals(plan.get(0)[0])
                            || "clickdesc".equals(plan.get(0)[0]))) {
                        String f = runSemanticStep("点文字:" + plan.get(0)[1]);
                        if (f != null) { fail = f; break; }
                    } else {
                        String f = runLocalPlanSync(plan);
                        if (f != null) { fail = f; break; }
                    }
                }
            }
            if (dispatchedConfirm) {
                ui.post(new Runnable() { public void run() {
                    museBubble("技能「" + name + "」已弹出确认，确认后执行（本次不计成功/失败）。");
                } });
                return;
            }
            final String fFail = fail;
            final boolean retired = SkillStore.record(ChatActivity.this, id, fFail == null);
            appendOpLog("技能结果：" + name + " " + (fFail == null ? "成功" : "失败 " + fFail));
            ui.post(new Runnable() { public void run() {
                museBubble(fFail == null ? "技能「" + name + "」执行完成。"
                        : "技能「" + name + "」停在：" + fFail);
                if (retired) museBubble("技能「" + name + "」近 3 次失败 2 次，已自动停用。说「启用技能" + name + "」可恢复。");
            } });
        } }).start();
    }
    // ---- M3: engine abilities productized in the 指令 tab ----
    // teach/note merged with the skill library; keep/schedule/collect/
    // ask/handoff/events/tasks/sound/diag/permissions/elevate/check/
    // status/fix run through the same in-process core (no token).
    // Explicit keyword phrases only; questions/chat/payment/call are
    // never intercepted here.
    void runEngine(final String cmd, final String label) {
        appendOpLog("M3引擎指令：" + label + " -> " + cmd);
        new Thread(new Runnable() { public void run() {
            final VScreenClient.Result r = VScreenClient.run(ChatActivity.this, cmd);
            appendOpLog("M3引擎结果：" + label + " " + r.summary().replace("\n", " "));
            ui.post(new Runnable() { public void run() {
                String s = r.summary();
                if (s.length() > 1200) s = s.substring(0, 1200) + "…";
                museBubble("[" + label + "] " + s);
            } });
        } }).start();
    }
    void confirmEngine(final String title, String msg, final String cmd, final String label) {
        new android.app.AlertDialog.Builder(this)
            .setTitle(title).setMessage(msg)
            .setPositiveButton("确认", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) { runEngine(cmd, label); }
            })
            .setNegativeButton("取消", null).show();
    }
    void runTeach(final String what) {
        appendOpLog("M3示教：" + what);
        museBubble("示教请求已发到副屏：请在副屏亲手做一遍「" + what + "」，做完审阅保存。");
        new Thread(new Runnable() { public void run() {
            final VScreenClient.Result r = VScreenClient.run(ChatActivity.this,
                    "teach " + VScreenClient.quote(what) + " --wait 5m");
            appendOpLog("M3示教结果：" + r.summary().replace("\n", " "));
            String seg = r.data == null ? "" : r.data.optString("name", "");
            if (r.ok && seg.length() > 0) {
                String trigger = what.length() > 20 ? what.substring(0, 20) : what;
                SkillStore.upsertSegmentSkill(ChatActivity.this, trigger, seg,
                        r.data.optString("app", ""), r.data.optString("steps", ""));
                ui.post(new Runnable() { public void run() {
                    museBubble("示教完成，已存成段并并入技能库：说「" + trigger
                            + "」即可重放（试用期，成功 2 次转正）。");
                } });
            } else {
                ui.post(new Runnable() { public void run() {
                    museBubble("[示教] " + r.summary()
                            + ("ASK_PENDING".equals(r.code) ? "\n做完后说「取示教结果」。" : ""));
                } });
            }
        } }).start();
    }
    String pendingTeachWhat = "";
    boolean tryEngineCommand(String text) {
        String t = text.trim().replaceAll("[。！!]+$", "");
        if (t.length() == 0 || t.length() > 200) return false;
        if (VScreenClient.isCall(t) || VScreenClient.isPayment(t)) return false;
        java.util.regex.Matcher m;
        // teach 演示示教 -> segment + skill library
        m = java.util.regex.Pattern.compile("^(?:演示教我|我演示一遍|演示示教|示教|教我演示)[：:]?\\s*(.+)$").matcher(t);
        if (m.matches()) {
            jjBubble(t); pendingTeachWhat = m.group(1).trim(); runTeach(pendingTeachWhat); return true;
        }
        if (t.matches("取示教结果|示教好了|演示好了")) {
            jjBubble(t);
            if (pendingTeachWhat.length() == 0) { museBubble("没有待取的示教。先说「演示教我+要做的事」。"); return true; }
            runTeach(pendingTeachWhat); return true;
        }
        // note 应用笔记
        if (t.matches("查看笔记|应用笔记|副屏笔记")) { jjBubble(t); runEngine("note", "笔记"); return true; }
        m = java.util.regex.Pattern.compile("^(?:记笔记|给当前应用记笔记|笔记)[：:]\\s*(.+)$").matcher(t);
        if (m.matches()) { jjBubble(t); runEngine("note " + VScreenClient.quote(m.group(1).trim()), "记笔记"); return true; }
        m = java.util.regex.Pattern.compile("^删除笔记\\s*(\\d+)$").matcher(t);
        if (m.matches()) { jjBubble(t); confirmEngine("删除笔记", "删除当前应用第 " + m.group(1) + " 条笔记？",
                "note delete " + m.group(1), "删笔记"); return true; }
        // keep 盯守
        if (t.matches("查看盯守|盯守列表")) { jjBubble(t); runEngine("keep", "盯守"); return true; }
        m = java.util.regex.Pattern.compile("^停止盯守\\s*(.+)$").matcher(t);
        if (m.matches()) { jjBubble(t); runEngine("keep off " + m.group(1).trim(), "停盯守"); return true; }
        m = java.util.regex.Pattern.compile("^盯着(.+?)(?:出现|到货|降价|有货)?(?:就)?通知我$").matcher(t);
        if (m.matches()) {
            jjBubble(t);
            runEngine("act --stop " + VScreenClient.quote("text:" + m.group(1).trim())
                    + " --keep notify --for 2h", "盯守");
            museBubble("已开始盯守「" + m.group(1).trim() + "」，出现就通知你（最长 2 小时）。说「查看盯守」看状态。");
            return true;
        }
        // schedule 预约
        if (t.matches("查看预约|预约列表")) { jjBubble(t); runEngine("schedule", "预约"); return true; }
        m = java.util.regex.Pattern.compile("^取消预约\\s*(.+)$").matcher(t);
        if (m.matches()) { jjBubble(t); runEngine("schedule off " + m.group(1).trim(), "取消预约"); return true; }
        if (t.startsWith("预约")) {
            String time = null;
            m = java.util.regex.Pattern.compile("(\\d{1,2})[:：](\\d{2})").matcher(t);
            if (m.find()) time = m.group(1) + ":" + m.group(2);
            if (time == null) {
                m = java.util.regex.Pattern.compile("(\\d{1,2})点(\\d{1,2})?分?").matcher(t);
                if (m.find()) time = m.group(1) + ":" + (m.group(2) == null ? "00"
                        : (m.group(2).length() == 1 ? "0" + m.group(2) : m.group(2)));
            }
            if (time != null) {
                jjBubble(t);
                String when = (t.contains("工作日") ? "weekdays " : "") + time;
                runEngine("schedule " + VScreenClient.quote(when) + " --name 定时任务", "预约");
                return true;
            }
            jjBubble(t); museBubble("预约几点？比如「预约每天7点」或「预约工作日8:30」。"); return true;
        }
        // collect 采集列表
        m = java.util.regex.Pattern.compile("^(?:收集|采集)(?:这一页|当前页|列表)?\\s*(\\d+)?\\s*页?$").matcher(t);
        if (m.matches() && (t.contains("收集") || t.contains("采集"))) {
            jjBubble(t);
            runEngine("collect" + (m.group(1) != null ? " --pages " + m.group(1) : ""), "采集");
            return true;
        }
        // ask 问用户
        m = java.util.regex.Pattern.compile("^让我选[：:]\\s*(.+)$").matcher(t);
        if (m.matches()) {
            String opts = m.group(1).trim().replaceAll("[、,，或]+", "|");
            jjBubble(t);
            runEngine("ask " + VScreenClient.quote("选一个") + " --choose " + opts + " --wait 5m", "提问");
            return true;
        }
        if (t.matches("让我点一下|问我点哪个|我来点一下")) {
            jjBubble(t);
            runEngine("ask " + VScreenClient.quote("点一下你说的是哪个") + " --point --wait 5m", "提问");
            return true;
        }
        // handoff 主副屏移交
        m = java.util.regex.Pattern.compile("^把(.+?)移到副屏$").matcher(t);
        if (m.matches()) { jjBubble(t); confirmEngine("移到副屏", "把「" + m.group(1).trim() + "」从主屏移到副屏？",
                "handoff in", "移交"); return true; }
        if (t.matches("交到主屏|交还主屏|把副屏交到主屏")) { jjBubble(t); runEngine("handoff out", "移交"); return true; }
        m = java.util.regex.Pattern.compile("^停放(.+)$").matcher(t);
        if (m.matches()) { jjBubble(t); runEngine("handoff park " + m.group(1).trim(), "停放"); return true; }
        m = java.util.regex.Pattern.compile("^(?:恢复停放|取消停放)(.+)$").matcher(t);
        if (m.matches()) { jjBubble(t); runEngine("handoff unpark " + m.group(1).trim(), "恢复"); return true; }
        // events / tasks / status / diag / permissions
        if (t.matches("查看事件|事件队列")) { jjBubble(t); runEngine("events", "事件"); return true; }
        if (t.matches("副屏任务|查看副屏应用|副屏应用列表")) { jjBubble(t); runEngine("tasks", "副屏任务"); return true; }
        if (t.matches("任务记录|近期任务")) { jjBubble(t); runEngine("task runs", "任务记录"); return true; }
        if (t.matches("副屏状态|引擎状态")) { jjBubble(t); runEngine("status", "状态"); return true; }
        if (t.matches("(?i)查看 ?MCP ?状态|远程接入状态|公网 ?MCP ?状态")) { jjBubble(t); runEngine("status", "远程接入"); return true; }
        if (t.matches("(?i)关闭公网( ?MCP)?|关掉公网")) {
            jjBubble(t); museBubble("公网 MCP 开关在设置→远程接入（MCP），已为你打开设置，点「MCP 状态与公网开关」确认关闭。开启须在接入页过指纹/PIN 强确认。");
            startActivity(new Intent(ChatActivity.this, ChatSettingsActivity.class)); return true;
        }
        if (t.matches("导出诊断|诊断报告")) { jjBubble(t); runEngine("diag", "诊断"); return true; }
        if (t.matches("查看权限表|智能体权限|我的权限表")) { jjBubble(t); runEngine("permissions", "权限表"); return true; }
        if (t.matches("查看已安装应用|应用列表")) { jjBubble(t); runEngine("apps", "应用"); return true; }
        if (t.matches("一键修复|修复副屏问题")) {
            jjBubble(t); confirmEngine("一键修复", "修复状态里列出的问题并恢复被静音应用？", "fix", "修复"); return true;
        }
        // sound 静音
        if (t.matches("查看静音|静音列表")) { jjBubble(t); runEngine("sound list", "静音"); return true; }
        if (t.matches("副屏静音开|打开副屏静音")) { jjBubble(t); runEngine("sound screen on", "静音"); return true; }
        if (t.matches("副屏静音关|关闭副屏静音")) { jjBubble(t); runEngine("sound screen off", "静音"); return true; }
        m = java.util.regex.Pattern.compile("^取消静音(.+)$").matcher(t);
        if (m.matches()) { jjBubble(t); runEngine("sound unmute " + m.group(1).trim(), "取消静音"); return true; }
        m = java.util.regex.Pattern.compile("^静音(.+)$").matcher(t);
        if (m.matches()) { jjBubble(t); runEngine("sound mute " + m.group(1).trim(), "静音"); return true; }
        // elevate 申请提权（手机强确认由基座弹出）
        m = java.util.regex.Pattern.compile("^申请提权\\s*(caution|destroy|system|operate|rate|careful|free|free_system)?\\s*(.*)$").matcher(t);
        if (m.matches()) {
            jjBubble(t);
            String cls = m.group(1) == null ? "caution" : m.group(1);
            String why = m.group(2).trim().length() > 0 ? m.group(2).trim() : "指令Tab申请";
            confirmEngine("申请提权", "向手机申请 " + cls + " 许可？确认后手机会弹指纹确认。",
                    "elevate " + cls + " --why " + VScreenClient.quote(why), "提权");
            return true;
        }
        // check 核对
        m = java.util.regex.Pattern.compile("^核对一下?\\s*(.+)$").matcher(t);
        if (m.matches()) {
            jjBubble(t);
            runEngine("act " + VScreenClient.quote("check " + VScreenClient.quote(m.group(1).trim())), "核对");
            return true;
        }
        if (t.matches("结束副屏回合")) { jjBubble(t); runEngine("done", "结束回合"); return true; }
        if (t.matches("释放副屏")) { jjBubble(t); confirmEngine("释放副屏", "立即释放副屏并关闭上面应用？", "release", "释放"); return true; }
        return false;
    }
    // Natural virtual-screen execution, no prefix required: 打开X /
    // 启动X / 运行X run in the background virtual screen by default.
    // Explicit 副屏执行…/用副屏… still work. Calls stay main-screen,
    // payment/transfer/red-packet never go to the virtual screen.
    boolean tryVScreenLocal(String text) {
        String t = text.trim().replaceAll("[。！!]+$", "");
        if (t.length() == 0 || t.length() > 200) return false;
        if (isQuestion(t)) return false;
        String cmd = null, app = null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(?:副屏|后台)执行(.+)$").matcher(t);
        if (m.matches()) cmd = "act " + m.group(1).trim();
        if (cmd == null) {
            m = java.util.regex.Pattern.compile("^用副屏(.+)$").matcher(t);
            if (m.matches()) {
                String rest = m.group(1).trim();
                app = launchAppOf(rest);
                cmd = app != null ? "launch " + app : "act " + rest;
            }
        }
        if (cmd == null) {
            app = launchAppOf(t);
            if (app != null) cmd = "launch " + app;
        }
        if (cmd == null || cmd.endsWith("launch ") || cmd.endsWith("act ")) return false;
        if (VScreenClient.isCall(t) || VScreenClient.isPayment(t)) {
            String stripped = t.replaceFirst("^(?:用副屏|副屏|后台)", "");
            if (tryClarify(stripped)) return true;
            jjBubble(t);
            museBubble("通话只在主屏操作、支付/转账/红包不走副屏。直接说比如「给媳妇打视频电话」或「给媳妇发红包20元」，我走主屏确认流程。");
            return true;
        }
        jjBubble(t);
        appendOpLog("本地副屏指令：" + cmd);
        final String fcmd = cmd;
        final String fapp = app;
        new Thread(new Runnable() { public void run() {
            final VScreenClient.Result r = VScreenClient.run(ChatActivity.this, fcmd);
            appendOpLog("本地副屏结果：" + r.summary().replace("\n", " "));
            if (!r.ok && fapp != null
                    && ("NOT_CONFIGURED".equals(r.code) || "OFFLINE".equals(r.code))) {
                final String f = runLocalPlanSync(plan1("openname", fapp, "打开" + fapp));
                ui.post(new Runnable() { public void run() {
                    museBubble("[本地副屏] " + r.summary() + "\n已降级主屏打开「" + fapp + "」"
                            + (f == null ? "。" : "，但没打开：" + f));
                } });
                return;
            }
            ui.post(new Runnable() { public void run() {
                museBubble("[本地副屏] " + r.summary());
            } });
        } }).start();
        return true;
    }
    // ---- M5: Qwen intent layer + autonomous research ----
    // Routing: rules -> skills -> engine -> local -> vscreen ->
    // Qwen intent (on-device, GBNF JSON) -> cloud. Qwen only
    // classifies; a confident hit re-enters this same pipeline with
    // the canonical phrasing, so send/payment/delete/call confirm
    // gates are unchanged. unknown / low confidence -> cloud.
    String lastQwenText;
    boolean tryResearch(final String text) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(?:自主检索|研究一下|查资料|搜资料)[：: ]?(.+)$")
                .matcher(text.trim());
        if (!m.matches()) return false;
        final String q = m.group(1).trim();
        if (q.length() == 0) return false;
        jjBubble(text);
        museBubble("[自主检索] 正在查「" + q + "」…");
        new Thread(new Runnable() { public void run() {
            final String r = ResearchClient.research(ChatActivity.this, q);
            ui.post(new Runnable() { public void run() {
                museBubble("[自主检索]\n" + r);
            } });
        } }).start();
        return true;
    }
    boolean tryQwenIntent(final String text) {
        // Correction capture: 不对，刚才应该是<意图说法> records a
        // few-shot / LoRA sample against the last Qwen decision.
        java.util.regex.Matcher cm = java.util.regex.Pattern
                .compile("^(?:不对|错了)[，,]?刚才应该是(.+)$")
                .matcher(text.trim());
        if (cm.matches() && lastQwenText != null) {
            String want = cm.group(1).trim();
            for (QwenIntent.Label l : QwenIntent.labels(this)) {
                if (l.example.contains(want) || want.contains(l.example)) {
                    QwenIntent.addCorrection(this, lastQwenText, l.id);
                    jjBubble(text);
                    museBubble("[本地大脑] 记下了，下次「" + lastQwenText
                            + "」按「" + l.example + "」理解。");
                    return true;
                }
            }
        }
        if (!QwenIntent.modelReady(this) || !LlamaBridge.available())
            return false;
        if (text.trim().length() == 0 || text.length() > 120) return false;
        new Thread(new Runnable() { public void run() {
            final QwenIntent.Result r =
                    QwenIntent.classify(ChatActivity.this, text);
            ui.post(new Runnable() { public void run() {
                if (r == null || "unknown".equals(r.intent)
                        || r.confidence < QwenIntent.CONF_THRESHOLD) {
                    sendTextInternal(text);
                    return;
                }
                QwenIntent.Label l = QwenIntent.byId(ChatActivity.this,
                        r.intent);
                if (l == null) { sendTextInternal(text); return; }
                lastQwenText = text;
                String canon = QwenIntent.canonical(l, r, text);
                museBubble("[本地大脑] 理解为「" + l.example + "」（"
                        + Math.round(r.confidence * 100) + "%）");
                // Re-enter pipeline below Qwen to avoid loops; confirm
                // gates inside still apply.
                if (tryClarify(canon)) return;
                if (trySkill(canon)) return;
                if (tryEngineCommand(canon)) return;
                if (tryLocalCommand(canon)) return;
                if (tryVScreenLocal(canon)) return;
                sendTextInternal(text);
            } });
        } }).start();
        return true;
    }
    void sendText(final String text) {
        if (tryClarify(text)) return;
        if (trySkill(text)) return;
        if (tryEngineCommand(text)) return;
        if (tryLocalCommand(text)) return;
        if (tryVScreenLocal(text)) return;
        if (tryResearch(text)) return;
        if (tryQwenIntent(text)) return;
        sendTextInternal(text);
    }
    void sendTextInternal(final String text) {
        stickBottom = true;
        final String cid = newCid();
        addBubble("jj", System.currentTimeMillis(), "发送中");
        LinearLayout bubble = lastBubble();
        bubbleText(bubble, text, true);
        final TextView st = (TextView) bubble.getTag();
        statusByCid.put(cid, st);
        final Runnable[] retry = new Runnable[1];
        retry[0] = new Runnable() { public void run() {
            try {
                JSONObject body = new JSONObject();
                body.put("from", "jj"); body.put("text", text); body.put("cid", cid);
                JSONObject r = postJson("/send", body);
                final long id = r.optLong("id", 0);
                ui.post(new Runnable() { public void run() {
                    if (id > 0) { seenIds.add(id); if (id > lastId) lastId = id; }
                    st.setText("已送达"); st.setOnClickListener(null);
                } });
            } catch (Exception e) {
                ui.post(new Runnable() { public void run() {
                    st.setText("发送失败，点击重发");
                    st.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            st.setText("发送中");
                            new Thread(retry[0]).start();
                        }
                    });
                } });
            }
        } };
        new Thread(retry[0]).start();
        scrollBottom();
    }

    void sendFileMsg(final String fileId, final String name, final String mime) {
        final String cid = newCid();
        new Thread(new Runnable() { public void run() {
            try {
                JSONObject body = new JSONObject();
                body.put("from", "jj"); body.put("kind", "file");
                body.put("fileId", fileId); body.put("name", name);
                body.put("mime", mime); body.put("cid", cid); body.put("text", "");
                JSONObject r = postJson("/send", body);
                final long id = r.optLong("id", 0);
                ui.post(new Runnable() { public void run() {
                    if (id > 0) { seenIds.add(id); if (id > lastId) lastId = id; }
                    toast("已发送");
                } });
            } catch (Exception e) {
                ui.post(new Runnable() { public void run() { toast("发送失败"); } });
            }
        } }).start();
    }

    void uploadBytes(final byte[] data, final String name, final String mime) {
        toast("上传中 " + name);
        new Thread(new Runnable() { public void run() {
            try {
                String path = "/upload?name=" + URLEncoder.encode(name, "UTF-8")
                        + "&type=" + URLEncoder.encode(mime, "UTF-8");
                HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("content-type", mime);
                OutputStream os = c.getOutputStream(); os.write(data); os.close();
                String resp = readAll(c.getInputStream());
                JSONObject r = new JSONObject(resp);
                final String fid = r.optString("fileId", "");
                ui.post(new Runnable() { public void run() {
                    // show locally then send
                    try {
                        JSONObject m = new JSONObject();
                        m.put("from", "jj"); m.put("kind", "file"); m.put("fileId", fid);
                        m.put("name", name); m.put("mime", mime); m.put("text", "");
                        addMessage(m);
                    } catch (Exception e) { }
                    sendFileMsg(fid, name, mime);
                } });
            } catch (Exception e) {
                ui.post(new Runnable() { public void run() { toast("上传失败"); } });
            }
        } }).start();
    }

    // ---- file pick / voice ----
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 41 && res != RESULT_OK) {
            new android.app.AlertDialog.Builder(this)
                .setTitle("语音识别没成功")
                .setMessage("系统语音引擎需要授权：点「去授权」，给语音引擎打开麦克风和联网权限，再回来点麦克风。\n不想授权也可以直接录音发送。")
                .setPositiveButton("去授权", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) { openVoiceEngineInfo(); }
                })
                .setNeutralButton("录音发送", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) { toggleRecord(); }
                })
                .setNegativeButton("取消", null).show();
            return;
        }
        if (req == 41 && res == RESULT_OK && data != null) {
            ArrayList<String> list = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (list != null && list.size() > 0) {
                String cur = input.getText().toString();
                input.setText(cur + list.get(0));
                input.setSelection(input.getText().length());
                toast("已转文字，确认后点发送");
            }
            return;
        }
        if (req != 1 || res != RESULT_OK || data == null) return;
        java.util.List<Uri> uris = new java.util.ArrayList<Uri>();
        if (data.getClipData() != null) {
            for (int k = 0; k < data.getClipData().getItemCount(); k++) uris.add(data.getClipData().getItemAt(k).getUri());
        } else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return;
        if (uris.size() > 1) toast("已选 " + uris.size() + " 个，逐个发送");
        for (Uri uri : uris) {
            String name = "文件"; String mime = getContentResolver().getType(uri);
            if (mime == null) mime = "application/octet-stream";
            Cursor cur = getContentResolver().query(uri, null, null, null, null);
            if (cur != null) {
                if (cur.moveToFirst()) {
                    int i = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (i >= 0) name = cur.getString(i);
                }
                cur.close();
            }
            try {
                InputStream is = getContentResolver().openInputStream(uri);
                byte[] bytes = readBytes(is);
                if (bytes.length > 20 * 1024 * 1024) { toast(name + " 超过20MB，已跳过"); continue; }
                uploadBytes(bytes, name, mime);
            } catch (Exception e) { toast("读取文件失败：" + name); }
        }
    }


    void updateActionBtn() {
        if (actionBtn == null || input == null) return;
        String text = input.getText().toString().trim();
        if (text.length() > 0) {
            actionBtn.setText("\u2191");
            actionBtn.setTextSize(22);
            actionBtn.setBackground(grad("#0ad06a", "#06a855", 21)); actionBtn.setElevation(dp(5));
        } else if (recording || listening) {
            actionBtn.setText("\u25A0");
            actionBtn.setTextSize(16);
            actionBtn.setBackground(grad("#d93a30", "#b3261e", 21)); actionBtn.setElevation(dp(5));
        } else {
            actionBtn.setText("\uD83C\uDFA4");
            actionBtn.setTextSize(18);
            actionBtn.setBackground(grad("#3a424c", "#262c34", 21)); actionBtn.setElevation(dp(5));
        }
    }

    android.app.Dialog voiceDialog;
    TextView voicePartial;
    TextView voiceTimer;
    View[] voiceBars;
    long voiceStartMs;
    boolean voiceAutoSend;
    int voiceAttempt;
    android.os.Handler voiceTick;
    void startVoice() {
        if (checkSelfPermission("android.permission.RECORD_AUDIO") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 2);
            toast("请允许录音权限后再点麦克风");
            return;
        }
        // In-app recognizer with our own dark UI (like the Muse app input
        // voice), bound to the XiaoAi/Xiaomi recognition service.
        voiceAttempt = 0;
        startVoiceAttempt();
    }
    void startVoiceAttempt() {
        try {
            android.content.ComponentName svc = voiceAttempt == 0 ? recognitionService() : null;
            if (recognizer != null) recognizer.destroy();
            recognizer = svc != null ? SpeechRecognizer.createSpeechRecognizer(this, svc)
                                     : SpeechRecognizer.createSpeechRecognizer(this);
            showVoiceDialog();
            recognizer.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle p) { listening = true; }
                public void onBeginningOfSpeech() { }
                public void onRmsChanged(float v) {
                    if (voiceBars == null) return;
                    float level = Math.max(0f, Math.min(10f, v + 2f));
                    for (int i = 0; i < voiceBars.length; i++) {
                        float f = 0.25f + 0.75f * (float) Math.abs(Math.sin(level * 0.6 + i * 1.1));
                        android.view.ViewGroup.LayoutParams lp = voiceBars[i].getLayoutParams();
                        lp.height = dp((int) (3 + 22 * f));
                        voiceBars[i].setLayoutParams(lp);
                    }
                }
                public void onBufferReceived(byte[] b) { }
                public void onEndOfSpeech() { if (voicePartial != null) voicePartial.setText("识别中…"); }
                public void onError(int e) {
                    listening = false;
                    if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        dismissVoiceDialog();
                        toast("没听清，再点麦克风试一次");
                        return;
                    }
                    // XiaoAi service often refuses third-party apps even with
                    // all permissions on. Fall through: default service, then
                    // the system recognizer UI (proven to work on this phone).
                    voiceAttempt++;
                    if (voiceAttempt <= 2) {
                        if (voicePartial != null) voicePartial.setText("换个引擎重试…");
                        final int att = voiceAttempt;
                        ui.postDelayed(new Runnable() { public void run() { startVoiceAttempt(); } }, 400);
                    } else {
                        dismissVoiceDialog();
                        try {
                            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
                            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "请说话");
                            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                            String engine = voiceEnginePackage();
                            if (engine != null) i.setPackage(engine);
                            startActivityForResult(i, 41);
                        } catch (Exception ex) {
                            toast("语音识别不可用（错误码" + e + "），改为录音发送");
                            toggleRecord();
                        }
                    }
                }
                public void onResults(Bundle r) {
                    listening = false;
                    dismissVoiceDialog();
                    ArrayList<String> list = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && list.size() > 0 && list.get(0).trim().length() > 0) {
                        String text = list.get(0).trim();
                        if (voiceAutoSend) {
                            voiceAutoSend = false;
                            sendText(text);
                        } else {
                            String cur = input.getText().toString();
                            input.setText(cur + text);
                            input.setSelection(input.getText().length());
                            updateActionBtn();
                        }
                    } else toast("没听清，再点麦克风试一次");
                }
                public void onPartialResults(Bundle r) {
                    ArrayList<String> list = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && list.size() > 0 && voicePartial != null) voicePartial.setText(list.get(0));
                }
                public void onEvent(int t, Bundle p) { }
            });
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            listening = true;
            recognizer.startListening(i);
        } catch (Exception e) {
            dismissVoiceDialog();
            toast("语音转文字不可用，改为录音发送");
            toggleRecord();
        }
    }
    android.content.ComponentName recognitionService() {
        try {
            Intent probe = new Intent("android.speech.RecognitionService");
            java.util.List<android.content.pm.ResolveInfo> list = getPackageManager().queryIntentServices(probe, 0);
            android.content.ComponentName fallback = null;
            if (list != null) for (android.content.pm.ResolveInfo ri : list) {
                String pkg = ri.serviceInfo.packageName;
                android.content.ComponentName cn = new android.content.ComponentName(pkg, ri.serviceInfo.name);
                if (pkg.contains("miui") || pkg.contains("xiaomi")) return cn;
                if (fallback == null && !pkg.contains("google")) fallback = cn;
            }
            return fallback;
        } catch (Exception e) { return null; }
    }
    // Recording bar like the Muse app input voice: trash | timer | dotted
    // waveform | stop | send, sitting where the input box is.
    void showVoiceDialog() {
        dismissVoiceDialog();
        voiceAutoSend = false;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        voicePartial = new TextView(this);
        voicePartial.setText("请说话…");
        voicePartial.setTextColor(0xFFFFFFFF); voicePartial.setTextSize(15);
        voicePartial.setGravity(android.view.Gravity.CENTER);
        voicePartial.setPadding(dp(16), dp(10), dp(16), dp(10));
        android.graphics.drawable.GradientDrawable pbg = new android.graphics.drawable.GradientDrawable();
        pbg.setColor(0xE61C1F24); pbg.setCornerRadius(dp(18));
        voicePartial.setBackground(pbg);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.bottomMargin = dp(8);
        root.addView(voicePartial, plp);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xFF26292F); bg.setCornerRadius(dp(30));
        bar.setBackground(bg);

        TextView trash = new TextView(this);
        trash.setText("🗑"); trash.setTextSize(19); trash.setGravity(android.view.Gravity.CENTER);
        trash.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            try { recognizer.cancel(); } catch (Exception e) { }
            listening = false; voiceAutoSend = false; dismissVoiceDialog();
        }});
        bar.addView(trash, new LinearLayout.LayoutParams(dp(44), dp(44)));

        voiceTimer = new TextView(this);
        voiceTimer.setText("0:00"); voiceTimer.setTextColor(0xFFB8BEC7); voiceTimer.setTextSize(15);
        bar.addView(voiceTimer, new LinearLayout.LayoutParams(dp(46), android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(android.view.Gravity.CENTER);
        voiceBars = new View[13];
        for (int i = 0; i < voiceBars.length; i++) {
            View dot = new View(this);
            android.graphics.drawable.GradientDrawable dd = new android.graphics.drawable.GradientDrawable();
            dd.setColor(0xFFFFFFFF); dd.setCornerRadius(dp(2));
            dot.setBackground(dd);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(3), dp(3));
            lp.leftMargin = dp(2); lp.rightMargin = dp(2);
            lp.gravity = android.view.Gravity.CENTER_VERTICAL;
            dots.addView(dot, lp);
            voiceBars[i] = dot;
        }
        bar.addView(dots, new LinearLayout.LayoutParams(0, dp(44), 1));

        TextView stop = new TextView(this);
        stop.setText("■"); stop.setTextColor(0xFFFFFFFF); stop.setTextSize(15);
        stop.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable sbg = new android.graphics.drawable.GradientDrawable();
        sbg.setColor(0xFF3A3E46); sbg.setCornerRadius(dp(22));
        stop.setBackground(sbg);
        stop.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            voiceAutoSend = false;
            try { recognizer.stopListening(); } catch (Exception e) { }
            if (voicePartial != null) voicePartial.setText("识别中…");
        }});
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(44), dp(44));
        slp.rightMargin = dp(8);
        bar.addView(stop, slp);

        TextView send = new TextView(this);
        send.setText("↑"); send.setTextColor(0xFFFFFFFF); send.setTextSize(20);
        send.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable gbg = new android.graphics.drawable.GradientDrawable();
        gbg.setColor(0xFF4A2E2E); gbg.setCornerRadius(dp(22));
        send.setBackground(gbg);
        send.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            voiceAutoSend = true;
            try { recognizer.stopListening(); } catch (Exception e) { }
            if (voicePartial != null) voicePartial.setText("识别中…");
        }});
        bar.addView(send, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(bar);

        voiceDialog = new android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        voiceDialog.setContentView(root);
        android.view.Window win = voiceDialog.getWindow();
        if (win != null) {
            win.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94),
                          android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            win.setGravity(android.view.Gravity.BOTTOM);
            android.view.WindowManager.LayoutParams wlp = win.getAttributes();
            wlp.y = dp(14);
            win.setAttributes(wlp);
            win.setDimAmount(0f);
        }
        voiceDialog.setCancelable(false);
        voiceDialog.show();
        voiceStartMs = System.currentTimeMillis();
        voiceTick = new android.os.Handler();
        voiceTick.postDelayed(new Runnable() { public void run() {
            if (voiceTimer == null) return;
            long sec = (System.currentTimeMillis() - voiceStartMs) / 1000;
            voiceTimer.setText((sec / 60) + ":" + String.format("%02d", sec % 60));
            if (voiceTick != null) voiceTick.postDelayed(this, 500);
        }}, 500);
    }
    void dismissVoiceDialog() {
        if (voiceDialog != null) { try { voiceDialog.dismiss(); } catch (Exception e) { } voiceDialog = null; }
        voicePartial = null; voiceBars = null; voiceTimer = null; voiceTick = null;
    }
    // Prefer XiaoAi/Xiaomi speech engine so the engine we call and the
    // engine we send JJ to authorize are the same one (not Google's).
    String voiceEnginePackage() {
        try {
            Intent probe = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            java.util.List<android.content.pm.ResolveInfo> list = getPackageManager().queryIntentActivities(probe, 0);
            String fallback = null;
            if (list != null) for (android.content.pm.ResolveInfo ri : list) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.contains("miui") || pkg.contains("xiaomi")) return pkg;
                if (fallback == null) fallback = pkg;
            }
            // XiaoAi may not expose RECOGNIZE_SPEECH activity; check known pkg
            try { getPackageManager().getPackageInfo("com.miui.voiceassist", 0); return "com.miui.voiceassist"; }
            catch (Exception e) { }
            return fallback;
        } catch (Exception e) { return null; }
    }
    void openVoiceEngineInfo() {
        String pkg = voiceEnginePackage();
        if (pkg != null) {
            try {
                Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.parse("package:" + pkg));
                startActivity(i);
                toast("给语音引擎开麦克风和联网权限");
                return;
            } catch (Exception e) { }
        }
        toast("在系统设置>应用里搜「语音引擎」授权");
    }
    void stopVoice() {
        if (listening && recognizer != null) {
            try { recognizer.stopListening(); } catch (Exception e) { }
            listening = false; updateActionBtn();
        } else if (recording) {
            toggleRecord();
        }
    }

    void toggleRecord() {
        if (recording) {
            try { recorder.stop(); } catch (Exception e) { }
            recorder.release(); recorder = null; recording = false; updateActionBtn();
            updateActionBtn();
            try {
                byte[] bytes = readBytes(new FileInputStream(recFile));
                uploadBytes(bytes, "语音" + System.currentTimeMillis() + ".m4a", "audio/mp4");
            } catch (Exception e) { toast("语音发送失败"); }
            return;
        }
        if (checkSelfPermission("android.permission.RECORD_AUDIO") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 2);
            toast("请允许录音权限后再点语音");
            return;
        }
        try {
            recFile = new File(getCacheDir(), "voice.m4a");
            recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setOutputFile(recFile.getAbsolutePath());
            recorder.prepare(); recorder.start();
            recording = true; updateActionBtn(); toast("录音中，再点停止发送");
        } catch (Exception e) { toast("无法录音"); }
    }

    // ---- helpers ----
    void autoUpdateCheck() {
        if (!getSharedPreferences("notify", MODE_PRIVATE).getBoolean("autoUpdate", false)) return;
        new Thread(new Runnable() { public void run() {
            try {
                org.json.JSONObject j = Util.getJson("https://raw.githubusercontent.com/q752311010-sketch/agent-vscreen/main/version.json", 10000);
                final String latest = j.optString("version", "");
                String cur = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                if (latest.length() > 0 && !latest.equals(cur))
                    ui.post(new Runnable() { public void run() { museBubble("有新版本 v" + latest + "，去设置→检查更新下载。"); } });
            } catch (Exception e) { }
        } }).start();
    }
    @Override protected void onResume() { super.onResume(); NotifyService.foreground = true; }
    @Override protected void onPause() { super.onPause(); NotifyService.foreground = false; }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    void openUrl(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { toast("无法打开"); }
    }

    void download(String url, String name) {
        try {
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            if (name.toLowerCase().endsWith(".apk")) r.setMimeType("application/vnd.android.package-archive");
            dm.enqueue(r);
            toast(name.toLowerCase().endsWith(".apk") ? "下载中，完成后点通知或去下载文件夹安装" : "开始下载");
        } catch (Exception e) { openUrl(url); }
    }

    void playAudio(final String url) {
        new Thread(new Runnable() { public void run() {
            try {
                if (player != null) { player.release(); }
                player = new MediaPlayer();
                player.setDataSource(url); player.prepare(); player.start();
            } catch (Exception e) {
                ui.post(new Runnable() { public void run() { toast("播放失败"); } });
            }
        } }).start();
    }

    void loadImage(final String url, final ImageView iv) {
        new Thread(new Runnable() { public void run() {
            try {
                InputStream is = new URL(url).openStream();
                final Bitmap bmp = BitmapFactory.decodeStream(is);
                ui.post(new Runnable() { public void run() { if (bmp != null) { iv.setImageBitmap(bmp); scrollBottom(); } } });
            } catch (Exception e) { }
        } }).start();
    }

    String readAll(InputStream is) throws Exception { return Util.readAll(is); }
    byte[] readBytes(InputStream is) throws Exception { return Util.readBytes(is); }
    JSONObject postJson(String path, JSONObject body) throws Exception {
        return Util.postJson(BASE + path, body, 15000, null);
    }

    void poll() {
        new Thread(new Runnable() { public void run() {
            try {
                final JSONArray arr = new JSONArray(Util.getString(BASE + "/poll?since=" + lastId, 15000, null));
                ui.post(new Runnable() { public void run() {
                    boolean wasInitial = initialLoad;
                    for (int i = 0; i < arr.length(); i++) addMessage(arr.optJSONObject(i));
                    if (wasInitial) {
                        scrollBottom(true);
                        ui.postDelayed(new Runnable() { public void run() {
                            scrollBottom(true); initialLoad = false; stickBottom = nearBottom();
                        } }, 350);
                    } else if (arr.length() > 0) {
                        scrollBottom();
                    }
                } });
            } catch (Exception e) { }
        } }).start();
    }
}
