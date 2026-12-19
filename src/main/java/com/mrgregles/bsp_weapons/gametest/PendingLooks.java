package com.mrgregles.bsp_weapons.gametest;

import java.util.Set;

/**
 * What exists as data before its look is drawn: the Siege Launcher's items other than itself (its model came with
 * WP-13d), part shapes and frame, which come with its icons (WP-13f, three mock-ups first). The checks of models and seats leave these out, and fail if one of them
 * gains its look while it is still listed, so each is taken off the list the moment it is drawn.
 */
final class PendingLooks {
    /** Items with no item model yet. */
    static final Set<String> MODELS = Set.of("siege_launcher_engram", "blast_rocket", "rocket_casing", "blast_powder", "wide_bore", "long_tube", "standard_warhead", "breacher_warhead", "frag_warhead");
    /** Part types with no shape for the PLAN tab yet. */
    static final Set<String> SHAPES = Set.of("wide_bore", "long_tube", "standard_warhead", "breacher_warhead", "frag_warhead");
    /** Weapon classes with no frame for the PLAN tab yet. */
    static final Set<String> FRAMES = Set.of("siege_launcher");

    private PendingLooks() {
    }
}
