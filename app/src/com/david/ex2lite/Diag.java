package com.david.ex2lite;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaDrm;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Locale;
import java.util.UUID;

/** Informe del equipo para entender por qué el video protegido se traba. No necesita root. */
public final class Diag {
    private static final UUID WIDEVINE = new UUID(0xEDEF8BA979D64ACEL, 0xA3C827DCD51D21EDL);

    private Diag() {}

    public static String run(Context c) {
        StringBuilder s = new StringBuilder();
        s.append("== EQUIPO ==\n");
        s.append("Modelo: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        s.append("Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        s.append("Plataforma: ").append(prop("ro.board.platform")).append("  hw: ").append(Build.HARDWARE).append('\n');
        s.append("CPU: ").append(cpuName()).append("  núcleos: ").append(Runtime.getRuntime().availableProcessors())
                .append("  máx: ").append(maxFreq()).append('\n');
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        if (am != null) am.getMemoryInfo(mi);
        s.append("RAM: ").append(mi.totalMem / 1048576).append(" MB total, ").append(mi.availMem / 1048576).append(" MB libres\n");
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        if (wm != null) {
            wm.getDefaultDisplay().getRealMetrics(dm);
            s.append("Pantalla: ").append(dm.widthPixels).append('x').append(dm.heightPixels)
                    .append("  ").append(Math.round(wm.getDefaultDisplay().getRefreshRate())).append(" Hz\n");
        }

        s.append("\n== VERSION DEL SISTEMA (solo lectura) ==\n");
        s.append("Compilacion: ").append(Build.DISPLAY).append('\n');
        s.append("Version interna: ").append(prop("ro.build.version.incremental")).append("  fecha: ")
                .append(new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date(Build.TIME))).append('\n');
        s.append("Parche de seguridad: ").append(Build.VERSION.SECURITY_PATCH).append('\n');
        s.append("Huella: ").append(Build.FINGERPRINT).append('\n');
        s.append("Estado de arranque: ").append(prop("ro.boot.verifiedbootstate")).append("  bloqueado: ")
                .append(prop("ro.boot.flash.locked")).append("  depurable: ").append(prop("ro.debuggable")).append('\n');
        s.append("-- propiedades de version / ECARX / OTA:\n");
        s.append(root(c, "getprop | grep -i -E 'ecarx|xecar|ota|mcu|hu\\.ver|soft.?ver|sw.?ver|version\\.(base|full)' | head -25"));
        s.append("-- apps de actualizacion instaladas:\n");
        s.append(root(c, "pm list packages 2>/dev/null | grep -i -E 'ota|upgrade|update|ecarx|xecar' | head -20"));

        s.append("\n== AVAS / SONIDO DE ADVERTENCIA (solo lectura) ==\n");
        s.append("-- ajustes del sistema:\n");
        s.append(root(c, "(settings list system; settings list secure; settings list global) 2>/dev/null | grep -i -E 'avas|pedestrian|walker|lowspeed|low_speed|low-speed|warning.?sound|alert.?sound|vehicle.?sound' | head -20"));
        s.append("-- propiedades:\n");
        s.append(root(c, "getprop | grep -i -E 'avas|pedestrian|lowspeed|low_speed' | head -10"));
        s.append("-- apps y servicios:\n");
        s.append(root(c, "pm list packages 2>/dev/null | grep -i -E 'avas|pedestrian|vehiclesound|carsound|ecarx.*(audio|sound)' | head -10; "
                + "service list 2>/dev/null | grep -i -E 'avas|vehicle|carservice|ecarx' | head -15"));
        s.append("-- archivos de sonido:\n");
        s.append(root(c, "find /system/media /system/etc /vendor/etc /vendor/firmware /oem /product /odm -maxdepth 4 -iname '*avas*' 2>/dev/null | head -15"));

        s.append("\n== PUERTAS, VENTANAS Y DATOS DEL CARRO (solo lectura) ==\n");
        s.append("-- servicios del carro:\n");
        s.append(root(c, "service list 2>/dev/null | grep -i -E 'car|vehicle|window|door|body|ecarx' | head -20"));
        s.append("-- ajustes relacionados:\n");
        s.append(root(c, "(settings list system; settings list secure; settings list global) 2>/dev/null | grep -i -E 'window|door|lock|mirror|trunk|auto.?close' | head -25"));
        s.append("-- apps del carro:\n");
        s.append(root(c, "pm list packages 2>/dev/null | grep -i -E 'window|door|vehicle|carservice|ecarx|xecar|body' | head -20"));
        s.append("-- puertas/ventanas segun el servicio del carro:\n");
        String props = root(c, "timeout 7 dumpsys car_service 2>/dev/null | sed -n 's/^Property:\\(0x[0-9a-f]*\\),Property name:\\([A-Za-z0-9_]*\\),access:\\(0x[0-9]\\).*/\\1 \\2 acceso=\\3/p'");
        int total = props.isEmpty() ? 0 : props.split("\n").length;
        try {
            java.io.File d = new java.io.File("/sdcard/Download");
            d.mkdirs();
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(d, "ex2lite_propiedades.txt"))) {
                o.write(props.getBytes("UTF-8"));
            }
        } catch (Throwable ignored) {}
        s.append("Total de propiedades del carro: ").append(total).append(" (lista completa en Descargas/ex2lite_propiedades.txt)\n");
        StringBuilder sel = new StringBuilder();
        for (String l : props.split("\n")) {
            String u = l.toUpperCase(java.util.Locale.ROOT);
            if (u.contains("DOOR") || u.contains("WINDOW") || u.contains("SPEED") || u.contains("GEAR") || u.contains("AVAS")
                    || u.contains("TRUNK") || u.contains("MIRROR") || u.contains("SUNROOF") || u.contains("SOC") || u.contains("BATT")
                    || u.contains("AEB") || u.contains("TPMS") || u.contains("TIRE")) sel.append(l).append('\n');
        }
        s.append(sel.length() == 0 ? "(ninguna coincidencia)\n" : sel.toString());
        s.append("-- propiedades del vehiculo (HAL):\n");
        s.append(root(c, "timeout 5 dumpsys android.hardware.automotive.vehicle@2.0::IVehicle/default 2>/dev/null | grep -i -E 'window|door|speed|battery|soc' | head -20; "
                + "ls /vendor/bin/hw 2>/dev/null | grep -i -E 'vehicle|car|ecarx' | head -10"));

        s.append("\n== AVAS: SONIDOS Y MODO ACTUAL (solo lectura) ==\n");
        s.append(root(c, "ls -l /system/etc/avas 2>/dev/null | head -30"));
        s.append(root(c, "settings get system audio_avas_mode; settings get global audio_avas_mode; settings get secure audio_avas_mode"));
        try {
            CarLink cl = new CarLink();
            cl.connect(c);
            s.append("Modo AVAS segun el carro: ").append(cl.avasMode()).append('\n');
        } catch (Throwable t) { s.append("Modo AVAS segun el carro: no se pudo leer\n"); }

        s.append("\n== DRM (Widevine) ==\n");
        try {
            MediaDrm d = new MediaDrm(WIDEVINE);
            for (String k : new String[]{"vendor", "version", "securityLevel", "hdcpLevel", "maxHdcpLevel", "maxNumberOfSessions"}) {
                String v;
                try { v = d.getPropertyString(k); } catch (Throwable t) { v = "?"; }
                s.append(k).append(": ").append(v).append('\n');
            }
            d.release();
        } catch (Throwable t) {
            s.append("Widevine NO disponible: ").append(t.getClass().getSimpleName()).append('\n');
        }

        s.append("\n== DRM EN EL SISTEMA (solo lectura) ==\n");
        s.append(root(c, "ls -d /vendor/lib64/mediadrm /vendor/lib/mediadrm /system/lib64/mediadrm /system/lib/mediadrm 2>&1; "
                + "ls /vendor/lib64/mediadrm /vendor/lib/mediadrm /system/lib64/mediadrm /system/lib/mediadrm 2>/dev/null; "
                + "ls /vendor/lib64 /system/lib64 /vendor/lib 2>/dev/null | grep -i -E 'wvdrm|widevine|libwv|drmhal|clearkey' | head -12"));
        s.append("-- servicios DRM:\n");
        s.append(root(c, "ls /vendor/bin/hw /system/bin/hw 2>/dev/null | grep -i drm; getprop | grep -i -E 'drm|widevine' | head -8; "
                + "ls /vendor/etc/init /system/etc/init 2>/dev/null | grep -i -E 'drm|widevine'"));
        s.append("-- carpeta de claves Widevine: ").append(root(c, "ls -d /data/vendor/mediadrm /data/mediadrm 2>&1 | head -3"));

        s.append("\n== SERVICIOS ==\n");
        s.append("Google Play Services: ").append(has(c, "com.google.android.gms")).append('\n');
        s.append("Google Play Store: ").append(has(c, "com.android.vending")).append('\n');
        s.append("WebView (Google): ").append(has(c, "com.google.android.webview")).append('\n');
        s.append("WebView (Android): ").append(has(c, "com.android.webview")).append('\n');

        s.append("\n== DECODIFICADORES DE VIDEO ==\n");
        s.append("(HW = chip de video; SW = por software, usa el procesador)\n");
        try {
            MediaCodecInfo[] all = new MediaCodecList(MediaCodecList.ALL_CODECS).getCodecInfos();
            for (MediaCodecInfo ci : all) {
                if (ci.isEncoder()) continue;
                for (String t : ci.getSupportedTypes()) {
                    String lt = t.toLowerCase(Locale.ROOT);
                    if (!(lt.contains("avc") || lt.contains("hevc") || lt.contains("vp9") || lt.contains("av01") || lt.contains("vp8"))) continue;
                    String n = ci.getName(), ln = n.toLowerCase(Locale.ROOT);
                    boolean sw = ln.startsWith("omx.google.") || ln.startsWith("c2.android.") || ln.startsWith("c2.google.") || ln.contains(".sw.");
                    String max = "?", secure = "";
                    try {
                        MediaCodecInfo.CodecCapabilities cap = ci.getCapabilitiesForType(t);
                        MediaCodecInfo.VideoCapabilities vc = cap.getVideoCapabilities();
                        max = vc.getSupportedWidths().getUpper() + "x" + vc.getSupportedHeights().getUpper();
                        if (cap.isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_SecurePlayback)) secure = " [seguro]";
                    } catch (Throwable ignored) {}
                    s.append(sw ? "SW " : "HW ").append(t.replace("video/", "")).append("  ").append(n)
                            .append("  hasta ").append(max).append(secure).append('\n');
                }
            }
        } catch (Throwable t) {
            s.append("No pude leer los decodificadores: ").append(t.getMessage()).append('\n');
        }
        return s.toString();
    }

    private static String root(Context c, String cmd) {
        try {
            String o = RootShell.run(8000, cmd);
            return (o == null || o.trim().isEmpty()) ? "(nada)\n" : o.trim() + "\n";
        } catch (Throwable t) { return "(sin root: " + t.getMessage() + ")\n"; }
    }

    private static String has(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return "sí"; }
        catch (PackageManager.NameNotFoundException e) { return "NO"; }
    }

    private static String prop(String k) {
        try {
            Object o = Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, k);
            return o == null || o.toString().isEmpty() ? "?" : o.toString();
        } catch (Throwable t) { return "?"; }
    }

    private static String cpuName() {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/cpuinfo"))) {
            String l, name = null;
            while ((l = r.readLine()) != null) {
                String ll = l.toLowerCase(Locale.ROOT);
                if (ll.startsWith("hardware") || ll.startsWith("model name")) { name = l.substring(l.indexOf(':') + 1).trim(); }
            }
            return name != null ? name : "?";
        } catch (Throwable t) { return "?"; }
    }

    private static String maxFreq() {
        long best = 0;
        for (int i = 0; i < 16; i++) {
            File f = new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
            if (!f.exists()) continue;
            try (BufferedReader r = new BufferedReader(new FileReader(f))) {
                best = Math.max(best, Long.parseLong(r.readLine().trim()));
            } catch (Throwable ignored) {}
        }
        return best > 0 ? (best / 1000) + " MHz" : "?";
    }
}
