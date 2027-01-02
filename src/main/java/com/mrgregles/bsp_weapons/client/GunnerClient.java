package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.GunnerOrderPacket;
import com.mrgregles.bsp_weapons.network.GunnerPacket;
import com.mrgregles.bsp_weapons.network.TurretPosePacket;
import com.mrgregles.bsp_weapons.network.TurretTriggerPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import java.util.List;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.ShellPath;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretMount;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * Firing a turret by hand, as its gunner sees it (D702, D755, D756): the view from over the barrels, turned as freely as the mouse,
 * the Sight Ring round the crosshair and the corners that show where the barrels point as they catch up. The player's body stays
 * where it stood and stands still. The server turns the gun and fires it; nothing here decides anything.
 */
public final class GunnerClient {
    private static final int GOLD = 0xFFC79A4A, TEXT = 0xFFECEAE4, SOFT = 0xFFA9ABAD, OFF = 0xFF55595D, TROUGH = 0xFF3A3D41, DARK = 0xCC0E0F10, WARM = 0xFFD98A3A, HOT = 0xFFE8622C, LOCKED = 0xFFFF4A2C, FAR = 0xFF8F9295, BRASS = 0xFFB08A46;
    /** The ring's radius, the ticks of its heat and the seconds the way out is shown, in the gui's own pixels. */
    private static final int RING = 40, TICKS = 22, TIP_TICKS = 100, WHEEL_TICKS = 4;
    private static final Set<net.minecraft.resources.ResourceLocation> HIDDEN = Set.of(VanillaGuiOverlay.CROSSHAIR.id(), VanillaGuiOverlay.HOTBAR.id(), VanillaGuiOverlay.EXPERIENCE_BAR.id(), VanillaGuiOverlay.ITEM_NAME.id(), VanillaGuiOverlay.JUMP_BAR.id());

    @Nullable
    private static BlockPos at;
    private static int rounds, charge, ticks, mined;
    /** Whether the trigger was last told to be down, and whether the click that took the controls has been let go. */
    private static boolean pulled, ready;
    private static double fov = 70;
    /** What one who fires from a Hub is told besides, the look they had at its console, and ticks until the wheel counts again. */
    @Nullable
    private static GunnerPacket.AtHub hub;
    @Nullable
    private static float[] before;
    private static int wheel;
    private static final int RINGS = 40;
    /** The share of its barrels' rise by which the camera of a gun that throws shells rises. */
    private static final float RISE = 0.15f;
    @Nullable
    private static TurretSheet sheet;
    private static ItemStack sheetOf = ItemStack.EMPTY;
    private static int sheetKnown;
    private static ItemStack round = ItemStack.EMPTY, shell = ItemStack.EMPTY;
    /** Where the shells of the Siege turret they fire would come down a tick ago and by now, or null where no ground is loaded. */
    @Nullable
    private static ShellPath.Landing landed, lands;

    private GunnerClient() {
    }

    public static void register(IEventBus modBus) {
        GunnerPacket.SHOWN = GunnerClient::told;
        TurretPosePacket.SHOWN = p -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.isLoaded(p.pos()) && mc.level.getBlockEntity(p.pos()) instanceof TurretBaseBlockEntity base) {
                TurretNoise.told(base, p);
                base.gun().told(p);
                SiegeBeamLight.told(base);
            }
        };
        modBus.addListener((RegisterGuiOverlaysEvent e) -> e.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "gunner", GunnerClient::draw));
        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase != TickEvent.Phase.END) return;
            tick();
            TurretNoise.tick();
            SiegeNoise.tick();
            HiddenBaseNoise.tick();
            HubHum.onTick();
            AlarmSirens.tick();
        });
        bus.addListener(EventPriority.LOWEST, GunnerClient::still);
        bus.addListener(EventPriority.HIGHEST, (InputEvent.InteractionKeyMappingTriggered e) -> {
            if (at == null) return;
            e.setCanceled(true);
            e.setSwingHand(false);
        });
        bus.addListener(EventPriority.HIGHEST, (InputEvent.MouseScrollingEvent e) -> {
            if (at == null || hub == null || Minecraft.getInstance().screen != null) return;
            e.setCanceled(true);
            if (wheel > 0 || e.getScrollDelta() == 0) return;
            wheel = WHEEL_TICKS;
            order(e.getScrollDelta() < 0 ? GunnerOrderPacket.NEXT : GunnerOrderPacket.BEFORE);
        });
        bus.addListener((RenderHandEvent e) -> { if (at != null) e.setCanceled(true); });
        bus.addListener((RenderHighlightEvent.Block e) -> { if (at != null) e.setCanceled(true); });
        bus.addListener((RenderGuiOverlayEvent.Pre e) -> { if (at != null && HIDDEN.contains(e.getOverlay().id())) e.setCanceled(true); });
        bus.addListener(EventPriority.LOWEST, (ViewportEvent.ComputeFov e) -> { if (at != null && e.usedConfiguredFov()) fov = e.getFOV(); });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> gone());
        bus.addListener((ClientPlayerNetworkEvent.Clone e) -> gone());
    }

    /** Whether this player is firing a turret. */
    public static boolean manning() {
        return at != null;
    }

    /** Whether it is this turret they fire: what stands before their eyes is drawn fainter to them. */
    static boolean manning(BlockPos base) {
        return base.equals(at);
    }

    private static void gone() {
        at = null;
        hub = null;
        before = null;
    }

    private static void order(int order) {
        if (Minecraft.getInstance().getConnection() != null) WeaponsNetwork.CHANNEL.sendToServer(new GunnerOrderPacket(order));
    }

    private static void told(GunnerPacket p) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (p.pos() != null && !p.pos().equals(at)) {
            ticks = 0;
            // pressed before word of the change came: the turret they came to has heard of it, and must hear that it ended
            if (pulled && at != null && Minecraft.getInstance().getConnection() != null) WeaponsNetwork.CHANNEL.sendToServer(new TurretTriggerPacket(false));
            pulled = ready = false;
            while (Minecraft.getInstance().options.keyJump.consumeClick()) ; // jumps from before they took it
            if (p.hub() != null && player != null) {
                if (before == null) before = new float[]{player.getYRot(), player.getXRot()};
                face(player, p.hub().yaw(), p.hub().pitch());
            }
        }
        if (p.hub() == null && before != null) {
            if (player != null && p.pos() == null) face(player, before[0], before[1]); // back at the console
            before = null;
        }
        if (p.hub() != null) { // what is heard at the console, by the one whose ears are at the turret
            if (!p.pos().equals(at)) heard(hub == null ? ModSounds.HUB_TAKE : ModSounds.HUB_NEXT);
            else if (hub != null && p.hub().volley() && !hub.volley()) heard(ModSounds.HUB_VOLLEY);
        }
        hub = p.hub();
        at = p.pos();
        rounds = p.rounds();
        charge = p.charge();
        mined = p.mined();
    }

    private static void heard(net.minecraftforge.registries.RegistryObject<net.minecraft.sounds.SoundEvent> sound) {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound.get(), 1, 1));
    }

    private static void face(LocalPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = player.yHeadRot = player.yHeadRotO = yaw;
        player.xRotO = pitch;
    }

    @Nullable
    private static TurretBaseBlockEntity base() {
        return at(at);
    }

    @Nullable
    private static TurretBaseBlockEntity at(@Nullable BlockPos at) {
        Minecraft mc = Minecraft.getInstance();
        return at != null && mc.level != null && mc.player != null && mc.level.isLoaded(at) && mc.level.getBlockEntity(at) instanceof TurretBaseBlockEntity base && TurretItem.specOf(base.turret()) != null ? base : null;
    }

    /** Where the camera stands while a turret is fired, or null to leave it with the player. Asked by CameraMixin each frame. */
    @Nullable
    public static Vec3 eye() {
        TurretBaseBlockEntity base = base();
        if (base == null) return null;
        TurretSpec spec = TurretItem.specOf(base.turret());
        TurretAim.Pose pose = base.gun().shown();
        return TurretAim.eye(base.getLevel(), base, spec, pose);
    }

    /** How far down the camera looks when the gunner looks {@code down}, in degrees: over a gun that throws shells it rises only a little as the barrels do, so that the place they come down stays in sight. */
    public static float tipped(float down) {
        TurretBaseBlockEntity base = base();
        return base == null || hangs(base) || !TurretLook.lobs(TurretItem.specOf(base.turret())) ? down : down > 0 ? down : down * RISE;
    }

    /** Whether it hangs from a ceiling, where its gunner looks out from under its barrels. */
    private static boolean hangs(TurretBaseBlockEntity base) {
        return base.mount().facing() == net.minecraft.core.Direction.DOWN;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (at == null || mc.player == null) return;
        ticks++;
        landed = lands;
        TurretBaseBlockEntity base = base();
        lands = base == null || sheet == null || !TurretLook.lobs(TurretItem.specOf(base.turret())) ? null : lands(base);
        if (wheel > 0) wheel--;
        if (hub != null && mc.screen == null) while (mc.options.keyJump.consumeClick()) order(hub.volley() ? GunnerOrderPacket.ALONE : GunnerOrderPacket.VOLLEY);
        if (base != null && TurretLook.lobs(TurretItem.specOf(base.turret()))) // no looking further than its barrels tip
            mc.player.setXRot(hangs(base) ? Mth.clamp(mc.player.getXRot(), (float) Math.toDegrees(ShellPath.LOWEST), (float) Math.toDegrees(ShellPath.HIGHEST))
                    : Mth.clamp(mc.player.getXRot(), (float) -Math.toDegrees(ShellPath.HIGHEST), (float) -Math.toDegrees(ShellPath.LOWEST)));
        boolean down = mc.screen == null && (mc.options.keyUse.isDown() || mc.options.keyAttack.isDown());
        if (!down) ready = true; // the click that took the controls does not fire
        boolean pull = down && ready;
        if (pull != pulled && mc.getConnection() != null) WeaponsNetwork.CHANNEL.sendToServer(new TurretTriggerPacket(pull));
        pulled = pull;
    }

    /** Where a shell from the middle of its barrels comes down as they point now. */
    @Nullable
    private static ShellPath.Landing lands(TurretBaseBlockEntity base) {
        TurretSpec spec = TurretItem.specOf(base.turret());
        TurretAim.Pose pose = base.gun().pose();
        List<Vector3f> mouths = TurretLook.mouths(spec);
        float z = mouths.isEmpty() ? 0 : mouths.get(0).z;
        return ShellPath.lands(base.getLevel(), TurretAim.place(base.stand(), base.mount(), spec, pose, 0, 0, z), ShellPath.thrown(TurretAim.way(base.mount(), pose), ShellPath.speed(sheet.get(Stat.RANGE))), base.getBlockPos());
    }

    /** The ring a blast will fill where the shells come down, with a post over its middle; seen through what is in the way. */
    private static void landing(Fan fan, Camera camera, float partial, double radius, int colour, int width, int height) {
        if (lands == null) return;
        Vec3 eye = camera.getPosition(), at = landed == null || landed.at().distanceToSqr(lands.at()) > 400 ? lands.at() : landed.at().lerp(lands.at(), partial);
        double[] last = null;
        for (int i = 0; i <= RINGS; i++) {
            double a = Math.PI * 2 * i / RINGS;
            double[] p = project(camera, at.add(Math.cos(a) * radius, 0.1, Math.sin(a) * radius).subtract(eye), width, height);
            if (p != null && last != null) fan.line(last, p, 1.2, colour);
            last = p;
        }
        for (int i = 0; i < 4; i++) { // four short marks inwards, and the post
            double x = i == 0 ? 1 : i == 1 ? -1 : 0, z = i == 2 ? 1 : i == 3 ? -1 : 0;
            fan.line(project(camera, at.add(x * radius, 0.1, z * radius).subtract(eye), width, height), project(camera, at.add(x * radius * 0.6, 0.1, z * radius * 0.6).subtract(eye), width, height), 1.2, colour);
        }
        fan.line(project(camera, at.subtract(eye), width, height), project(camera, at.add(0, 3, 0).subtract(eye), width, height), 1.2, colour);
    }

    /** The body stands still. Sneaking is left alone: the server sees it and lets the gunner go. */
    private static void still(MovementInputUpdateEvent e) {
        if (at == null) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = false;
    }

    // ---- the Sight Ring

    private static void draw(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        TurretBaseBlockEntity base = base();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (base == null || player == null || mc.options.hideGui) return;
        if (base.turret() != sheetOf || sheetKnown != WeaponData.changes()) {
            sheetOf = base.turret();
            sheetKnown = WeaponData.changes();
            sheet = base.sheet();
        }
        if (sheet == null) return;
        TurretSpec spec = TurretItem.specOf(base.turret());
        TurretMount mount = base.mount();
        TurretAim.Pose pose = base.gun().shown();
        double heat = base.gun().heat(), cx = width / 2.0, cy = height / 2.0;
        boolean lobs = TurretLook.lobs(spec), beams = TurretLook.beams(spec);
        double sight = beams ? sheet.get(Stat.RANGE) : TurretAim.SIGHT;
        if (lobs) heat = Mth.clamp(base.gun().sinceFired() * sheet.get(Stat.FIRE_RATE), 0, 1); // it does not heat: the arc fills as it loads
        boolean locked = base.gun().locked(), fired = sheet.rounds() > 0;
        long now = mc.level == null ? 0 : mc.level.getGameTime();

        int heatColour = lobs ? heat < 1 ? 0xFFC8C4BA : GOLD : locked ? LOCKED : heat > 0.75 ? HOT : heat > 0.4 ? WARM : GOLD;
        Fan fan = new Fan(g.pose().last().pose(), cx, cy);
        for (int i = 0; i < TICKS; i++) {
            double a = 200 + 140.0 * i / (TICKS - 1);
            fan.spoke(a, RING - 4, RING + 4, 2, DARK);
            fan.spoke(a, RING - 3, RING + 3, 1, i < heat * TICKS ? heatColour : OFF);
        }
        double left = fired ? (double) rounds / (TurretBaseBlockEntity.RACK * (lobs ? ModItems.SIEGE_SHELL : ModItems.TURRET_ROUND).get().getMaxStackSize()) : (double) charge / Math.max(1, base.energy().getMaxEnergyStored());
        fan.arc(122, 172, RING - 3, RING + 3, DARK);
        fan.arc(123, 171, RING - 1.5, RING + 1.5, TROUGH);
        fan.arc(123, 123 + 48 * Mth.clamp(left, 0, 1), RING - 1.5, RING + 1.5, fired ? BRASS : 0xFF000000 | TurretItem.glowOf(base.turret()));

        // what is left of the turret, and round it what its shield has
        double whole = base.health().left();
        fan.arc(8, 58, RING - 3, RING + 3, DARK);
        fan.arc(9, 57, RING - 1.5, RING + 1.5, TROUGH);
        fan.arc(57 - 48 * whole, 57, RING - 1.5, RING + 1.5, health(whole));
        if (sheet.get(Stat.SHIELD) > 0) {
            fan.arc(9, 57, RING + 4.5, RING + 6, TROUGH);
            fan.arc(57 - 48 * base.health().shieldShare(sheet), 57, RING + 4.5, RING + 6, 0xFF000000 | TurretItem.glowOf(base.turret()));
        }

        // where the barrels point, seen from where the gunner looks
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition(), look = player.getViewVector(partial);
        Vec3 pivot = TurretAim.pivot(base.stand(), mount, spec, pose), under = TurretAim.sighted(player.level(), eye, look, sight, at, mount, player), mark = TurretAim.sighted(player.level(), pivot, TurretAim.way(mount, pose), sight, at, mount, player);
        TurretAim.Pose asked = lobs ? TurretAim.towards(mount, look, true, pose) : pose;
        boolean on = lobs ? TurretAim.way(mount, pose).dot(TurretAim.way(mount, ShellPath.held(asked))) > 0.99985 : TurretAim.way(mount, pose).dot(under.subtract(pivot).normalize()) > 0.99985, far = lobs ? lands == null : mark.distanceTo(pivot) > sheet.get(Stat.RANGE);
        double[] p = project(camera, mark.subtract(eye), width, height);
        if (!lobs) fan.box(cx - 1, cy - 1, 2, 2, TEXT);
        if (beams && mined > 0) { // how far through the block it is: the game shows its cracks only from close by
            fan.arc(-90, 270, 10, 13, DARK);
            fan.arc(-90, -90 + 3.6 * mined, 10.75, 12.25, GOLD);
        }
        if (lobs) landing(fan, camera, partial, sheet.get(Stat.BLAST_RADIUS), on ? GOLD : SOFT, width, height);
        else if (p != null) corners(fan, Mth.clamp(p[0], 14, width - 14), Mth.clamp(p[1], 14, height - 14), on ? 5 : 8, far ? FAR : GOLD);
        // in a volley: a mark for each turret that fires along, gold as soon as its barrels are on the point
        if (hub != null && hub.volley()) {
            int n = hub.along().size();
            for (int i = 0; i < n; i++) {
                double x = cx - n * 5 + i * 10 + 1;
                fan.box(x - 1, 27, 10, 5, DARK);
                fan.box(x, 28, 8, 3, bears(hub.along().get(i), under));
            }
        }
        fan.done();

        var font = mc.font;
        if (hub != null) {
            Component name = hub.name().isEmpty() ? Component.translatable("gui." + BspWeapons.MODID + ".turret_hub.unnamed", hub.place() + 1) : Component.literal(hub.name());
            int n = hub.along().size();
            middle(g, !hub.volley() ? name : n == 0 ? words("volley_empty", name) : words("volley", name, n), cx, 14, hub.volley() && n > 0 ? GOLD : TEXT);
        }
        String count = fired ? String.format(java.util.Locale.ROOT, "%,d", rounds) : charge / 1000 + "k FE";
        int tx = (int) cx - 40, ty = (int) cy + 34;
        if (fired) {
            if (round.isEmpty()) {
                round = new ItemStack(ModItems.TURRET_ROUND.get());
                shell = new ItemStack(ModItems.SIEGE_SHELL.get());
            }
            g.renderItem(lobs ? shell : round, tx - 18, ty - 5);
            g.drawString(font, count, tx, ty, rounds < sheet.rounds() ? HOT : TEXT, true);
        } else g.drawString(font, count, tx - font.width(count) + 10, ty, TEXT, true);
        if (locked) {
            if (now / 4 % 2 == 0) middle(g, words("overheated"), cx, cy - 56, LOCKED);
        } else if (fired ? rounds < sheet.rounds() : charge < (beams && !base.gun().burning() ? Math.min(base.energy().getMaxEnergyStored(), sheet.energy() * 20) : sheet.energy())) middle(g, lobs ? words("no_shells") : words(fired ? "no_rounds" : "no_power"), cx, cy - 56, HOT);
        if (lobs && lands != null) middle(g, words("lands", (int) Math.round(Math.sqrt(lands.at().subtract(pivot).horizontalDistanceSqr()))), cx, cy + 50, on ? GOLD : SOFT);
        else if (far) middle(g, lobs ? words("lands_nowhere") : words("too_far"), cx, cy + (lobs ? 50 : 16), FAR);
        if (!lobs && (beams ? tipsNot(mount, under.subtract(pivot), pose) : !mount.reaches(under.subtract(pivot), sheet.fullCircle()))) middle(g, words("end_of_turn"), cx, cy + 50, GOLD);
        if (hub != null && ticks < TIP_TICKS * 2 && undrawn(mc, player)) middle(g, words("undrawn"), cx, height - 88, HOT);
        if (ticks < TIP_TICKS && hub != null) middle(g, words("at_hub", mc.options.keyJump.getTranslatedKeyMessage()), cx, height - 76, SOFT);
        if (ticks < TIP_TICKS) middle(g, Component.translatable("hud." + BspWeapons.MODID + ".gunner.let_go", mc.options.keyShift.getTranslatedKeyMessage()), cx, height - 64, SOFT);
    }

    /** Whether a Siege turret's barrels cannot tip as far as this way lies. */
    private static boolean tipsNot(TurretMount mount, Vec3 way, TurretAim.Pose now) {
        TurretAim.Pose to = TurretAim.towards(mount, way, true, now);
        return Math.abs(to.up() - ShellPath.held(to).up()) > 0.01;
    }

    /** Whether the turret stands where this game draws no ground: it draws only so many chunks round the player's body, wherever they look from. */
    private static boolean undrawn(Minecraft mc, LocalPlayer player) {
        int far = Math.max(Math.abs((at.getX() >> 4) - player.chunkPosition().x), Math.abs((at.getZ() >> 4) - player.chunkPosition().z));
        return far >= mc.options.getEffectiveRenderDistance();
    }

    /** The colour a turret's health is shown in: pale, amber from three fifths down, red from three tenths. */
    static int health(double left) {
        return left > 0.6 ? 0xFFD8D5CC : left > 0.3 ? 0xFFFFB65C : 0xFFFF7059;
    }

    private static Component words(String key, Object... args) {
        return Component.translatable("hud." + BspWeapons.MODID + ".gunner." + key, args);
    }

    /** The colour of a turret that fires along: gold on the point, red while it is locked, grey as it turns or where it cannot reach. */
    private static int bears(BlockPos where, Vec3 to) {
        TurretBaseBlockEntity base = at(where);
        if (base == null) return OFF;
        if (base.gun().locked()) return LOCKED;
        TurretSpec spec = TurretItem.specOf(base.turret());
        TurretAim.Pose pose = base.gun().shown();
        if (TurretLook.lobs(spec)) { // a shell goes there in an arc
            TurretSheet of = base.sheet();
            ShellPath.Lay lay = of == null ? null : ShellPath.onto(base.stand(), base.mount(), spec, ShellPath.speed(of.get(Stat.RANGE)), to, pose);
            return lay != null && TurretAim.way(base.mount(), pose).dot(TurretAim.way(base.mount(), lay.pose())) > 0.99985 ? GOLD : OFF;
        }
        return TurretAim.way(base.mount(), pose).dot(to.subtract(TurretAim.pivot(base.stand(), base.mount(), spec, pose)).normalize()) > 0.99985 ? GOLD : OFF;
    }

    private static void middle(GuiGraphics g, Component text, double x, double y, int colour) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, text, (int) x - font.width(text) / 2, (int) y, colour, true);
    }

    /** Four corners round the place the barrels point at. */
    private static void corners(Fan fan, double x, double y, int r, int colour) {
        for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
            fan.box(x + sx * r - (sx > 0 ? 3 : 0), y + sy * r, 4, 1, colour);
            fan.box(x + sx * r, y + sy * r - (sy > 0 ? 3 : 0), 1, 4, colour);
        }
    }

    /** Where on the screen something {@code off} from the camera is seen, or null when it is behind it. */
    @Nullable
    private static double[] project(Camera camera, Vec3 off, int width, int height) {
        Vector3f d = off.toVector3f(), ahead = camera.getLookVector(), up = camera.getUpVector(), left = camera.getLeftVector();
        double deep = d.dot(ahead);
        if (deep < 0.05) return null;
        double k = height / 2.0 / Math.tan(Math.toRadians(fov) / 2) / deep;
        return new double[]{width / 2.0 - d.dot(left) * k, height / 2.0 - d.dot(up) * k};
    }

    /** Plain coloured shapes about a centre, all in one draw. Angles are degrees, clockwise from the right. */
    static final class Fan {
        private final BufferBuilder out = Tesselator.getInstance().getBuilder();
        private final Matrix4f pose;
        private final double cx, cy;

        Fan(Matrix4f pose, double cx, double cy) {
            this.pose = pose;
            this.cx = cx;
            this.cy = cy;
            out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        }

        private void put(double x, double y, int c) {
            out.vertex(pose, (float) x, (float) y, 0).color(c >> 16 & 255, c >> 8 & 255, c & 255, c >>> 24).endVertex();
        }

        void box(double x, double y, double w, double h, int c) {
            put(x, y, c);
            put(x, y + h, c);
            put(x + w, y + h, c);
            put(x + w, y, c);
        }

        /** A line between two places on the screen; none where either is behind the camera. */
        void line(@Nullable double[] a, @Nullable double[] b, double wide, int c) {
            if (a == null || b == null) return;
            double x = b[0] - a[0], y = b[1] - a[1], n = Math.sqrt(x * x + y * y);
            if (n < 1e-3 || n > 4000) return;
            double ox = -y / n * wide / 2, oy = x / n * wide / 2;
            put(a[0] + ox, a[1] + oy, c);
            put(a[0] - ox, a[1] - oy, c);
            put(b[0] - ox, b[1] - oy, c);
            put(b[0] + ox, b[1] + oy, c);
        }

        void spoke(double degrees, double from, double to, double half, int c) {
            double a = Math.toRadians(degrees), x = Math.cos(a), y = Math.sin(a);
            put(cx + x * from + y * half, cy + y * from - x * half, c);
            put(cx + x * from - y * half, cy + y * from + x * half, c);
            put(cx + x * to - y * half, cy + y * to + x * half, c);
            put(cx + x * to + y * half, cy + y * to - x * half, c);
        }

        void arc(double a, double b, double from, double to, int c) {
            int n = (int) Math.ceil((b - a) / 6);
            for (int i = 0; i < n; i++) {
                double p = Math.toRadians(a + (b - a) * i / n), q = Math.toRadians(a + (b - a) * (i + 1) / n);
                put(cx + Math.cos(p) * from, cy + Math.sin(p) * from, c);
                put(cx + Math.cos(q) * from, cy + Math.sin(q) * from, c);
                put(cx + Math.cos(q) * to, cy + Math.sin(q) * to, c);
                put(cx + Math.cos(p) * to, cy + Math.sin(p) * to, c);
            }
        }

        void done() {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(out.end());
            RenderSystem.enableCull();
        }
    }
}
