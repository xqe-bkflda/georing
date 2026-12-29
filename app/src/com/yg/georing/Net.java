package com.yg.georing;

import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;
import java.util.zip.GZIPInputStream;

/** Blocking HTTP helper used by the JS bridge (no WebView network needed). */
public final class Net {

    public static final String UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) "
      + "Chrome/126.0.0.0 Mobile Safari/537.36";

    private Net() {}

    public static String request(String url, String method, JSONObject headers, String body, int timeoutMs) {
        HttpURLConnection c = null;
        try {
            URL u = new URL(url);
            c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod(method == null || method.isEmpty() ? "GET" : method);
            c.setConnectTimeout(timeoutMs);
            c.setReadTimeout(timeoutMs);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
            c.setRequestProperty("Accept", "*/*");
            c.setRequestProperty("Accept-Encoding", "gzip");
            if (headers != null) {
                Iterator<String> it = headers.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    String v = headers.optString(k, "");
                    if ("Host".equalsIgnoreCase(k) || "Content-Length".equalsIgnoreCase(k)) continue;
                    c.setRequestProperty(k, v);
                }
            }
            if (body != null && !body.isEmpty()) {
                c.setDoOutput(true);
                byte[] raw = body.getBytes("UTF-8");
                c.setRequestProperty("Content-Type",
                        c.getRequestProperty("Content-Type") != null ? c.getRequestProperty("Content-Type") : "application/json; charset=utf-8");
                OutputStream os = c.getOutputStream();
                os.write(raw);
                os.flush();
                os.close();
            }
            int code = c.getResponseCode();
            InputStream is;
            try {
                is = c.getInputStream();
            } catch (Throwable t) {
                is = c.getErrorStream();
            }
            if (is == null) {
                JSONObject o = new JSONObject();
                o.put("status", code);
                o.put("body", "");
                o.put("ok", code >= 200 && code < 400);
                return o.toString();
            }
            if ("gzip".equalsIgnoreCase(c.getContentEncoding())) is = new GZIPInputStream(is);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r;
            int total = 0;
            while ((r = is.read(buf)) > 0) {
                total += r;
                if (total > 8 * 1024 * 1024) break;
                bo.write(buf, 0, r);
            }
            is.close();
            String text = new String(bo.toByteArray(), "UTF-8");
            JSONObject o = new JSONObject();
            o.put("status", code);
            o.put("ok", code >= 200 && code < 400);
            o.put("body", text);
            return o.toString();
        } catch (Throwable t) {
            try {
                JSONObject o = new JSONObject();
                o.put("status", 0);
                o.put("ok", false);
                o.put("error", String.valueOf(t.getClass().getSimpleName()) + ": " + t.getMessage());
                return o.toString();
            } catch (Throwable ignored) {
                return "{\"ok\":false,\"error\":\"io\"}";
            }
        } finally {
            if (c != null) c.disconnect();
        }
    }

    public static byte[] downloadBytes(String url, String referer, int maxBytes) throws Exception {
        HttpURLConnection c = null;
        try {
            URL u = new URL(url);
            c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(12000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "image/webp,image/apng,image/*,*/*;q=0.8");
            if (referer != null && !referer.isEmpty()) c.setRequestProperty("Referer", referer);
            int code = c.getResponseCode();
            if (code < 200 || code >= 400) throw new Exception("HTTP " + code);
            InputStream is = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r, total = 0;
            while ((r = is.read(buf)) > 0) {
                total += r;
                if (total > maxBytes) { is.close(); throw new Exception("too large"); }
                bo.write(buf, 0, r);
            }
            is.close();
            return bo.toByteArray();
        } finally {
            if (c != null) c.disconnect();
        }
    }

    public static String bytesToPngDataUrl(byte[] raw) {
        return "data:image/png;base64," + Base64.encodeToString(raw, Base64.NO_WRAP);
    }
}
