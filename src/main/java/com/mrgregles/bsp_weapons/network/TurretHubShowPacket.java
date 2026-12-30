package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.TurretHubShow;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Tells a player near a Hub what its pictures and levers show them. */
public record TurretHubShowPacket(BlockPos hub, TurretHubShow show) {
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<TurretHubShowPacket> SHOWN = p -> {
    };

    public static void send(ServerPlayer player, BlockPos hub, TurretHubShow show) {
        if (player instanceof FakePlayer || player.connection == null || player.hasDisconnected()) return;
        WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new TurretHubShowPacket(hub, show));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(hub);
        show.write(buf);
    }

    public static TurretHubShowPacket decode(FriendlyByteBuf buf) {
        return new TurretHubShowPacket(buf.readBlockPos(), TurretHubShow.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
