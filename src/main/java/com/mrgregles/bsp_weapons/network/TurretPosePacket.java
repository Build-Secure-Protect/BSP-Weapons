package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Where a turret's gun points, how hot it is, whether it has just fired, and whether it works by itself with nobody to shoot or with someone, for everyone who has its chunk. Sent only when one of them changes. Nothing in it is a rule. */
public record TurretPosePacket(BlockPos pos, TurretAim.Pose pose, double heat, boolean locked, boolean fired, boolean watching, boolean hunting, boolean burning, int beamed) {
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<TurretPosePacket> SHOWN = p -> {
    };
    /** For a test: told of every one as it is sent. */
    public static Consumer<TurretPosePacket> SENT = p -> {
    };

    public static void send(ServerLevel level, TurretBaseBlockEntity base, boolean fired) {
        if (base.hushed()) return;
        TurretPosePacket packet = new TurretPosePacket(base.getBlockPos(), base.gun().pose(), base.gun().heat(), base.gun().locked(), fired, base.gun().watching(), base.gun().hunting(), base.gun().burning(), base.gun().beamed());
        WeaponsNetwork.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(base.getBlockPos())), packet);
        SENT.accept(packet);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeFloat((float) pose.turn());
        buf.writeFloat((float) pose.up());
        buf.writeByte((int) Math.round(Math.max(0, Math.min(1, heat)) * 255));
        buf.writeByte((locked ? 1 : 0) | (fired ? 2 : 0) | (watching ? 4 : 0) | (hunting ? 8 : 0) | (burning ? 16 : 0));
        if (burning) buf.writeVarInt(beamed);
    }

    public static TurretPosePacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        float turn = buf.readFloat(), up = buf.readFloat();
        double heat = (buf.readByte() & 255) / 255.0;
        int flags = buf.readByte();
        return new TurretPosePacket(pos, Float.isFinite(turn) && Float.isFinite(up) ? new TurretAim.Pose(turn, up) : TurretAim.Pose.REST, heat, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, (flags & 8) != 0, (flags & 16) != 0, (flags & 16) != 0 ? buf.readVarInt() : 0);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
