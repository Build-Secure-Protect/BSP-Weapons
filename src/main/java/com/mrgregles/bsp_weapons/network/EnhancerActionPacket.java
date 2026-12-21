package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.enhancer.Enhancing;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * A click on a key in the enhancer's screen, with the chosen socket (R21) and, for EXTRACT, the chosen enchantment by its
 * id, so a list changed meanwhile never takes another one (D630); the server checks the player has that enhancer's screen
 * open and runs the operation. A refusal, or a notice such as a chip burning out, goes back as the action-bar message.
 */
public record EnhancerActionPacket(BlockPos pos, int action, int socket, @javax.annotation.Nullable net.minecraft.resources.ResourceLocation enchantment) {
    public EnhancerActionPacket(BlockPos pos, int action, int socket) {
        this(pos, action, socket, null);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(action);
        buf.writeByte(socket);
        buf.writeUtf(enchantment == null ? "" : enchantment.toString(), 256);
    }

    public static EnhancerActionPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int action = buf.readByte(), socket = buf.readByte();
        String id = buf.readUtf(256);
        return new EnhancerActionPacket(pos, action, socket, id.isEmpty() ? null : net.minecraft.resources.ResourceLocation.tryParse(id));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            Enhancing.Report report = apply(player);
            if (report != null && report.message() != null) player.displayClientMessage(report.message(), true);
        });
        ctx.get().setPacketHandled(true);
    }

    /** Runs the click for {@code player} on the server: only with this enhancer's screen open and in reach; null when it is not. */
    @javax.annotation.Nullable
    public Enhancing.Report apply(@javax.annotation.Nullable ServerPlayer player) {
        if (player == null || !(player.containerMenu instanceof WeaponEnhancerMenu menu) || !menu.pos().equals(pos) || !menu.stillValid(player)) return null;
        return menu.blockEntity().run(action, socket, enchantment);
    }
}
