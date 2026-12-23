package pe.letras;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.http.HttpResponse;
import java.util.*;
import java.util.concurrent.*;

/** Portadas (miniaturas) de las canciones. */
public final class Covers {
    public static final int W = 80, H = 45;
    private static final Map<String, Identifier> ready = new ConcurrentHashMap<>();
    private static final Set<String> asked = ConcurrentHashMap.newKeySet();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "letras-portadas");
        t.setDaemon(true);
        return t;
    });

    /** Devuelve la textura, o null mientras se descarga. */
    static Identifier get(String id) {
        if (id == null) return null;
        if (asked.add(id)) POOL.execute(() -> load(id));
        return ready.get(id);
    }

    private static void load(String id) {
        try {
            var r = Music.HTTP.send(Music.request("https://i.ytimg.com/vi/" + id + "/mqdefault.jpg"),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() != 200) return;
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(r.body()));
            if (src == null) return;
            BufferedImage small = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = small.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, W, H, null);
            g.dispose();
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(small, "png", png);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                try {
                    NativeImage image = NativeImage.read(new ByteArrayInputStream(png.toByteArray()));
                    Identifier key = Identifier.fromNamespaceAndPath("letras",
                            "portada/" + HexFormat.of().formatHex(id.getBytes()));
                    mc.getTextureManager().register(key, new DynamicTexture(() -> "letras portada", image));
                    ready.put(id, key);
                } catch (IOException ignored) {}
            });
        } catch (Exception ignored) {}
    }
}
