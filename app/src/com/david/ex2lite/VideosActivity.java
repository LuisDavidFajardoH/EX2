package com.david.ex2lite;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * VIDEOS: lista los videos de la carpeta videos/ del repo y de la release "videos"
 * (GitHub) y los reproduce en streaming con el decodificador de la pantalla.
 * Para añadir videos basta con subirlos a esa release; no hay que editar nada más.
 */
public final class VideosActivity extends Activity implements VideoSeek.Host {
    static final String API = "https://api.github.com/repos/LuisDavidFajardoH/ex2/releases/tags/videos";
    static final String DIR = "https://api.github.com/repos/LuisDavidFajardoH/ex2/contents/videos";
    private static final String[] EXT = {".mp4", ".m4v", ".mkv", ".webm", ".mov", ".3gp", ".ts"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private LinearLayout list;
    private TextView info;
    private int accent;

    // reproductor
    private FrameLayout player;
    private VideoView vv;
    private LinearLayout controls;
    private SeekBar seek;
    private TextView timeTxt, titleTxt, playBtn;
    private boolean dragging;
    private String curUrl;
    private final Runnable tick = this::tickPlayer;
    private final Runnable hide = () -> { if (controls != null) controls.setVisibility(View.GONE); };

    static final class Item { String name; String url; long size; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int theme = Prefs.get(this).getInt(Prefs.THEME, 1);
        accent = theme == 2 ? 0xFFFFD400 : theme == 1 ? 0xFF19E6FF : 0xFFFF8000;
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF07080A);
        setContentView(root);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(28), dp(20), dp(28), dp(20));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = label("VIDEOS", 22, Color.WHITE, true);
        h.setLetterSpacing(0.25f);
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(btn("DESDE iPHONE", v -> startActivity(new Intent(this, SendActivity.class))), new LinearLayout.LayoutParams(-2, dp(46)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, dp(46));
        dl.leftMargin = dp(10);
        head.addView(btn("DIAGNÓSTICO", v -> runDiag()), dl);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, dp(46));
        al.leftMargin = dp(10);
        head.addView(btn("ACTUALIZAR", v -> load()), al);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, dp(46));
        cl.leftMargin = dp(10);
        head.addView(btn("CERRAR", v -> finish()), cl);
        page.addView(head);

        info = label("", 12, 0xFF8A909A, false);
        info.setPadding(0, dp(8), 0, dp(8));
        page.addView(info);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        buildPlayer();
        load();
    }

    // ------------------------------------------------------------ lista

    private void load() {
        info.setText("Buscando videos en el repositorio...");
        list.removeAllViews();
        new Thread(() -> {
            List<Item> items = null;
            String err = null;
            try { items = fetch(); } catch (Throwable t) { err = t.getMessage(); }
            List<Item> fi = items;
            String fe = err;
            ui.post(() -> render(fi, fe));
        }).start();
    }

    private static String getJson(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(12000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "EX2Lite");
        int code = c.getResponseCode();
        if (code == 404) return null;
        if (code != 200) throw new Exception("GitHub respondio " + code);
        StringBuilder sb = new StringBuilder();
        try (InputStream in = c.getInputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) sb.append(new String(buf, 0, n, "UTF-8"));
        }
        return sb.toString();
    }

    private static boolean isVideo(String name) {
        String low = name.toLowerCase(Locale.ROOT);
        for (String e : EXT) if (low.endsWith(e)) return true;
        return false;
    }

    /** Une los videos de la release "videos" y los de la carpeta videos/ del repo. */
    private static List<Item> fetch() throws Exception {
        List<Item> out = new ArrayList<>();
        String rel = getJson(API);
        if (rel != null) {
            JSONArray assets = new JSONObject(rel).optJSONArray("assets");
            for (int i = 0; assets != null && i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                String name = a.optString("name", "");
                if (!isVideo(name)) continue;
                Item it = new Item();
                it.name = name;
                it.url = a.getString("browser_download_url");
                it.size = a.optLong("size", 0);
                out.add(it);
            }
        }
        String dir = getJson(DIR);
        if (dir != null && dir.startsWith("[")) {
            JSONArray files = new JSONArray(dir);
            for (int i = 0; i < files.length(); i++) {
                JSONObject a = files.getJSONObject(i);
                String name = a.optString("name", "");
                if (!isVideo(name) || a.isNull("download_url")) continue;
                Item it = new Item();
                it.name = name;
                it.url = a.getString("download_url");
                it.size = a.optLong("size", 0);
                out.add(it);
            }
        }
        return out;
    }

    private void render(List<Item> items, String err) {
        list.removeAllViews();
        if (items == null) {
            info.setText("No se pudo leer la lista");
            list.addView(label("No pude consultar el repositorio (¿hay internet?). " + (err != null ? err : ""), 14, 0xFFB8BDC6, false));
            addUsbSection();
            return;
        }
        info.setText(items.size() + (items.size() == 1 ? " video" : " videos") + " en el repositorio");
        if (items.isEmpty()) {
            list.addView(label("Todavía no hay videos. Sube archivos .mp4 a la carpeta videos del repositorio (o a la release \"videos\") y toca ACTUALIZAR.", 14, 0xFFB8BDC6, false));
            addUsbSection();
            return;
        }
        for (Item it : items) list.addView(row(it));
        addUsbSection();
    }

    private LinearLayout usbBox;

    private void addUsbSection() {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(18), 0, dp(8));
        TextView h = label("DESDE USB", 12, 0xFF8A909A, true);
        h.setLetterSpacing(0.3f);
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(btn("BUSCAR EN USB", v -> scanUsb()), new LinearLayout.LayoutParams(-2, dp(42)));
        list.addView(head);
        usbBox = new LinearLayout(this);
        usbBox.setOrientation(LinearLayout.VERTICAL);
        list.addView(usbBox);
        scanUsb();
    }

    private void scanUsb() {
        usbBox.removeAllViews();
        usbBox.addView(label("Buscando en la USB...", 13, 0xFFB8BDC6, false));
        new Thread(() -> {
            List<Item> found = findUsbVideos();
            ui.post(() -> {
                usbBox.removeAllViews();
                if (found.isEmpty()) {
                    usbBox.addView(label("No encontré videos. Pon la USB, que tenga los videos en .mp4/.mkv/.webm, y toca BUSCAR EN USB.", 13, 0xFFB8BDC6, false));
                    return;
                }
                for (Item it : found) usbBox.addView(row(it));
            });
        }).start();
    }

    static List<Item> findUsbVideos() {
        List<java.io.File> roots = new ArrayList<>();
        java.io.File[] vols = new java.io.File("/storage").listFiles();
        if (vols != null) for (java.io.File v : vols) {
            String n = v.getName();
            if (!n.equals("emulated") && !n.equals("self")) roots.add(v);
        }
        roots.add(new java.io.File("/sdcard/Download"));
        roots.add(new java.io.File("/sdcard/Movies"));
        roots.add(new java.io.File("/sdcard/Android/data/com.david.ex2lite/files/Movies"));
        List<Item> out = new ArrayList<>();
        for (java.io.File r : roots) scanDir(r, 0, out);
        return out;
    }

    private static void scanDir(java.io.File d, int depth, List<Item> out) {
        java.io.File[] fs = d.listFiles();
        if (fs == null || out.size() >= 80) return;
        java.util.Arrays.sort(fs);
        for (java.io.File f : fs) {
            if (f.isFile() && isVideo(f.getName())) {
                Item it = new Item();
                it.name = f.getName();
                it.url = f.getAbsolutePath();
                it.size = f.length();
                out.add(it);
            } else if (f.isDirectory() && depth < 3 && !f.getName().startsWith(".")) scanDir(f, depth + 1, out);
        }
    }

    private View row(Item it) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(14), dp(14), dp(14));
        r.setBackground(shape(0x22FFFFFF, 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        r.setLayoutParams(lp);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        String title = it.name;
        int dot = title.lastIndexOf('.');
        if (dot > 0) title = title.substring(0, dot);
        TextView n = label(title.replace('_', ' '), 17, Color.WHITE, true);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(n);
        t.addView(label(it.size / 1048576 + " MB" + (it.url.startsWith("/") ? "  ·  USB" : "  ·  repositorio"), 11, 0xFF8A909A, false));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(btn("VER", v -> play(it)), new LinearLayout.LayoutParams(-2, dp(46)));
        return r;
    }

    private void runDiag() {
        Toast.makeText(this, "Revisando video y USB (unos segundos)...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String rep = VideoDiag.run(findUsbVideos());
            try {
                java.io.File d = new java.io.File("/sdcard/Download");
                d.mkdirs();
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(d, "ex2lite_video_usb.txt"))) {
                    o.write(rep.getBytes("UTF-8"));
                }
            } catch (Throwable ignored) {}
            ui.post(() -> showReport(rep));
        }).start();
    }

    private void showReport(String rep) {
        TextView t = new TextView(this);
        t.setText(rep);
        t.setTextSize(12);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextColor(Color.WHITE);
        t.setPadding(dp(18), dp(12), dp(18), dp(12));
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Diagnóstico de video y USB (guardado en Descargas)")
                .setView(sv)
                .setPositiveButton("CERRAR", null)
                .show();
    }

    // ------------------------------------------------------------ reproductor

    private void buildPlayer() {
        player = new FrameLayout(this);
        player.setBackgroundColor(Color.BLACK);
        player.setVisibility(View.GONE);
        vv = new VideoView(this);
        FrameLayout.LayoutParams vlp = new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER);
        player.addView(vv, vlp);

        controls = new LinearLayout(this);
        ((LinearLayout) controls).setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(24), dp(12), dp(24), dp(16));
        controls.setBackgroundColor(0xB0000000);
        titleTxt = label("", 15, Color.WHITE, true);
        titleTxt.setSingleLine(true);
        titleTxt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        controls.addView(titleTxt);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, dp(8), 0, 0);
        playBtn = btnTv("II", v -> togglePlay());
        bar.addView(playBtn, new LinearLayout.LayoutParams(dp(64), dp(46)));
        bar.addView(btnTv("-10", v -> seekBy(-10000)), small());
        bar.addView(btnTv("+10", v -> seekBy(10000)), small());
        seek = new SeekBar(this);
        seek.getProgressDrawable().setColorFilter(accent, android.graphics.PorterDuff.Mode.SRC_IN);
        seek.getThumb().setColorFilter(accent, android.graphics.PorterDuff.Mode.SRC_IN);
        seek.setOnSeekBarChangeListener(new VideoSeek(this));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, dp(46), 1);
        sl.leftMargin = dp(10);
        bar.addView(seek, sl);
        timeTxt = label("0:00 / 0:00", 13, Color.WHITE, false);
        timeTxt.setPadding(dp(12), 0, dp(12), 0);
        bar.addView(timeTxt);
        bar.addView(btnTv("CERRAR", v -> closePlayer()), new LinearLayout.LayoutParams(-2, dp(46)));
        controls.addView(bar);
        player.addView(controls, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        player.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_UP) {
                if (controls.getVisibility() == View.VISIBLE && ev.getY() < v.getHeight() - dp(110)) controls.setVisibility(View.GONE);
                else showControls();
            }
            return true;
        });
        root.addView(player, new FrameLayout.LayoutParams(-1, -1));

        vv.setOnPreparedListener(mp -> { seek.setMax(vv.getDuration()); vv.start(); playBtn.setText("II"); showControls(); ui.post(tick); });
        vv.setOnCompletionListener(mp -> { playBtn.setText("▶"); controls.setVisibility(View.VISIBLE); });
        vv.setOnErrorListener((mp, what, extra) -> {
            Toast.makeText(this, "No pude reproducir este video (formato o conexión).", Toast.LENGTH_LONG).show();
            closePlayer();
            return true;
        });
    }

    private LinearLayout.LayoutParams small() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(64), dp(46));
        l.leftMargin = dp(8);
        return l;
    }

    private void play(Item it) {
        curUrl = it.url;
        titleTxt.setText(it.name);
        player.setVisibility(View.VISIBLE);
        controls.setVisibility(View.VISIBLE);
        timeTxt.setText("Cargando...");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (it.url.startsWith("/")) vv.setVideoPath(it.url); else vv.setVideoURI(Uri.parse(it.url));
        ui.removeCallbacks(hide);
    }

    private void closePlayer() {
        ui.removeCallbacks(tick);
        ui.removeCallbacks(hide);
        try { vv.stopPlayback(); } catch (Throwable ignored) {}
        player.setVisibility(View.GONE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void togglePlay() {
        if (vv.isPlaying()) { vv.pause(); playBtn.setText("▶"); ui.removeCallbacks(hide); }
        else { vv.start(); playBtn.setText("II"); showControls(); }
    }

    private void seekBy(int ms) {
        int p = Math.max(0, Math.min(vv.getDuration(), vv.getCurrentPosition() + ms));
        vv.seekTo(p);
        showControls();
    }

    private void showControls() {
        controls.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hide);
        if (vv.isPlaying()) ui.postDelayed(hide, 4000);
    }

    private void tickPlayer() {
        if (player.getVisibility() != View.VISIBLE) return;
        if (!dragging) {
            int pos = vv.getCurrentPosition();
            seek.setProgress(pos);
            timeTxt.setText(fmt(pos) + " / " + fmt(vv.getDuration()));
        }
        ui.postDelayed(tick, 500);
    }

    private static String fmt(int ms) {
        int s = Math.max(0, ms / 1000);
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    @Override public void onBackPressed() {
        if (player.getVisibility() == View.VISIBLE) closePlayer(); else finish();
    }

    @Override protected void onPause() {
        if (player != null && player.getVisibility() == View.VISIBLE) closePlayer();
        super.onPause();
    }

    @Override public void seekUser(int ms) {
        vv.seekTo(ms);
        timeTxt.setText(fmt(ms) + " / " + fmt(vv.getDuration()));
    }

    @Override public void dragging(boolean on) {
        dragging = on;
        if (!on) showControls();
    }

    // ------------------------------------------------------------ utilidades de UI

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

    private TextView btnTv(String s, View.OnClickListener l) {
        TextView t = label(s, 14, accent, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setBackground(shape(0x33FFFFFF, 12));
        t.setOnClickListener(l);
        return t;
    }

    private TextView btn(String s, View.OnClickListener l) {
        TextView t = btnTv(s, l);
        t.setLetterSpacing(0.1f);
        return t;
    }
}
