package pzmod.floppyfabrics;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** D123: which switch each shipped cloth belongs to, and that a switch takes only its own sprites out. */
class CategoryTest {
    private static final Path MOD = Path.of(System.getProperty("floppyfabrics.modDir", "../mod"), "42", "media");

    @BeforeEach
    void load() throws Exception {
        FlagRegistry.resetForTests();
        for (String f : List.of("flags.json", "decorations.json")) {
            FlagRegistry.loadJson(Files.readString(MOD.resolve("floppyfabrics").resolve(f), StandardCharsets.UTF_8), f);
        }
    }

    @AfterEach
    void allOnAgain() {
        for (Category c : Category.values()) FloppyFabrics.setOn(c, true);
        FlagRegistry.resetForTests();
    }

    private static Category of(String sprite) {
        return FlagRegistry.byName(sprite).category;
    }

    @Test
    void shippedClothsAreInTheirCategory() {
        assertEquals(Category.FLAGS, of("walls_decoration_01_16"), "wall flag");
        assertEquals(Category.FLAGS, of("street_decoration_01_16"), "flag pole");
        assertEquals(Category.FLAGS, of("signs_one-off_09_312"), "street banner");
        assertEquals(Category.HANGINGS, of("location_community_medical_01_41"), "hospital curtain");
        assertEquals(Category.HANGINGS, of("location_community_church_small_01_40"), "altar cloth");
        assertEquals(Category.NETS, of("recreational_sports_01_88"), "volleyball net");
        assertEquals(Category.NETS, of("location_military_generic_01_56"), "training net");
        assertEquals(Category.BUNTING, of("walls_decoration_01_64"));
        assertEquals(Category.LIGHTS, of("walls_decoration_01_76"), "bulbs");
        assertEquals(Category.LIGHTS, of("walls_decoration_01_88"), "fairy lights");
        assertEquals(Category.AWNINGS, of("walls_decoration_01_84"));
        assertEquals(Category.TENTS, of("camping_04_0"));
        assertEquals(Category.TENTS, of("location_military_tent_01_16"));
        Map<Category, Integer> n = new EnumMap<>(Category.class);
        for (String s : FlagRegistry.perFrameSpriteNames()) {
            FlagDef d = FlagRegistry.byName(s);
            if (d != null) n.merge(d.category, 1, Integer::sum);
        }
        assertEquals(Map.of(Category.FLAGS, 36, Category.HANGINGS, 24, Category.NETS, 14, Category.BUNTING, 16,
                Category.LIGHTS, 12, Category.AWNINGS, 84, Category.TENTS, 172), n);
    }

    @Test
    void aSwitchTakesOutOnlyItsOwnSprites() {
        int all = FlagRegistry.perFrameSpriteNames().size();
        FloppyFabrics.setOn(Category.LIGHTS, false);
        List<String> names = FlagRegistry.perFrameSpriteNames();
        assertFalse(names.contains("walls_decoration_01_76"));
        assertFalse(names.contains("walls_decoration_01_on_76"), "nor its lit overlay");
        assertTrue(names.contains("walls_decoration_01_64"), "bunting still moves");
        assertEquals("lights", FloppyFabrics.offList());
        FloppyFabrics.setOn(Category.LIGHTS, true);
        assertEquals(all, FlagRegistry.perFrameSpriteNames().size());
        assertEquals("none", FloppyFabrics.offList());
    }

    @Test
    void aSynthesizedRunPieceKeepsItsCategory() {
        FlagDef.Builder b = FlagDef.copyOf(FlagRegistry.byName("recreational_sports_01_88"));
        b.runId = null;
        b.runRole = null;
        assertEquals(Category.NETS, b.build().category);
    }

    @Test
    void anEntryMayNameItsCategory() {
        String entry = "{\"flags\": [{\"sprite\": \"a_1\", \"category\": \"%s\", \"facing\": \"S\", \"cloth\": {\"x\": 10, \"y\": 10, \"w\": 50, \"h\": 50}}]}";
        assertEquals(Category.AWNINGS, FlagJson.parse(entry.formatted("Awnings"), "t").flags().getFirst().category);
        assertEquals(1, FlagJson.parse(entry.formatted("carpets"), "t").errors().size());
    }

    /** A missing key shows its raw name in the options screen. */
    @Test
    void everyLanguageHasEveryOptionText() throws Exception {
        String lua = Files.readString(MOD.resolve("lua/client/FloppyFabrics/FloppyFabricsOptions.lua"), StandardCharsets.UTF_8);
        try (Stream<Path> dirs = Files.list(MOD.resolve("lua/shared/Translate"))) {
            for (Path d : dirs.toList()) {
                String json = Files.readString(d.resolve("UI.json"), StandardCharsets.UTF_8);
                Matcher m = Pattern.compile("\"(UI_FloppyFabrics_\\w+)\"").matcher(lua);
                while (m.find()) assertTrue(json.contains("\"" + m.group(1) + "\""), d.getFileName() + ": " + m.group(1));
            }
        }
    }
}
