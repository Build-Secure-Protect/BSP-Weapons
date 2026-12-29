package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.TurretHubView;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/** What a Hub's screen shows, for a player who has it open. Nothing in it is a rule. */
public record TurretHubViewPacket(int window, TurretHubView view) {
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<TurretHubViewPacket> SHOWN = p -> {
    };
    /** For a test: told of every one as it is sent. */
    public static BiConsumer<ServerPlayer, TurretHubViewPacket> SENT = (to, p) -> {
    };

    public static void send(ServerPlayer to, int window, TurretHubView view) {
        TurretHubViewPacket packet = new TurretHubViewPacket(window, view);
        WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), packet);
        SENT.accept(to, packet);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(window);
        view.write(buf);
    }

    public static TurretHubViewPacket decode(FriendlyByteBuf buf) {
        return new TurretHubViewPacket(buf.readVarInt(), TurretHubView.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        SHOWN.accept(this);
        ctx.get().setPacketHandled(true);
    }
}
