package com.mrgregles.bsp_weapons.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Supplier;

/**
 * BSP-Core, which this mod requires: what its api says is a Shatter Totem, and the Wave Plasma in its Power Cells and
 * Plasma Batteries with the powers stamped there (WP-R7, WP-R10), and what a player's Damage power and a base's Fortify do (WP-R2, WP-R5). Every call to the api stays in the nested classes; if a BSP-Core without that call is ever
 * loaded, the totem is known by its block's name instead, so the rule that no weapon breaks a totem never depends on one
 * method, and nothing holds plasma, so no job that asks for it is offered or starts.
 */
public final class BspCore {
    private static final ResourceLocation TOTEM = new ResourceLocation("bsp_core", "shatter_totem");
    private static boolean broken, plasmaBroken, plasmaFailed, kitFailed, powersFailed, teamsFailed, totemsFailed;

    private BspCore() {
    }

    public static boolean isTotem(BlockState state) {
        if (!broken) {
            try {
                if (Api.isTotem(state)) return true;
            } catch (LinkageError e) {
                broken = true;
                com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: BSP-Core's api is not the one this build knows; totems are told by their block's name ({})", e.toString());
            } catch (RuntimeException e) {
                return true; // the question failed: never break what might be a totem
            }
        }
        return TOTEM.equals(ForgeRegistries.BLOCKS.getKey(state.getBlock()));
    }

    /** Whether two players are in one team of BSP-Core's (D751): never so while its api cannot say. On the server only. */
    public static boolean sameTeam(net.minecraft.server.MinecraftServer server, java.util.UUID a, java.util.UUID b) {
        try {
            return Teams.same(server, a, b);
        } catch (LinkageError | RuntimeException e) {
            if (!teamsFailed) com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: BSP-Core does not say who is in a team; a turret's base is its owner's alone", e);
            teamsFailed = true;
            return false;
        }
    }

    /** Whether the teams of two players are allied: never so while the api cannot say. On the server only. */
    public static boolean allied(net.minecraft.server.MinecraftServer server, java.util.UUID a, java.util.UUID b) {
        try {
            return Teams.allied(server, a, b);
        } catch (LinkageError | RuntimeException e) {
            if (!teamsFailed) com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: BSP-Core does not say who is allied", e);
            teamsFailed = true;
            return false;
        }
    }

    /** A placed totem and whose it is. */
    public record Totem(@javax.annotation.Nullable java.util.UUID owner, BlockPos at) {
    }

    /** The placed totems within {@code radius} blocks (D706); none while the api cannot say. */
    public static List<Totem> totemsNear(ServerLevel level, BlockPos pos, int radius) {
        return totems(() -> Totems.near(level, pos, radius), List.of());
    }

    /** How near a thief must stay to a totem. */
    public static int stealRadius() {
        return totems(Totems::radius, 5);
    }

    public static boolean beingStolen(ServerLevel level, BlockPos totem) {
        return totems(() -> Totems.stolen(level, totem), false);
    }

    /** Has the turrets told of every steal as it begins. */
    public static void hearSteals() {
        try {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((com.mrgregles.bsp_core.api.event.TotemEvent.StealStarted e) -> {
                ServerLevel level = e.getServer().getLevel(e.getWhere().dimension());
                if (level != null) com.mrgregles.bsp_weapons.turret.TotemWatch.begun(level, new Totem(e.getOwner(), e.getWhere().pos()));
            });
        } catch (LinkageError e) {
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: BSP-Core does not say when a steal begins; the turrets that may shoot a thief are picked when one first sees them", e);
        }
    }

    private static <T> T totems(Supplier<T> ask, T none) {
        try {
            return ask.get();
        } catch (LinkageError | RuntimeException e) {
            if (!totemsFailed) com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: BSP-Core does not say where totems stand; a turret's AI cannot tell a thief from any other player", e);
            totemsFailed = true;
            return none;
        }
    }

    private static final class Totems {
        static List<Totem> near(ServerLevel level, BlockPos pos, int radius) {
            return com.mrgregles.bsp_core.api.BspTotems.placedNear(level, pos, radius).stream().map(t -> new Totem(t.owner(), t.where().pos())).toList();
        }

        static int radius() {
            return com.mrgregles.bsp_core.api.BspTotems.stealRadius();
        }

        static boolean stolen(ServerLevel level, BlockPos pos) {
            return com.mrgregles.bsp_core.api.BspTotems.thiefAt(level, pos).isPresent();
        }
    }

    private static final class Teams {
        static boolean same(net.minecraft.server.MinecraftServer server, java.util.UUID a, java.util.UUID b) {
            return com.mrgregles.bsp_core.api.BspTeams.sameTeam(server, a, b);
        }

        static boolean allied(net.minecraft.server.MinecraftServer server, java.util.UUID a, java.util.UUID b) {
            return com.mrgregles.bsp_core.api.BspTeams.allied(server, a, b);
        }
    }

    /** The attack damage the Damage power gives this player now (WP-R2): from the totem, or the running Wave Emitter, in their offhand; 0 for none. On the server only. */
    public static double damageBonus(Player player) {
        return power(() -> Powers.damageBonus(player), 0);
    }

    /** The share of their speed Fortify leaves this player mining the block at {@code pos} (WP-R5): 1 where none covers it, for the totem's own side and under Siege. Where it cannot be asked, 1: the mining event still tells of it. */
    public static double fortifyShare(ServerLevel level, BlockPos pos, Player player) {
        return power(() -> Powers.fortifyShare(level, pos, player), 1);
    }

    /** A question about a player's or a base's powers; {@code none} when it has no answer, which is said once in the log. */
    private static double power(Supplier<Double> ask, double none) {
        try {
            double said = ask.get();
            return Double.isNaN(said) || Double.isInfinite(said) || said < 0 ? none : said;
        } catch (LinkageError | RuntimeException e) {
            if (!powersFailed) com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: BSP-Core does not say what the Damage power or Fortify does; shots go without the one, and follow the other by the mining speed alone", e);
            powersFailed = true;
            return none;
        }
    }

    /** Whether the stack is a Power Cell or a Plasma Battery, charged or not. */
    public static boolean holdsPlasma(ItemStack stack) {
        return !stack.isEmpty() && plasma(() -> Plasma.isContainer(stack), false);
    }

    /** mB of plasma in the stack, 0 in anything but a cell or a battery. */
    public static int plasmaIn(ItemStack stack) {
        return stack.isEmpty() ? 0 : plasma(() -> Plasma.stored(stack), 0);
    }

    /** Whether all of {@code mB} can be taken from the stack: one cell or battery, holding that much, that is no raid kit's. Changes nothing. */
    public static boolean canDrain(ItemStack stack, int mB) {
        return mB > 0 && !stack.isEmpty() && plasma(() -> Plasma.drain(stack, mB, true), 0) == mB;
    }

    /** Whether the stack is raid kit gear, marked so by BSP-Core: no slot of a machine takes it (D693), as no container of BSP-Core's does, and its rounds load only a kit's own weapon (D694). Safe on a client. Should the question ever fail, nothing is taken for it and the machines go on; that is said once in the log. */
    public static boolean isKit(ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTag()) return false;
        try {
            return Plasma.isKit(stack);
        } catch (LinkageError | RuntimeException e) {
            if (!kitFailed) com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: BSP-Core does not say what is raid kit gear; the machines take it and every weapon loads its rounds", e);
            kitFailed = true;
            return false;
        }
    }

    /** The same of a cell or battery already in a machine: it gives no plasma and no pipe moves it. One that cannot be asked about is taken for one. */
    public static boolean kitCell(ItemStack stack) {
        return !stack.isEmpty() && plasma(() -> Plasma.isKit(stack), true);
    }

    /** Takes {@code mB} from the stack, all or nothing, and returns whether it did. The powers stamped in it stay. On the server only; the caller tells the inventory. */
    public static boolean drain(ItemStack stack, int mB) {
        return canDrain(stack, mB) && plasma(() -> Plasma.drain(stack, mB, false), 0) == mB;
    }

    /** The level of the Damage power stamped in the cell (WP-R10), 0 for none, for a battery, which cannot hold it, and for anything else. */
    public static int damageOn(ItemStack stack) {
        return stack.isEmpty() ? 0 : plasma(() -> Plasma.damage(stack), 0);
    }

    /** Whether any cell or battery holds {@code mB} on this server, by its config. Asked often: it makes no stacks. */
    public static boolean canHold(int mB) {
        return plasma(() -> Plasma.canHold(mB), false);
    }

    /** One full stack of every cell and battery that holds at least {@code mB} on this server, by its config; cells first. */
    public static List<ItemStack> plasmaHolders(int mB) {
        return plasma(() -> Plasma.full(mB), List.of());
    }

    /** A question to the plasma api; {@code none} when it has no answer, which is said once in the log. */
    private static <T> T plasma(Supplier<T> ask, T none) {
        if (plasmaBroken) return none;
        try {
            return ask.get();
        } catch (LinkageError e) {
            plasmaBroken = true;
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: BSP-Core's plasma api is not the one this build knows; no job that takes plasma can be made ({})", e.toString());
        } catch (RuntimeException e) { // this question alone goes without its answer
            if (!plasmaFailed) com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: a question to BSP-Core's plasma api failed", e);
            plasmaFailed = true;
        }
        return none;
    }

    private static final class Plasma {
        static boolean isContainer(ItemStack stack) {
            return com.mrgregles.bsp_core.api.BspPlasma.isContainer(stack);
        }

        static int stored(ItemStack stack) {
            return com.mrgregles.bsp_core.api.BspPlasma.stored(stack);
        }

        static boolean isKit(ItemStack stack) {
            return com.mrgregles.bsp_core.api.BspRaidKits.isKitItem(stack);
        }

        static int damage(ItemStack stack) {
            return com.mrgregles.bsp_core.api.BspPlasma.power(stack, com.mrgregles.bsp_core.api.BspTotems.upgrade("DAMAGE"));
        }

        static int drain(ItemStack stack, int mB, boolean simulate) {
            return com.mrgregles.bsp_core.api.BspPlasma.drain(stack, mB, simulate);
        }

        /** An empty one of each, for their capacities alone; never handed out. */
        private static List<ItemStack> kinds;

        static boolean canHold(int mB) {
            if (kinds == null) kinds = com.mrgregles.bsp_core.api.BspPlasma.containers();
            for (ItemStack stack : kinds) if (com.mrgregles.bsp_core.api.BspPlasma.capacity(stack) >= mB) return true;
            return false;
        }

        static List<ItemStack> full(int mB) {
            List<ItemStack> out = new java.util.ArrayList<>();
            for (ItemStack stack : com.mrgregles.bsp_core.api.BspPlasma.containers()) {
                int capacity = com.mrgregles.bsp_core.api.BspPlasma.capacity(stack);
                if (capacity < mB) continue;
                com.mrgregles.bsp_core.api.BspPlasma.fill(stack, capacity, false);
                out.add(stack);
            }
            return out;
        }
    }

    private static final class Powers {
        static double damageBonus(Player player) {
            return com.mrgregles.bsp_core.api.BspTotems.damageBonus(player);
        }

        static double fortifyShare(ServerLevel level, BlockPos pos, Player player) {
            return com.mrgregles.bsp_core.api.BspTotems.fortifyBreakSpeedMultiplier(level, pos, player.getUUID());
        }
    }

    private static final class Api {
        static boolean isTotem(BlockState state) {
            return com.mrgregles.bsp_core.api.BspTotems.isTotem(state);
        }
    }
}
