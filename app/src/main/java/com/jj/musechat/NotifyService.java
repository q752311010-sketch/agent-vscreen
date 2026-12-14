package com.jj.musechat;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.Set;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class NotifyService extends Service {
    static volatile boolean foreground = false;
    boolean running = false;
    long lastId = -1;

    public IBinder onBind(Intent i) { return null; }

    public int onStartCommand(Intent intent, int flags, int startId) {
        createChannel();
        if (!running) {
            running = true;
            SharedPreferences sp = getSharedPreferences("notify", MODE_PRIVATE);
            lastId = sp.getLong("lastId", -1);
            new Thread(new Runnable() { public void run() { loop(); } }).start();
        }
        return START_STICKY;
    }

    void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel old = nm.getNotificationChannel("muse_msg");
            if (old != null && old.getSound() != null) nm.deleteNotificationChannel("muse_msg");
            NotificationChannel ch = new NotificationChannel("muse_msg", "Muse 新消息", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Muse 发来新消息时悬浮弹窗提醒");
            ch.enableVibration(true);
            ch.setSound(null, null); // sound played by playSound() per user setting
            nm.createNotificationChannel(ch);
        }
    }

    void loop() {
        while (running) {
            try { check(); } catch (Exception e) { }
            try { Thread.sleep(2000); } catch (Exception e) { }
        }
    }

    void check() throws Exception {
        long since = lastId < 0 ? 0 : lastId;
        JSONArray arr = new JSONArray(Util.getString(ChatActivity.BASE + "/poll?since=" + since, 15000, null));
        long max = lastId;
        String latestText = null;
        java.util.List<JSONObject> commands = new java.util.ArrayList<JSONObject>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject m = arr.optJSONObject(i);
            if (m == null) continue;
            long id = m.optLong("id", 0);
            if (id > max) max = id;
            if (lastId >= 0 && id > lastId && "muse".equals(m.optString("from", ""))
                    && "command".equals(m.optString("kind", ""))) {
                commands.add(m);
            }
            if (lastId >= 0 && id > lastId && "muse".equals(m.optString("from", ""))
                    && !"command".equals(m.optString("kind", ""))) {
                String t = m.optString("text", "");
                if ("file".equals(m.optString("kind", ""))) t = "发来文件：" + m.optString("name", "文件");
                else if ("approval".equals(m.optString("kind", ""))) t = "审批：" + t;
                if (t.length() == 0) t = "新消息";
                latestText = t;
            }
        }
        if (max != lastId) {
            lastId = max;
            getSharedPreferences("notify", MODE_PRIVATE).edit().putLong("lastId", lastId).apply();
        }
        for (JSONObject cmd : commands) runCommand(cmd);
        if (latestText != null) {
            playSound();
            if (!foreground) showNotification(latestText);
        }
    }

    void runCommand(JSONObject cmd) {
        long id = cmd.optLong("id", 0);
        SharedPreferences sp = getSharedPreferences("notify", MODE_PRIVATE);
        Set<String> done = new HashSet<String>(sp.getStringSet("doneCmds", new HashSet<String>()));
        if (done.contains(String.valueOf(id))) return;
        done.add(String.valueOf(id));
        if (done.size() > 200) done = new HashSet<String>(java.util.Collections.singletonList(String.valueOf(id)));
        sp.edit().putStringSet("doneCmds", done).apply();
        String result = runViaShizuku(cmd);
        if (result == null) result = "执行失败：系统路线（Shizuku/Stellar）未授权或不支持该动作，未使用无障碍模拟";
        try {
            JSONObject body = new JSONObject();
            body.put("from", "jj"); body.put("kind", "command_result");
            body.put("text", result);
            Util.postJson(ChatActivity.BASE + "/send", body, 15000, null);
        } catch (Exception e) { }
    }

    // System-level only (JJ 2026-12-13): real shell execution via
    // Shizuku/Stellar. No accessibility fallback.
    String runViaShizuku(JSONObject cmd) {
        String action = cmd.optString("action", "");
        // Screenshot-to-index: Muse reads the WeChat contact-detail
        // screenshot JJ uploaded in chat, extracts fields, sends this
        // command; app appends to the local private index (dedupe by
        // WeChat ID or display name). No shell needed.
        if ("append_contact".equals(action)) {
            String line = cmd.optString("text", cmd.optString("target", "")).trim();
            String[] parts = line.split("\t", -1);
            if (parts.length < 2 || parts[0].trim().length() == 0) return "索引添加失败：格式不对";
            try {
                java.io.File f = new java.io.File(getFilesDir(), "contacts.txt");
                String cur = "";
                if (f.exists()) {
                    java.io.FileInputStream is = new java.io.FileInputStream(f);
                    cur = readAll(is); is.close();
                } else {
                    java.io.InputStream is = getAssets().open("contacts.txt");
                    cur = readAll(is); is.close();
                }
                String wxid = parts.length > 2 ? parts[2].trim() : "";
                if ((wxid.length() > 0 && cur.contains("\t" + wxid + "\t")) || cur.contains("\n" + parts[0].trim() + "\t") || cur.startsWith(parts[0].trim() + "\t"))
                    return "索引已有「" + parts[0].trim() + "」，未重复添加";
                java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
                fos.write(cur.getBytes("UTF-8"));
                if (cur.length() > 0 && !cur.endsWith("\n")) fos.write("\n".getBytes("UTF-8"));
                fos.write((line + "\n").getBytes("UTF-8")); fos.close();
                return "已加入索引：「" + parts[0].trim() + "」";
            } catch (Exception e) { return "索引添加失败"; }
        }
        if ("vscreen".equals(action)) {
            String vcmd = cmd.optString("target", cmd.optString("text", "")).trim();
            if (vcmd.length() == 0) return "[VScreen] 缺少 target 命令";
            VScreenClient.Result vr = VScreenClient.run(this, vcmd);
            return "[VScreen] " + vr.summary();
        }
        if (!ShizukuShell.binderAlive() || !ShizukuShell.granted()) return null;
        String target = cmd.optString("target", cmd.optString("text", ""));
        String shell = null;
        if ("shell".equals(action)) shell = target;
        else if ("click_xy".equals(action)) shell = "input tap " + (int) cmd.optDouble("x", 0) + " " + (int) cmd.optDouble("y", 0);
        else if ("swipe".equals(action)) shell = "input swipe " + (int) cmd.optDouble("x", 0) + " " + (int) cmd.optDouble("y", 0)
                + " " + (int) cmd.optDouble("x2", 0) + " " + (int) cmd.optDouble("y2", 0) + " " + cmd.optLong("duration", 300);
        else if ("back".equals(action)) shell = "input keyevent 4";
        else if ("home".equals(action)) shell = "input keyevent 3";
        else if ("open_app".equals(action) && target.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+"))
            shell = "am start -n $(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER " + target + " | tail -1) >/dev/null 2>&1; echo opened " + target;
        else if ("read_screen".equals(action))
            shell = "r=$(settings get system accelerometer_rotation); uiautomator dump /sdcard/muse_dump.xml >/dev/null 2>&1; settings put system accelerometer_rotation $r; cat /sdcard/muse_dump.xml";
        else if ("input".equals(action)) {
            String esc = target.replace("'", "'\\''");
            shell = "prev=$(settings get secure default_input_method); ime enable com.android.adbkeyboard/.AdbIME >/dev/null 2>&1; "
                    + "ime set com.android.adbkeyboard/.AdbIME >/dev/null 2>&1; sleep 1; "
                    + "am broadcast -a ADB_INPUT_TEXT --es msg '" + esc + "' >/dev/null 2>&1; sleep 1; ime set $prev >/dev/null 2>&1; echo input-ok";
        }
        else if ("click_text".equals(action) || "click_desc".equals(action)) {
            String safe = target.replace("'", "").replace("\"", "");
            shell = "r=$(settings get system accelerometer_rotation); uiautomator dump /sdcard/muse_dump.xml >/dev/null 2>&1; "
                    + "settings put system accelerometer_rotation $r; "
                    + "b=$(grep -oE '(text|content-desc)=\"" + safe + "\"[^>]*bounds=\"[^\"]*\"' /sdcard/muse_dump.xml | head -1 | grep -oE '[0-9]+' | tr '\n' ' '); "
                    + "set -- $b; if [ $# -ge 4 ]; then input tap $((($1+$3)/2)) $((($2+$4)/2)); echo clicked; else echo not-found; exit 1; fi";
        }
        // Generic agent actions: any agent (Muse, Doubao, other LLMs)
        // can drive the phone through the same command channel.
        else if ("tap_ratio".equals(action))
            shell = "s=$(wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); w=${s%x*}; h=${s#*x}; x=$(awk \"BEGIN{printf \"%d\",$w*" + cmd.optDouble("x",0) + "}\"); y=$(awk \"BEGIN{printf \"%d\",$h*" + cmd.optDouble("y",0) + "}\"); input tap $x $y; echo tapped";
        else if ("long_press".equals(action))
            shell = "input swipe " + (int) cmd.optDouble("x", 0) + " " + (int) cmd.optDouble("y", 0) + " " + (int) cmd.optDouble("x", 0) + " " + (int) cmd.optDouble("y", 0) + " " + cmd.optLong("duration", 800) + "; echo long-pressed";
        else if ("open_url".equals(action) && target.startsWith("http"))
            shell = "am start -a android.intent.action.VIEW -d '" + target.replace("'", "") + "' >/dev/null 2>&1; echo opened-url";
        else if ("key".equals(action) && target.matches("[A-Z0-9_]+"))
            shell = "input keyevent " + target + "; echo key-sent";
        else if ("get_battery".equals(action))
            shell = "dumpsys battery | grep -E 'level|status|temperature'";
        else if ("get_screen".equals(action))
            shell = "wm size; dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -2";
        else if ("screenshot".equals(action))
            shell = "screencap -p /sdcard/muse_shot.png && ls -l /sdcard/muse_shot.png";
        else if ("wait".equals(action)) {
            try { Thread.sleep(Math.min(cmd.optLong("duration", 1000), 10000)); } catch (Exception e) { }
            return "[Shizuku] 已等待";
        }
        if (shell == null || shell.trim().length() == 0) return null;
        return "[Shizuku] " + ShizukuShell.exec(shell, 30000);
    }

    void playSound() {
        try {
            SharedPreferences sp = getSharedPreferences("notify", MODE_PRIVATE);
            if (!sp.getBoolean("soundOn", true)) return;
            String custom = sp.getString("soundUri", null);
            Uri sound = custom != null ? Uri.parse(custom)
                    : RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            Ringtone r = RingtoneManager.getRingtone(this, sound);
            if (r != null) r.play();
        } catch (Exception e) { }
    }

    void showNotification(String text) {
        Intent open = new Intent(this, ChatActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, "muse_msg") : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_dialog_email)
         .setContentTitle("Muse隧道")
         .setContentText(text)
         .setStyle(new Notification.BigTextStyle().bigText(text))
         .setContentIntent(pi)
         .setAutoCancel(true)
         .setPriority(Notification.PRIORITY_HIGH)
         .setCategory(Notification.CATEGORY_MESSAGE)
         .setDefaults(Notification.DEFAULT_VIBRATE);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(1001, b.build());
    }

    String readAll(InputStream is) throws Exception { return Util.readAll(is); }

    public void onDestroy() { running = false; super.onDestroy(); }
}
