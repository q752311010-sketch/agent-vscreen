package com.jj.musechat;

import android.content.Context;

import com.kilon.agentvscreen.api.ApiServer;
import com.kilon.agentvscreen.cmd.Call;
import com.kilon.agentvscreen.cmd.NativeOffloadResult;
import com.kilon.agentvscreen.host.HostService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// M1 merge: the chat input layer and the Agent-VScreen executor now live
// in one app. Commands go straight to the in-process execution core
// (ApiServer.exec with a local Call identity) — no loopback HTTP, no
// token to fill. The external HTTP/MCP entry points stay for other
// agents, sharing the same core and permission table.
final class VScreenClient {
    static final String SESSION = "muse-tunnel";

    private VScreenClient() { }

    static final class Result {
        boolean ok;
        String code = "", next = "", text = "";
        int port = 0;
        String stepsText = "", notesText = "";
        JSONArray elements = null;
        JSONObject data = null;
        int screenW = 0, screenH = 0;
        String summary() {
            String s = (ok ? "副屏完成" : "副屏未完成");
            if (code.length() > 0) s += " [" + code + "]";
            if (next.length() > 0 && !"none".equals(next)) s += " 下一步:" + next;
            if (text.length() > 0) s += "\n" + (text.length() > 600 ? text.substring(0, 600) + "…" : text);
            return s;
        }
    }

    static boolean configured(Context ctx) { return true; }
    static String token(Context ctx) { return ""; }
    static int savedPort(Context ctx) { return 0; }
    static void save(Context ctx, String token, int port) { }

    static boolean isCall(String cmd) {
        return cmd != null && (cmd.contains("拨打") || cmd.contains("打电话")
                || cmd.contains("语音通话") || cmd.contains("视频通话")
                || cmd.contains("打视频") || cmd.contains("打语音"));
    }

    static boolean isPayment(String cmd) {
        return cmd != null && (cmd.contains("支付") || cmd.contains("转账")
                || cmd.contains("红包") || cmd.contains("付款") || cmd.contains("提现"));
    }

    static String health(Context ctx) {
        try {
            HostService.Companion.ensureServer(ctx.getApplicationContext());
            return "内部直连·就绪（同进程执行核心，无需令牌）";
        } catch (Exception e) {
            return "内部直连异常：" + e.getMessage();
        }
    }

    static Result run(Context ctx, String cmd) {
        Result r = new Result();
        if (isCall(cmd)) {
            r.code = "CALL_MAIN_SCREEN"; r.next = "user_on_phone";
            r.text = "拨打电话/微信语音/微信视频通话只在主屏操作，不走副屏。";
            return r;
        }
        if (isPayment(cmd)) {
            r.code = "PAYMENT_BLOCKED"; r.next = "user_on_phone";
            r.text = "支付/转账/红包不走副屏，请在主屏确认操作。";
            return r;
        }
        try {
            final ApiServer server = HostService.Companion.ensureServer(ctx.getApplicationContext());
            final List<String> argv = ApiServer.Companion.splitCommand(cmd == null ? "" : cmd);
            if (argv.isEmpty()) {
                r.code = "INVALID_ARGS"; r.next = "fix_command"; r.text = "空命令";
                return r;
            }
            Set<String> scopes = new HashSet<String>();
            scopes.add("look"); scopes.add("operate"); scopes.add("system");
            Call call = new Call(SESSION, "muse-tunnel", "指令输入", scopes, null,
                    UUID.randomUUID().toString(), null, 0L,
                    com.kilon.agentvscreen.api.Abilities.Via.HTTP, Call.Source.LOCAL, null);
            NativeOffloadResult res = Call.Companion.with(call,
                    () -> server.exec(argv, SESSION));
            r.ok = res.getExitCode() == 0;
            r.code = res.getCodeOrDefault();
            r.text = res.getOutput() == null ? "" : res.getOutput();
            JSONObject data = res.getData();
            r.data = data;
            if (data != null) {
                r.next = data.optString("next", "");
                JSONArray steps = data.optJSONArray("steps");
                if (steps != null) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < steps.length(); i++) {
                        JSONObject st = steps.optJSONObject(i);
                        if (st == null) continue;
                        if (sb.length() > 0) sb.append("; ");
                        sb.append(st.optString("step")).append("=")
                          .append(st.optString("status"));
                        String sc = st.optString("code");
                        if (sc.length() > 0) sb.append("[").append(sc).append("]");
                    }
                    r.stepsText = sb.toString();
                }
                JSONObject screen = data.optJSONObject("screen");
                if (screen != null) {
                    r.screenW = screen.optInt("width", 0);
                    r.screenH = screen.optInt("height", 0);
                    r.elements = screen.optJSONArray("elements");
                }
                JSONArray notes = data.optJSONArray("notes");
                if (notes != null) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < notes.length(); i++) {
                        JSONObject n = notes.optJSONObject(i);
                        if (n == null) continue;
                        if (sb.length() > 0) sb.append("; ");
                        sb.append(n.optString("code"));
                    }
                    r.notesText = sb.toString();
                }
            }
            return r;
        } catch (Exception e) {
            r.code = "INTERNAL_ERROR"; r.next = "retry_later";
            r.text = "副屏内部执行异常：" + e;
            return r;
        }
    }

    static Result act(Context ctx, String... steps) {
        StringBuilder sb = new StringBuilder();
        for (String st : steps) {
            if (st == null || st.trim().length() == 0) continue;
            if (sb.length() > 0) sb.append("; ");
            sb.append(st.trim());
        }
        String inner = sb.toString().replace("\\", "\\\\").replace("\"", "\\\"");
        return run(ctx, "act \"" + inner + "\"");
    }

    static Result look(Context ctx) { return run(ctx, "look"); }

    static Result spots(Context ctx) { return run(ctx, "spots"); }

    // Quote one argument for the command splitter (teach/note/ask/...).
    static String quote(String s) {
        return "\"" + (s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"")) + "\"";
    }
}
