package pzmod.floppyfabrics;

import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import pzmod.floppyfabrics.cloth.Cloth;
import pzmod.floppyfabrics.cloth.GustField;

/**
 * Dev-only per-frame motion analysis: runs the shipped definitions through the mod's own simulation and projection at
 * 60 frames/s over a range of climate winds and reports how each fabric moves on screen (2x frame px):
 * mean offset (lean), rms fluctuation, 95 % range, frequency (mean-crossings / 2), 95th percentile step between
 * two frames, share of frames in which the motion reverses direction (jitter: 60 Hz noise gives about 0.67), and the
 * correlation of neighbouring sample points. {@code gradlew :pz-adapter:motionReport} (args: output directory, optional regex of fabric names, so several processes can share the work).
 * Not a test and never shipped.
 */
final class MotionReport {
    static final float DT = 1f / 60f;
    static final float[] WINDS = {1f, 3f, 5f, 8f, 12f, 17f, 25f, 33f};
    static final int WARM = 300, FRAMES = 1800;

    /** One fabric to analyse: frames of sampled screen offsets, {x, y} per sample point. */
    interface Subject {
        /** {@code gusts}: advanced with the climate wind; (wx, wy): the wind at the fabric (after exposure). */
        void frame(float dt, GustField gusts, float wx, float wy);
        /** Screen offsets of the sample points, 2x px. */
        void sample(float[] out);
        int points();
        default String extra() { return ""; }
    }

    record Stats(float mean, float rms, float range, float hz, float step95, float reversals, float corr) {}

    static Map<String, FlagDef> defs() throws Exception {
        Map<String, FlagDef> m = new LinkedHashMap<>();
        for (String f : new String[]{"flags.json", "decorations.json"}) {
            Path p = Path.of(System.getProperty("floppyfabrics.modDir", "../mod"), "42", "media", "floppyfabrics", f);
            for (FlagDef d : FlagJson.parse(Files.readString(p, StandardCharsets.UTF_8), f).flags()) m.put(d.sprite, d);
        }
        return m;
    }

    static final class CanopySubject implements Subject {
        final CanopyInstance ci;
        final Decorations.CanopyField f = new Decorations.CanopyField();
        final List<float[]> pts = new ArrayList<>();
        final float[] o = new float[6];

        CanopySubject(FlagDef d, int sx, int sy, boolean hem) {
            ci = new CanopyInstance(d, sx, sy, 0);
            f.inst = ci;
            float[] c = d.canopyColumns;
            float x0 = c[0], x1 = c[c.length - 4];
            for (int i = 1; i <= 7; i++) {
                float x = x0 + (x1 - x0) * i / 8f;
                float top = CanopyInstance.columnAt(c, x, 1), piv = CanopyInstance.columnAt(c, x, 2), bot = CanopyInstance.columnAt(c, x, 3);
                pts.add(new float[]{x, hem ? bot - 0.5f : (top + piv) / 2f});
            }
        }

        public void frame(float dt, GustField gusts, float wx, float wy) {
            FlagDef d = ci.def;
            ci.canopy.setWind(wx, wy, 0f);
            ci.canopy.step(dt * d.timeScale, gusts);
            ci.project();
        }

        public int points() { return pts.size(); }

        public void sample(float[] out) {
            for (int i = 0; i < pts.size(); i++) {
                f.sample(pts.get(i)[0], pts.get(i)[1], o);
                out[2 * i] = o[0]; out[2 * i + 1] = o[1];
            }
        }
    }

    static final class LineSubject implements Subject {
        final LineInstance li;
        int frame;

        LineSubject(FlagDef d) {
            li = new LineInstance(d, d.lineAx, d.lineAy, d.lineAz, d.lineBx, d.lineBy, d.lineBz);
        }

        public void frame(float dt, GustField gusts, float wx, float wy) {
            li.line.setWind(wx, wy, 0f);
            li.line.step(dt * li.def.timeScale, gusts);
            li.project(++frame);
        }

        public int points() { return li.line.pendantCount(); }

        public void sample(float[] out) {
            for (int i = 0; i < points(); i++) {
                int q = li.line.pendantOf(i + 1);
                out[2 * i] = li.dispX(q); out[2 * i + 1] = li.dispY(q);
            }
        }
    }

    /** Free edge of a cloth: hem of a hanging one, fly end of a pole flag. */
    static final class ClothSubject implements Subject {
        final FlagDef d;
        final FlagInstance fi;
        final Cloth cloth;
        final int[] pts;
        float maxStretch;
        int frame;

        ClothSubject(FlagDef d, int lod) {
            this.d = d;
            fi = new FlagInstance(d, 12345L, lod);
            cloth = fi.cloth;
            int c = cloth.cols(), r = cloth.rows();
            pts = new int[7];
            for (int i = 0; i < 7; i++) {
                if (d.kind == FlagDef.Kind.POLE) pts[i] = Math.round((r - 1) * i / 6f) * c + c - 1;
                else {
                    boolean corners = d.profile.pinLayout == pzmod.floppyfabrics.cloth.PinLayout.TOP_AND_BOTTOM_CORNERS;
                    pts[i] = (corners ? r / 2 : r - 1) * c + Math.round((c - 1) * (i + 0.5f) / 7f);
                }
            }
        }

        public void frame(float dt, GustField gusts, float wx, float wy) {
            WindProvider.setForTests(wx, wy); // exposure is already in (wx, wy)
            fi.openAir = true;
            fi.update(++frame, dt, 1f);
            fi.project(frame, 2);
            float[] p = cloth.positions();
            int c = cloth.cols(), r = cloth.rows();
            float rest = cloth.width() / (c - 1);
            for (int j = 0; j < r; j++) for (int i = 0; i + 1 < c; i++) {
                int a = 3 * (j * c + i), b = a + 3;
                double l = Math.sqrt(sq(p[a] - p[b]) + sq(p[a + 1] - p[b + 1]) + sq(p[a + 2] - p[b + 2]));
                maxStretch = Math.max(maxStretch, (float) (l / rest - 1));
            }
        }

        public int points() { return pts.length; }

        public void sample(float[] out) {
            for (int i = 0; i < pts.length; i++) {
                out[2 * i] = fi.screen[2 * pts[i]]; out[2 * i + 1] = fi.screen[2 * pts[i] + 1];
            }
        }

        public String extra() { return String.format(Locale.ROOT, "stretch %.0f%% resets %d", 100 * maxStretch, cloth.resetCount()); }
    }

    private static double sq(double v) { return v * v; }

    /** Runs a subject; {@code rows} receives one line of offsets per recorded frame when not null. */
    static Stats run(Subject s, float climate, float speed, float dirX, float dirY, List<float[]> rows) {
        int n = s.points();
        float[][] f = new float[FRAMES][2 * n];
        GustField gusts = new GustField();
        for (int i = 0; i < WARM + FRAMES; i++) {
            gusts.advance(DT, dirX * climate, dirY * climate);
            s.frame(DT, gusts, dirX * speed, dirY * speed);
            if (i >= WARM) s.sample(f[i - WARM]);
        }
        if (rows != null) for (float[] r : f) rows.add(r);
        return stats(f, n);
    }

    static Stats stats(float[][] f, int n) {
        int m = f.length;
        double mean = 0, rms = 0, hz = 0, rev = 0, range = 0;
        List<Float> steps = new ArrayList<>();
        double[][] z = new double[n][];
        for (int p = 0; p < n; p++) {
            // motion along the point's principal screen axis
            double mx = 0, my = 0;
            for (float[] r : f) { mx += r[2 * p]; my += r[2 * p + 1]; }
            mx /= m; my /= m;
            double xx = 0, xy = 0, yy = 0;
            for (float[] r : f) { double x = r[2 * p] - mx, y = r[2 * p + 1] - my; xx += x * x; xy += x * y; yy += y * y; }
            double ang = 0.5 * Math.atan2(2 * xy, xx - yy), ca = Math.cos(ang), sa = Math.sin(ang);
            double[] v = new double[m];
            for (int i = 0; i < m; i++) v[i] = (f[i][2 * p] - mx) * ca + (f[i][2 * p + 1] - my) * sa;
            z[p] = v;
            mean += Math.hypot(mx, my) / n;
            double s2 = 0;
            int cross = 0, turns = 0;
            for (int i = 0; i < m; i++) {
                s2 += v[i] * v[i];
                if (i > 0) {
                    if (v[i - 1] * v[i] < 0) cross++;
                    steps.add((float) Math.hypot(f[i][2 * p] - f[i - 1][2 * p], f[i][2 * p + 1] - f[i - 1][2 * p + 1]));
                }
                if (i > 1 && (v[i] - v[i - 1]) * (v[i - 1] - v[i - 2]) < 0) turns++;
            }
            rms += Math.sqrt(s2 / m) / n;
            hz += cross / 2.0 / (m * DT) / n;
            rev += (double) turns / (m - 2) / n;
            double[] q = v.clone();
            java.util.Arrays.sort(q);
            range += (q[(int) (0.975 * (m - 1))] - q[(int) (0.025 * (m - 1))]) / n;
        }
        double corr = 0;
        for (int p = 0; p + 1 < n; p++) {
            double a = 0, b = 0, ab = 0;
            for (int i = 0; i < m; i++) { a += z[p][i] * z[p][i]; b += z[p + 1][i] * z[p + 1][i]; ab += z[p][i] * z[p + 1][i]; }
            corr += a > 0 && b > 0 ? Math.abs(ab) / Math.sqrt(a * b) / (n - 1) : 0;
        }
        steps.sort(null);
        return new Stats((float) mean, (float) rms, (float) range, (float) hz, steps.get((int) (0.95 * (steps.size() - 1))), (float) rev, (float) corr);
    }

    interface Factory { Subject make(); }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args.length > 0 ? args[0] : "build/motion");
        Files.createDirectories(out);
        Map<String, FlagDef> d = defs();
        Map<String, Factory> subjects = new LinkedHashMap<>();
        Map<String, FlagDef> of = new LinkedHashMap<>();
        String[][] canopies = {{"tent_nylon", "camping_04_5"}, {"tent_nylon_end", "camping_04_12"}, {"tent_tarp", "camping_01_0"},
                {"leanto_tarp", "camping_03_10"}, {"leanto_hide", "camping_03_42"}, {"military_roof", "location_military_tent_01_20"},
                {"military_gable", "location_military_tent_01_43"}, {"awning_panel", "walls_decoration_01_84"}};
        for (String[] c : canopies) { of.put(c[0], d.get(c[1])); subjects.put(c[0], () -> new CanopySubject(d.get(c[1]), 10, 20, false)); }
        for (String[] c : new String[][]{{"awning_valance", "walls_decoration_01_84"}, {"military_eave", "location_military_tent_01_33"}}) {
            of.put(c[0], d.get(c[1])); subjects.put(c[0], () -> new CanopySubject(d.get(c[1]), 10, 20, true));
        }
        for (String[] c : new String[][]{{"bunting", "walls_decoration_01_64"}, {"bulbs", "walls_decoration_01_76"}, {"fairy", "walls_decoration_01_88"}}) {
            of.put(c[0], d.get(c[1])); subjects.put(c[0], () -> new LineSubject(d.get(c[1])));
        }
        FlagDef tarp = TestCovers.fenceTarp();
        String[][] cloths = {{"pole_flag", "street_decoration_01_16"}, {"wall_flag", "walls_decoration_01_16"}, {"church_banner", "location_community_church_small_01_78"},
                {"knox_flag", null}, {"street_banner", null}, {"pole_banner", null}, {"privacy_curtain", "location_community_medical_01_41"}, {"altar_cloth", "location_community_church_small_01_40"}};
        for (String[] c : cloths) {
            FlagDef x = c[1] != null ? d.get(c[1]) : switch (c[0]) {
                case "knox_flag" -> first(d, "location_military_knox_01");
                case "street_banner" -> d.values().stream().filter(q -> q.sprite.startsWith("signs_one-off_09") && q.isGroupPiece()).findFirst().orElseThrow();
                default -> d.values().stream().filter(q -> q.sprite.startsWith("signs_one-off_09") && !q.isGroupPiece()).findFirst().orElseThrow();
            };
            for (int lod = 0; lod < (c[0].contains("flag") ? 2 : 1); lod++) {
                int l = lod;
                String name = c[0] + (l == 1 ? "_far" : "");
                of.put(name, x);
                subjects.put(name, () -> new ClothSubject(x, l));
            }
        }
        of.put("fence_tarp", tarp);
        subjects.put("fence_tarp", () -> new ClothSubject(tarp, 0));

        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.resolve(args.length > 1 ? "motion_" + Math.abs(args[1].hashCode()) + ".csv" : "motion.csv")))) {
            w.println("fabric,dir,climate_ms,local_ms,mean_px,rms_px,range_px,hz,step95_px,reversals,corr,extra");
            for (Map.Entry<String, Factory> e : subjects.entrySet()) {
                if (args.length > 1 && !e.getKey().matches(args[1])) continue;
                FlagDef def = of.get(e.getKey());
                System.out.printf(Locale.ROOT, "%n%s (%s) exposure %.2f timeScale %.2f%n  wind  local |  mean   rms  range    Hz  step95  rev  corr%n",
                        e.getKey(), def.sprite, def.exposure, def.timeScale);
                for (int dir = 0; dir < 2; dir++) {
                    float dx = dir == 0 ? -0.6f : 0.8f, dy = dir == 0 ? -0.8f : 0.6f;
                    for (float v : WINDS) {
                        Subject s = e.getValue().make();
                        List<float[]> rows = dir == 0 ? new ArrayList<>() : null;
                        Stats t = run(s, v, v * def.exposure, dx, dy, rows);
                        w.printf(Locale.ROOT, "%s,%d,%.0f,%.2f,%.3f,%.3f,%.3f,%.2f,%.3f,%.3f,%.3f,%s%n", e.getKey(), dir, v, v * def.exposure,
                                t.mean, t.rms, t.range, t.hz, t.step95, t.reversals, t.corr, s.extra());
                        System.out.printf(Locale.ROOT, "%s %4.0f  %5.1f | %5.1f %5.1f  %5.1f %5.2f  %5.2f  %4.2f  %4.2f  %s%n", dir == 0 ? "A" : "B", v, v * def.exposure,
                                t.mean, t.rms, t.range, t.hz, t.step95, t.reversals, t.corr, s.extra());
                        if (rows != null) try (PrintWriter fw = new PrintWriter(Files.newBufferedWriter(out.resolve(String.format(Locale.ROOT, "%s_%02.0f.csv", e.getKey(), v))))) {
                            for (int i = 0; i < rows.size(); i++) {
                                StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "%.4f", i * DT));
                                for (float q : rows.get(i)) b.append(String.format(Locale.ROOT, ",%.3f", q));
                                fw.println(b);
                            }
                        }
                    }
                }
            }
        }
    }

    private static FlagDef first(Map<String, FlagDef> d, String prefix) {
        return d.values().stream().filter(q -> q.sprite.startsWith(prefix)).findFirst().orElseThrow();
    }

    /** A Fence Sheets style tarp (built at runtime in the game, so there is no data entry to load). */
    static final class TestCovers {
        static FlagDef fenceTarp() {
            FlagDef.Builder b = new FlagDef.Builder();
            b.sprite = "fence_tarp"; b.kind = FlagDef.Kind.WALL; b.curtain = true; b.cover = true; b.facing = FlagDef.Facing.S;
            b.profile = pzmod.floppyfabrics.cloth.ClothProfiles.TARP; b.exposure = 1f;
            b.clothX = 64; b.clothY = 60; b.clothW = 62; b.clothH = 130;
            return b.build();
        }
    }
}
