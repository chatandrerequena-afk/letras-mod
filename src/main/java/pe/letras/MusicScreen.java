package pe.letras;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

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
        h = Math.min(240, height - 12);
        x = (width - w) / 2;
        y = (height - h) / 2;
        local = Music.local();

        String[] tabs = {"Buscar", "Letra", "Mis MP3"};
        for (int i = 0; i < 3; i++) {
            int n = i;
            button(tabs[i], x + 8 + i * 64, y + 20, 60, () -> { tab = n; scroll = 0; rebuildWidgets(); });
        }

        box = new EditBox(font, x + 8, y + 42, w - 70, 18, Component.literal("Buscar"));
        box.setMaxLength(100);
        box.setHint(Component.literal("Artista o canción..."));
        box.setValue(query);
        box.setResponder(s -> query = s);
        addRenderableWidget(box);
        button(tab == 1 ? "Letra" : "Buscar", x + w - 58, y + 42, 50, this::submit);

        int by = y + h - 24, bx = x + 8;
        button("<<", bx, by, 24, () -> Music.skip(-1));
        button("Pausa", bx + 26, by, 40, Music::togglePause);
        button(">>", bx + 68, by, 24, () -> Music.skip(1));
        button("Stop", bx + 94, by, 32, Music::stop);
        button("Vol-", bx + 132, by, 28, () -> Music.volume = Math.max(0, Music.volume - 10));
        button("Vol+", bx + 162, by, 28, () -> Music.volume = Math.min(100, Music.volume + 10));
        button(LetrasClient.hud ? "HUD: sí" : "HUD: no", bx + 196, by, 48,
                () -> { LetrasClient.hud = !LetrasClient.hud; rebuildWidgets(); });
        if (tab == 1) {
            button("-0.5s", x + w - 80, y + 20, 36, () -> Music.offset -= 500);
            button("+0.5s", x + w - 42, y + 20, 36, () -> Music.offset += 500);
        }
    }

    private void submit() {
        if (tab == 1) {
            Music.findLyrics(query, 0);
        } else {
            tab = 0;
            scroll = 0;
            Music.search(query);
            rebuildWidgets();
        }
    }

    private List<Music.Track> list() { return tab == 2 ? local : Music.results; }
    private int top() { return y + 66; }
    private int bottom() { return y + h - 42; }
    private int rows() { return (bottom() - top()) / 22; }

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
        else {
            List<Music.Track> list = list();
            for (int i = 0; i < rows() && i + scroll < list.size(); i++) {
                Music.Track t = list.get(i + scroll);
                int ry = top() + i * 22;
                boolean hover = mx >= x + 8 && mx < x + w - 8 && my >= ry && my < ry + 20;
                g.fill(x + 8, ry, x + w - 8, ry + 20, hover ? 0xFF3A2B66 : 0xFF1D1B33);
                g.text(font, cut(t.title(), w - 30), x + 13, ry + 2, t.equals(Music.current) ? 0xFFFF8AD8 : 0xFFFFFFFF, false);
                g.text(font, cut(t.artist(), w - 30), x + 13, ry + 11, 0xFF9A96BC, false);
            }
            if (list.isEmpty())
                g.centeredText(font, tab == 2 ? "Pon MP3 en config/letras/musica" : Music.status, x + w / 2, top() + 20, 0xFF9A96BC);
        }
        g.disableScissor();

        Music.Track c = Music.current;
        String info = c == null ? Music.status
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
        List<Music.Line> lines = Music.lines;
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

    private static String time(long s) { return String.format("%d:%02d", s / 60, s % 60); }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (tab != 1 && event.x() >= x + 8 && event.x() < x + w - 8 && event.y() >= top()) {
            int row = (int) (event.y() - top()) / 22;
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
        if ((event.key() == 257 || event.key() == 335) && box.isFocused()) { submit(); return true; }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
