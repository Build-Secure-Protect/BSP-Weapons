package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.weapon.BackCarry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** The weapon a player carries across their back (D345), or the empty stack for none; sent to whoever can see them. */
public record BackCarryPacket(int who, ItemStack weapon) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(who);
        buf.writeItem(weapon);
    }

    public static BackCarryPacket decode(FriendlyByteBuf buf) {
        return new BackCarryPacket(buf.readVarInt(), buf.readItem());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ItemStack stack = weapon;
        int entity = who;
        ctx.get().enqueueWork(() -> BackCarry.seen(entity, stack));
        ctx.get().setPacketHandled(true);
    }
}
