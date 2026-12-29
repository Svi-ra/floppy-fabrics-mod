package pzmod.floppyfabrics;

import java.util.Locale;
import pzmod.floppyfabrics.cloth.Canopy;

/**
 * What a player can switch on and off separately in the mod options (D123). A category that is off is not drawn, moved or
 * heard by this mod: {@link FlagRegistry#forSprite} answers "not ours" for its sprites, so every hook leaves them to vanilla.
 * {@link #CURTAINS} is the exception: window curtains keep their own switch ({@link FloppyFabrics#curtains}), because a
 * moving curtain also owns a light and a suppressed 3D model.
 */
public enum Category {
    /** Wall flags, pole flags, banners. */
    FLAGS,
    /** Window curtains, sheets on windows, doors and fences. */
    CURTAINS,
    /** Hospital and stage curtains, car-wash strips, altar cloths. */
    HANGINGS,
    /** Volleyball and training nets. */
    NETS,
    /** Strings of pennants. */
    BUNTING,
    /** String lights. */
    LIGHTS,
    /** Awnings and market canopies. */
    AWNINGS,
    /** Tents, tarp shelters, military tents. */
    TENTS;

    /** Name in flags.json ({@code "category"}) and in {@code FloppyFabrics_category(name, on)}. */
    public final String id = name().toLowerCase(Locale.ROOT);
    final int bit = 1 << ordinal();

    /** The category with this id (any case), or null. */
    static Category byId(String id) {
        for (Category c : values()) if (c.id.equalsIgnoreCase(id)) return c;
        return null;
    }

    /** The category of an entry that names none, from what it describes. */
    static Category of(FlagDef.Builder b) {
        if (b.curtain) return CURTAINS;
        return switch (b.kind) {
            case LINE -> b.lineProfile != null && "bunting".equals(b.lineProfile.name) ? BUNTING : LIGHTS;
            case CANOPY -> b.canopyProfile == Canopy.TENT ? TENTS : AWNINGS;
            case POLE -> FLAGS;
            case WALL -> b.runId != null ? NETS
                    : b.drape || (b.profile != null && b.profile.name.startsWith("curtain")) ? HANGINGS : FLAGS;
        };
    }
}
