package pzmod.floppyfabrics.cloth;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Canopies: membrane following the wind, coupled valance flaps, bounds, sleep, gust field (D81, D119). */
class CanopyTest {
    private static final float DT = 1f / 60f;
    private static final float SIN35 = (float) Math.sin(Math.toRadians(35)), COS35 = (float) Math.cos(Math.toRadians(35));

    /** A south-facing market canopy: panel sloping down to the south, valance along its south hem. */
    private static Canopy stall() {
        Canopy c = new Canopy(Canopy.AWNING, 1f, 1f, 0f, SIN35, COS35, 8, 0.2f);
        c.setCenter(10.5f, 20.5f);
        for (int k = 0; k < 8; k++) c.setFlap(k, 10f + k / 7f, 21f, 0f, 1f);
        return c;
    }

    private static void run(Canopy c, float seconds, GustField air, float wx, float wy) {
        c.setWind(wx, wy, 0f);
        for (int i = 0; i < (int) (seconds / DT); i++) {
            air.advance(DT, wx, wy);
            c.step(DT, air);
        }
    }

    /** Mean, standard deviation and frequency (Hz) of the fundamental (or a flap) over 40 s of a wind, after 4 s. */
    private static float[] stats(Canopy c, float wx, float wy, boolean flap) {
        GustField air = new GustField();
        run(c, 4f, air, wx, wy);
        int n = 2400;
        float[] x = new float[n];
        for (int i = 0; i < n; i++) {
            air.advance(DT, wx, wy);
            c.step(DT, air);
            x[i] = flap ? c.flap(4) : c.mode(0);
        }
        double mean = 0;
        for (float v : x) mean += v;
        mean /= n;
        double var = 0;
        int crossings = 0;
        for (int i = 0; i < n; i++) {
            var += (x[i] - mean) * (x[i] - mean);
            if (i > 0 && (x[i - 1] - mean) * (x[i] - mean) < 0) crossings++;
        }
        return new float[]{(float) mean, (float) Math.sqrt(var / n), crossings / 2f / (n * DT)};
    }

    private static Canopy tent() {
        Canopy c = new Canopy(Canopy.TENT, 1f, 1.2f, 0.866f, 0f, 0.5f, 0, 0f);
        c.setCenter(10.5f, 20.5f);
        return c;
    }

    @Test
    void calmCanopyIsAsleepAtRest() {
        Canopy c = stall();
        assertTrue(c.isSleeping());
        assertEquals(0, c.step(DT, new GustField()));
        assertEquals(0f, c.mode(0));
        assertEquals(0f, c.flap(3));
    }

    @Test
    void windIntoThePanelPressesItInAndCrossWindLiftsIt() {
        assertTrue(stats(stall(), 0f, -5f, false)[0] < -0.002f, "pressed in by a breeze into the sloping top");
        assertTrue(stats(stall(), 5f, 0f, false)[0] > 0.001f, "lifted by the suction of air flowing over it");
    }

    @Test
    void aStrongerWindBelliesAndMovesTheFabricMore() {
        for (boolean tent : new boolean[]{false, true}) {
            float mean = 0f, std = 0f;
            for (float u : new float[]{2f, 4f, 8f, 14f, 22f}) {
                float[] s = tent ? stats(tent(), -u, 0f, false) : stats(stall(), 0f, -u, false);
                assertTrue(-s[0] > mean, "the bulge grows with the wind: " + -s[0] + " after " + mean + " at " + u);
                assertTrue(s[1] > std, "and so does the motion: " + s[1] + " after " + std + " at " + u);
                // a steep tent wall takes the wind head-on; on a flat awning pressure and lift nearly cancel
                if (tent) assertTrue(s[1] < 0.8f * -s[0], "around a bulge, not a vibration about zero: std " + s[1] + " mean " + s[0]);
                mean = -s[0];
                std = s[1];
            }
        }
    }

    /** At 60 frames/s anything much above 6 Hz reads as strobing, not as fabric (the D86 flutter ran at 12-23 Hz). */
    @Test
    void nothingVibratesFasterThanTheEyeCanFollow() {
        for (float u : new float[]{3f, 8f, 16f, 33f}) {
            assertTrue(stats(stall(), 0f, -u, false)[2] < 6f, "awning panel at " + u);
            assertTrue(stats(tent(), -u, 0f, false)[2] < 5f, "tent at " + u);
            assertTrue(stats(stall(), 0f, u, true)[2] < 7f, "valance at " + u);
        }
    }

    @Test
    void valanceFlutters() {
        Canopy c = stall();
        float[] s = stats(c, 0f, 12f, true); // out through the hem
        assertTrue(s[1] > 0.04f, "flaps keep moving: std " + s[1]);
        assertTrue(s[2] > 1f, "at a visible frequency: " + s[2] + " Hz");
        // neighbouring flaps move together (a wave along the hem, not noise)
        GustField air = new GustField();
        double corr = 0, n3 = 0, n4 = 0;
        for (int i = 0; i < 240; i++) {
            air.advance(DT, 0f, 12f);
            c.step(DT, air);
            corr += c.flap(3) * c.flap(4);
            n3 += c.flap(3) * c.flap(3);
            n4 += c.flap(4) * c.flap(4);
        }
        assertTrue(corr / Math.sqrt(n3 * n4) > 0.5, "neighbours correlated: " + corr / Math.sqrt(n3 * n4));
    }

    @Test
    void amplitudesStayBoundedInAStormAndAfterHitches() {
        Canopy storm = stall();
        storm.setWind(0f, -45f, -5f);
        GustField air = new GustField();
        for (int i = 0; i < 600; i++) {
            air.advance(0.1f, 0f, -45f);
            storm.step(0.1f, air);
            for (int k = 0; k < Canopy.MODES; k++) assertTrue(Math.abs(storm.mode(k)) <= 1.2f * Canopy.AWNING.maxAmplitude);
            for (int k = 0; k < 8; k++) assertTrue(Math.abs(storm.flap(k)) <= Canopy.AWNING.maxFlap + 1e-6f);
        }
    }

    @Test
    void settlesBackToSleepWhenTheWindDrops() {
        Canopy c = stall();
        GustField air = new GustField();
        run(c, 4f, air, 10f, 10f);
        assertFalse(c.isSleeping());
        run(c, 30f, air, 0f, 0f);
        assertTrue(c.isSleeping());
        assertEquals(0f, c.mode(0));
        assertEquals(0f, c.flap(4));
    }

    @Test
    void theGustFieldIsCarriedByTheWind() {
        Canopy a = stall(), b = stall();
        run(a, 3f, new GustField(), 2f, 7f);
        run(b, 3f, new GustField(), 2f, 7f);
        for (int k = 0; k < 8; k++) assertEquals(a.flap(k), b.flap(k), 0f);
        // at 8 m/s the pattern moves with the wind: what is at x now is at x + 4 m half a second later
        GustField f = new GustField();
        float g0 = f.gust(100f, 50f, 0.5f);
        for (int i = 0; i < 50; i++) f.advance(0.01f, 8f, 0f);
        assertEquals(g0, f.gust(104f, 50f, 0.5f), 1e-4f);
    }

    /** Gusts used to race when the climate wind drifted: the phase was clock × frequency and position / speed (D119). */
    @Test
    void aDriftingWindDoesNotMakeGustsRaceLateInASessionOrFarOutOnTheMap() {
        float[] slope = new float[2];
        for (int late = 0; late < 2; late++) {
            GustField f = new GustField();
            float x = late == 0 ? 10f : 12000f, y = late == 0 ? 10f : 9000f;
            if (late == 1) for (int i = 0; i < 200_000; i++) f.advance(0.2f, 6f, 5f); // 11 hours in
            float last = f.gust(x, y, 0.5f);
            for (int i = 0; i < 3600; i++) {
                double u = 8 + Math.sin(i * DT * 0.3), dir = 0.7 + 0.3 * Math.sin(i * DT * 0.2);
                f.advance(DT, (float) (u * Math.cos(dir)), (float) (u * Math.sin(dir)));
                float g = f.gust(x, y, 0.5f);
                slope[late] = Math.max(slope[late], Math.abs(g - last) / DT);
                last = g;
            }
        }
        assertTrue(slope[0] < 3f && slope[1] < 3f, "gust change per second: " + slope[0] + " and " + slope[1]);
    }
}
