package com.mrgregles.bsp_weapons;

import net.minecraftforge.common.ForgeConfigSpec;

/** The client config: each player's own choices about how weapons look to them. */
public final class WeaponsClientConfig {
    public static final ForgeConfigSpec SPEC;
    /** The idle sway and the recoil kick of a held weapon (D604): off for a player who feels sick from motion. The reload and the overheat always show. */
    public static final ForgeConfigSpec.BooleanValue WEAPON_MOTION;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("motion");
        WEAPON_MOTION = b.comment("The idle sway and the recoil kick of a held weapon. Set false if the motion is unpleasant; the reload and the overheat always show.")
                .define("weaponMotion", true);
        b.pop();
        SPEC = b.build();
    }

    private WeaponsClientConfig() {
    }
}
