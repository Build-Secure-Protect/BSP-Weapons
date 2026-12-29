package com.mrgregles.bsp_weapons.network;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAiMenu;
import com.mrgregles.bsp_weapons.turret.TurretOrders;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** A click in the AI block's screen; the server checks the player has that block's screen open and may use it, and changes its own orders. What the player says is only which card, name or key it was, and for a card which tray it goes to. */
public record TurretAiActionPacket(BlockPos pos, int action, String what, boolean shoot) {
    public static final int MODE = 0, TEAM = 1, ALLIES = 2, OTHERS = 3, KIND = 4, SPARE_MOBS = 5, SHOOT_HOSTILE = 6, NAME = 7, UNNAME = 8, UPGRADE = 9;
    private static final int LONGEST = 256;

    /** Any click but one on a card. */
    public TurretAiActionPacket(BlockPos pos, int action, String what) {
        this(pos, action, what, false);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(action);
        buf.writeUtf(what, LONGEST);
        buf.writeBoolean(shoot);
    }

    public static TurretAiActionPacket decode(FriendlyByteBuf buf) {
        return new TurretAiActionPacket(buf.readBlockPos(), buf.readByte(), buf.readUtf(LONGEST), buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        apply(ctx.get().getSender());
        ctx.get().setPacketHandled(true);
    }

    private static void say(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message." + BspWeapons.MODID + ".turret_ai." + key, args), true);
    }

    /** Runs the click for {@code player}. */
    public void apply(@javax.annotation.Nullable ServerPlayer player) {
        if (player == null || !(player.containerMenu instanceof TurretAiMenu menu) || !menu.pos().equals(pos) || !menu.stillValid(player) || menu.blockEntity() == null) return;
        TurretAiBlockEntity ai = menu.blockEntity();
        TurretOrders orders = ai.orders();
        switch (action) {
            case MODE -> orders.mode("0".equals(what) ? TurretOrders.PLAYERS : "1".equals(what) ? TurretOrders.MOBS : "2".equals(what) ? TurretOrders.BOTH : orders.mode());
            case TEAM -> orders.team(shoot);
            case ALLIES -> orders.allies(shoot);
            case OTHERS -> orders.others(shoot);
            case KIND -> {
                ResourceLocation id = ResourceLocation.tryParse(what);
                if (id != null) orders.kind(id, shoot);
            }
            case SPARE_MOBS -> orders.spareAllMobs();
            case SHOOT_HOSTILE -> orders.shootAllHostile();
            case NAME -> {
                name(player, ai);
                return;
            }
            case UNNAME -> {
                try {
                    orders.drop(UUID.fromString(what));
                } catch (IllegalArgumentException e) {
                    return;
                }
            }
            case UPGRADE -> { // in the block's own hollow, so only by whoever stands at it; shoot is whether it goes in
                Component why = menu.hub() != null ? null : ai.upgrade(player, shoot);
                if (why != null) player.displayClientMessage(why, true);
                return;
            }
            default -> {
                return;
            }
        }
        ai.ordered();
    }

    /** A name is looked up here, not trusted: among those online first, then, without holding the server up, wherever it knows players from. */
    private void name(ServerPlayer player, TurretAiBlockEntity ai) {
        String name = what.strip();
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            say(player, "no_such_name", name.length() > 16 ? name.substring(0, 16) : name);
            return;
        }
        ServerPlayer online = player.server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            put(player, ai, name, Optional.of(online.getGameProfile()));
            return;
        }
        var cache = player.server.getProfileCache();
        if (cache == null) say(player, "no_such_name", name);
        else cache.getAsync(name, found -> player.server.execute(() -> put(player, ai, name, found)));
    }

    private void put(ServerPlayer player, TurretAiBlockEntity ai, String name, Optional<GameProfile> found) {
        // the answer may come later: the player must still be at it
        if (!(player.containerMenu instanceof TurretAiMenu menu) || menu.blockEntity() != ai || !menu.stillValid(player)) return;
        if (found.isEmpty() || found.get().getId() == null) say(player, "no_such_name", name);
        else if (!ai.orders().name(found.get().getId(), found.get().getName())) say(player, "names_full", TurretOrders.MOST_NAMES);
        else ai.ordered();
    }
}
