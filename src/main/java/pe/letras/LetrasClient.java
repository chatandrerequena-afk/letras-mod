package pe.letras;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public class LetrasClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Settings.load();
        Tools.prepareAsync();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("letras", "main"));
        KeyMapping menu = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.letras.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_M, cat));
        KeyMapping random = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.letras.random", InputConstants.Type.KEYSYM, InputConstants.KEY_K, cat));
        KeyMapping listen = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.letras.listen", InputConstants.Type.KEYSYM, InputConstants.KEY_N, cat));
        Together.init();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Together.tick(mc);
            while (listen.consumeClick())
                if (mc.hasControlDown() && mc.screen == null) mc.setScreen(new ListenScreen());
            while (menu.consumeClick())
                if (mc.hasControlDown() && mc.screen == null) mc.setScreen(new MusicScreen());
            while (random.consumeClick())
                if (mc.screen == null) {
                    Settings.style = Settings.random(Settings.style);
                    Settings.shuffle = Settings.Shuffle.NO;
                    Settings.save();
                }
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(WorldLyrics::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("letras", "hud"), (g, delta) -> drawHud(g));
    }

    static void drawHud(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.bar || mc.screen != null || !Music.active() || Music.lines.isEmpty()) return;
        Font f = mc.font;
        int i = Music.currentLine();
        String now = i < 0 ? "♪ ♪ ♪" : Music.lines.get(i).text();
        String next = i + 1 < Music.lines.size() ? Music.lines.get(i + 1).text() : "";
        int max = g.guiWidth() - 40, cx = g.guiWidth() / 2;
        now = f.plainSubstrByWidth(now, max);
        next = f.plainSubstrByWidth(next, max);
        int w = Math.max(120, Math.max(f.width(now), f.width(next))) + 20;
        g.fill(cx - w / 2, 8, cx + w / 2, 40, 0xA0101020);
        g.fill(cx - w / 2, 8, cx + w / 2, 9, 0xFFB388FF);
        g.centeredText(f, now, cx, 14, 0xFFFFE0A3);
        g.centeredText(f, next, cx, 27, 0xFF8C8CA8);
    }
}
