package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.item.GrenadeItem;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Throwing a grenade (D453, D457): the use button held winds it up, from a tap (about six blocks on a level throw) to a
 * full second (about twenty); it leaves the hand twenty degrees above where its thrower looks, and after a throw that player
 * cannot throw another of the same kind for twenty seconds (D677: each kind its own wait). The wait is kept in the player's saved data as the game time it ends, so leaving and
 * coming back, or dying, does not end it; the game's own item cooldown shows it on the hotbar. One grenade is taken from the
 * stack, none in creative. No client classes here, so GameTests run it as it is.
 */
public final class GrenadeThrow {
    /** Ticks of wind-up that still count as a tap, and ticks to a full wind-up (D453: a second). */
    public static final int TAP_TICKS = 3, FULL_TICKS = 20;
    /** Launch speeds in blocks a tick: a tap's lands about 6 blocks off on a level throw, a full wind-up's about 20 (the game's own throwable physics). */
    public static final double TAP_SPEED = 0.40, FULL_SPEED = 0.95;
    /** Degrees the grenade leaves above where its thrower looks, as a splash potion does: a lob. */
    public static final float LIFT = -20f;
    /** D457: the wait after a throw, twenty seconds. */
    public static final int WAIT_TICKS = 400;

    private GrenadeThrow() {
    }

    /** How far wound up a throw held this many ticks is, from 0 (a tap) to 1 (a full second). */
    public static double wind(int heldTicks) {
        return Mth.clamp((heldTicks - TAP_TICKS) / (double) (FULL_TICKS - TAP_TICKS), 0, 1);
    }

    /** The launch speed for a wind-up: the square of the speed is spread evenly, so the distance grows about evenly with the wind-up. */
    public static double speed(double wind) {
        double w = Mth.clamp(wind, 0, 1);
        return Math.sqrt(TAP_SPEED * TAP_SPEED + (FULL_SPEED * FULL_SPEED - TAP_SPEED * TAP_SPEED) * w);
    }

    /** Every kind of grenade there is. */
    private static List<GrenadeItem> kinds() {
        return List.of(ModItems.ARC_GRENADE.get(), ModItems.PLASMA_GRENADE.get());
    }

    /** Ticks this player still waits before their next throw of this kind; 0 when they may throw. */
    public static int waitLeft(Player player, GrenadeItem kind) {
        long readyAt = player.getPersistentData().getLong(kind.readyAt()), now = player.level().getGameTime();
        // a saved time further off than one wait (another server's clock, an edited save) is no wait at all
        return readyAt > now && readyAt - now <= WAIT_TICKS ? (int) (readyAt - now) : 0;
    }

    public static boolean waiting(Player player, GrenadeItem kind) {
        return waitLeft(player, kind) > 0;
    }

    /**
     * The throw on letting go after this many ticks held: a grenade from the stack leaves the hand, the wait starts and the stack
     * shrinks by one. Nothing happens while the thrower waits, on a client, or for an empty or foreign stack. Returns the thrown
     * grenade, or null.
     */
    @Nullable
    public static ThrownGrenade release(Player player, ItemStack stack, int heldTicks) {
        Level level = player.level();
        if (level.isClientSide || stack.isEmpty() || !(stack.getItem() instanceof GrenadeItem kind) || waiting(player, kind)) return null;
        ThrownGrenade grenade = kind.thrownBy(level, player);
        grenade.setItem(stack.copyWithCount(1));
        Vec3 v = launchVelocity(player, wind(heldTicks));
        grenade.shoot(v.x, v.y, v.z, (float) v.length(), 0f); // the same speed the thrower's arc was drawn with
        // another mod or a server plugin may refuse it (spawn or claim protection): then nothing is thrown, used up or waited for
        if (!level.addFreshEntity(grenade)) return null;
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), com.mrgregles.bsp_weapons.registry.ModSounds.GRENADE_ARM.get(), net.minecraft.sounds.SoundSource.PLAYERS, 1f, 1f);
        startWait(player, kind, WAIT_TICKS);
        player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        if (!player.getAbilities().instabuild) stack.shrink(1);
        return grenade;
    }

    /** Where a thrown grenade leaves from: the game's own place for a thrown thing, a tenth of a block under its thrower's eyes. */
    public static Vec3 launchPoint(Player player) {
        return new Vec3(player.getX(), player.getEyeY() - 0.1, player.getZ());
    }

    /**
     * The speed a grenade leaves with: the look lifted twenty degrees, as the game aims a thrown thing, at the wind-up's speed. The
     * thrower's own movement is not added, as the game would: a server does not know a player's walking speed as their client does,
     * so the thrower's arc could not show where the grenade will land.
     */
    public static Vec3 launchVelocity(Player player, double wind) {
        float x = player.getXRot(), y = player.getYRot(), r = Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(y * r) * Mth.cos(x * r), -Mth.sin((x + LIFT) * r), Mth.cos(y * r) * Mth.cos(x * r)).normalize().scale(speed(wind));
    }

    /** The path a grenade will take, tick by tick, until it first meets a block or a tick limit; {@code landing} is null when it meets none. */
    public record Path(List<Vec3> points, @Nullable Vec3 landing) {
    }

    /**
     * A grenade's flight worked out ahead by the game's own throwable tick (drag 0.99 a tick, 0.8 in water, gravity 0.03), meeting
     * blocks as it does (D468: the thrower's arc). Creatures are not looked for: the arc shows where the ground is met.
     */
    public static Path predict(Level level, Vec3 from, Vec3 velocity, int ticks, @Nullable net.minecraft.world.entity.Entity by) {
        List<Vec3> points = new ArrayList<>();
        Vec3 at = from, v = velocity;
        points.add(at);
        for (int i = 0; i < ticks; i++) {
            Vec3 next = at.add(v);
            BlockHitResult hit = level.clip(new ClipContext(at, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by));
            if (hit.getType() != HitResult.Type.MISS) {
                points.add(hit.getLocation());
                return new Path(points, hit.getLocation());
            }
            boolean wet = level.getFluidState(BlockPos.containing(at)).is(net.minecraft.tags.FluidTags.WATER);
            v = v.scale(wet ? 0.8 : 0.99).add(0, -0.03, 0);
            at = next;
            points.add(at);
        }
        return new Path(points, null);
    }

    /** Starts (or restarts) a player's wait for this kind for this many ticks, shown on their hotbar as the item's cooldown. */
    public static void startWait(Player player, GrenadeItem kind, int ticks) {
        if (ticks <= 0) return;
        player.getPersistentData().putLong(kind.readyAt(), player.level().getGameTime() + ticks);
        player.getCooldowns().addCooldown(kind, ticks);
    }

    /** A player who left while waiting waits out what is left when they come back. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        for (GrenadeItem kind : kinds()) {
            int left = waitLeft(player, kind);
            if (left > 0) player.getCooldowns().addCooldown(kind, left);
            else player.getPersistentData().remove(kind.readyAt());
        }
    }

    /** The client's own player is made afresh as they come back from the dead or go to another world, and what its hotbar showed is lost with the old one: it is told again. */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        show(event.getEntity());
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        show(event.getEntity());
    }

    private static void show(Player player) {
        for (GrenadeItem kind : kinds()) {
            int left = waitLeft(player, kind);
            if (left > 0) player.getCooldowns().addCooldown(kind, left);
        }
    }

    /** Dying does not end the wait: the new player is given what was left of the old one's. */
    public static void onClone(PlayerEvent.Clone event) {
        Player old = event.getOriginal(), now = event.getEntity();
        for (GrenadeItem kind : kinds()) {
            if (!old.getPersistentData().contains(kind.readyAt())) continue;
            now.getPersistentData().putLong(kind.readyAt(), old.getPersistentData().getLong(kind.readyAt()));
            int left = waitLeft(now, kind);
            if (left > 0) now.getCooldowns().addCooldown(kind, left);
        }
    }
}
