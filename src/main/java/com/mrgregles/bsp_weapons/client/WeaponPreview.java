package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Plan;
import com.mrgregles.bsp_weapons.assembler.WeaponSeats;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.EnumMap;
import java.util.Map;

/**
 * The PLAN tab's weapon (D273): the planned weapon drawn in a window of the screen from its frame, its Core and each
 * fitted part's own model, each at its seat ({@link WeaponSeats}), so a part's shape, its metal's colour and the Core's
 * glow all show. It turns by itself until it is dragged, and a part that has just changed flies in to its place.
 */
final class WeaponPreview {
    /** Which way each kind of piece comes in from, in voxels at the start of its flight. */
    private static final Map<PartKind, Vec3> FLY = new EnumMap<>(Map.of(PartKind.BARREL, new Vec3(0, 0, 26), PartKind.CELL, new Vec3(0, -14, 0),
            PartKind.GRIP, new Vec3(0, -16, -8), PartKind.OPTIC, new Vec3(0, 16, -4), PartKind.CORE, new Vec3(0, 20, 0), PartKind.STOCK, new Vec3(0, 0, -24), PartKind.WARHEAD, new Vec3(0, 0, 26)));
    private static final ResourceLocation CORE = new ResourceLocation(BspWeapons.MODID, "weapon_core");
    /** How long a piece's flight lasts, and how fast the weapon turns by itself, in turns of a radian a second. */
    private static final float FLIGHT_SECONDS = 0.35f, TURN = 0.35f, TILT_DEGREES = 14;

    private final Map<PartKind, String> shown = new EnumMap<>(PartKind.class);
    private final Map<PartKind, Float> flight = new EnumMap<>(PartKind.class);
    /** A cell is drawn a little small: on the pistol it shares voxels with the grip and the trigger, which the one-piece weapon model
     * settles by letting the later part win; two models in one place would flicker, so the cell sits just inside the others. */
    private static final float CELL_TUCK = 0.97f;
    private boolean started;
    private float spin = 0.45f;
    private boolean turning = true;
    private long last = System.nanoTime();

    /** The frames' models are not items: the game is asked to load them by name. */
    static void registerModels(net.minecraftforge.client.event.ModelEvent.RegisterAdditional event) {
        for (String weapon : WeaponSeats.frames()) {
            ResourceLocation model = WeaponSeats.frameModel(new ResourceLocation(BspWeapons.MODID, weapon));
            if (model != null) event.register(model);
        }
    }

    /** A drag across the window turns the weapon by hand and stops it turning by itself. */
    void drag(double dx) {
        turning = false;
        spin += (float) dx * 0.024f;
    }

    private static String key(PartSpec p) {
        return p.type() + "|" + p.material();
    }

    /** Notes which pieces differ from the last frame, and sends each on its flight. */
    private void follow(Plan plan) {
        String core = "core" + plan.tier();
        if (shown.containsKey(PartKind.CORE) && !core.equals(shown.get(PartKind.CORE))) flight.put(PartKind.CORE, 1f);
        shown.put(PartKind.CORE, core);
        for (PartKind kind : PartKind.values()) {
            if (kind == PartKind.CORE) continue;
            PartSpec p = plan.slots().contains(kind) ? plan.part(kind) : null;
            String now = p == null ? null : key(p);
            String was = shown.get(kind);
            if (now == null) shown.remove(kind);
            else {
                if (started && !now.equals(was)) flight.put(kind, 1f); // a changed piece, or one put into an empty slot
                shown.put(kind, now);
            }
        }
        started = true;
    }

    void render(GuiGraphics g, int x, int y, int w, int h, Plan plan) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        if (turning) spin += dt * TURN;
        follow(plan);
        flight.replaceAll((k, f) -> Math.max(0, f - dt / FLIGHT_SECONDS));
        ResourceLocation pattern = plan.pattern();
        com.mrgregles.bsp_weapons.parts.Pattern planned = com.mrgregles.bsp_weapons.data.WeaponData.pattern(pattern);
        if (planned != null && planned.onBack() && com.mrgregles.bsp_weapons.weapon.ShoulderFit.of(pattern) != null) {
            whole(g, x, y, w, h, plan, com.mrgregles.bsp_weapons.weapon.ShoulderFit.of(pattern));
            return;
        }
        WeaponSeats.Box frame = WeaponSeats.frameBox(pattern);
        ResourceLocation frameModel = WeaponSeats.frameModel(pattern);
        if (frame == null || frameModel == null) return; // a weapon with no frame of its own: the window stays empty
        // everything that will be drawn, to fit it in the window about its own middle
        WeaponSeats.Box whole = frame;
        WeaponSeats.Box coreBox = WeaponSeats.core(pattern);
        if (coreBox != null) whole = whole.with(coreBox);
        for (PartKind kind : plan.slots()) {
            PartSpec p = plan.part(kind);
            WeaponSeats.Box b = p == null ? null : WeaponSeats.seated(pattern, kind, p.type());
            if (b != null) whole = whole.with(b);
        }
        Vec3 middle = whole.centre();
        float length = (float) Math.max(40, whole.z1() - whole.z0()), height = (float) Math.max(20, whole.y1() - whole.y0());
        float scale = Math.min(w * 0.84f / length, h * 0.78f / height);

        Minecraft mc = Minecraft.getInstance();
        ItemRenderer items = mc.getItemRenderer();
        PoseStack pose = g.pose();
        g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        pose.pushPose();
        pose.translate(x + w / 2f, y + h / 2f, 200);
        pose.mulPoseMatrix(new Matrix4f().scaling(1, -1, 1)); // the screen's y runs down, a model's up: as the game does for an item in a slot
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(TILT_DEGREES));
        pose.mulPose(Axis.YP.rotation(spin + (float) Math.PI / 2)); // forward (+z) to the screen's right when the turn is nothing
        pose.translate(-middle.x, -middle.y, -middle.z);
        Lighting.setupFor3DItems();
        ItemStack coreStack = ModItems.WEAPON_CORE.get().of(plan.tier());
        piece(g, items, coreStack, mc.getModelManager().getModel(frameModel), frame.centre(), null);
        if (coreBox != null) piece(g, items, coreStack, items.getModel(coreStack, null, null, 0), coreBox.centre(), PartKind.CORE);
        for (PartKind kind : plan.slots()) {
            PartSpec p = plan.part(kind);
            if (p == null) continue;
            PartItem item = ModItems.part(p.type());
            WeaponSeats.Box b = WeaponSeats.seated(pattern, kind, p.type());
            if (item == null || b == null) continue;
            ItemStack stack = item.of(p.material(), plan.roll());
            piece(g, items, stack, items.getModel(stack, null, null, 0), b.centre(), kind);
        }
        g.flush();
        pose.popPose();
        g.disableScissor();
    }

    private ItemStack wholeStack = ItemStack.EMPTY;
    private String wholeKey = "";

    /**
     * A shoulder weapon (D355) or a slung one (D443): its own model whole, about its middle, tinted by the plan's metals and with the hook of
     * the plan's stock. Its parts do not look like the part items the other weapons are built from here. The stack is
     * made again only when the plan changes, so its colours are not worked out afresh every frame.
     */
    private void whole(GuiGraphics g, int x, int y, int w, int h, Plan plan, com.mrgregles.bsp_weapons.weapon.ShoulderFit.Fit fit) {
        com.mrgregles.bsp_weapons.item.WeaponItem item = ModItems.weapon(plan.pattern());
        if (item == null) return;
        StringBuilder key = new StringBuilder(plan.pattern().toString()).append('|').append(plan.tier());
        java.util.List<PartSpec> parts = new java.util.ArrayList<>();
        for (PartKind kind : plan.slots()) {
            PartSpec p = plan.part(kind);
            if (p == null) continue;
            parts.add(p);
            key.append('|').append(key(p));
        }
        if (!key.toString().equals(wholeKey)) {
            wholeKey = key.toString();
            wholeStack = new ItemStack(item);
            com.mrgregles.bsp_weapons.item.WeaponItem.setSpec(wholeStack, new com.mrgregles.bsp_weapons.parts.WeaponSpec(plan.pattern(), plan.tier(), parts, plan.roll(), java.util.List.of()));
        }
        Minecraft mc = Minecraft.getInstance();
        ItemRenderer items = mc.getItemRenderer();
        float length = fit.length(), height = Math.max(20, fit.height());
        float scale = Math.min(w * 0.84f / length, h * 0.78f / height);
        PoseStack pose = g.pose();
        g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        pose.pushPose();
        pose.translate(x + w / 2f, y + h / 2f, 200);
        pose.mulPoseMatrix(new Matrix4f().scaling(1, -1, 1));
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(TILT_DEGREES));
        pose.mulPose(Axis.YP.rotation(spin + (float) Math.PI / 2));
        Lighting.setupFor3DItems();
        float size = 16 / fit.unit(); // the model is drawn at fewer units a voxel than a part's: here a voxel is one unit again
        pose.scale(size, size, size);
        items.render(wholeStack, ItemDisplayContext.NONE, false, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, items.getModel(wholeStack, mc.level, null, 0));
        g.flush();
        pose.popPose();
        g.disableScissor();
    }

    /** One model about its own middle at a place in the weapon's voxels; a model's sixteen units are a block, and a voxel is one unit. */
    private void piece(GuiGraphics g, ItemRenderer items, ItemStack stack, BakedModel model, Vec3 at, PartKind kind) {
        PoseStack pose = g.pose();
        pose.pushPose();
        Float f = kind == null ? null : flight.get(kind);
        Vec3 from = kind == null ? null : FLY.get(kind);
        double ease = f == null ? 0 : f * f;
        if (from != null) pose.translate(at.x + from.x * ease, at.y + from.y * ease, at.z + from.z * ease);
        else pose.translate(at.x, at.y, at.z);
        float size = kind == PartKind.CELL ? 16 * CELL_TUCK : 16;
        pose.scale(size, size, size);
        items.render(stack, ItemDisplayContext.NONE, false, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
        pose.popPose();
    }
}
