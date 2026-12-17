package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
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
 * Throwing an Arc Grenade (D453, D457): the use button held winds it up, from a tap (about six blocks on a level throw) to a
 * full second (about twenty); it leaves the hand twenty degrees above where its thrower looks, and after a throw that player
 * cannot throw another for twenty seconds. The wait is kept in the player's saved data as the game time it ends, so leaving and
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
    /** In the player's own saved data: the game time their next grenade may be thrown. */
    public static final String READY_AT = "bsp_weapons:grenade_ready_at";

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

    /** Ticks this player still waits before their next throw; 0 when they may throw. */
    public static int waitLeft(Player player) {
        long readyAt = player.getPersistentData().getLong(READY_AT), now = player.level().getGameTime();
        // a saved time further off than one wait (another server's clock, an edited save) is no wait at all
        return readyAt > now && readyAt - now <= WAIT_TICKS ? (int) (readyAt - now) : 0;
    }

    public static boolean waiting(Player player) {
        return waitLeft(player) > 0;
    }

    /**
     * The throw on letting go after this many ticks held: a grenade from the stack leaves the hand, the wait starts and the stack
     * shrinks by one. Nothing happens while the thrower waits, on a client, or for an empty or foreign stack. Returns the thrown
     * grenade, or null.
     */
    @Nullable
    public static ArcGrenadeEntity release(Player player, ItemStack stack, int heldTicks) {
        Level level = player.level();
        if (level.isClientSide || stack.isEmpty() || !stack.is(ModItems.ARC_GRENADE.get()) || waiting(player)) return null;
        ArcGrenadeEntity grenade = new ArcGrenadeEntity(level, player);
        grenade.setItem(stack.copyWithCount(1));
        Vec3 v = launchVelocity(player, wind(heldTicks));
        grenade.shoot(v.x, v.y, v.z, (float) v.length(), 0f); // the same speed the thrower's arc was drawn with
        // another mod or a server plugin may refuse it (spawn or claim protection): then nothing is thrown, used up or waited for
        if (!level.addFreshEntity(grenade)) return null;
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), com.mrgregles.bsp_weapons.registry.ModSounds.GRENADE_ARM.get(), net.minecraft.sounds.SoundSource.PLAYERS, 1f, 1f);
        startWait(player, WAIT_TICKS);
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

    /** Starts (or restarts) a player's wait for this many ticks, shown on their hotbar as the item's cooldown. */
    public static void startWait(Player player, int ticks) {
        if (ticks <= 0) return;
        player.getPersistentData().putLong(READY_AT, player.level().getGameTime() + ticks);
        player.getCooldowns().addCooldown(grenadeItem(), ticks);
    }

    private static Item grenadeItem() {
        return ModItems.ARC_GRENADE.get();
    }

    /** A player who left while waiting waits out what is left when they come back. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        int left = waitLeft(player);
        if (left > 0) player.getCooldowns().addCooldown(grenadeItem(), left);
        else player.getPersistentData().remove(READY_AT);
    }

    /** Dying does not end the wait: the new player is given what was left of the old one's. */
    public static void onClone(PlayerEvent.Clone event) {
        Player old = event.getOriginal(), now = event.getEntity();
        if (!old.getPersistentData().contains(READY_AT)) return;
        now.getPersistentData().putLong(READY_AT, old.getPersistentData().getLong(READY_AT));
        int left = waitLeft(now);
        if (left > 0) now.getCooldowns().addCooldown(grenadeItem(), left);
    }
}
