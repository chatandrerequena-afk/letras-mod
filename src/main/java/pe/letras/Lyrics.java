package pe.letras;

import java.util.*;
import java.util.regex.*;

/** Lógica de letras (sin clases de Minecraft, para poder probarla aparte). */
public final class Lyrics {
    public record Line(long ms, String text) {}
    public record Word(long ms, long life, String text, boolean phrase, int line) {}

    public enum Mode {
        MIXTO("Mixto"), PALABRAS("Palabras"), FRASES("Frases");
        public final String label;
        Mode(String label) { this.label = label; }
    }

    private static final Pattern STAMP = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]");

    public static List<Line> parse(String lrc) {
        List<Line> list = new ArrayList<>();
        for (String row : lrc.split("\n")) {
            String rest = row.trim();
            List<Long> times = new ArrayList<>();
            Matcher m = STAMP.matcher(rest);
            int end = 0;
            while (m.find() && m.start() == end) {
                times.add(Long.parseLong(m.group(1)) * 60000 + Math.round(Double.parseDouble(m.group(2)) * 1000));
                end = m.end();
            }
            if (times.isEmpty()) continue;
            String text = rest.substring(end).trim();
            for (long t : times) list.add(new Line(t, text.isEmpty() ? "♪" : text));
        }
        list.sort(Comparator.comparingLong(Line::ms));
        return list;
    }

    /** Limpia un subtítulo: quita [Música], notas y saltos de línea. */
    public static String caption(String s) {
        return s.replaceAll("\\[.*?\\]|\\(.*?\\)|[♪♫>]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Letra sin tiempos: se reparte a lo largo de la canción (aproximado). */
    public static List<Line> spread(String plain, int seconds) {
        List<String> rows = new ArrayList<>();
        for (String r : plain.split("\n")) if (!r.isBlank()) rows.add(r.trim());
        List<Line> list = new ArrayList<>();
        if (rows.isEmpty() || seconds <= 0) return list;
        long total = rows.stream().mapToLong(String::length).sum();
        long start = seconds * 80L, span = seconds * 870L, done = 0;
        for (String r : rows) {
            list.add(new Line(start + span * done / total, r));
            done += r.length();
        }
        return list;
    }

    /** Parte cada línea en palabras; el tiempo de cada una se calcula según su largo. */
    public static List<Word> words(List<Line> lines, Mode mode) {
        List<Word> out = new ArrayList<>();
        int sung = 0;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            String text = line.text().replace("♪", " ").trim();
            if (text.isEmpty()) continue;
            long gap = i + 1 < lines.size() ? lines.get(i + 1).ms() - line.ms() : 4000;
            long span = Math.max(300, Math.min(gap, 500 + text.length() * 110L));
            boolean phrase = mode == Mode.FRASES || (mode == Mode.MIXTO && sung % 4 == 3);
            sung++;
            if (phrase) {
                out.add(new Word(line.ms(), Math.max(2500, span + 900), text, true, i));
                continue;
            }
            String[] parts = text.split("\\s+");
            int total = 0;
            for (String p : parts) total += p.length() + 1;
            long done = 0;
            for (String p : parts) {
                out.add(new Word(line.ms() + span * done / total, 2600, p, false, i));
                done += p.length() + 1;
            }
        }
        return out;
    }

    /** Devuelve {artista, título} limpios a partir del nombre de un video. */
    public static String[] clean(String artist, String title) {
        String t = title.replaceAll("\\(.*?\\)|\\[.*?\\]|【.*?】|「|」", " ");
        t = t.replaceAll("(?i)\\b(official\\s*(music\\s*)?(video|audio)?|music video|lyric video|lyrics?|letra|video oficial|audio oficial|visualizer|sub(titulad[oa])? (al )?español|hd|4k)\\b", " ");
        t = t.split("\\||//")[0];
        t = t.replaceAll("(?i)\\s(ft\\.?|feat\\.?)\\s.*?(?=\\s[-–—]\\s|$)", " ");
        String a = artist.replaceAll("(?i)\\s*-\\s*topic$|vevo$|\\bofficial\\b|\\boficial\\b", " ");
        String[] s = t.split("\\s[-–—]\\s", 2);
        if (s.length == 2 && !s[0].isBlank() && !s[1].isBlank()) { a = s[0]; t = s[1]; }
        return new String[] { squash(a), squash(t) };
    }

    private static String squash(String s) {
        return s.replaceAll("[\"“”]", " ").replaceAll("\\s+", " ").replaceAll("^[\\s\\-–—:]+|[\\s\\-–—:]+$", "");
    }
}
