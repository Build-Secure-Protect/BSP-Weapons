package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.Gunners;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** A gunner pulls their turret's trigger or lets it go. Where they aim is their own look, which the game sends; from anyone who holds no turret it does nothing. */
public record TurretTriggerPacket(boolean down) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(down);
    }

    public static TurretTriggerPacket decode(FriendlyByteBuf buf) {
        return new TurretTriggerPacket(buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) Gunners.trigger(player, down);
        });
        ctx.get().setPacketHandled(true);
    }
}
