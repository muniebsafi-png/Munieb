package de.texturewahl;

import net.minecraft.client.gui.DrawContext;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.util.Iterator;

/** 2D-Vorschau: PNGs werden im Hintergrund gelesen und als Pixelraster (max. 32x32) gezeichnet. */
public final class Preview {

    /** Heruntergerechnetes Pixelraster (ARGB). w == 0 bedeutet: nicht lesbar. */
    public record Grid(int w, int h, int[] px) {
    }

    private static final Grid FAILED = new Grid(0, 0, new int[0]);
    private static final Map<String, Grid> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> PENDING = ConcurrentHashMap.newKeySet();
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TexturWahl-Preview");
        t.setDaemon(true);
        return t;
    });

    static {
        if (System.getProperty("java.awt.headless") == null) {
            System.setProperty("java.awt.headless", "true");
        }
    }

    private Preview() {
    }

    public static void clear() {
        CACHE.clear();
    }

    /** Liefert das Raster oder null, solange es noch geladen wird. */
    public static Grid get(TextureIndex.Cand c) {
        Grid g = CACHE.get(c.id);
        if (g != null) {
            return g;
        }
        if (PENDING.add(c.id)) {
            EXEC.submit(() -> {
                try {
                    CACHE.put(c.id, decode(c.read()));
                } catch (Throwable t) {
                    CACHE.put(c.id, FAILED);
                } finally {
                    PENDING.remove(c.id);
                }
            });
        }
        return null;
    }

    private static Grid decode(byte[] data) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> it = ImageIO.getImageReaders(in);
            if (!it.hasNext()) {
                return FAILED;
            }
            ImageReader reader = it.next();
            try {
                reader.setInput(in);
                if (reader.getWidth(0) > 4096 || reader.getHeight(0) > 16384) {
                    return FAILED;
                }
                BufferedImage img = reader.read(0);
                int w = img.getWidth();
                int h = img.getHeight();
                if (h > w && h % w == 0) {
                    h = w; // animierter Streifen: nur der erste Frame
                }
                int scale = Math.max(1, (int) Math.ceil(Math.max(w, h) / 32.0));
                int gw = Math.max(1, w / scale);
                int gh = Math.max(1, h / scale);
                int[] px = new int[gw * gh];
                for (int gy = 0; gy < gh; gy++) {
                    for (int gx = 0; gx < gw; gx++) {
                        int sx = Math.min(w - 1, gx * scale + scale / 2);
                        int sy = Math.min(h - 1, gy * scale + scale / 2);
                        px[gy * gw + gx] = img.getRGB(sx, sy);
                    }
                }
                return new Grid(gw, gh, px);
            } finally {
                reader.dispose();
            }
        }
    }

    /** Zeichnet das Raster in ein quadratisches Feld. */
    public static void draw(DrawContext ctx, Grid g, int x, int y, int box) {
        ctx.fill(x, y, x + box, y + box, 0xFF1E1E1E);
        if (g == null || g.w() == 0) {
            return;
        }
        int ps = Math.max(1, box / Math.max(g.w(), g.h()));
        int ox = x + (box - g.w() * ps) / 2;
        int oy = y + (box - g.h() * ps) / 2;
        for (int gy = 0; gy < g.h(); gy++) {
            for (int gx = 0; gx < g.w(); gx++) {
                int c = g.px()[gy * g.w() + gx];
                if ((c >>> 24) == 0) {
                    continue;
                }
                ctx.fill(ox + gx * ps, oy + gy * ps, ox + (gx + 1) * ps, oy + (gy + 1) * ps, c);
            }
        }
    }
}
