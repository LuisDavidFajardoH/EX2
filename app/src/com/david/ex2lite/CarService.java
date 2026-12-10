package com.david.ex2lite;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.Log;

/**
 * Servicio de reglas del carro (en segundo plano mientras haya alguna activa):
 * 1) Ventana al abrir la puerta. 2) Al encender el carro (o al arrancar la pantalla con el carro listo)
 * deja el modo de manejo, la regeneración y el AEB como pediste, durante 45 s, solo en P.
 *
 * Detalle de la ventana: regla "ventana al abrir la puerta": al abrir una puerta con el carro en P, su ventana (si está
 * totalmente arriba) baja un poco; cuando la puerta queda totalmente cerrada vuelve a donde estaba.
 * Solo BAJA al abrir; solo SUBE después de ver la puerta cerrada 1 s, y solo si la ventana sigue
 * donde la dejamos (si la moviste tú, no se toca). El antipinzamiento del carro sigue activo.
 */
public class CarService extends Service {
    static final String T = "EX2Lite";
    static final int DOOR_POS = 0x264020a9, WINDOW_POS = 0x234020ab;
    static final int[] DOOR = {0x1, 0x4, 0x10, 0x40};
    static final int[] WIN = {0x10, 0x40, 0x100, 0x400};
    static final int[] PCTS = {5, 8, 12, 15};
    static final int OPEN = 1, CLOSED = 2;
    static final long TICK = 250, CLOSE_STABLE_MS = 300, RETRY_MS = 8000;

    private HandlerThread thread;
    private Handler h;
    private CarLink car;
    private boolean connected;
    private long nextTry;
    private final int[] lowered = {-1, -1, -1, -1};   // posición a la que la bajamos, -1 = no tocada
    private final int[] orig = {0, 0, 0, 0};
    private final long[] closedSince = {0, 0, 0, 0};
    static final int EPTREADY = 0x2140a140;
    static final long APPLY_WINDOW_MS = 45_000;
    private Integer lastReady = null;
    private boolean lastGearKnown = false, confirmedLogged = false;
    private long nextSlow, nextApply, applyUntil;

    /** Arranca o detiene el servicio según la regla. */
    public static void sync(Context c) {
        SharedPreferences p = Prefs.get(c);
        Intent i = new Intent(c, CarService.class);
        try {
            if (Rules.carRulesOn(p)) c.startForegroundService(i);
            else c.stopService(i);
        } catch (Throwable t) { Log.w(T, "win sync", t); }
    }

    @Override public void onCreate() {
        super.onCreate();
        startForeground(2, notif());
        thread = new HandlerThread("ex2lite-win");
        thread.start();
        h = new Handler(thread.getLooper());
        car = new CarLink();
        h.post(this::tick);
    }

    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }

    private void tick() {
        try {
            SharedPreferences p = Prefs.get(this);
            if (!Rules.carRulesOn(p)) { stopSelf(); return; }
            long now = System.currentTimeMillis();
            if (!connected) {
                if (now >= nextTry) {
                    connected = car.connect(this);
                    nextTry = now + RETRY_MS;
                }
            } else {
                if (p.getBoolean(Rules.WIN_ON, false)) {
                    int target = PCTS[Math.max(1, Math.min(4, p.getInt(Rules.WIN_LVL, 2))) - 1];
                    step(target, now);
                }
                if (now >= nextSlow) { nextSlow = now + 1000; slow(now); }
                if (now < applyUntil && now >= nextApply) { nextApply = now + 2000; enforce(); }
            }
        } catch (Throwable t) { Log.w(T, "win tick", t); }
        h.postDelayed(this::tick, TICK);
    }

    /** Cada segundo: detecta el encendido (carro listo o marcha que pasa a estar disponible) y abre la ventana de aplicación. */
    private void slow(long now) {
        Integer r = car.getInt(EPTREADY, 0);
        boolean ready = r != null && r != 0, prev = lastReady != null && lastReady != 0;
        if (ready && !prev) trigger(now, "encendido");
        lastReady = r;
        Integer g = car.getInt(CarLink.GEAR, 0);
        if (g == null) g = car.getInt(CarLink.GEAR, 1);
        boolean known = g != null;
        if (known && !lastGearKnown) trigger(now, "marcha disponible");
        lastGearKnown = known;
    }

    private void trigger(long now, String why) {
        if (now < applyUntil) return;
        Log.i(T, "reglas del carro: " + why);
        applyUntil = now + APPLY_WINDOW_MS;
        nextApply = 0;
        confirmedLogged = false;
    }

    /** Deja el carro como pediste. Se repite durante la ventana por si el carro cambia el modo después de arrancar. */
    private void enforce() {
        SharedPreferences p = Prefs.get(this);
        if (!car.inParkOrUnknown()) return;
        boolean allOk = true, changed = false;
        String[] dn = {"ECO", "COMFORT", "SPORT"}, rn = {"BAJA", "MEDIA", "ALTA"};
        StringBuilder txt = new StringBuilder();
        if (p.getBoolean(Rules.DRIVE_ON, false)) {
            int want = Math.max(1, Math.min(3, p.getInt(Rules.DRIVE, 2)));
            int cur = car.drive();
            if (cur != want) { changed |= car.setDrive(want); allOk = false; }
            txt.append(dn[want - 1]);
        }
        if (p.getBoolean(Rules.REGEN_ON, false)) {
            int want = Math.max(1, Math.min(3, p.getInt(Rules.REGEN, 2)));
            int cur = car.regen();
            if (cur != want) { changed |= car.setRegen(want); allOk = false; }
            if (txt.length() > 0) txt.append(" · ");
            txt.append("regeneración ").append(rn[want - 1]);
        }
        if (p.getBoolean(Rules.AEB_ON, false) && car.aebState() == 0) { changed |= car.setAebOn(); allOk = false; }
        if (txt.length() == 0) return;
        if (changed || (allOk && !confirmedLogged)) {
            String hm = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date());
            p.edit().putString(Rules.LAST_TXT, hm + "  " + txt + (allOk ? " (ya estaba así)" : " (aplicado)")).apply();
            if (allOk) confirmedLogged = true;
        }
    }

    private void step(int target, long now) {
        for (int i = 0; i < DOOR.length; i++) {
            Integer d = car.getInt(DOOR_POS, DOOR[i]);
            if (d == null) continue;
            if (d == OPEN) {
                closedSince[i] = 0;
                if (lowered[i] < 0 && car.inParkOrUnknown()) {
                    Integer w = car.getInt(WINDOW_POS, WIN[i]);
                    if (w != null && w <= 1) {          // solo si está totalmente arriba
                        orig[i] = w;
                        if (car.setInt(WINDOW_POS, WIN[i], target)) {
                            lowered[i] = target;
                            Log.i(T, "ventana " + i + " baja a " + target);
                        }
                    }
                }
            } else if (d == CLOSED && lowered[i] >= 0) {
                if (closedSince[i] == 0) closedSince[i] = now;
                else if (now - closedSince[i] >= CLOSE_STABLE_MS) {
                    Integer w = car.getInt(WINDOW_POS, WIN[i]);
                    if (w != null && Math.abs(w - lowered[i]) <= 3) {   // sigue donde la dejamos
                        car.setInt(WINDOW_POS, WIN[i], orig[i]);
                        Log.i(T, "ventana " + i + " vuelve a " + orig[i]);
                    }
                    lowered[i] = -1;
                    closedSince[i] = 0;
                }
            }
        }
    }

    private Notification notif() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            NotificationChannel ch = new NotificationChannel("ex2lite", "EX2 Lite", NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        return new Notification.Builder(this, "ex2lite")
                .setContentTitle("EX2 Lite")
                .setContentText("Reglas del carro activas")
                .setSmallIcon(android.R.drawable.ic_menu_preferences)
                .build();
    }

    @Override public void onDestroy() {
        if (thread != null) thread.quitSafely();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
