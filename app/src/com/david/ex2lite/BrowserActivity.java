package com.david.ex2lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Locale;

/** Navegador sencillo (WebView). Si lo que descargas es un APK, te ofrece instalarlo. */
public final class BrowserActivity extends Activity implements BrowserHost {
    private static final String HOME = "https://www.google.com";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private LinearLayout main;
    private WebView web;
    private EditText urlBox;
    private ProgressBar bar;
    private View custom;
    private WebChromeClient.CustomViewCallback customCb;
    private int accent;
    private boolean downloading;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int theme = Prefs.get(this).getInt(Prefs.THEME, 1);
        accent = theme == 2 ? 0xFFFFD400 : theme == 1 ? 0xFF19E6FF : 0xFFFF8000;

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF07080A);
        main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        root.addView(main, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        try {
            web = new WebView(this);
        } catch (Throwable t) {
            TextView e = label("Este equipo no tiene WebView, no se puede abrir el navegador.", 18, Color.WHITE);
            e.setGravity(Gravity.CENTER);
            main.addView(e, new LinearLayout.LayoutParams(-1, -1));
            return;
        }

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(10), dp(8), dp(10), dp(8));
        top.setBackgroundColor(0xFF111317);

        top.addView(btn("◀", v -> { if (web.canGoBack()) web.goBack(); }), bw());
        top.addView(btn("▶", v -> { if (web.canGoForward()) web.goForward(); }), bw());
        top.addView(btn("↻", v -> web.reload()), bw());
        top.addView(btn("⌂", v -> web.loadUrl(HOME)), bw());

        urlBox = new EditText(this);
        urlBox.setSingleLine(true);
        urlBox.setTextColor(Color.WHITE);
        urlBox.setHintTextColor(0xFF7A7F88);
        urlBox.setHint("Escribe una dirección o busca");
        urlBox.setTextSize(15);
        urlBox.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        urlBox.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlBox.setPadding(dp(14), 0, dp(14), 0);
        urlBox.setBackground(shape(0x33FFFFFF, 12));
        urlBox.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_GO || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { go(); return true; }
            return false;
        });
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0, dp(46), 1);
        ulp.leftMargin = dp(6);
        ulp.rightMargin = dp(6);
        top.addView(urlBox, ulp);

        top.addView(btn("IR", v -> go()), bw());
        top.addView(btn("✕", v -> finish()), bw());
        main.addView(top, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.getProgressDrawable().setColorFilter(accent, android.graphics.PorterDuff.Mode.SRC_IN);
        bar.setVisibility(View.GONE);
        main.addView(bar, new LinearLayout.LayoutParams(-1, dp(3)));

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setWebViewClient(new BrowserClient(this));
        web.setWebChromeClient(new BrowserChrome(this));
        web.setDownloadListener((u, ua, cd, mime, len) -> download(u, ua, cd, mime));
        main.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));

        Uri d = getIntent() != null ? getIntent().getData() : null;
        web.loadUrl(d != null ? d.toString() : HOME);
    }

    // ------------------------------------------------------------ navegación

    private void go() {
        String t = urlBox.getText().toString().trim();
        if (t.isEmpty()) return;
        String u;
        if (t.startsWith("http://") || t.startsWith("https://")) u = t;
        else if (t.contains(" ") || !t.contains(".")) {
            try { u = "https://www.google.com/search?q=" + URLEncoder.encode(t, "UTF-8"); }
            catch (Exception e) { u = HOME; }
        } else u = "https://" + t;
        web.loadUrl(u);
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(urlBox.getWindowToken(), 0);
        web.requestFocus();
    }

    @Override public void onUrl(String url) { if (urlBox != null && !urlBox.hasFocus()) urlBox.setText(url); }

    @Override public void onProgress(int p) {
        if (bar == null) return;
        bar.setProgress(p);
        bar.setVisibility(p >= 100 ? View.GONE : View.VISIBLE);
    }

    @Override public void onShowCustom(View v, WebChromeClient.CustomViewCallback cb) {
        if (custom != null) { cb.onCustomViewHidden(); return; }
        custom = v;
        customCb = cb;
        main.setVisibility(View.GONE);
        root.addView(v, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override public void onHideCustom() {
        if (custom == null) return;
        root.removeView(custom);
        custom = null;
        main.setVisibility(View.VISIBLE);
        if (customCb != null) customCb.onCustomViewHidden();
        customCb = null;
    }

    @Override public void onBackPressed() {
        if (custom != null) onHideCustom();
        else if (web != null && web.canGoBack()) web.goBack();
        else finish();
    }

    @Override protected void onPause() { if (web != null) web.onPause(); super.onPause(); }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); }
    @Override protected void onDestroy() {
        if (web != null) { web.stopLoading(); web.destroy(); }
        super.onDestroy();
    }

    // ------------------------------------------------------------ descargas

    private static boolean isInstallable(String n) {
        n = n.toLowerCase(Locale.ROOT);
        return n.endsWith(".apk") || n.endsWith(".apkm") || n.endsWith(".xapk") || n.endsWith(".apks");
    }

    private void download(String url, String ua, String cd, String mime) {
        if (downloading) { toast("Ya hay una descarga en curso"); return; }
        String guess = URLUtil.guessFileName(url, cd, mime);
        String seg = Uri.parse(url).getLastPathSegment();
        final String name = (seg != null && isInstallable(seg)) ? seg : guess;
        final String safe = name.replaceAll("[^A-Za-z0-9._ -]", "_");
        downloading = true;
        toast("Descargando " + name);
        onProgress(1);
        new Thread(() -> {
            File dst = new File(getCacheDir(), "dl_" + safe);
            String err = null;
            try {
                HttpURLConnection cx = (HttpURLConnection) new URL(url).openConnection();
                cx.setConnectTimeout(20000);
                cx.setReadTimeout(30000);
                cx.setInstanceFollowRedirects(true);
                if (ua != null) cx.setRequestProperty("User-Agent", ua);
                String ck = CookieManager.getInstance().getCookie(url);
                if (ck != null) cx.setRequestProperty("Cookie", ck);
                try (InputStream in = cx.getInputStream(); OutputStream out = new FileOutputStream(dst)) {
                    long total = cx.getContentLengthLong(), done = 0;
                    byte[] buf = new byte[32768];
                    int n, last = -1;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            int p = (int) (done * 100 / total);
                            if (p != last) { last = p; ui.post(() -> onProgress(Math.max(1, p))); }
                        }
                    }
                } finally { cx.disconnect(); }
            } catch (Throwable t) {
                err = "No se pudo descargar: " + t.getMessage();
            }
            final String e = err;
            ui.post(() -> {
                downloading = false;
                onProgress(100);
                if (e != null) { dst.delete(); toast(e); return; }
                if (isInstallable(safe)) askInstall(dst, safe);
                else saveToDownloads(dst, safe);
            });
        }).start();
    }

    private void askInstall(File f, String name) {
        String what = name.toLowerCase(Locale.ROOT).endsWith(".apk") ? AppInstaller.describe(this, f) : name;
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("¿Instalar esta app?")
                .setMessage(what + "\n\nSolo instala apps de sitios en los que confíes.")
                .setCancelable(false)
                .setPositiveButton("INSTALAR", (d, w) -> installNow(f))
                .setNegativeButton("CANCELAR", (d, w) -> f.delete())
                .show();
    }

    private void installNow(File f) {
        toast("Instalando...");
        new Thread(() -> {
            String err = AppInstaller.installFile(this, f);
            f.delete();
            ui.post(() -> toast(err == null ? "Instalada" : err));
        }).start();
    }

    private void saveToDownloads(File f, String name) {
        try {
            File dir = new File("/sdcard/Download");
            dir.mkdirs();
            File out = new File(dir, name);
            try (InputStream in = new java.io.FileInputStream(f); OutputStream o = new FileOutputStream(out)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            }
            f.delete();
            toast("Guardado en Descargas: " + name);
        } catch (Throwable t) {
            toast("No pude guardar el archivo: " + t.getMessage());
        }
    }

    // ------------------------------------------------------------ utilidades de UI

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable shape(int fill, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private TextView label(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView btn(String s, View.OnClickListener l) {
        TextView t = label(s, 17, accent);
        t.setGravity(Gravity.CENTER);
        t.setBackground(shape(0x22FFFFFF, 12));
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout.LayoutParams bw() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(54), dp(46));
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        return lp;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
