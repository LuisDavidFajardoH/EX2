package com.david.ex2lite;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.function.IntFunction;

/** Página CARRO de la landing: puertas, ventanas, marcha, batería y ajustes, en vivo (1 s). Solo lectura. */
public final class CarPanel {
    static final int DOOR_POS = 0x264020a9, DOOR_LOCK = 0x264020aa, WINDOW_POS = 0x234020ab;
    static final int GEAR = 289408001, SPEED = 291504647, SOC = 557885165;
    static final int[] DOOR_AREAS = {0x1, 0x4, 0x10, 0x40};
    static final int[] WIN_AREAS = {0x10, 0x40, 0x100, 0x400};
    static final String[] NAMES = {"Delantera izq.", "Delantera der.", "Trasera izq.", "Trasera der."};
    static final String[] DRIVE = {"ECO", "COMFORT", "SPORT"}, REGEN = {"BAJA", "MEDIA", "ALTA"};

    private final Context ctx;
    private final int accent, white, dim, danger;
    private final Typeface fXB, fSB;
    private final float ts;
    private final IntFunction<Drawable> card;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread ht;
    private Handler bg;
    private CarLink car;
    private boolean connected, running;
    private String lastText = "";

    private final CarDiagram diagram;
    private final TextView status, gear, speed, socTxt, aebTxt, driveTxt, regenTxt, hoodTxt;
    private final View socFill, socRest;
    private final TextView[][] rows = new TextView[4][4];
    private final View root;

    public CarPanel(Context c, int accent, int white, int dim, int danger, Typeface fXB, Typeface fSB,
                    float textScale, IntFunction<Drawable> card, Runnable onRules) {
        this.ctx = c; this.accent = accent; this.white = white; this.dim = dim; this.danger = danger;
        this.fXB = fXB; this.fSB = fSB; this.ts = textScale; this.card = card;

        LinearLayout page = new LinearLayout(c);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        page.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));

        // ---- tarjeta 1: dibujo del carro
        LinearLayout c1 = box();
        c1.addView(title("PUERTAS Y VENTANAS"));
        diagram = new CarDiagram(c, accent, white, dim, danger);
        c1.addView(diagram, new LinearLayout.LayoutParams(-1, 0, 1));
        c1.addView(text("Naranja: cerrada   ·   Rojo: abierta   ·   Punto: seguro   ·   Barra blanca: ventana abajo", 11, dim, null));
        row.addView(c1, lp(1.05f, 0));

        // ---- tarjeta 2: marcha / velocidad / batería / ajustes
        LinearLayout c2 = box();
        c2.addView(title("ESTADO"));
        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        gear = text("—", 64, white, fXB);
        gear.setGravity(Gravity.CENTER);
        gear.setBackground(rounded((accent & 0x00FFFFFF) | 0x33000000, accent, 22));
        top.addView(gear, new LinearLayout.LayoutParams(dp(110), dp(110)));
        LinearLayout sp = new LinearLayout(c);
        sp.setOrientation(LinearLayout.VERTICAL);
        sp.setPadding(dp(20), 0, 0, 0);
        speed = text("— km/h", 34, white, fXB);
        sp.addView(speed);
        sp.addView(text("VELOCIDAD", 11, dim, fSB));
        top.addView(sp, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = dp(10);
        c2.addView(top, tl);

        LinearLayout bat = new LinearLayout(c);
        bat.setGravity(Gravity.CENTER_VERTICAL);
        bat.addView(text("BATERÍA", 12, dim, fSB), new LinearLayout.LayoutParams(0, -2, 1));
        socTxt = text("—", 22, white, fXB);
        bat.addView(socTxt);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = dp(18);
        c2.addView(bat, bl);
        LinearLayout bar = new LinearLayout(c);
        bar.setBackground(rounded(0x22FFFFFF, 0, 8));
        socFill = new View(c);
        socFill.setBackground(rounded(accent, 0, 8));
        socRest = new View(c);
        bar.addView(socFill, new LinearLayout.LayoutParams(0, -1, 0));
        bar.addView(socRest, new LinearLayout.LayoutParams(0, -1, 100));
        LinearLayout.LayoutParams brl = new LinearLayout.LayoutParams(-1, dp(14));
        brl.topMargin = dp(8);
        c2.addView(bar, brl);

        aebTxt = kv(c2, "FRENADO AUTOMÁTICO");
        driveTxt = kv(c2, "MODO DE MANEJO");
        regenTxt = kv(c2, "REGENERACIÓN");
        row.addView(c2, lp(0.95f, 16));

        // ---- tarjeta 3: detalle por puerta
        LinearLayout c3 = box();
        c3.addView(title("DETALLE"));
        c3.addView(detailRow(null, true));
        for (int i = 0; i < 4; i++) c3.addView(detailRow(i, false));
        hoodTxt = text("", 13, dim, null);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.topMargin = dp(14);
        c3.addView(hoodTxt, hl);
        row.addView(c3, lp(1.1f, 16));

        // ---- barra inferior
        LinearLayout bottom = new LinearLayout(c);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        status = text("Conectando con el carro...", 12, dim, null);
        bottom.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        bottom.addView(pill("GUARDAR INFORME", this::save), new LinearLayout.LayoutParams(-2, dp(46)));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, dp(46));
        rl.leftMargin = dp(12);
        bottom.addView(pill("REGLAS DE ARRANQUE", onRules), rl);
        LinearLayout.LayoutParams bt = new LinearLayout.LayoutParams(-1, -2);
        bt.topMargin = dp(14);
        page.addView(bottom, bt);

        root = page;
    }

    public View view() { return root; }

    public void start() {
        if (running) return;
        running = true;
        if (ht == null) { ht = new HandlerThread("ex2lite-carpanel"); ht.start(); bg = new Handler(ht.getLooper()); }
        bg.post(this::loop);
    }

    public void stop() {
        running = false;
        if (bg != null) bg.removeCallbacksAndMessages(null);
    }

    private void loop() {
        if (!running) return;
        try {
            if (car == null) car = new CarLink();
            if (!connected) {
                connected = car.connect(ctx);
                String m = connected ? "Conectado. Se actualiza cada segundo." : "No pude conectar con el carro. Reintentando...";
                ui.post(() -> status.setText(m));
            }
            if (connected) poll();
        } catch (Throwable t) { /* se reintenta en el siguiente ciclo */ }
        if (running) bg.postDelayed(this::loop, connected ? 1000 : 4000);
    }

    private void poll() {
        int[] dr = new int[4], lk = new int[4], wn = new int[4];
        for (int i = 0; i < 4; i++) {
            dr[i] = n(car.getInt(DOOR_POS, DOOR_AREAS[i]));
            lk[i] = n(car.getInt(DOOR_LOCK, DOOR_AREAS[i]));
            wn[i] = n(car.getInt(WINDOW_POS, WIN_AREAS[i]));
        }
        int hood = n(car.getInt(DOOR_POS, 0x10000000)), trunk = n(car.getInt(DOOR_POS, 0x20000000));
        Integer g = car.getInt(GEAR, 0);
        if (g == null) g = car.getInt(GEAR, 1);
        Float v = car.getFloat(SPEED, 0);
        Float soc = car.getFloat(SOC, 0);
        int aeb = car.aebState(), drive = car.drive(), regen = car.regen();

        final String gs = g == null ? "—" : g == 4 ? "P" : g == 8 ? "D" : g == 2 ? "R" : g == 1 ? "N" : String.valueOf(g);
        final String vs = v == null ? "— km/h" : String.format(Locale.US, "%.0f km/h", Math.abs(v));
        final int socPct = soc == null ? -1 : Math.max(0, Math.min(100, Math.round(soc)));
        final String as = aeb == 1 ? "ENCENDIDO" : aeb == 0 ? "APAGADO" : "—";
        final String ds = drive >= 1 && drive <= 3 ? DRIVE[drive - 1] : "—";
        final String rs = regen >= 1 && regen <= 3 ? REGEN[regen - 1] : "—";

        StringBuilder rep = new StringBuilder();
        rep.append("Marcha: ").append(gs).append("\nVelocidad: ").append(vs).append("\nBatería: ").append(socPct < 0 ? "—" : socPct + " %")
                .append("\nFrenado automático: ").append(as).append("\nModo: ").append(ds).append("\nRegeneración: ").append(rs).append('\n');
        for (int i = 0; i < 4; i++)
            rep.append(NAMES[i]).append(": puerta ").append(doorTxt(dr[i])).append(", ").append(lockTxt(lk[i]))
                    .append(", ventana ").append(wn[i] < 0 ? "—" : wn[i] + " %").append('\n');
        rep.append("Capó (crudo): ").append(hood).append("  Baúl (crudo): ").append(trunk).append('\n');
        lastText = rep.toString();

        ui.post(() -> {
            for (int i = 0; i < 4; i++) {
                diagram.door[i] = dr[i]; diagram.lock[i] = lk[i]; diagram.win[i] = wn[i];
                rows[i][1].setText(doorTxt(dr[i]));
                rows[i][1].setTextColor(dr[i] == 1 ? danger : white);
                rows[i][2].setText(lockTxt(lk[i]));
                rows[i][3].setText(wn[i] < 0 ? "—" : wn[i] + " %");
            }
            diagram.hood = hood; diagram.trunk = trunk;
            diagram.invalidate();
            hoodTxt.setText("Capó: " + doorTxt(hood) + "    ·    Baúl: " + doorTxt(trunk));
            gear.setText(gs);
            speed.setText(vs);
            socTxt.setText(socPct < 0 ? "—" : socPct + " %");
            ((LinearLayout.LayoutParams) socFill.getLayoutParams()).weight = Math.max(0, socPct);
            ((LinearLayout.LayoutParams) socRest.getLayoutParams()).weight = socPct < 0 ? 100 : 100 - socPct;
            socFill.requestLayout();
            aebTxt.setText(as); driveTxt.setText(ds); regenTxt.setText(rs);
        });
    }

    private static int n(Integer i) { return i == null ? -1 : i; }
    private static String doorTxt(int d) { return d == 1 ? "ABIERTA" : d == 2 ? "CERRADA" : "—"; }
    private static String lockTxt(int l) { return l == 1 ? "CON SEGURO" : l == 0 ? "SIN SEGURO" : "—"; }

    private void save() {
        try {
            File d = new File("/sdcard/Download");
            d.mkdirs();
            try (FileOutputStream o = new FileOutputStream(new File(d, "ex2lite_carro.txt"))) { o.write(lastText.getBytes("UTF-8")); }
            toast("Guardado en Descargas/ex2lite_carro.txt");
        } catch (Throwable t) { toast("No pude guardar"); }
    }

    private void toast(String m) { ui.post(() -> Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()); }

    // ------------------------------------------------------------ piezas de UI

    private int dp(int v) { return Math.round(v * ctx.getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color, Typeface f) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp * ts);
        if (f != null) t.setTypeface(f);
        return t;
    }

    private TextView title(String s) {
        TextView t = text(s, 13, accent, fSB);
        t.setLetterSpacing(0.14f);
        t.setPadding(0, 0, 0, dp(8));
        return t;
    }

    private LinearLayout box() {
        LinearLayout b = new LinearLayout(ctx);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(dp(20), dp(16), dp(20), dp(16));
        b.setBackground(card.apply(22));
        return b;
    }

    private LinearLayout.LayoutParams lp(float weight, int leftDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        l.leftMargin = dp(leftDp);
        return l;
    }

    private GradientDrawable rounded(int fill, int stroke, int rDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(rDp));
        if (stroke != 0) g.setStroke(dp(2), stroke);
        return g;
    }

    /** Fila "ETIQUETA ........ valor" y devuelve el TextView del valor. */
    private TextView kv(LinearLayout parent, String label) {
        LinearLayout r = new LinearLayout(ctx);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), 0, dp(14), 0);
        r.setBackground(rounded(0x14FFFFFF, 0, 12));
        r.addView(text(label, 12, dim, fSB), new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = text("—", 16, white, fXB);
        r.addView(v);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, dp(46));
        l.topMargin = dp(10);
        parent.addView(r, l);
        return v;
    }

    private LinearLayout detailRow(Integer idx, boolean header) {
        LinearLayout r = new LinearLayout(ctx);
        r.setGravity(Gravity.CENTER_VERTICAL);
        String[] heads = {"", "PUERTA", "SEGURO", "VENTANA"};
        float[] w = {1.25f, 1f, 1.1f, 0.8f};
        for (int k = 0; k < 4; k++) {
            TextView t = header ? text(heads[k], 10, dim, fSB) : text(k == 0 ? NAMES[idx] : "—", k == 0 ? 14 : 13, k == 0 ? white : white, k == 0 ? fSB : null);
            if (!header) rows[idx][k] = t;
            r.addView(t, new LinearLayout.LayoutParams(0, -2, w[k]));
        }
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, header ? dp(24) : 0, header ? 0 : 1);
        r.setLayoutParams(l);
        if (!header) r.setBackground(rounded(0x00000000, 0, 0));
        return r;
    }

    private TextView pill(String s, Runnable on) {
        TextView t = text(s, 12, white, fSB);
        t.setGravity(Gravity.CENTER);
        t.setLetterSpacing(0.1f);
        t.setPadding(dp(22), 0, dp(22), 0);
        t.setBackground(rounded(0x26FFFFFF, 0, 24));
        t.setOnClickListener(v -> on.run());
        return t;
    }
}
