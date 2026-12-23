package pe.letras;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javazoom.jl.decoder.*;
import net.fabricmc.loader.api.FabricLoader;

import javax.sound.sampled.*;
import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;

public class Music {
    public record Track(String title, String artist, int seconds, String url, Path file, String youtube) {}

    static final String APP = "LetrasPlusMod";
    static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve("letras");
    static final Path FOLDER = ROOT.resolve("musica");

    public static volatile List<Track> results = List.of();
    public static volatile List<Lyrics.Line> lines = List.of();
    public static volatile String status = "Busca una canción o pega un link de YouTube";
    public static volatile String lyricStatus = "";
    public static volatile Track current;
    public static volatile int volume = 60;
    public static volatile long offset = 0;
    private static volatile boolean paused;
    private static volatile int generation, lyricGen, searchGen;
    private static volatile SourceDataLine out;
    private static volatile Process download;
    private static List<Track> queue = List.of();
    /** Milisegundos ya saltados antes de lo que ha sonado. */
    private static volatile double skipped;
    private static volatile LongSupplier target;

    static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    static HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).header("User-Agent", APP + "/2.0").build();
    }

    static JsonElement json(String url) throws Exception {
        HttpResponse<String> r = HTTP.send(request(url), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode());
        return JsonParser.parseString(r.body());
    }

    static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static boolean isYoutubeLink(String s) {
        try {
            String host = URI.create(s).getHost();
            return host != null && (host.equals("youtu.be") || host.equals("youtube.com") || host.endsWith(".youtube.com"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Texto: busca. Link de YouTube: lo reproduce solo. */
    public static void search(String input) {
        String q = input.trim();
        if (q.isEmpty()) return;
        if (q.startsWith("youtu") || q.startsWith("www.youtu") || q.startsWith("music.youtu")) q = "https://" + q;
        final String query = q;
        final boolean link = isYoutubeLink(query);
        final int gen = ++searchGen;
        results = List.of();
        status = link ? "Leyendo el link..." : "Buscando...";
        CompletableFuture.runAsync(() -> {
            try {
                boolean yt = YouTube.available();
                if (link && !yt) { status = YouTube.MISSING; return; }
                List<Track> found = yt ? YouTube.list(link ? query : "ytsearch20:" + query) : audius(query);
                if (gen != searchGen) return;
                results = found;
                if (found.isEmpty()) status = "Sin resultados";
                else if (link) play(found.get(0), found);
                else status = yt ? "Clic para reproducir" : "Solo Audius. " + YouTube.MISSING;
            } catch (Exception e) {
                if (gen == searchGen) status = "Error de búsqueda: " + e.getMessage();
            }
        });
    }

    static String audiusUrl(String id) {
        return "https://api.audius.co/v1/tracks/" + id + "/stream?app_name=" + APP;
    }

    private static List<Track> audius(String q) throws Exception {
        List<Track> found = new ArrayList<>();
        String url = "https://api.audius.co/v1/tracks/search?app_name=" + APP + "&query=" + enc(q);
        for (JsonElement e : json(url).getAsJsonObject().getAsJsonArray("data")) {
            JsonObject o = e.getAsJsonObject();
            found.add(new Track(str(o, "title"), str(o.getAsJsonObject("user"), "name"),
                    o.has("duration") ? o.get("duration").getAsInt() : 0, audiusUrl(str(o, "id")), null, null));
        }
        return found;
    }

    public static List<Track> local() {
        List<Track> list = new ArrayList<>();
        try {
            Files.createDirectories(FOLDER);
            try (var files = Files.list(FOLDER)) {
                files.filter(p -> p.toString().toLowerCase().endsWith(".mp3")).sorted().forEach(p -> {
                    String n = p.getFileName().toString();
                    n = n.substring(0, n.length() - 4);
                    String[] s = n.split(" - ", 2);
                    list.add(new Track(s.length == 2 ? s[1] : n, s.length == 2 ? s[0] : "", 0, null, p, null));
                });
            }
        } catch (IOException ignored) {}
        return list;
    }

    /** El usuario elige una canción: deja de seguir a otro jugador. */
    public static synchronized void play(Track t, List<Track> from) {
        Together.unfollow();
        start(t, from, null);
    }

    static synchronized void playFollowing(Track t, LongSupplier where) {
        start(t, List.of(t), where);
    }

    private static synchronized void start(Track t, List<Track> from, LongSupplier where) {
        stopPlayback();
        target = where;
        int gen = generation;
        queue = from;
        current = t;
        offset = 0;
        status = t.youtube() != null ? "Descargando audio..." : "Cargando...";
        loadLyrics(t);
        Thread thread = new Thread(() -> run(t, gen), "letras-audio");
        thread.setDaemon(true);
        thread.start();
    }

    static void track(Process p) { download = p; }

    private static void run(Track t, int gen) {
        SourceDataLine line = null;
        try (InputStream in = new BufferedInputStream(open(t, gen))) {
            Bitstream stream = new Bitstream(in);
            Decoder decoder = new Decoder();
            Header h;
            LongSupplier where = target;
            while (gen == generation && (h = stream.readFrame()) != null) {
                SampleBuffer buf = (SampleBuffer) decoder.decodeFrame(h, stream);
                // escuchando juntos: si vamos atrasados, saltamos audio hasta alcanzar al otro
                if (where != null && where.getAsLong() - position() > (line == null ? 100 : 1500)) {
                    skipped += h.ms_per_frame();
                    stream.closeFrame();
                    continue;
                }
                if (line == null) {
                    AudioFormat fmt = new AudioFormat(buf.getSampleFrequency(), 16, buf.getChannelCount(), true, false);
                    line = AudioSystem.getSourceDataLine(fmt);
                    line.open(fmt);
                    synchronized (Music.class) {
                        if (gen != generation) break;
                        out = line;
                        if (!paused) line.start();
                        // la línea empieza en 0; "skipped" guarda lo que ya saltamos
                        status = "Reproduciendo";
                    }
                }
                short[] s = buf.getBuffer();
                byte[] b = new byte[buf.getBufferLength() * 2];
                float v = volume / 100f;
                for (int i = 0; i < buf.getBufferLength(); i++) {
                    int x = (int) (s[i] * v * v);
                    b[i * 2] = (byte) x;
                    b[i * 2 + 1] = (byte) (x >> 8);
                }
                int done = 0;
                while (done < b.length && gen == generation) {
                    // en pausa, o vamos adelantados respecto al otro jugador: esperar
                    if (paused || (where != null && position() - where.getAsLong() > 1500)) {
                        if (line.isRunning()) line.stop();
                        Thread.sleep(30);
                        continue;
                    }
                    if (!line.isRunning()) line.start();
                    done += line.write(b, done, b.length - done);
                }
                stream.closeFrame();
            }
            if (line != null && gen == generation) {
                line.drain();
                if (where == null) skip(1);
            }
        } catch (Exception e) {
            if (gen == generation) status = "No se pudo reproducir: " + e.getMessage();
        } finally {
            if (line != null) line.close();
        }
    }

    private static InputStream open(Track t, int gen) throws Exception {
        if (t.file() != null) return Files.newInputStream(t.file());
        if (t.youtube() != null) return Files.newInputStream(YouTube.fetch(t.youtube()));
        HttpResponse<InputStream> r = HTTP.send(request(t.url()), HttpResponse.BodyHandlers.ofInputStream());
        if (r.statusCode() >= 300) { r.body().close(); throw new IOException("HTTP " + r.statusCode()); }
        return r.body();
    }

    public static synchronized void stop() {
        Together.unfollow();
        stopPlayback();
    }

    static synchronized void stopPlayback() {
        generation++;
        lyricGen++;
        paused = false;
        Process p = download;
        if (p != null) { p.descendants().forEach(ProcessHandle::destroy); p.destroy(); download = null; }
        if (out != null) { out.stop(); out.flush(); out = null; }
        current = null;
        target = null;
        skipped = 0;
        lines = List.of();
        status = "Detenido";
    }

    public static synchronized void togglePause() {
        setPaused(!paused);
    }

    static synchronized void setPaused(boolean value) {
        if (current == null || paused == value) return;
        paused = value;
        if (out != null) { if (paused) out.stop(); else out.start(); }
    }

    public static synchronized void skip(int step) {
        int i = queue.indexOf(current);
        if (i >= 0 && i + step >= 0 && i + step < queue.size()) play(queue.get(i + step), queue);
        else if (step > 0) stop();
    }

    public static boolean active() { return current != null; }
    public static boolean paused() { return paused; }
    public static boolean sounding() { return out != null && !paused; }
    public static long position() {
        SourceDataLine l = out;
        return (long) skipped + (l == null ? 0 : l.getMicrosecondPosition() / 1000);
    }

    public static int currentLine() {
        long p = position() + offset;
        List<Lyrics.Line> l = lines;
        int i = -1;
        while (i + 1 < l.size() && l.get(i + 1).ms() <= p) i++;
        return i;
    }

    static void loadLyrics(Track t) {
        lines = List.of();
        if (t.file() != null) {
            Path lrc = Path.of(t.file().toString().replaceAll("(?i)\\.mp3$", ".lrc"));
            if (Files.exists(lrc)) {
                try { lines = Lyrics.parse(Files.readString(lrc)); lyricStatus = ""; return; }
                catch (IOException ignored) {}
            }
        }
        String[] c = Lyrics.clean(t.artist(), t.title());
        findLyrics((c[0] + " " + c[1]).trim(), c[1], t.seconds());
    }

    /** Elige la letra cuya duración se parezca más a la de la canción. */
    public static void findLyrics(String full, String titleOnly, int seconds) {
        int gen = ++lyricGen;
        lines = List.of();
        lyricStatus = "Buscando letra...";
        CompletableFuture.runAsync(() -> {
            try {
                JsonObject best = null, plain = null;
                double bestDiff = Double.MAX_VALUE, plainDiff = Double.MAX_VALUE;
                List<String> tries = titleOnly.isBlank() || titleOnly.equals(full) ? List.of(full) : List.of(full, titleOnly);
                for (String q : tries) {
                    boolean onlyTitle = !q.equals(full);
                    for (JsonElement e : json("https://lrclib.net/api/search?q=" + enc(q)).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        double diff = seconds == 0 || !o.has("duration") || o.get("duration").isJsonNull()
                                ? 0 : Math.abs(o.get("duration").getAsDouble() - seconds);
                        // buscando solo por título, exigimos duración parecida para no poner otra canción
                        if (onlyTitle && (seconds == 0 || diff > 4)) continue;
                        if (!str(o, "syncedLyrics").isEmpty() && diff < bestDiff) { best = o; bestDiff = diff; }
                        if (!str(o, "plainLyrics").isEmpty() && diff < plainDiff) { plain = o; plainDiff = diff; }
                    }
                    if (best != null) break;
                }
                if (gen != lyricGen) return;
                if (best != null) {
                    lines = Lyrics.parse(str(best, "syncedLyrics"));
                    lyricStatus = bestDiff > 8 ? "Puede estar desfasada: ajusta con -0.5s / +0.5s" : "";
                } else if (plain != null && seconds > 0 && plainDiff <= 20) {
                    lines = Lyrics.spread(str(plain, "plainLyrics"), seconds);
                    lyricStatus = "Letra sin tiempos: sincronización aproximada";
                } else {
                    lyricStatus = "Sin letra. Escribe 'artista canción' en Letra y pulsa Buscar letra";
                }
            } catch (Exception e) {
                if (gen == lyricGen) lyricStatus = "No se pudo cargar la letra";
            }
        });
    }
}
