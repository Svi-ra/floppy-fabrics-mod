package pzmod.floppyfabrics;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;

import zombie.core.PerformanceSettings;

/**
 * Is the world drawn through FBO render chunks? Up to 42.22 this was the switch {@code PerformanceSettings.fboRenderChunk};
 * 42.23 removed the field together with the old renderer, so chunks are always used. Compiling a direct read against
 * 42.21/42.22 made the jar throw {@code NoSuchFieldError} on 42.23 at the first cloth draw (FF-1: "does not work at
 * all"). The field is looked up once by name instead; without it the answer is {@code true}.
 */
final class RenderPathCompat {
    private static final VarHandle FIELD = find();

    private RenderPathCompat() {}

    static boolean fboRenderChunk() {
        return FIELD == null || (boolean) FIELD.get();
    }

    /** For the status line: whether this game still has the old switch. */
    static boolean hasLegacySwitch() {
        return FIELD != null;
    }

    private static VarHandle find() {
        try {
            return MethodHandles.publicLookup().findStaticVarHandle(PerformanceSettings.class, "fboRenderChunk", boolean.class);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            return null;
        }
    }
}
