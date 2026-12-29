package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.factory.ComponentFactoryMenu;
import com.mrgregles.bsp_weapons.factory.TurretComponent;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** A click in the Component Factory's screen: what a line ({@code which}) is to make, or a port to turn. The server checks the player has that machine's screen open and in reach, and runs it by its own rules; a refusal goes back as the action-bar message. */
public record ComponentFactoryActionPacket(BlockPos pos, int action, int which, int component) {
    public static final int CHOOSE = 0, PORT = 1;

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(action);
        buf.writeByte(which);
        buf.writeByte(component);
    }

    public static ComponentFactoryActionPacket decode(FriendlyByteBuf buf) {
        return new ComponentFactoryActionPacket(buf.readBlockPos(), buf.readByte(), buf.readByte(), buf.readByte());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        Component why = apply(player);
        if (why != null) player.displayClientMessage(why, true);
        ctx.get().setPacketHandled(true);
    }

    /** Runs the click for {@code player}: the refusal, or null when it ran or the player has no such screen open. */
    @Nullable
    public Component apply(@Nullable ServerPlayer player) {
        if (player == null || player.isSpectator() || !(player.containerMenu instanceof ComponentFactoryMenu menu) || !menu.pos().equals(pos) || !menu.stillValid(player)) return null;
        if (action == CHOOSE) return menu.blockEntity().choose(which, TurretComponent.byNumber(component), player);
        if (action == PORT) menu.blockEntity().turnPort(which);
        return null;
    }
}
