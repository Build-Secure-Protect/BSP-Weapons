package com.mrgregles.bsp_weapons.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

/**
 * BSP-Region Guard, when it is loaded: a weapon asks before it hurts a player (the {@code pvp} flag where either stands),
 * as Region Guard does for arrows, and before it damages a block (the {@code block-break} flag there). Without the mod everything is allowed; with a Region Guard that cannot be asked, PvP is allowed and no block is broken. Every call to its api stays in the nested
 * class, so an older or missing Region Guard costs a check, never a crash.
 */
public final class RegionGuard {
    private static final boolean LOADED = ModList.get().isLoaded("bsp_region_guard");
    private static boolean pvpBroken, blockBroken, empBroken, explosionBroken;

    private RegionGuard() {
    }

    public static boolean isLoaded() {
        return LOADED && !pvpBroken;
    }

    /** Whether Region Guard is here but could not be asked: its api was not the one this build knows. For the tests that run with it loaded. */
    public static boolean failed() {
        return pvpBroken || blockBroken || explosionBroken;
    }

    /** Whether the mod is installed at all, asked or not. */
    public static boolean installed() {
        return LOADED;
    }

    /** Whether {@code attacker} may hurt a player standing at {@code victim} from {@code from}. */
    public static boolean pvpAllowed(ServerLevel level, BlockPos from, BlockPos victim, Player attacker) {
        if (!isLoaded()) return true;
        try {
            return Api.pvp(level, from, attacker) && Api.pvp(level, victim, attacker);
        } catch (LinkageError e) {
            // an older or newer Region Guard without this api: say so once and stop asking (its regions cannot be read)
            pvpBroken = true;
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: Region Guard's api is not the one this build knows; weapons no longer ask it about PvP ({})", e.toString());
            return true;
        } catch (RuntimeException e) {
            // Region Guard is there but this call failed: never let a shot through a region on an error
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.warn("BSP-Weapons: Region Guard refused a PvP check, the shot is stopped ({})", e.toString());
            return false;
        }
    }

    /** Whether {@code player} may break the block at {@code pos}: the {@code block-break} flag there. */
    public static boolean blockBreakAllowed(ServerLevel level, BlockPos pos, Player player) {
        if (!LOADED) return true;
        if (blockBroken) return false;
        try {
            return Api.blockBreak(level, pos, player);
        } catch (LinkageError e) {
            // a Region Guard whose regions cannot be asked about blocks: said once, and no shot breaks a block while it is loaded
            blockBroken = true;
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: Region Guard's api is not the one this build knows; shots break no blocks while it is loaded ({})", e.toString());
            return false;
        } catch (RuntimeException e) {
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.warn("BSP-Weapons: Region Guard refused a block check, the block is left whole ({})", e.toString());
            return false;
        }
    }

    /** Whether {@code player} may place something at {@code pos}: the {@code block-place} flag there. Answers as {@link #blockBreakAllowed} does. */
    public static boolean blockPlaceAllowed(ServerLevel level, BlockPos pos, Player player) {
        if (!LOADED) return true;
        if (blockBroken) return false;
        try {
            return Api.blockPlace(level, pos, player);
        } catch (LinkageError e) {
            blockBroken = true;
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: Region Guard's api is not the one this build knows; nothing of this mod's is placed or broken while it is loaded ({})", e.toString());
            return false;
        } catch (RuntimeException e) {
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.warn("BSP-Weapons: Region Guard refused a placing check, nothing is placed ({})", e.toString());
            return false;
        }
    }

    /** Whether a blast may act at {@code pos}: the {@code other-explosion} flag there, which Region Guard itself asks for a burst. Answers as {@link #blockBreakAllowed} does. */
    public static boolean explosionAllowed(ServerLevel level, BlockPos pos) {
        if (!LOADED) return true;
        if (explosionBroken) return false;
        try {
            return Api.explosion(level, pos);
        } catch (LinkageError e) {
            explosionBroken = true;
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: Region Guard's api is not the one this build knows; a burst leaves no plasma while it is loaded ({})", e.toString());
            return false;
        } catch (RuntimeException e) {
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.warn("BSP-Weapons: Region Guard refused an explosion check, no plasma lies there ({})", e.toString());
            return false;
        }
    }

    /** Registers this mod's own flag, {@code emp} (D387). Called once as the mod sets up; nothing happens without Region Guard. */
    public static void registerFlags() {
        if (!LOADED) return;
        try {
            Api.register();
        } catch (LinkageError | RuntimeException e) {
            empBroken = true;
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: Region Guard would not take this mod's flag; no EMP stops a machine while it is loaded ({})", e.toString());
        }
    }

    /** Whether {@code player}'s EMP may act on the block at {@code pos}: this mod's {@code emp} flag there. Answers as {@link #blockBreakAllowed} does. */
    public static boolean empAllowed(ServerLevel level, BlockPos pos, Player player) {
        if (!LOADED) return true;
        if (empBroken) return false;
        try {
            return Api.emp(level, pos, player);
        } catch (LinkageError e) {
            empBroken = true;
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: Region Guard's api is not the one this build knows; no EMP stops a machine while it is loaded ({})", e.toString());
            return false;
        } catch (RuntimeException e) {
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.warn("BSP-Weapons: Region Guard refused an EMP check, the machine is left running ({})", e.toString());
            return false;
        }
    }

    /** The name of this mod's flag in Region Guard. */
    public static final String EMP_FLAG = "emp";

    private static final class Api {
        /** A build-type flag: where no region sets it, a region's owners and members may and everyone else may not; unset, it follows {@code build}. */
        private static com.mrgregles.bsp_region_guard.flag.StateFlag emp;

        static void register() {
            if (emp == null) emp = com.mrgregles.bsp_region_guard.api.RegionGuardApi.get().regions().registerFlag(
                    new com.mrgregles.bsp_region_guard.flag.StateFlag(EMP_FLAG, null, true, com.mrgregles.bsp_region_guard.flag.Flags.BUILD));
        }

        static boolean emp(ServerLevel level, BlockPos pos, Player player) {
            if (emp == null) register();
            return com.mrgregles.bsp_region_guard.api.RegionGuardApi.get().regions().allows(level, pos, emp, player);
        }

        static boolean explosion(ServerLevel level, BlockPos pos) {
            return com.mrgregles.bsp_region_guard.api.RegionGuardApi.get().regions().allows(level, pos, com.mrgregles.bsp_region_guard.flag.Flags.OTHER_EXPLOSION, null);
        }

        static boolean blockPlace(ServerLevel level, BlockPos pos, Player player) {
            return com.mrgregles.bsp_region_guard.api.RegionGuardApi.get().regions().allows(level, pos, com.mrgregles.bsp_region_guard.flag.Flags.BLOCK_PLACE, player);
        }

        static boolean blockBreak(ServerLevel level, BlockPos pos, Player player) {
            return com.mrgregles.bsp_region_guard.api.RegionGuardApi.get().regions().allows(level, pos, com.mrgregles.bsp_region_guard.flag.Flags.BLOCK_BREAK, player);
        }

        static boolean pvp(ServerLevel level, BlockPos pos, Player player) {
            return com.mrgregles.bsp_region_guard.api.RegionGuardApi.get().regions().allows(level, pos, com.mrgregles.bsp_region_guard.flag.Flags.PVP, player);
        }
    }
}
