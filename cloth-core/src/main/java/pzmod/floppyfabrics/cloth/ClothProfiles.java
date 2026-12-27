package pzmod.floppyfabrics.cloth;

/**
 * Built-in starting profiles. Data files may reference these by name and override any field.
 * Values are tuned with the cloth-demo harness (see README "Tuning guide").
 */
public final class ClothProfiles {
    private ClothProfiles() {}

    /** Draped wall flag/banner hanging from its top edge in front of a wall. */
    public static final ClothProfile WALL = ClothProfile.builder()
            .name("wall")
            .grid(10, 16)
            .mass(0.25f)
            .stiffness(1.0f, 0.8f, 0.05f)
            .damping(0.02f)
            .dragCoefficient(0.6f)
            .pinLayout(PinLayout.TOP_EDGE)
            .iterations(8)
            .clampToAnchorPlane(true)
            .build();

    /** Flag on a pole, hoist (left edge) attached to the pole. */
    public static final ClothProfile POLE = ClothProfile.builder()
            .name("pole")
            .grid(16, 10)
            // 0.15 kg of nylon that has to move about twice its weight of air along with it: that air adds inertia but no
            // weight, hence the scaled gravity. Without it the fly end whipped at 9 Hz in a storm (D119).
            .mass(0.45f)
            .gravity(9.81f / 3f)
            .stiffness(1.0f, 0.8f, 0.15f)
            .damping(0.005f)
            .dragCoefficient(0.6f)
            .pinLayout(PinLayout.LEFT_EDGE)
            // two short steps instead of one long one: a fine grid stretches far less for the same number of iterations
            .timestep(1f / 120f)
            .maxSubsteps(8)
            .iterations(5)
            .clampToAnchorPlane(false)
            .initialWrinkle(0.01f)
            .settleSeconds(8f)
            // a limp flag has many near-equal folds; strong pose memory brings it back to *its* fold when calm.
            // 5/s: `cloth-demo --mode calm` → asleep exactly on the reference after a storm from all 12 directions × 4 seeds,
            // worst 3.5 s (3/s left 1 of 12 stuck in another fold with an 8×5 grid).
            .calmRestoreRate(5f)
            .build();

    /**
     * Window curtain hanging from its rod (top edge) in front of a window (DECISIONS D68): heavier and floppier than a
     * flag (low bend stiffness, so it folds), a little more drag (light, loose weave), clamped to the window plane.
     */
    public static final ClothProfile CURTAIN = ClothProfile.builder()
            .name("curtain")
            .grid(5, 9)
            .mass(0.3f)
            .stiffness(1.0f, 0.8f, 0.03f)
            .damping(0.03f)
            .dragCoefficient(0.8f)
            .pinLayout(PinLayout.TOP_EDGE)
            .iterations(4)
            .clampToAnchorPlane(true)
            .build();

    /**
     * Tarp lashed over a fence or doorway (Fence Sheets compatibility, DECISIONS D94): heavier and stiffer than a curtain,
     * tied along its top and both sides (the grommets at the posts), so it bellies out in the middle and its hem flaps
     * between the lower corners. Adjacent segments of a run share their pinned side, so their seam never opens.
     */
    public static final ClothProfile TARP = ClothProfile.builder()
            .name("tarp")
            .grid(5, 9)
            .mass(0.6f)
            .stiffness(1.0f, 0.9f, 0.08f)
            .damping(0.03f)
            .dragCoefficient(0.9f)
            .pinLayout(PinLayout.TOP_SIDES)
            .iterations(4)
            .clampToAnchorPlane(true)
            .build();

    /** Looks up a built-in profile by name, or {@code null}. */
    public static ClothProfile byName(String name) {
        if (name == null) return null;
        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "wall" -> WALL;
            case "pole" -> POLE;
            case "curtain" -> CURTAIN;
            case "tarp" -> TARP;
            default -> null;
        };
    }
}
