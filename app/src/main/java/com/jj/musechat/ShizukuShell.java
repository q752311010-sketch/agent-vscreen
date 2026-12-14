package com.jj.musechat;

import com.kilon.agentvscreen.host.Privileged;
import com.kilon.agentvscreen.host.ShizukuManager;

// UI/permission dedup (2026-12-14): the chat layer no longer keeps its own
// Shizuku binder (its provider was never registered, so status always read
// "not connected" while Shizuku/Stellar were running). All privilege state
// and shell execution delegate to the base app's single Privileged backend
// (Shizuku/Stellar/Sui/Root as chosen there) — one permission, one source.
public class ShizukuShell {
    public static boolean binderAlive() {
        try {
            Privileged.INSTANCE.refresh();
            ShizukuManager.State s = Privileged.INSTANCE.getSnapshot().getValue().getState();
            return s == ShizukuManager.State.READY || s == ShizukuManager.State.NEED_PERMISSION;
        } catch (Exception e) { return false; }
    }
    public static boolean granted() {
        try { Privileged.INSTANCE.refresh(); return Privileged.INSTANCE.isReady(); }
        catch (Exception e) { return false; }
    }
    public static int serverUid() {
        try { return ShizukuManager.INSTANCE.getSnapshot().getValue().getUid(); }
        catch (Exception e) { return -999; }
    }
    public static String providerName() {
        try { return Privileged.INSTANCE.name(); } catch (Exception e) { return "Shizuku"; }
    }
    public static String statusText() {
        try {
            Privileged.INSTANCE.refresh();
            Privileged.Snapshot s = Privileged.INSTANCE.getSnapshot().getValue();
            String label = s.getLabel();
            return (label != null && label.length() > 0 ? label : providerName())
                + " · " + s.getState().name();
        } catch (Exception e) { return "未知"; }
    }
    /** Permission is requested only in the base app's setup flow; here we just refresh. */
    public static boolean requestPermission(int requestCode) {
        try { Privileged.INSTANCE.refresh(); return Privileged.INSTANCE.isReady(); }
        catch (Exception e) { return false; }
    }
    public static String exec(String command, long timeoutMs) {
        try {
            if (!granted()) return "执行失败：" + Privileged.INSTANCE.notReadyHint()
                + "（在左侧设置→连接与权限里完成一次授权即可，聊天层不再重复申请）";
            ShizukuManager.ProcessResult r = Privileged.INSTANCE.runProcess(
                new String[]{"sh", "-c", command}, null, null, timeoutMs);
            StringBuilder sb = new StringBuilder();
            sb.append("exit=").append(r.getExitCode());
            String out = r.getStdout() == null ? "" : r.getStdout().trim();
            String err = r.getStderr() == null ? "" : r.getStderr().trim();
            if (out.length() > 0) sb.append("\n").append(out);
            if (err.length() > 0) sb.append("\n[stderr] ").append(err);
            String s = sb.toString();
            return s.length() > 3000 ? s.substring(0, 3000) : s;
        } catch (Exception e) { return "执行失败：" + e.getMessage(); }
    }
}
