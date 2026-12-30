package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** How damaged a turret is, what its shield has left and how long ago it was last hit, for everyone who has its chunk; with a hit, where on the shell it came in. Nothing in it is a rule. */
public record TurretHealthPacket(BlockPos pos, int what, double hurt, double shield, int calm, Vec3 on) {
    /** What happened: nothing to show, a hit on the turret, one on its shield, the shield's end. */
    public static final int QUIET = 0, HURT = 1, MET = 2, BROKE = 3;
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<TurretHealthPacket> SHOWN = p -> {
    };
    /** For a test: told of every one as it is sent. */
    public static Consumer<TurretHealthPacket> SENT = p -> {
    };

    public static void send(ServerLevel level, TurretBaseBlockEntity base, int what, Vec3 on) {
        if (base.hushed()) return;
        TurretHealthPacket packet = new TurretHealthPacket(base.getBlockPos(), what, TurretItem.hurtOf(base.turret()), base.health().shield(), (int) base.health().calm(), on);
        WeaponsNetwork.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(base.getBlockPos())), packet);
        SENT.accept(packet);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(what);
        buf.writeFloat((float) hurt);
        buf.writeFloat((float) shield);
        buf.writeVarInt(calm);
        for (double d : new double[]{on.x, on.y, on.z}) buf.writeByte((int) Math.round(Math.max(-1, Math.min(1, d)) * 127));
    }

    public static TurretHealthPacket decode(FriendlyByteBuf buf) {
        return new TurretHealthPacket(buf.readBlockPos(), buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readVarInt(), new Vec3(buf.readByte() / 127.0, buf.readByte() / 127.0, buf.readByte() / 127.0));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
