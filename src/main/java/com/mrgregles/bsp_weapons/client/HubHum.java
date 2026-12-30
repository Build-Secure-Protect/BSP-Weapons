package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.TurretHubBlock;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** The quiet hum of the nearest Hub that works, heard within four blocks (D856). Its owner's side may turn it off at its screen. Of a row of them only one is heard. */
final class HubHum extends AbstractTickableSoundInstance {
    static final double HEARD = 4;
    /** Ticks between two looks for the nearest, between two starts of the sound, which overlap as a beacon's do, and in which it fades. */
    private static final int LOOK = 10, AGAIN = 133, FADE = 10;
    @Nullable
    private static TurretHubBlockEntity near;
    private static int ticks, next;

    private final TurretHubBlockEntity hub;
    private int fading;

    private HubHum(TurretHubBlockEntity hub) {
        super(ModSounds.HUB_HUM.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.hub = hub;
        Vec3 at = middle(hub.getBlockPos());
        x = at.x;
        y = at.y;
        z = at.z;
    }

    private static Vec3 middle(BlockPos hub) {
        return Vec3.atCenterOf(hub).add(0, 0.5, 0);
    }

    @Override
    public void tick() {
        if (hub == near) fading = Math.max(0, fading - 1);
        else if (++fading >= FADE) stop();
        volume = 1 - (float) fading / FADE;
    }

    static boolean hums(TurretHubBlockEntity hub) {
        return !hub.isRemoved() && !hub.quiet() && hub.getBlockState().hasProperty(TurretHubBlock.LIGHT) && hub.getBlockState().getValue(TurretHubBlock.LIGHT) != TurretHubBlock.Light.OFF;
    }

    static void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            near = null;
            return;
        }
        if (mc.isPaused()) return;
        if (ticks++ % LOOK == 0) {
            TurretHubBlockEntity was = near;
            near = nearest(mc);
            if (near != was) next = 0;
        }
        if (near == null || --next > 0) return;
        next = AGAIN;
        mc.getSoundManager().play(new HubHum(near));
    }

    @Nullable
    private static TurretHubBlockEntity nearest(Minecraft mc) {
        Vec3 ears = mc.gameRenderer.getMainCamera().getPosition();
        TurretHubBlockEntity best = null;
        double least = HEARD * HEARD;
        int r = (int) Math.ceil(HEARD);
        for (int cx = SectionPos.posToSectionCoord(ears.x - r); cx <= SectionPos.posToSectionCoord(ears.x + r); cx++)
            for (int cz = SectionPos.posToSectionCoord(ears.z - r); cz <= SectionPos.posToSectionCoord(ears.z + r); cz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(cx, cz, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof TurretHubBlockEntity hub) || !hums(hub)) continue;
                    double away = middle(hub.getBlockPos()).distanceToSqr(ears);
                    if (away <= least) {
                        least = away;
                        best = hub;
                    }
                }
            }
        return best;
    }
}
