package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.TurretPosePacket;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** What a client hears of the turrets it is told of (D793): their shots, their motors and the chirp as one finds someone. Of many at once only the nearest are heard, so a crowd of turrets does not use up the game's sounds. */
final class TurretNoise {
    /** Shots, motors and chirps started in one tick at most. */
    private static final int SHOTS = 4, MOTORS = 2, CHIRPS = 1;
    /** Ticks between two sounds of one turret's motor, and between two of its chirps; a motor is heard only this near, squared. */
    private static final int MOTOR_EVERY = 8, CHIRP_EVERY = 100;
    private static final double MOTOR_NEAR = 16 * 16;
    /** The least a head turns between two words of the server, in radians, for its motor to be heard. */
    private static final double TURNED = 0.03;

    /** From further off than this, squared, a Siege turret's shot sounds duller. */
    private static final double CLOSE = 48 * 48;

    private record Heard(Vec3 at, RegistryObject<SoundEvent> sound, double away) {
    }

    private static final class Last {
        private long motor = -MOTOR_EVERY, chirp = -CHIRP_EVERY;
    }

    private static final List<Heard> WAITING = new ArrayList<>();
    private static final Map<TurretBaseBlockEntity, Last> LAST = new WeakHashMap<>();
    private static long ticks;

    private TurretNoise() {
    }

    /** Asked before the turret takes the server's word in: it still points where it did. */
    static void told(TurretBaseBlockEntity base, TurretPosePacket p) {
        TurretSpec spec = TurretItem.specOf(base.turret());
        if (spec == null) return;
        Vec3 at = TurretAim.pivot(base.stand(), base.mount(), spec);
        double away = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(at);
        Last last = LAST.computeIfAbsent(base, k -> new Last());
        boolean siege = TurretLook.siege(spec);
        if (p.fired()) {
            WAITING.add(new Heard(at, siege ? away <= CLOSE ? ModSounds.SIEGE_FIRE : ModSounds.SIEGE_FIRE_FAR
                    : spec.part(PartKind.BORE) != null ? ModSounds.TURRET_BORE : TurretLook.firesRounds(spec) ? ModSounds.TURRET_CANNON : ModSounds.TURRET_LASER, away));
            if (siege) SiegeNoise.fired(base, spec, p.pose());
        }
        if (siege && p.burning() != base.gun().burning() && !p.locked()) WAITING.add(new Heard(at, p.burning() ? ModSounds.SIEGE_BEAM_LIGHT : ModSounds.SIEGE_BEAM_OUT, away));
        if (p.hunting() && !base.gun().hunting() && ticks - last.chirp >= CHIRP_EVERY) {
            last.chirp = ticks;
            WAITING.add(new Heard(at, ModSounds.TURRET_FOUND, away));
        }
        if (p.locked() && !base.gun().locked()) WAITING.add(new Heard(at, siege ? ModSounds.SIEGE_OVERHEAT : ModSounds.TURRET_OVERHEAT, away)); // here and not by the server, which plays it only to bodies near by: one at a Hub has their ears at the turret
        TurretAim.Pose was = base.gun().pose();
        if (away <= MOTOR_NEAR && ticks - last.motor >= MOTOR_EVERY && Math.hypot(p.pose().turn() - was.turn(), p.pose().up() - was.up()) >= TURNED) {
            last.motor = ticks;
            WAITING.add(new Heard(at, ModSounds.TURRET_TURN, away));
        }
    }

    /** A beam that burns hums on. */
    static void burns(TurretBaseBlockEntity base, TurretSpec spec) {
        SiegeNoise.burns(base, TurretAim.pivot(base.stand(), base.mount(), spec));
    }

    static void tick() {
        ticks++;
        if (WAITING.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            WAITING.sort(Comparator.comparingDouble(Heard::away));
            int shots = 0, motors = 0, chirps = 0;
            for (Heard h : WAITING) {
                if (h.sound == ModSounds.TURRET_TURN ? motors++ >= MOTORS : h.sound == ModSounds.TURRET_FOUND ? chirps++ >= CHIRPS : shots++ >= SHOTS) continue;
                mc.level.playLocalSound(h.at.x, h.at.y, h.at.z, h.sound.get(), SoundSource.BLOCKS, 1, 0.95f + mc.level.random.nextFloat() * 0.1f, false);
            }
        }
        WAITING.clear();
    }
}
