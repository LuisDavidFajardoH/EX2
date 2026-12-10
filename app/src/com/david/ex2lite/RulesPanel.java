package com.david.ex2lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** Página REGLAS de la landing: qué hace el carro/la pantalla solos. Tarjetas con interruptor. */
public final class RulesPanel {
    private final Activity a;
    private final SharedPreferences p;
    private final int accent, onAccent, white, dim;
    private final Typeface fXB, fSB;
    private final float ts;
    private final IntFunction<Drawable> cardBg;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LinearLayout body;
    private final View root;

    public RulesPanel(Activity a, int accent, int onAccent, int white, int dim, Typeface fXB, Typeface fSB,
                      float textScale, IntFunction<Drawable> cardBg) {
        this.a = a; this.accent = accent; this.onAccent = onAccent; this.white = white; this.dim = dim;
        this.fXB = fXB; this.fSB = fSB; this.ts = textScale; this.cardBg = cardBg;
        this.p = Prefs.get(a);
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body, new FrameLayout.LayoutParams(-1, -2));
        root = sv;
        render();
    }

    public View view() { return root; }

    /** Cantidad de reglas activas (para el subtítulo de la tarjeta de inicio). */
    public static int activeCount(SharedPreferences p) {
        int n = 0;
        for (String k : new String[]{Rules.WIN_ON, Rules.DRIVE_ON, Rules.REGEN_ON, Rules.AEB_ON, Rules.VOL_ON, Rules.WIFI_ON, Rules.APP_ON})
            if (p.getBoolean(k, false)) n++;
        return n;
    }

    public void render() {
        body.removeAllViews();
        CarService.sync(a);

        LinearLayout c1 = card("Ventana baja al abrir la puerta", "Con el carro en P. Vuelve a subir al cerrar la puerta.", Rules.WIN_ON);
        c1.addView(seg(Rules.WIN_LVL, new String[]{"5 %", "8 %", "12 %", "15 %"}));
        LinearLayout c2 = card("Modo de manejo", "Cada vez que enciendes el carro, solo en P.", Rules.DRIVE_ON);
        c2.addView(seg(Rules.DRIVE, new String[]{"ECO", "COMFORT", "SPORT"}));
        body.addView(pair(c1, c2));

        LinearLayout c3 = card("Regeneración", "Cada vez que enciendes el carro, solo en P.", Rules.REGEN_ON);
        c3.addView(seg(Rules.REGEN, new String[]{"BAJA", "MEDIA", "ALTA"}));
        LinearLayout c4 = card("Frenado automático (AEB)", "Si está apagado al encender, lo enciende. Apagarlo es solo manual.", Rules.AEB_ON);
        c4.addView(valueRow("Mantener ENCENDIDO", null, null));
        body.addView(pair(c3, c4));

        LinearLayout c5 = card("Volumen", "Volumen de la música al encender.", Rules.VOL_ON);
        c5.addView(stepper());
        String ssid = p.getString(Rules.WIFI_SSID, "");
        LinearLayout c6 = card("Wi-Fi", "Enciende el Wi-Fi y se conecta.", Rules.WIFI_ON);
        c6.addView(valueRow(ssid.isEmpty() ? "Cualquier red guardada" : ssid, "CAMBIAR", this::pickNetwork));
        body.addView(pair(c5, c6));

        String pkg = p.getString(Rules.APP_PKG, "");
        LinearLayout c7 = card("Abrir una app", "Elige algo útil para manejar, como Waze o música.", Rules.APP_ON);
        c7.addView(valueRow(pkg.isEmpty() ? "Ninguna elegida" : appName(pkg), "CAMBIAR", this::pickApp));
        LinearLayout c8 = card("Última aplicación", "Se aplica al encender el carro y se verifica 45 s.", null);
        String last = p.getString(Rules.LAST_TXT, "");
        c8.addView(valueRow(last.isEmpty() ? "Aún no se ha aplicado" : "Última: " + last, "PROBAR", this::test));
        body.addView(pair(c7, c8));
    }

    // ------------------------------------------------------------ piezas

    private LinearLayout pair(View l, View r) {
        LinearLayout row = new LinearLayout(a);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        row.addView(l, lp);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, -1, 1);
        rp.leftMargin = dp(16);
        row.addView(r, rp);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, dp(150));
        rl.bottomMargin = dp(16);
        row.setLayoutParams(rl);
        return row;
    }

    /** Tarjeta con título, descripción y (si key != null) interruptor a la derecha. */
    private LinearLayout card(String title, String sub, String key) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(22), dp(16), dp(22), dp(16));
        c.setBackground(cardBg.apply(22));

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tc = new LinearLayout(a);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(text(title, 17, white, fXB));
        TextView st = text(sub, 11, dim, null);
        st.setPadding(0, dp(2), dp(10), 0);
        tc.addView(st);
        head.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        if (key != null) head.addView(toggle(key), new LinearLayout.LayoutParams(dp(60), dp(34)));
        c.addView(head);

        View gap = new View(a);
        c.addView(gap, new LinearLayout.LayoutParams(-1, 0, 1));
        return c;
    }

    private View toggle(String key) {
        boolean on = p.getBoolean(key, false);
        FrameLayout f = new FrameLayout(a);
        f.setBackground(rounded(on ? accent : 0x33FFFFFF, 17));
        View knob = new View(a);
        knob.setBackground(rounded(on ? onAccent : 0xFFCFD3D8, 14));
        FrameLayout.LayoutParams kl = new FrameLayout.LayoutParams(dp(28), dp(28));
        kl.gravity = Gravity.CENTER_VERTICAL | (on ? Gravity.END : Gravity.START);
        kl.leftMargin = kl.rightMargin = dp(3);
        f.addView(knob, kl);
        f.setOnClickListener(v -> { p.edit().putBoolean(key, !p.getBoolean(key, false)).apply(); render(); });
        return f;
    }

    /** Botones de opción (1..n) guardados en key; el elegido va relleno con el color de acento. */
    private View seg(String key, String[] names) {
        LinearLayout r = new LinearLayout(a);
        int cur = p.getInt(key, 2);
        for (int i = 0; i < names.length; i++) {
            final int level = i + 1;
            boolean sel = cur == level;
            TextView t = text(names[i], 13, sel ? onAccent : white, fSB);
            t.setGravity(Gravity.CENTER);
            t.setLetterSpacing(0.06f);
            t.setBackground(rounded(sel ? accent : 0x1FFFFFFF, 14));
            t.setOnClickListener(x -> { p.edit().putInt(key, level).apply(); render(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1);
            if (i > 0) lp.leftMargin = dp(8);
            r.addView(t, lp);
        }
        r.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(46)));
        return r;
    }

    private View stepper() {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(stepBtn("−", -5), new LinearLayout.LayoutParams(dp(64), dp(46)));
        TextView pct = text(p.getInt(Rules.VOL, 30) + " %", 22, white, fXB);
        pct.setGravity(Gravity.CENTER);
        r.addView(pct, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(stepBtn("+", 5), new LinearLayout.LayoutParams(dp(64), dp(46)));
        return r;
    }

    private TextView stepBtn(String s, int d) {
        TextView t = text(s, 22, white, fXB);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rounded(0x1FFFFFFF, 14));
        t.setOnClickListener(v -> {
            p.edit().putInt(Rules.VOL, Math.max(0, Math.min(100, p.getInt(Rules.VOL, 30) + d))).apply();
            render();
        });
        return t;
    }

    /** Una línea de valor y, opcional, un botón a la derecha. */
    private View valueRow(String value, String btnLabel, Runnable on) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView v = text(value, 15, white, fSB);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
        if (btnLabel != null) {
            TextView b = text(btnLabel, 13, onAccent, fSB);
            b.setGravity(Gravity.CENTER);
            b.setLetterSpacing(0.08f);
            b.setPadding(dp(22), 0, dp(22), 0);
            b.setBackground(rounded(accent, 14));
            b.setOnClickListener(x -> on.run());
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, dp(46));
            bl.leftMargin = dp(12);
            r.addView(b, bl);
        }
        r.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(46)));
        return r;
    }

    // ------------------------------------------------------------ diálogos y acciones

    private void pickNetwork() {
        List<String> opts = new ArrayList<>();
        opts.add("Cualquier red guardada");
        opts.addAll(Rules.savedNetworks(a));
        new AlertDialog.Builder(a, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Red Wi-Fi guardada")
                .setItems(opts.toArray(new CharSequence[0]), (d, i) -> {
                    p.edit().putString(Rules.WIFI_SSID, i == 0 ? "" : opts.get(i)).apply();
                    render();
                })
                .setNegativeButton("CANCELAR", null)
                .show();
    }

    private void pickApp() {
        PackageManager pm = a.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(main, 0);
        List<String> pkgs = new ArrayList<>(), names = new ArrayList<>();
        for (ResolveInfo ri : ris) {
            String pk = ri.activityInfo.packageName;
            if (pk.equals(a.getPackageName()) || pkgs.contains(pk)) continue;
            pkgs.add(pk);
            names.add(String.valueOf(ri.loadLabel(pm)));
        }
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) idx.add(i);
        java.util.Collections.sort(idx, (x, y) -> names.get(x).compareToIgnoreCase(names.get(y)));
        CharSequence[] labels = new CharSequence[idx.size()];
        for (int i = 0; i < idx.size(); i++) labels[i] = names.get(idx.get(i));
        new AlertDialog.Builder(a, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("App que se abre al encender")
                .setItems(labels, (d, i) -> {
                    p.edit().putString(Rules.APP_PKG, pkgs.get(idx.get(i))).apply();
                    render();
                })
                .setNegativeButton("CANCELAR", null)
                .show();
    }

    private String appName(String pkg) {
        try {
            PackageManager pm = a.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Throwable t) { return pkg + " (no instalada)"; }
    }

    private void test() {
        Toast.makeText(a, "Aplicando reglas...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String r = Rules.apply(a);
            ui.post(() -> Toast.makeText(a, r, Toast.LENGTH_LONG).show());
        }).start();
    }

    // ------------------------------------------------------------ utilidades de UI

    private int dp(int v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color, Typeface f) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp * ts);
        if (f != null) t.setTypeface(f);
        return t;
    }

    private GradientDrawable rounded(int fill, int rDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(rDp));
        return g;
    }
}
