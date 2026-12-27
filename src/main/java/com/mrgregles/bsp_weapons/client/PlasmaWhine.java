package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;

/**
 * A thrown Plasma Grenade's whine (D678): it follows the grenade, climbing two octaves and growing louder over the three-second
 * fuse, heard within sixteen blocks, and stops as it bursts. The client only.
 */
public class PlasmaWhine extends AbstractTickableSoundInstance {
    private final PlasmaGrenadeEntity grenade;

    private PlasmaWhine(PlasmaGrenadeEntity grenade) {
        super(ModSounds.PLASMA_WHINE.get(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.grenade = grenade;
        this.looping = true;
        this.delay = 0;
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        follow();
    }

    /** One has appeared in this client's world, after every other mod has had its say. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.isCanceled() && event.getLevel().isClientSide() && event.getEntity() instanceof PlasmaGrenadeEntity grenade) Minecraft.getInstance().getSoundManager().play(new PlasmaWhine(grenade));
    }

    private void follow() {
        x = grenade.getX();
        y = grenade.getY();
        z = grenade.getZ();
        double run = Math.min(1, grenade.seconds(0) * 20 / ThrownGrenade.FUSE_TICKS);
        pitch = (float) (0.5 * Math.pow(4, run)); // from the game's lowest to its highest
        volume = (float) (0.3 + 0.7 * run);
    }

    @Override
    public void tick() {
        var level = Minecraft.getInstance().level;
        // gone, or never let into the world (another mod refused its arrival)
        if (grenade.isRemoved() || level == null || level.getEntity(grenade.getId()) != grenade) stop();
        else follow();
    }
}
