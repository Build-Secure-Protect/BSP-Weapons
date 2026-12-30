package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.Gunners;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** One who fires a turret from a Hub goes to the next turret or the one before, or has the marked ones fire along or not. From anyone else it does nothing. */
public record GunnerOrderPacket(int order) {
    public static final int NEXT = 0, BEFORE = 1, VOLLEY = 2, ALONE = 3;

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(order);
    }

    public static GunnerOrderPacket decode(FriendlyByteBuf buf) {
        return new GunnerOrderPacket(buf.readByte());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        sent(ctx.get().getSender());
        ctx.get().setPacketHandled(true);
    }

    /** As it comes from a player's game. */
    public void sent(ServerPlayer player) {
        if (player != null && Gunners.heeds(player)) apply(player);
    }

    public void apply(ServerPlayer player) {
        if (player == null) return;
        switch (order) {
            case NEXT -> Gunners.step(player, 1);
            case BEFORE -> Gunners.step(player, -1);
            case VOLLEY, ALONE -> Gunners.volley(player, order == VOLLEY);
            default -> {
            }
        }
    }
}
