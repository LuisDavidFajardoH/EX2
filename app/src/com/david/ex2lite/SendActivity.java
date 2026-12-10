package com.david.ex2lite;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/** Recibir archivos y enlaces desde el iPhone (u otro equipo en la misma red). */
public final class SendActivity extends Activity implements SendServer.Callback {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private TextView urlTv, pinTv, infoTv, progTv;
    private SendServer server;
    private int accent;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int theme = Prefs.get(this).getInt(Prefs.THEME, 1);
        accent = theme == 2 ? 0xFFFFD400 : theme == 1 ? 0xFF19E6FF : 0xFFFF8000;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(0xFF07080A);
        page.setPadding(dp(28), dp(20), dp(28), dp(20));
        setContentView(page);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = label("DESDE EL iPHONE", 22, Color.WHITE, true);
        h.setLetterSpacing(0.25f);
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(btn("VER VIDEOS", v -> startActivity(new Intent(this, VideosActivity.class))), new LinearLayout.LayoutParams(-2, dp(46)));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, dp(46));
        cl.leftMargin = dp(10);
        head.addView(btn("CERRAR", v -> finish()), cl);
        page.addView(head);

        infoTv = label("", 14, 0xFFB8BDC6, false);
        infoTv.setPadding(0, dp(14), 0, dp(6));
        page.addView(infoTv);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(16), dp(22), dp(16));
        box.setBackground(shape(0x22FFFFFF, 18));
        urlTv = label("", 26, accent, true);
        pinTv = label("", 26, Color.WHITE, true);
        pinTv.setPadding(0, dp(8), 0, 0);
        box.addView(urlTv);
        box.addView(pinTv);
        page.addView(box);

        progTv = label("", 13, 0xFFB8BDC6, false);
        progTv.setPadding(0, dp(10), 0, dp(6));
        page.addView(progTv);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    @Override protected void onStart() {
        super.onStart();
        if (server == null || !server.running()) startServer();
    }

    @Override protected void onStop() {
        if (server != null && server.active() == 0) { server.stop(); server = null; }
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (server != null) { server.stop(); server = null; }
        super.onDestroy();
    }

    private File targetDir() {
        File primary = new File(Environment.getExternalStorageDirectory(), "Movies/EX2Lite");
        try {
            primary.mkdirs();
            File t = new File(primary, ".prueba");
            if (primary.isDirectory() && (t.exists() || t.createNewFile())) { t.delete(); return primary; }
        } catch (Throwable ignored) {}
        File ext = getExternalFilesDir("Movies");
        return ext != null ? ext : new File(getFilesDir(), "Movies");
    }

    private File apkDir() {
        File primary = new File(Environment.getExternalStorageDirectory(), "Download/EX2Lite");
        try {
            primary.mkdirs();
            File t = new File(primary, ".prueba");
            if (primary.isDirectory() && (t.exists() || t.createNewFile())) { t.delete(); return primary; }
        } catch (Throwable ignored) {}
        File ext = getExternalFilesDir("Download");
        return ext != null ? ext : new File(getFilesDir(), "Download");
    }

    private void startServer() {
        server = new SendServer(targetDir(), apkDir(), this);
        if (!server.start()) {
            server = null;
            infoTv.setText("No pude abrir el servidor (puertos ocupados).");
            urlTv.setText("");
            pinTv.setText("");
            return;
        }
        StringBuilder u = new StringBuilder();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        if (u.length() > 0) u.append("\n");
                        u.append("http://").append(a.getHostAddress()).append(':').append(server.port());
                    }
                }
            }
        } catch (Throwable ignored) {}
        if (u.length() == 0) {
            infoTv.setText("La pantalla no está conectada a ninguna red. Conéctala al hotspot del iPhone y vuelve a entrar.");
            urlTv.setText("");
            pinTv.setText("");
            server.stop();
            server = null;
            return;
        }
        infoTv.setText("En el iPhone, con el hotspot conectado a la pantalla, abre Safari y entra a esta dirección. Luego escribe el código.");
        urlTv.setText(u.toString());
        pinTv.setText("Código:  " + server.pin);
        progTv.setText("Videos: " + server.dir().getPath() + "   ·   Apps: " + apkDir().getPath() + "\nSolo manda apps que tú mismo descargaste o compilaste: se instalan con acceso total al sistema.");
    }

    // ------------------------------------------------------------ callbacks (otro hilo)

    @Override public void onFile(File f, long size) {
        boolean apk = AppInstaller.isPackage(f.getName());
        new Thread(() -> {
            String d = apk ? AppInstaller.describe(this, f) : f.getName();
            ui.post(() -> {
                progTv.setText("");
                list.addView(apk ? apkRow(f, d, size) : row("Recibido: " + d + "  ·  " + size / 1048576 + " MB", null), 0);
            });
        }).start();
    }

    private View apkRow(File f, String desc, long size) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(12), dp(14), dp(12));
        r.setBackground(shape(0x33FFFFFF, 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        r.setLayoutParams(lp);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = label("App recibida: " + desc, 15, Color.WHITE, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        TextView st = label(size / 1048576 + " MB  ·  no se instala hasta que toques INSTALAR", 11, 0xFF8A909A, false);
        col.addView(t);
        col.addView(st);
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = btn("INSTALAR", null);
        b.setOnClickListener(v -> installApk(f, b, st));
        r.addView(b, new LinearLayout.LayoutParams(-2, dp(44)));
        return r;
    }

    private boolean installing;

    private void installApk(File f, TextView b, TextView status) {
        if (installing) { Toast.makeText(this, "Ya hay una instalación en curso", Toast.LENGTH_SHORT).show(); return; }
        installing = true;
        b.setEnabled(false);
        status.setText("Instalando...");
        new Thread(() -> {
            String err = AppInstaller.installFile(this, f);
            ui.post(() -> {
                installing = false;
                b.setEnabled(true);
                status.setText(err == null ? "Instalada" : err);
                Toast.makeText(this, err == null ? "Instalada" : err, Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    @Override public void onLink(String url) {
        ui.post(() -> list.addView(row("Enlace: " + url, url), 0));
    }

    @Override public void onProgress(String name, long done, long total) {
        ui.post(() -> progTv.setText("Recibiendo " + name + ":  " + (done * 100 / Math.max(1, total)) + " %  (" + done / 1048576 + " de " + total / 1048576 + " MB)"));
    }

    @Override public void onError(String msg) {
        ui.post(() -> { progTv.setText(""); Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); });
    }

    // ------------------------------------------------------------ enlaces

    private void openLink(String url) {
        boolean webView = true;
        try { new android.webkit.WebView(this).destroy(); } catch (Throwable t) { webView = false; }
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        if (webView) {
            i.setClass(this, BrowserActivity.class);
        } else if (AppInstaller.installedCode(this, "org.mozilla.firefox") >= 0) {
            i.setPackage("org.mozilla.firefox");
        } else {
            Toast.makeText(this, "No hay navegador. Instala Firefox desde APPS.", Toast.LENGTH_LONG).show();
            return;
        }
        try { startActivity(i); } catch (Throwable t) { Toast.makeText(this, "No pude abrir el enlace.", Toast.LENGTH_LONG).show(); }
    }

    // ------------------------------------------------------------ UI

    private View row(String text, String url) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(12), dp(14), dp(12));
        r.setBackground(shape(0x22FFFFFF, 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        r.setLayoutParams(lp);
        TextView t = label(text, 15, Color.WHITE, false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (url != null) r.addView(btn("ABRIR", v -> openLink(url)), new LinearLayout.LayoutParams(-2, dp(44)));
        return r;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView label(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable shape(int fill, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private TextView btn(String s, View.OnClickListener l) {
        TextView t = label(s, 14, accent, true);
        t.setGravity(Gravity.CENTER);
        t.setLetterSpacing(0.1f);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setBackground(shape(0x33FFFFFF, 12));
        t.setOnClickListener(l);
        return t;
    }
}
