package pzmod.floppyfabrics;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import zombie.ZomboidFileSystem;
import zombie.iso.IsoWorld;

/**
 * Applies the mod options from {@code <Zomboid>/Lua/ModOptions.ini} on the Java side (FF-16).
 *
 * <p>ZombieBuddy exposes a jar's Lua globals only for mods active in the main-menu mod list at game start. A player who
 * enables Floppy Fabrics only in a save gets the jar (patches, simulation) but no {@code FloppyFabrics_*} globals, so
 * {@code FloppyFabricsOptions.lua} cannot apply anything and every option silently stays at its default. Here the
 * saved values are read when a world starts and again whenever the file changes (the options screen writes it on
 * Accept), and applied through the same {@link LuaApi} setters the Lua side calls. With the globals present both sides
 * apply the same values, which is harmless.
 *
 * <p>Line format, as {@code PZAPI.ModOptions} saves it: {@code type|modId|optionId|value}. Combo values are the 1-based
 * item index the Lua side sees. The presets below must stay in step with {@code FloppyFabricsOptions.lua}.
 */
final class SavedOptions {
    static final String MOD_ID = "FloppyFabrics";
    private static final int CHECK_FRAMES = 120;

    // { min, max } wind power. Index = combo item - 1; item 5 (Custom) uses the sliders.
    static final double[][] WIND = {{0.0, 1.0}, {0.0, 0.25}, {0.1, 1.0}, {0.25, 1.0}};
    // { detail, cap, lod, sim }. Index = combo item - 1; item 5 (Custom) uses the sliders.
    static final double[][] QUALITY = {{0.5, 16, 6, 25}, {0.75, 32, 9, 35}, {1, 64, 12, 45}, {2, 128, 20, 60}};

    /** The values to apply; field defaults are the option defaults. */
    static final class Settings {
        boolean enabled = true;
        double windMin = 0, windMax = 1;
        double detail = 1, cap = 64, lod = 12, sim = 45;
        boolean interactions = true, curtainLight = true;
        /** The categories that are switched off (D123). */
        final Set<Category> off = EnumSet.noneOf(Category.class);
        double volume = 0.4;
    }

    private static Object lastWorld;
    private static long lastModified = Long.MIN_VALUE;
    private static int sinceCheck;

    private SavedOptions() {}

    /** Main thread, once per UI frame: reads the file at a new world and when it changes. */
    static void tick() {
        Object world = IsoWorld.instance != null ? IsoWorld.instance.currentCell : null;
        if (world == null) {
            lastWorld = null;
            return;
        }
        boolean fresh = world != lastWorld;
        if (!fresh && ++sinceCheck < CHECK_FRAMES) return;
        sinceCheck = 0;
        lastWorld = world;
        File f = file();
        long mod = f != null && f.isFile() ? f.lastModified() : Long.MIN_VALUE;
        if (!fresh && mod == lastModified) return;
        lastModified = mod;
        if (mod == Long.MIN_VALUE) return; // never saved: the defaults already apply
        try {
            Map<String, String> values = parse(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
            if (values.isEmpty()) return;
            apply(resolve(values));
            FloppyFabrics.debug("mod options applied from " + f.getName() + " (" + values.size() + " values)");
        } catch (Exception e) {
            FloppyFabrics.warn("could not read mod options: " + e);
        }
    }

    private static File file() {
        ZomboidFileSystem fs = ZomboidFileSystem.instance;
        return fs == null ? null : new File(fs.getCacheDirSub("Lua"), "ModOptions.ini");
    }

    private static final String ENTRY = "(?:tickbox|slider|combobox|keybind)\\|" + MOD_ID
            + "\\|([A-Za-z0-9_]+)\\|(true|false|-?[0-9]+(?:\\.[0-9]+)?(?:[eE]-?[0-9]+)?)";
    private static final Pattern LINE = Pattern.compile("\\s*" + ENTRY + "\\s*");
    private static final Pattern GLUED = Pattern.compile(ENTRY);

    /**
     * Pure: this mod's option id → saved value. An entry on a line of its own is what the options screen saved last and
     * always wins. Vanilla's {@code PZAPI.ModOptions:save} writes the lines of mods that are not active back without
     * line breaks, so every save made while this mod is off leaves a glued copy of the old values at the end of the file,
     * for good; vanilla ignores those, and so must we as soon as a proper line exists (D121: a stale volume of 0.8 used to
     * override the slider). With only glued copies the first is the newest: older tails are appended after it.
     */
    static Map<String, String> parse(List<String> lines) {
        Map<String, String> own = new HashMap<>(), glued = new HashMap<>();
        for (String line : lines) {
            Matcher m = LINE.matcher(line);
            if (m.matches()) {
                own.put(m.group(1), m.group(2));
                continue;
            }
            m = GLUED.matcher(line);
            while (m.find()) glued.putIfAbsent(m.group(1), m.group(2));
        }
        glued.putAll(own);
        return glued;
    }

    /** Pure: saved values (by option id) → settings, with the presets resolved as the Lua side does. */
    static Settings resolve(Map<String, String> v) {
        Settings s = new Settings();
        s.enabled = bool(v, "enable", s.enabled);
        int wind = integer(v, "windPreset", 1);
        if (wind >= 1 && wind <= WIND.length) {
            s.windMin = WIND[wind - 1][0];
            s.windMax = WIND[wind - 1][1];
        } else {
            s.windMin = number(v, "windMin", 0);
            s.windMax = number(v, "windMax", 1);
        }
        int quality = integer(v, "qualityPreset", 3);
        if (quality >= 1 && quality <= QUALITY.length) {
            double[] q = QUALITY[quality - 1];
            s.detail = q[0]; s.cap = q[1]; s.lod = q[2]; s.sim = q[3];
        } else {
            s.sim = number(v, "simDistance", 45);
            s.detail = number(v, "detail", 1);
            s.cap = number(v, "maxActive", 64);
            s.lod = s.sim * 12 / 45; // as FloppyFabricsOptions.applyQuality
        }
        s.interactions = bool(v, "interactions", true);
        s.curtainLight = bool(v, "curtainLight", true);
        for (Category c : Category.values()) {
            String[] ids = optionIds(c);
            // a switch split off a shared one takes the shared one's saved value until the player saves it itself
            if (!bool(v, ids[0], ids.length < 2 || bool(v, ids[1], true))) s.off.add(c);
        }
        s.volume = number(v, "soundVolume", s.volume);
        return s;
    }

    /**
     * The option id of a category's switch, then the older option it was split from, if any. {@code decorations} and
     * {@code canopies} were one switch for two kinds each in 0.8 and 0.9; their ids stay with the kind named first in
     * their label. Must match FloppyFabricsOptions.lua.
     */
    static String[] optionIds(Category c) {
        return switch (c) {
            case FLAGS -> new String[]{"flags"};
            case CURTAINS -> new String[]{"curtains"};
            case HANGINGS -> new String[]{"hangings"};
            case NETS -> new String[]{"nets"};
            case BUNTING -> new String[]{"decorations"};
            case LIGHTS -> new String[]{"stringLights", "decorations"};
            case AWNINGS -> new String[]{"canopies"};
            case TENTS -> new String[]{"tents", "canopies"};
        };
    }

    private static void apply(Settings s) {
        LuaApi.setEnabled(s.enabled);
        LuaApi.windBand(s.windMin, s.windMax);
        LuaApi.setDetail(s.detail);
        LuaApi.setCap(s.cap);
        LuaApi.lodDistance(s.lod);
        LuaApi.simDistance(s.sim);
        LuaApi.interactions(s.interactions);
        LuaApi.curtainLight(s.curtainLight);
        for (Category c : Category.values()) LuaApi.setCategory(c, !s.off.contains(c));
        LuaApi.soundVolume(s.volume);
    }

    private static boolean bool(Map<String, String> v, String k, boolean def) {
        String s = v.get(k);
        return s == null ? def : Boolean.parseBoolean(s);
    }

    private static double number(Map<String, String> v, String k, double def) {
        try {
            String s = v.get(k);
            return s == null ? def : Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int integer(Map<String, String> v, String k, int def) {
        return (int) Math.round(number(v, k, def));
    }
}
