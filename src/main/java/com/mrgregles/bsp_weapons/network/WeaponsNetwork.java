package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** The mod's channel. Protocol 29 (whether a hidden base is of the viewer's side); 28 (what a Hub's pictures and levers show, and its hum); 25 (what a part takes in the second slot); 24 (the Component Factory). Protocol 21 (a turret's health and its wrench). Protocol 19 (a turret fired by hand); 18 (its base); 17 (the Turret Assembler); 16 (the turrets and their parts); 15 (a fabricating recipe's plasma); 14 (the fabricator's CARD slot and WRITE); 13 (the enhancer's action names the enchantment EXTRACT takes); 12 (a hit's marker to its shooter and the sparks where a shot struck); 11 (a weapon's moves: a shot, a reload begun, an overheat locked); 10 (the Siege Launcher's blast look); 9 (it added the Warhead kind, the Blast radius and a class's blast and rounds-only Cell; 8 the Arc Disruptor's pulse and its own overheat; 7 added what a class's slug goes through, its early shot, shove, kick and no sprinting, and the weapon on a player's back; 6 a hit on a Test Dummy; 5 it added a class's wear and hip-fire spread, the scope and the glint; 4 how a class fires): the part data to the client (2 added the augments, 3 the fabricator's costs, ingredients and signatures). Players need the same protocol as the server. */
public final class WeaponsNetwork {
    public static final String PROTOCOL = "32";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(BspWeapons.MODID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private WeaponsNetwork() {
    }

    public static void register() {
        CHANNEL.messageBuilder(WeaponDataPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(WeaponDataPacket::encode).decoder(WeaponDataPacket::decode).consumerNetworkThread(WeaponDataPacket::handle).add();
        CHANNEL.messageBuilder(AssemblerActionPacket.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AssemblerActionPacket::encode).decoder(AssemblerActionPacket::decode).consumerNetworkThread(AssemblerActionPacket::handle).add();
        CHANNEL.messageBuilder(EnhancerActionPacket.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder(EnhancerActionPacket::encode).decoder(EnhancerActionPacket::decode).consumerNetworkThread(EnhancerActionPacket::handle).add();
        CHANNEL.messageBuilder(FabricatorActionPacket.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder(FabricatorActionPacket::encode).decoder(FabricatorActionPacket::decode).consumerNetworkThread(FabricatorActionPacket::handle).add();
        CHANNEL.messageBuilder(ScopePacket.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ScopePacket::encode).decoder(ScopePacket::decode).consumerNetworkThread(ScopePacket::handle).add();
        CHANNEL.messageBuilder(GlintPacket.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GlintPacket::encode).decoder(GlintPacket::decode).consumerNetworkThread(GlintPacket::handle).add();
        CHANNEL.messageBuilder(DummyHitPacket.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DummyHitPacket::encode).decoder(DummyHitPacket::decode).consumerNetworkThread(DummyHitPacket::handle).add();
        CHANNEL.messageBuilder(BackCarryPacket.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BackCarryPacket::encode).decoder(BackCarryPacket::decode).consumerNetworkThread(BackCarryPacket::handle).add();
        CHANNEL.messageBuilder(BlastPacket.class, 8, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BlastPacket::encode).decoder(BlastPacket::decode).consumerNetworkThread(BlastPacket::handle).add();
        CHANNEL.messageBuilder(MotionPacket.class, 9, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MotionPacket::encode).decoder(MotionPacket::decode).consumerNetworkThread(MotionPacket::handle).add();
        CHANNEL.messageBuilder(HitPacket.class, 10, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(HitPacket::encode).decoder(HitPacket::decode).consumerNetworkThread(HitPacket::handle).add();
        CHANNEL.messageBuilder(StrikePacket.class, 11, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StrikePacket::encode).decoder(StrikePacket::decode).consumerNetworkThread(StrikePacket::handle).add();
        CHANNEL.messageBuilder(TurretAssemblerActionPacket.class, 12, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TurretAssemblerActionPacket::encode).decoder(TurretAssemblerActionPacket::decode).consumerMainThread(TurretAssemblerActionPacket::handle).add();
        CHANNEL.messageBuilder(TurretBaseActionPacket.class, 13, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TurretBaseActionPacket::encode).decoder(TurretBaseActionPacket::decode).consumerMainThread(TurretBaseActionPacket::handle).add();
        CHANNEL.messageBuilder(TurretTriggerPacket.class, 14, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TurretTriggerPacket::encode).decoder(TurretTriggerPacket::decode).consumerNetworkThread(TurretTriggerPacket::handle).add();
        CHANNEL.messageBuilder(TurretPosePacket.class, 15, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TurretPosePacket::encode).decoder(TurretPosePacket::decode).consumerNetworkThread(TurretPosePacket::handle).add();
        CHANNEL.messageBuilder(GunnerPacket.class, 16, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GunnerPacket::encode).decoder(GunnerPacket::decode).consumerNetworkThread(GunnerPacket::handle).add();
        CHANNEL.messageBuilder(TurretAiActionPacket.class, 17, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TurretAiActionPacket::encode).decoder(TurretAiActionPacket::decode).consumerMainThread(TurretAiActionPacket::handle).add();
        CHANNEL.messageBuilder(TurretOrdersPacket.class, 18, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TurretOrdersPacket::encode).decoder(TurretOrdersPacket::decode).consumerMainThread(TurretOrdersPacket::handle).add();
        CHANNEL.messageBuilder(TurretHealthPacket.class, 19, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TurretHealthPacket::encode).decoder(TurretHealthPacket::decode).consumerNetworkThread(TurretHealthPacket::handle).add();
        CHANNEL.messageBuilder(WrenchModePacket.class, 20, NetworkDirection.PLAY_TO_SERVER)
                .encoder(WrenchModePacket::encode).decoder(WrenchModePacket::decode).consumerNetworkThread(WrenchModePacket::handle).add();
        CHANNEL.messageBuilder(ComponentFactoryActionPacket.class, 21, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ComponentFactoryActionPacket::encode).decoder(ComponentFactoryActionPacket::decode).consumerMainThread(ComponentFactoryActionPacket::handle).add();
        CHANNEL.messageBuilder(TurretHubActionPacket.class, 22, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TurretHubActionPacket::encode).decoder(TurretHubActionPacket::decode).consumerMainThread(TurretHubActionPacket::handle).add();
        CHANNEL.messageBuilder(TurretHubViewPacket.class, 23, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TurretHubViewPacket::encode).decoder(TurretHubViewPacket::decode).consumerMainThread(TurretHubViewPacket::handle).add();
        CHANNEL.messageBuilder(GunnerOrderPacket.class, 24, NetworkDirection.PLAY_TO_SERVER)
                .encoder(GunnerOrderPacket::encode).decoder(GunnerOrderPacket::decode).consumerMainThread(GunnerOrderPacket::handle).add();
        CHANNEL.messageBuilder(TurretHubShowPacket.class, 25, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TurretHubShowPacket::encode).decoder(TurretHubShowPacket::decode).consumerNetworkThread(TurretHubShowPacket::handle).add();
        CHANNEL.messageBuilder(HiddenSideAskPacket.class, 26, NetworkDirection.PLAY_TO_SERVER)
                .encoder(HiddenSideAskPacket::encode).decoder(HiddenSideAskPacket::decode).consumerMainThread(HiddenSideAskPacket::handle).add();
        CHANNEL.messageBuilder(HiddenSidePacket.class, 27, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(HiddenSidePacket::encode).decoder(HiddenSidePacket::decode).consumerNetworkThread(HiddenSidePacket::handle).add();
        CHANNEL.messageBuilder(AlarmViewPacket.class, 28, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AlarmViewPacket::encode).decoder(AlarmViewPacket::decode).consumerMainThread(AlarmViewPacket::handle).add();
        CHANNEL.messageBuilder(AlarmActionPacket.class, 29, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AlarmActionPacket::encode).decoder(AlarmActionPacket::decode).consumerMainThread(AlarmActionPacket::handle).add();
    }

    /** On a join (one player) or a reload (everyone): the part data the client draws and reads. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        WeaponDataPacket packet = WeaponDataPacket.current();
        ServerPlayer player = event.getPlayer();
        if (player != null) CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        else CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
    }
}
