package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.alarm.AlarmMenu;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** A click in an alarm's screen; the server checks that the player has that very screen open and in reach, and carries it out by the alarm's own rules. */
public record AlarmActionPacket(int window, int order) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(window);
        buf.writeByte(order);
    }

    public static AlarmActionPacket decode(FriendlyByteBuf buf) {
        return new AlarmActionPacket(buf.readVarInt(), buf.readByte());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            Component said = apply(player);
            if (said != null) player.displayClientMessage(said, true);
        });
        ctx.get().setPacketHandled(true);
    }

    /** Carries it out: what it has to say, or null when there is nothing, or the player has no such screen open. */
    @Nullable
    public Component apply(@Nullable ServerPlayer player) {
        if (player == null || !(player.containerMenu instanceof AlarmMenu menu) || menu.containerId != window || menu.alarm() == null || !menu.stillValid(player)) return null;
        return menu.alarm().run(order, player);
    }
}
