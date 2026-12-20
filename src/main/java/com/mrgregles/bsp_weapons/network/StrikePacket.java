package com.mrgregles.bsp_weapons.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Where a lance or a slug struck something (D599): the point, the way the shot was going, and its colour, sent to the players
 * near so their clients throw the eight sparks off the very point (the shot's own place reaches a client a step short of it).
 * Nothing in it is a rule.
 */
public record StrikePacket(Vec3 at, Vec3 course, int colour) {
    /** How far from the point a player is sent the sparks, in blocks: as far as the game draws its own particles. The shooter is sent them from any distance, for the scope. */
    public static final double SEEN_WITHIN = 32;
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<StrikePacket> SHOWN = p -> {
    };
    /** For a test: told of every strike as it is sent. */
    public static Consumer<StrikePacket> SENT = p -> {
    };

    public StrikePacket {
        colour &= 0xFFFFFF;
        double length = course == null ? 0 : course.length();
        course = Double.isFinite(length) && length > 1e-9 ? course.scale(1 / length) : new Vec3(0, 0, 1);
    }

    /** Whether the point is a real place. */
    public boolean sound() {
        return at != null && Double.isFinite(at.x) && Double.isFinite(at.y) && Double.isFinite(at.z);
    }

    /** Sends the sparks at {@code at} to every player within {@link #SEEN_WITHIN} of it, and to its shooter if they are a player further off in that world. */
    public static void send(ServerLevel level, Vec3 at, Vec3 course, int colour, @javax.annotation.Nullable net.minecraft.world.entity.Entity shooter) {
        StrikePacket packet = new StrikePacket(at, course, colour);
        if (!packet.sound()) return;
        WeaponsNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(at.x, at.y, at.z, SEEN_WITHIN, level.dimension())), packet);
        if (farShooter(level, at, shooter)) WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> (net.minecraft.server.level.ServerPlayer) shooter), packet);
        SENT.accept(packet);
    }

    /** Whether the shooter is sent the sparks on their own: a real player in this world, too far off to be sent them as one of those near. */
    public static boolean farShooter(ServerLevel level, Vec3 at, @javax.annotation.Nullable net.minecraft.world.entity.Entity shooter) {
        return shooter instanceof net.minecraft.server.level.ServerPlayer p && !(p instanceof net.minecraftforge.common.util.FakePlayer) && p.connection != null
                && !p.hasDisconnected() && !p.isRemoved() && p.level() == level && p.distanceToSqr(at) >= SEEN_WITHIN * SEEN_WITHIN; // those nearer have them with the players near
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeDouble(at.x);
        buf.writeDouble(at.y);
        buf.writeDouble(at.z);
        buf.writeFloat((float) course.x);
        buf.writeFloat((float) course.y);
        buf.writeFloat((float) course.z);
        buf.writeInt(colour);
    }

    public static StrikePacket decode(FriendlyByteBuf buf) {
        Vec3 at = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        Vec3 course = new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
        return new StrikePacket(at, course, buf.readInt());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        if (sound()) ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
