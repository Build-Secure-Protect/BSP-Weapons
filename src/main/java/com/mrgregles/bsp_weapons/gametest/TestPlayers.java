package com.mrgregles.bsp_weapons.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import java.util.UUID;

/**
 * Server players for tests, as in the other BSP mods. {@link GameTestHelper#makeMockServerPlayerInLevel()} gives its
 * connection no channel, and Forge's packet listener touches the channel in its constructor, so this builds the player
 * on an in-memory netty channel instead. Packets sent to the player go nowhere. A mock player is not in the server's
 * player list, so nothing broadcast reaches it and {@code getPlayer(uuid)} does not find it; add it with
 * {@code level.addNewPlayer} when a test needs it in {@code level.players()}.
 */
public final class TestPlayers {
    private static int counter;

    private TestPlayers() {
    }

    public static ServerPlayer mockServerPlayer(GameTestHelper h) {
        return mockServerPlayer(h, new GameProfile(UUID.randomUUID(), "wp_test_" + (++counter)));
    }

    /** The same, as the player with this profile: another entity for a player who has left and come back. */
    public static ServerPlayer mockServerPlayer(GameTestHelper h, GameProfile profile) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection); // registers and activates the handler, which gives the connection its channel
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), profile);
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player);
        return player;
    }

    /**
     * Puts a test's player in a game mode without telling the other mods: a test's player never logged in, and a mod
     * that keeps its own record of each player (LuckPerms, when the optional BSP mods are loaded) has none for it.
     */
    public static void setMode(ServerPlayer player, net.minecraft.world.level.GameType mode) {
        player.gameMode.changeGameModeForPlayer(mode);
    }

    /**
     * Removes every mob standing in this test's own space. The test world is kept between runs, so a mob a test spawned
     * and left is there again next time, on the same spot as the new one.
     */
    public static void removeMobs(GameTestHelper h) {
        removeMobsExcept(h);
    }

    /** The same, sparing the mobs named. */
    public static void removeMobsExcept(GameTestHelper h, net.minecraft.world.entity.Mob... keep) {
        java.util.List<net.minecraft.world.entity.Mob> kept = java.util.Arrays.asList(keep);
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(h.absolutePos(new net.minecraft.core.BlockPos(0, 0, 0)), h.absolutePos(new net.minecraft.core.BlockPos(24, 10, 24)));
        h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, box).stream().filter(m -> !kept.contains(m)).forEach(net.minecraft.world.entity.Entity::discard);
    }
}
