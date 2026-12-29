package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.TurretOrders;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** An AI block's orders as they now stand, for a player who has its screen open. Nothing in it is a rule. */
public record TurretOrdersPacket(int window, CompoundTag orders) {
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<TurretOrdersPacket> SHOWN = p -> {
    };
    /** For a test: told of every one as it is sent. */
    public static java.util.function.BiConsumer<ServerPlayer, TurretOrdersPacket> SENT = (to, p) -> {
    };

    public static void send(ServerPlayer to, int window, TurretOrders orders) {
        TurretOrdersPacket packet = new TurretOrdersPacket(window, orders.save());
        WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), packet);
        SENT.accept(to, packet);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(window);
        buf.writeNbt(orders);
    }

    public static TurretOrdersPacket decode(FriendlyByteBuf buf) {
        int window = buf.readVarInt();
        CompoundTag tag = buf.readNbt();
        return new TurretOrdersPacket(window, tag == null ? new CompoundTag() : tag);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        SHOWN.accept(this);
        ctx.get().setPacketHandled(true);
    }
}
