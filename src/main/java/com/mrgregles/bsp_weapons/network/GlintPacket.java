package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.weapon.Glints;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** A scope's glint and where it is, sent only to a player who would see it and repeated for as long as they would. */
public record GlintPacket(int who, Vec3 at) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(who);
        buf.writeDouble(at.x);
        buf.writeDouble(at.y);
        buf.writeDouble(at.z);
    }

    public static GlintPacket decode(FriendlyByteBuf buf) {
        return new GlintPacket(buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        Vec3 p = at;
        if (Double.isFinite(p.x) && Double.isFinite(p.y) && Double.isFinite(p.z)) Glints.seen(who, p, System.currentTimeMillis());
        ctx.get().setPacketHandled(true);
    }
}
