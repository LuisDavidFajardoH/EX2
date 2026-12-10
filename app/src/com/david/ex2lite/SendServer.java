package com.david.ex2lite;

import android.os.StatFs;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URLDecoder;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Servidor web mínimo para mandar cosas desde el iPhone a la pantalla por la red local.
 * Protegido con un código de 6 dígitos que solo se ve en la pantalla del carro.
 * Acepta videos, audio, subtítulos, paquetes de apps y enlaces http/https. Un APK solo se guarda:
 * nunca se instala sin que alguien lo toque en la pantalla del carro.
 */
final class SendServer {
    interface Callback {
        void onFile(File file, long size);
        void onLink(String url);
        void onProgress(String name, long done, long total);
        void onError(String msg);
    }

    private static final String[] OK_EXT = {".mp4", ".m4v", ".mkv", ".webm", ".mov", ".3gp", ".ts",
            ".srt", ".mp3", ".m4a", ".aac", ".flac", ".ogg", ".wav", ".apk", ".apkm", ".xapk", ".apks"};

    final String pin;
    private final String token;
    private final File dir, apkDir;
    private final Callback cb;
    private ServerSocket ss;
    private volatile boolean running;
    private int port;
    private int fails;
    private long lockedUntil;
    private final AtomicInteger active = new AtomicInteger();

    SendServer(File dir, File apkDir, Callback cb) {
        this.dir = dir;
        this.apkDir = apkDir;
        this.cb = cb;
        SecureRandom r = new SecureRandom();
        pin = String.format(Locale.US, "%06d", r.nextInt(1000000));
        byte[] b = new byte[16];
        r.nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        token = sb.toString();
    }

    int port() { return port; }
    boolean running() { return running; }
    int active() { return active.get(); }
    File dir() { return dir; }

    boolean start() {
        for (int p = 8080; p <= 8085; p++) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(p));
                ss = s;
                port = p;
                running = true;
                Thread t = new Thread(this::loop, "ex2lite-send");
                t.start();
                return true;
            } catch (IOException ignored) {}
        }
        return false;
    }

    void stop() {
        running = false;
        try { if (ss != null) ss.close(); } catch (IOException ignored) {}
    }

    private void loop() {
        while (running) {
            try {
                Socket s = ss.accept();
                new Thread(() -> handle(s)).start();
            } catch (IOException e) {
                if (running) cb.onError("Servidor: " + e.getMessage());
                return;
            }
        }
    }

    // ------------------------------------------------------------ HTTP

    private void handle(Socket s) {
        try {
            s.setSoTimeout(30000);
            InputStream in = new BufferedInputStream(s.getInputStream(), 65536);
            OutputStream out = s.getOutputStream();
            String line = readLine(in);
            if (line == null) return;
            String[] rl = line.split(" ");
            if (rl.length < 2) return;
            String method = rl[0], target = rl[1];
            Map<String, String> h = new HashMap<>();
            String hl;
            int n = 0;
            while ((hl = readLine(in)) != null && !hl.isEmpty() && n++ < 60) {
                int c = hl.indexOf(':');
                if (c > 0) h.put(hl.substring(0, c).trim().toLowerCase(Locale.ROOT), hl.substring(c + 1).trim());
            }
            String path = target, query = "";
            int q = target.indexOf('?');
            if (q >= 0) { path = target.substring(0, q); query = target.substring(q + 1); }
            long len = 0;
            try { len = Long.parseLong(h.get("content-length")); } catch (Throwable ignored) {}
            boolean authed = token.equals(cookie(h.get("cookie"), "ex2"));

            if (method.equals("GET") && path.startsWith("/f/") && authed) {
                report(out, path.substring(3));
            } else if (method.equals("GET") && path.equals("/")) {
                respond(out, 200, "text/html; charset=utf-8", authed ? Pages.MAIN : Pages.LOGIN, null);
            } else if (method.equals("POST") && path.equals("/login")) {
                login(in, out, len);
            } else if (method.equals("POST") && path.equals("/upload") && authed) {
                upload(in, out, query, len);
            } else if (method.equals("POST") && path.equals("/link") && authed) {
                link(in, out, len);
            } else if (!authed && method.equals("POST")) {
                respond(out, 403, "text/plain; charset=utf-8", "Primero escribe el codigo", null);
            } else {
                respond(out, 404, "text/plain; charset=utf-8", "No existe", null);
            }
        } catch (Throwable t) {
            // conexión cortada por el cliente: nada que hacer
        } finally {
            try { s.close(); } catch (IOException ignored) {}
        }
    }

    /** Devuelve un informe de texto de la pantalla (solo ex2lite_*.txt de Descargas) para verlo o compartirlo desde el iPhone. */
    private void report(OutputStream out, String name) throws IOException {
        if (!name.matches("ex2lite_[a-z_]+\\.txt")) { respond(out, 404, "text/plain; charset=utf-8", "No existe", null); return; }
        File f = new File("/sdcard/Download", name);
        if (!f.isFile() || f.length() > 2L * 1048576) { respond(out, 404, "text/plain; charset=utf-8", "Todavia no hay ese informe en la pantalla", null); return; }
        byte[] b = new byte[(int) f.length()];
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            int off = 0, r;
            while (off < b.length && (r = in.read(b, off, b.length - off)) > 0) off += r;
        }
        respond(out, 200, "text/plain; charset=utf-8", new String(b, "UTF-8"), null);
    }

    private void login(InputStream in, OutputStream out, long len) throws IOException {
        String body = readBody(in, Math.min(len, 64));
        synchronized (this) {
            long now = System.currentTimeMillis();
            if (now < lockedUntil) { respond(out, 429, "text/plain; charset=utf-8", "Demasiados intentos, espera un minuto", null); return; }
            String given = body.startsWith("pin=") ? body.substring(4).trim() : "";
            if (given.equals(pin)) {
                fails = 0;
                respond(out, 200, "text/plain; charset=utf-8", "ok", "Set-Cookie: ex2=" + token + "; Path=/; HttpOnly\r\n");
            } else {
                if (++fails >= 5) { lockedUntil = now + 60000; fails = 0; }
                respond(out, 403, "text/plain; charset=utf-8", "Codigo incorrecto", null);
            }
        }
    }

    private void link(InputStream in, OutputStream out, long len) throws IOException {
        String url = readBody(in, Math.min(len, 2048)).trim();
        try {
            URI u = new URI(url);
            String sc = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
            if ((sc.equals("http") || sc.equals("https")) && u.getHost() != null) {
                cb.onLink(url);
                respond(out, 200, "text/plain; charset=utf-8", "ok", null);
                return;
            }
        } catch (Throwable ignored) {}
        respond(out, 400, "text/plain; charset=utf-8", "El enlace debe empezar con http:// o https://", null);
    }

    private void upload(InputStream in, OutputStream out, String query, long len) throws IOException {
        String name = clean(param(query, "name"));
        if (name == null) { respond(out, 400, "text/plain; charset=utf-8", "Tipo de archivo no permitido", null); return; }
        if (len <= 0) { respond(out, 411, "text/plain; charset=utf-8", "Falta el tamano del archivo", null); return; }
        File dir = isApk(name) ? apkDir : this.dir;
        dir.mkdirs();
        try {
            if (new StatFs(dir.getPath()).getAvailableBytes() - 300L * 1048576 < len) {
                respond(out, 507, "text/plain; charset=utf-8", "No hay espacio suficiente en la pantalla", null);
                return;
            }
        } catch (Throwable ignored) {}
        File dest = unique(dir, name);
        File part = new File(dir, dest.getName() + ".part");
        active.incrementAndGet();
        boolean ok = false;
        try (FileOutputStream fo = new FileOutputStream(part)) {
            byte[] buf = new byte[262144];
            long done = 0, lastTick = 0;
            while (done < len) {
                int r = in.read(buf, 0, (int) Math.min(buf.length, len - done));
                if (r < 0) throw new IOException("conexion cortada");
                fo.write(buf, 0, r);
                done += r;
                long now = System.currentTimeMillis();
                if (now - lastTick > 700) { lastTick = now; cb.onProgress(dest.getName(), done, len); }
            }
            fo.getFD().sync();
            ok = true;
        } catch (IOException e) {
            cb.onError("Se cortó la subida de " + dest.getName());
        } finally {
            active.decrementAndGet();
            if (!ok) part.delete();
        }
        if (ok) {
            if (!part.renameTo(dest)) { part.delete(); respond(out, 500, "text/plain; charset=utf-8", "No pude guardar el archivo", null); return; }
            cb.onFile(dest, len);
            respond(out, 200, "text/plain; charset=utf-8", "ok", null);
        }
    }

    // ------------------------------------------------------------ utilidades

    private static File unique(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name, ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 2; i < 1000; i++) {
            f = new File(dir, base + " (" + i + ")" + ext);
            if (!f.exists()) return f;
        }
        return new File(dir, base + "_" + System.currentTimeMillis() + ext);
    }

    /** Deja solo el nombre del archivo (sin carpetas ni caracteres raros) y revisa la extensión. */
    static String clean(String raw) {
        if (raw == null) return null;
        String n = raw.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).trim();
        StringBuilder sb = new StringBuilder();
        for (char ch : n.toCharArray()) {
            sb.append(Character.isLetterOrDigit(ch) || ch == '.' || ch == '-' || ch == '_' || ch == ' ' || ch == '(' || ch == ')' ? ch : '_');
        }
        n = sb.toString();
        while (n.startsWith(".")) n = n.substring(1);
        if (n.length() > 120) {
            int dot = n.lastIndexOf('.');
            String ext = dot > 0 && n.length() - dot <= 6 ? n.substring(dot) : "";
            n = n.substring(0, 120 - ext.length()) + ext;
        }
        String low = n.toLowerCase(Locale.ROOT);
        for (String e : OK_EXT) if (low.endsWith(e) && low.length() > e.length()) return n;
        return null;
    }

    static boolean isApk(String name) {
        String low = name.toLowerCase(Locale.ROOT);
        return low.endsWith(".apk") || low.endsWith(".apkm") || low.endsWith(".xapk") || low.endsWith(".apks");
    }

    private static String param(String query, String key) {
        for (String kv : query.split("&")) {
            int e = kv.indexOf('=');
            if (e > 0 && kv.substring(0, e).equals(key)) {
                try { return URLDecoder.decode(kv.substring(e + 1), "UTF-8"); } catch (Throwable t) { return null; }
            }
        }
        return null;
    }

    private static String cookie(String header, String key) {
        if (header == null) return "";
        for (String p : header.split(";")) {
            String t = p.trim();
            if (t.startsWith(key + "=")) return t.substring(key.length() + 1);
        }
        return "";
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 8192) return null;
        }
        if (c < 0 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    private static String readBody(InputStream in, long len) throws IOException {
        byte[] b = new byte[(int) Math.max(0, len)];
        int off = 0;
        while (off < b.length) {
            int r = in.read(b, off, b.length - off);
            if (r < 0) break;
            off += r;
        }
        return new String(b, 0, off, "UTF-8");
    }

    private static void respond(OutputStream out, int code, String type, String body, String extra) throws IOException {
        byte[] b = body.getBytes("UTF-8");
        String reason = code == 200 ? "OK" : code == 400 ? "Bad Request" : code == 403 ? "Forbidden" : code == 404 ? "Not Found"
                : code == 411 ? "Length Required" : code == 429 ? "Too Many Requests" : code == 507 ? "Insufficient Storage" : "Error";
        String head = "HTTP/1.1 " + code + " " + reason + "\r\nContent-Type: " + type + "\r\nContent-Length: " + b.length
                + "\r\nCache-Control: no-store\r\nConnection: close\r\n" + (extra != null ? extra : "") + "\r\n";
        out.write(head.getBytes("UTF-8"));
        out.write(b);
        out.flush();
    }
}
