package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Tells a player that they hold a turret's controls, with what its base has left to fire, or, with no place, that they hold none. */
public record GunnerPacket(@Nullable BlockPos pos, int rounds, int charge) {
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<GunnerPacket> SHOWN = p -> {
    };

    public static void send(ServerPlayer player, @Nullable TurretBaseBlockEntity base) {
        if (player instanceof FakePlayer || player.connection == null || player.hasDisconnected()) return;
        GunnerPacket packet = base == null ? new GunnerPacket(null, 0, 0) : new GunnerPacket(base.getBlockPos(), base.roundsLeft(), base.energy().getEnergyStored());
        WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(pos != null);
        if (pos == null) return;
        buf.writeBlockPos(pos);
        buf.writeVarInt(rounds);
        buf.writeVarInt(charge);
    }

    public static GunnerPacket decode(FriendlyByteBuf buf) {
        return buf.readBoolean() ? new GunnerPacket(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt()) : new GunnerPacket(null, 0, 0);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
