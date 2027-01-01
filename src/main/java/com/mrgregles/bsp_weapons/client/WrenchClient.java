package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.network.TurretHealthPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.network.WrenchModePacket;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The Turret Wrench in a player's hand: the wheel changes its mode while they sneak, and the Dial (D784) stands round the crosshair,
 * the three modes in an arc over it, the health of the turret they look at as a ring inside and what a click would do under it.
 * What a click does is the server's to say. Also here: what the server tells every client of a turret's health.
 */
public final class WrenchClient {
    private static final int LIT = 0xEB141516, DARK = 0x9E141516, TROUGH = 0xB3141516, TEXT = 0xFFECEAE4, BAD = 0xFFFF7059, OFF = 0xFF9A9EA2;
    /** The arc of modes and the ring of health, in the gui's own pixels. */
    private static final int ARC = 36, RING = 22;
    /** Each mode's picture, nine pixels square: an arrow round, an arrow up from a tray, a spanner. */
    private static final String[][] ICONS = {
            {"..####.#.", ".#....##.", "#....###.", "#........", "#.......#", "........#", ".###....#", ".##....#.", ".#.####.."},
            {"....#....", "...###...", "..#####..", "....#....", "....#....", "#...#...#", "#.......#", "#.......#", "#########"},
            {".....##..", "....#....", "....#...#", "....##.##", "...#####.", "..###....", ".###.....", "###......", ".#......."}};

    /** Milliseconds from one change of mode to the next. */
    private static final long STEP = 120;
    private static long stepped;

    private WrenchClient() {
    }

    public static void register(IEventBus modBus) {
        TurretHealthPacket.SHOWN = p -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.isLoaded(p.pos()) && mc.level.getBlockEntity(p.pos()) instanceof TurretBaseBlockEntity base) base.health().told(p);
        };
        modBus.addListener((RegisterGuiOverlaysEvent e) -> e.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "turret_wrench", WrenchClient::draw));
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, WrenchClient::onScroll);
        WrenchMotion.register();
    }

    private static void onScroll(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null || player.isSpectator() || GunnerClient.manning() || !player.isShiftKeyDown() || e.getScrollDelta() == 0) return;
        ItemStack wrench = TurretWrenchItem.held(player);
        if (wrench.isEmpty() || mc.getConnection() == null) return;
        e.setCanceled(true); // the hotbar stays where it is
        if (Util.getMillis() - stepped < STEP) return; // a trackpad sends many small turns for one
        stepped = Util.getMillis();
        boolean back = e.getScrollDelta() > 0;
        TurretWrenchItem.Mode[] modes = TurretWrenchItem.Mode.values();
        TurretWrenchItem.setMode(wrench, modes[Math.floorMod(TurretWrenchItem.modeOf(wrench).ordinal() + (back ? -1 : 1), modes.length)]); // seen at once; the server does the same
        WeaponsNetwork.CHANNEL.sendToServer(new WrenchModePacket(back));
        player.playSound(SoundEvents.SPYGLASS_USE, 0.6f, 1.6f);
    }

    /** What a click would do, and whether it would be refused. */
    private record Job(Component words, boolean bad) {
    }

    private static void draw(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui || player.isSpectator() || GunnerClient.manning() || !mc.options.getCameraType().isFirstPerson()) return;
        ItemStack wrench = TurretWrenchItem.held(player);
        if (wrench.isEmpty()) return;
        TurretWrenchItem.Mode mode = TurretWrenchItem.modeOf(wrench);
        TurretBaseBlockEntity base = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? TurretBaseBlockEntity.of(mc.level, hit.getBlockPos()) : null;
        if (com.mrgregles.bsp_weapons.turret.HiddenBaseBlock.unknown(base, player)) base = null; // it passes for the block it looks like
        double cx = width / 2.0, cy = height / 2.0;
        TurretWrenchItem.Mode[] modes = TurretWrenchItem.Mode.values();
        GunnerClient.Fan fan = new GunnerClient.Fan(g.pose().last().pose(), cx, cy);
        for (TurretWrenchItem.Mode m : modes) {
            double mid = 270 + (m.ordinal() - 1) * 56;
            boolean on = m == mode;
            fan.arc(mid - 25, mid + 25, ARC - (on ? 7 : 6), ARC + (on ? 7 : 6), on ? LIT : DARK);
            if (on) fan.arc(mid - 25, mid + 25, ARC + 7, ARC + 8.5, 0xFF000000 | m.colour);
        }
        if (base != null && !base.turret().isEmpty()) {
            double left = base.health().left();
            fan.arc(-90, 270, RING - 1.5, RING + 1.5, TROUGH);
            if (left > 0) fan.arc(-90, -90 + 360 * left, RING - 1, RING + 1, GunnerClient.health(left));
        }
        for (TurretWrenchItem.Mode m : modes) {
            double a = Math.toRadians(270 + (m.ordinal() - 1) * 56);
            int x = (int) Math.round(cx + Math.cos(a) * ARC - 4.5), y = (int) Math.round(cy + Math.sin(a) * ARC - 4.5), colour = m == mode ? 0xFF000000 | m.colour : OFF;
            String[] rows = ICONS[m.ordinal()];
            for (int r = 0; r < rows.length; r++) for (int c = 0; c < rows[r].length(); c++) if (rows[r].charAt(c) == '#') fan.box(x + c, y + r, 1, 1, colour);
        }
        fan.done();
        int y = (int) cy + RING + 8;
        middle(g, mode.title(), width, y, 0xFF000000 | mode.colour);
        if (base == null) return;
        // what is in a shut one a client is not told, so there it promises nothing
        if (mode != TurretWrenchItem.Mode.TURN && base instanceof com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity it && it.shut()) return;
        Job job = job(base, mode, player);
        middle(g, job.words, width, y + 11, job.bad ? BAD : TEXT);
    }

    private static Job job(TurretBaseBlockEntity base, TurretWrenchItem.Mode mode, LocalPlayer player) {
        ItemStack turret = base.turret();
        boolean free = player.isCreative();
        int wait = free ? 0 : (base.health().fight() + 19) / 20;
        if (mode == TurretWrenchItem.Mode.TURN) return new Job(words("turn"), false);
        if (mode == TurretWrenchItem.Mode.PICK_UP) {
            if (turret.isEmpty()) return new Job(words("take_base"), false);
            return wait > 0 && base.standing() ? new Job(words("wait", wait), true) : new Job(words(base instanceof com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity && base.standing() ? "fold" : "take_turret"), false);
        }
        if (turret.isEmpty()) return new Job(words("no_turret"), true);
        if (TurretItem.hurtOf(turret) <= 0) return new Job(words("whole"), false);
        if (wait > 0) return new Job(words("wait", wait), true);
        WeaponMaterial metal = metal(turret);
        if (free || metal == null) return new Job(TurretWrenchItem.Mode.REPAIR.title(), false);
        String ingot = TurretBaseBlockEntity.ingotName(metal).getString().toUpperCase(Locale.ROOT);
        return TurretBaseBlockEntity.ingot(player, metal).isEmpty() ? new Job(words("missing", ingot), true) : new Job(words("uses", ingot), false);
    }

    @Nullable
    private static WeaponMaterial metal(ItemStack turret) {
        TurretSpec spec = TurretItem.specOf(turret);
        PartSpec chassis = spec == null ? null : spec.part(PartKind.CHASSIS);
        return chassis == null ? null : WeaponData.material(chassis.material());
    }

    private static Component words(String key, Object... args) {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_wrench." + key, args);
    }

    private static void middle(GuiGraphics g, Component text, int width, int y, int colour) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, text, (width - font.width(text)) / 2, y, colour, true);
    }
}
