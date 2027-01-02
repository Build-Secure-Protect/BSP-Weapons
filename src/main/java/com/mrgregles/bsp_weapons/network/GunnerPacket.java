package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import java.util.ArrayList;
import java.util.List;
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
public record GunnerPacket(@Nullable BlockPos pos, int rounds, int charge, int mined, @Nullable AtHub hub) {
    /**
     * What one who fires from a Hub is told besides.
     *
     * @param name   the turret's name, or nothing
     * @param place  its place in the Hub's row, from 0
     * @param volley whether the marked turrets fire along
     * @param along  those that do
     * @param yaw    with {@code pitch}, the look they were given with the controls
     */
    public record AtHub(String name, int place, boolean volley, List<BlockPos> along, float yaw, float pitch) {
        private static final int MOST = 64;

        @Nullable
        static AtHub of(ServerPlayer player, TurretBaseBlockEntity base) {
            TurretHubBlockEntity hub = base.gun().hub();
            if (hub == null) return null;
            int place = 0;
            for (TurretHubBlockEntity.Assigned t : hub.turrets()) {
                if (t.base().equals(base.getBlockPos())) break;
                place++;
            }
            return new AtHub(base.name(), place, base.gun().inVolley(), hub.along(player), net.minecraft.util.Mth.wrapDegrees(player.getYRot()), player.getXRot());
        }

        private static float look(float degrees, float most) {
            return Float.isFinite(degrees) ? net.minecraft.util.Mth.clamp(degrees, -most, most) : 0;
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(name, MOST);
            buf.writeVarInt(place);
            buf.writeBoolean(volley);
            buf.writeCollection(along, FriendlyByteBuf::writeBlockPos);
            buf.writeFloat(yaw);
            buf.writeFloat(pitch);
        }

        static AtHub decode(FriendlyByteBuf buf) {
            return new AtHub(buf.readUtf(MOST), buf.readVarInt(), buf.readBoolean(), buf.readCollection(FriendlyByteBuf.limitValue(ArrayList::new, MOST), FriendlyByteBuf::readBlockPos), look(buf.readFloat(), 360), look(buf.readFloat(), 90));
        }
    }

    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<GunnerPacket> SHOWN = p -> {
    };

    public static void send(ServerPlayer player, @Nullable TurretBaseBlockEntity base) {
        if (player instanceof FakePlayer || player.connection == null || player.hasDisconnected()) return;
        GunnerPacket packet = base == null ? new GunnerPacket(null, 0, 0, 0, null) : new GunnerPacket(base.getBlockPos(), base.roundsLeft(), base.energy().getEnergyStored(), base.gun().mined(), AtHub.of(player, base));
        WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(pos != null);
        if (pos == null) return;
        buf.writeBlockPos(pos);
        buf.writeVarInt(rounds);
        buf.writeVarInt(charge);
        buf.writeByte(mined);
        buf.writeNullable(hub, (to, at) -> at.encode(to));
    }

    public static GunnerPacket decode(FriendlyByteBuf buf) {
        return buf.readBoolean() ? new GunnerPacket(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), net.minecraft.util.Mth.clamp(buf.readByte(), 0, 100), buf.readNullable(AtHub::decode)) : new GunnerPacket(null, 0, 0, 0, null);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
