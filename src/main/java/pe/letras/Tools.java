package pe.letras;

import java.io.*;
import java.net.http.HttpResponse;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/**
 * Descarga solo, una vez, los programas que hacen falta para YouTube:
 * yt-dlp, FFmpeg y Deno. Vienen de sus publicaciones en GitHub y se comprueba su SHA-256.
 */
public final class Tools {
    private static final Path BIN = Music.ROOT.resolve("bin");
    private static final boolean WINDOWS = System.getProperty("os.name").toLowerCase().contains("win");
    private static final String YTDLP = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/";
    private static final String DENO = "https://github.com/denoland/deno/releases/latest/download/deno-x86_64-pc-windows-msvc.zip";
    private static final String FFMPEG = "https://github.com/eugeneware/ffmpeg-static/releases/download/b6.1.1/ffmpeg-win32-x64.gz";
    private static final String FFMPEG_SHA = "8883a3dffbd0a16cf4ef95206ea05283f78908dbfb118f73c83f4951dcc06d77";

    public static volatile String status = "";
    private static volatile boolean ready;
    private static boolean updated;

    static String ytdlp() { return WINDOWS ? BIN.resolve("yt-dlp.exe").toString() : "yt-dlp"; }
    static String ffmpeg() { return WINDOWS ? BIN.resolve("ffmpeg.exe").toString() : "ffmpeg"; }
    static String deno() { return WINDOWS ? BIN.resolve("deno.exe").toString() : null; }

    /** Prepara todo en segundo plano al abrir el juego. */
    static void prepareAsync() {
        Thread t = new Thread(Tools::ready, "letras-componentes");
        t.setDaemon(true);
        t.start();
    }

    static synchronized boolean ready() {
        if (ready) return true;
        try {
            if (WINDOWS) {
                Files.createDirectories(BIN);
                if (!Files.exists(Path.of(ytdlp()))) {
                    String sums = text(YTDLP + "SHA2-256SUMS");
                    Path part = download(YTDLP + "yt-dlp.exe", "1 de 3", hashFor(sums, "yt-dlp.exe"));
                    Files.move(part, Path.of(ytdlp()), StandardCopyOption.REPLACE_EXISTING);
                }
                if (!Files.exists(Path.of(ffmpeg()))) {
                    Path gz = download(FFMPEG, "2 de 3", FFMPEG_SHA);
                    Path out = BIN.resolve("ffmpeg.tmp");
                    try (InputStream in = new GZIPInputStream(Files.newInputStream(gz))) {
                        Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                    }
                    Files.move(out, Path.of(ffmpeg()), StandardCopyOption.REPLACE_EXISTING);
                    Files.delete(gz);
                }
                if (!Files.exists(Path.of(deno()))) {
                    Path zip = download(DENO, "3 de 3", firstHash(text(DENO + ".sha256sum")));
                    Path out = BIN.resolve("deno.tmp");
                    try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
                        ZipEntry e;
                        while ((e = in.getNextEntry()) != null)
                            if (e.getName().equals("deno.exe")) Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                    }
                    Files.move(out, Path.of(deno()), StandardCopyOption.REPLACE_EXISTING);
                    Files.delete(zip);
                }
            } else {
                // en Linux y macOS se usan los programas instalados en el sistema
                if (new ProcessBuilder(ytdlp(), "--version").redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor() != 0)
                    throw new IOException("yt-dlp no funciona");
            }
            status = "";
            ready = true;
        } catch (Exception e) {
            status = "No se pudo preparar YouTube: " + e.getMessage();
        }
        return ready;
    }

    /** YouTube cambia a menudo: si algo falla, se actualiza yt-dlp una vez por partida. */
    static synchronized boolean update() {
        if (updated || !WINDOWS) return false;
        updated = true;
        try {
            return new ProcessBuilder(ytdlp(), "-U").redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static String text(String url) throws Exception {
        HttpResponse<String> r = Music.HTTP.send(Music.request(url), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode());
        return r.body();
    }

    private static String hashFor(String sums, String name) throws IOException {
        for (String row : sums.split("\n")) {
            String[] s = row.trim().split("\\s+");
            if (s.length == 2 && s[1].equals(name)) return s[0];
        }
        throw new IOException("sin suma de comprobación para " + name);
    }

    private static String firstHash(String text) throws IOException {
        Matcher m = Pattern.compile("(?i)\\b[0-9a-f]{64}\\b").matcher(text);
        if (!m.find()) throw new IOException("sin suma de comprobación");
        return m.group();
    }

    private static Path download(String url, String step, String sha256) throws Exception {
        status = "Preparando música (" + step + ")...";
        HttpResponse<InputStream> r = Music.HTTP.send(Music.request(url), HttpResponse.BodyHandlers.ofInputStream());
        if (r.statusCode() != 200) { r.body().close(); throw new IOException("HTTP " + r.statusCode()); }
        long size = r.headers().firstValueAsLong("content-length").orElse(0), done = 0;
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        Path part = BIN.resolve("descarga.part");
        try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(part)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
                digest.update(buffer, 0, n);
                done += n;
                if (size > 0) status = "Preparando música (" + step + ") " + done * 100 / size + "%";
            }
        }
        if (!HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(sha256)) {
            Files.delete(part);
            throw new IOException("el archivo descargado no coincide, se descartó");
        }
        Path ok = BIN.resolve("descarga.ok");
        Files.move(part, ok, StandardCopyOption.REPLACE_EXISTING);
        return ok;
    }
}
