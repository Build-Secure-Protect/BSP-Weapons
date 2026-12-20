package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.weapon.HitLook;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.Collection;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A hit of the shooter's that landed (D599): sent to the shooter alone, so their crosshair flashes the marker in the shot's
 * colour. Nothing in it is a rule: the hit is the server's.
 */
public record HitPacket(int colour) {
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<HitPacket> SHOWN = p -> {
    };
    /** For a test: told of every marker as it is sent, and to whom. */
    public static BiConsumer<ServerPlayer, HitPacket> SENT = (to, p) -> {
    };

    public HitPacket {
        colour &= 0xFFFFFF;
    }

    /**
     * Shows {@code shooter} the marker if any of {@code hurt} (the living things a hit was let land on) is someone else: once
     * for all one burst or blast hurt (a slug passing through several is a hit on each). A shooter who is no player, a machine's
     * stand-in player, one who has died or one who has left is shown nothing.
     */
    public static void mark(Entity shooter, Collection<? extends LivingEntity> hurt, int colour) {
        if (!(shooter instanceof ServerPlayer player) || player instanceof net.minecraftforge.common.util.FakePlayer
                || player.connection == null || !player.isAlive() || player.hasDisconnected() || hurt == null) return;
        for (LivingEntity target : hurt) {
            if (!HitLook.marks(player, target)) continue;
            HitPacket packet = new HitPacket(colour);
            WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            SENT.accept(player, packet);
            return;
        }
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(colour);
    }

    public static HitPacket decode(FriendlyByteBuf buf) {
        return new HitPacket(buf.readInt());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
