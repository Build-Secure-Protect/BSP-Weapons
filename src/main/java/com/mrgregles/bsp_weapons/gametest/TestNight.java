package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The tests are run at night: the test server's worlds are set to midnight and their clocks stopped before the first
 * test, so nothing a test stands under the sky burns, whatever hour the saved test world was left at. Only the test
 * server is touched; a game's own server keeps its time.
 */
@Mod.EventBusSubscriber(modid = BspWeapons.MODID)
public final class TestNight {
    public static final long MIDNIGHT = 18000;

    private TestNight() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!(event.getServer() instanceof GameTestServer server)) return;
        server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        for (ServerLevel level : server.getAllLevels()) level.setDayTime(MIDNIGHT);
    }
}
