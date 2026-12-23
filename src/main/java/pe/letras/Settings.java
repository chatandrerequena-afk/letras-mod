package pe.letras;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;
import java.util.Random;

public final class Settings {
    public enum Shuffle {
        NO("No"), PALABRA("Por palabra"), LINEA("Por frase");
        public final String label;
        Shuffle(String label) { this.label = label; }
    }

    public static Style style = Style.NEON;
    public static Shuffle shuffle = Shuffle.NO;
    public static Lyrics.Mode mode = Lyrics.Mode.MIXTO;
    public static float size = 1.0f;
    public static boolean world = true, bar = false, throughWalls = true, particles = true, share = true;
    private static final Random RANDOM = new Random();
    private static final Path FILE = Music.ROOT.resolve("ajustes.properties");

    public static Style random(Style not) {
        Style[] all = Style.values();
        Style s;
        do s = all[RANDOM.nextInt(all.length)]; while (s == not);
        return s;
    }

    public static void load() {
        if (!Files.exists(FILE)) return;
        Properties p = new Properties();
        try (var in = Files.newInputStream(FILE)) {
            p.load(in);
            style = Style.valueOf(p.getProperty("estilo", style.name()));
            shuffle = Shuffle.valueOf(p.getProperty("aleatorio", shuffle.name()));
            mode = Lyrics.Mode.valueOf(p.getProperty("texto", mode.name()));
            size = Float.parseFloat(p.getProperty("tamano", "1.0"));
            world = Boolean.parseBoolean(p.getProperty("mundo", "true"));
            bar = Boolean.parseBoolean(p.getProperty("barra", "false"));
            particles = Boolean.parseBoolean(p.getProperty("particulas", "true"));
            share = Boolean.parseBoolean(p.getProperty("compartir", "true"));
            throughWalls = Boolean.parseBoolean(p.getProperty("atraves", "true"));
            Music.volume = Integer.parseInt(p.getProperty("volumen", "60"));
        } catch (IOException | IllegalArgumentException ignored) {}
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("estilo", style.name());
        p.setProperty("aleatorio", shuffle.name());
        p.setProperty("texto", mode.name());
        p.setProperty("tamano", Float.toString(size));
        p.setProperty("mundo", Boolean.toString(world));
        p.setProperty("barra", Boolean.toString(bar));
        p.setProperty("particulas", Boolean.toString(particles));
        p.setProperty("compartir", Boolean.toString(share));
        p.setProperty("atraves", Boolean.toString(throughWalls));
        p.setProperty("volumen", Integer.toString(Music.volume));
        try {
            Files.createDirectories(FILE.getParent());
            try (var out = Files.newOutputStream(FILE)) { p.store(out, "Letras+"); }
        } catch (IOException ignored) {}
    }
}
