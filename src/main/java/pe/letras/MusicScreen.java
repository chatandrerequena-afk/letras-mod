package pe.letras;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.Year;
import java.util.List;

public class MusicScreen extends Screen {
    private static int tab = 0;
    private static String query = "";
    private int x, y, w, h, scroll;
    private EditBox box;
    private List<Music.Track> local = List.of();

    public MusicScreen() { super(Component.literal("Letras+")); }

    private void button(String label, int bx, int by, int bw, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(bx, by, bw, 18).build());
    }

    @Override
    protected void init() {
        w = Math.min(380, width - 16);
        h = Math.min(260, height - 12);
        x = (width - w) / 2;
        y = (height - h) / 2;
        local = Music.local();

        String[] tabs = {"Buscar", "Letra", "Mis MP3", "Estilos", "Éxitos"};
        for (int i = 0; i < 5; i++) {
            int n = i;
            button(tabs[i], x + 8 + i * 64, y + 20, 60, () -> { tab = n; scroll = 0; rebuildWidgets(); });
        }

        if (tab == 3) styles();
        else if (tab == 4) hits();
        else if (tab == 0) {
            box = new EditBox(font, x + 8, y + 42, w - 180, 18, Component.literal("Buscar"));
            box.setMaxLength(300);
            box.setHint(Component.literal("Canción, artista o link..."));
            box.setValue(query);
            box.setResponder(s -> query = s);
            addRenderableWidget(box);
            button("Buscar", x + w - 168, y + 42, 56, this::submit);
            button("Orden: " + Music.sort.label, x + w - 108, y + 42, 100, () -> {
                Music.sort = Music.Sort.values()[(Music.sort.ordinal() + 1) % Music.Sort.values().length];
                Music.applySort();
                scroll = 0;
                rebuildWidgets();
            });
        }

        int by = y + h - 24, bx = x + 8;
        button("<<", bx, by, 24, () -> Music.skip(-1));
        button("Pausa", bx + 26, by, 40, Music::togglePause);
        button(">>", bx + 68, by, 24, () -> Music.skip(1));
        button("Stop", bx + 94, by, 32, Music::stop);
        button("Vol-", bx + 132, by, 28, () -> Music.volume = Math.max(0, Music.volume - 10));
        button("Vol+", bx + 162, by, 28, () -> Music.volume = Math.min(100, Music.volume + 10));
        button("Aleatorio", bx + 196, by, 62, () -> {
            Settings.style = Settings.random(Settings.style);
            Settings.shuffle = Settings.Shuffle.NO;
            rebuildWidgets();
        });
        if (tab == 1) {
            button("-0.5s", x + w - 80, y + 42, 36, () -> Music.offset -= 500);
            button("+0.5s", x + w - 42, y + 42, 36, () -> Music.offset += 500);
        }
    }

    private void styles() {
        int cell = (w - 16) / 3, by = y + 42;
        button("Texto: " + Settings.mode.label, x + 8, by, cell - 2, () -> {
            Settings.mode = Lyrics.Mode.values()[(Settings.mode.ordinal() + 1) % 3];
            rebuildWidgets();
        });
        button("Aleatorio: " + Settings.shuffle.label, x + 8 + cell, by, cell - 2, () -> {
            Settings.shuffle = Settings.Shuffle.values()[(Settings.shuffle.ordinal() + 1) % 3];
            rebuildWidgets();
        });
        button("Tamaño: " + Math.round(Settings.size * 100) + "%", x + 8 + cell * 2, by, cell - 2, () -> {
            Settings.size = Settings.size >= 1.75f ? 0.5f : Settings.size + 0.25f;
            rebuildWidgets();
        });
        button("Letras 3D: " + yes(Settings.world), x + 8, by + 19, cell - 2,
                () -> { Settings.world = !Settings.world; rebuildWidgets(); });
        button("Ver a través: " + yes(Settings.throughWalls), x + 8 + cell, by + 19, cell - 2,
                () -> { Settings.throughWalls = !Settings.throughWalls; rebuildWidgets(); });
        button("Barra arriba: " + yes(Settings.bar), x + 8 + cell * 2, by + 19, cell - 2,
                () -> { Settings.bar = !Settings.bar; rebuildWidgets(); });

        button("Partículas: " + yes(Settings.particles), x + 8, by + 38, cell - 2,
                () -> { Settings.particles = !Settings.particles; rebuildWidgets(); });
        button("Compartir: " + yes(Settings.share), x + 8 + cell, by + 38, cell - 2,
                () -> { Settings.share = !Settings.share; rebuildWidgets(); });
        button("Escuchar (Ctrl+N)", x + 8 + cell * 2, by + 38, cell - 2,
                () -> minecraft.setScreen(new ListenScreen()));

        int small = (w - 16) / 4;
        Style[] all = Style.values();
        for (int i = 0; i < all.length; i++) {
            Style st = all[i];
            int color = st.colors[0] == -1 ? 0x7CF5D0 : st.colors[0];
            boolean on = st == Settings.style && Settings.shuffle == Settings.Shuffle.NO;
            addRenderableWidget(Button.builder(
                    Component.literal((on ? "▶ " : "") + st.label).withStyle(c -> c.withColor(color)),
                    b -> { Settings.style = st; Settings.shuffle = Settings.Shuffle.NO; rebuildWidgets(); })
                    .bounds(x + 8 + (i % 4) * small, by + 58 + (i / 4) * 17, small - 2, 16).build());
        }
    }

    private static String yes(boolean b) { return b ? "sí" : "no"; }

    @Override
    public void removed() { Settings.save(); }

    private static final String[][] HITS = {
            {"Éxitos latinos", "exitos latinos"}, {"Reguetón", "reggaeton exitos"}, {"Trap latino", "trap latino"},
            {"Salsa", "salsa exitos"}, {"Bachata", "bachata exitos"}, {"Cumbia", "cumbia peruana exitos"},
            {"Corridos", "corridos tumbados"}, {"Baladas", "baladas en español"}, {"Pop", "pop hits"},
            {"Rock en español", "rock en español"}, {"Electrónica", "electronic hits"}, {"K-pop", "kpop hits"},
    };

    private void hits() {
        int cell = (w - 16) / 3;
        for (int i = 0; i < HITS.length; i++) {
            String search = HITS[i][1] + " " + Year.now().getValue();
            button(HITS[i][0], x + 8 + (i % 3) * cell, y + 48 + (i / 3) * 22, cell - 2, () -> {
                tab = 0;
                scroll = 0;
                query = search;
                Music.search(search);
                rebuildWidgets();
            });
        }
    }

    private void submit() {
        scroll = 0;
        Music.search(query);
    }

    private List<Music.Track> list() { return tab == 2 ? local : Music.results; }
    private static final int ROW = 27;
    private int top() { return y + 66; }
    private int bottom() { return y + h - 42; }
    private int rows() { return (bottom() - top()) / ROW; }

    private String cut(String s, int max) { return font.plainSubstrByWidth(s, max); }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFFB388FF);
        g.fill(x, y, x + w, y + h, 0xF0121222);
        g.fill(x, y, x + w, y + 16, 0xFF2A1E4A);
        g.text(font, "♫ Letras+", x + 8, y + 4, 0xFFE9DDFF, true);
        g.fill(x + 8 + tab * 64, y + 39, x + 68 + tab * 64, y + 40, 0xFFFF8AD8);

        g.enableScissor(x, top(), x + w, bottom());
        if (tab == 1) lyrics(g);
        else if (tab == 0 || tab == 2) {
            List<Music.Track> list = list();
            for (int i = 0; i < rows() && i + scroll < list.size(); i++) {
                Music.Track t = list.get(i + scroll);
                int ry = top() + i * ROW;
                boolean hover = mx >= x + 8 && mx < x + w - 8 && my >= ry && my < ry + ROW - 2;
                g.fill(x + 8, ry, x + w - 8, ry + ROW - 2, hover ? 0xFF3A2B66 : 0xFF1D1B33);
                Identifier cover = Covers.get(t.youtube());
                if (cover != null)
                    g.blit(RenderPipelines.GUI_TEXTURED, cover, x + 10, ry + 1, 0f, 0f, 41, 23,
                            Covers.W, Covers.H, Covers.W, Covers.H);
                else {
                    g.fill(x + 10, ry + 1, x + 51, ry + 24, 0xFF2A1E4A);
                    g.centeredText(font, "♫", x + 30, ry + 8, 0xFFB388FF);
                }
                g.text(font, cut(t.title(), w - 70), x + 56, ry + 3, t.equals(Music.current) ? 0xFFFF8AD8 : 0xFFFFFFFF, false);
                g.text(font, cut(t.artist() + info(t), w - 70), x + 56, ry + 14, 0xFF9A96BC, false);
            }
            if (list.isEmpty())
                g.centeredText(font, cut(tab == 2 ? "Pon MP3 en config/letras/musica" : shownStatus(), w - 16), x + w / 2, top() + 20, 0xFF9A96BC);
        }
        g.disableScissor();

        String note = tab == 1 ? Music.lyricStatus : "";
        if (!note.isEmpty() && !Music.lines.isEmpty())
            g.text(font, cut(note, w - 16), x + 8, bottom() - 9, 0xFFFFB74D, false);

        Music.Track c = Music.current;
        boolean notice = !Tools.status.isEmpty() || Music.status.startsWith("Consultando");
        String info = notice || c == null || (!Music.sounding() && !Music.paused()) ? shownStatus()
                : (Music.paused() ? "⏸ " : "▶ ") + time(Music.position() / 1000)
                + (c.seconds() > 0 ? "/" + time(c.seconds()) : "") + "  " + c.title() + "  · vol " + Music.volume;
        g.text(font, cut(info, w - 16), x + 8, y + h - 37, 0xFFB9F6CA, false);
        if (c != null && c.seconds() > 0) {
            int p = (int) Math.min(w - 16, (w - 16) * Music.position() / (c.seconds() * 1000L));
            g.fill(x + 8, y + h - 27, x + w - 8, y + h - 26, 0xFF33304F);
            g.fill(x + 8, y + h - 27, x + 8 + p, y + h - 26, 0xFFB388FF);
        }
        super.extractRenderState(g, mx, my, delta);
    }

    private void lyrics(GuiGraphicsExtractor g) {
        List<Lyrics.Line> lines = Music.lines;
        int mid = (top() + bottom()) / 2;
        if (lines.isEmpty()) {
            g.centeredText(font, cut(Music.lyricStatus, w - 16), x + w / 2, mid, 0xFF9A96BC);
            return;
        }
        int cur = Music.currentLine();
        for (int i = Math.max(0, cur - 6); i < Math.min(lines.size(), Math.max(cur, 0) + 7); i++) {
            int ly = mid + (i - Math.max(cur, 0)) * 15;
            int color = i == cur ? 0xFFFFE0A3 : Math.abs(i - cur) == 1 ? 0xFFB7B3D6 : 0xFF66627F;
            g.centeredText(font, cut(lines.get(i).text(), w - 16), x + w / 2, ly, color);
        }
    }

    private String shownStatus() { return Tools.status.isEmpty() ? Music.status : Tools.status; }

    /** Dato extra según el orden elegido. */
    private String info(Music.Track t) {
        if (t.youtube() == null) return "";
        if (Music.sort == Music.Sort.LIKES && Music.likes.containsKey(t.youtube()))
            return "  ·  " + compact(Music.likes.get(t.youtube())) + " likes";
        if (Music.sort == Music.Sort.NUEVOS && Music.dates.getOrDefault(t.youtube(), 0L) > 0) {
            long d = Music.dates.get(t.youtube());
            return "  ·  " + d % 100 + "/" + d / 100 % 100 + "/" + d / 10000;
        }
        long v = Music.views.getOrDefault(t.youtube(), 0L);
        return v > 0 ? "  ·  " + compact(v) + " vistas" : "";
    }

    private static String compact(long n) {
        if (n >= 1_000_000) return n / 1_000_000 + " M";
        return n >= 1000 ? n / 1000 + " mil" : Long.toString(n);
    }

    private static String time(long s) { return String.format("%d:%02d", s / 60, s % 60); }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if ((tab == 0 || tab == 2) && event.x() >= x + 8 && event.x() < x + w - 8 && event.y() >= top()) {
            int row = (int) (event.y() - top()) / ROW;
            List<Music.Track> list = list();
            if (row < rows() && row + scroll < list.size()) {
                Music.play(list.get(row + scroll), list);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, Math.min(Math.max(0, list().size() - rows()), scroll - (int) Math.signum(sy)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 77 && event.hasControlDown()) { onClose(); return true; }
        if ((event.key() == 257 || event.key() == 335) && tab == 0 && box.isFocused()) { submit(); return true; }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
