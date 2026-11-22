package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.weapon.Scoping;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** A player looks down their weapon's scope, or stops; the server agrees only while they hold a weapon that has one. */
public record ScopePacket(boolean on) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(on);
    }

    public static ScopePacket decode(FriendlyByteBuf buf) {
        return new ScopePacket(buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) Scoping.set(player, on);
        });
        ctx.get().setPacketHandled(true);
    }
}
