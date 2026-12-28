package com.mrgregles.bsp_weapons.gametest;

import java.util.Set;

/**
 * What exists as data before its look is drawn. The checks of models and seats leave these out, and fail if one of them
 * gains its look while it is still listed, so each is taken off the list the moment it is drawn. Empty while every item,
 * part shape and frame has its look (the turret's parts, its Engram and its round were the last to gain theirs, WP-18).
 */
final class PendingLooks {
    /** Items with no item model yet. */
    static final Set<String> MODELS = Set.of();
    /** Part types with no shape for the PLAN tab yet. */
    static final Set<String> SHAPES = Set.of();
    /** Weapon classes with no frame for the PLAN tab yet. */
    static final Set<String> FRAMES = Set.of();

    private PendingLooks() {
    }
}
