package com.apex.quantum;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {

    private WebView webView;
    private String liveUrl;
    private String appHost = "";
    private long pausedAtMs = 0L;

    public class AndroidBridge {
        @JavascriptInterface
        public void showNotification(String title, String body) { postNative(title, body); }

        @JavascriptInterface
        public void syncAlerts(String json) {
            try {
                SharedPreferences sp = getSharedPreferences("apex_native", Context.MODE_PRIVATE);
                JSONArray fired = new JSONArray(sp.getString("fired", "[]"));
                JSONArray in = new JSONArray(json);
                boolean active = false;
                for (int i = 0; i < in.length(); i++) {
                    JSONObject a = in.getJSONObject(i);
                    for (int k = 0; k < fired.length(); k++) if (fired.getLong(k) == a.getLong("id")) a.put("triggered", true);
                    if (!a.optBoolean("triggered")) active = true;
                }
                sp.edit().putString("alerts", in.toString()).apply();
                Intent svc = new Intent(MainActivity.this, AlertService.class);
                if (active) { if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc); else startService(svc); }
                else stopService(svc);
            } catch (Exception ignored) {}
        }

        @JavascriptInterface
        public String popFired() {
            SharedPreferences sp = getSharedPreferences("apex_native", Context.MODE_PRIVATE);
            String f = sp.getString("fired", "[]");
            sp.edit().putString("fired", "[]").apply();
            return f;
        }

        @JavascriptInterface
        public boolean savePosterImage(String dataUrl, String filename) {
            try {
                String cleanBase64 = dataUrl;
                int commaIdx = dataUrl.indexOf(',');
                if (commaIdx != -1) {
                    cleanBase64 = dataUrl.substring(commaIdx + 1);
                }
                byte[] bytes = Base64.decode(cleanBase64, Base64.DEFAULT);
                String safeName = (filename == null || filename.isEmpty())
                        ? ("apex-poster-" + System.currentTimeMillis() + ".png")
                        : filename;

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Images.Media.DISPLAY_NAME, safeName);
                    values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                    values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/APEX_VIP");
                    ContentResolver resolver = getContentResolver();
                    Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) return false;
                    try (OutputStream out = resolver.openOutputStream(uri)) {
                        if (out == null) return false;
                        out.write(bytes);
                        out.flush();
                    }
                    return true;
                } else {
                    File dir = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "APEX_VIP");
                    if (!dir.exists()) dir.mkdirs();
                    File file = new File(dir, safeName);
                    try (FileOutputStream fos = new FileOutputStream(file)) {
                        fos.write(bytes);
                        fos.flush();
                    }
                    return true;
                }
            } catch (Exception e) {
                return false;
            }
        }
    }

    // v9.6: shared native notification entry point (JS -> AndroidBridge.showNotification)
    private void postNative(String title, String body) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel("apex_alerts", "Alerts", NotificationManager.IMPORTANCE_HIGH));
                b = new Notification.Builder(this, "apex_alerts");
            } else b = new Notification.Builder(this);
            b.setSmallIcon(getApplicationInfo().icon).setContentTitle(title).setContentText(body).setAutoCancel(true);
            nm.notify((int) (System.currentTimeMillis() % 100000), b.build());
        } catch (Exception ignored) {}
    }

    private boolean isNetworkAvailable() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Exception e) {
            return true;
        }
    }

    private String buildSilentFreshUrl(String baseUrl) {
        if (baseUrl == null || !baseUrl.startsWith("http")) return baseUrl;
        String sep = baseUrl.contains("?") ? "&" : "?";
        return baseUrl + sep + "_ota=" + System.currentTimeMillis();
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        liveUrl = BuildConfig.APP_URL;
        try {
            Uri parsed = Uri.parse(liveUrl);
            if (parsed.getHost() != null) {
                appHost = parsed.getHost().toLowerCase();
            }
        } catch (Exception ignored) {}

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#050811"));

        // 120Hz Hardware Acceleration + Smooth Native Scroll Feel
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false); // android_asset still loads
        settings.setAllowContentAccess(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);

        boolean online = isNetworkAvailable();
        if (online) {
            // Silent OTA Fresh Load: bypasses stale WebView HTTP & CDN cache on every app launch
            settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        } else {
            // Offline mode: use last silently-updated cached copy
            settings.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
        }

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return false;
                String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
                String host = uri.getHost() != null ? uri.getHost().toLowerCase() : "";

                if ("file".equals(scheme) || (!appHost.isEmpty() && host.equals(appHost))) {
                    return false;
                }

                // Open Binance, WhatsApp (wa.me), Telegram (t.me) directly in their native apps
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                    startActivity(intent);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && liveUrl.startsWith("http")) {
                    view.loadUrl("file:///android_asset/index.html");
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
                if (request.isForMainFrame() && errorResponse != null && errorResponse.getStatusCode() >= 400 && liveUrl.startsWith("http")) {
                    view.loadUrl("file:///android_asset/index.html");
                }
            }
        });

        webView.loadUrl(online ? buildSilentFreshUrl(liveUrl) : liveUrl);
    }

    @Override
    protected void onPause() {
        super.onPause();
        pausedAtMs = System.currentTimeMillis();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null && pausedAtMs > 0 && (System.currentTimeMillis() - pausedAtMs) > 120000 && isNetworkAvailable()) {
            webView.evaluateJavascript("window.checkForOTAUpdate && window.checkForOTAUpdate(false);", null);
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
