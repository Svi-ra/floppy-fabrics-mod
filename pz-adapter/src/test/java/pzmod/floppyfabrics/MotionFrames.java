package pzmod.floppyfabrics;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import javax.imageio.ImageIO;
import pzmod.floppyfabrics.cloth.GustField;

/**
 * Dev-only: draws a canopy's sprite frame by frame through the mod's displacement field, one row per wind, for checking by
 * eye. Args: sprite PNG folder (tools/flagtool.py extract), output folder, sprite names.
 */
final class MotionFrames {
    public static void main(String[] a) throws Exception {
        Map<String, FlagDef> defs = MotionReport.defs();
        float[] winds = {0f, 5f, 12f, 20f, 33f};
        int shots = 8, every = 6, w = 128;
        for (int n = 2; n < a.length; n++) {
            FlagDef d = defs.get(a[n]);
            BufferedImage src = ImageIO.read(new File(a[0], a[n] + ".png"));
            int y0 = src.getHeight(), y1 = 0;
            for (int y = 0; y < src.getHeight(); y++) for (int x = 0; x < src.getWidth(); x++)
                if (src.getRGB(x, y) >>> 24 > 100) { y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
            y0 -= 12;
            int h = y1 - y0 + 30;
            BufferedImage out = new BufferedImage(shots * w, winds.length * h, BufferedImage.TYPE_INT_RGB);
            for (int r = 0; r < winds.length; r++) {
                CanopyInstance ci = new CanopyInstance(d, 10, 20, 0);
                Decorations.CanopyField f = new Decorations.CanopyField();
                f.inst = ci;
                GustField air = new GustField();
                float[] o = new float[6];
                for (int i = 0; i < 240 + shots * every; i++) {
                    float u = winds[r];
                    air.advance(1 / 60f, -.8f * u, -.6f * u);
                    ci.canopy.setWind(-.8f * u * d.exposure, -.6f * u * d.exposure, 0f);
                    ci.canopy.step(1 / 60f, air);
                    if (i < 240 || (i - 240) % every != 0) continue;
                    ci.project();
                    int col = (i - 240) / every;
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out.setRGB(col * w + x, r * h + y, 0x5A6E5A);
                    for (float y = 0; y < src.getHeight(); y += 0.25f) for (float x = 0; x < src.getWidth(); x += 0.25f) {
                        int c = src.getRGB((int) x, (int) y); // forward, like the game's mesh
                        if (c >>> 24 <= 100) continue;
                        f.sample(x, y, o);
                        int px = (int) (x + o[0]), py = (int) (y + o[1]) - y0;
                        if (px >= 0 && px < w && py >= 0 && py < h) out.setRGB(col * w + px, r * h + py, c & 0xFFFFFF);
                    }
                }
            }
            ImageIO.write(out, "png", new File(a[1], "frames_" + a[n] + ".png"));
        }
    }
}
