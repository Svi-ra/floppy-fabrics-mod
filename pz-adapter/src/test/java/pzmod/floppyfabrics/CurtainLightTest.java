package pzmod.floppyfabrics;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Light past a lifted closed curtain (D73) and barricades (D74): the pure parts. */
class CurtainLightTest {

    @Test
    void metalSheetSealsTheWindowPlanksPartlyBarsNot() {
        assertEquals(0f, Curtains.barricadeFactor(true, 0), "metal sheet = closed window");
        assertEquals(0f, Curtains.barricadeFactor(true, 3), "metal sheet wins over planks");
        assertEquals(1f, Curtains.barricadeFactor(false, 0), "no planks (metal bars only): air passes");
        assertEquals(0.6f, Curtains.barricadeFactor(false, 2), 1e-6f);
        assertEquals(0.2f, Curtains.barricadeFactor(false, 4), 1e-6f);
        assertEquals(0.2f, Curtains.barricadeFactor(false, 9), 1e-6f, "clamped to 4 planks");
    }

    /** The engine shows each tile's brightest source, so anything below the closed curtain's own light is invisible (D122). */
    @Test
    void lightStartsAtTheClosedCurtainsDaylightAndRisesAboveIt() {
        assertEquals(0f, CurtainLight.lamp(1f, 1f, 0f), "at rest: nothing, so it can come and go unseen");
        assertTrue(2f * CurtainLight.lamp(1f, 1f, 1f / CurtainLight.STEPS) < 0.08f, "the first step is below any lit tile");
        assertTrue(2f * CurtainLight.lamp(1f, 1f, 0.12f) > CurtainLight.CLOSED + 0.05f, "a small gap already shows");
        assertEquals(1f, 2f * CurtainLight.lamp(1f, 1f, 1f), 1e-6f, "uncovered: as an open curtain");
        assertEquals(CurtainLight.CLOSED, 2f * CurtainLight.lamp(1f, 0.2f, 1f), 1e-6f, "four planks: nothing extra");
    }

    @Test
    void lightFollowsTheSkyColour() {
        int dusk = 0x40_30_20;
        assertEquals(0x40 / 255f, CurtainLight.channel(dusk, 16), 1e-6f);
        assertEquals(0x30 / 255f, CurtainLight.channel(dusk, 8), 1e-6f);
        assertEquals(0x20 / 255f, CurtainLight.channel(dusk, 0), 1e-6f);
        assertEquals(1f, CurtainLight.channel(0xFFFFFF, 0), 1e-6f);
        assertEquals(0f, CurtainLight.lamp(CurtainLight.channel(0, 16), 1f, 1f), "night: no daylight to let in");
    }

    /**
     * A real curtain at an open window with wind blowing in: the room must visibly brighten and keep changing, in small
     * steps, and get brighter with the wind; still air adds nothing.
     */
    @Test
    void flutteringCurtainVisiblyChangesTheRoomLight() {
        try {
            float[] calm = room(0f), breeze = room(20f), wind = room(30f), strong = room(60f);
            assertTrue(calm[1] < CurtainLight.CLOSED + 0.02f, "still air: " + calm[1]);
            assertTrue(breeze[0] > CurtainLight.CLOSED + 0.03f, "breeze: " + breeze[0]);
            assertTrue(wind[0] > breeze[0] + 0.05f && strong[0] > wind[0] + 0.05f,
                    "brighter with the wind: " + breeze[0] + " " + wind[0] + " " + strong[0]);
            assertTrue(wind[2] > 0.08f && strong[2] > 0.08f, "it flickers: " + wind[2] + " " + strong[2]);
            for (float[] r : new float[][] {breeze, wind, strong}) {
                assertTrue(r[3] <= 0.06f, "no hard jumps: " + r[3]);
            }
        } finally {
            WindProvider.setForTests(0f, 0f);
        }
    }

    /** The window tile: the brightest of our light and what the closed curtain lets through. */
    private static float seen(float level) {
        return Math.max(CurtainLight.CLOSED, 2f * CurtainLight.lamp(1f, 1f, level));
    }

    /** {mean, max, 5..95 % range, largest step} of the window tile's brightness over 40 s at 60 fps, full daylight. */
    private static float[] room(float kph) {
        FlagInstance f = new FlagInstance(
                Curtains.measure("fixtures_windows_curtains_02_18", FlagDef.Facing.S, 30f, 60f, 60f, 110f), 1L, 0);
        WindProvider.setForTests(0f, kph / 3.6f);
        float dt = 1f / 60f, level = 0f, pushed = 0f, sum = 0f, step = 0f;
        float[] seen = new float[2400];
        for (int i = 0; i < 2700; i++) {
            f.update(i, dt, FloppyFabrics.curtainExposure * 0.5f);
            level = CurtainLight.smooth(level, 0.9f * CurtainLight.gap(f), dt);
            float before = seen(pushed);
            if (i % CurtainLight.MIN_FRAMES == 0) pushed = CurtainLight.next(pushed, level);
            float now = seen(pushed);
            step = Math.max(step, Math.abs(now - before));
            if (i >= 300) {
                seen[i - 300] = now;
                sum += now;
            }
        }
        java.util.Arrays.sort(seen);
        float[] r = {sum / seen.length, seen[seen.length - 1], seen[seen.length * 19 / 20] - seen[seen.length / 20], step};
        System.out.printf("curtain light %.0f km/h: mean %.2f range %.2f step %.3f%n", kph, r[0], r[2], r[3]);
        return r;
    }
}
