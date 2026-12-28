package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.TurretAssemblerMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/** A click on BUILD or TAKE APART in the Turret Assembler's screen; the server checks the player has that machine's screen open and in reach, and runs it by its own rules. A refusal goes back as the action-bar message. */
public record TurretAssemblerActionPacket(BlockPos pos, int action) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(action);
    }

    public static TurretAssemblerActionPacket decode(FriendlyByteBuf buf) {
        return new TurretAssemblerActionPacket(buf.readBlockPos(), buf.readByte());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            Component why = apply(player);
            if (why != null) player.displayClientMessage(why, true);
        });
        ctx.get().setPacketHandled(true);
    }

    /** Runs the click for {@code player}: the refusal, or null when it ran or the player has no such screen open. */
    @Nullable
    public Component apply(@Nullable ServerPlayer player) {
        if (player == null || !(player.containerMenu instanceof TurretAssemblerMenu menu) || !menu.pos().equals(pos) || !menu.stillValid(player)) return null;
        return menu.blockEntity().run(action);
    }
}
