package pzmod.floppyfabrics;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** How the shipped fabrics move on screen, frame by frame, from a breeze to a storm (D119); see {@link MotionReport}. */
class MotionTest {
    private static final float[] WINDS = {5f, 12f, 33f};

    /** Runs a fabric over the winds; every one must move more than the last and never flicker. */
    private static MotionReport.Stats[] sweep(String name, FlagDef d, MotionReport.Factory make, float maxHz, float maxStep) {
        MotionReport.Stats[] out = new MotionReport.Stats[WINDS.length];
        for (int i = 0; i < WINDS.length; i++) {
            MotionReport.Stats s = out[i] = MotionReport.run(make.make(), WINDS[i], WINDS[i] * d.exposure, -0.6f, -0.8f, null);
            String at = name + " at " + WINDS[i] + " m/s: ";
            assertTrue(s.hz() < maxHz, at + s.hz() + " Hz");
            assertTrue(s.step95() < maxStep, at + s.step95() + " px between frames");
            assertTrue(s.reversals() < 0.35f, at + "jitter, " + s.reversals() + " of frames turn back");
        }
        return out;
    }

    @Test
    void tentsAndAwningsBreatheMoreInAStrongerWindWithoutStrobing() throws Exception {
        Map<String, FlagDef> defs = MotionReport.defs();
        for (String sprite : new String[]{"camping_04_5", "camping_01_0", "camping_03_10", "location_military_tent_01_20", "walls_decoration_01_84"}) {
            FlagDef d = defs.get(sprite);
            MotionReport.Stats[] s = sweep(sprite, d, () -> new MotionReport.CanopySubject(d, 10, 20, false), 4f, 3f);
            assertTrue(s[1].rms() > 2f * s[0].rms() && s[2].rms() > 2f * s[1].rms(), sprite + ": " + s[0] + s[1] + s[2]);
            assertTrue(s[2].rms() > 1f, sprite + " visibly moves in a storm: " + s[2].rms());
        }
    }

    @Test
    void flagsAndBannersFlapWithoutFlickerOrRubberStretch() throws Exception {
        Map<String, FlagDef> defs = MotionReport.defs();
        for (String sprite : new String[]{"street_decoration_01_16", "walls_decoration_01_16", "signs_one-off_09_336", "signs_one-off_09_312"}) {
            FlagDef d = defs.get(sprite);
            MotionReport.ClothSubject[] last = new MotionReport.ClothSubject[1];
            sweep(sprite, d, () -> last[0] = new MotionReport.ClothSubject(d, Prototypes.NEAR), 6f, 14f);
            assertTrue(last[0].maxStretch < 0.3f, sprite + " stretched by " + last[0].maxStretch);
            sweep(sprite + " (far)", d, () -> last[0] = new MotionReport.ClothSubject(d, Prototypes.FAR), 6f, 14f);
            assertTrue(last[0].maxStretch < 0.3f, sprite + " (far) stretched by " + last[0].maxStretch);
        }
    }

    /** At 144 frames/s a cloth stepped at 60 or 120 Hz still moves on every frame. */
    @Test
    void clothMovesEvenlyAtHighFrameRates() throws Exception {
        FlagDef d = MotionReport.defs().get("walls_decoration_01_16");
        FlagInstance fi = new FlagInstance(d, 1L, Prototypes.NEAR);
        WindProvider.setForTests(2f, 8f);
        int still = 0, k = 2 * (fi.cloth.particleCount() - 3);
        float last = 0f;
        for (int f = 0; f < 600; f++) {
            fi.update(f, 1f / 144f, 0.5f);
            fi.project(f, 2);
            if (f > 100 && fi.screen[k] == last) still++;
            last = fi.screen[k];
        }
        WindProvider.setForTests(0f, 0f);
        assertTrue(still < 5, still + " of 500 frames stood still");
    }
}
