package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** A sneaking player turned the wheel with a Turret Wrench in hand: one mode on, or one back. */
public record WrenchModePacket(boolean back) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(back);
    }

    public static WrenchModePacket decode(FriendlyByteBuf buf) {
        return new WrenchModePacket(buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) TurretWrenchItem.step(player, back);
        });
        ctx.get().setPacketHandled(true);
    }
}
