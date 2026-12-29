package pzmod.floppyfabrics;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** FF-16: reading ModOptions.ini on the Java side, and keeping its presets equal to FloppyFabricsOptions.lua. */
class SavedOptionsTest {

    private static String optionsLua() throws Exception {
        Path p = Path.of(System.getProperty("floppyfabrics.modDir", "../mod"), "42", "media", "lua", "client",
                "FloppyFabrics", "FloppyFabricsOptions.lua");
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    @Test
    void parsesOnlyThisModsLines() {
        Map<String, String> v = SavedOptions.parse(List.of(
                "VERSION = 1",
                "tickbox|OtherMod|enable|false",
                "tickbox|FloppyFabrics|enable|false",
                "slider|FloppyFabrics|soundVolume|0.25 ",
                "combobox|FloppyFabrics|windPreset|2",
                "garbage"));
        assertEquals(Map.of("enable", "false", "soundVolume", "0.25", "windPreset", "2"), v);
    }

    /** D121: the slider said 0, a stale glued copy said 0.8, and 0.8 won (from a real ModOptions.ini). */
    @Test
    void aStaleGluedCopyNeverOverridesWhatThePlayerSaved() {
        Map<String, String> v = SavedOptions.parse(List.of(
                "slider|FloppyFabrics|soundVolume|0",
                "tickbox|WindSway|enable|truetickbox|FloppyFabrics|canopies|falseslider|FloppyFabrics|soundVolume|0.8tickbox|WindSway|enable|false"));
        assertEquals("0", v.get("soundVolume"));
        assertEquals("false", v.get("canopies")); // no line of its own: the glued copy is all there is
        assertEquals(2, v.size());
    }

    @Test
    void ofSeveralGluedCopiesTheFirstIsTheNewest() {
        Map<String, String> v = SavedOptions.parse(List.of(
                "tickbox|X|a|trueslider|FloppyFabrics|soundVolume|0.15tickbox|X|b|trueslider|FloppyFabrics|soundVolume|0.8"));
        assertEquals(Map.of("soundVolume", "0.15"), v);
    }

    @Test
    void resolvesPresetsAndSwitches() {
        SavedOptions.Settings s = SavedOptions.resolve(Map.of(
                "enable", "false", "windPreset", "2", "qualityPreset", "1",
                "canopies", "false", "decorations", "true", "soundVolume", "0.1"));
        assertFalse(s.enabled);
        assertEquals(0.0, s.windMin);
        assertEquals(0.25, s.windMax);
        assertEquals(0.5, s.detail);
        assertEquals(16, s.cap);
        assertEquals(6, s.lod);
        assertEquals(25, s.sim);
        assertEquals(EnumSet.of(Category.AWNINGS, Category.TENTS), s.off, "0.9's shared switch, tents not saved yet");
        assertEquals(0.1, s.volume, 1e-9);
    }

    /** D123: every kind of fabric has its own switch; a split-off one follows the old shared value until it is saved. */
    @Test
    void everyCategoryHasItsOwnSwitch() {
        for (Category c : Category.values()) {
            java.util.HashMap<String, String> v = new java.util.HashMap<>();
            for (Category o : Category.values()) v.put(SavedOptions.optionIds(o)[0], String.valueOf(o != c));
            assertEquals(EnumSet.of(c), SavedOptions.resolve(v).off);
        }
        assertEquals(EnumSet.of(Category.BUNTING, Category.LIGHTS), SavedOptions.resolve(Map.of("decorations", "false")).off);
        assertEquals(EnumSet.of(Category.BUNTING),
                SavedOptions.resolve(Map.of("decorations", "false", "stringLights", "true")).off);
    }

    @Test
    void switchesMatchTheLuaOptions() throws Exception {
        Map<String, String> lua = new java.util.HashMap<>();
        Matcher m = Pattern.compile("\\{ \"(\\w+)\", \"(\\w+)\", \"UI_").matcher(optionsLua());
        while (m.find()) lua.put(m.group(1), m.group(2));
        Map<String, String> java = new java.util.HashMap<>();
        for (Category c : Category.values()) {
            String[] ids = SavedOptions.optionIds(c);
            java.put(c.id, ids[0]);
            if (ids.length > 1) assertTrue(optionsLua().contains(ids[0] + " = \"" + ids[1] + "\""), c + " inherits in Lua too");
        }
        assertEquals(java, lua);
    }

    @Test
    void customPresetsUseTheSliders() {
        SavedOptions.Settings s = SavedOptions.resolve(Map.of(
                "windPreset", "5", "windMin", "0.3", "windMax", "0.6",
                "qualityPreset", "5", "detail", "1.5", "maxActive", "96", "simDistance", "90"));
        assertEquals(0.3, s.windMin, 1e-9);
        assertEquals(0.6, s.windMax, 1e-9);
        assertEquals(1.5, s.detail, 1e-9);
        assertEquals(96, s.cap, 1e-9);
        assertEquals(90, s.sim, 1e-9);
        assertEquals(24, s.lod, 1e-9); // 90 × 12 / 45
    }

    @Test
    void missingValuesKeepTheOptionDefaults() throws Exception {
        SavedOptions.Settings s = SavedOptions.resolve(Map.of());
        assertTrue(s.enabled && s.interactions && s.curtainLight && s.off.isEmpty());
        assertEquals(0.0, s.windMin);
        assertEquals(1.0, s.windMax);
        assertEquals(45, s.sim);
        // the Java default volume is the slider's default in the Lua options
        Matcher m = Pattern.compile("addSlider\\(\"soundVolume\",[^,]+,\\s*[\\d.]+,\\s*[\\d.]+,\\s*[\\d.]+,\\s*([\\d.]+)")
                .matcher(optionsLua());
        assertTrue(m.find());
        assertEquals(Double.parseDouble(m.group(1)), s.volume, 1e-9);
        assertEquals(s.volume, FabricSound.volume, 1e-6);
    }

    @Test
    void presetsMatchTheLuaOptions() throws Exception {
        String lua = optionsLua();
        List<double[]> wind = new ArrayList<>();
        Matcher w = Pattern.compile("\\{\\s*([\\d.]+),\\s*([\\d.]+)\\s*\\},\\s*--").matcher(
                lua.substring(lua.indexOf("local windPresets"), lua.indexOf("local qualityPresets")));
        while (w.find()) wind.add(new double[]{Double.parseDouble(w.group(1)), Double.parseDouble(w.group(2))});
        assertEquals(SavedOptions.WIND.length, wind.size());
        for (int i = 0; i < wind.size(); i++) assertArrayEquals(SavedOptions.WIND[i], wind.get(i), 1e-9, "wind " + i);

        List<double[]> quality = new ArrayList<>();
        Matcher q = Pattern.compile("detail = ([\\d.]+),\\s*cap = (\\d+),\\s*lod = (\\d+),\\s*sim = (\\d+)").matcher(lua);
        while (q.find()) quality.add(new double[]{Double.parseDouble(q.group(1)), Double.parseDouble(q.group(2)),
                Double.parseDouble(q.group(3)), Double.parseDouble(q.group(4))});
        assertEquals(SavedOptions.QUALITY.length, quality.size());
        for (int i = 0; i < quality.size(); i++) assertArrayEquals(SavedOptions.QUALITY[i], quality.get(i), 1e-9, "quality " + i);
    }
}
