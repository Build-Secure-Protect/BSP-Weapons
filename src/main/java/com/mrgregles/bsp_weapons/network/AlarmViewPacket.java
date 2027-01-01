package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.alarm.AlarmView;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/** What an alarm's open screen shows, as it changes, to the player who has it open. */
public record AlarmViewPacket(int window, AlarmView view) {
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<AlarmViewPacket> SHOWN = p -> {
    };
    /** For a test: told of every one as it is sent. */
    public static BiConsumer<ServerPlayer, AlarmViewPacket> SENT = (to, p) -> {
    };

    public static void send(ServerPlayer to, int window, AlarmView view) {
        AlarmViewPacket packet = new AlarmViewPacket(window, view);
        WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), packet);
        SENT.accept(to, packet);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(window);
        view.write(buf);
    }

    public static AlarmViewPacket decode(FriendlyByteBuf buf) {
        return new AlarmViewPacket(buf.readVarInt(), AlarmView.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        SHOWN.accept(this);
        ctx.get().setPacketHandled(true);
    }
}
