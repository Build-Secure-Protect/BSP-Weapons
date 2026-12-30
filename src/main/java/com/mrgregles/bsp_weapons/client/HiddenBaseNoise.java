package com.mrgregles.bsp_weapons.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.Disguised;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.HiddenMotion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.RegistryObject;

/** What a client hears of hidden bases as they open and shut, and the grit that falls from their doors (D877, D878). Of many at once only the nearest few; a shut one makes no sound (D879). */
final class HiddenBaseNoise {
    /** Bases heard in one tick at most, how far one is heard and its grit seen, squared, and ticks between two sounds of one kind from one base. */
    private static final int FEW = 3, APART = 6;
    private static final double NEAR = 16 * 16;
    /** Bits of grit in one tick at most, from all of them. */
    private static final int MOST = 90;

    private record Moved(HiddenBaseBlockEntity base, double from, double to, double away) {
    }

    private static final List<Moved> WAITING = new ArrayList<>();
    private static final Map<HiddenBaseBlockEntity, Map<HiddenMotion.Sound, Long>> LAST = new WeakHashMap<>();
    private static long ticks;
    private static int left;

    private HiddenBaseNoise() {
    }

    static void moved(HiddenBaseBlockEntity base, double from, double to) {
        double away = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(base.along(base.size()));
        if (away <= NEAR) WAITING.add(new Moved(base, from, to, away));
    }

    static void tick() {
        ticks++;
        if (WAITING.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            WAITING.sort(Comparator.comparingDouble(Moved::away));
            ParticleStatus how = mc.options.particles().get();
            left = how == ParticleStatus.MINIMAL ? 0 : how == ParticleStatus.DECREASED ? MOST / 3 : MOST;
            for (Moved m : WAITING.subList(0, Math.min(FEW, WAITING.size()))) one(mc, m);
        }
        WAITING.clear();
    }

    private static void one(Minecraft mc, Moved m) {
        boolean opens = m.to > m.from;
        RandomSource rand = mc.level.random;
        for (HiddenMotion.Moment at : HiddenMotion.passed(m.from, m.to)) {
            play(mc, m.base, opens ? at.opens() : at.shuts());
            if (at.opens() == HiddenMotion.Sound.UNLATCH) grit(mc, m.base, opens ? 24 : 44, opens ? 0.03 : 0.07);
            else if (at.shuts() == HiddenMotion.Sound.SLIDE && at.knock() > 0 && opens) grit(mc, m.base, 10, 0.02);
        }
        double slid = HiddenMotion.slide(m.to); // what the doors carry falls off their edges as they drag
        if (slid > 0.02 && slid < 0.98) {
            float o = m.base.size() == 2 ? HiddenBaseRenderer.SMALL.o() : HiddenBaseRenderer.LARGE.o();
            bit(mc, m.base, (rand.nextFloat() * 2 - 1) * o, -4, (rand.nextBoolean() ? 1 : -1) * (float) slid * o, new Vec3(0, -0.04, 0));
        }
    }

    private static void play(Minecraft mc, HiddenBaseBlockEntity base, HiddenMotion.Sound what) {
        RegistryObject<SoundEvent> sound = switch (what) {
            case UNLATCH -> ModSounds.HIDDEN_UNLATCH;
            case SLIDE -> ModSounds.HIDDEN_SLIDE;
            case LIFT -> ModSounds.HIDDEN_LIFT;
            case LOCK -> ModSounds.HIDDEN_LOCK;
            case LAND -> ModSounds.HIDDEN_LAND;
            case NONE -> null;
        };
        if (sound == null) return;
        Map<HiddenMotion.Sound, Long> last = LAST.computeIfAbsent(base, b -> new EnumMap<>(HiddenMotion.Sound.class));
        Long was = last.get(what);
        if (was != null && ticks - was < APART) return;
        last.put(what, ticks);
        Vec3 at = base.along(base.size());
        float quick = 0.3f * (HiddenBaseBlockEntity.SLOWEST - base.opensIn()) / HiddenBaseBlockEntity.SLOWEST; // a quicker base sounds lighter
        mc.level.playLocalSound(at.x, at.y, at.z, sound.get(), SoundSource.BLOCKS, 1, 0.97f + mc.level.random.nextFloat() * 0.06f + quick, false);
    }

    /** Along the four edges of the doors and the line between them, thrown out as hard as given. */
    private static void grit(Minecraft mc, HiddenBaseBlockEntity base, int many, double hard) {
        RandomSource rand = mc.level.random;
        float o = base.size() == 2 ? HiddenBaseRenderer.SMALL.o() : HiddenBaseRenderer.LARGE.o();
        for (int i = 0; i < many; i++) {
            float along = (rand.nextFloat() * 2 - 1) * o, side = i % 5 == 0 ? 0 : i % 2 == 0 ? o : -o;
            boolean turned = i % 5 > 2;
            Vec3 way = new Vec3((rand.nextDouble() - 0.5) * hard, hard * (0.5 + rand.nextDouble()), (rand.nextDouble() - 0.5) * hard);
            bit(mc, base, turned ? side : along, 0.8f, turned ? along : side, way);
        }
    }

    /** One bit of what the doors wear, at a place in the base's own frame, {@code over} the doors. */
    private static void bit(Minecraft mc, HiddenBaseBlockEntity base, float x, float over, float z, Vec3 way) {
        if (left-- <= 0 || !(base.getBlockState().getBlock() instanceof HiddenBaseBlock)) return;
        BlockState worn = base.getBlockState();
        HiddenBaseBlock block = (HiddenBaseBlock) worn.getBlock();
        Direction facing = worn.getValue(HiddenBaseBlock.FACING);
        Matrix4f frame = HiddenBaseRenderer.frame(worn);
        // of any of the spaces on the doors' side, which may wear different blocks
        BlockPos on = block.cell(base.getBlockPos(), facing, block.cells() - 1 - mc.level.random.nextInt(block.size() * block.size()));
        if (mc.level.getBlockEntity(on) instanceof Disguised it && it.disguise().face(facing) != null) worn = it.disguise().face(facing);
        Vector3f at = frame.transformDirection(new Vector3f(x, over, z)).div(16), to = frame.transformDirection(way.toVector3f());
        Vec3 door = base.along(base.size());
        // lit as the space before the doors is: down in the well it is inside the base's own blocks, where there is no light
        TerrainParticle p = new TerrainParticle(mc.level, door.x + at.x, door.y + at.y, door.z + at.z, 0, 0, 0, worn, BlockPos.containing(base.stand()));
        p.updateSprite(worn, on);
        p.setParticleSpeed(to.x, to.y, to.z);
        mc.particleEngine.add(p);
    }
}
