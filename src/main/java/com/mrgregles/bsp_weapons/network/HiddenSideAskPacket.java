package com.mrgregles.bsp_weapons.network;

import java.util.function.Supplier;

import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

/** A client looks at a hidden base and asks whether it is of its own player's side. The answer is yes or no, never whose it is. */
public record HiddenSideAskPacket(BlockPos main) {
    private static final double REACH = 32;

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(main);
    }

    public static HiddenSideAskPacket decode(FriendlyByteBuf buf) {
        return new HiddenSideAskPacket(buf.readBlockPos());
    }

    /** What the server answers this player: yes only near a base of their side. */
    public static boolean answer(ServerPlayer player, BlockPos main) {
        return player.distanceToSqr(main.getX() + 0.5, main.getY() + 0.5, main.getZ() + 0.5) <= REACH * REACH && player.serverLevel().isLoaded(main)
                && player.serverLevel().getBlockEntity(main) instanceof HiddenBaseBlockEntity be && be.mayUse(player);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) WeaponsNetwork.CHANNEL.sendTo(new HiddenSidePacket(main, answer(player, main)), player.connection.connection, NetworkDirection.PLAY_TO_CLIENT);
        ctx.get().setPacketHandled(true);
    }
}
