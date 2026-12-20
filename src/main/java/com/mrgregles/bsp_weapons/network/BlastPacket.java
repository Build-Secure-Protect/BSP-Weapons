package com.mrgregles.bsp_weapons.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A Siege Launcher's blast going off (D548): where, how far it reaches, and which warhead, sent to the players near it so
 * their clients draw its look at the very point it burst (the rocket's own place reaches a client a tick late). Nothing in
 * it is a rule: the blast itself is the server's.
 */
public record BlastPacket(Vec3 at, float radius, int warhead) {
    /** How far from the burst a player is sent its look, in blocks. */
    public static final double SEEN_WITHIN = 128;
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<BlastPacket> SHOWN = p -> {
    };
    /** For a test: told of every blast's look as it is sent. */
    public static Consumer<BlastPacket> SENT = p -> {
    };

    public BlastPacket {
        radius = Float.isFinite(radius) ? Math.max(0, Math.min((float) com.mrgregles.bsp_weapons.parts.Pattern.Blast.MAX_RADIUS, radius)) : 0;
        warhead = Math.max(0, Math.min(2, warhead));
    }

    /** Sends the look of a blast at {@code at} to every player within {@link #SEEN_WITHIN} of it. */
    public static void send(ServerLevel level, Vec3 at, double radius, int warhead) {
        BlastPacket packet = new BlastPacket(at, (float) radius, warhead);
        WeaponsNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(at.x, at.y, at.z, SEEN_WITHIN, level.dimension())), packet);
        SENT.accept(packet);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeDouble(at.x);
        buf.writeDouble(at.y);
        buf.writeDouble(at.z);
        buf.writeFloat(radius);
        buf.writeByte(warhead);
    }

    public static BlastPacket decode(FriendlyByteBuf buf) {
        return new BlastPacket(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readFloat(), buf.readByte());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        if (Double.isFinite(at.x) && Double.isFinite(at.y) && Double.isFinite(at.z) && radius > 0) ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
