package net.al3arabi.flash2chat;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    private static final int REQ_MIC = 11, REQ_FILE = 12, REQ_BOOT = 13;
    static volatile boolean foreground = false;
    private WebView web;
    private PermissionRequest pendingPerm;
    private ValueCallback<Uri[]> fileCb;
    private final String home = BuildConfig.APP_URL;
    private final String host = Uri.parse(BuildConfig.APP_URL).getHost();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // إبقاء الشاشة مضاءة أثناء الدردشة
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setLoadWithOverviewMode(true);
        s.setUserAgentString(s.getUserAgentString() + " Flash2ChatApp/1.0");
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);
        web.setBackgroundColor(Color.parseColor("#0F172A"));

        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (host.equalsIgnoreCase(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) showOffline();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(final PermissionRequest req) {
                runOnUiThread(() -> {
                    if (!host.equalsIgnoreCase(req.getOrigin().getHost())) { req.deny(); return; }
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        req.grant(req.getResources());
                    } else {
                        pendingPerm = req;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
                    }
                });
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try { startActivityForResult(p.createIntent(), REQ_FILE); }
                catch (Exception e) { fileCb = null; return false; }
                return true;
            }
        });

        web.setDownloadListener((url, ua, cd, mime, len) -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) { }
        });

        web.addJavascriptInterface(new Object() {
            @JavascriptInterface public void notify(String title, String body, boolean silent) {
                if (!foreground) Notifier.show(MainActivity.this, title, body, silent);
            }
            @JavascriptInterface public void askPermissions() { runOnUiThread(() -> askAll()); }
            @JavascriptInterface public boolean isApp() { return true; }
            @JavascriptInterface public String pushToken() { return getSharedPreferences("f2c", MODE_PRIVATE).getString("token", ""); }
        }, "F2CApp");

        if (b != null) web.restoreState(b); else web.loadUrl(home);
        askAll();
    }

    /** أذونات: المايك + الإشعارات + استثناء توفير البطارية، ثم تشغيل خدمة الخلفية */
    private void askAll() {
        java.util.ArrayList<String> need = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) need.add("android.permission.POST_NOTIFICATIONS");
        if (!need.isEmpty()) { requestPermissions(need.toArray(new String[0]), REQ_BOOT); return; }
        startBg();
        fetchToken();
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
            }
        } catch (Exception e) { }
    }

    /** رمز Firebase: يُحفظ ويُرسل للصفحة لتسجّله على الخادم */
    private void fetchToken() {
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken().addOnSuccessListener(t -> {
                if (t == null) return;
                getSharedPreferences("f2c", MODE_PRIVATE).edit().putString("token", t).apply();
                if (t.matches("[A-Za-z0-9:_\\-.]+")) web.evaluateJavascript("window.f2cToken&&f2cToken('" + t + "')", null);
            });
        } catch (Throwable e) { /* Firebase غير مضبوط */ }
    }

    private void startBg() {
        try {
            Intent i = new Intent(this, BgService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        } catch (Exception e) { }
    }

    @Override protected void onResume() { super.onResume(); foreground = true; Notifier.clear(this); web.onResume(); web.resumeTimers(); }
    @Override protected void onPause() { super.onPause(); foreground = false; web.resumeTimers(); } // لا نوقف الصفحة: يستمر الصوت والاستطلاع

    private void showOffline() {
        String html = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>"
            + "<body style='margin:0;background:#0F172A;color:#fff;font-family:sans-serif;display:flex;"
            + "align-items:center;justify-content:center;height:100vh;text-align:center;direction:rtl'>"
            + "<div><div style='font-size:54px'>📡</div><h2>لا يوجد اتصال بالإنترنت</h2>"
            + "<p style='opacity:.7'>تأكد من الشبكة ثم أعد المحاولة</p>"
            + "<button onclick=\"location.href='" + home + "'\" style='background:#2563EB;color:#fff;border:0;"
            + "padding:14px 36px;border-radius:14px;font-size:18px'>إعادة المحاولة</button></div></body></html>";
        web.loadDataWithBaseURL(home, html, "text/html", "utf-8", null);
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == REQ_BOOT) { askAll(); return; }
        if (code == REQ_MIC && pendingPerm != null) {
            if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) pendingPerm.grant(pendingPerm.getResources());
            else pendingPerm.deny();
            pendingPerm = null;
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_FILE && fileCb != null) {
            fileCb.onReceiveValue(res == RESULT_OK && data != null ? WebChromeClient.FileChooserParams.parseResult(res, data) : null);
            fileCb = null;
        }
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }
    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override protected void onDestroy() { if (web != null) web.destroy(); super.onDestroy(); }
}
