package com.david.ex2lite;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/** Reglas de arranque: volumen, Wi-Fi y una app que se abre sola al encender el carro. */
public final class Rules {
    static final String T = "EX2Lite";
    public static final String VOL_ON = "rule_vol_on", VOL = "rule_vol";
    public static final String WIFI_ON = "rule_wifi_on", WIFI_SSID = "rule_wifi_ssid";
    public static final String APP_ON = "rule_app_on", APP_PKG = "rule_app_pkg";
    public static final String LAST = "rule_last";
    static final long MIN_GAP_MS = 10 * 60 * 1000;
    static final long DELAY_MS = 12_000;

    private Rules() {}

    public static boolean anyOn(SharedPreferences p) {
        return p.getBoolean(VOL_ON, false) || p.getBoolean(WIFI_ON, false)
                || (p.getBoolean(APP_ON, false) && !p.getString(APP_PKG, "").isEmpty());
    }

    /** Devuelve true si toca ejecutar las reglas ahora (y anota la hora para no repetirlas en 10 min). */
    public static synchronized boolean due(Context c) {
        SharedPreferences p = Prefs.get(c);
        if (!anyOn(p)) return false;
        long now = System.currentTimeMillis(), last = p.getLong(LAST, 0);
        if (now - last < MIN_GAP_MS && now >= last) return false;
        p.edit().putLong(LAST, now).apply();
        return true;
    }

    /** Ejecuta las reglas activas. Llamar desde un hilo (puede esperar unos segundos). */
    public static String apply(Context c) {
        SharedPreferences p = Prefs.get(c);
        StringBuilder out = new StringBuilder();
        try {
            if (p.getBoolean(VOL_ON, false)) {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int pct = Math.max(0, Math.min(100, p.getInt(VOL, 30)));
                am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * pct / 100f), 0);
                out.append("Volumen ").append(pct).append("%. ");
            }
        } catch (Throwable t) { Log.w(T, "regla volumen", t); out.append("Volumen: falló. "); }
        try {
            if (p.getBoolean(WIFI_ON, false)) {
                WifiManager wm = NetInfo.wifi(c);
                if (wm != null) {
                    if (!wm.isWifiEnabled()) wm.setWifiEnabled(true);
                    for (int i = 0; i < 16 && !wm.isWifiEnabled(); i++) Thread.sleep(500);
                    String ssid = p.getString(WIFI_SSID, "");
                    int id = ssid.isEmpty() ? -1 : NetInfo.savedId(c, ssid);
                    if (id >= 0) wm.enableNetwork(id, true);
                    wm.reconnect();
                    out.append("Wi-Fi ").append(ssid.isEmpty() ? "reconectando. " : "→ " + ssid + ". ");
                }
            }
        } catch (Throwable t) { Log.w(T, "regla wifi", t); out.append("Wi-Fi: falló. "); }
        try {
            String pkg = p.getString(APP_PKG, "");
            if (p.getBoolean(APP_ON, false) && !pkg.isEmpty() && !pkg.equals(c.getPackageName())) {
                Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(i);
                    out.append("App abierta. ");
                } else out.append("La app elegida ya no está instalada. ");
            }
        } catch (Throwable t) { Log.w(T, "regla app", t); out.append("App: falló. "); }
        return out.length() == 0 ? "No hay reglas activas." : out.toString().trim();
    }

    /** Nombres de las redes Wi-Fi guardadas en la pantalla. */
    public static List<String> savedNetworks(Context c) {
        List<String> r = new ArrayList<>();
        try {
            WifiManager wm = NetInfo.wifi(c);
            List<WifiConfiguration> cfg = wm == null ? null : wm.getConfiguredNetworks();
            if (cfg != null) for (WifiConfiguration w : cfg) {
                if (w.SSID != null) {
                    String n = w.SSID.replace("\"", "");
                    if (!n.isEmpty() && !r.contains(n)) r.add(n);
                }
            }
        } catch (Throwable ignored) {}
        return r;
    }
}
