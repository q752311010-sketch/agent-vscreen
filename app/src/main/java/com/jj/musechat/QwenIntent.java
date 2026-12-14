package com.jj.musechat;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

// M5 local brain: Qwen3-1.7B intent layer.
// - 81 intent labels from assets/intents.json (daily-commands set).
// - GBNF grammar constrains llama.cpp output to one JSON object:
//   {"intent":"iNN|unknown","slots":{...},"confidence":0.xx}
// - Few-shot prompt built from labels + accumulated corrections.
// - Model (Q4_K_M GGUF, ~1.11GB) is on-demand download only, never
//   in the APK; SHA-256 verified against the pinned digest below
//   (unsloth/Qwen3-1.7B-GGUF, Apache-2.0). Resume via Range.
// - Routing order stays: rules -> skills -> engine -> local ->
//   vscreen -> Qwen intent -> cloud. Qwen never executes directly;
//   a confident hit is rephrased to the canonical example and fed
//   back through the existing pipeline, so confirm gates (send /
//   payment / delete / call) are unchanged.
final class QwenIntent {
    private QwenIntent() { }

    static final String MODEL_NAME = "Qwen3-1.7B-Q4_K_M.gguf";
    static final String[] MODEL_URLS = {
            "https://hf-mirror.com/unsloth/Qwen3-1.7B-GGUF/resolve/main/" + MODEL_NAME,
            "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/main/" + MODEL_NAME
    };
    static final long MODEL_SIZE = 1107409472L;
    static final String MODEL_SHA256 =
            "b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897";
    static final double CONF_THRESHOLD = 0.75;

    // ---------- labels ----------
    static final class Label {
        String id, cat, example, route, confirm, status;
        boolean needsConfirm() {
            return confirm != null && confirm.contains("确认");
        }
    }

    private static List<Label> labels;

    static synchronized List<Label> labels(Context ctx) {
        if (labels != null) return labels;
        labels = new ArrayList<Label>();
        try {
            InputStream is = ctx.getAssets().open("intents.json");
            JSONArray arr = new JSONArray(Util.readAll(is));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Label l = new Label();
                l.id = o.optString("id");
                l.cat = o.optString("cat");
                l.example = o.optString("example");
                l.route = o.optString("route");
                l.confirm = o.optString("confirm");
                l.status = o.optString("status");
                labels.add(l);
            }
        } catch (Exception e) { }
        return labels;
    }

    static Label byId(Context ctx, String id) {
        for (Label l : labels(ctx)) if (l.id.equals(id)) return l;
        return null;
    }

    // ---------- GBNF grammar ----------
    // llama.cpp GBNF: intent is an enum of the 81 ids + unknown,
    // slots is a flat string map, confidence a 0-1 decimal.
    static String grammar(Context ctx) {
        StringBuilder sb = new StringBuilder();
        sb.append("root ::= \"{\\\"intent\\\":\\\"\" intent \"\\\",\\\"slots\\\":\" slots"
                + " \",\\\"confidence\\\":\" conf \"}\"\n");
        sb.append("intent ::= ");
        List<Label> ls = labels(ctx);
        for (int i = 0; i < ls.size(); i++) {
            if (i > 0) sb.append(" | ");
            sb.append('"').append(ls.get(i).id).append('"');
        }
        sb.append(" | \"unknown\"\n");
        sb.append("slots ::= \"{\" (pair (\",\" pair)*)? \"}\"\n");
        sb.append("pair ::= \"\\\"\" key \"\\\":\\\"\" val \"\\\"\"\n");
        sb.append("key ::= \"who\" | \"content\" | \"app\" | \"amount\""
                + " | \"time\" | \"query\" | \"target\"\n");
        sb.append("val ::= [^\"\\\\]{0,60}\n");
        sb.append("conf ::= \"0\" (\".\" [0-9]{1,2})? | \"1\" (\".0\"?)?\n");
        return sb.toString();
    }

    // ---------- prompt (few-shot) ----------
    static String prompt(Context ctx, String text) {
        StringBuilder sb = new StringBuilder();
        sb.append("<|im_start|>system\n");
        sb.append("你是手机指令意图分类器。把用户一句话归到下面 81 个意图之一，"
                + "抽取槽位，只输出 JSON。拿不准输出 unknown。"
                + "涉及发送/支付/删除/通话也要如实分类，确认由系统做。\n");
        for (Label l : labels(ctx))
            sb.append(l.id).append(' ').append(l.cat).append(' ')
              .append(l.example).append('\n');
        sb.append("示例：\n");
        sb.append("用户：跟媳妇说一声我晚点到家 -> "
                + "{\"intent\":\"i01\",\"slots\":{\"who\":\"媳妇\",\"content\":\"我晚点到家\"},\"confidence\":0.92}\n");
        sb.append("用户：把抖音打开 -> "
                + "{\"intent\":\"i13\",\"slots\":{\"app\":\"抖音\"},\"confidence\":0.95}\n");
        sb.append("用户：今天心情不错 -> "
                + "{\"intent\":\"unknown\",\"slots\":{},\"confidence\":0.30}\n");
        // Correction few-shot: latest user corrections steer the model
        // without retraining (dynamic-commands design).
        JSONArray corr = corrections(ctx);
        int from = Math.max(0, corr.length() - 8);
        for (int i = from; i < corr.length(); i++) {
            JSONObject c = corr.optJSONObject(i);
            if (c == null) continue;
            sb.append("用户：").append(c.optString("text")).append(" -> {\"intent\":\"")
              .append(c.optString("intent")).append("\",\"slots\":{},\"confidence\":0.95}\n");
        }
        sb.append("<|im_end|>\n<|im_start|>user\n").append(text)
          .append("<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n");
        return sb.toString();
    }

    // ---------- result parsing / validation ----------
    static final class Result {
        String intent;
        JSONObject slots;
        double confidence;
    }

    static Result parse(Context ctx, String raw) {
        if (raw == null) return null;
        int a = raw.indexOf('{'), b = raw.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try {
            JSONObject o = new JSONObject(raw.substring(a, b + 1));
            Result r = new Result();
            r.intent = o.optString("intent", "unknown");
            r.slots = o.optJSONObject("slots");
            if (r.slots == null) r.slots = new JSONObject();
            r.confidence = o.optDouble("confidence", 0);
            if (!"unknown".equals(r.intent) && byId(ctx, r.intent) == null)
                return null;
            if (r.confidence < 0 || r.confidence > 1) return null;
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    // Canonical rephrase fed back through the normal pipeline.
    // Slots fill the example's placeholders where obvious; otherwise
    // the original text is reused for supported intents.
    static String canonical(Label l, Result r, String original) {
        String ex = l.example;
        String who = r.slots.optString("who");
        String content = r.slots.optString("content");
        String app = r.slots.optString("app");
        if (ex.contains("给媳妇发微信") && who.length() > 0 && content.length() > 0)
            return "给" + who + "发微信说" + content;
        if (ex.startsWith("打开") && app.length() > 0) return "打开" + app;
        if (ex.contains("X") && r.slots.optString("target").length() > 0)
            return ex.replace("X", r.slots.optString("target"));
        return original;
    }

    // ---------- model file / download ----------
    static File modelFile(Context ctx) {
        return new File(ctx.getFilesDir(), "models/" + MODEL_NAME);
    }

    static boolean modelReady(Context ctx) {
        File f = modelFile(ctx);
        return f.isFile() && f.length() == MODEL_SIZE
                && prefs(ctx).getBoolean("modelVerified", false);
    }

    static String status(Context ctx) {
        File f = modelFile(ctx);
        if (modelReady(ctx))
            return "模型已就绪（1.11GB，校验通过）"
                    + (LlamaBridge.available() ? "，推理库已加载"
                                               : "，推理库未打包（待原生构建）");
        if (f.isFile() && f.length() > 0)
            return "模型已下载 " + (f.length() * 100 / MODEL_SIZE)
                    + "%，可断点续传";
        return "模型未下载（按需下载约 1.11GB，不占安装包）";
    }

    interface Progress { void on(long done, long total, String msg); }

    // Blocking; call on a background thread. Resume + SHA-256 verify.
    static String download(Context ctx, Progress p) {
        File f = modelFile(ctx);
        try {
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            long have = f.isFile() ? f.length() : 0;
            if (have > MODEL_SIZE) { f.delete(); have = 0; }
            long free = dir == null ? 0 : dir.getUsableSpace();
            if (free < (MODEL_SIZE - have) + 200L * 1024 * 1024)
                return "存储空间不足，需要约 "
                        + ((MODEL_SIZE - have) / 1024 / 1024 + 200) + "MB";
            if (have < MODEL_SIZE) {
                String lastErr = "";
                boolean complete = false;
                for (String url : MODEL_URLS) {
                    try {
                        have = f.isFile() ? f.length() : 0;
                        if (have >= MODEL_SIZE) { complete = true; break; }
                        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                        c.setConnectTimeout(30000); c.setReadTimeout(60000);
                        c.setRequestProperty("User-Agent", "Mozilla/5.0");
                        if (have > 0) c.setRequestProperty("Range", "bytes=" + have + "-");
                        int code = c.getResponseCode();
                        if (code != 200 && code != 206) { lastErr = "http " + code; continue; }
                        if (code == 200 && have > 0) have = 0;
                        InputStream is = c.getInputStream();
                        OutputStream os = new FileOutputStream(f, have > 0);
                        byte[] buf = new byte[65536]; long done = have, last = 0; int n;
                        while ((n = is.read(buf)) > 0) {
                            os.write(buf, 0, n); done += n;
                            if (p != null && done - last > 8L * 1024 * 1024) { last = done; p.on(done, MODEL_SIZE, null); }
                        }
                        os.close(); is.close();
                        if (done == MODEL_SIZE) { complete = true; break; }
                        lastErr = "done " + (done * 100 / MODEL_SIZE) + "%";
                    } catch (Exception e) { lastErr = String.valueOf(e.getMessage()); }
                }
                if (!complete) return "download interrupted (" + lastErr + "), retry resumes from mirror";
            }
            if (p != null) p.on(MODEL_SIZE, MODEL_SIZE, "校验中");
            String sha = sha256(f);
            if (!MODEL_SHA256.equals(sha)) {
                prefs(ctx).edit().putBoolean("modelVerified", false).apply();
                return "校验失败（SHA-256 不符），已保留文件，可删除重下";
            }
            prefs(ctx).edit().putBoolean("modelVerified", true).apply();
            return "模型下载完成，SHA-256 校验通过";
        } catch (Exception e) {
            return "下载中断：" + e.getMessage() + "，再点一次续传";
        }
    }

    static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        InputStream is = new FileInputStream(f);
        byte[] buf = new byte[65536];
        int n;
        while ((n = is.read(buf)) > 0) md.update(buf, 0, n);
        is.close();
        StringBuilder sb = new StringBuilder();
        for (byte x : md.digest()) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    static void deleteModel(Context ctx) {
        File f = modelFile(ctx);
        if (f.exists()) f.delete();
        prefs(ctx).edit().putBoolean("modelVerified", false).apply();
    }

    // ---------- inference ----------
    private static long handle;

    static synchronized Result classify(Context ctx, String text) {
        if (!modelReady(ctx) || !LlamaBridge.available()) return null;
        try {
            if (handle == 0) {
                int threads = Math.max(2,
                        Runtime.getRuntime().availableProcessors() / 2);
                handle = LlamaBridge.nativeLoad(
                        modelFile(ctx).getAbsolutePath(), 4096, threads);
                if (handle == 0) return null;
            }
            String raw = LlamaBridge.nativeComplete(handle,
                    prompt(ctx, text), grammar(ctx), 128, 0.1f);
            Result r = parse(ctx, raw);
            recordStat(ctx, r != null && !"unknown".equals(r.intent)
                    && r.confidence >= CONF_THRESHOLD);
            return r;
        } catch (Throwable t) {
            return null;
        }
    }

    static synchronized void release() {
        if (handle != 0 && LlamaBridge.available()) {
            try { LlamaBridge.nativeFree(handle); } catch (Throwable t) { }
            handle = 0;
        }
    }

    // ---------- corrections + stats (LoRA data accumulation) ----------
    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("qwen", Context.MODE_PRIVATE);
    }

    static JSONArray corrections(Context ctx) {
        try {
            return new JSONArray(prefs(ctx).getString("corrections", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    // Called when the user corrects a Qwen routing decision; stored
    // as few-shot + future LoRA training data. Cap 500 entries.
    static void addCorrection(Context ctx, String text, String intentId) {
        try {
            JSONArray arr = corrections(ctx);
            JSONObject o = new JSONObject();
            o.put("text", text);
            o.put("intent", intentId);
            o.put("ts", System.currentTimeMillis());
            arr.put(o);
            while (arr.length() > 500) arr.remove(0);
            prefs(ctx).edit().putString("corrections", arr.toString()).apply();
        } catch (Exception e) { }
    }

    static void recordStat(Context ctx, boolean hit) {
        SharedPreferences p = prefs(ctx);
        p.edit().putInt("statTotal", p.getInt("statTotal", 0) + 1)
                .putInt("statHit", p.getInt("statHit", 0) + (hit ? 1 : 0))
                .apply();
    }

    static String stats(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int total = p.getInt("statTotal", 0), hit = p.getInt("statHit", 0);
        return "Qwen 意图统计：共 " + total + " 次，命中 " + hit + " 次"
                + (total > 0 ? "（" + (hit * 100 / total) + "%）" : "")
                + "；纠正样本 " + corrections(ctx).length() + " 条";
    }
}
