package com.mrgregles.bsp_weapons.network;

import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/** The answer to {@link HiddenSideAskPacket}. */
public record HiddenSidePacket(BlockPos main, boolean ours) {
    /** What a client does with it; the client supplies it. */
    public static Consumer<HiddenSidePacket> SHOWN = p -> {
    };

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(main);
        buf.writeBoolean(ours);
    }

    public static HiddenSidePacket decode(FriendlyByteBuf buf) {
        return new HiddenSidePacket(buf.readBlockPos(), buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
