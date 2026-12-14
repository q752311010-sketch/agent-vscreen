package com.jj.musechat;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

// Local skill library (MVP1 local brain, JJ 2026-12-13): skills learned
// from teaching/correction live only on the phone (filesDir/skills.json,
// private). A skill = trigger words/aliases + slot description + steps
// (natural-language commands re-dispatched locally) + lifecycle status
// (draft/trial/active/retired) + success/failure counters. Recent
// results keep the last 3 outcomes; 2 failures in the last 3 auto-
// retire the skill so a stale/wrong skill stops firing.
final class SkillStore {
    static final String BUILTIN_EMOJI_ID = "builtin-random-emoji";

    private SkillStore() { }

    private static File file(Context ctx) { return new File(ctx.getFilesDir(), "skills.json"); }

    static synchronized JSONArray load(Context ctx) {
        JSONArray arr = new JSONArray();
        try {
            File f = file(ctx);
            if (f.exists()) {
                String txt = new String(Util.readBytes(new FileInputStream(f)), "UTF-8");
                if (txt.trim().length() > 0) arr = new JSONArray(txt);
            }
        } catch (Exception e) { arr = new JSONArray(); }
        JSONObject builtin = findById(arr, BUILTIN_EMOJI_ID);
        if (builtin == null) {
            arr.put(builtinEmoji());
            save(ctx, arr);
        } else {
            // Refresh builtin definition (steps/desc) on upgrade,
            // keep the user's counters/status/aliases.
            JSONObject fresh = builtinEmoji();
            try {
                builtin.put("steps", fresh.optJSONArray("steps"));
                builtin.put("desc", fresh.optString("desc"));
            } catch (Exception e) { }
            save(ctx, arr);
        }
        return arr;
    }

    static synchronized void save(Context ctx, JSONArray arr) {
        try {
            FileOutputStream fos = new FileOutputStream(file(ctx));
            fos.write(arr.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Exception e) { }
    }

    // Pre-taught skill: 随机表情 = in the WeChat emoji panel, tap one
    // emoji at random and send it (recipient is the slot).
    private static JSONObject builtinEmoji() {
        JSONObject s = new JSONObject();
        try {
            s.put("id", BUILTIN_EMOJI_ID);
            s.put("name", "随机表情");
            JSONArray tr = new JSONArray();
            tr.put("随机表情"); tr.put("随机表情包");
            tr.put("送随机表情"); tr.put("发随机表情");
            s.put("triggers", tr);
            s.put("slots", "recipient（收件人）");
            JSONArray steps = new JSONArray();
            steps.put("打开微信（副屏）");
            steps.put("点文字:{收件人}");
            steps.put("点图标:表情");
            steps.put("随机点表情面板一格");
            steps.put("点文字:发送");
            s.put("steps", steps);
            s.put("desc", "副屏语义锚点：打开微信进聊天，点表情图标，面板随机点一个，点发送；副屏离线降级主屏坐标");
            s.put("status", "active");
            s.put("builtin", true);
            s.put("success", 0); s.put("fail", 0); s.put("recent", "");
        } catch (Exception e) { }
        return s;
    }

    static JSONObject findById(JSONArray arr, String id) {
        for (int i = 0; i < arr.length(); i++) {
            JSONObject s = arr.optJSONObject(i);
            if (s != null && id.equals(s.optString("id"))) return s;
        }
        return null;
    }

    static JSONObject findByNameOrTrigger(JSONArray arr, String key) {
        for (int i = 0; i < arr.length(); i++) {
            JSONObject s = arr.optJSONObject(i);
            if (s == null) continue;
            if (key.equals(s.optString("name"))) return s;
            JSONArray tr = s.optJSONArray("triggers");
            if (tr != null) for (int j = 0; j < tr.length(); j++)
                if (key.equals(tr.optString(j))) return s;
        }
        return null;
    }

    // M3 merge: a teach segment becomes a skill whose single step replays
    // the segment (副屏段:<name>), so 文字示教 and 演示示教 share one
    // library, lifecycle and counters. Note text rides along in desc.
    static synchronized JSONObject upsertSegmentSkill(Context ctx, String trigger,
            String segment, String app, String stepsText) {
        JSONArray arr = load(ctx);
        JSONObject sk = findByNameOrTrigger(arr, trigger);
        try {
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
            sa.put("副屏段:" + segment);
            sk.put("steps", sa);
            sk.put("segment", segment);
            sk.put("app", app == null ? "" : app);
            sk.put("desc", "演示示教段「" + segment + "」"
                    + (app != null && app.length() > 0 ? "（" + app + "）" : "")
                    + (stepsText != null && stepsText.length() > 0 ? "：" + stepsText : ""));
            sk.put("slots", "参数（段内 {1}… 依次填）");
            if (!"active".equals(sk.optString("status"))) sk.put("status", "trial");
            sk.put("recent", "");
            save(ctx, arr);
        } catch (Exception e) { }
        return sk;
    }

    static String statusLabel(String status) {
        if ("draft".equals(status)) return "草稿";
        if ("trial".equals(status)) return "试用";
        if ("active".equals(status)) return "已转正";
        if ("retired".equals(status)) return "已停用";
        return status;
    }

    // Record one execution outcome. Returns true when this outcome just
    // auto-retired the skill (2 failures within the last 3 runs).
    // Trial skills promote to active after 2 successes.
    static synchronized boolean record(Context ctx, String id, boolean ok) {
        JSONArray arr = load(ctx);
        JSONObject s = findById(arr, id);
        if (s == null) return false;
        try {
            if (ok) s.put("success", s.optInt("success") + 1);
            else s.put("fail", s.optInt("fail") + 1);
            String recent = s.optString("recent") + (ok ? "1" : "0");
            if (recent.length() > 3) recent = recent.substring(recent.length() - 3);
            s.put("recent", recent);
            boolean justRetired = false;
            int fails = 0;
            for (int i = 0; i < recent.length(); i++) if (recent.charAt(i) == '0') fails++;
            if (fails >= 2 && !"retired".equals(s.optString("status"))) {
                s.put("status", "retired");
                justRetired = true;
            } else if (ok && "trial".equals(s.optString("status"))
                    && s.optInt("success") >= 2) {
                s.put("status", "active");
            }
            save(ctx, arr);
            return justRetired;
        } catch (Exception e) { return false; }
    }
}
