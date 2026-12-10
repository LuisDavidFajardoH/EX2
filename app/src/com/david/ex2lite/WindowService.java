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
 * Regla "ventana al abrir la puerta": al abrir una puerta con el carro en P, su ventana (si está
 * totalmente arriba) baja un poco; cuando la puerta queda totalmente cerrada vuelve a donde estaba.
 * Solo BAJA al abrir; solo SUBE después de ver la puerta cerrada 1 s, y solo si la ventana sigue
 * donde la dejamos (si la moviste tú, no se toca). El antipinzamiento del carro sigue activo.
 */
public class WindowService extends Service {
    static final String T = "EX2Lite";
    static final int DOOR_POS = 0x264020a9, WINDOW_POS = 0x234020ab;
    static final int[] DOOR = {0x1, 0x4, 0x10, 0x40};
    static final int[] WIN = {0x10, 0x40, 0x100, 0x400};
    static final int[] PCTS = {5, 8, 12, 15};
    static final int OPEN = 1, CLOSED = 2;
    static final long TICK = 600, CLOSE_STABLE_MS = 1000, RETRY_MS = 8000;

    private HandlerThread thread;
    private Handler h;
    private CarLink car;
    private boolean connected;
    private long nextTry;
    private final int[] lowered = {-1, -1, -1, -1};   // posición a la que la bajamos, -1 = no tocada
    private final int[] orig = {0, 0, 0, 0};
    private final long[] closedSince = {0, 0, 0, 0};

    /** Arranca o detiene el servicio según la regla. */
    public static void sync(Context c) {
        SharedPreferences p = Prefs.get(c);
        Intent i = new Intent(c, WindowService.class);
        try {
            if (p.getBoolean(Rules.WIN_ON, false)) c.startForegroundService(i);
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
            if (!p.getBoolean(Rules.WIN_ON, false)) { stopSelf(); return; }
            long now = System.currentTimeMillis();
            if (!connected) {
                if (now >= nextTry) {
                    connected = car.connect(this);
                    nextTry = now + RETRY_MS;
                }
            } else {
                int target = PCTS[Math.max(1, Math.min(4, p.getInt(Rules.WIN_LVL, 2))) - 1];
                step(target, now);
            }
        } catch (Throwable t) { Log.w(T, "win tick", t); }
        h.postDelayed(this::tick, TICK);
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
                .setContentText("Ventanas al abrir puertas")
                .setSmallIcon(android.R.drawable.ic_menu_preferences)
                .build();
    }

    @Override public void onDestroy() {
        if (thread != null) thread.quitSafely();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
