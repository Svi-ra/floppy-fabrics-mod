package pzmod.floppyfabrics.cloth;

import java.util.Arrays;

/**
 * Fabric stretched over a frame — an awning, a market-stall canopy, a tent — with an optional free valance (the hanging
 * hem along its front). Not a cloth sheet: the panel is held on every side by the frame, so it does not hang or fold;
 * it bellies, breathes with the gusts and ripples, while the valance flaps about the edge it is sewn to.
 *
 * <h2>Panel: a taut membrane following the wind pressure (DECISIONS D119; replaces the oscillator of D81/D86)</h2>
 * A membrane fixed on its boundary moves as a sum of standing modes φ_mn = sin(mπs)·sin(nπt); this model keeps
 * m = 1..3 across the width and n = 1..2 down the slope. A 1 m canvas panel in a wind is so light and so stiffly tensioned
 * that its own vibration is far above 10 Hz: the eye never sees it, only the shape the panel takes under the changing
 * pressure. So each modal amplitude a follows its static equilibrium through a short, well damped response:
 * <pre>
 *   a'' + 2ζω·a' + ω²·(a − a_eq) = 0
 *   a_eq = A_ref · S(F_mn / F_ref) / k_mn  +  A_ref · flutter wave
 * </pre>
 * <ul>
 *   <li>F_mn = Γ_mn·½ρ·(Cn·(w·n)|w·n| + Cl·|w∥|²) + ½ρ·Cg·|w|²·η_mn: wind into the panel presses it in, flow over it lifts
 *       it, and eddies carried over it by the wind ({@link GustField}) push it unevenly. Γ = 16/(π²mn) for odd m, n.</li>
 *   <li>S(x) = 2x / (1 + |x|^⅔): proportional in a breeze, ∝ x^⅓ in a storm (a stretched fabric stiffens), S(1) = 1.
 *       k_mn = (ω_mn/ω_11)²: finer ripples are stiffer.</li>
 *   <li>Flutter: above {@code flutterSpeed} a ripple runs over the fabric with the wind, at a frequency that rises with
 *       the wind (about 2 to 5 Hz), in bursts, always smaller than the bulge it rides on.</li>
 * </ul>
 *
 * <h2>Valance: coupled flaps</h2>
 * One flap per node along the hem, a strip of height L hinged at its top (θ &gt; 0 = hem swinging outward):
 * <pre>
 *   θ_k'' = −(3g/2L + k_b)·sinθ_k + c·(θ_{k−1} − 2θ_k + θ_{k+1}) − 2ζω·θ_k' + K·cosθ·v|v| + K·q·σ·sin(phase − x_k/λ)
 * </pre>
 * The coupling c is the fabric's tension along the hem (a disturbance runs along it as a wave); the last term is vortex
 * shedding off the hem, a wave travelling along it. Flap positions sample the shared {@link GustField}, so the hem of the
 * next canopy continues the wave.
 * <p>
 * Fixed 1/240 s step, semi-implicit Euler; calm and still → asleep exactly at rest (zero displacement = the vanilla
 * picture). Allocation-free after construction.
 */
public final class Canopy {
    /** Physical description of one kind of canopy. Immutable. */
    public static final class Profile {
        public final String name;
        /** Fabric areal density, kg/m² (valance). */
        public final float arealDensity;
        /** Panel: how quickly it follows the pressure (Hz) and with what damping ratio; amplitude cap (m). */
        public final float responseFrequency, responseDamping, maxAmplitude;
        /** The panel bellies {@code refAmplitude} (m) under {@code refWind} (m/s) blowing straight at it. */
        public final float refWind, refAmplitude;
        /** Pressure coefficients: normal, lift (flow over the top), eddies. */
        public final float cNormal, cLift, cGust;
        /** Flutter: onset wind speed (m/s), ripple height as a share of the reference bulge, air travel per ripple (m). */
        public final float flutterSpeed, flutterShare, flutterTravel;
        /** Valance: drag coefficient, damping ratio, bending stiffness (1/s²), angle cap (rad), coupling (1/s²). */
        public final float flapDrag, flapDamping, flapStiffness, maxFlap, flapCoupling;
        /** Valance shedding: air travel per flap (m), forcing share of the dynamic pressure, wavelength along the hem (m). */
        public final float sheddingTravel, sheddingForce, sheddingWavelength;
        /** Gusts (share of the wind), eddies (share of the wind, size in m). */
        public final float gustAmount, turbulence, eddySize;
        public final float sleepWindSpeed;

        public Profile(String name, float arealDensity, float responseFrequency, float responseDamping, float maxAmplitude,
                       float refWind, float refAmplitude, float cNormal, float cLift, float cGust,
                       float flutterSpeed, float flutterShare, float flutterTravel,
                       float flapDrag, float flapDamping, float flapStiffness, float maxFlap, float flapCoupling,
                       float sheddingTravel, float sheddingForce, float sheddingWavelength,
                       float gustAmount, float turbulence, float eddySize, float sleepWindSpeed) {
            if (!(arealDensity > 0.01f && arealDensity < 10f)) throw new IllegalArgumentException("areal density 0.01..10 kg/m²");
            if (!(responseFrequency > 0.2f && responseFrequency < 20f)) throw new IllegalArgumentException("response frequency 0.2..20 Hz");
            if (!(responseDamping > 0f && responseDamping <= 2f)) throw new IllegalArgumentException("response damping 0..2");
            if (!(maxAmplitude > 0f && maxAmplitude <= 0.5f)) throw new IllegalArgumentException("max amplitude 0..0.5 m");
            if (!(refWind > 1f && refAmplitude > 0f && refAmplitude < maxAmplitude)) throw new IllegalArgumentException("refWind > 1, 0 < refAmplitude < maxAmplitude");
            if (!(maxFlap > 0f && maxFlap < 1.6f)) throw new IllegalArgumentException("max flap 0..1.6 rad");
            if (!(flutterSpeed > 0f && flutterShare >= 0f && flutterTravel > 0.5f)) throw new IllegalArgumentException("flutter parameters");
            if (!(sheddingTravel > 0.5f && sheddingForce >= 0f && sheddingWavelength > 0.05f)) throw new IllegalArgumentException("shedding parameters");
            if (!(flapCoupling >= 0f)) throw new IllegalArgumentException("flap coupling >= 0");
            if (!(eddySize > 0.05f)) throw new IllegalArgumentException("eddy size > 0.05 m");
            this.name = name; this.arealDensity = arealDensity; this.responseFrequency = responseFrequency;
            this.responseDamping = responseDamping; this.maxAmplitude = maxAmplitude; this.refWind = refWind;
            this.refAmplitude = refAmplitude; this.cNormal = cNormal; this.cLift = cLift; this.cGust = cGust;
            this.flutterSpeed = flutterSpeed; this.flutterShare = flutterShare; this.flutterTravel = flutterTravel;
            this.flapDrag = flapDrag; this.flapDamping = flapDamping; this.flapStiffness = flapStiffness; this.maxFlap = maxFlap;
            this.flapCoupling = flapCoupling; this.sheddingTravel = sheddingTravel; this.sheddingForce = sheddingForce;
            this.sheddingWavelength = sheddingWavelength;
            this.gustAmount = gustAmount; this.turbulence = turbulence; this.eddySize = eddySize;
            this.sleepWindSpeed = sleepWindSpeed;
        }
    }

    /** Awning canvas, a little slack on its frame: bellies 7 cm in a 10 m/s wind straight at it; ripples from 4 m/s. */
    public static final Profile AWNING = new Profile("awning", 0.3f, 5f, 0.6f, 0.16f, 10f, 0.07f,
            1.0f, 0.3f, 0.9f,
            4f, 0.35f, 3.6f,
            0.9f, 0.2f, 15f, 1.1f, 160f,
            3f, 0.5f, 0.7f,
            0.45f, 0.3f, 2.5f, 0.3f);

    /**
     * Tent canvas: pegged and guyed tight, so about two thirds as deep a bulge in the same wind, and it answers slower (a bigger sheet moving with
     * the air inside the tent). Ripples only in a fresh wind.
     */
    public static final Profile TENT = new Profile("tent", 0.3f, 3.5f, 0.7f, 0.18f, 7f, 0.04f,
            1.0f, 0.3f, 0.9f,
            5f, 0.3f, 4.5f,
            0.9f, 0.25f, 15f, 0.9f, 160f,
            3.6f, 0.35f, 0.7f,
            0.45f, 0.3f, 3f, 0.3f);

    public static Profile byName(String name) {
        if (name == null) return null;
        if ("tent".equalsIgnoreCase(name)) return TENT;
        return "awning".equalsIgnoreCase(name) || "canopy".equalsIgnoreCase(name) ? AWNING : null;
    }

    public static final float TIMESTEP = 1f / 240f;
    private static final int MAX_SUBSTEPS = 24;
    private static final float MAX_FRAME_DT = 0.1f;
    private static final float GRAVITY = 9.81f;
    private static final float SLEEP_AFTER = 1.0f;
    private static final float HALF_PI = (float) (Math.PI / 2);
    /** Panel modes: m across the width, n down the slope. */
    public static final int MODES_M = 3, MODES_N = 2, MODES = MODES_M * MODES_N;

    private final Profile p;
    /** Panel outward unit normal (world). */
    private final float nx, ny, nz;
    private final float omega;
    private final float[] stiffness = new float[MODES], gamma = new float[MODES];
    private final float[] a = new float[MODES], va = new float[MODES];

    private final int flaps;
    private final float flapLength;
    private final float omegaF2, omegaF;
    private final float[] fx, fy, ox, oy, along;
    private final float[] th, vth, acc;

    private float centerX, centerY;
    private float windX, windY, windZ;
    private GustField field;
    private float accumulator;
    private boolean sleeping = true;
    private float quietTime;

    /**
     * @param widthM      panel width along the hem (m)
     * @param depthM      panel depth from the back edge to the hem (m)
     * @param nx, ny, nz  outward panel normal (world)
     * @param flapCount   valance nodes (0 = no valance)
     * @param flapLength  valance height (m)
     */
    public Canopy(Profile p, float widthM, float depthM, float nx, float ny, float nz, int flapCount, float flapLength) {
        this.p = p;
        if (!(widthM > 0.1f && widthM < 10f && depthM > 0.1f && depthM < 10f)) throw new IllegalArgumentException("panel size 0.1..10 m");
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(l > 1e-3f)) throw new IllegalArgumentException("panel normal must not be zero");
        this.nx = nx / l; this.ny = ny / l; this.nz = nz / l;
        omega = (float) (2 * Math.PI * p.responseFrequency);
        float iw = 1f / (widthM * widthM), id = 1f / (depthM * depthM);
        for (int n = 1; n <= MODES_N; n++) {
            for (int m = 1; m <= MODES_M; m++) {
                int k = index(m, n);
                stiffness[k] = (m * m * iw + n * n * id) / (iw + id);
                gamma[k] = (m % 2 == 1 && n % 2 == 1) ? 16f / (float) (Math.PI * Math.PI * m * n) : 0f;
            }
        }

        if (flapCount < 0 || flapCount > 64) throw new IllegalArgumentException("flap count 0..64");
        flaps = flapCount;
        this.flapLength = flapCount > 0 ? flapLength : 0f;
        if (flapCount > 0 && !(flapLength > 0.02f && flapLength < 2f)) throw new IllegalArgumentException("valance height 0.02..2 m");
        omegaF2 = flapCount > 0 ? 3f * GRAVITY / (2f * flapLength) + p.flapStiffness : 0f;
        omegaF = (float) Math.sqrt(omegaF2);
        fx = new float[flaps]; fy = new float[flaps]; ox = new float[flaps]; oy = new float[flaps]; along = new float[flaps];
        th = new float[flaps]; vth = new float[flaps]; acc = new float[flaps];
        Arrays.fill(oy, 1f);
    }

    /** Mode index of (m, n), 1-based. */
    public static int index(int m, int n) {
        return (n - 1) * MODES_M + (m - 1);
    }

    // ------------------------------------------------------------------ inputs

    /** World position of the panel centre (samples the shared gust field). */
    public void setCenter(float x, float y) {
        centerX = x; centerY = y;
    }

    /** World position of flap {@code k} and the hem's outward horizontal normal there (normalised here). */
    public void setFlap(int k, float worldX, float worldY, float outX, float outY) {
        float l = (float) Math.sqrt(outX * outX + outY * outY);
        if (l < 1e-6f) { outX = 0f; outY = 1f; l = 1f; }
        fx[k] = worldX; fy[k] = worldY; ox[k] = outX / l; oy[k] = outY / l;
        // distance along the hem from flap 0 (for the shedding wave)
        along[k] = k == 0 ? 0f : along[k - 1] + (float) Math.hypot(fx[k] - fx[k - 1], fy[k] - fy[k - 1]);
    }

    public void setWind(float x, float y, float z) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) { x = 0f; y = 0f; z = 0f; }
        windX = x; windY = y; windZ = z;
    }

    // ------------------------------------------------------------------ stepping

    /**
     * @param field the shared gust field, already advanced to this frame
     * @return fixed steps taken (0 asleep)
     */
    public int step(float frameDt, GustField field) {
        if (!(frameDt > 0f)) return 0;
        if (frameDt > MAX_FRAME_DT) frameDt = MAX_FRAME_DT;
        float speed = windSpeed();
        if (sleeping) {
            if (speed < p.sleepWindSpeed) return 0;
            sleeping = false;
            quietTime = 0f;
            accumulator = 0f;
        }
        this.field = field;
        accumulator += frameDt;
        int steps = 0;
        while (accumulator >= TIMESTEP && steps < MAX_SUBSTEPS) {
            simulate(TIMESTEP);
            accumulator -= TIMESTEP;
            steps++;
        }
        if (accumulator >= TIMESTEP) accumulator = 0f;
        updateSleep(speed < p.sleepWindSpeed, steps * TIMESTEP);
        return steps;
    }

    private float windSpeed() {
        return (float) Math.sqrt(windX * windX + windY * windY + windZ * windZ);
    }

    /** The stretched fabric's load curve: proportional to a small load, ∝ cube root of a large one; S(±1) = ±1. */
    static float loadCurve(float x) {
        return 2f * x / (1f + (float) Math.cbrt(x * x));
    }

    private void simulate(float h) {
        float rho = WindForce.AIR_DENSITY;
        float g = field.gust(centerX, centerY, p.gustAmount);
        float wx = windX * g, wy = windY * g, wz = windZ * g;
        float w2 = wx * wx + wy * wy + wz * wz;
        float u = (float) Math.sqrt(w2);
        float q = 0.5f * rho * w2;
        float wn = wx * nx + wy * ny + wz * nz;
        float wpar2 = Math.max(0f, w2 - wn * wn);
        float mean = 0.5f * rho * (p.cNormal * wn * Math.abs(wn) + p.cLift * wpar2);
        float fRef = 0.5f * rho * p.cNormal * p.refWind * p.refWind * gamma[0];
        // ripples: none below the flutter speed, full at three times it, in bursts of a few seconds
        float ramp = Math.max(0f, Math.min(1f, (u - p.flutterSpeed) / (2f * p.flutterSpeed)));
        float burst = 0.65f + 0.35f * field.turbulence(centerX, centerY, 2f * p.eddySize, 20);
        float ripple = p.refAmplitude * p.flutterShare * ramp * burst;
        float phase = field.phase(p.flutterTravel);
        // screen-right is world (+x, −y): the way the ripple runs across the panel
        float run = windX - windY >= 0f ? 1f : -1f;

        for (int k = 0; k < MODES; k++) {
            float eta = field.turbulence(centerX, centerY, p.eddySize, 4 + k);
            float load = gamma[k] * mean + p.cGust * q * eta;
            // successive modes a quarter cycle apart: together a wave travelling across the panel
            int m = k % MODES_M, n = k / MODES_M;
            float wave = ripple * (n == 0 ? 0.7f : 0.35f) * (float) Math.sin(phase - run * m * HALF_PI - n * 1.1f);
            float target = p.refAmplitude * loadCurve(load / fRef) / stiffness[k] + wave;
            target = Math.max(-p.maxAmplitude, Math.min(p.maxAmplitude, target));
            va[k] += (omega * omega * (target - a[k]) - 2f * p.responseDamping * omega * va[k]) * h;
            a[k] += va[k] * h;
            if (!Float.isFinite(a[k]) || !Float.isFinite(va[k])) { a[k] = 0f; va[k] = 0f; }
        }

        if (flaps == 0) return;
        float L = flapLength;
        float kd = 3f * rho * p.flapDrag / (4f * p.arealDensity * L);
        float baseDamp = 2f * p.flapDamping * omegaF;
        float turbAmp = p.turbulence * windSpeed();
        // shedding off the hem: a wave running along it
        float shedPhase = field.phase(p.sheddingTravel);
        float shed = kd * p.sheddingForce * 2f * q / rho; // kd·v² with v² = 2q/ρ
        for (int k = 0; k < flaps; k++) {
            float gk = field.gust(fx[k], fy[k], p.gustAmount);
            float tj = turbAmp * field.turbulence(fx[k], fy[k], p.eddySize, 3);
            float wo = (windX * ox[k] + windY * oy[k]) * gk + tj;
            float c = (float) Math.cos(th[k]);
            float v = wo * c - (2f / 3f) * L * vth[k];
            float coupled = 0f;
            if (flaps > 1) {
                float left = k > 0 ? th[k - 1] : 0f, right = k < flaps - 1 ? th[k + 1] : 0f; // ends: sewn to the frame
                coupled = p.flapCoupling * (left - 2f * th[k] + right);
            }
            float phaseK = shedPhase - 2f * (float) Math.PI * along[k] / p.sheddingWavelength;
            acc[k] = -omegaF2 * (float) Math.sin(th[k]) + coupled - baseDamp * vth[k]
                    + kd * c * v * Math.abs(v) + shed * gk * (float) Math.sin(phaseK);
        }
        for (int k = 0; k < flaps; k++) {
            vth[k] += acc[k] * h;
            th[k] += vth[k] * h;
            if (th[k] > p.maxFlap) { th[k] = p.maxFlap; if (vth[k] > 0f) vth[k] = 0f; }
            else if (th[k] < -p.maxFlap) { th[k] = -p.maxFlap; if (vth[k] < 0f) vth[k] = 0f; }
            if (!Float.isFinite(th[k]) || !Float.isFinite(vth[k])) { th[k] = 0f; vth[k] = 0f; }
        }
    }

    private void updateSleep(boolean calm, float elapsed) {
        if (!calm) { quietTime = 0f; return; }
        float e = 0f;
        for (int k = 0; k < MODES; k++) e = Math.max(e, Math.abs(a[k]) + 0.05f * Math.abs(va[k]));
        for (int k = 0; k < flaps; k++) e = Math.max(e, 0.02f * (Math.abs(th[k]) + 0.1f * Math.abs(vth[k])));
        if (e > 0.002f) { quietTime = 0f; return; }
        quietTime += elapsed;
        if (quietTime >= SLEEP_AFTER) {
            Arrays.fill(a, 0f);
            Arrays.fill(va, 0f);
            Arrays.fill(th, 0f);
            Arrays.fill(vth, 0f);
            sleeping = true;
        }
    }

    // ------------------------------------------------------------------ outputs

    public Profile profile() { return p; }
    /** Amplitude (m, along the outward normal at the antinode) of mode {@link #index}(m, n). */
    public float mode(int k) { return a[k]; }
    public int flapCount() { return flaps; }
    /** Flap angle (rad, + = hem swinging outward). */
    public float flap(int k) { return th[k]; }
    public float flapLength() { return flapLength; }
    public float normalX() { return nx; }
    public float normalY() { return ny; }
    public float normalZ() { return nz; }
    public float outX(int k) { return ox[k]; }
    public float outY(int k) { return oy[k]; }
    public boolean isSleeping() { return sleeping; }
    /** Natural frequency (rad/s) of the valance. */
    public float omegaFlap() { return omegaF; }
}
