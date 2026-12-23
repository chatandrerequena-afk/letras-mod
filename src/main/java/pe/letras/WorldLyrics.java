package pe.letras;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.*;

/** Las palabras aparecen delante del jugador y se quedan flotando en el mundo. */
public final class WorldLyrics {
    private record Floating(Lyrics.Word word, Style style, Vec3 pos, long born, float tilt, int seed) {}

    private static final List<Floating> alive = new ArrayList<>();
    private static final Random RANDOM = new Random();
    private static List<Lyrics.Line> source;
    private static Lyrics.Mode sourceMode;
    private static List<Lyrics.Word> words = List.of();
    private static int next, slot, lastLine = -1;
    private static long lastTime;
    private static Style lineStyle = Style.CLASICO;
    private static Object level;

    static void render(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (level != mc.level) { level = mc.level; alive.clear(); }
        overHeads(context, mc);
        if (!Settings.world) { alive.clear(); return; }
        spawn(mc);
        if (alive.isEmpty()) return;

        long now = System.nanoTime();
        alive.removeIf(f -> (now - f.born) / 1_000_000 > f.word.life());
        PoseStack pose = context.poseStack();
        Vec3 camera = context.levelState().cameraRenderState.pos;
        Font font = mc.font;

        for (Floating f : alive) {
            long age = (now - f.born) / 1_000_000;
            float life = (float) age / f.word.life();
            float alpha = Math.min(1f, age / 180f) * Math.min(1f, (1f - life) * 4f);
            if (alpha < 0.05f) continue;

            float t = age / 1000f, dx = 0, dy = 0, grow = 1, spin = f.tilt;
            String text = f.word.text();
            switch (f.style.motion) {
                case SUBIR -> dy = t * 0.25f;
                case POP -> grow = age < 250 ? 0.4f + (float) Math.sin(age / 250.0 * 2.2) * 0.9f : 1f + 0.03f * (float) Math.sin(t * 6);
                case OLA -> dy = 0.18f * (float) Math.sin(t * 4 + f.seed);
                case FLOTAR -> { dy = t * 0.12f; dx = 0.2f * (float) Math.sin(t * 2 + f.seed); }
                case ZOOM -> grow = 0.6f + Math.min(1f, age / 350f) * 0.4f + life * 0.25f;
                case MAQUINA -> text = text.substring(0, Math.max(1, Math.min(text.length(), (int) (age / 55) + 1)));
                case REBOTE -> dy = Math.abs((float) Math.sin(t * 7)) * 0.6f * (float) Math.exp(-t * 1.6);
                case TEMBLAR -> { dx = 0.05f * (float) Math.sin(age / 17.0); dy = 0.05f * (float) Math.cos(age / 23.0); }
                case GIRAR -> spin += (1f - Math.min(1f, age / 500f)) * 360f;
                case CAER -> dy = 1.2f - Math.min(1.2f, t * 2.4f) - Math.max(0, t - 0.5f) * 0.2f;
            }

            FormattedCharSequence seq = paint(text, f.style, age).getVisualOrderText();
            float scale = 0.025f * Settings.size * f.style.scale * grow * (f.word.phrase() ? 1.2f : 1.8f);
            int a = Math.max(8, (int) (alpha * 255)) << 24;

            if (Settings.particles) particles(context, f, age, a);

            // las frases largas se parten en varias líneas centradas
            List<FormattedCharSequence> rows = f.word.phrase()
                    ? font.split(paint(text, f.style, age), 110) : List.of(seq);

            pose.pushPose();
            pose.translate(f.pos.x - camera.x, f.pos.y - camera.y + dy, f.pos.z - camera.z);
            pose.mulPose(context.levelState().cameraRenderState.orientation);
            pose.translate(dx, 0, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(spin));
            pose.scale(scale, -scale, scale);
            for (int i = 0; i < rows.size(); i++) {
                FormattedCharSequence row = rows.get(i);
                context.submitNodeCollector().submitText(pose, -font.width(row) / 2f, -4f + (i - (rows.size() - 1) / 2f) * 10f,
                        row, f.style.outline == 0,
                        Settings.throughWalls ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL,
                        0xF000F0, a | 0xFFFFFF, 0, f.style.outline == 0 ? 0 : a | f.style.outline);
            }
            pose.popPose();
        }
    }

    /** Destellos de colores alrededor de cada palabra. */
    private static void particles(LevelRenderContext context, Floating f, long age, int alpha) {
        Vec3 camera = context.levelState().cameraRenderState.pos;
        PoseStack pose = context.poseStack();
        Random r = new Random(f.born);
        int count = f.word.phrase() ? 26 : 8;
        float spread = f.word.phrase() ? 2.6f : 1.1f;
        for (int i = 0; i < count; i++) {
            double x = (r.nextDouble() - 0.5) * spread * 2;
            double y = (r.nextDouble() - 0.5) * spread - age / 1000.0 * (0.2 + r.nextDouble() * 0.5);
            double z = (r.nextDouble() - 0.5) * spread;
            int color = Color.HSBtoRGB(r.nextFloat(), 0.55f, 1f) & 0xFFFFFF;
            float size = 0.015f + r.nextFloat() * 0.02f;
            pose.pushPose();
            pose.translate(f.pos.x + x - camera.x, f.pos.y + y - camera.y, f.pos.z + z - camera.z);
            pose.mulPose(context.levelState().cameraRenderState.orientation);
            pose.scale(size, -size, size);
            context.submitNodeCollector().submitText(pose, -3f, -4f,
                    Component.literal(i % 3 == 0 ? "✦" : "◆").getVisualOrderText(), false,
                    Font.DisplayMode.NORMAL, 0xF000F0, alpha | color, 0, 0);
            pose.popPose();
        }
    }

    /** Sobre la cabeza de cada jugador: canción, minuto y la línea que está sonando. */
    private static void overHeads(LevelRenderContext context, Minecraft mc) {
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (Map.Entry<UUID, Together.Heard> e : Together.peers.entrySet()) {
            Player p = mc.level.getPlayerByUUID(e.getKey());
            if (p == null || p.isInvisible() || p.isShiftKeyDown() || p.distanceTo(mc.player) > 48) continue;
            Net.Song s = e.getValue().song();
            long sec = e.getValue().position() / 1000;
            if (s.seconds() > 0) sec = Math.min(sec, s.seconds());
            String time = (s.paused() ? "⏸ " : "▶ ") + clock(sec) + (s.seconds() > 0 ? " / " + clock(s.seconds()) : "");
            List<String> rows = new ArrayList<>();
            rows.add("♫ " + s.title());
            if (!s.artist().isEmpty()) rows.add(s.artist());
            rows.add(time);
            if (!s.lyric().isEmpty()) rows.add("“" + s.lyric() + "”");
            label(context, mc, p.getPosition(partial).add(0, p.getBbHeight() + 0.9, 0), rows);
        }
    }

    private static void label(LevelRenderContext context, Minecraft mc, Vec3 pos, List<String> rows) {
        Vec3 camera = context.levelState().cameraRenderState.pos;
        PoseStack pose = context.poseStack();
        pose.pushPose();
        pose.translate(pos.x - camera.x, pos.y - camera.y, pos.z - camera.z);
        pose.mulPose(context.levelState().cameraRenderState.orientation);
        pose.scale(0.02f, -0.02f, 0.02f);
        for (int i = 0; i < rows.size(); i++) {
            String row = mc.font.plainSubstrByWidth(rows.get(i), 180);
            context.submitNodeCollector().submitText(pose, -mc.font.width(row) / 2f, (i - rows.size() + 1) * 10f,
                    Component.literal(row).getVisualOrderText(), false, Font.DisplayMode.NORMAL,
                    0xF000F0, i == 0 ? 0xFFFF8AD8 : 0xFFFFFFFF, 0x80000000, 0);
        }
        pose.popPose();
    }

    private static String clock(long s) { return String.format("%d:%02d", s / 60, s % 60); }

    private static Component paint(String text, Style style, long age) {
        MutableComponent out = Component.empty();
        int[] points = text.codePoints().toArray();
        for (int i = 0; i < points.length; i++) {
            int color;
            if (style.colors[0] == -1) color = Color.HSBtoRGB((i * 0.08f + age / 1500f) % 1f, 0.6f, 1f) & 0xFFFFFF;
            else color = style.colors[(int) ((i / 2 + age / 250) % style.colors.length)];
            out.append(Component.literal(new String(points, i, 1))
                    .withStyle(s -> s.withColor(color).withBold(style.bold)));
        }
        return out;
    }

    private static void spawn(Minecraft mc) {
        if (!Music.active() || !Music.sounding()) return;
        if (source != Music.lines || sourceMode != Settings.mode) {
            source = Music.lines;
            sourceMode = Settings.mode;
            words = Lyrics.words(source, sourceMode);
            next = 0;
            lastLine = -1;
            lastTime = -1;
        }
        long time = Music.position() + Music.offset;
        // si cambió el tiempo de golpe (ajuste o letra recién cargada), saltar sin soltar todo junto
        if (lastTime < 0 || time < lastTime - 100 || time > lastTime + 1500) {
            next = 0;
            while (next < words.size() && words.get(next).ms() < time - 300) next++;
        }
        lastTime = time;
        while (next < words.size() && words.get(next).ms() <= time) add(mc, words.get(next++));
    }

    private static void add(Minecraft mc, Lyrics.Word word) {
        if (word.line() != lastLine) {
            lastLine = word.line();
            slot = 0;
            if (Settings.shuffle == Settings.Shuffle.LINEA) lineStyle = Settings.random(lineStyle);
        }
        Style style = switch (Settings.shuffle) {
            case NO -> Settings.style;
            case PALABRA -> Settings.random(null);
            case LINEA -> lineStyle;
        };

        double yaw = Math.toRadians(mc.player.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 move = mc.player.getDeltaMovement();
        // adelantar la palabra según la velocidad para que no la atravieses caminando
        Vec3 ahead = new Vec3(move.x, 0, move.z).scale(16);

        double side = 0, height = 1.4, distance = 8;
        if (!word.phrase()) {
            double[] sides = { -2.6, -0.2, 2.4 };
            side = sides[slot % 3] + (RANDOM.nextDouble() - 0.5);
            height = 0.9 - (slot / 3) % 3 * 0.7 + (RANDOM.nextDouble() - 0.5) * 0.4;
            distance = 6 + RANDOM.nextDouble() * 1.5;
            slot++;
        }
        Vec3 pos = mc.player.getEyePosition().add(forward.scale(distance)).add(right.scale(side))
                .add(ahead).add(0, height, 0);
        float tilt = word.phrase() ? 0 : (RANDOM.nextFloat() - 0.5f) * 16f;
        alive.add(new Floating(word, style, pos, System.nanoTime(), tilt, RANDOM.nextInt(100)));
        if (alive.size() > 40) alive.remove(0);
    }
}
