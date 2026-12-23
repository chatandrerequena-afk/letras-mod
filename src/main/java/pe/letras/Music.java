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
import java.util.regex.*;

public class Music {
    public record Track(String title, String artist, int seconds, String url, Path file) {}
    public record Line(long ms, String text) {}

    static final String APP = "LetrasPlusMod";
    static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    static final Path FOLDER = FabricLoader.getInstance().getConfigDir().resolve("letras/musica");

    public static volatile List<Track> results = List.of();
    public static volatile List<Line> lines = List.of();
    public static volatile String status = "Busca una canción";
    public static volatile String lyricStatus = "";
    public static volatile Track current;
    public static volatile int volume = 60;
    public static volatile long offset = 0;
    private static volatile boolean paused;
    private static volatile int generation, lyricGen;
    private static volatile SourceDataLine out;
    private static List<Track> queue = List.of();

    static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    static HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).header("User-Agent", APP + "/1.0").build();
    }

    static JsonElement json(String url) throws Exception {
        HttpResponse<String> r = HTTP.send(request(url), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode());
        return JsonParser.parseString(r.body());
    }

    static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    public static void search(String q) {
        if (q.isBlank()) return;
        status = "Buscando...";
        CompletableFuture.runAsync(() -> {
            try {
                List<Track> found = new ArrayList<>();
                String url = "https://api.audius.co/v1/tracks/search?app_name=" + APP + "&query=" + enc(q);
                for (JsonElement e : json(url).getAsJsonObject().getAsJsonArray("data")) {
                    JsonObject o = e.getAsJsonObject();
                    found.add(new Track(str(o, "title"), str(o.getAsJsonObject("user"), "name"),
                            o.has("duration") ? o.get("duration").getAsInt() : 0,
                            "https://api.audius.co/v1/tracks/" + str(o, "id") + "/stream?app_name=" + APP, null));
                }
                results = found;
                status = found.isEmpty() ? "Sin resultados" : "Clic para reproducir";
            } catch (Exception e) {
                status = "Error de búsqueda: " + e.getMessage();
            }
        });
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
                    list.add(new Track(s.length == 2 ? s[1] : n, s.length == 2 ? s[0] : "", 0, null, p));
                });
            }
        } catch (IOException ignored) {}
        return list;
    }

    public static synchronized void play(Track t, List<Track> from) {
        stop();
        int gen = generation;
        queue = from;
        current = t;
        offset = 0;
        status = "Cargando...";
        loadLyrics(t);
        Thread thread = new Thread(() -> run(t, gen), "letras-audio");
        thread.setDaemon(true);
        thread.start();
    }

    private static void run(Track t, int gen) {
        SourceDataLine line = null;
        try (InputStream in = new BufferedInputStream(open(t))) {
            Bitstream stream = new Bitstream(in);
            Decoder decoder = new Decoder();
            Header h;
            while (gen == generation && (h = stream.readFrame()) != null) {
                SampleBuffer buf = (SampleBuffer) decoder.decodeFrame(h, stream);
                if (line == null) {
                    AudioFormat fmt = new AudioFormat(buf.getSampleFrequency(), 16, buf.getChannelCount(), true, false);
                    line = AudioSystem.getSourceDataLine(fmt);
                    line.open(fmt);
                    synchronized (Music.class) {
                        if (gen != generation) break;
                        out = line;
                        if (!paused) line.start();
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
                    if (paused) { Thread.sleep(30); continue; }
                    done += line.write(b, done, b.length - done);
                }
                stream.closeFrame();
            }
            if (line != null && gen == generation) {
                line.drain();
                skip(1);
            }
        } catch (Exception e) {
            if (gen == generation) status = "No se pudo reproducir: " + e.getMessage();
        } finally {
            if (line != null) line.close();
        }
    }

    private static InputStream open(Track t) throws Exception {
        if (t.file() != null) return Files.newInputStream(t.file());
        HttpResponse<InputStream> r = HTTP.send(request(t.url()), HttpResponse.BodyHandlers.ofInputStream());
        if (r.statusCode() >= 300) { r.body().close(); throw new IOException("HTTP " + r.statusCode()); }
        return r.body();
    }

    public static synchronized void stop() {
        generation++;
        lyricGen++;
        paused = false;
        if (out != null) { out.stop(); out.flush(); out = null; }
        current = null;
        lines = List.of();
        status = "Detenido";
    }

    public static synchronized void togglePause() {
        if (current == null) return;
        paused = !paused;
        if (out != null) { if (paused) out.stop(); else out.start(); }
    }

    public static synchronized void skip(int step) {
        int i = queue.indexOf(current);
        if (i >= 0 && i + step >= 0 && i + step < queue.size()) play(queue.get(i + step), queue);
        else if (step > 0) stop();
    }

    public static boolean active() { return current != null; }
    public static boolean paused() { return paused; }
    public static long position() {
        SourceDataLine l = out;
        return l == null ? 0 : l.getMicrosecondPosition() / 1000;
    }

    public static int currentLine() {
        long p = position() + offset;
        List<Line> l = lines;
        int i = -1;
        while (i + 1 < l.size() && l.get(i + 1).ms() <= p) i++;
        return i;
    }

    static List<Line> parse(String lrc) {
        List<Line> list = new ArrayList<>();
        Pattern p = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\](.*)");
        for (String row : lrc.split("\n")) {
            Matcher m = p.matcher(row.trim());
            if (m.matches()) {
                String text = m.group(3).trim();
                list.add(new Line(Long.parseLong(m.group(1)) * 60000 + (long) (Double.parseDouble(m.group(2)) * 1000),
                        text.isEmpty() ? "♪" : text));
            }
        }
        return list;
    }

    static void loadLyrics(Track t) {
        lines = List.of();
        if (t.file() != null) {
            Path lrc = Path.of(t.file().toString().replaceAll("(?i)\\.mp3$", ".lrc"));
            if (Files.exists(lrc)) {
                try { lines = parse(Files.readString(lrc)); lyricStatus = ""; return; }
                catch (IOException ignored) {}
            }
        }
        findLyrics((t.artist() + " " + t.title()).trim(), t.seconds());
    }

    public static void findLyrics(String q, int seconds) {
        int gen = ++lyricGen;
        lines = List.of();
        lyricStatus = "Buscando letra...";
        CompletableFuture.runAsync(() -> {
            try {
                String clean = q.replaceAll("\\(.*?\\)|\\[.*?\\]", " ").trim();
                for (JsonElement e : json("https://lrclib.net/api/search?q=" + enc(clean)).getAsJsonArray()) {
                    JsonObject o = e.getAsJsonObject();
                    String synced = str(o, "syncedLyrics");
                    boolean fits = seconds == 0 || (o.has("duration") && !o.get("duration").isJsonNull()
                            && Math.abs(o.get("duration").getAsDouble() - seconds) <= 8);
                    if (!synced.isEmpty() && fits) {
                        if (gen == lyricGen) { lines = parse(synced); lyricStatus = ""; }
                        return;
                    }
                }
                if (gen == lyricGen) lyricStatus = "Sin letra sincronizada. Escribe 'artista canción' y pulsa Letra";
            } catch (Exception e) {
                if (gen == lyricGen) lyricStatus = "No se pudo cargar la letra";
            }
        });
    }
}
