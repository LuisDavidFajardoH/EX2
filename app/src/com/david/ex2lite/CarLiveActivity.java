package com.david.ex2lite;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * CARRO EN VIVO: muestra cada segundo lo que el carro dice de sí mismo (puertas, seguros, ventanas,
 * marcha, batería, velocidad, AVAS, AEB). Solo lectura, salvo el volumen del AVAS (subir / volver al original).
 */
public final class CarLiveActivity extends Activity {
    // IDs del carro (VHAL del IHU629G; salen de la lista de propiedades de la pantalla)
    static final int GEAR = 289408001, SPEED = 291504647, SOC = 557885165;
    static final int DOOR_POS = 0x264020a9, DOOR_LOCK = 0x264020aa, WINDOW_POS = 0x234020ab;
    static final int AVAS_SWITCH = 0x2140a148, AVAS_VOLUME = 0x2140a149;
    /** Tipo de sonido del AVAS (1..3) usado por la app Sapo; y dos propiedades de "alarma de baja velocidad" del carro. */
    static final int AVAS_TYPE = 557871191, LOW_AVAIL = 0x2140b046, LOW_SRC = 0x2140b047;
    static final int[] DOOR_AREAS = {0x1, 0x4, 0x10, 0x40, 0x10000000, 0x20000000};
    static final String[] DOOR_NAMES = {"delantera izq.", "delantera der.", "trasera izq.", "trasera der.", "capó", "baúl"};
    static final int[] WIN_AREAS = {0x10, 0x40, 0x100, 0x400, 0x10000};
    static final String[] WIN_NAMES = {"delantera izq.", "delantera der.", "trasera izq.", "trasera der.", "techo"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread ht;
    private Handler bg;
    private CarLink car;
    private boolean connected;
    private int accent;
    private TextView out, status;
    private volatile String lastText = "";
    private final Runnable tick = this::poll;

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
        TextView h = label("CARRO EN VIVO", 22, Color.WHITE, true);
        h.setLetterSpacing(0.25f);
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(btn("GUARDAR", v -> save()), new LinearLayout.LayoutParams(-2, dp(46)));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, dp(46));
        cl.leftMargin = dp(10);
        head.addView(btn("CERRAR", v -> finish()), cl);
        page.addView(head);

        status = label("Conectando con el carro...", 12, 0xFF8A909A, false);
        status.setPadding(0, dp(8), 0, dp(8));
        page.addView(status);

        LinearLayout avas = new LinearLayout(this);
        avas.setGravity(Gravity.CENTER_VERTICAL);
        avas.setPadding(0, 0, 0, dp(10));
        avas.addView(label("Volumen del sonido de advertencia (AVAS):", 14, 0xFFB8BDC6, false), new LinearLayout.LayoutParams(0, -2, 1));
        avas.addView(btn("SUBIR +1", v -> avasStep(1)), new LinearLayout.LayoutParams(-2, dp(44)));
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-2, dp(44));
        ol.leftMargin = dp(10);
        avas.addView(btn("VOLVER AL ORIGINAL", v -> avasOriginal()), ol);
        page.addView(avas);

        LinearLayout ty = new LinearLayout(this);
        ty.setGravity(Gravity.CENTER_VERTICAL);
        ty.setPadding(0, 0, 0, dp(10));
        ty.addView(label("Tipo de sonido del AVAS:", 14, 0xFFB8BDC6, false), new LinearLayout.LayoutParams(0, -2, 1));
        for (int k = 1; k <= 3; k++) {
            final int kk = k;
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, dp(44));
            tl.leftMargin = dp(10);
            ty.addView(btn("TIPO " + k, v -> avasType(kk)), tl);
        }
        LinearLayout.LayoutParams tol = new LinearLayout.LayoutParams(-2, dp(44));
        tol.leftMargin = dp(10);
        ty.addView(btn("ORIGINAL", v -> avasType(0)), tol);
        page.addView(ty);

        LinearLayout win = new LinearLayout(this);
        win.setGravity(Gravity.CENTER_VERTICAL);
        win.setPadding(0, 0, 0, dp(10));
        win.addView(label("Prueba de ventana delantera izquierda (manos lejos del vidrio):", 14, 0xFFB8BDC6, false), new LinearLayout.LayoutParams(0, -2, 1));
        win.addView(btn("BAJAR AL 8 %", v -> windowTest(8)), new LinearLayout.LayoutParams(-2, dp(44)));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, dp(44));
        wl.leftMargin = dp(10);
        win.addView(btn("SUBIR A 0", v -> windowTest(0)), wl);
        page.addView(win);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        out = label("", 15, Color.WHITE, false);
        out.setTypeface(Typeface.MONOSPACE);
        out.setBackground(shape(0x22FFFFFF, 16));
        out.setPadding(dp(18), dp(14), dp(18), dp(14));
        sv.addView(out);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        ht = new HandlerThread("ex2lite-live");
        ht.start();
        bg = new Handler(ht.getLooper());
    }

    @Override protected void onStart() {
        super.onStart();
        bg.post(this::connectAndPoll);
    }

    @Override protected void onStop() {
        bg.removeCallbacks(tick);
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (ht != null) ht.quitSafely();
        super.onDestroy();
    }

    private void connectAndPoll() {
        if (car == null) car = new CarLink();
        connected = car.connect(this);
        ui.post(() -> status.setText(connected ? "Conectado. Se actualiza cada segundo. Abre una puerta o baja una ventana y mira cómo cambia."
                : "No pude conectar con el carro."));
        if (connected) poll();
    }

    private void poll() {
        StringBuilder s = new StringBuilder();
        Integer g = car.getInt(GEAR, 0);
        if (g == null) g = car.getInt(GEAR, 1);
        s.append("Marcha:      ").append(g == null ? "—" : g == 4 ? "P" : g == 8 ? "D" : g == 2 ? "R" : g == 1 ? "N" : String.valueOf(g)).append('\n');
        Float v = car.getFloat(SPEED, 0);
        s.append("Velocidad:   ").append(v == null ? "—" : String.format(java.util.Locale.US, "%.0f km/h", v)).append('\n');
        Float soc = car.getFloat(SOC, 0);
        s.append("Batería:     ").append(soc == null ? "—" : String.format(java.util.Locale.US, "%.0f %%", soc)).append('\n');
        int aeb = car.aebState();
        s.append("Frenado auto: ").append(aeb == 1 ? "encendido" : aeb == 0 ? "apagado" : "—").append('\n');

        s.append("\nPUERTAS (valor crudo; 0 suele ser cerrada)\n");
        for (int i = 0; i < DOOR_AREAS.length; i++) s.append("  ").append(pad(DOOR_NAMES[i])).append(val(car.getInt(DOOR_POS, DOOR_AREAS[i]))).append('\n');
        s.append("SEGUROS (valor crudo)\n");
        for (int i = 0; i < DOOR_AREAS.length; i++) s.append("  ").append(pad(DOOR_NAMES[i])).append(val(car.getInt(DOOR_LOCK, DOOR_AREAS[i]))).append('\n');
        s.append("VENTANAS (valor crudo; la posición)\n");
        for (int i = 0; i < WIN_AREAS.length; i++) s.append("  ").append(pad(WIN_NAMES[i])).append(val(car.getInt(WINDOW_POS, WIN_AREAS[i]))).append('\n');

        s.append("\nAVAS interruptor: ").append(val(car.getInt(AVAS_SWITCH, 0))).append('\n');
        s.append("AVAS volumen:     ").append(val(car.getInt(AVAS_VOLUME, 0))).append('\n');
        s.append("AVAS tipo de sonido (área 0 / 1): ").append(val(car.getInt(AVAS_TYPE, 0))).append(" / ").append(val(car.getInt(AVAS_TYPE, 1))).append('\n');
        s.append("Alarma baja velocidad disponible / fuente: ").append(val(car.getInt(LOW_AVAIL, 0))).append(" / ").append(val(car.getInt(LOW_SRC, 0))).append('\n');
        Integer mode = car.avasMode();
        s.append("AVAS modo (sonido): ").append(mode == null ? "—" : String.valueOf(mode)).append('\n');

        String txt = s.toString();
        lastText = txt;
        ui.post(() -> out.setText(txt));
        bg.postDelayed(tick, 1000);
    }

    private static String pad(String s) {
        StringBuilder b = new StringBuilder(s);
        while (b.length() < 16) b.append(' ');
        return b.toString();
    }

    private static String val(Integer i) { return i == null ? "—" : String.valueOf(i); }

    // ------------------------------------------------------------ AVAS volumen

    private void avasStep(int d) {
        bg.post(() -> {
            if (!connected) { toast("Sin conexión con el carro"); return; }
            Integer cur = car.getInt(AVAS_VOLUME, 0);
            if (cur == null) { toast("No pude leer el volumen del AVAS"); return; }
            android.content.SharedPreferences p = Prefs.get(this);
            if (!p.contains("avas_vol_orig")) p.edit().putInt("avas_vol_orig", cur).apply();
            int orig = p.getInt("avas_vol_orig", cur);
            int target = cur + d;
            if (target < orig) { toast("No bajo el AVAS por debajo del original (" + orig + ")"); return; }
            boolean ok = car.setInt(AVAS_VOLUME, 0, target);
            Integer now = car.getInt(AVAS_VOLUME, 0);
            toast(ok && now != null && now == target ? "AVAS: " + cur + " → " + now + "  (original " + orig + ")"
                    : "El carro no aceptó el cambio (sigue en " + (now == null ? "?" : now) + ")");
        });
    }

    /** Cambia el tipo de sonido (1..3). 0 = volver al tipo que tenía al abrir esto por primera vez. Nunca apaga el sonido. */
    private void avasType(int want) {
        bg.post(() -> {
            if (!connected) { toast("Sin conexión con el carro"); return; }
            int area = -1; Integer cur = null;
            for (int a = 0; a <= 1 && cur == null; a++) { cur = car.getInt(AVAS_TYPE, a); if (cur != null) area = a; }
            if (cur == null) { toast("Este carro no expone el tipo de sonido (no pude leerlo)"); return; }
            android.content.SharedPreferences p = Prefs.get(this);
            if (!p.contains("avas_type_orig") && cur >= 1) p.edit().putInt("avas_type_orig", cur).apply();
            int target = want == 0 ? p.getInt("avas_type_orig", cur) : want;
            if (target < 1 || target > 3) { toast("Tipo no válido (" + target + ")"); return; }
            boolean ok = car.setInt(AVAS_TYPE, area, target);
            Integer now = car.getInt(AVAS_TYPE, area);
            toast(ok && now != null && now == target ? "AVAS tipo: " + cur + " → " + now + "  (original " + p.getInt("avas_type_orig", cur) + ")"
                    : "El carro no aceptó el cambio (sigue en " + (now == null ? "?" : now) + ")");
        });
    }

    /** Prueba de escritura de la posición de la ventana (0 = arriba, 100 = abajo del todo). Solo baja hasta 20 %. */
    private void windowTest(int target) {
        if (target < 0 || target > 20) return;
        bg.post(() -> {
            if (!connected) { toast("Sin conexión con el carro"); return; }
            Integer before = car.getInt(WINDOW_POS, 0x10);
            boolean ok = car.setInt(WINDOW_POS, 0x10, target);
            Integer after = before;
            for (int i = 0; i < 8; i++) {
                try { Thread.sleep(500); } catch (InterruptedException ignored) {}
                after = car.getInt(WINDOW_POS, 0x10);
                if (after != null && after == target) break;
            }
            toast("Ventana: antes " + (before == null ? "?" : before) + ", orden " + (ok ? "enviada" : "rechazada")
                    + ", ahora " + (after == null ? "?" : after) + " (pedí " + target + ")");
        });
    }

    private void avasOriginal() {
        bg.post(() -> {
            android.content.SharedPreferences p = Prefs.get(this);
            if (!p.contains("avas_vol_orig")) { toast("Todavía no cambiaste el volumen"); return; }
            int orig = p.getInt("avas_vol_orig", 0);
            boolean ok = car.setInt(AVAS_VOLUME, 0, orig);
            toast(ok ? "AVAS vuelto al original (" + orig + ")" : "No pude volver al original");
        });
    }

    private void save() {
        try {
            File d = new File("/sdcard/Download");
            d.mkdirs();
            try (FileOutputStream o = new FileOutputStream(new File(d, "ex2lite_carro.txt"))) {
                o.write(lastText.getBytes("UTF-8"));
            }
            toast("Guardado en Descargas/ex2lite_carro.txt");
        } catch (Throwable t) { toast("No pude guardar"); }
    }

    private void toast(String m) { ui.post(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()); }

    // ------------------------------------------------------------ UI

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
