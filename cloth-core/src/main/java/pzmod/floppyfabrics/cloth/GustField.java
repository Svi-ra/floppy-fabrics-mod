package pzmod.floppyfabrics.cloth;

/**
 * One moving gust field shared by every decoration in the world. Gusts and eddies are patterns frozen into the air and
 * carried along by the wind (Taylor's hypothesis): the field at a point is a fixed 2D noise sampled at the point minus
 * the distance the air has travelled so far. Two awnings side by side are hit by the same gust a moment apart, a string
 * over two tiles sees one continuous field, and a stronger wind brings gusts more often.
 * <p>
 * The travelled distance is <em>integrated</em> ({@link #advance}, once per frame), never computed as speed × clock or
 * position / speed: with those, a small change of the climate wind shifts the phase by an amount proportional to the
 * session length and to the map coordinate, so gusts raced past too fast for a fabric to follow (DECISIONS D119).
 * <p>
 * Deterministic for one sequence of advances. Main thread only.
 */
public final class GustField {
    private static final GustNoise NOISE = new GustNoise(0x5EEDF1E1DL);
    /** Size of a gust front, metres (one noise cell; a full gust cycle is about two). */
    private static final double GUST_CELL = 11.0;
    /** The air pattern moves at √(REF·U): equal to the wind at REF m/s, slower than it in a storm, so gusts stay visible. */
    private static final float REF_SPEED = 8f, MIN_SPEED = 0.25f;

    private double dx, dy, travel;
    private float dirX = 1f, dirY = 0f;

    /** Moves the air on by {@code dt} seconds of the climate wind (wx, wy), m/s. */
    public void advance(float dt, float wx, float wy) {
        if (!(dt > 0f) || !Float.isFinite(wx) || !Float.isFinite(wy)) return;
        float u = (float) Math.sqrt(wx * wx + wy * wy);
        if (u > 0.05f) { dirX = wx / u; dirY = wy / u; }
        double d = Math.sqrt(REF_SPEED * Math.max(MIN_SPEED, u)) * Math.min(dt, 0.25f);
        dx += dirX * d;
        dy += dirY * d;
        travel += d;
    }

    /** Wind speed multiplier (≥ 0) at a world point: 1 ± {@code amount}. */
    public float gust(float x, float y, float amount) {
        if (amount <= 0f) return 1f;
        double px = (x - dx) / GUST_CELL, py = (y - dy) / GUST_CELL;
        float g = 0.65f * NOISE.sample(px, py, 0) + 0.35f * NOISE.sample(px * 2.7 + 11.3, py * 2.7 + 5.1, 1);
        return Math.max(0f, 1f + amount * g);
    }

    /** Eddies of about {@code cell} metres in [-1, 1] at a world point; {@code channel} selects an independent component. */
    public float turbulence(float x, float y, float cell, int channel) {
        return NOISE.sample((x - dx) / cell, (y - dy) / cell, 16 + channel);
    }

    /**
     * Phase (radians) of a wave shed by fabric edges: one cycle per {@code metres} of air travel, so its frequency follows
     * the wind smoothly (√(8U)/metres Hz) and is the same for every object.
     */
    public float phase(float metres) {
        double c = travel / metres;
        return (float) (2 * Math.PI * (c - Math.floor(c)));
    }
}
