package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.GunnerPacket;
import com.mrgregles.bsp_weapons.network.TurretPosePacket;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.SiegeShellEntity;
import com.mrgregles.bsp_weapons.weapon.TurretShotEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The gun of a turret on its base, fired by hand (D702, D734, D755 to D760): where it points, how hot it is and who holds its
 * controls. The gunner only looks and pulls; the server turns the gun after their look at the turret's own speed and decides every
 * shot. With nobody at it, its base's {@link TurretMind} may point it: it then fires at its own rate, and never heats. One nobody
 * holds, cool and with nothing to shoot at, does nothing in a tick.
 */
public final class TurretGun {
    /** How far a gunner's body may be from the gun before they lose hold of it, in blocks: a little over a player's reach. */
    public static final double HOLD = 7;
    /** The same for a Siege turret, which stands out further all round. */
    public static final double SIEGE_HOLD = 8.5;
    /** The same for one who stands at a Hub, from the middle of its console. */
    public static final double HUB_HOLD = 8;
    /** Ticks without a shot before it starts to cool. */
    private static final int BREATH = 8;
    /** A client is told of a change of heat no smaller than this. */
    private static final double HEAT_STEP = 1 / 64.0;
    /** Nor of the gun turning less than this since it was last told, in radians: a held aim settles and falls silent. */
    private static final double TURN_STEP = 5e-4;
    /** Ticks between two words to the clients of a gun that turns by itself. */
    private static final int TOLD_EVERY = 3;
    /** The colour of a Turret Round in flight. */
    public static final int ROUND_COLOUR = 0xFFD08A;

    private final TurretBaseBlockEntity base;
    private TurretAim.Pose pose = TurretAim.Pose.REST, toldPose = TurretAim.Pose.REST;
    private double heat, wait, toldHeat;
    private int locked, rest;
    private boolean toldLocked, trigger;
    /** Whether the shot whose wait still runs was fired by hand: it heats the gun for as long as it takes, however short the pull was. */
    private boolean byHand;
    @Nullable
    private ServerPlayer gunner;
    /** The Hub its gunner stands at, or null when they stand at the turret itself. */
    @Nullable
    private TurretHubBlockEntity hub;
    /** What a Siege turret's held beam does, and whether it burns: on the server this tick, on a client as last heard. */
    private final SiegeBeam beam;
    private boolean burning;
    /** Whether its gunner has the turrets marked for a volley fire along, and whether it is itself one of those: it then follows the crosshair and the trigger of the one they look from. */
    private boolean volley, follows;
    /** What was last under its gunner's crosshair. */
    @Nullable
    private Vec3 point;
    // what a client was last told, and when
    private TurretAim.Pose shownFrom = TurretAim.Pose.REST;
    private long shownAt, firedAt, drawnAt, watchedAt, foundAt;
    private double shownOver = 75e6, swing;
    /** Whether it works by itself and sees nobody to shoot, and whether it sees someone: on the server as last told, on a client as last heard. */
    private boolean watching, hunting;

    TurretGun(TurretBaseBlockEntity base) {
        this.base = base;
        beam = new SiegeBeam(base);
    }

    public TurretAim.Pose pose() {
        return pose;
    }

    /** Whether a Siege turret's beam burns. */
    public boolean burning() {
        return burning;
    }

    public SiegeBeam beam() {
        return beam;
    }

    /** How hot it is, 0 to 1; while it is locked, how much of the lock is left, but a beam's heat only falls as it cools. */
    public double heat() {
        return heat;
    }

    /** Whether it has overheated and will neither turn nor fire. */
    public boolean locked() {
        return locked > 0;
    }

    @Nullable
    public UUID gunner() {
        return gunner == null ? null : gunner.getUUID();
    }

    // ---- the controls

    /** Gives {@code player}, who stands at the turret, the controls: the refusal, or null when they have them. */
    @Nullable
    Component take(ServerPlayer player) {
        return take(player, null);
    }

    /** The same, for one who stands at the Hub {@code at}, which has said that they may command it. A player who already fires a turret from there changes over, and a volley goes on. */
    @Nullable
    Component take(ServerPlayer player, @Nullable TurretHubBlockEntity at) {
        if (player instanceof FakePlayer || !base.mayUse(player)) return TurretBaseBlock.says("not_yours", base.ownerName());
        if (at != null && !Gunners.sees(player, base.getBlockPos())) return TurretHubBlock.says("too_far_to_see");
        if (base.health().wrecked()) return TurretBaseBlock.says("wrecked");
        if (base.sheet() == null) return TurretBaseBlock.says("no_build");
        if (base.stopped()) return TurretBaseBlock.says("emp_holds");
        if (base.energy().getEnergyStored() <= 0) return TurretBaseBlock.says("unpowered");
        if (base.keptIn() != null) return base.keptIn();
        if (gunner != null && gunner != player && leaves(gunner, base.sheet()) == null) return TurretBaseBlock.says("manned", gunner.getGameProfile().getName());
        TurretBaseBlockEntity was = Gunners.base(player);
        boolean over = at != null && was != null && was.gun().hub == at, goesOn = over && was.gun().volley;
        Vec3 to = goesOn ? was.gun().point : null;
        if (over) was.gun().leave(); // from one of the Hub's turrets to another: their hands are never empty
        release(null);
        if (!over) Gunners.letGo(player);
        gunner = player;
        hub = at;
        volley = goesOn;
        trigger = false;
        player.stopUsingItem();
        Gunners.took(player, base);
        if (volley) gather();
        if (at != null) face(player, to);
        GunnerPacket.send(player, base);
        return null;
    }

    /** Turns the look of one who takes it from a Hub to where its barrels point, or to what a volley they go on with is aimed at: it does not swing round to the console. */
    private void face(ServerPlayer player, @Nullable Vec3 to) {
        TurretMount mount = base.mount();
        BlockPos at = base.getBlockPos();
        TurretSpec spec = TurretItem.specOf(base.turret());
        Vec3 way = TurretAim.way(mount, pose);
        if (to != null) way = to.subtract(TurretAim.eye(base.stand(), mount, spec, TurretAim.towards(mount, to.subtract(pivot()), true, pose))).normalize();
        player.setYRot((float) -Math.toDegrees(Math.atan2(way.x, way.z)));
        player.setXRot((float) -Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, way.y)))));
        player.setYHeadRot(player.getYRot());
    }

    /** The Hub it is fired from, or null. */
    @Nullable
    public TurretHubBlockEntity hub() {
        return hub;
    }

    /** Whether it is one of the turrets that fire along with the one this player looks from. */
    public boolean follows(Player player) {
        return follows && gunner == player;
    }

    /** Whether it is fired with others at one point: the one the gunner looks from, or one that joined. */
    public boolean inVolley() {
        return gunner != null && (follows || volley);
    }

    /** Whether it only follows the one its gunner looks from. */
    boolean along() {
        return follows;
    }

    /** Whether it could fire in a volley now. */
    boolean ready() {
        TurretSheet s = base.mind().sheet();
        return inVolley() && s != null && base.standing() && !base.stopped() && !locked() && loaded(s);
    }

    /** Its gunner, at a Hub, has the marked turrets fire along, or fires this one alone: the refusal, or null. */
    @Nullable
    Component volley(ServerPlayer player, boolean on) {
        if (player != gunner || follows || hub == null) return null;
        if (on && !hub.has(TurretHubBlockEntity.VOLLEY)) return TurretHubBlock.says("no_volley");
        boolean was = volley;
        volley = on;
        if (on) gather();
        if (on && !was) hub.sound(ModSounds.HUB_VOLLEY, player);
        GunnerPacket.send(player, base);
        return null;
    }

    /** Each turret marked for a volley that can and that nobody fires joins in. */
    private void gather() {
        if (hub == null || gunner == null || !(base.getLevel() instanceof ServerLevel level)) return;
        TotemWatch.on(level, base.getBlockPos());
        for (TurretHubBlockEntity.Assigned t : hub.turrets()) {
            TurretBaseBlockEntity it = hub.volleys(t.base()) ? hub.commands(gunner, t.base()) : null;
            if (it != null && it != base) it.gun().join(level, gunner, hub);
        }
    }

    private void join(ServerLevel level, ServerPlayer player, TurretHubBlockEntity at) {
        if (gunner != null || base.health().wrecked() || base.sheet() == null || base.stopped() || base.energy().getEnergyStored() <= 0 || base.keptIn() != null) return;
        gunner = player;
        hub = at;
        follows = true;
        volley = trigger = false;
        TotemWatch.on(level, base.getBlockPos());
    }

    /** The gun whose crosshair and trigger it follows, or null when it has no more part in a volley. */
    @Nullable
    private TurretGun lead(ServerPlayer player) {
        TurretBaseBlockEntity it = Gunners.base(player);
        return it != null && it != base && it.gun().volley && it.gun().hub == hub && hub != null && hub.volleys(base.getBlockPos()) ? it.gun() : null;
    }

    /** Whoever holds the controls loses them, and is told why if there is something to tell. */
    void release(@Nullable Component why) {
        if (gunner == null) return;
        ServerPlayer player = gunner;
        if (!leave()) return; // its gunner looks from another, and goes on
        GunnerPacket.send(player, null);
        if (why != null) player.displayClientMessage(why, true);
    }

    /** Nobody fires it from here on: whether it was the one its gunner looked from. */
    private boolean leave() {
        ServerPlayer player = gunner;
        boolean along = follows;
        douse();
        gunner = null;
        hub = null;
        point = null;
        trigger = volley = follows = false;
        if (!along) Gunners.left(player.getUUID(), base);
        return !along;
    }

    /** Its beam goes out at once, and everyone is told: a machine an EMP stops has no more ticks to do it in. */
    private void douse() {
        if (!burning) return;
        burning = false;
        if (!(base.getLevel() instanceof ServerLevel level)) return;
        beam.out(level, gunner, base.sheet());
        if (!base.isRemoved() && level.isLoaded(base.getBlockPos())) TurretPosePacket.send(level, base, false);
    }

    /** The gunner's finger: only the one who holds the controls has one. */
    void trigger(ServerPlayer player, boolean down) {
        if (player == gunner && !follows) trigger = down;
    }

    /** Why this gunner cannot stay on it: an empty line for a reason they know, or null when they can. */
    @Nullable
    private Component leaves(ServerPlayer p, @Nullable TurretSheet sheet) {
        if (p.isRemoved() || p.hasDisconnected() || !p.isAlive() || p.isSpectator() || p.isShiftKeyDown() || p.level() != base.getLevel() || sheet == null) return Component.empty();
        double hold = TurretLook.siege(TurretItem.specOf(base.turret())) ? SIEGE_HOLD : HOLD;
        if (hub == null && p.getEyePosition().distanceToSqr(pivot()) > hold * hold) return TurretBaseBlock.says("too_far_off");
        if (hub != null && p.position().distanceToSqr(Vec3.atCenterOf(hub.getBlockPos())) > HUB_HOLD * HUB_HOLD) return TurretHubBlock.says("hub_too_far");
        if (base.stopped()) return TurretBaseBlock.says("emp_holds");
        if (base.energy().getEnergyStored() <= 0) return TurretBaseBlock.says("unpowered");
        if (base.keptIn() != null) return base.keptIn();
        if (hub != null && hub.commands(p, base.getBlockPos()) != base) return TurretHubBlock.says("lost");
        if (follows && lead(p) == null) return Component.empty();
        return base.mayUse(p) ? null : TurretBaseBlock.says("not_yours", base.ownerName());
    }

    private Vec3 pivot() {
        return TurretAim.pivot(base.stand(), base.mount(), TurretItem.specOf(base.turret()));
    }

    // ---- a tick on the server

    boolean idle() {
        return gunner == null && !burning && heat <= 0 && locked <= 0 && wait <= 0 && base.mind().target() == null;
    }

    /** For a test: one tick of the gun alone, without what its base uses meanwhile. */
    public void tickForTest(ServerLevel level) {
        tick(level);
    }

    void tick(ServerLevel level) {
        TurretSheet sheet = gunner == null ? null : base.sheet();
        ServerPlayer player = gunner;
        if (gunner != null) {
            Component why = leaves(player, sheet);
            if (why != null) {
                release(why.getString().isEmpty() ? null : why);
                base.setChanged();
                player = null;
            }
        }
        if (player != null && !follows) {
            TurretSpec spec = TurretItem.specOf(base.turret());
            Vec3 eye = TurretAim.eye(level, base, spec, pose);
            point = TurretLook.beams(spec) ? TurretAim.sighted(level, eye, player.getLookAngle(), sheet.get(Stat.RANGE), base.getBlockPos(), base.mount(), player)
                    : TurretAim.sighted(level, eye, player.getLookAngle(), base.getBlockPos(), base.mount(), player);
            if (volley && !hub.has(TurretHubBlockEntity.VOLLEY)) volley(player, false);
            if (volley && level.getGameTime() % 10 == 0) gather();
        }
        TurretGun lead = player == null || !follows ? this : lead(player);
        TurretSheet held = TurretLook.beams(TurretItem.specOf(base.turret())) ? base.sheet() : null; // a beam's, with somebody at it or not
        boolean fired = false, firing = false, alone = false, burns = false, burnt = burning;
        wait = Math.max(-1, wait - 1); // while it is locked too
        if (locked > 0) {
            locked--;
            heat = held != null ? cooled(held) : (double) locked / WeaponsConfig.TURRET_LOCK_TICKS.get();
        } else if (player != null) {
            TurretSpec spec = TurretItem.specOf(base.turret());
            boolean lobs = TurretLook.lobs(spec);
            if (lobs && base.raised()) lay(player.getLookAngle(), sheet);
            else if (lead.point != null && base.raised()) aim(lead.point, spec, sheet);
            if (lead.trigger && base.raised() && (held == null ? loaded(sheet) : sustains(sheet)) && (follows ? bears(level, lead.point, spec, sheet) : hub == null || Gunners.rested(player, base))) {
                burns = held != null;
                firing = !lobs; // what slows a shell gun is its reload: it does not heat, and is no faster by hand
                if (!burns && wait <= 0) {
                    if (lobs) lob(level, player, spec, sheet);
                    else fire(level, player, spec, sheet);
                    fired = true;
                    byHand = !lobs;
                    wait += 20 / Math.max(0.05, sheet.get(Stat.FIRE_RATE) * (lobs ? 1 : WeaponsConfig.TURRET_HAND_RATE.get()));
                    if (hub != null && !follows) Gunners.fired(player, base, wait);
                }
            } else wait = Math.max(0, wait); // what a wait was rounded up by counts only from one shot of a burst to the next
        } else if (base.mind().target() != null && (sheet = base.mind().sheet()) != null) {
            alone = true;
            TurretSpec spec = TurretItem.specOf(base.turret());
            if (follow(level, spec, sheet)) {
                if (wait <= 0) {
                    fire(level, null, spec, sheet);
                    fired = true;
                    byHand = false;
                    wait += 20 / Math.max(0.05, sheet.get(Stat.FIRE_RATE));
                }
            } else wait = Math.max(0, wait);
        }
        if (burns) {
            burning = true;
            beam.burn(level, player, TurretItem.specOf(base.turret()), held, pose);
            base.energy().spend(held.energy());
            heat += 1 / (20 * Math.max(0.05, held.get(Stat.HEAT_CAP)));
            if (heat >= 1 - 1e-9) {
                heat = 1;
                locked = WeaponsConfig.TURRET_LOCK_TICKS.get();
                beam.out(level, player, held);
                burning = false;
                base.health().overheat(level);
            }
        } else if (burning) {
            beam.out(level, player, held);
            burning = false;
        }
        if (held != null) byHand = false;
        else if (locked > 0 || !firing && wait <= 0) byHand = false;
        else if (firing || byHand) {
            firing = true;
            heat += 1.0 / WeaponsConfig.TURRET_HEAT_TICKS.get();
            if (heat >= 1 - 1e-9) {
                heat = 1;
                locked = WeaponsConfig.TURRET_LOCK_TICKS.get();
                base.health().overheat(level);
            }
        }
        rest = firing ? 0 : rest + 1;
        if (!firing && locked <= 0 && rest > BREATH) heat = held != null ? cooled(held) : Math.max(0, heat - 1.0 / WeaponsConfig.TURRET_COOL_TICKS.get());
        boolean turned = Math.abs(TurretAim.around(pose.turn() - toldPose.turn())) + Math.abs(pose.up() - toldPose.up()) > TURN_STEP;
        if (fired || burnt != burning || turned && (!alone || level.getGameTime() % TOLD_EVERY == 0) || Math.abs(heat - toldHeat) >= HEAT_STEP || heat == 0 && toldHeat != 0 || toldLocked != locked > 0) {
            toldPose = pose;
            toldHeat = heat;
            toldLocked = locked > 0;
            TurretPosePacket.send(level, base, fired);
        }
        if (player != null && !follows && (fired || level.getGameTime() % 10 == 0)) GunnerPacket.send(player, base);
        if (gunner == null && heat <= 0 && !alone) base.setChanged();
    }

    /** Told by its {@link TurretMind} once a tick what it is doing by itself; the clients hear only of a change. */
    void doing(ServerLevel level, boolean watching, boolean hunting) {
        if (this.watching == watching && this.hunting == hunting) return;
        this.watching = watching;
        this.hunting = hunting;
        TurretPosePacket.send(level, base, false);
    }

    /** Whether it works by itself and sees nobody to shoot: its head sweeps. */
    public boolean watching() {
        return watching;
    }

    /** Whether it works by itself and has someone to shoot. */
    public boolean hunting() {
        return hunting;
    }

    /** Turns it by itself towards where its target will be, no faster than it can: whether it is on it and loaded. */
    private boolean follow(ServerLevel level, TurretSpec spec, TurretSheet sheet) {
        TurretMount mount = base.mount();
        Vec3 pivot = TurretAim.pivot(base.stand(), mount, spec), mark = base.mind().mark(speed(spec));
        if (mark == null) return false;
        pose = TurretAim.step(pose, TurretAim.towards(mount, mark.subtract(pivot), sheet.fullCircle(), pose), Math.toRadians(sheet.get(Stat.TURN_RATE)) / 20, sheet.fullCircle());
        return loaded(sheet) && base.mind().on(pivot, TurretAim.way(mount, pose), mark);
    }

    private static boolean rounds(TurretSpec spec) {
        PartSpec barrel = spec.part(PartKind.TURRET_BARREL);
        PartType type = barrel == null ? null : WeaponData.partType(barrel.type());
        return type != null && type.turret() != null && type.turret().rounds() > 0;
    }

    /** How far its shot flies in a tick. */
    private static double speed(TurretSpec spec) {
        return rounds(spec) ? WeaponsConfig.SLUG_SPEED.get() : WeaponsConfig.BOLT_SPEED.get();
    }

    /** Turns a Siege turret's barrels the way its gunner looks, no faster than it can and no further up or down than they tip. */
    private void lay(Vec3 look, TurretSheet sheet) {
        pose = ShellPath.held(TurretAim.step(pose, ShellPath.held(TurretAim.towards(base.mount(), look, true, pose)), Math.toRadians(sheet.get(Stat.TURN_RATE)) / 20, true));
    }

    /** A shell from each of its barrels, side by side. */
    private void lob(ServerLevel level, ServerPlayer player, TurretSpec spec, TurretSheet sheet) {
        TurretMount mount = base.mount();
        double speed = ShellPath.speed(sheet.get(Stat.RANGE)), spread = Math.toRadians(sheet.get(Stat.SPREAD));
        double damage = sheet.get(Stat.DAMAGE) * Firing.damagePower(player) * Firing.weaknessShare(player);
        for (org.joml.Vector3f m : TurretLook.mouths(spec)) {
            Vec3 root = TurretAim.place(base.stand(), mount, spec, pose, m.x, m.y, 0), mouth = TurretAim.place(base.stand(), mount, spec, pose, m.x, m.y, m.z), way = TurretAim.way(mount, pose);
            if (spread > 0) way = way.add((level.random.nextDouble() - 0.5) * spread, (level.random.nextDouble() - 0.5) * spread, (level.random.nextDouble() - 0.5) * spread).normalize();
            SiegeShellEntity shell = new SiegeShellEntity(level, player, damage, sheet.get(Stat.DAMAGE), sheet.get(Stat.BLAST_RADIUS));
            var wall = FieldOfFire.first(level, root, mouth, base.getBlockPos(), base.getBlockPos()); // no barrel reaches through a wall
            Vec3 from = wall == null ? mouth : wall.getLocation().subtract(way.scale(0.1));
            shell.moveTo(from.x, from.y, from.z);
            shell.fly(ShellPath.thrown(way, speed));
            level.addFreshEntity(shell);
            if (wall != null) shell.burst(from);
        }
        base.energy().spend(sheet.energy());
        base.spendRounds(sheet.rounds());
    }

    /** Turns the gun towards what is under its gunner's crosshair, no faster than it can. */
    private void aim(Vec3 under, TurretSpec spec, TurretSheet sheet) {
        TurretMount mount = base.mount();
        TurretAim.Pose want = TurretAim.towards(mount, under.subtract(TurretAim.pivot(base.stand(), mount, spec)), sheet.fullCircle(), pose);
        if (TurretLook.siege(spec)) want = ShellPath.held(want);
        pose = TurretAim.step(pose, want, Math.toRadians(sheet.get(Stat.TURN_RATE)) / 20, sheet.fullCircle());
    }

    /** Whether a turret that fires along would hit the point: it is on it, it shoots that far and no wall is between. */
    private boolean bears(ServerLevel level, @Nullable Vec3 at, TurretSpec spec, TurretSheet sheet) {
        if (at == null) return false;
        TurretMount mount = base.mount();
        Vec3 pivot = TurretAim.pivot(base.stand(), mount, spec), to = at.subtract(pivot);
        double far = to.length();
        if (far > sheet.get(Stat.RANGE) + 0.5 || TurretAim.way(mount, pose).dot(to.normalize()) < Math.cos(Math.atan(0.25 / Math.max(0.5, far)) + Math.toRadians(0.3))) return false;
        var wall = FieldOfFire.first(level, pivot, at, base.getBlockPos(), base.getBlockPos().relative(mount.facing()));
        return wall == null || wall.getLocation().distanceToSqr(at) < 0.75 * 0.75;
    }

    /** A beam's heat after one more tick of cooling. */
    private double cooled(TurretSheet sheet) {
        return Math.max(0, heat - 1 / (20 * Math.max(0.05, sheet.get(Stat.RECHARGE))));
    }

    /** Whether there is charge for the beam: to go on burning a tick's, to be lit a second's, so that one on too thin a cable does not flicker. */
    private boolean sustains(TurretSheet sheet) {
        int charge = base.energy().getEnergyStored();
        return charge > 0 && charge >= (burning ? sheet.energy() : Math.min(base.energy().getMaxEnergyStored(), sheet.energy() * 20));
    }

    /** Whether the base holds enough for every barrel to fire once. */
    boolean loaded(TurretSheet sheet) {
        int charge = base.energy().getEnergyStored();
        return charge > 0 && charge >= sheet.energy() && base.roundsLeft() >= sheet.rounds();
    }

    /** One volley, a gunner's or, with none, the turret's own. */
    private void fire(ServerLevel level, @Nullable ServerPlayer player, TurretSpec spec, TurretSheet sheet) {
        TurretMount mount = base.mount();
        BlockPos at = base.getBlockPos();
        PartSpec barrel = spec.part(PartKind.TURRET_BARREL);
        PartType type = barrel == null ? null : WeaponData.partType(barrel.type());
        if (type == null || type.turret() == null) return;
        boolean rounds = rounds(spec), heavy = spec.part(PartKind.BORE) != null;
        int pellets = type.turret().pellets(), guns = Math.max(1, sheet.barrels());
        Vec3 pivot = TurretAim.pivot(base.stand(), mount, spec), ahead = TurretAim.way(mount, pose), mark;
        LivingEntity target = player == null ? base.mind().target() : null;
        if (player != null) mark = TurretAim.sighted(level, pivot, ahead, at, mount, player);
        else mark = pivot.add(ahead.scale(target == null ? sheet.get(Stat.RANGE) : Math.max(2, target.getBoundingBox().getCenter().distanceTo(pivot))));
        double spread = Math.toRadians(sheet.get(Stat.SPREAD));
        List<TurretShotEntity.Barrel> barrels = new ArrayList<>();
        for (int i = 0; i < guns; i++) {
            float x = guns == 1 ? 0 : (i == 0 ? -1 : 1) * TurretLook.apart(spec);
            Vec3 root = TurretAim.place(base.stand(), mount, spec, pose, x, 0, 0), way = mark.subtract(root).normalize();
            if (pellets == 1 && spread > 0) way = way.add((level.random.nextDouble() - 0.5) * spread, (level.random.nextDouble() - 0.5) * spread, (level.random.nextDouble() - 0.5) * spread).normalize();
            barrels.add(new TurretShotEntity.Barrel(root.subtract(pivot), way, level.random.nextFloat() * Mth.PI));
        }
        double damage = sheet.get(Stat.DAMAGE);
        if (player != null) damage *= Firing.damagePower(player) * Firing.weaknessShare(player); // it counts as their weapon (D709); the turret's own has none of its owner's powers
        TurretShotEntity shot = new TurretShotEntity(level, player, at, mount.facing(), pivot, barrels, pellets, spread / 2, damage, sheet.get(Stat.PIERCING), sheet.get(Stat.RANGE),
                rounds ? ROUND_COLOUR : TurretItem.glowOf(base.turret()), heavy, speed(spec), ahead);
        if (hub != null) shot.fromHub(hub.getBlockPos(), inVolley() ? e -> e instanceof Player p && !TotemWatch.allows(level, at, p) : e -> false);
        if (player == null) shot.byItself(base.owner(), base.ownerName(), base.mind().spares(level), target);
        level.addFreshEntity(shot);
        if (hub != null && !follows) hub.fired();
        base.energy().spend(sheet.energy());
        base.spendRounds(sheet.rounds());
    }

    // ---- what a client draws

    /** On a client: the server's word on where it points, how hot it is and what it does by itself. */
    public void told(TurretPosePacket p) {
        shownFrom = shown();
        long now = System.nanoTime(), gap = now - shownAt;
        shownOver = shownAt == 0 || gap > 3e8 ? 75e6 : Mth.clamp(gap + 25e6, 75e6, 2e8); // one that turns by itself is spoken of less often
        shownAt = now;
        pose = p.pose();
        heat = p.heat();
        locked = p.locked() ? 1 : 0;
        if (p.fired()) firedAt = now;
        burning = p.burning();
        heard(p.watching(), p.hunting());
    }

    /** On a client: what it does by itself, by a packet or with its chunk. */
    void heard(boolean watching, boolean hunting) {
        if (watching && !this.watching) watchedAt = System.nanoTime();
        this.watching = watching;
        this.hunting = hunting;
    }

    /** On a client: whether it was drawn in full the last time it was drawn. */
    public boolean drawnInFull = true;

    /** Seconds it keeps still after its last target before its head begins to sweep, takes to fall into the swing, and to leave it: at once for a target, slower for anything else. */
    private static final double PAUSE = 2, INTO = 1.5, SNAP = 0.15, OUT = 0.8;

    /** Where a client draws its head: where the server has it, or sweeping while it watches. {@code seconds} is the world's clock. */
    public TurretAim.Pose drawn(double seconds) {
        long now = System.nanoTime();
        double dt = drawnAt == 0 ? 10 : (now - drawnAt) / 1e9;
        drawnAt = now;
        TurretAim.Pose at = shown();
        if (!watching) swing = Math.max(0, swing - dt / (hunting ? SNAP : OUT));
        else if (watchedAt == 0 || now - watchedAt > PAUSE * 1e9) swing = Math.min(1, swing + dt / INTO);
        return swing <= 0 ? at : at.lerp(TurretSweep.at(seconds, Math.floorMod(base.getBlockPos().hashCode() * 31, 97) / 97.0), TurretSweep.ease(swing));
    }

    /** Where it is drawn: on its way to where it was last told to be, over a little more than the tick until the next word. */
    public TurretAim.Pose shown() {
        return shownAt == 0 ? pose : shownFrom.lerp(pose, Math.min(1, (System.nanoTime() - shownAt) / shownOver));
    }

    /** Seconds since its last shot as this client saw it; many when it has seen none. */
    public double sinceFired() {
        return firedAt == 0 ? 60 : (System.nanoTime() - firedAt) / 1e9;
    }

    // ---- saving

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putDouble("Turn", pose.turn());
        t.putDouble("Up", pose.up());
        t.putDouble("Heat", heat);
        t.putInt("Locked", locked);
        return t;
    }

    void load(CompoundTag t) {
        double turn = t.getDouble("Turn"), up = t.getDouble("Up"), h = t.getDouble("Heat");
        pose = Double.isFinite(turn) && Double.isFinite(up) ? new TurretAim.Pose(TurretAim.around(turn), Mth.clamp(up, TurretAim.LOWEST, TurretAim.HIGHEST)) : TurretAim.Pose.REST;
        heat = Double.isFinite(h) ? Mth.clamp(h, 0, 1) : 0;
        locked = Mth.clamp(t.getInt("Locked"), 0, 20 * 600);
    }

    /** Its base was turned under it: the barrels point where they did, as nearly as they can, and swing from there at their own speed. */
    void turned(ServerLevel level, TurretMount was) {
        TurretSheet sheet = base.mind().sheet();
        if (sheet == null) return;
        pose = toldPose = TurretAim.towards(base.mount(), TurretAim.way(was, pose), sheet.fullCircle(), pose);
        TurretPosePacket.send(level, base, false);
    }

    /** Another turret stands here: it points ahead. What heat the base holds it keeps, and the wait for its next shot, so that neither is cut short by lifting a turret off. */
    void rest() {
        pose = toldPose = TurretAim.Pose.REST;
    }
}
