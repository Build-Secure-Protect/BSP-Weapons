package com.mrgregles.bsp_weapons;

import net.minecraftforge.common.ForgeConfigSpec;

/** The client config: each player's own choices about how weapons look to them. */
public final class WeaponsClientConfig {
    public static final ForgeConfigSpec SPEC;
    /** The idle sway and the recoil kick of a held weapon (D604): off for a player who feels sick from motion. The reload and the overheat always show. */
    public static final ForgeConfigSpec.BooleanValue WEAPON_MOTION;

    /** How many turrets are drawn in full, the nearest first, and within how many blocks (D794): the rest show their outer shape alone. */
    public static final ForgeConfigSpec.IntValue TURRETS_IN_FULL, TURRET_DETAIL;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("motion");
        WEAPON_MOTION = b.comment("The idle sway and the recoil kick of a held weapon. Set false if the motion is unpleasant; the reload and the overheat always show.")
                .define("weaponMotion", true);
        b.pop();
        b.push("turrets");
        TURRETS_IN_FULL = b.comment("How many turrets are drawn in full detail at once, the nearest first. The rest show their outer shape alone.").defineInRange("inFull", 16, 0, 256);
        TURRET_DETAIL = b.comment("Within how many blocks a turret may be drawn in full detail.").defineInRange("detailBlocks", 24, 4, 64);
        b.pop();
        SPEC = b.build();
    }

    private WeaponsClientConfig() {
    }
}
