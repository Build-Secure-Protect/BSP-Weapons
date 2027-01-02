package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.SiegeMotion;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.RegistryObject;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a client hears and sees fly about a Siege turret (D919 to D922): the next round brought up, its groans as it unfolds, the hum of
 * its beam, and the dust and smoke of a shot. Of many at once only the nearest few.
 */
final class SiegeNoise {
    /** Turrets heard to move or load in one tick, that hum at once, and whose shots throw dust in one tick, at most. */
    private static final int FEW = 3, HUMS = 3, DUSTY = 3;
    /** How far its moving and loading are told of, and its dust is seen, squared. */
    private static final double NEAR = 32 * 32, SEEN = 64 * 64;

    private record Said(Vec3 at, RegistryObject<SoundEvent> sound, double away) {
    }

    private record Shot(TurretBaseBlockEntity base, TurretSpec spec, TurretAim.Pose pose, double away) {
    }

    private static final List<Said> WAITING = new ArrayList<>();
    private static final List<Shot> SHOTS = new ArrayList<>();
    /** The turrets that bring up a round, and the tick at which it drops in. */
    private static final Map<TurretBaseBlockEntity, Long> LOADING = new HashMap<>();
    private static final Map<TurretBaseBlockEntity, Hum> HUMMING = new HashMap<>();
    private static long ticks;

    private SiegeNoise() {
    }

    private static Vec3 ears() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    /** A Siege turret has unfolded, or folded up, from one share of the way out to another. */
    static void moved(SiegeTurretBlockEntity base, double from, double to) {
        double away = ears().distanceToSqr(base.stand());
        if (away > NEAR) return;
        for (SiegeMotion.Moment m : SiegeMotion.passed(from, to)) {
            RegistryObject<SoundEvent> sound = switch (to > from ? m.out() : m.in()) {
                case GROAN -> ModSounds.SIEGE_GROAN;
                case STAMP -> ModSounds.SIEGE_STAMP;
                case LOCK -> ModSounds.SIEGE_LOCK;
                case NONE -> null;
            };
            if (sound != null) WAITING.add(new Said(base.stand(), sound, away));
        }
    }

    /** It has fired a shell from each barrel. */
    static void fired(TurretBaseBlockEntity base, TurretSpec spec, TurretAim.Pose pose) {
        double away = ears().distanceToSqr(base.stand());
        if (away <= SEEN) SHOTS.add(new Shot(base, spec, pose, away));
        var sheet = TurretBaseRenderer.Shown.of(base.turret()).sheet();
        if (away <= NEAR && sheet != null) LOADING.put(base, ticks + Math.round(SiegeMotion.loads(1 / Math.max(0.05, sheet.get(Stat.FIRE_RATE)))[1] * 20));
    }

    /** Its beam burns: it hums until it goes out. */
    static void burns(TurretBaseBlockEntity base, Vec3 at) {
        if (HUMMING.containsKey(base)) return;
        double away = ears().distanceToSqr(at);
        if (HUMMING.size() >= HUMS) { // one nearer takes the place of the furthest
            Hum far = HUMMING.values().stream().max(Comparator.comparingDouble(h -> ears().distanceToSqr(h.getX(), h.getY(), h.getZ()))).orElseThrow();
            if (ears().distanceToSqr(far.getX(), far.getY(), far.getZ()) <= away) return;
            far.end();
            HUMMING.values().remove(far);
        }
        Hum hum = new Hum(base, at);
        HUMMING.put(base, hum);
        Minecraft.getInstance().getSoundManager().play(hum);
    }

    static void forget() {
        WAITING.clear();
        SHOTS.clear();
        LOADING.clear();
        HUMMING.clear();
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            forget();
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        HUMMING.values().removeIf(Hum::isStopped);
        if (!LOADING.isEmpty()) LOADING.entrySet().removeIf(e -> {
            if (e.getKey().isRemoved() || e.getKey().getLevel() != mc.level) return true;
            if (ticks < e.getValue()) return false;
            if (!e.getKey().stopped() && e.getKey().health().left() > 0) WAITING.add(new Said(e.getKey().stand(), ModSounds.SIEGE_LOAD, ears().distanceToSqr(e.getKey().stand())));
            return true;
        });
        if (!WAITING.isEmpty()) {
            WAITING.sort(Comparator.comparingDouble(Said::away));
            for (Said s : WAITING.subList(0, Math.min(FEW, WAITING.size())))
                mc.level.playLocalSound(s.at.x, s.at.y, s.at.z, s.sound.get(), SoundSource.BLOCKS, 1, 0.95f + mc.level.random.nextFloat() * 0.1f, false);
            WAITING.clear();
        }
        if (!SHOTS.isEmpty()) {
            SHOTS.sort(Comparator.comparingDouble(Shot::away));
            ParticleStatus how = mc.options.particles().get();
            int share = how == ParticleStatus.MINIMAL ? 0 : how == ParticleStatus.DECREASED ? 3 : 1;
            if (share > 0) for (Shot s : SHOTS.subList(0, Math.min(DUSTY, SHOTS.size()))) dust(mc, s, share);
            SHOTS.clear();
        }
    }

    /** Dust and bits of the ground jump up all round its foot, and smoke rolls out of each barrel; its gunner is shown little of that, or they could not see where they fire. */
    private static void dust(Minecraft mc, Shot s, int share) {
        RandomSource rand = mc.level.random;
        Vec3 stand = s.base.stand().subtract(0, 0.5, 0); // the middle of its foot
        boolean mine = GunnerClient.manning(s.base.getBlockPos());
        for (int i = 0; i < 44; i += share) {
            double a = i * Math.PI * 2 / 44 + rand.nextDouble() * 0.1, x = Math.cos(a), z = Math.sin(a), off = 1.5 / Math.max(Math.abs(x), Math.abs(z)) + 0.1;
            Vec3 at = stand.add(x * off, 0.08, z * off);
            BlockState ground = mc.level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
            if (ground.isAir() || ground.getRenderShape() == RenderShape.INVISIBLE) continue; // nothing there to jump
            if (i % 2 == 0) puff(mc, at, new Vec3(x * 0.11, 0.02 + rand.nextDouble() * 0.03, z * 0.11), 0.72f, 0.67f, 0.6f, 1.6f, 22 + rand.nextInt(10));
            else {
                Particle bit = mc.particleEngine.createParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y, at.z, 0, 0, 0);
                if (bit != null) bit.setParticleSpeed(x * 0.1, 0.16 + rand.nextDouble() * 0.12, z * 0.1);
            }
        }
        for (Vector3f m : TurretLook.mouths(s.spec)) {
            Vec3 at = TurretAim.place(s.base.stand(), s.base.mount(), s.spec, s.pose, m.x, m.y, m.z), way = TurretAim.way(s.base.mount(), s.pose);
            for (int i = 0; i < (mine ? 2 : 9); i += share) {
                double fast = 0.06 + rand.nextDouble() * 0.3;
                puff(mc, at.add(way.scale(0.3 + i * 0.1)), way.scale(fast).add(rand.nextGaussian() * 0.025, 0.01 + rand.nextGaussian() * 0.02, rand.nextGaussian() * 0.025), 0.5f, 0.48f, 0.46f, mine ? 0.9f : 2.2f, (mine ? 10 : 26) + rand.nextInt(16));
            }
        }
    }

    private static void puff(Minecraft mc, Vec3 at, Vec3 way, float r, float g, float b, float size, int lasts) {
        Particle p = mc.particleEngine.createParticle(ParticleTypes.POOF, at.x, at.y, at.z, 0, 0, 0);
        if (p == null) return;
        float shade = 0.85f + mc.level.random.nextFloat() * 0.2f;
        p.setColor(r * shade, g * shade, b * shade);
        p.scale(size);
        p.setLifetime(lasts);
        p.setParticleSpeed(way.x, way.y, way.z);
    }

    /** A beam's hum: it swells as the beam lights, climbs as it grows hot and dies with it. */
    private static final class Hum extends AbstractTickableSoundInstance {
        private static final float IN = 0.25f, OUT = 0.2f;
        private final TurretBaseBlockEntity base;
        private boolean ends;

        private Hum(TurretBaseBlockEntity base, Vec3 at) {
            super(ModSounds.SIEGE_BEAM.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            this.base = base;
            looping = true;
            delay = 0;
            volume = IN;
            pitch = 0.8f;
            x = at.x;
            y = at.y;
            z = at.z;
        }

        private void end() {
            ends = true;
        }

        @Override
        public void tick() {
            if (base.isRemoved() || base.getLevel() != Minecraft.getInstance().level || base.stopped() || !base.gun().burning()) ends = true;
            volume = ends ? volume - OUT : Math.min(1, volume + IN);
            if (volume <= 0) stop();
            else pitch = 0.8f + 0.5f * (float) base.gun().heat();
        }
    }
}
