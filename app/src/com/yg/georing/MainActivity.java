package com.yg.georing;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_WRITE_STORAGE = 1002;
    private PendingSave pendingSave;

    private static class PendingSave {
        byte[] data;
        String filename;
        PendingSave(byte[] d, String f) { data = d; filename = f; }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor("#F6F4EF"));
        w.setNavigationBarColor(Color.WHITE);
        // Light status bar icons (API 26+)
        if (Build.VERSION.SDK_INT >= 26) {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#F6F4EF"));
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        // WebView itself never contacts remote servers: only https://tile.local is intercepted locally in Java
        s.setBlockNetworkLoads(false);
        s.setBlockNetworkImage(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !"file".equals(request.getUrl().getScheme());
            }
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if ("https".equals(u.getScheme()) && "tile.local".equals(u.getHost())) {
                    try {
                        // path like /15/26996/12456.png
                        String path = u.getPath();
                        if (path != null && path.endsWith(".png")) {
                            String[] seg = path.substring(1, path.length() - 4).split("/");
                            if (seg.length == 3) {
                                int z = Integer.parseInt(seg[0]), tx = Integer.parseInt(seg[1]), ty = Integer.parseInt(seg[2]);
                                byte[] png = loadTile(z, tx, ty);
                                if (png != null) {
                                    Map<String, String> headers = new HashMap<>();
                                    headers.put("Access-Control-Allow-Origin", "*");
                                    headers.put("Cache-Control", "max-age=86400");
                                    return new WebResourceResponse("image/png", null, 200, "OK", headers, new ByteArrayInputStream(png));
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                    return new WebResourceResponse("image/png", null, 204, "No Content", new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
                }
                if ("file".equals(u.getScheme())) return null;
                return new WebResourceResponse("text/plain", "utf-8", 403, "Blocked", new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType(params.getAcceptTypes() != null && params.getAcceptTypes().length > 0
                        ? params.getAcceptTypes()[0] : "*/*");
                try {
                    startActivityForResult(Intent.createChooser(intent, "选择本地文件"), REQ_FILE_CHOOSER);
                } catch (Exception e) {
                    fileCallback = null;
                    Toast.makeText(MainActivity.this, "没找到文件选择器", Toast.LENGTH_SHORT).show();
                }
                return true;
            }
        });

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER) {
            if (fileCallback != null) {
                if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                    fileCallback.onReceiveValue(new Uri[]{data.getData()});
                } else {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = null;
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (webView == null) { super.onBackPressed(); return; }
        webView.evaluateJavascript(
            "(function(){var o=document.querySelector('.sheet-mask.open');if(o){o.classList.remove('open');return 'closed';}" +
            "var b=document.getElementById('mapBanner');if(b&&b.classList.contains('show')){if(window.cancelPick)cancelPick();return 'closed';}return 'exit';})()",
            new ValueCallback<String>() { public void onReceiveValue(String val) { if (val == null || val.contains("exit")) MainActivity.super.onBackPressed(); } });
    }

    private void writeToAlbum(byte[] bytes, String filename) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = getContentResolver();
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, filename);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/圆心定位");
            cv.put(MediaStore.Images.Media.IS_PENDING, 1);
            Uri uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new Exception("MediaStore insert failed");
            OutputStream os = cr.openOutputStream(uri);
            os.write(bytes);
            os.close();
            cv.clear();
            cv.put(MediaStore.Images.Media.IS_PENDING, 0);
            cr.update(uri, cv, null, null);
            postToast("已保存到相册：Pictures/圆心定位");
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "圆心定位");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, filename);
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(bytes); fos.close();
            // notify media scanner
            Intent scan = new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(f));
            sendBroadcast(scan);
            postToast("已保存图片：" + f.getAbsolutePath());
        }
    }

    private void writeToShared(byte[] bytes, String filename) throws Exception {
        File dir = new File(getCacheDir(), "shared");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, filename);
        FileOutputStream fos = new FileOutputStream(f);
        fos.write(bytes); fos.close();

        Uri uri = new Uri.Builder().scheme("content")
                .authority("com.yg.georing.localshare").path("shared/" + filename).build();

        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("image/png");
        share.putExtra(Intent.EXTRA_STREAM, uri);
        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        Intent chooser = Intent.createChooser(share, "分享位置圈定结果图");
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(chooser);
        runOnUiThread(new Runnable() { public void run() { webView.evaluateJavascript("window.onImageShared && window.onImageShared()", null); } });
    }

    private void postToast(String msg) {
        runOnUiThread(new Runnable() { public void run() {
            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
            String js = "window.onImageSaved && window.onImageSaved(" + JSONObject.quote(msg) + ")";
            webView.evaluateJavascript(js, null);
        } });
    }

    private String quoteJs(String s) {
        return "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'";
    }


    private final ExecutorService netPool = Executors.newFixedThreadPool(6);
    private final java.util.Set<String> tileInFlight = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** Fetch AMap raster tile (GCJ-02 Web Mercator), cache on disk. */
    private byte[] loadTile(int z, int x, int y) throws Exception {
        File dir = new File(getCacheDir(), "tiles/" + z);
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, x + "_" + y + ".png");
        if (f.isFile() && f.length() > 100) {
            return readAll(new java.io.FileInputStream(f));
        }
        // avoid stampeding duplicates
        String url = "https://webrd0" + (1 + Math.floorMod(x + y, 4)) + ".is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=7&x=" + x + "&y=" + y + "&z=" + z;
        byte[] bytes = Net.downloadBytes(url, "https://www.amap.com/", 1024 * 1024);
        try {
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(bytes); fos.close();
        } catch (Throwable ignored) {}
        return bytes;
    }
    private byte[] readAll(InputStream is) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int r;
        while ((r = is.read(buf)) > 0) bo.write(buf, 0, r);
        is.close(); return bo.toByteArray();
    }

    private void runHttp(final String id, final String url, final String method, final String body, final String headersJson) {
        netPool.execute(new Runnable() {
            public void run() {
                String res;
                try {
                    JSONObject h = (headersJson == null || headersJson.isEmpty()) ? null : new JSONObject(headersJson);
                    res = Net.request(url, method, h, body, 18000);
                } catch (Throwable t) {
                    res = "{\"ok\":false,\"error\":\"bad_headers\"}";
                }
                final String js = "window.__netDone && window.__netDone(" + JSONObject.quote(id) + "," + JSONObject.quote(res) + ");";
                webView.post(new Runnable() { public void run() { webView.evaluateJavascript(js, null); } });
            }
        });
    }

    public class AndroidBridge {
        @JavascriptInterface
        public void httpGet(String id, String url, String headersJson) {
            runHttp(id, url, "GET", null, headersJson);
        }

        @JavascriptInterface
        public void httpPost(String id, String url, String body, String headersJson) {
            runHttp(id, url, "POST", body, headersJson);
        }

        @JavascriptInterface
        public void toast(String msg) { postToast(msg); }
        @JavascriptInterface
        public void saveImage(String base64, String filename) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                    pendingSave = new PendingSave(bytes, filename);
                    requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_WRITE_STORAGE);
                    return;
                }
                writeToAlbum(bytes, filename);
            } catch (Exception e) {
                postToast("保存失败：" + e.getMessage());
            }
        }

        @JavascriptInterface
        public void shareImage(String base64, String filename) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                writeToShared(bytes, filename);
            } catch (Exception e) {
                postToast("分享失败：" + e.getMessage());
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_WRITE_STORAGE && pendingSave != null) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                try { writeToAlbum(pendingSave.data, pendingSave.filename); }
                catch (Exception e) { postToast("保存失败：" + e.getMessage()); }
            } else {
                postToast("未授予存储权限，无法保存到相册");
            }
            pendingSave = null;
        }
    }
}
