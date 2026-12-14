package com.jj.musechat;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

// Shared helpers (dedupe: HTTP + stream reading were copied in
// ChatActivity / NotifyService / ChatSettingsActivity).
final class Util {
    private Util() { }

    static byte[] readBytes(InputStream is) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
        is.close();
        return out.toByteArray();
    }

    static String readAll(InputStream is) throws Exception {
        return new String(readBytes(is), "UTF-8");
    }

    private static HttpURLConnection open(String url, int timeoutMs, String bearer) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        if (bearer != null && bearer.length() > 0)
            c.setRequestProperty("Authorization", "Bearer " + bearer);
        return c;
    }

    static String getString(String url, int timeoutMs, String bearer) throws Exception {
        HttpURLConnection c = open(url, timeoutMs, bearer);
        int code = c.getResponseCode();
        InputStream is = code >= 300 ? c.getErrorStream() : c.getInputStream();
        String body = is == null ? "" : readAll(is);
        if (code >= 300) throw new Exception("http " + code + " " + body);
        return body;
    }

    static JSONObject getJson(String url, int timeoutMs) throws Exception {
        return new JSONObject(getString(url, timeoutMs, null));
    }

    static JSONObject postJson(String url, JSONObject body, int timeoutMs, String bearer) throws Exception {
        HttpURLConnection c = open(url, timeoutMs, bearer);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("content-type", "application/json");
        OutputStream os = c.getOutputStream();
        os.write(body.toString().getBytes("UTF-8"));
        os.close();
        int code = c.getResponseCode();
        InputStream is = code >= 300 ? c.getErrorStream() : c.getInputStream();
        String resp = is == null ? "" : readAll(is);
        if (code >= 300) throw new Exception("http " + code + " " + resp);
        return resp.trim().length() == 0 ? new JSONObject() : new JSONObject(resp);
    }
}
