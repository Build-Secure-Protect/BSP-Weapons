package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.FirstPersonFit;
import com.mrgregles.bsp_weapons.weapon.MotionCurves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ModelEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws the Siege Launcher wherever the game draws it as an item (D607): the body for the barrel and warhead fitted, then the
 * drum, a model of its own, turned about its axis a quarter for each rocket spent of the magazine, so the next loaded chamber
 * always stands in the same place. On a player, in first person and on the shoulder, the drum snaps round to its new place when
 * a shot leaves or a reload ends, at the launcher's pace (R9); in a slot, on the ground, in a frame or across the back it rests
 * where the rockets put it. A snap plays only for a shot or a reload's end just seen on a launcher drawn a moment before, so
 * another launcher taken in hand is simply there. The tints are the item's own, as for every weapon.
 */
public final class LauncherRenderer extends BlockEntityWithoutLevelRenderer {
    public static final int BARRELS = 3, SHAPES = 9;
    private static LauncherRenderer instance;
    private static final ResourceLocation[] BODIES = new ResourceLocation[SHAPES];
    private static final ResourceLocation[] DRUMS = new ResourceLocation[BARRELS];
    /** Whose launcher the shoulder layer is drawing now, and in which hand (0 main, 1 off); -1 for nobody's. */
    private static int drawingFor = -1, drawingHand;
    /** Each player's drum in each hand: where it is snapping from and to, since when. */
    private static final Map<Long, Turn> TURNS = new HashMap<>();
    private static final double FORGET_AFTER = 20 * 60;
    private static double prunedAt = Double.NEGATIVE_INFINITY;

    private static final class Turn {
        double from, to, at = Double.NEGATIVE_INFINITY, touched;

        Turn(double rest) {
            from = to = rest;
        }

        double shown(double now, double pace) {
            return from + MotionCurves.turnBetween(from, to) * MotionCurves.drumSnap((now - at) / 20.0, pace);
        }
    }

    static {
        for (int n = 0; n < SHAPES; n++) BODIES[n] = new ResourceLocation(BspWeapons.MODID, "item/siege_launcher_body_" + n);
        for (int b = 0; b < BARRELS; b++) DRUMS[b] = new ResourceLocation(BspWeapons.MODID, "item/siege_launcher_drum_b" + b);
    }

    private LauncherRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static LauncherRenderer instance() {
        if (instance == null) instance = new LauncherRenderer();
        return instance;
    }

    /** The body and drum models are no item's own, so the game is told to load them. */
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation id : BODIES) event.register(id);
        for (ResourceLocation id : DRUMS) event.register(id);
    }

    /** The shoulder layer is about to draw this player's launcher in this hand (0 main, 1 off), or -1 when it is done. */
    public static void drawingFor(int entity, int hand) {
        drawingFor = entity;
        drawingHand = hand;
    }

    /** The client let a world go or left the server: an id in the next world is another entity. */
    public static void forget() {
        TURNS.clear();
        prunedAt = Double.NEGATIVE_INFINITY;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        int shape = Math.max(0, Math.min(SHAPES - 1, WeaponItem.launcherShape(stack))), bar = shape / 3;
        BakedModel body = mc.getModelManager().getModel(BODIES[shape]), drum = mc.getModelManager().getModel(DRUMS[bar]);
        ItemRenderer items = mc.getItemRenderer();
        VertexConsumer out = ItemRenderer.getFoilBufferDirect(buffers, ItemBlockRenderTypes.getRenderType(stack, true), true, stack.hasFoil());
        items.renderModelLists(body, stack, light, overlay, pose, out);
        double[] axis = FirstPersonFit.launcherDrum(bar);
        float angle = (float) angle(stack, context);
        pose.pushPose();
        if (axis != null && angle != 0) {
            float x = (float) (axis[0] / 16), y = (float) (axis[1] / 16);
            pose.translate(x, y, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(angle));
            pose.translate(-x, -y, 0);
        }
        items.renderModelLists(drum, stack, light, overlay, pose, out);
        pose.popPose();
    }

    /** The drum's turn for this draw: snapping on a player in first person or on the shoulder, at rest anywhere else. */
    private static double angle(ItemStack stack, ItemDisplayContext context) {
        // a blast class's magazine is always its drum of four (D552): the rockets loaded are read from the tag, with no sheet worked out
        net.minecraft.nbt.CompoundTag tag = stack.getTag();
        int loaded = tag == null ? 0 : Math.max(0, Math.min(MotionCurves.DRUM_CHAMBERS, tag.getInt(Firing.CHARGE)));
        double rest = MotionCurves.drumRest(loaded, MotionCurves.DRUM_CHAMBERS);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return rest;
        int who, hand;
        if (context.firstPerson() && mc.player != null) {
            HumanoidArm arm = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
            who = mc.player.getId();
            hand = arm == mc.player.getMainArm() ? 0 : 1;
            if (mc.player.getItemInHand(hand == 0 ? net.minecraft.world.InteractionHand.MAIN_HAND : net.minecraft.world.InteractionHand.OFF_HAND) != stack) return rest; // a display entity drawn as a hand: not this player's launcher
        } else if (context == ItemDisplayContext.NONE && drawingFor >= 0) {
            who = drawingFor;
            hand = drawingHand;
        } else {
            return rest;
        }
        double now = WeaponMotion.now(mc.getPartialTick()); // the animation's own clock, which a lagging server never pulls back
        if (now - prunedAt >= 20) { // at most once a second
            prunedAt = now;
            TURNS.values().removeIf(t -> now - t.touched > FORGET_AFTER);
        }
        double pace = MotionCurves.figures(((WeaponItem) stack.getItem()).pattern().getPath()).pace();
        Turn t = TURNS.computeIfAbsent(((long) who << 1) | hand, k -> new Turn(rest));
        if (rest != t.to) {
            WeaponMotion.Moves moves = WeaponMotion.of(who); // what the server said this player's weapons just did
            double sinceShot = moves != null ? 20 * WeaponMotion.sinceShot(moves, hand, false, now) : Double.NaN; // in ticks
            double sinceReloadEnd = moves != null ? WeaponMotion.sinceReloadEnd(moves, hand, now) : Double.NaN; // this hand's own reload
            if (MotionCurves.drumSnaps(t.to, rest, now - t.touched, sinceShot, sinceReloadEnd)) { // one chamber on with a shot, or back as a reload ends
                t.from = t.shown(now, pace);
                t.at = now;
            } else { // another launcher taken in hand, or one that fired out of view: it is simply there
                t.from = rest;
            }
            t.to = rest;
        }
        t.touched = now;
        return t.shown(now, pace);
    }
}
