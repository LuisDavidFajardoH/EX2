package com.david.ex2lite;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.StatFs;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Informe de video y USB (solo lectura): qué formatos entiende la pantalla y cómo lee la memoria. */
final class VideoDiag {
    private VideoDiag() {}

    static String run(List<VideosActivity.Item> usbVideos) {
        StringBuilder s = new StringBuilder();
        StringBuilder verdict = new StringBuilder();

        // ---------------- memorias montadas
        s.append("== MEMORIAS USB ==\n");
        List<String> fsTypes = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/mounts"))) {
            String l;
            while ((l = r.readLine()) != null) {
                String[] p = l.split(" ");
                if (p.length < 3) continue;
                String mp = p[1];
                boolean usb = mp.startsWith("/mnt/media_rw/") || (mp.startsWith("/storage/")
                        && !mp.startsWith("/storage/emulated") && !mp.startsWith("/storage/self"));
                if (!usb || !mp.startsWith("/mnt/media_rw/")) continue;
                String fs = p[2];
                fsTypes.add(fs);
                s.append(mp).append("  formato: ").append(fs);
                try {
                    StatFs st = new StatFs(mp);
                    long tot = st.getTotalBytes() / 1048576, free = st.getAvailableBytes() / 1048576;
                    s.append("  total ").append(tot / 1024).append(" GB, libres ").append(free / 1024).append(" GB");
                } catch (Throwable ignored) {}
                s.append('\n');
                String low = fs.toLowerCase(Locale.ROOT);
                if (low.contains("vfat") || low.contains("fat32") || low.equals("fat")) {
                    verdict.append("- Tu memoria esta en FAT32: no admite archivos de mas de 4 GB. Para peliculas largas, formatea en exFAT si la pantalla lo lee.\n");
                } else {
                    verdict.append("- Tu memoria esta en ").append(fs).append(": sin limite practico de tamano por archivo.\n");
                }
            }
        } catch (Throwable t) { s.append("No pude leer /proc/mounts\n"); }
        if (fsTypes.isEmpty()) {
            s.append("No hay ninguna USB montada ahora. Ponla y vuelve a tocar DIAGNOSTICO.\n");
            verdict.append("- No vi ninguna USB conectada.\n");
        }

        s.append("\n== FORMATOS DE DISCO QUE ENTIENDE EL SISTEMA ==\n");
        String fsList = read("/proc/filesystems");
        for (String f : new String[]{"vfat", "exfat", "sdfat", "ntfs", "fuseblk", "ext4", "f2fs"}) {
            s.append(f).append(": ").append(has(fsList, f) ? "SI" : "no").append('\n');
        }
        s.append("(exfat/sdfat = lee exFAT; ntfs o fuseblk = puede leer NTFS)\n");

        // ---------------- puertos USB
        s.append("\n== PUERTOS Y DISPOSITIVOS USB ==\n");
        File[] devs = new File("/sys/bus/usb/devices").listFiles();
        boolean usb3 = false, any = false;
        if (devs != null) {
            java.util.Arrays.sort(devs);
            for (File d : devs) {
                String n = d.getName();
                if (n.contains(":")) continue;
                String speed = read(new File(d, "speed").getPath()).trim();
                String prod = read(new File(d, "product").getPath()).trim();
                String man = read(new File(d, "manufacturer").getPath()).trim();
                boolean hub = n.startsWith("usb");
                s.append(n).append(hub ? " (puerto)" : "").append("  ").append(label(speed))
                        .append("  ").append(man).append(' ').append(prod).append('\n');
                if (!hub) { any = true; if (speed.equals("5000") || speed.equals("10000")) usb3 = true; }
            }
        } else s.append("No pude leer los puertos.\n");
        if (any) verdict.append(usb3 ? "- La memoria conectada va a velocidad USB 3 (rapida).\n"
                : "- La memoria conectada va a velocidad USB 2 (maximo teorico ~40 MB/s). Alcanza para video 1080p.\n");

        // ---------------- velocidad de lectura
        s.append("\n== VELOCIDAD DE LECTURA (prueba) ==\n");
        VideosActivity.Item big = null;
        for (VideosActivity.Item it : usbVideos) if (big == null || it.size > big.size) big = it;
        if (big == null || big.size < 8L * 1048576) {
            s.append("Sin un video de mas de 8 MB en la USB no puedo medir la lectura.\n");
        } else {
            try (FileInputStream in = new FileInputStream(big.url)) {
                byte[] buf = new byte[262144];
                long total = 0, limit = 96L * 1048576, t0 = System.nanoTime();
                int n;
                while (total < limit && (n = in.read(buf)) > 0) total += n;
                double sec = (System.nanoTime() - t0) / 1e9;
                double mbs = total / 1048576.0 / Math.max(sec, 0.001);
                long mbps = Math.round(mbs * 8 / 2);
                s.append("Archivo: ").append(big.name).append('\n');
                s.append(String.format(Locale.US, "Lei %d MB en %.1f s = %.1f MB/s\n", total / 1048576, sec, mbs));
                s.append("Con margen de seguridad, soporta videos de hasta ~").append(mbps).append(" Mbps.\n");
                s.append("(Si el archivo ya se habia leido antes, el numero puede salir mas alto de lo real.)\n");
                verdict.append(String.format(Locale.US, "- Lectura medida: %.1f MB/s, alcanza para video de hasta ~%d Mbps.\n", mbs, mbps));
            } catch (Throwable t) {
                s.append("No pude leer el archivo: ").append(t.getMessage()).append('\n');
            }
        }

        // ---------------- decodificadores de video
        s.append("\n== VIDEO QUE PUEDE REPRODUCIR ==\n");
        MediaCodecInfo[] all = new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        String[][] vids = {{"video/avc", "H.264"}, {"video/hevc", "H.265/HEVC"}, {"video/x-vnd.on2.vp9", "VP9"},
                {"video/x-vnd.on2.vp8", "VP8"}, {"video/mp4v-es", "MPEG-4"}, {"video/av01", "AV1"}, {"video/mpeg2", "MPEG-2"}};
        for (String[] v : vids) {
            MediaCodecInfo best = null;
            for (MediaCodecInfo ci : all) {
                if (ci.isEncoder() || !supports(ci, v[0])) continue;
                if (best == null || (isHw(ci) && !isHw(best))) best = ci;
            }
            if (best == null) { s.append(v[1]).append(": NO\n"); continue; }
            s.append(v[1]).append(": SI  ").append(isHw(best) ? "(chip de video)" : "(por software, usa el procesador)");
            try {
                MediaCodecInfo.CodecCapabilities cc = best.getCapabilitiesForType(v[0]);
                MediaCodecInfo.VideoCapabilities vc = cc.getVideoCapabilities();
                s.append("  hasta ").append(vc.getSupportedWidths().getUpper()).append('x').append(vc.getSupportedHeights().getUpper());
                try { s.append(", 1080p a ").append(vc.getSupportedFrameRatesFor(1920, 1080).getUpper().intValue()).append(" fps"); } catch (Throwable ignored) {}
                s.append(", ").append(vc.getBitrateRange().getUpper() / 1000000).append(" Mbps");
                boolean main10 = false, hdr = false, p2 = false, high10 = false;
                for (MediaCodecInfo.CodecProfileLevel pl : cc.profileLevels) {
                    if (v[0].equals("video/hevc") && pl.profile == 2) main10 = true;
                    if (v[0].equals("video/hevc") && pl.profile == 0x1000) hdr = true;
                    if (v[0].equals("video/x-vnd.on2.vp9") && pl.profile == 4) p2 = true;
                    if (v[0].equals("video/avc") && pl.profile == 0x10) high10 = true;
                }
                if (v[0].equals("video/hevc")) s.append("\n   10 bits: ").append(main10 ? "SI" : "NO").append("   HDR10: ").append(hdr ? "SI" : "NO");
                if (v[0].equals("video/x-vnd.on2.vp9")) s.append("\n   10 bits (perfil 2): ").append(p2 ? "SI" : "NO");
                if (v[0].equals("video/avc")) s.append("\n   10 bits (High10): ").append(high10 ? "SI" : "NO");
            } catch (Throwable ignored) {}
            s.append('\n');
        }

        // ---------------- audio
        s.append("\n== AUDIO QUE PUEDE REPRODUCIR ==\n");
        String[][] auds = {{"audio/mp4a-latm", "AAC"}, {"audio/mpeg", "MP3"}, {"audio/ac3", "AC3 / Dolby Digital"},
                {"audio/eac3", "E-AC3 / Dolby Digital Plus"}, {"audio/vnd.dts", "DTS"}, {"audio/vnd.dts.hd", "DTS-HD"},
                {"audio/true-hd", "Dolby TrueHD"}, {"audio/flac", "FLAC"}, {"audio/opus", "Opus"}, {"audio/vorbis", "Vorbis"}};
        List<String> sinAudio = new ArrayList<>();
        for (String[] a : auds) {
            boolean ok = false;
            for (MediaCodecInfo ci : all) if (!ci.isEncoder() && supports(ci, a[0])) { ok = true; break; }
            s.append(a[1]).append(": ").append(ok ? "SI" : "NO").append('\n');
            if (!ok) sinAudio.add(a[1]);
        }
        if (!sinAudio.isEmpty()) verdict.append("- Sin sonido si el video trae audio ").append(String.join(", ", sinAudio))
                .append(". Conviertelo a AAC.\n");

        verdict.append("- Recomendado: MP4, video H.264 o H.265 a 1080p (o menos), audio AAC.\n");
        return "== RESUMEN ==\n" + verdict + "\n" + s;
    }

    private static boolean supports(MediaCodecInfo ci, String mime) {
        for (String t : ci.getSupportedTypes()) if (t.equalsIgnoreCase(mime)) return true;
        return false;
    }

    private static boolean isHw(MediaCodecInfo ci) {
        String n = ci.getName().toLowerCase(Locale.ROOT);
        return !(n.startsWith("omx.google.") || n.startsWith("c2.android.") || n.contains(".sw."));
    }

    private static boolean has(String list, String fs) {
        for (String l : list.split("\n")) {
            String[] w = l.trim().split("\\s+");
            if (w.length > 0 && w[w.length - 1].equals(fs)) return true;
        }
        return false;
    }

    private static String label(String speed) {
        switch (speed) {
            case "1.5": case "12": return "USB 1.1 (" + speed + " Mbps)";
            case "480": return "USB 2.0 (480 Mbps)";
            case "5000": return "USB 3.0 (5 Gbps)";
            case "10000": return "USB 3.1 (10 Gbps)";
            default: return "velocidad " + (speed.isEmpty() ? "?" : speed);
        }
    }

    private static String read(String path) {
        try (BufferedReader r = new BufferedReader(new FileReader(path))) {
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append('\n');
            return sb.toString();
        } catch (Throwable t) { return ""; }
    }
}
