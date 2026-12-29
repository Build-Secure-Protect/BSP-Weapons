package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mrgregles.bsp_weapons.network.ScopePacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.weapon.Glints;
import com.mrgregles.bsp_weapons.weapon.ScopeView;
import com.mrgregles.bsp_weapons.weapon.Scoping;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * Looking down a scope, on the client (D208, D221, D222, D233 to D239): the key that switches it, the wheel that zooms,
 * the narrowed field of view and the slowed mouse, the Split Rails frame in place of the weapon and the crosshair, and
 * the glints of others' scopes. The server is asked each time and reminded once a second; what it holds decides a shot's
 * Spread, what is drawn here is only this player's view.
 */
public final class ScopeClient {
    public static final KeyMapping KEY = new KeyMapping("key.bsp_weapons.scope", KeyConflictContext.IN_GAME, InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, "key.categories.bsp_weapons");
    /** How full the weapon's charge is, 0 to 1: lights the frame's five nodes. A weapon that does not charge shows none. */
    public static DoubleSupplier CHARGE = () -> 0;

    private static final int BAND = 34, RAIL = 6, EDGE = 2, FRAME = BAND + RAIL + EDGE;
    private static final int DARK = 0xFF05070A, PRONG = 0xFF6B4FA3, GOLD_EDGE = 0xFFD9B23A, NODE_OFF = 0xFF123B36, NODE_ON = 0xFF7CFFE6, NODE_FULL = 0xFFFFD23A,
            AIM = 0xFFFF6B5C, TICK = 0xFF0B0F14, TEAL = 0xFF19D3B0;

    private static boolean scoped;
    private static final Map<Item, Double> wanted = new HashMap<>();
    private static double sheetZoom = 1, zoom = 1, zoomO = 1, open, openO;
    private static int beat;
    private static boolean haveLook;
    private static float lastYaw, lastPitch;
    private static String readout = "";
    private static double readoutOf = -1;

    private ScopeClient() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(KEY));
        modBus.addListener((RegisterGuiOverlaysEvent e) -> e.registerBelowAll("scope", ScopeClient::draw));
        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener(ScopeClient::onMouseButton);
        bus.addListener(ScopeClient::onKey);
        bus.addListener(ScopeClient::onScroll);
        bus.addListener(ScopeClient::onClientTick);
        bus.addListener(ScopeClient::onRenderTick);
        bus.addListener(ScopeClient::onFov);
        bus.addListener((RenderHandEvent e) -> { if (open > 0.5) e.setCanceled(true); });
        bus.addListener((RenderGuiOverlayEvent.Pre e) -> { if (open > 0.5 && e.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) e.setCanceled(true); });
        bus.addListener(ScopeClient::onLevelStage);
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> forget());
        bus.addListener((ClientPlayerNetworkEvent.Clone e) -> { if (scoped) set(false); });
    }

    public static boolean scoped() {
        return scoped;
    }

    /** Whether the scope is open far enough that the game's crosshair is hidden and its aim dot is the mark. */
    public static boolean crosshairHidden() {
        return open > 0.5;
    }

    /** Leaving a server: nothing of the scope, its remembered settings or the glints goes with the player. */
    private static void forget() {
        scoped = false;
        wanted.clear();
        zoom = zoomO = 1;
        open = openO = 0;
        haveLook = false;
        Glints.clear();
    }

    private static void set(boolean on) {
        scoped = on;
        beat = 0;
        if (Minecraft.getInstance().getConnection() != null) WeaponsNetwork.CHANNEL.sendToServer(new ScopePacket(on));
    }

    /** The key was pressed in the world: with a weapon that has a scope in hand it switches the scope and the press goes no further. */
    private static boolean pressed() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator() || GunnerClient.manning()) return false;
        if (Scoping.scopeWeapon(mc.player).isEmpty()) return false;
        set(!scoped);
        return true;
    }

    private static void onMouseButton(InputEvent.MouseButton.Pre e) {
        if (e.getAction() == GLFW.GLFW_PRESS && KEY.matchesMouse(e.getButton()) && pressed()) e.setCanceled(true); // so the middle button does not also pick a block
    }

    private static void onKey(InputEvent.Key e) {
        if (e.getAction() == GLFW.GLFW_PRESS && KEY.matches(e.getKey(), e.getScanCode())) pressed();
    }

    private static void onScroll(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (!scoped || mc.screen != null || mc.player == null) return;
        ItemStack weapon = Scoping.scopeWeapon(mc.player);
        if (weapon.isEmpty()) return;
        int notches = e.getScrollDelta() > 0 ? 1 : e.getScrollDelta() < 0 ? -1 : 0;
        double top = Scoping.zoomOf(weapon);
        wanted.put(weapon.getItem(), ScopeView.step(wanted.getOrDefault(weapon.getItem(), ScopeView.lowest(top)), top, notches));
        e.setCanceled(true); // the wheel zooms; the hotbar stays where it is
    }

    private static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        LocalPlayer player = Minecraft.getInstance().player;
        while (KEY.consumeClick()) { /* presses are taken as they happen, above */ }
        zoomO = zoom;
        openO = open;
        if (player == null) {
            scoped = false;
            zoom = 1;
            open = 0;
            return;
        }
        ItemStack weapon = scoped ? Scoping.scopeWeapon(player) : ItemStack.EMPTY;
        if (scoped && (weapon.isEmpty() || !player.isAlive() || player.isSpectator() || GunnerClient.manning())) set(false); // a gunner's hands are on the turret
        double target = 1;
        if (scoped) {
            sheetZoom = Scoping.zoomOf(weapon);
            target = ScopeView.clamp(wanted.getOrDefault(weapon.getItem(), ScopeView.lowest(sheetZoom)), sheetZoom);
            if (++beat % 20 == 0) WeaponsNetwork.CHANNEL.sendToServer(new ScopePacket(true)); // the server forgets easily; it is told again each second
        }
        zoom += (target - zoom) * 0.5; // about three ticks to arrive
        if (Math.abs(target - zoom) < 0.01) zoom = target;
        open = Mth.clamp(open + (scoped ? 0.34 : -0.34), 0, 1);
    }

    private static void onFov(ViewportEvent.ComputeFov e) {
        double z = Mth.lerp(e.getPartialTick(), zoomO, zoom);
        if (z > 1.001 && e.usedConfiguredFov()) e.setFOV(ScopeView.fov(e.getFOV(), z));
    }

    /**
     * The mouse slows with the zoom. The game has turned the player by the mouse just before each frame; the share of
     * that turn the zoom takes away is turned back here, before the frame is drawn.
     */
    private static void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            haveLook = false;
            return;
        }
        float yaw = player.getYRot(), pitch = player.getXRot();
        if (haveLook && zoom > 1.001 && mc.screen == null) {
            float dy = yaw - lastYaw, dp = pitch - lastPitch;
            if ((dy != 0 || dp != 0) && Math.abs(dy) < 60 && Math.abs(dp) < 60) { // a larger jump is not the mouse
                float backY = dy - (float) ScopeView.turn(dy, zoom), backP = dp - (float) ScopeView.turn(dp, zoom);
                player.setYRot(yaw - backY);
                player.yRotO -= backY;
                player.setXRot(pitch - backP);
                player.xRotO -= backP;
                yaw = player.getYRot();
                pitch = player.getXRot();
            }
        }
        lastYaw = yaw;
        lastPitch = pitch;
        haveLook = true;
    }

    /** The Split Rails frame (D222): the prongs above and below slide in, five nodes on the upper one, a dot for the aim, the zoom at the upper right. */
    private static void draw(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        double o = Mth.lerp(partial, openO, open);
        if (o <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        int off = (int) Math.round((1 - o) * FRAME), cx = width / 2, cy = height / 2;
        g.fill(0, -off, width, BAND - off, DARK);
        g.fill(0, BAND - off, width, BAND + RAIL - off, PRONG);
        g.fill(0, BAND + RAIL - off, width, FRAME - off, GOLD_EDGE);
        g.fill(0, height - BAND + off, width, height + off, DARK);
        g.fill(0, height - BAND - RAIL + off, width, height - BAND + off, PRONG);
        g.fill(0, height - FRAME + off, width, height - BAND - RAIL + off, GOLD_EDGE);
        double charge = Mth.clamp(CHARGE.getAsDouble(), 0, 1);
        for (int i = 0; i < 5; i++) {
            int x = cx - 100 + i * 46;
            g.fill(x, 12 - off, x + 16, 22 - off, charge * 5 > i ? (charge >= 1 ? NODE_FULL : NODE_ON) : NODE_OFF);
        }
        if (o < 0.9) return;
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, AIM);
        g.fill(cx - 14, cy, cx - 6, cy + 1, TICK);
        g.fill(cx + 7, cy, cx + 15, cy + 1, TICK);
        double shown = Math.round(Mth.lerp(partial, zoomO, zoom) * 10) / 10.0;
        if (shown != readoutOf) { // the words once a change, not once a frame
            readoutOf = shown;
            readout = String.format(Locale.ROOT, "%.1fx", shown);
        }
        g.drawString(mc.font, readout, width - 6 - mc.font.width(readout), 13, TEAL, false);
    }

    /** Others' glints (D224): a four-pointed spark where the server says one is, the same size on screen at any distance, twinkling about once a second. */
    private static void onLevelStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        long now = System.currentTimeMillis();
        var glints = Glints.alight(now);
        if (glints.isEmpty()) return;
        Vec3 cam = e.getCamera().getPosition();
        double twinkle = 0.55 + 0.45 * Math.sin(now / 1000.0 * 6.3);
        PoseStack pose = e.getPoseStack();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Glints.Glint glint : glints) {
            Vec3 at = glint.at().subtract(cam);
            double distance = Math.max(2, at.length());
            float arm = (float) (distance * 0.022 * (0.3 + 0.7 * twinkle)), thin = (float) (distance * 0.0022);
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(e.getCamera().rotation());
            Matrix4f m = pose.last().pose();
            quad(buffer, m, -arm, -thin, arm, thin, 255, 255, 255);
            quad(buffer, m, -thin, -arm, thin, arm, 255, 255, 255);
            quad(buffer, m, -thin * 3, -thin * 3, thin * 3, thin * 3, 255, 243, 220);
            for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) quad(buffer, m, sx * thin * 5 - thin, sy * thin * 5 - thin, sx * thin * 5 + thin, sy * thin * 5 + thin, 255, 210, 58);
            pose.popPose();
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void quad(BufferBuilder buffer, Matrix4f m, float x0, float y0, float x1, float y1, int r, int g, int b) {
        buffer.vertex(m, x0, y0, 0).color(r, g, b, 255).endVertex();
        buffer.vertex(m, x1, y0, 0).color(r, g, b, 255).endVertex();
        buffer.vertex(m, x1, y1, 0).color(r, g, b, 255).endVertex();
        buffer.vertex(m, x0, y1, 0).color(r, g, b, 255).endVertex();
    }
}
