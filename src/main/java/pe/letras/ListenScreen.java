package pe.letras;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.*;

/** Ctrl+N: jugadores con música, del más cercano al más lejano. */
public class ListenScreen extends Screen {
    private String shown = "";

    public ListenScreen() { super(Component.literal("Escuchar juntos")); }

    private double distance(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.level == null ? null : mc.level.getPlayerByUUID(id);
        return p == null || mc.player == null ? Double.MAX_VALUE : p.distanceTo(mc.player);
    }

    private String name(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
        return info == null ? "Jugador" : info.getProfile().name();
    }

    private List<UUID> ordered() {
        List<UUID> ids = new ArrayList<>(Together.peers.keySet());
        ids.sort(Comparator.comparingDouble(this::distance));
        return ids;
    }

    private String signature() {
        StringBuilder s = new StringBuilder(String.valueOf(Together.following));
        Together.peers.forEach((id, h) -> s.append(id).append(h.song().id()));
        return s.toString();
    }

    @Override
    protected void init() {
        shown = signature();
        int row = 0;
        for (UUID id : ordered()) {
            if (row >= 6) break;
            Net.Song song = Together.peers.get(id).song();
            double d = distance(id);
            String where = d == Double.MAX_VALUE ? "lejos" : Math.round(d) + " m";
            String label = (id.equals(Together.following) ? "▶ " : "") + name(id) + " (" + where + ") - " + song.title();
            int w = Math.min(320, width - 20);
            addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(label, w - 10)),
                            b -> { Together.follow(id); rebuildWidgets(); })
                    .bounds((width - w) / 2, 50 + row++ * 22, w, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Dejar de escuchar"), b -> {
            Together.unfollow();
            Music.stopPlayback();
            rebuildWidgets();
        }).bounds(width / 2 - 70, 50 + 6 * 22 + 4, 140, 20).build());
    }

    @Override
    public void tick() {
        if (!shown.equals(signature())) rebuildWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.centeredText(font, "♫ Escuchar juntos", width / 2, 24, 0xFFE9DDFF);
        String note = Together.peers.isEmpty()
                ? "Nadie está compartiendo música (el servidor también necesita el mod)"
                : Music.status;
        g.centeredText(font, font.plainSubstrByWidth(note, width - 10), width / 2, 36, 0xFF9A96BC);
        super.extractRenderState(g, mx, my, delta);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 78 && event.hasControlDown()) { onClose(); return true; }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
