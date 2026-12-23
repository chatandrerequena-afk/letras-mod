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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

public class Music {
    public record Track(String title, String artist, int seconds, String url, Path file, String youtube) {}

    static final String APP = "LetrasPlusMod";
    static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve("letras");
    static final Path FOLDER = ROOT.resolve("musica");

    public static volatile List<Track> results = List.of();
    public static volatile List<Lyrics.Line> lines = List.of();
    public static volatile String status = "Busca una canción, artista o pega un link de YouTube";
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

    public enum Sort {
        RELEVANCIA("Relevancia"), NUEVOS("Más nuevos"), LIKES("Más likes"), VISTAS("Más vistas");
        public final String label;
        Sort(String label) { this.label = label; }
    }

    static final Map<String, Long> views = new ConcurrentHashMap<>();
    static final Map<String, Long> likes = new ConcurrentHashMap<>();
    static final Map<String, Long> dates = new ConcurrentHashMap<>();
    public static volatile Sort sort = Sort.RELEVANCIA;
    private static List<Track> unsorted = List.of();
    private static final List<Process> detailing = new ArrayList<>();

    /** Texto: busca. Link de YouTube: lo reproduce solo. */
    public static void search(String input) {
        String q = input.trim();
        if (q.isEmpty()) return;
        if (q.startsWith("youtu") || q.startsWith("www.youtu") || q.startsWith("music.youtu")) q = "https://" + q;
        final String query = q;
        final boolean link = isYoutubeLink(query);
        final int gen = ++searchGen;
        stopDetails();
        results = List.of();
        status = link ? "Leyendo el link..." : "Buscando...";
        CompletableFuture.runAsync(() -> {
            try {
                boolean yt = Tools.ready();
                if (link && !yt) { status = Tools.status; return; }
                List<Track> found = yt ? YouTube.list(link ? query : "ytsearch40:" + query) : audius(query);
                // en búsquedas se quitan directos y recopilaciones largas
                if (yt && !link) found = found.stream()
                        .filter(t -> t.seconds() == 0 || (t.seconds() >= 60 && t.seconds() <= 600)).toList();
                if (gen != searchGen) return;
                unsorted = found;
                results = found;
                status = found.isEmpty() ? "Sin resultados" : yt ? "Clic para reproducir" : Tools.status;
                if (link && !found.isEmpty()) play(found.get(0), found);
                else applySort();
            } catch (Exception e) {
                if (gen == searchGen) status = "Error de búsqueda: " + e.getMessage();
            }
        });
    }

    private static synchronized void stopDetails() {
        detailing.forEach(Process::destroy);
        detailing.clear();
    }

    /** Ordena los resultados actuales; para likes y fecha primero hay que consultarlos. */
    public static synchronized void applySort() {
        stopDetails();
        List<Track> base = unsorted;
        Sort by = sort;
        if (by == Sort.RELEVANCIA) { results = base; return; }
        if (by == Sort.VISTAS) { order(base, views); return; }
        Map<String, Long> map = by == Sort.LIKES ? likes : dates;
        List<String> missing = base.stream().map(Track::youtube)
                .filter(id -> id != null && !map.containsKey(id)).toList();
        if (missing.isEmpty()) { order(base, map); return; }
        int gen = searchGen, total = missing.size();
        AtomicInteger done = new AtomicInteger();
        status = "Consultando " + by.label.toLowerCase() + "...";
        CompletableFuture.runAsync(() -> {
            try {
                for (int k = 0; k < 4; k++) {
                    List<String> part = new ArrayList<>();
                    for (int i = k; i < total; i += 4) part.add(missing.get(i));
                    if (part.isEmpty()) continue;
                    Process p = YouTube.details(part, () -> {
                        int n = done.incrementAndGet();
                        if (gen != searchGen || sort != by) return;
                        status = "Consultando " + by.label.toLowerCase() + " " + n + "/" + total;
                        if (n == total) { order(base, map); status = "Clic para reproducir"; }
                    });
                    synchronized (Music.class) { detailing.add(p); }
                    p.onExit().thenRun(() -> {
                        // si alguno no responde, se ordena con lo que haya
                        if (gen == searchGen && sort == by && synchronizedDone()) {
                            order(base, map);
                            status = "Clic para reproducir";
                        }
                    });
                }
            } catch (Exception e) {
                status = "No se pudo ordenar: " + e.getMessage();
            }
        });
    }

    private static synchronized boolean synchronizedDone() {
        return !detailing.isEmpty() && detailing.stream().noneMatch(Process::isAlive);
    }

    private static void order(List<Track> base, Map<String, Long> map) {
        List<Track> sorted = new ArrayList<>(base);
        sorted.sort(Comparator.comparingLong((Track t) -> t.youtube() == null ? 0 : map.getOrDefault(t.youtube(), 0L)).reversed());
        results = sorted;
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
        if (t.youtube() != null) return Files.newInputStream(YouTube.fetch(t.youtube(), () -> gen == generation));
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
        findLyrics(t);
    }

    /** Busca la letra sola: LRCLIB y, si no está, los subtítulos del video. */
    private static void findLyrics(Track t) {
        int gen = ++lyricGen;
        lines = List.of();
        lyricStatus = "Buscando letra...";
        CompletableFuture.runAsync(() -> {
            String[] c = Lyrics.clean(t.artist(), t.title());
            int seconds = t.seconds();
            JsonObject best = null, plain = null;
            double bestDiff = Double.MAX_VALUE, plainDiff = Double.MAX_VALUE;
            String full = (c[0] + " " + c[1]).trim();
            List<String> tries = new ArrayList<>();
            if (!c[0].isEmpty()) tries.add("track_name=" + enc(c[1]) + "&artist_name=" + enc(c[0]));
            tries.add("q=" + enc(full));
            if (!c[1].equals(full)) tries.add("q=" + enc(c[1]));
            for (int n = 0; n < tries.size() && bestDiff > 8 && gen == lyricGen; n++) {
                boolean onlyTitle = n > 0 && n == tries.size() - 1 && !c[1].equals(full);
                try {
                    for (JsonElement e : json("https://lrclib.net/api/search?" + tries.get(n)).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        double diff = seconds == 0 || !o.has("duration") || o.get("duration").isJsonNull()
                                ? 0 : Math.abs(o.get("duration").getAsDouble() - seconds);
                        // solo por título: exigir duración parecida para no poner otra canción
                        if (onlyTitle && (seconds == 0 || diff > 4)) continue;
                        if (!str(o, "syncedLyrics").isEmpty() && diff < bestDiff) { best = o; bestDiff = diff; }
                        if (!str(o, "plainLyrics").isEmpty() && diff < plainDiff) { plain = o; plainDiff = diff; }
                    }
                } catch (Exception ignored) {}
            }
            if (gen != lyricGen) return;
            if (best != null && bestDiff <= 8) { use(gen, Lyrics.parse(str(best, "syncedLyrics")), ""); return; }
            if (captions(gen, t, false)) return;
            if (best != null) {
                use(gen, Lyrics.parse(str(best, "syncedLyrics")), "Puede estar desfasada: ajusta con -0.5s / +0.5s");
                return;
            }
            if (plain != null && seconds > 0 && plainDiff <= 20) {
                use(gen, Lyrics.spread(str(plain, "plainLyrics"), seconds), "Letra sin tiempos: sincronización aproximada");
                return;
            }
            if (captions(gen, t, true)) return;
            if (gen == lyricGen) lyricStatus = "Esta canción no tiene letra disponible";
        });
    }

    private static boolean captions(int gen, Track t, boolean auto) {
        if (t.youtube() == null || gen != lyricGen) return false;
        try {
            List<Lyrics.Line> found = YouTube.captions(t.youtube(), auto);
            if (found.isEmpty()) return false;
            use(gen, found, auto ? "Letra automática de YouTube (puede tener errores)" : "Letra de los subtítulos del video");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void use(int gen, List<Lyrics.Line> found, String note) {
        if (gen != lyricGen) return;
        lines = found;
        lyricStatus = note;
    }
}
