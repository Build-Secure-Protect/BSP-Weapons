package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;

/** A rocket's whistle in flight (D549): it follows the rocket, rising in pitch as it flies, heard within 32 blocks, and stops as it bursts. The client only. */
public class RocketWhistle extends AbstractTickableSoundInstance {
    private final RocketEntity rocket;

    private RocketWhistle(RocketEntity rocket) {
        super((rocket instanceof com.mrgregles.bsp_weapons.weapon.SiegeShellEntity ? ModSounds.SIEGE_WHISTLE : ModSounds.ROCKET_WHISTLE).get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.rocket = rocket;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.8f;
        this.pitch = 0.75f;
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        follow();
    }

    /** A rocket has appeared in this client's world, after every other mod has had its say: its whistle starts. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.isCanceled() && event.getLevel().isClientSide() && event.getEntity() instanceof RocketEntity rocket) Minecraft.getInstance().getSoundManager().play(new RocketWhistle(rocket));
    }

    private void follow() {
        x = rocket.getX();
        y = rocket.getY();
        z = rocket.getZ();
    }

    @Override
    public void tick() {
        // gone, or never let into the world (another mod refused its arrival): the whistle stops
        if (rocket.isRemoved() || Minecraft.getInstance().level == null || Minecraft.getInstance().level.getEntity(rocket.getId()) != rocket) {
            stop();
            return;
        }
        follow();
        // times the entry's 1.4: heard rising from about 1.05 to the game's highest, 2.0, over its first three seconds
        pitch = Math.min(1.42f, 0.75f + rocket.tickCount * 0.011f);
    }

}
