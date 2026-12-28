package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a projectile weapon's hits do to blocks (D13, D26, D220). Each hit adds its Block damage to the block it strikes;
 * when the hits within the config's seconds of the first reach the block's blast resistance times the config's factor,
 * the block breaks and drops what a bare hand would get from it: nothing from a block that needs a tool (D259). Until then it shows the cracks of a block being mined, and after
 * the seconds it is whole again. Never broken: a Shatter Totem, a block in the {@code bsp_weapons:shot_proof} tag, a
 * block the game makes unbreakable, a block where Region Guard's {@code block-break} flag, the world's spawn protection or border,
 * the shooter's game mode or another mod's answer to a block-break event says no, or by a shot with no player behind
 * it. A hit counts for less where something slows the shooter's mining of that block ({@link #miningShare}). The running totals live in memory only, a bounded number of them.
 */
public final class BlockDamage {
    public static final TagKey<Block> SHOT_PROOF = TagKey.create(Registries.BLOCK, new ResourceLocation(BspWeapons.MODID, "shot_proof"));
    /** The most blocks with a running total at once; past it, totals that have run out are dropped, and if none has, the oldest eighth. */
    public static final int MAX_TRACKED = 8192;

    public enum Outcome { NONE, DAMAGED, BROKEN }

    private record Key(ResourceKey<Level> world, long pos) {
    }

    private static final class Total {
        double amount;
        long first;
        Block block;
        /** The players another mod has refused the breaking of this block to: none of them is asked about again until the seconds run out. Anyone else still is. */
        final java.util.Set<java.util.UUID> refused = new java.util.HashSet<>();
    }

    private static final Map<Key, Total> TOTALS = new HashMap<>();
    /** The most kept at once: {@link #MAX_TRACKED}, smaller only in a test. */
    private static int limit = MAX_TRACKED;
    /** Set only by a test, which may not write the server's config file: weapons damage no blocks while it is. */
    private static boolean offForTest;

    /** Whether weapons damage blocks at all: the server's {@code blockDamage} switch. */
    public static boolean enabled() {
        return !offForTest && WeaponsConfig.BLOCK_DAMAGE.get();
    }

    /** For a test: weapons damage no blocks while {@code off}, without writing the server's config file. */
    public static void switchOffForTest(boolean off) {
        offForTest = off;
    }

    private BlockDamage() {
    }

    /** The block damage at which this block breaks. */
    public static double needed(BlockState state) {
        return Math.max(0, state.getBlock().getExplosionResistance()) * WeaponsConfig.BLOCK_DAMAGE_FACTOR.get();
    }

    /** Whether no shot ever breaks this block, whoever fires and wherever it stands. */
    public static boolean proof(BlockState state, ServerLevel level, BlockPos pos) {
        if (com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity.stands(level, pos, state)) return true; // a turret is shot down, never broken as a block
        return state.isAir() || state.getDestroySpeed(level, pos) < 0 || state.is(SHOT_PROOF) || BspCore.isTotem(state);
    }

    /** Whether this shooter may damage the block here: a player, in a game mode that breaks blocks, outside spawn protection, inside the world border, where Region Guard allows it. */
    public static boolean allowed(ServerLevel level, BlockPos pos, @Nullable Entity shooter) {
        if (!(shooter instanceof ServerPlayer player) || player.isSpectator()) return false;
        if (player.level() != level) return false; // the shooter has left this world since firing: nothing here is asked on their behalf
        if (player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())) return false;
        if (!level.mayInteract(player, pos)) return false; // spawn protection and the world border
        return RegionGuard.blockBreakAllowed(level, pos, player);
    }

    /**
     * The share of a shot's block damage that counts here for this player: what is left of their mining speed at this
     * block once every mod has had its say, never more than the whole and never more than BSP-Core's Fortify leaves them
     * there. Fortify slows the mining of blocks near a fortified totem for everyone but the totem's own side, and lifts
     * that for a raider under Siege; a shot follows the same rule with the same exceptions. The event alone would let
     * whatever speeds that player's mining (BSP-Core's Mining Speed power) make up for Fortify, as it does for a pick, so
     * Fortify is asked for by itself too and the lower of the two counts (D698). Nothing if a mod forbids the mining outright.
     */
    public static double miningShare(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
        if (!WeaponsConfig.BLOCK_DAMAGE_MINING_RULES.get()) return 1;
        float speed = net.minecraftforge.event.ForgeEventFactory.getBreakSpeed(player, state, 1f, pos);
        return Float.isNaN(speed) || speed <= 0 ? 0 : Math.min(BspCore.fortifyShare(level, pos, player), Math.min(1, speed));
    }

    /** The damage the block here has taken that still counts. */
    public static double taken(ServerLevel level, BlockPos pos, long now) {
        Total t = TOTALS.get(new Key(level.dimension(), pos.asLong()));
        return t == null || expired(t, now) || t.block != level.getBlockState(pos).getBlock() ? 0 : t.amount;
    }

    private static boolean expired(Total t, long now) {
        return now < t.first || now - t.first > WeaponsConfig.BLOCK_DAMAGE_SECONDS.get() * 20L;
    }

    public static Outcome hit(ServerLevel level, BlockPos pos, double amount, @Nullable Entity shooter) {
        return hit(level, pos, amount, shooter, level.getGameTime());
    }

    /** A hit of {@code amount} block damage on the block at {@code pos}, at game time {@code now}. */
    public static Outcome hit(ServerLevel level, BlockPos pos, double amount, @Nullable Entity shooter, long now) {
        return hit(level, pos, amount, shooter, now, true);
    }

    /**
     * The same; a hit that may not break the block ({@code mayBreak} false: a blast on a block that holds things, D528) takes
     * it no further than its last crack, so the next hit that may break it does.
     */
    public static Outcome hit(ServerLevel level, BlockPos pos, double amount, @Nullable Entity shooter, long now, boolean mayBreak) {
        if (!enabled() || !(amount > 0) || Double.isInfinite(amount)) return Outcome.NONE;
        BlockState state = level.getBlockState(pos);
        if (proof(state, level, pos) || !allowed(level, pos, shooter)) return Outcome.NONE;
        amount *= miningShare(level, pos, state, (ServerPlayer) shooter);
        if (!(amount > 0)) return Outcome.NONE;
        Key key = new Key(level.dimension(), pos.asLong());
        Total total = TOTALS.get(key);
        if (total == null) {
            if (TOTALS.size() >= limit) TOTALS.values().removeIf(t -> expired(t, now));
            if (TOTALS.size() >= limit) { // none has run out: the oldest eighth goes at once, so the next hits find room
                List<Map.Entry<Key, Total>> byAge = new ArrayList<>(TOTALS.entrySet());
                byAge.sort(java.util.Comparator.comparingLong(e -> e.getValue().first));
                int drop = Math.max(TOTALS.size() - limit + 1, limit / 8);
                for (int i = 0; i < drop && i < byAge.size(); i++) TOTALS.remove(byAge.get(i).getKey());
            }
            TOTALS.put(key, total = new Total());
            total.first = now;
            total.block = state.getBlock();
        } else if (expired(total, now) || total.block != state.getBlock()) { // the seconds ran out, or another block stands here (a door opened is the same door)
            total.amount = 0;
            total.first = now;
            total.block = state.getBlock();
            total.refused.clear();
        }
        if (total.refused.contains(shooter.getUUID())) return Outcome.NONE;
        total.amount += amount;
        double needed = needed(state);
        int cracks = cracks(pos);
        if (!mayBreak && total.amount >= needed) { // as damaged as it can be, still standing
            total.amount = Math.max(0, Math.nextDown(needed));
            level.destroyBlockProgress(cracks, pos, 9);
            return Outcome.DAMAGED;
        }
        if (total.amount < needed) {
            level.destroyBlockProgress(cracks, pos, Math.max(0, Math.min(9, (int) (total.amount / needed * 10) - 1)));
            return Outcome.DAMAGED;
        }
        ServerPlayer player = (ServerPlayer) shooter;
        if (MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player))) { // another mod protects it: it stands, as damaged as it can be
            total.amount = needed;
            total.refused.add(player.getUUID());
            level.destroyBlockProgress(cracks, pos, 9);
            return Outcome.NONE;
        }
        TOTALS.remove(key);
        level.destroyBlockProgress(cracks, pos, -1);
        return level.destroyBlock(pos, !state.requiresCorrectToolForDrops(), player) ? Outcome.BROKEN : Outcome.NONE;
    }

    /** The breaker's number the cracks on a block are shown under: one no creature has. */
    private static int cracks(BlockPos pos) {
        return -(Math.floorMod(pos.hashCode(), 1_000_000_000)) - 1;
    }

    /** The block here is gone another way: its running total is dropped and its cracks taken away. */
    public static void gone(ServerLevel level, BlockPos pos) {
        if (TOTALS.remove(new Key(level.dimension(), pos.asLong())) != null) level.destroyBlockProgress(cracks(pos), pos, -1);
    }

    /** The server has stopped: no total outlives its world (in single player the next world opened would find them). */
    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        TOTALS.clear();
    }

    /** For a test: how many totals are kept. */
    public static int tracked() {
        return TOTALS.size();
    }

    /** For a test: keep at most this many totals; 0 or less for {@link #MAX_TRACKED} again. */
    public static void limitForTest(int most) {
        limit = most > 0 ? most : MAX_TRACKED;
    }

    /** For a test: forget the block here. */
    public static void forget(ServerLevel level, BlockPos pos) {
        TOTALS.remove(new Key(level.dimension(), pos.asLong()));
    }
}
