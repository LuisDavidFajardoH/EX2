package com.david.ex2lite;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Catálogo de apps extra (apps/apps.json en el repo). Descarga el APK, verifica el SHA-256
 * e instala con el adbd local como root, igual que el actualizador.
 */
public final class AppInstaller {
    static final String T = "EX2Lite";
    public static final String CATALOG_URL =
            "https://raw.githubusercontent.com/LuisDavidFajardoH/ex2/main/apps/apps.json";

    public static final class Entry {
        public String id, name, desc, pkg, versionName, apkUrl, sha256;
        public int versionCode;
    }

    public interface Progress { void on(int percent); }

    private AppInstaller() {}

    public static List<Entry> catalog() throws Exception {
        JSONArray arr = new JSONObject(get(CATALOG_URL, 12000)).getJSONArray("apps");
        List<Entry> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Entry e = new Entry();
            e.id = o.getString("id");
            e.name = o.getString("name");
            e.desc = o.optString("desc", "");
            e.pkg = o.getString("package");
            e.versionName = o.optString("versionName", "");
            e.versionCode = o.optInt("versionCode", 0);
            e.apkUrl = o.getString("apkUrl");
            e.sha256 = o.getString("sha256").trim().toLowerCase(Locale.ROOT);
            out.add(e);
        }
        return out;
    }

    /** Busca .apk en las memorias USB (raíz y hasta 2 niveles) y en Descargas. */
    public static List<File> findUsbApks() {
        List<File> roots = new ArrayList<>();
        File[] vols = new File("/storage").listFiles();
        if (vols != null) for (File v : vols) {
            String n = v.getName();
            if (!n.equals("emulated") && !n.equals("self")) roots.add(v);
        }
        roots.add(new File("/sdcard/Download"));
        List<File> out = new ArrayList<>();
        for (File r : roots) scan(r, 0, out);
        return out;
    }

    public static boolean isPackage(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".apk") || n.endsWith(".apkm") || n.endsWith(".xapk") || n.endsWith(".apks");
    }

    private static boolean isBundle(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".apkm") || n.endsWith(".xapk") || n.endsWith(".apks");
    }

    private static void scan(File d, int depth, List<File> out) {
        File[] fs = d.listFiles();
        if (fs == null || out.size() >= 40) return;
        java.util.Arrays.sort(fs);
        for (File f : fs) {
            if (f.isFile() && isPackage(f.getName())) out.add(f);
            else if (f.isDirectory() && depth < 2 && !f.getName().startsWith(".")) scan(f, depth + 1, out);
        }
    }

    /** "Nombre · vX" leído del propio APK, o el nombre del archivo si no se puede leer. */
    public static String describe(Context c, File f) {
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            PackageInfo pi = pm.getPackageArchiveInfo(f.getAbsolutePath(), 0);
            if (pi != null && pi.applicationInfo != null) {
                pi.applicationInfo.sourceDir = f.getAbsolutePath();
                pi.applicationInfo.publicSourceDir = f.getAbsolutePath();
                CharSequence l = pi.applicationInfo.loadLabel(pm);
                return l + "  ·  v" + pi.versionName;
            }
        } catch (Throwable ignored) {}
        return f.getName();
    }

    /** Instala un APK suelto (de USB). Devuelve null si salió bien, o el error. Llamar desde un hilo. */
    public static String installFile(Context c, File src) {
        File tmp = null;
        try {
            if (!RootShell.available()) return "No se pudo abrir el acceso root local para instalar.";
            if (isBundle(src.getName())) return installBundle(c, src);
            String out = RootShell.run(240000, "pm install -r -d \"" + src.getAbsolutePath() + "\"");
            if (out != null && out.toLowerCase(Locale.ROOT).contains("success")) return null;
            // Si root no pudo leerlo directo del USB, lo copio a la caché y reintento.
            tmp = new File(c.getCacheDir(), "usb_install.apk");
            try (InputStream in = new java.io.FileInputStream(src); OutputStream o = new FileOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            }
            tmp.setReadable(true, false);
            out = RootShell.run(240000, "pm install -r -d " + tmp.getAbsolutePath());
            if (out != null && out.toLowerCase(Locale.ROOT).contains("success")) return null;
            return "La instalación falló: " + out;
        } catch (Throwable t) {
            Log.w(T, "installFile", t);
            return "No se pudo instalar: " + t.getMessage();
        } finally {
            if (tmp != null) tmp.delete();
        }
    }

    /** Paquete dividido (.apkm/.xapk/.apks): lo desempaca y lo instala con pm install-multiple. */
    private static String installBundle(Context c, File zip) throws Exception {
        File dir = new File(c.getCacheDir(), "bundle");
        deleteTree(dir);
        dir.mkdirs();
        try {
            StringBuilder files = new StringBuilder();
            int count = 0;
            try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new java.io.FileInputStream(zip))) {
                java.util.zip.ZipEntry e;
                while ((e = zin.getNextEntry()) != null) {
                    String base = new File(e.getName()).getName();
                    String lb = base.toLowerCase(Locale.ROOT);
                    if (e.isDirectory() || !lb.endsWith(".apk")) continue;
                    // En arm64: se omiten los recortes para otros procesadores.
                    if (lb.contains("x86") || lb.contains("mips") || lb.contains("armeabi")) continue;
                    File out = new File(dir, base);
                    try (OutputStream o = new FileOutputStream(out)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = zin.read(buf)) > 0) o.write(buf, 0, n);
                    }
                    out.setReadable(true, false);
                    files.append(" \"").append(out.getAbsolutePath()).append("\"");
                    count++;
                }
            }
            if (count == 0) return "El paquete no trae archivos .apk.";
            dir.setReadable(true, false);
            dir.setExecutable(true, false);
            String r = RootShell.run(300000, "pm install-multiple -r -d" + files);
            if (r != null && r.toLowerCase(Locale.ROOT).contains("success")) return null;
            return "La instalación falló: " + r;
        } finally {
            deleteTree(dir);
        }
    }

    private static void deleteTree(File f) {
        File[] k = f.listFiles();
        if (k != null) for (File x : k) deleteTree(x);
        f.delete();
    }

    /** versionCode instalado, o -1 si no está instalada. */
    public static int installedCode(Context c, String pkg) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0);
            return (int) pi.getLongVersionCode();
        } catch (Throwable t) { return -1; }
    }

    public static String installedName(Context c, String pkg) {
        try { return c.getPackageManager().getPackageInfo(pkg, 0).versionName; }
        catch (Throwable t) { return null; }
    }

    /** Devuelve null si todo salió bien, o el mensaje de error. Llamar desde un hilo. */
    public static String install(Context c, Entry e, Progress pr) {
        File apk = new File(c.getCacheDir(), "app_" + e.id + ".apk");
        try {
            download(e.apkUrl, apk, pr);
            if (!sha256(apk).equals(e.sha256)) {
                return "El archivo descargado no coincide (hash). No se instaló.";
            }
            if (!RootShell.available()) return "No se pudo abrir el acceso root local para instalar.";
            apk.setReadable(true, false);
            String out = RootShell.run(180000, "pm install -r -d " + apk.getAbsolutePath());
            if (out != null && out.toLowerCase(Locale.ROOT).contains("success")) return null;
            return "La instalación falló: " + out;
        } catch (Throwable t) {
            Log.w(T, "install " + e.id, t);
            return "No se pudo instalar: " + t.getMessage();
        } finally {
            apk.delete();
        }
    }

    /** Abre la app (lanzador normal, de TV, o por root como último recurso). */
    public static boolean open(Context c, String pkg) {
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) i = c.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
                return true;
            }
        } catch (Throwable t) { Log.w(T, "open", t); }
        try {
            RootShell.run(10000, "monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1");
            return true;
        } catch (Throwable t) { return false; }
    }

    private static HttpURLConnection open(String url, int timeout) throws Exception {
        HttpURLConnection cx = (HttpURLConnection) new URL(url + (url.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis()).openConnection();
        cx.setConnectTimeout(timeout);
        cx.setReadTimeout(timeout);
        cx.setInstanceFollowRedirects(true);
        cx.setRequestProperty("User-Agent", "EX2Lite");
        cx.setUseCaches(false);
        return cx;
    }

    private static String get(String url, int timeout) throws Exception {
        HttpURLConnection cx = open(url, timeout);
        try (InputStream in = cx.getInputStream()) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toString("UTF-8");
        } finally { cx.disconnect(); }
    }

    private static void download(String url, File dst, Progress pr) throws Exception {
        HttpURLConnection cx = open(url, 30000);
        try (InputStream in = cx.getInputStream(); OutputStream out = new FileOutputStream(dst)) {
            long total = cx.getContentLengthLong(), done = 0;
            byte[] buf = new byte[32768];
            int n, last = -1;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                if (total > 0 && pr != null) {
                    int p = (int) (done * 100 / total);
                    if (p != last) { last = p; pr.on(p); }
                }
            }
        } finally { cx.disconnect(); }
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new java.io.FileInputStream(f)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
