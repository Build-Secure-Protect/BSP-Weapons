package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.dummy.HitNumbers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * One hit on a Test Dummy, for the figure that jumps off it (D294): the dummy, what got through, whether it was
 * critical, and where on the dummy it landed, measured from the dummy's feet. Sent to the players within 32 blocks.
 */
public record DummyHitPacket(int dummy, float amount, boolean crit, float x, float y, float z) {
    /** How far from the dummy's feet a hit may be said to have landed. */
    public static final float REACH = 4;

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(dummy);
        buf.writeFloat(amount);
        buf.writeBoolean(crit);
        buf.writeFloat(x);
        buf.writeFloat(y);
        buf.writeFloat(z);
    }

    public static DummyHitPacket decode(FriendlyByteBuf buf) {
        return new DummyHitPacket(buf.readVarInt(), buf.readFloat(), buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    /** Whether this is a hit worth showing: a real amount, at a real place. */
    public boolean sound() {
        return Float.isFinite(amount) && amount >= 0 && Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        if (sound()) HitNumbers.add(dummy, amount, crit, Mth.clamp(x, -REACH, REACH), Mth.clamp(y, -REACH, REACH), Mth.clamp(z, -REACH, REACH), System.currentTimeMillis());
        ctx.get().setPacketHandled(true);
    }
}
