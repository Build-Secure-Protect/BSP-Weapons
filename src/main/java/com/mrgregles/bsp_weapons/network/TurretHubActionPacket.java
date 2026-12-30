package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.turret.TurretAiMenu;
import com.mrgregles.bsp_weapons.turret.TurretHubBlock;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

/**
 * A click in the Hub's screen: which key, for the turret on which base, and what it is to be from then on, never "the other way".
 * The server checks that the player has that Hub's screen open and may use it, and the Hub commands only what it has in reach.
 *
 * @param on   what a key that has two states is set to; for an upgrade, whether it goes in
 * @param slot the hollow, for {@link #UPGRADE}
 * @param name for {@link #NAME}
 * @param to   the turrets that take over the settings, for {@link #COPY}
 */
public record TurretHubActionPacket(BlockPos hub, int action, BlockPos base, boolean on, int slot, String name, List<BlockPos> to) {
    public static final int HOLD = 0, HOLD_ALL = 1, MARK = 2, NAME = 3, TRAYS = 4, COPY = 5, UPGRADE = 6, BACK = 7, TAKE = 8, HUM = 9;
    private static final int LONGEST = 64, MOST = 8;

    public static TurretHubActionPacket of(BlockPos hub, int action, BlockPos base, boolean on) {
        return new TurretHubActionPacket(hub, action, base, on, 0, "", List.of());
    }

    public static TurretHubActionPacket all(BlockPos hub, boolean on) {
        return of(hub, HOLD_ALL, hub, on);
    }

    public static TurretHubActionPacket hum(BlockPos hub, boolean on) {
        return of(hub, HUM, hub, on);
    }

    public static TurretHubActionPacket name(BlockPos hub, BlockPos base, String name) {
        return new TurretHubActionPacket(hub, NAME, base, false, 0, name, List.of());
    }

    public static TurretHubActionPacket copy(BlockPos hub, BlockPos from, List<BlockPos> to) {
        return new TurretHubActionPacket(hub, COPY, from, false, 0, "", to);
    }

    public static TurretHubActionPacket upgrade(BlockPos hub, int slot, boolean in) {
        return new TurretHubActionPacket(hub, UPGRADE, hub, in, slot, "", List.of());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(hub);
        buf.writeByte(action);
        buf.writeBlockPos(base);
        buf.writeBoolean(on);
        buf.writeByte(slot);
        buf.writeUtf(name, LONGEST);
        buf.writeCollection(to, FriendlyByteBuf::writeBlockPos);
    }

    public static TurretHubActionPacket decode(FriendlyByteBuf buf) {
        return new TurretHubActionPacket(buf.readBlockPos(), buf.readByte(), buf.readBlockPos(), buf.readBoolean(), buf.readByte(), buf.readUtf(LONGEST),
                buf.readCollection(FriendlyByteBuf.limitValue(ArrayList::new, MOST), FriendlyByteBuf::readBlockPos));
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
        if (player == null) return null;
        if (action == BACK) { // from the trays of one of its turrets, to the Hub they were opened at
            if (player.containerMenu instanceof TurretAiMenu menu && menu.hub() != null && menu.hub().getBlockPos().equals(hub) && menu.stillValid(player)) TurretHubBlock.open(player, menu.hub());
            return null;
        }
        if (!(player.containerMenu instanceof TurretHubMenu menu) || menu.hub() == null || !menu.pos().equals(hub) || !menu.stillValid(player)) return null;
        TurretHubBlockEntity it = menu.hub();
        return switch (action) {
            case HOLD -> it.hold(player, base, on);
            case HOLD_ALL -> {
                it.holdAll(player, on);
                yield null;
            }
            case MARK -> it.mark(player, base, on);
            case NAME -> it.rename(player, base, name);
            case TRAYS -> it.openTrays(player, base);
            case COPY -> it.copy(player, base, to);
            case TAKE -> it.take(player, base);
            case HUM -> {
                it.hum(player, on);
                yield null;
            }
            case UPGRADE -> it.upgrade(player, slot, on);
            default -> null;
        };
    }
}
