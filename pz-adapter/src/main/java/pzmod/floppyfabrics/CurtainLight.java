package pzmod.floppyfabrics;

import java.util.ArrayList;
import java.util.List;
import zombie.GameTime;
import zombie.iso.IsoCamera;
import zombie.iso.IsoCell;
import zombie.iso.IsoGridSquare;
import zombie.iso.IsoLightSource;
import zombie.iso.IsoObject;
import zombie.iso.IsoWorld;
import zombie.iso.objects.IsoCurtain;
import pzmod.floppyfabrics.cloth.Cloth;

/**
 * Daylight slipping past a closed curtain that the wind lifts off an open window (DECISIONS D73).
 * <p>
 * One dim lamppost light per such curtain, on its own square (the room side), local to the building — the same mechanism
 * vanilla uses for a flickering TV ({@code IsoTelevision}: {@code IsoCell.addLamppost}, then new r/g/b with
 * {@code recalcLightTime = -1} and {@code lightSourceUpdate = 100}; {@code LightingJNI.checkLights} pushes the colour).
 * Lampposts are not saved, so nothing reaches the save file.
 * <p>
 * The engine does not add lights up: each tile shows its brightest source (D122). So the light is not a dim extra but the
 * daylight itself: from what vanilla lets through the closed curtain up to what an open one lets in, with daylight's
 * falloff per tile. Below {@link #FADE} it fades in from black: a dim lamppost reaches farther than dim daylight, so one
 * that appeared at the closed curtain's level would pop on the far side of the room.
 * <p>
 * Anti-flicker: the level follows the uncovered share of the window ({@link #gap}) through an exponential filter
 * (τ = {@link #TAU}), is quantised to 1/{@link #STEPS}, moves at most {@link #MAX_STEP} steps per update, and is pushed
 * to the lighting engine at most every {@link #MIN_FRAMES} frames and only when it changes. Main thread only.
 */
final class CurtainLight {
    /** Share of daylight vanilla lets through a closed curtain ({@code LightingJNI.updateChunk}). */
    static final float CLOSED = 0.33f;
    /** Mean outward swing of the hem (m) at which the gap around it counts as fully open. */
    static final float HEM_FULL = 0.6f;
    /** Weight of that gap; the rest is the window height the cloth no longer covers. */
    static final float HEM_SHARE = 0.25f;
    /** Smoothing time constant, seconds. */
    static final float TAU = 0.12f;
    /** Quantisation of the light level (levels per unit). */
    static final int STEPS = 48;
    /** Largest change per update, in steps. */
    static final int MAX_STEP = 3;
    /** Light level by which the light has faded in to {@link #CLOSED}; it moves one step per update below it. */
    static final float FADE = 0.12f;
    /** At most one lighting update per this many frames per curtain (≤ 10/s at 60 fps). */
    static final int MIN_FRAMES = 6;
    /** A light whose curtain has not been drawn for this many frames is removed. */
    private static final int STALE_FRAMES = 30;
    /** Light radius in tiles: brightness falls by 1/16 per tile, as daylight from a window does. */
    private static final int RADIUS = 15;

    private static final List<FlagInstance> lit = new ArrayList<>();

    private CurtainLight() {}

    static int active() {
        return lit.size();
    }

    /**
     * Per draw of a real (non-ghost) curtain instance, after it was stepped.
     * @param live window open/broken; {@code outdoor} outdoors beyond it (only then is there daylight to let in)
     */
    static void update(IsoObject obj, FlagInstance inst, boolean live, boolean outdoor, float dt, int frame) {
        float target = 0f;
        if (FloppyFabrics.curtainLight && live && outdoor && obj instanceof IsoCurtain c && !c.IsOpen()
                && !inst.cloth.isSleeping()) {
            target = FloppyFabrics.curtainLightGain * gap(inst);
        }
        if (dt > 0f) inst.lightLevel = smooth(inst.lightLevel, target, dt);
        if (inst.light == null && inst.lightLevel < 0.5f / STEPS) return; // nothing to show, nothing shown

        float q = next(inst.lightPushed, inst.lightLevel);
        int sky = GameTime.getInstance().getSkyLightLevel(IsoCamera.frameState.playerIndex);
        if ((q == inst.lightPushed && (sky == inst.lightSky || q <= 0f)) || frame - inst.lightFrame < MIN_FRAMES) return;
        inst.lightSky = sky;
        inst.lightFrame = frame;
        inst.lightPushed = q;
        IsoCell cell = IsoWorld.instance.currentCell;
        if (cell == null) return;
        if (q <= 0f) {
            remove(inst);
            return;
        }
        float top = Curtains.barricades(obj, inst.def);
        float r = lamp(channel(sky, 16), top, q), g = lamp(channel(sky, 8), top, q), b = lamp(channel(sky, 0), top, q);
        if (inst.light == null) {
            IsoGridSquare sq = obj.getSquare();
            if (sq == null) return;
            inst.light = new IsoLightSource(sq.getX(), sq.getY(), sq.getZ(), r, g, b, RADIUS,
                    sq.getBuilding());
            cell.addLamppost(inst.light);
            lit.add(inst);
            FloppyFabrics.stats.lightsCreated++;
        } else {
            inst.light.r = r;
            inst.light.g = g;
            inst.light.b = b;
            IsoGridSquare.recalcLightTime = -1f;
            GameTime.instance.lightSourceUpdate = 100f;
        }
        FloppyFabrics.stats.lightUpdates++;
    }

    /** Every frame (UI hook): drops lights of curtains that are no longer drawn (scrolled away, unloaded, evicted). */
    static void sweep(int frame) {
        for (int i = lit.size() - 1; i >= 0; i--) {
            FlagInstance inst = lit.get(i);
            if (inst.light == null || frame - inst.lastDrawnFrame > STALE_FRAMES || frame < inst.lastDrawnFrame) remove(inst);
        }
    }

    static void removeAll() {
        for (int i = lit.size() - 1; i >= 0; i--) remove(lit.get(i));
    }

    private static void remove(FlagInstance inst) {
        if (inst.light != null) {
            IsoCell cell = IsoWorld.instance != null ? IsoWorld.instance.currentCell : null;
            if (cell != null) cell.removeLamppost(inst.light); // life = 0; LightingJNI.checkLights drops it
            else inst.light.life = 0;
            inst.light = null;
            FloppyFabrics.stats.lightsRemoved++;
        }
        inst.lightLevel = 0f;
        inst.lightPushed = 0f;
        lit.remove(inst);
    }

    // ------------------------------------------------------------------ pure parts (unit-tested)

    /** One 0..1 channel of {@code GameTime.getSkyLightLevel}, which packs the sky colour as 0xRRGGBB. */
    static float channel(int sky, int shift) {
        return ((sky >> shift) & 0xFF) / 255f;
    }

    /**
     * Lamppost colour (before the engine's ×2) for a sky channel, the share of daylight the bare window lets in (planks
     * take some) and the light level: black at 0, past {@link #CLOSED} of the sky at {@link #FADE}, {@code top} of it at 1.
     */
    static float lamp(float sky, float top, float level) {
        float l = Math.max(0f, Math.min(1f, level));
        return 0.5f * sky * (CLOSED * Math.min(1f, l / FADE) + Math.max(0f, top - CLOSED) * l);
    }

    /** One step of the exponential filter toward {@code target}. */
    static float smooth(float current, float target, float dt) {
        return current + (target - current) * (1f - (float) Math.exp(-dt / TAU));
    }

    static float quantise(float v) {
        return Math.round(v * STEPS) / (float) STEPS;
    }

    /**
     * The next level to push: the quantised smoothed level, but never more than {@link #MAX_STEP} steps away from the last one pushed —
     * a slew limit, so the room light ramps instead of jumping.
     */
    static float next(float pushed, float smoothed) {
        float q = quantise(smoothed), step = (Math.min(pushed, smoothed) < FADE ? 1f : MAX_STEP) / STEPS;
        if (q > pushed + step) q = pushed + step;
        else if (q < pushed - step) q = pushed - step;
        return quantise(q);
    }

    /**
     * How much of the window the cloth leaves open to the light, 0..1: the share of its height it no longer covers, plus
     * the gap around a hem that swings into the room. Mean over the columns.
     */
    static float gap(FlagInstance inst) {
        Cloth c = inst.cloth;
        float[] p = c.positions(), r = c.reference();
        float nx = inst.def.facing.normalX(), ny = inst.def.facing.normalY();
        int cols = c.cols(), rows = c.rows();
        float bare = 0f, hem = 0f;
        for (int x = 0; x < cols; x++) {
            int bottom = 3 * ((rows - 1) * cols + x), top = 3 * x;
            float height = r[top + 2] - r[bottom + 2], low = p[top + 2];
            for (int y = 1; y < rows; y++) low = Math.min(low, p[3 * (y * cols + x) + 2]);
            if (height > 0f) bare += Math.max(0f, 1f - (p[top + 2] - low) / height);
            hem += Math.max(0f, (p[bottom] - r[bottom]) * nx + (p[bottom + 1] - r[bottom + 1]) * ny);
        }
        return HEM_SHARE * Math.min(1f, hem / cols / HEM_FULL) + (1f - HEM_SHARE) * bare / cols;
    }
}
