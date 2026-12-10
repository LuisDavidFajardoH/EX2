package com.david.ex2lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** REGLAS DE ARRANQUE: qué hace la pantalla sola cada vez que enciendes el carro. */
public final class RulesActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences p;
    private int accent;
    private LinearLayout body;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Prefs.get(this);
        int theme = p.getInt(Prefs.THEME, 1);
        accent = theme == 2 ? 0xFFFFD400 : theme == 1 ? 0xFF19E6FF : 0xFFFF8000;

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(0xFF07080A);
        page.setPadding(dp(28), dp(20), dp(28), dp(20));
        setContentView(page);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = label("REGLAS DE ARRANQUE", 22, Color.WHITE, true);
        h.setLetterSpacing(0.25f);
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(btn("PROBAR AHORA", v -> test()), new LinearLayout.LayoutParams(-2, dp(46)));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, dp(46));
        cl.leftMargin = dp(10);
        head.addView(btn("CERRAR", v -> finish()), cl);
        page.addView(head);

        TextView info = label("Lo que hace la pantalla sola unos 12 segundos después de encender el carro. Se ejecuta como máximo una vez cada 10 minutos.", 12, 0xFF8A909A, false);
        info.setPadding(0, dp(10), 0, dp(10));
        page.addView(info);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        render();
    }

    private void render() {
        body.removeAllViews();
        WindowService.sync(this);

        // ---- ventanas al abrir puerta
        LinearLayout wn = card();
        wn.addView(titleRow("Ventana baja al abrir la puerta", Rules.WIN_ON));
        wn.addView(choices(Rules.WIN_LVL, new String[]{"5 %", "8 %", "12 %", "15 %"}));
        TextView wnote = label("Con el carro en P, al abrir una puerta su ventana baja ese poco y al cerrarla del todo vuelve a donde estaba. Solo si estaba arriba del todo; si la mueves tú, no la toca.", 11, 0xFF8A909A, false);
        wnote.setPadding(0, dp(8), 0, 0);
        wn.addView(wnote);
        body.addView(wn);

        // ---- modo de manejo
        LinearLayout dm = card();
        dm.addView(titleRow("Modo de manejo", Rules.DRIVE_ON));
        dm.addView(choices(Rules.DRIVE, new String[]{"ECO", "COMFORT", "SPORT"}));
        body.addView(dm);

        // ---- regeneración
        LinearLayout rg = card();
        rg.addView(titleRow("Regeneración", Rules.REGEN_ON));
        rg.addView(choices(Rules.REGEN, new String[]{"BAJA", "MEDIA", "ALTA"}));
        TextView note = label("El modo y la regeneración solo se cambian con el carro en P.", 11, 0xFF8A909A, false);
        note.setPadding(0, dp(8), 0, 0);
        rg.addView(note);
        body.addView(rg);

        // ---- frenado automático
        LinearLayout ab = card();
        ab.addView(titleRow("Frenado automático (AEB): mantener ENCENDIDO", Rules.AEB_ON));
        TextView an = label("Si el carro lo trae apagado al encender, lo enciende. Para apagarlo, hazlo tú desde los ajustes del carro cuando lo necesites.", 11, 0xFF8A909A, false);
        an.setPadding(0, dp(8), 0, 0);
        ab.addView(an);
        body.addView(ab);

        // ---- volumen
        LinearLayout v = card();
        v.addView(titleRow("Volumen", Rules.VOL_ON));
        LinearLayout vr = new LinearLayout(this);
        vr.setGravity(Gravity.CENTER_VERTICAL);
        vr.setPadding(0, dp(10), 0, 0);
        vr.addView(label("Poner el volumen de música en", 14, 0xFFB8BDC6, false), new LinearLayout.LayoutParams(0, -2, 1));
        vr.addView(btn("-", x -> stepVol(-5)), new LinearLayout.LayoutParams(dp(56), dp(44)));
        TextView pct = label(p.getInt(Rules.VOL, 30) + " %", 18, Color.WHITE, true);
        pct.setGravity(Gravity.CENTER);
        vr.addView(pct, new LinearLayout.LayoutParams(dp(90), -2));
        vr.addView(btn("+", x -> stepVol(5)), new LinearLayout.LayoutParams(dp(56), dp(44)));
        v.addView(vr);
        body.addView(v);

        // ---- wifi
        LinearLayout w = card();
        w.addView(titleRow("Wi-Fi", Rules.WIFI_ON));
        LinearLayout wr = new LinearLayout(this);
        wr.setGravity(Gravity.CENTER_VERTICAL);
        wr.setPadding(0, dp(10), 0, 0);
        String ssid = p.getString(Rules.WIFI_SSID, "");
        wr.addView(label("Encender y conectar a:  " + (ssid.isEmpty() ? "cualquier red guardada" : ssid), 14, 0xFFB8BDC6, false), new LinearLayout.LayoutParams(0, -2, 1));
        wr.addView(btn("ELEGIR RED", x -> pickNetwork()), new LinearLayout.LayoutParams(-2, dp(44)));
        w.addView(wr);
        body.addView(w);

        // ---- app
        LinearLayout a = card();
        a.addView(titleRow("Abrir una app", Rules.APP_ON));
        LinearLayout ar = new LinearLayout(this);
        ar.setGravity(Gravity.CENTER_VERTICAL);
        ar.setPadding(0, dp(10), 0, 0);
        String pkg = p.getString(Rules.APP_PKG, "");
        ar.addView(label("App:  " + (pkg.isEmpty() ? "ninguna elegida" : appName(pkg)), 14, 0xFFB8BDC6, false), new LinearLayout.LayoutParams(0, -2, 1));
        ar.addView(btn("ELEGIR APP", x -> pickApp()), new LinearLayout.LayoutParams(-2, dp(44)));
        a.addView(ar);
        TextView warn = label("Elige una app útil para manejar, como Waze o música. No abras video mientras conduces.", 11, 0xFF8A909A, false);
        warn.setPadding(0, dp(8), 0, 0);
        a.addView(warn);
        body.addView(a);
    }

    private LinearLayout titleRow(String title, String key) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(label(title, 18, Color.WHITE, true), new LinearLayout.LayoutParams(0, -2, 1));
        boolean on = p.getBoolean(key, false);
        TextView t = btn(on ? "ACTIVADO" : "APAGADO", x -> { p.edit().putBoolean(key, !p.getBoolean(key, false)).apply(); render(); });
        t.setTextColor(on ? 0xFF6DFF9A : 0xFF8A909A);
        r.addView(t, new LinearLayout.LayoutParams(dp(150), dp(44)));
        return r;
    }

    private LinearLayout choices(String key, String[] names) {
        LinearLayout r = new LinearLayout(this);
        r.setPadding(0, dp(10), 0, 0);
        int cur = p.getInt(key, 2);
        for (int i = 0; i < names.length; i++) {
            final int level = i + 1;
            TextView t = btn(names[i], x -> { p.edit().putInt(key, level).apply(); render(); });
            if (cur == level) t.setBackground(shape(accent & 0x00FFFFFF | 0x66000000, 12));
            if (cur == level) t.setTextColor(Color.WHITE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1);
            if (i > 0) lp.leftMargin = dp(10);
            r.addView(t, lp);
        }
        return r;
    }

    private void stepVol(int d) {
        int v = Math.max(0, Math.min(100, p.getInt(Rules.VOL, 30) + d));
        p.edit().putInt(Rules.VOL, v).apply();
        render();
    }

    private void pickNetwork() {
        List<String> nets = Rules.savedNetworks(this);
        List<String> opts = new ArrayList<>();
        opts.add("Cualquier red guardada");
        opts.addAll(nets);
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Red Wi-Fi guardada")
                .setItems(opts.toArray(new CharSequence[0]), (d, i) -> {
                    p.edit().putString(Rules.WIFI_SSID, i == 0 ? "" : opts.get(i)).apply();
                    render();
                })
                .setNegativeButton("CANCELAR", null)
                .show();
    }

    private void pickApp() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(main, 0);
        List<String> pkgs = new ArrayList<>(), names = new ArrayList<>();
        for (ResolveInfo ri : ris) {
            String pk = ri.activityInfo.packageName;
            if (pk.equals(getPackageName()) || pkgs.contains(pk)) continue;
            pkgs.add(pk);
            names.add(String.valueOf(ri.loadLabel(pm)));
        }
        // ordenar por nombre
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) idx.add(i);
        java.util.Collections.sort(idx, (x, y) -> names.get(x).compareToIgnoreCase(names.get(y)));
        CharSequence[] labels = new CharSequence[idx.size()];
        for (int i = 0; i < idx.size(); i++) labels[i] = names.get(idx.get(i));
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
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
            PackageManager pm = getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Throwable t) { return pkg + " (no instalada)"; }
    }

    private void test() {
        Toast.makeText(this, "Aplicando reglas...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String r = Rules.apply(this);
            ui.post(() -> Toast.makeText(this, r, Toast.LENGTH_LONG).show());
        }).start();
    }

    // ------------------------------------------------------------ UI

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(16), dp(20), dp(16));
        c.setBackground(shape(0x22FFFFFF, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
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
