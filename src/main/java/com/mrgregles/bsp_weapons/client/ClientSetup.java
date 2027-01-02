package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.CatalystItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.RegistryObject;

/** Client-only wiring: the model tints (D48), the weapon's lamp models, the screens and renderers. Loaded on the client only; the server never touches this class. */
public final class ClientSetup {
    private ClientSetup() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(ClientSetup::onItemColours);
        modBus.addListener(ClientSetup::onClientSetup);
        modBus.addListener(WeaponPreview::registerModels);
        modBus.addListener(ArcRenderer::registerModels);
        modBus.addListener(ArcRenderer::modelsBaked);
        modBus.addListener(LauncherRenderer::registerModels);
        ThirdPersonMotion.init(); // the arm poses, made while the mod loads
        modBus.addListener(GrenadeItemRenderer::registerModels);
        modBus.addListener(RocketRenderer::registerModels);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(RocketRenderer::onRenderLevel);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(BlastLook::onRenderLevel);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, RocketWhistle::onJoin);
        com.mrgregles.bsp_weapons.network.BlastPacket.SHOWN = BlastLook::show;
        com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity.SHOWN = PlasmaBloom::show;
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(PlasmaBloom::onRenderLevel);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, PlasmaWhine::onJoin);
        com.mrgregles.bsp_weapons.network.MotionPacket.SHOWN = WeaponMotion::seen; // a weapon's moves, for the motion (WP-14)
        com.mrgregles.bsp_weapons.network.HitPacket.SHOWN = HitShow::marked; // the hit marker and the sparks (D599)
        com.mrgregles.bsp_weapons.network.StrikePacket.SHOWN = HitShow::struck;
        modBus.addListener(HitShow::register);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(WeaponMotionDriver::onRenderTick); // the aim's distance, once a frame
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(WeaponMotion::onClientTick); // the animation clock
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, ThirdPersonMotion::onRenderArm); // the own bare arm takes no aim
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(ThirdPersonMotion::onRenderPlayer);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.level.LevelEvent.Unload e) -> { if (e.getLevel().isClientSide()) WeaponMotion.forget(); });
        modBus.addListener(GrenadeItemRenderer::modelsBaked);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(GrenadeArc::onRenderLevel);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(ModEntities.LASER_BOLT.get(), LaserBoltRenderer::new);
            e.registerEntityRenderer(ModEntities.HEAVY_SLUG.get(), SlugRenderer::new);
            e.registerEntityRenderer(ModEntities.TURRET_SHOT.get(), TurretShotRenderer::new);
            e.registerEntityRenderer(ModEntities.TURRET_WRECK.get(), TurretWreckRenderer::new);
            e.registerEntityRenderer(ModEntities.EMP_PULSE.get(), PulseRenderer::new);
            e.registerEntityRenderer(ModEntities.BLAST_ROCKET.get(), RocketRenderer::new);
            e.registerEntityRenderer(ModEntities.SIEGE_SHELL.get(), SiegeShellRenderer::new);
            e.registerEntityRenderer(ModEntities.TEST_DUMMY.get(), TestDummyRenderer::new);
            e.registerEntityRenderer(ModEntities.ARC_GRENADE.get(), ArcGrenadeRenderer::new);
            e.registerEntityRenderer(ModEntities.PLASMA_GRENADE.get(), PlasmaGrenadeRenderer::new);
            e.registerEntityRenderer(ModEntities.PLASMA_POOL.get(), PlasmaPoolRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.WEAPON_FABRICATOR_ENTITY.get(), WeaponFabricatorRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.RANGE_TARGET_ENTITY.get(), RangeTargetRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.WEAPON_ENHANCER_ENTITY.get(), WeaponEnhancerRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.WEAPON_ASSEMBLER_ENTITY.get(), WeaponAssemblerRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.TURRET_ASSEMBLER_ENTITY.get(), TurretAssemblerRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.COMPONENT_FACTORY_ENTITY.get(), ComponentFactoryRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.TURRET_BASE_ENTITY.get(), TurretBaseRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.HIDDEN_BASE_ENTITY.get(), HiddenBaseRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.SIEGE_TURRET_ENTITY.get(), SiegeTurretRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.ALARM_ENTITY.get(), AlarmRenderer::new);
            e.registerBlockEntityRenderer(ModBlocks.TURRET_HUB_ENTITY.get(), TurretHubRenderer::new);
        });
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (String skin : e.getSkins()) {
                if (e.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer) renderer.addLayer(new ShoulderLayer(renderer));
            }
        });
        modBus.addListener(WeaponHud::register);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(WardenReach::onHighlight);
        ScopeClient.register(modBus);
        GunnerClient.register(modBus);
        HubHands.register();
        WrenchClient.register(modBus);
        TurretMeshes.register(modBus);
        HiddenBaseClient.register(modBus);
        // the ready cue (D245): a click, for the one holding the weapon only, on the tick its charge becomes complete
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ClientTickEvent e) -> {
            if (e.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
            var player = net.minecraft.client.Minecraft.getInstance().player;
            boolean full = player != null && WeaponItem.chargeShare(player) >= 1;
            if (full && !charged) player.playSound(com.mrgregles.bsp_weapons.registry.ModSounds.WEAPON_READY.get(), 1f, 1f);
            charged = full;
        });
        ScopeClient.CHARGE = () -> { var player = net.minecraft.client.Minecraft.getInstance().player; return player == null ? 0 : WeaponItem.chargeShare(player); };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> { PlanTab.forget(); TurretAssemblerScreen.forget(); com.mrgregles.bsp_weapons.weapon.BackCarry.forget(); BlastLook.forget(); PlasmaBloom.forget(); WeaponMotion.forget(); HitShow.forget(); });
        // the weight of a Siege Launcher (D536, D537) or a Siege turret (D906) slows the walk but does not narrow the view, as a slower walk otherwise does
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ComputeFovModifierEvent e) -> {
            var speed = e.getPlayer().getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            double kept = 1;
            for (var id : java.util.List.of(com.mrgregles.bsp_weapons.weapon.LauncherWalk.MODIFIER, com.mrgregles.bsp_weapons.item.SiegeWeight.MODIFIER)) {
                var weight = speed == null ? null : speed.getModifier(id);
                if (weight != null) kept *= 1 + weight.getAmount();
            }
            float walk = e.getPlayer().getAbilities().getWalkingSpeed();
            if (kept == 1 || walk <= 0 || kept <= 0) return;
            double with = speed.getValue(), without = with / kept;
            double share = (without / walk + 1) / (with / walk + 1); // the game's own factor, (speed / walk + 1) / 2, without the weight over with it
            // the event's figure is the raw one eased towards 1 by the FOV Effects setting: only the weight's eased part is taken back out
            double scale = net.minecraft.client.Minecraft.getInstance().options.fovEffectScale().get();
            if (Double.isFinite(share) && share > 0) e.setNewFovModifier((float) (e.getNewFovModifier() + scale * e.getFovModifier() * (share - 1)));
        });
        // the game slows a player who is using an item to a fifth, as with a drawn bow; firing a held weapon is not that
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.MovementInputUpdateEvent e) -> {
            if (e.getEntity().isUsingItem() && !e.getEntity().isPassenger() && e.getEntity().getUseItem().getItem() instanceof WeaponItem
                    && !WeaponItem.charges(e.getEntity().getUseItem())) { // charging is a bow-drawer's pace (D207)
                e.getInput().leftImpulse *= 5;
                e.getInput().forwardImpulse *= 5;
            }
        });
    }

    private static boolean charged;
    private static final int TINT_STACKS = 16; // a full hotbar, an offhand and a few carriers' weapons in one frame
    private static final Object[] tintTags = new Object[TINT_STACKS];
    private static final net.minecraft.world.item.Item[] tintItems = new net.minecraft.world.item.Item[TINT_STACKS];
    private static final long[] tintTicks = new long[TINT_STACKS];
    private static final int[][] tints = new int[TINT_STACKS][WeaponItem.TINT_COUNT];
    private static int tintLast, tintNext;

    /**
     * A pistol has about two hundred tinted quads: its colours are worked out once per stack and tick, not per quad.
     * The last few stacks are kept, so a weapon in a hand, one on a back and another carrier's do not push each other out
     * within a frame.
     */
    private static int weaponTint(net.minecraft.world.item.ItemStack stack, int tint) {
        long now = WeaponItem.CLIENT_TIME.getAsLong();
        Object tag = stack.getTag();
        int at = -1;
        if (tintItems[tintLast] == stack.getItem() && tintTags[tintLast] == tag && tintTicks[tintLast] == now) at = tintLast;
        else for (int i = 0; i < TINT_STACKS; i++) if (tintItems[i] == stack.getItem() && tintTags[i] == tag && tintTicks[i] == now) { at = i; break; }
        if (at < 0) {
            at = tintNext;
            tintNext = (tintNext + 1) % TINT_STACKS;
            tintItems[at] = stack.getItem(); tintTags[at] = tag; tintTicks[at] = now;
            WeaponItem.colours(stack, tints[at]);
        }
        tintLast = at;
        return tint >= 0 && tint < tints[at].length ? tints[at][tint] : 0xFFFFFF;
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(ModBlocks.WEAPON_ASSEMBLER_MENU.get(), WeaponAssemblerScreen::new);
            MenuScreens.register(ModBlocks.WEAPON_ENHANCER_MENU.get(), WeaponEnhancerScreen::new);
            MenuScreens.register(ModBlocks.WEAPON_FABRICATOR_MENU.get(), WeaponFabricatorScreen::new);
            MenuScreens.register(ModBlocks.FARADAY_WARDEN_MENU.get(), FaradayWardenScreen::new);
            MenuScreens.register(ModBlocks.TURRET_ASSEMBLER_MENU.get(), TurretAssemblerScreen::new);
            MenuScreens.register(ModBlocks.COMPONENT_FACTORY_MENU.get(), ComponentFactoryScreen::new);
            MenuScreens.register(ModBlocks.TURRET_BASE_MENU.get(), TurretBaseScreen::new);
            MenuScreens.register(ModBlocks.HIDDEN_BASE_MENU.get(), HiddenBaseScreen::new);
            MenuScreens.register(ModBlocks.SIEGE_TURRET_MENU.get(), SiegeTurretScreen::new);
            MenuScreens.register(ModBlocks.ALARM_MENU.get(), AlarmScreen::new);
            MenuScreens.register(ModBlocks.TURRET_AI_MENU.get(), TurretAiScreen::new);
            MenuScreens.register(ModBlocks.TURRET_HUB_MENU.get(), TurretHubScreen::new);
            // the weapon's model is picked by how many chips it carries and which stock it has: one model for each number of lit breech lamps and each stock
            for (var w : ModItems.WEAPON_ITEMS) {
                net.minecraft.client.renderer.item.ItemProperties.register(w.get(), new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "chips"), (stack, level, entity, seed) -> WeaponItem.lampCount(stack));
                net.minecraft.client.renderer.item.ItemProperties.register(w.get(), new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "stock"), (stack, level, entity, seed) -> WeaponItem.stockShape(stack));
                net.minecraft.client.renderer.item.ItemProperties.register(w.get(), new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "emitter"), (stack, level, entity, seed) -> WeaponItem.emitterShape(stack));
                // a shoulder weapon held by a player is drawn by the shoulder layer, not in the hand (D366): only one the layer does draw
                net.minecraft.client.renderer.item.ItemProperties.register(w.get(), new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "shouldered"), (stack, level, entity, seed) -> entity instanceof net.minecraft.world.entity.player.Player && WeaponItem.onShoulder(stack) ? 1 : 0);
            }
        });
        // the nodes on a weapon's model fill with the charge of whoever is holding that very weapon, this player or another (D244)
        WeaponItem.CHARGE_OF = stack -> {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return 0;
            for (var player : level.players()) if (player.isUsingItem() && player.getUseItem() == stack) return WeaponItem.chargeShare(player);
            return 0;
        };
        // a launcher's strakes brighten while whoever holds that very launcher keeps its trigger held (D542)
        WeaponItem.GUIDING_OF = stack -> {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null || !WeaponItem.launcher(stack)) return false;
            for (var player : level.players()) if (player.isUsingItem() && player.getUseItem() == stack) return true;
            return false;
        };
        WeaponItem.CLIENT_TIME = () -> { var level = net.minecraft.client.Minecraft.getInstance().level; return level == null ? 0 : level.getGameTime(); };
    }

    /** Tint index 0 is the material on a part and tint index 1 the glow of a turret part's cells, tint index 1 the tier glow on a core, 0 and 1 the crystal and its edges on a chip; other faces have their own textures. */
    private static void onItemColours(RegisterColorHandlersEvent.Item event) {
        for (RegistryObject<PartItem> p : ModItems.PARTS) {
            event.register((stack, tint) -> tint == 0 ? PartItem.colourOf(stack) : tint == 1 ? PartItem.glowOf(stack) : 0xFFFFFF, p.get());
        }
        event.register((stack, tint) -> tint == 1 ? com.mrgregles.bsp_weapons.item.TurretWrenchItem.modeOf(stack).colour : 0xFFFFFF, ModItems.TURRET_WRENCH.get());
        event.register((stack, tint) -> tint == 1 ? CoreItem.colourOf(stack) : 0xFFFFFF, ModItems.WEAPON_CORE.get());
        for (var w : ModItems.WEAPON_ITEMS) event.register(ClientSetup::weaponTint, w.get());
        for (var c : ModItems.CATALYST_ITEMS) event.register((stack, tint) -> tint == 2 ? CatalystItem.colourOf(stack) : 0xFFFFFF, c.get());
        event.register((stack, tint) -> tint == 0 || tint == 1 ? AugmentChipItem.colourOf(stack) : 0xFFFFFF, ModItems.AUGMENT_CHIP.get());
    }
}
