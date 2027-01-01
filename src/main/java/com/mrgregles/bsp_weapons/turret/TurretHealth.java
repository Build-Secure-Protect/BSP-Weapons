package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.TurretHealthPacket;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.parts.Stat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * What a turret on its base can take (D707, D725, D776 to D782). The damage done is the turret's own: it is a share of its whole,
 * kept in the item, so lifting it off mends nothing. A shield takes a hit before the turret does, all round or only before the
 * barrels, whose middle is open; it fills again from the base's power once nothing has hit the turret for a while, and is down
 * without power, after an EMP and on a turret just set. At nothing the turret is a wreck: it does nothing until it is repaired.
 */
public final class TurretHealth {
    /** The shield's distance from the gun's pivot, in blocks, and the cosine of the half angle a barrel shield covers. */
    public static final double SHELL = 18.5 / 16;
    private static final double COVERS = Math.cos(Math.PI / 4);
    /** The barrel shield's tiles: how far off the middle one lies, and its size, in pixels. */
    private static final double TILE_AT = 17, TILE = 3.5;
    /** Ticks between two steps of a filling shield. */
    private static final int STEP = 10;
    /** Nothing has hit it for longer than anything here asks. */
    private static final long LONG = 72000;

    private final TurretBaseBlockEntity base;
    private double shield;
    private long hitAt = -LONG;
    // a client's: when the last hit it heard of met the shield, and when the shield broke, by the nanosecond clock; and where, from the pivot
    private long metAt, brokeAt;
    private Vec3 met = new Vec3(0, 0, 1);

    TurretHealth(TurretBaseBlockEntity base) {
        this.base = base;
    }

    /** What is left of the turret, 0 to 1. */
    public double left() {
        return 1 - TurretItem.hurtOf(base.turret());
    }

    /** Whether what stands here is a wreck: out of health, or of a build this server no longer knows. */
    public boolean wrecked() {
        return !base.turret().isEmpty() && (left() <= 0 || base.mind().sheet() == null); // asked many times a tick: the build is read once in a while, not each time
    }

    /** The shield's health as it is. */
    public double shield() {
        return shield;
    }

    private long now() {
        return base.getLevel() == null ? 0 : base.getLevel().getGameTime();
    }

    /** Ticks since something last hit it. */
    public long calm() {
        settle();
        long since = now() - hitAt;
        return since < 0 ? LONG : Math.min(LONG, since);
    }

    /** Ticks until it may be repaired or lifted off (D776, D787); 0 when it may. */
    public int fight() {
        return (int) Math.max(0, WeaponsConfig.TURRET_FIGHT_TICKS.get() - calm());
    }

    // ---- being hit

    /** A hit of {@code amount} before armour, which came along {@code way} to {@code at}; a {@code wide} one, a blast, does not slip through the shield's open tile. Whoever dealt it has been asked about already ({@link TurretHits}). */
    void hit(ServerLevel level, double amount, Vec3 at, Vec3 way, boolean wide) {
        TurretSheet s = base.mind().sheet();
        if (s == null || wrecked() || !(amount > 0) || Double.isInfinite(amount)) return;
        settle();
        hitAt = now();
        TurretSpec spec = TurretItem.specOf(base.turret());
        Vec3 on = crossing(at.subtract(middle(spec)), way, TurretLook.siege(spec) ? (s.shieldArc() < 360 ? SiegeLook.FRONT : SiegeLook.ROUND) / 16 : SHELL);
        int told = TurretHealthPacket.HURT;
        double open = base.open();
        base.struck();
        if (open >= 1 && shield > 0 && covers(s, on, wide)) {
            double took = Math.min(shield, amount);
            shield -= took;
            amount -= took;
            if (shield < 1e-6) shield = 0;
            told = shield > 0 ? TurretHealthPacket.MET : TurretHealthPacket.BROKE;
            ModSounds.play(level, base.getBlockPos(), shield > 0 ? ModSounds.TURRET_SHIELD_HIT : ModSounds.TURRET_SHIELD_BREAK);
        }
        if (amount > 1e-9) {
            hurt(level, s.afterArmour(amount) * open / Math.max(1, s.get(Stat.HEALTH)));
            if (wrecked()) return;
            if (told == TurretHealthPacket.HURT && !base.mute()) ModSounds.play(level, base.getBlockPos(), ModSounds.TURRET_HIT);
        }
        base.setChanged();
        TurretHealthPacket.send(level, base, told, on);
    }

    private void hurt(ServerLevel level, double share) {
        double then = TurretItem.hurtOf(base.turret()) + share;
        TurretItem.setHurt(base.turret(), then >= 1 - 1e-9 ? 1 : then);
        base.setChanged();
        if (!wrecked()) return;
        shield = 0;
        base.wrecked();
        Vec3 at = base.stand().add(Vec3.atLowerCornerOf(base.mount().facing().getNormal()));
        ModSounds.play(level, base.getBlockPos(), ModSounds.TURRET_WRECK);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 24, 0.4, 0.4, 0.4, 0.02);
    }

    /** An overheat by hand costs a share of the whole (D734), and never the last of it. */
    void overheat(ServerLevel level) {
        TurretSheet s = base.mind().sheet();
        if (s == null || wrecked()) return;
        double hurt = TurretItem.hurtOf(base.turret()), most = 1 - 1 / Math.max(1, s.get(Stat.HEALTH));
        if (hurt >= most) return;
        TurretItem.setHurt(base.turret(), Math.min(most, hurt + WeaponsConfig.TURRET_OVERHEAT_SHARE.get()));
        base.setChanged();
        TurretHealthPacket.send(level, base, TurretHealthPacket.QUIET, Vec3.ZERO);
    }

    /** One ingot's worth mended. Ask first ({@link #fight}). */
    void mend() {
        double left = TurretItem.hurtOf(base.turret()) - WeaponsConfig.TURRET_REPAIR_SHARE.get();
        TurretItem.setHurt(base.turret(), left < 1e-9 ? 0 : left);
        base.setChanged();
    }

    /** What the shell of its shield lies about: the gun's pivot, or for a Siege turret the middle of the machine, or a place before the gun for the shield its barrels wear. */
    private Vec3 middle(TurretSpec spec) {
        if (!TurretLook.siege(spec)) return TurretAim.pivot(base.stand(), base.mount(), spec);
        PartSpec worn = spec.part(PartKind.SHIELD);
        return worn != null && TurretLook.front(worn) ? TurretAim.place(base.stand(), base.mount(), spec, base.gun().pose(), 0, 0, SiegeLook.dome(spec)) : base.stand().add(0, SiegeLook.MIDDLE / 16 - 0.5, 0);
    }

    /** As below, through the shell of a small turret. */
    static Vec3 crossing(Vec3 at, Vec3 way) {
        return crossing(at, way, SHELL);
    }

    /** Where a line that ends at {@code at} going {@code way} came in through the shell round the pivot, as a direction from it; one that began inside it counts from where it was last outside. */
    static Vec3 crossing(Vec3 at, Vec3 way, double radius) {
        Vec3 w = way.lengthSqr() < 1e-12 ? at.scale(-1).normalize() : way.normalize();
        double b = at.dot(w), c = at.lengthSqr() - radius * radius, d = b * b - c;
        Vec3 on = d < 0 ? at.subtract(w.scale(b)) : at.add(w.scale(-b - Math.sqrt(d)));
        return on.lengthSqr() < 1e-12 ? w.scale(-1) : on.normalize();
    }

    /** Whether the shield stands where a hit came in ({@code on}, a direction from the pivot): all round, or for a barrel shield before the barrels as they point, but for the open tile in its middle (D782). */
    private boolean covers(TurretSheet s, Vec3 on, boolean wide) {
        if (s.shieldArc() <= 0) return false;
        if (s.shieldArc() >= 360) return true;
        TurretMount mount = base.mount();
        TurretAim.Pose pose = base.gun().pose();
        Vec3 ahead = TurretAim.way(mount, pose);
        double z = on.dot(ahead);
        TurretSpec spec = TurretItem.specOf(base.turret());
        boolean siege = TurretLook.siege(spec);
        if (!siege && z < COVERS) return false;
        if (!siege && wide) return true;
        Vec3 at = base.stand();
        Vec3 o = TurretAim.place(at, mount, spec, pose, 0, 0, 0);
        Vec3 right = TurretAim.place(at, mount, spec, pose, 1, 0, 0).subtract(o).normalize(), up = TurretAim.place(at, mount, spec, pose, 0, 1, 0).subtract(o).normalize();
        if (siege) return SiegeLook.tile(spec, on.dot(right), on.dot(up), z, wide);
        double x = Math.abs(on.dot(right) / z * TILE_AT), y = Math.abs(on.dot(up) / z * TILE_AT), in = TILE * Math.sqrt(3) / 2;
        return y > in || x * Math.sqrt(3) / 2 + y / 2 > in;
    }

    // ---- the shield

    /** The shield is gone at once: an EMP, no power, or the turret lifted off. */
    void drop() {
        if (shield <= 0) return;
        shield = 0;
        base.setChanged();
        if (base.getLevel() instanceof ServerLevel level) TurretHealthPacket.send(level, base, TurretHealthPacket.BROKE, TurretAim.way(base.mount(), base.gun().pose()));
    }

    void tick(ServerLevel level) {
        if ((level.getGameTime() + base.getBlockPos().hashCode()) % STEP != 0 || calm() < WeaponsConfig.TURRET_SHIELD_WAIT.get() || !base.standing() || !base.shields()) return;
        TurretSheet s = base.mind().sheet();
        double whole = s == null ? 0 : s.get(Stat.SHIELD);
        if (shield >= whole) {
            shield = whole;
            return;
        }
        double more = Math.min(whole - shield, whole * STEP / WeaponsConfig.TURRET_SHIELD_FILL.get());
        int charge = (int) Math.ceil(more * WeaponsConfig.TURRET_SHIELD_CHARGE.get());
        if (base.energy().getEnergyStored() <= charge) return; // its last charge keeps the turret alive
        shield += more;
        base.energy().spend(charge);
        base.setChanged();
        TurretHealthPacket.send(level, base, TurretHealthPacket.QUIET, Vec3.ZERO);
    }

    /** A turret has just been set here. A wreck waits its ten seconds from this moment: it may be lifted off in a fight, and is not to be repaired in one on another base. */
    void laid() {
        settle();
        if (wrecked()) hitAt = now();
    }

    /** Another turret stands here, or none: no shield comes with it. */
    void rest() {
        shield = 0;
    }

    // ---- what a client draws

    /** On a client: the server's word on it. */
    public void told(TurretHealthPacket p) {
        if (base.turret().isEmpty()) return; // a shut hidden base tells a client nothing of its turret
        TurretItem.setHurt(base.turret(), p.hurt());
        if (p.what() == TurretHealthPacket.MET || p.what() == TurretHealthPacket.BROKE) {
            met = p.on();
            metAt = System.nanoTime();
            if (p.what() == TurretHealthPacket.BROKE) brokeAt = metAt;
        }
        shield = p.shield();
        calmAtLoad = -1;
        hitAt = now() - p.calm();
    }

    /** Seconds since a hit met the shield, and since it broke, as this client heard; many when neither has. */
    public double sinceMet() {
        return metAt == 0 ? 60 : (System.nanoTime() - metAt) / 1e9;
    }

    public double sinceBroke() {
        return brokeAt == 0 ? 60 : (System.nanoTime() - brokeAt) / 1e9;
    }

    /** Where the last hit met the shield: a direction from the gun's pivot, in the world. */
    public Vec3 met() {
        return met;
    }

    /** How much of its shield stands, 0 to 1. */
    public double shieldShare(TurretSheet s) {
        double whole = s.get(Stat.SHIELD);
        return whole <= 0 ? 0 : Mth.clamp(shield / whole, 0, 1);
    }

    static boolean has(TurretSpec spec) {
        return spec != null && spec.part(PartKind.SHIELD) != null;
    }

    // ---- saving

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putDouble("Shield", shield);
        t.putInt("Calm", (int) calm());
        return t;
    }

    void load(CompoundTag t) {
        double s = t.getDouble("Shield");
        shield = Double.isFinite(s) ? Mth.clamp(s, 0, 1e6) : 0;
        calmAtLoad = t.contains("Calm") ? Mth.clamp(t.getInt("Calm"), 0, (int) LONG) : LONG;
    }

    private long calmAtLoad = -1;

    /** Read from a save before its world was there: the ticks since the last hit count from now. */
    private void settle() {
        if (calmAtLoad < 0 || base.getLevel() == null) return;
        hitAt = now() - calmAtLoad;
        calmAtLoad = -1;
    }
}
