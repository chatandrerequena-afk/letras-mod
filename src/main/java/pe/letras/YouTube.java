package pe.letras;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Usa el programa yt-dlp (instalado por el usuario) para buscar y bajar el audio. */
public final class YouTube {
    static final String MISSING = "Falta yt-dlp: ejecuta instalar-youtube.bat y reinicia el juego";
    private static final Path CACHE = Music.ROOT.resolve("cache");
    private static volatile String program;

    public static synchronized boolean available() {
        if (program != null) return true;
        boolean win = System.getProperty("os.name").toLowerCase().contains("win");
        String exe = win ? "yt-dlp.exe" : "yt-dlp";
        List<String> candidates = new ArrayList<>();
        candidates.add(Music.ROOT.resolve("bin").resolve(exe).toString());
        String local = System.getenv("LOCALAPPDATA");
        if (local != null) candidates.add(Path.of(local, "Microsoft", "WinGet", "Links", exe).toString());
        candidates.add(exe);
        for (String c : candidates) {
            try {
                Process p = new ProcessBuilder(c, "--version").redirectErrorStream(true).start();
                p.getInputStream().readAllBytes();
                if (p.waitFor() == 0) { program = c; return true; }
            } catch (Exception ignored) {}
        }
        return false;
    }

    private static Process start(List<String> args) throws IOException {
        List<String> cmd = new ArrayList<>(List.of(program, "--ignore-config", "--encoding", "utf-8", "--no-warnings"));
        cmd.addAll(args);
        return new ProcessBuilder(cmd).redirectErrorStream(true).start();
    }

    private static List<String> run(Process p) throws Exception {
        List<String> rows = new ArrayList<>();
        try (var r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String row;
            while ((row = r.readLine()) != null) rows.add(row);
        }
        if (p.waitFor() != 0 && rows.stream().noneMatch(s -> s.contains("\t"))) {
            String error = rows.stream().filter(s -> s.startsWith("ERROR")).findFirst().orElse("yt-dlp falló");
            throw new IOException(error);
        }
        return rows;
    }

    static List<Music.Track> list(String target) throws Exception {
        List<Music.Track> found = new ArrayList<>();
        Process p = start(List.of("--flat-playlist", "--playlist-end", "100", "--print",
                "%(id)s\t%(duration|0)s\t%(channel,uploader|)s\t%(title)s", "--", target));
        for (String row : run(p)) {
            String[] s = row.split("\t", 4);
            if (s.length < 4 || !s[0].matches("[A-Za-z0-9_-]{11}")) continue;
            int seconds = 0;
            try { seconds = (int) Double.parseDouble(s[1]); } catch (NumberFormatException ignored) {}
            found.add(new Music.Track(s[3], s[2].equals("NA") ? "" : s[2], seconds, null, null, s[0]));
        }
        return found;
    }

    static Path fetch(String id) throws Exception {
        Path done = CACHE.resolve(id + ".mp3");
        if (Files.exists(done)) return done;
        if (!available()) throw new IOException(MISSING);
        Path tmp = CACHE.resolve("tmp");
        Files.createDirectories(tmp);
        Process p = start(List.of("--no-playlist", "-x", "--audio-format", "mp3", "--audio-quality", "4",
                "-o", tmp.resolve("%(id)s.%(ext)s").toString(), "--", "https://www.youtube.com/watch?v=" + id));
        Music.track(p);
        run(p);
        Path file = tmp.resolve(id + ".mp3");
        if (!Files.exists(file)) throw new IOException("No se creó el MP3 (¿falta ffmpeg?)");
        Files.move(file, done, StandardCopyOption.REPLACE_EXISTING);
        return done;
    }
}
