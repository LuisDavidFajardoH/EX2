package com.david.ex2lite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Dibujo del carro visto desde arriba: puertas (abiertas/cerradas), seguros y posición de las ventanas. */
public class CarDiagram extends View {
    /** Estado: puerta -1 desconocido, 1 abierta, 2 cerrada. Seguro -1/0/1. Ventana -1 o 0..100. */
    public final int[] door = {-1, -1, -1, -1};
    public final int[] lock = {-1, -1, -1, -1};
    public final int[] win = {-1, -1, -1, -1};
    public int hood = -1, trunk = -1;

    private final int accent, white, dim, danger;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public CarDiagram(Context c, int accent, int white, int dim, int danger) {
        super(c);
        this.accent = accent; this.white = white; this.dim = dim; this.danger = danger;
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float ch = h * 0.96f, cw = ch * 0.46f;
        if (cw > w * 0.62f) { cw = w * 0.62f; ch = cw / 0.46f; }
        float cx = w / 2f, top = (h - ch) / 2f, left = cx - cw / 2f, right = cx + cw / 2f;

        // carrocería
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x22FFFFFF);
        r.set(left, top, right, top + ch);
        c.drawRoundRect(r, cw * 0.30f, cw * 0.30f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2));
        p.setColor(0x66FFFFFF);
        c.drawRoundRect(r, cw * 0.30f, cw * 0.30f, p);

        // parabrisas, techo y luneta
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x33000000);
        r.set(left + cw * 0.16f, top + ch * 0.18f, right - cw * 0.16f, top + ch * 0.29f);
        c.drawRoundRect(r, dp(8), dp(8), p);
        r.set(left + cw * 0.16f, top + ch * 0.77f, right - cw * 0.16f, top + ch * 0.86f);
        c.drawRoundRect(r, dp(8), dp(8), p);
        p.setColor(0x14FFFFFF);
        r.set(left + cw * 0.20f, top + ch * 0.31f, right - cw * 0.20f, top + ch * 0.75f);
        c.drawRoundRect(r, dp(10), dp(10), p);

        // capó y baúl
        flap(c, left + cw * 0.18f, top + ch * 0.03f, cw * 0.64f, ch * 0.11f, hood);
        flap(c, left + cw * 0.18f, top + ch * 0.88f, cw * 0.64f, ch * 0.09f, trunk);

        // puertas: 0 del. izq, 1 del. der, 2 tras. izq, 3 tras. der
        float dw = cw * 0.20f, fy = top + ch * 0.31f, fl = ch * 0.20f, ry = top + ch * 0.53f, rl = ch * 0.20f;
        door(c, 0, left, fy, dw, fl, true);
        door(c, 1, right - dw, fy, dw, fl, false);
        door(c, 2, left, ry, dw, rl, true);
        door(c, 3, right - dw, ry, dw, rl, false);

        // rótulos
        p.setStyle(Paint.Style.FILL);
        p.setColor(dim);
        p.setTextSize(dp(11));
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText("FRENTE", cx, top - dp(2) + dp(11), p);
    }

    private void flap(Canvas c, float x, float y, float w, float h, int st) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(st == 1 ? danger : st == 2 ? 0x33FFFFFF : 0x14FFFFFF);
        r.set(x, y, x + w, y + h);
        c.drawRoundRect(r, dp(8), dp(8), p);
    }

    private void door(Canvas c, int i, float x, float y, float w, float len, boolean leftSide) {
        int st = door[i];
        c.save();
        if (st == 1) c.rotate(leftSide ? 58 : -58, leftSide ? x + w : x, y);   // la puerta abierta "gira" hacia afuera
        p.setStyle(Paint.Style.FILL);
        p.setColor(st == 1 ? danger : st == 2 ? (accent & 0x00FFFFFF) | 0x66000000 : 0x22FFFFFF);
        r.set(x, y, x + w, y + len);
        c.drawRoundRect(r, dp(8), dp(8), p);
        if (st != 1) {
            // ventana: franja interior que se llena según lo bajada que está (0 arriba, 100 abajo)
            float tx = x + w * (leftSide ? 0.30f : 0.70f) - dp(4);
            p.setColor(0x33000000);
            r.set(tx, y + len * 0.10f, tx + dp(8), y + len * 0.90f);
            c.drawRoundRect(r, dp(4), dp(4), p);
            if (win[i] > 0) {
                p.setColor(white);
                float f = Math.min(100, win[i]) / 100f;
                r.set(tx, y + len * 0.10f, tx + dp(8), y + len * (0.10f + 0.80f * f));
                c.drawRoundRect(r, dp(4), dp(4), p);
            }
        }
        c.restore();
        // seguro (queda fijo, no gira con la puerta)
        if (st != 1) {
            float cx = x + w * (leftSide ? 0.76f : 0.24f), cy = y + len * 0.5f;
            if (lock[i] == 1) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(accent);
                c.drawCircle(cx, cy, dp(5), p);
            } else if (lock[i] == 0) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2));
                p.setColor(dim);
                c.drawCircle(cx, cy, dp(5), p);
            }
        }
    }
}
