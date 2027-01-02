package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * What makes a turret work by itself, on its base (WP-18h): the AI block it is joined to, and whom that block's orders have it
 * shoot. It looks about once a second, each turret in its own tick; of those it may shoot, can reach and can see it takes the one
 * with the least health (D764), and leads a moving one. While someone is at the turret's controls it waits. Nothing of it is saved.
 */
public final class TurretMind {
    /** Ticks between two looks, until a look after a target is lost, between two looks along the line to a target, and until the link is searched again unasked. */
    private static final int LOOK = 20, AGAIN = 5, LINE = 5, SEARCH = 100;
    /** The most mobs a look follows a line of sight to; those it had none to are passed over until all have had their turn. Players are always looked at. */
    private static final int LINES = 16;
    /** The fastest a target is led, in blocks a tick. */
    private static final double FASTEST = 1.5;

    private final TurretBaseBlockEntity base;
    @Nullable
    private TurretLink.Found link;
    private int changes = -1;
    private long search, look, line;
    @Nullable
    private LivingEntity target;
    private Vec3 was = Vec3.ZERO, going = Vec3.ZERO;
    private boolean high;
    private final Set<Integer> hidden = new HashSet<>();
    // the turret's figures, worked out once for as long as it stands
    private ItemStack known = ItemStack.EMPTY;
    @Nullable
    private TurretSheet sheet;
    private long sheetUntil;
    @Nullable
    private FieldOfFire field;

    TurretMind(TurretBaseBlockEntity base) {
        this.base = base;
    }

    // ---- the link

    /** The AI block this turret answers to, or null. Asked on the server. */
    @Nullable
    public TurretAiBlockEntity ai() {
        return link != null && base.getLevel() instanceof ServerLevel level && level.isLoaded(link.ai()) && level.getBlockEntity(link.ai()) instanceof TurretAiBlockEntity ai
                && base.getBlockPos().equals(ai.runs()) ? ai : null;
    }

    /** The cables between them, from the base on; none for a base mounted on its AI block. */
    public List<BlockPos> cables() {
        return link == null ? List.of() : link.cables();
    }

    private void join(ServerLevel level, long now) {
        changes = TurretLink.changes(level);
        search = now + SEARCH + Math.floorMod(base.getBlockPos().hashCode(), 20);
        BlockPos at = base.getBlockPos();
        TurretLink.Found found = null;
        for (TurretLink.Found f : TurretLink.find(level, at, base.mount().facing())) {
            if (level.getBlockEntity(f.ai()) instanceof TurretAiBlockEntity ai && ai.claim(base)) {
                found = f;
                break;
            }
        }
        if (link != null && (found == null || !found.ai().equals(link.ai())) && level.isLoaded(link.ai()) && level.getBlockEntity(link.ai()) instanceof TurretAiBlockEntity old) old.letGo(at);
        if (!Objects.equals(link == null ? null : link.ai(), found == null ? null : found.ai())) TurretLink.joined(level);
        link = found;
        if (found == null && !base.gun().inVolley()) TotemWatch.off(level, at);
        else TotemWatch.on(level, at);
    }

    /** The base is gone, or was unloaded. */
    void gone(ServerLevel level) {
        TotemWatch.off(level, base.getBlockPos());
        link = null;
        target = null;
        changes = -1;
    }

    // ---- whether it can

    /** The figures of the turret standing here, or null. */
    @Nullable
    TurretSheet sheet() {
        long now = base.getLevel() == null ? 0 : base.getLevel().getGameTime();
        if (base.turret() != known || now >= sheetUntil || now + 1000 < sheetUntil) {
            known = base.turret();
            sheet = base.sheet();
            sheetUntil = now + 100;
            field = null;
        }
        return sheet;
    }

    /** Whether it would shoot now if it saw someone to shoot: standing, powered, loaded, joined to an AI block, and neither held by an EMP. */
    public boolean ready() {
        TurretSheet s = sheet();
        TurretAiBlockEntity ai = ai();
        return s != null && ai != null && base.standing() && !base.stopped() && !EmpStops.stopped(base.getLevel(), ai.getBlockPos()) && !base.gun().locked() && base.gun().loaded(s);
    }

    // ---- a tick on the server

    void tick(ServerLevel level) {
        boolean ready = look(level);
        base.gun().doing(level, ready && target == null, ready && target != null);
    }

    /** Whether it can shoot now, with whom it would shoot in {@link #target}. */
    private boolean look(ServerLevel level) {
        long now = level.getGameTime();
        if (changes != TurretLink.changes(level) || now >= search || now + 1000 < search) join(level, now);
        if (link == null || base.turret().isEmpty() || base.gun().gunner() != null || !ready() || base.held() || !base.raised()) {
            target = null;
            return false;
        }
        if (target != null) {
            Vec3 at = target.position();
            going = going.scale(0.5).add(at.subtract(was).scale(0.5));
            was = at;
            boolean lined = now >= line || now + 1000 < line;
            if (lined) line = now + LINE;
            if (!fits(level, target) || lined && !sees(level, target)) {
                target = null;
                look = Math.min(look, now + AGAIN);
            }
        }
        if (now < look && now + 1000 >= look) return true;
        look = look == 0 ? now + 1 + Math.floorMod(base.getBlockPos().hashCode(), LOOK) : now + LOOK;
        LivingEntity then = find(level);
        if (then == target) return true;
        target = then;
        line = now + LINE;
        if (then != null) {
            was = then.position();
            going = Vec3.ZERO;
        }
        return true;
    }

    /** How far it looks for someone to shoot, in blocks; 0 without a turret. */
    public double sight() {
        return sheet() == null ? 0 : field().range();
    }

    /** Whether by itself it could shoot anyone within {@code round} of a spot this far off: a Siege turret sees less far than it shoots, and shoots nobody close to it. */
    public boolean covers(double far, double round) {
        return far <= sight() + round && !(siege() && far + round < nearest());
    }

    private boolean siege() {
        return TurretLook.siege(TurretItem.specOf(base.turret()));
    }

    private FieldOfFire field() {
        TurretSheet s = sheet();
        TurretMount mount = base.mount();
        if (field == null || !field.mount().equals(mount)) field = FieldOfFire.of(base.getBlockPos(), base.stand(), mount, TurretItem.specOf(base.turret()), s);
        if (siege()) field = field.within(WeaponsConfig.SIEGE_SIGHT.get() + (TurretItem.specOf(base.turret()).part(PartKind.SENSOR) == null ? 0 : WeaponsConfig.SIEGE_SIGHT_MORE.get()));
        return field;
    }

    /** A Siege turret shoots by itself at nobody nearer than this (D903). */
    private static double nearest() {
        return WeaponsConfig.SIEGE_NEAREST.get();
    }

    /** What costs little to ask: alive, here, in reach, not hidden from it, and one its orders have it shoot. */
    private boolean fits(ServerLevel level, LivingEntity who) {
        FieldOfFire field = field();
        Vec3 way = middle(who).subtract(field.eye());
        TurretAiBlockEntity ai = ai();
        return ai != null && who.isAlive() && !who.isRemoved() && who.level() == level && who.isAttackable() && way.lengthSqr() <= field.range() * field.range() && !(siege() && way.lengthSqr() < nearest() * nearest())
                && !(who instanceof Player p && TurretSight.hidden(p, way.length())) && ai.orders().shoots(level.getServer(), who, base.owner(), ai.owner());
    }

    /** What costs more: a clear line to its middle or its eyes, and for a player whether they may be fought here and whether a totem's rule keeps this turret from it. */
    private boolean sees(ServerLevel level, LivingEntity who) {
        FieldOfFire field = field();
        high = !field.hits(level, middle(who));
        if (high && !field.hits(level, who.getEyePosition())) return false;
        if (siege() && !base.gun().gets(level, high ? who.getEyePosition() : middle(who))) return false;
        return !(who instanceof Player p) || mayFight(level, base.getBlockPos(), p, base.owner()) && TotemWatch.allows(level, base.getBlockPos(), p);
    }

    /** Whether an AI turret at {@code from} may hurt this player where they stand: the server's own switch, and Region Guard at both ends, asked for its owner where they are here. */
    public static boolean mayFight(ServerLevel level, BlockPos from, Player victim, @Nullable UUID owner) {
        return level.getServer().isPvpAllowed() && RegionGuard.pvpAllowed(level, from, victim.blockPosition(), owner == null ? null : level.getServer().getPlayerList().getPlayer(owner));
    }

    @Nullable
    private LivingEntity find(ServerLevel level) {
        FieldOfFire field = field();
        List<LivingEntity> near = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, new AABB(field.eye(), field.eye()).inflate(field.range()), e -> fits(level, e)));
        near.sort(Comparator.<LivingEntity>comparingDouble(e -> e.getHealth() + e.getAbsorptionAmount()).thenComparingDouble(e -> e.distanceToSqr(field.eye())));
        int lines = LINES;
        for (LivingEntity e : near) {
            boolean player = e instanceof Player;
            if (!player && (lines <= 0 || hidden.contains(e.getId()))) continue;
            if (sees(level, e)) return e;
            if (player) continue;
            hidden.add(e.getId());
            lines--;
        }
        if (lines > 0) hidden.clear();
        return null;
    }

    /** Whether anyone it would shoot is within {@code range} of there, seen or not: what a hidden base opens for (D865, D867). Not for anyone too near for a Siege turret to shoot (D928). */
    boolean senses(ServerLevel level, Vec3 from, double range) {
        TurretAiBlockEntity ai = ai();
        if (ai == null || base.turret().isEmpty() || base.held() || !ready()) return false;
        return !level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from).inflate(range), e -> {
            double far = middle(e).distanceTo(from);
            return far <= range && !(siege() && middle(e).distanceTo(field().eye()) < nearest()) && e.isAlive() && e.isAttackable() && !(e instanceof Player p && TurretSight.hidden(p, far)) && ai.orders().shoots(level.getServer(), e, base.owner(), ai.owner())
                    && !(e instanceof Player p && !(mayFight(level, base.getBlockPos(), p, base.owner()) && TotemWatch.allows(level, base.getBlockPos(), p)));
        }).isEmpty();
    }

    private static Vec3 middle(Entity who) {
        return who.getBoundingBox().getCenter();
    }

    // ---- what the gun asks

    @Nullable
    public LivingEntity target() {
        return target;
    }

    /** Where to point to hit the target as it goes on moving, or null with none. */
    @Nullable
    Vec3 mark(double speed) {
        Vec3 eye = field().eye();
        return mark(at -> eye.distanceTo(at) / Math.max(0.1, speed), true);
    }

    /** The same by how many ticks its shot takes to a point. {@code rises}: whether it is led up and down too, which one that jumps is not over a long flight. */
    @Nullable
    Vec3 mark(ToDoubleFunction<Vec3> ticks, boolean rises) {
        if (target == null) return null;
        Vec3 at = high ? target.getEyePosition() : middle(target), on = going.lengthSqr() > FASTEST * FASTEST ? going.normalize().scale(FASTEST) : going;
        if (!rises) on = new Vec3(on.x, 0, on.z);
        Vec3 to = at;
        for (int i = 0; i < 2; i++) to = at.add(on.scale(ticks.applyAsDouble(to)));
        return to;
    }

    /** Whether a gun pointing {@code way} from {@code pivot} is on {@code mark} closely enough to hit what it aims at. */
    boolean on(Vec3 pivot, Vec3 way, Vec3 mark) {
        if (target == null) return false;
        Vec3 to = mark.subtract(pivot);
        double far = Math.max(0.5, to.length()), off = Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(way))));
        return off <= Math.atan(target.getBbWidth() * 0.3 / far) + Math.toRadians(0.3);
    }

    /** Whom the shot it fires now passes by, unharmed: everyone its orders spare, and whoever a totem's rule keeps it from. */
    Predicate<Entity> spares(ServerLevel level) {
        TurretAiBlockEntity ai = ai();
        TurretOrders orders = ai == null ? new TurretOrders() : ai.orders();
        BlockPos at = base.getBlockPos();
        UUID mine = base.owner(), its = ai == null ? null : ai.owner();
        return e -> !(e instanceof LivingEntity living) || !orders.shoots(level.getServer(), living, mine, its) || e instanceof Player p && !TotemWatch.allows(level, at, p);
    }
}
