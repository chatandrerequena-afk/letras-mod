package pe.letras;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Busca y baja canciones con yt-dlp. */
public final class YouTube {
    private static final Path CACHE = Music.ROOT.resolve("cache");

    private static Process start(List<String> args) throws IOException {
        List<String> cmd = new ArrayList<>(List.of(Tools.ytdlp(), "--ignore-config", "--encoding", "utf-8", "--no-warnings"));
        if (Tools.deno() != null) cmd.addAll(List.of("--js-runtimes", "deno:" + Tools.deno()));
        cmd.addAll(args);
        return new ProcessBuilder(cmd).redirectErrorStream(true).start();
    }

    /** Lee la salida línea a línea; devuelve el primer error, o null. */
    private static String read(Process p, Consumer<String> rows) throws Exception {
        String error = null;
        try (var r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            for (String row; (row = r.readLine()) != null; ) {
                if (row.startsWith("ERROR") && error == null) error = row;
                rows.accept(row);
            }
        }
        if (p.waitFor() == 0) return null;
        return error == null ? "yt-dlp falló" : error;
    }

    static List<Music.Track> list(String target) throws Exception {
        List<Music.Track> found = new ArrayList<>();
        Process p = start(List.of("--flat-playlist", "--playlist-end", "100", "--print",
                "%(id)s\t%(duration|0)s\t%(view_count|0)s\t%(channel,uploader|)s\t%(title)s", "--", target));
        String error = read(p, row -> {
            String[] s = row.split("\t", 5);
            if (s.length < 5 || !s[0].matches("[A-Za-z0-9_-]{11}")) return;
            Music.views.put(s[0], number(s[2]));
            found.add(new Music.Track(s[4], s[3].equals("NA") ? "" : s[3], (int) number(s[1]), null, null, s[0]));
        });
        if (error != null && found.isEmpty()) {
            if (Tools.update()) return list(target);
            throw new IOException(error);
        }
        return found;
    }

    private static long number(String s) {
        try { return (long) Double.parseDouble(s); } catch (NumberFormatException e) { return 0; }
    }

    /** Pide likes y fecha de cada video (tarda unos segundos). */
    static Process details(List<String> ids, Runnable each) throws Exception {
        List<String> args = new ArrayList<>(List.of("--skip-download", "--ignore-errors", "--ignore-no-formats-error",
                "--print", "%(id)s\t%(like_count|0)s\t%(upload_date|0)s", "--"));
        for (String id : ids) args.add("https://www.youtube.com/watch?v=" + id);
        Process p = start(args);
        Thread t = new Thread(() -> {
            try {
                read(p, row -> {
                    String[] s = row.split("\t", 3);
                    if (s.length < 3 || !s[0].matches("[A-Za-z0-9_-]{11}")) return;
                    Music.likes.put(s[0], number(s[1]));
                    Music.dates.put(s[0], number(s[2]));
                    each.run();
                });
            } catch (Exception ignored) {}
        }, "letras-detalles");
        t.setDaemon(true);
        t.start();
        return p;
    }

    /** wanted: falso si el usuario ya cambió de canción. */
    static Path fetch(String id, BooleanSupplier wanted) throws Exception {
        Path done = CACHE.resolve(id + ".mp3");
        if (Files.exists(done)) return done;
        if (!Tools.ready()) throw new IOException(Tools.status);
        Path tmp = CACHE.resolve("tmp");
        Files.createDirectories(tmp);
        Path source = tmp.resolve(id + ".audio");
        List<String> args = List.of("--no-playlist", "-f", "bestaudio/best", "--force-overwrites",
                "-o", source.toString(), "--", "https://www.youtube.com/watch?v=" + id);
        Process p = start(args);
        Music.track(p);
        String error = read(p, row -> {});
        if (error != null) {
            if (!wanted.getAsBoolean() || !Tools.update()) throw new IOException(error);
            p = start(args);
            Music.track(p);
            error = read(p, row -> {});
            if (error != null) throw new IOException(error);
        }
        Path mp3 = tmp.resolve(id + ".mp3");
        p = new ProcessBuilder(Tools.ffmpeg(), "-y", "-loglevel", "error", "-i", source.toString(),
                "-vn", "-ac", "2", "-ar", "44100", "-b:a", "160k", mp3.toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        Music.track(p);
        if (p.waitFor() != 0) throw new IOException("No se pudo convertir el audio");
        Files.deleteIfExists(source);
        Files.move(mp3, done, StandardCopyOption.REPLACE_EXISTING);
        return done;
    }

    /** Letra sacada de los subtítulos del video. auto = los generados por YouTube. */
    static List<Lyrics.Line> captions(String id, boolean auto) throws Exception {
        if (!Tools.ready()) return List.of();
        Path dir = CACHE.resolve("subs").resolve(id + (auto ? "-auto" : ""));
        Files.createDirectories(dir);
        Process p = start(List.of("--no-playlist", "--skip-download", "--ignore-no-formats-error",
                auto ? "--write-auto-subs" : "--write-subs", "--sub-langs", auto ? ".*-orig" : "es.*,en.*",
                "--sub-format", "json3", "-o", dir.resolve("sub").toString(),
                "--", "https://www.youtube.com/watch?v=" + id));
        read(p, row -> {});
        List<Path> files;
        try (var s = Files.list(dir)) {
            files = s.filter(f -> f.toString().endsWith(".json3"))
                    .sorted(Comparator.comparing((Path f) -> !f.getFileName().toString().contains(".es"))).toList();
        }
        if (files.isEmpty()) return List.of();
        List<Lyrics.Line> lines = new ArrayList<>();
        JsonObject root = JsonParser.parseString(Files.readString(files.get(0))).getAsJsonObject();
        for (JsonElement e : root.getAsJsonArray("events")) {
            JsonObject event = e.getAsJsonObject();
            if (!event.has("segs")) continue;
            StringBuilder text = new StringBuilder();
            for (JsonElement seg : event.getAsJsonArray("segs")) text.append(Music.str(seg.getAsJsonObject(), "utf8"));
            String clean = Lyrics.caption(text.toString());
            if (!clean.isEmpty()) lines.add(new Lyrics.Line(event.get("tStartMs").getAsLong(), clean));
        }
        return lines;
    }
}
