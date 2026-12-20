package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.WeaponsClientConfig;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.MotionPacket;
import com.mrgregles.bsp_weapons.weapon.FirstPersonFit;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.MotionCurves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.TickEvent;

/**
 * Way A's moves on a weapon held in first person (WP-14b, D605, D608): the game's own placement in the hand (its swing, equip and
 * riptide spin), then the turn that makes the weapon's own bore line meet the point under the crosshair (R10), the kick back along
 * the barrel with a small rise, the reload's dip and roll while the held weapon reloads, the tremble while an overheat locks it,
 * and the idle sway, each at its class's size and pace (D606, R9: {@link MotionCurves#figures}). A held weapon turns about the
 * hand; a shoulder weapon about its own middle, its reload rolling a fifth as far (WP-14c). The kicks come from what the server
 * told this client ({@link WeaponMotion}), each hand's its own; the reload and the overheat are read from the held weapon itself, so
 * a reload begun on another weapon is never shown on this one. The sway and the kick follow the client setting (D604); the reload
 * and the overheat always show.
 */
public final class WeaponMotionDriver {
    /** How quickly the aim follows a change of distance under the crosshair: most of the way in about a third of a second. */
    private static final double AIM_EASE_SECONDS = 0.12;
    private static double aimDistance = MotionCurves.AIM_DEFAULT;
    private static long lastFrame;

    private WeaponMotionDriver() {
    }

    /** Once a frame: the distance to the first block under the crosshair, out to the farthest the aim reaches, eased by the frame's own length. */
    public static void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        ThirdPersonMotion.newFrame(); // the arms raised this frame, for the in-hand turn
        WeaponMotion.newFrame(WeaponMotion.now(e.renderTickTime)); // the moves told since the last frame, stamped with this one
        Minecraft mc = Minecraft.getInstance();
        long frame = System.nanoTime();
        double dt = lastFrame == 0 ? 0 : Math.min(1, (frame - lastFrame) / 1e9);
        lastFrame = frame;
        if (mc.player == null || mc.level == null) return;
        // only while a weapon is in hand and the hand is drawn: the look along the crosshair reaches far, so it is not done for nothing
        if (!mc.options.getCameraType().isFirstPerson() || !(mc.player.getMainHandItem().getItem() instanceof WeaponItem || mc.player.getOffhandItem().getItem() instanceof WeaponItem)) {
            aimDistance = MotionCurves.AIM_DEFAULT;
            return;
        }
        HitResult hit = mc.player.pick(MotionCurves.AIM_FARTHEST, e.renderTickTime, false); // the game's own target reaches only a few blocks
        double target = hit.getType() == HitResult.Type.MISS ? MotionCurves.AIM_FARTHEST : hit.getLocation().distanceTo(mc.player.getEyePosition(e.renderTickTime));
        aimDistance += (MotionCurves.aimDistance(target) - aimDistance) * (1 - Math.exp(-dt / AIM_EASE_SECONDS));
    }

    /** Places a held weapon in first person with its moves. Returns true: the game's own placement is done here, in the same steps. */
    public static boolean apply(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack, float partial, float equip, float swing) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        boolean using = player.isUsingItem() && player.getUseItemRemainingTicks() > 0 && player.getUsedItemHand() == hand;
        // the game's own placement: while the use button is held only the place in the hand; in a riptide spin its spin; else the swing too
        if (using) {
            pose.translate(side * 0.56F, -0.52F + equip * -0.6F, -0.72F);
        } else if (player.isAutoSpinAttack()) {
            pose.translate(side * 0.56F, -0.52F + equip * -0.6F, -0.72F);
            pose.translate(side * -0.4F, 0.8F, 0.3F);
            pose.mulPose(Axis.YP.rotationDegrees(side * 65.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(side * -85.0F));
            return true; // no moves while spinning
        } else {
            float s = Mth.sqrt(swing);
            pose.translate(side * -0.4F * Mth.sin(s * Mth.PI), 0.2F * Mth.sin(s * Mth.TWO_PI), -0.2F * Mth.sin(swing * Mth.PI));
            pose.translate(side * 0.56F, -0.52F + equip * -0.6F, -0.72F);
            float f = Mth.sin(swing * swing * Mth.PI), f1 = Mth.sin(s * Mth.PI);
            pose.mulPose(Axis.YP.rotationDegrees(side * (45.0F + f * -20.0F)));
            pose.mulPose(Axis.ZP.rotationDegrees(side * f1 * -20.0F));
            pose.mulPose(Axis.XP.rotationDegrees(f1 * -80.0F));
            pose.mulPose(Axis.YP.rotationDegrees(side * -45.0F));
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(stack.getItem() instanceof WeaponItem weapon)) return true;
        long tick = mc.level.getGameTime();
        double now = WeaponMotion.now(partial), world = tick + partial; // the animation's own clock; the world's for what the weapon says
        boolean motion = WeaponsClientConfig.WEAPON_MOTION.get(), shoulder = WeaponItem.onShoulder(stack), left = side < 0;
        MotionCurves.Figures figures = MotionCurves.figures(weapon.pattern().getPath()); // the class's kick and pace (D606, R9)
        // the turn that makes the weapon's own bore line meet the point under the crosshair, from its first-person display
        ItemTransform t = mc.getItemRenderer().getModel(stack, mc.level, player, 0).getTransforms().getTransform(left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
        double[] translation = {t.translation.x(), t.translation.y(), t.translation.z()}, rotation = {t.rotation.x(), t.rotation.y(), t.rotation.z()}, scale = {t.scale.x(), t.scale.y(), t.scale.z()};
        double[] aim = {0, 0}, bore = FirstPersonFit.bore(weapon.pattern());
        if (bore != null) {
            double[] at = MotionCurves.placed(left, translation, rotation, scale, bore);
            aim = MotionCurves.aimAt(new double[]{side * MotionCurves.HAND_X, MotionCurves.HAND_Y, MotionCurves.HAND_Z}, at, shoulder ? Math.max(aimDistance, MotionCurves.SHOULDER_AIM_NEAREST) : aimDistance);
        }
        // a shoulder weapon turns about its own middle, as on the confirmed page; a held one about the hand
        double[] about = MotionCurves.turnsAbout(shoulder), pivot = about == null ? null : MotionCurves.placed(left, translation, rotation, scale, about);
        WeaponMotion.Moves moves = WeaponMotion.of(player.getId());
        int thisHand = hand == InteractionHand.MAIN_HAND ? MotionPacket.MAIN : MotionPacket.OFF;
        boolean kicked = moves != null && motion; // this hand's own shots; the shot before may still be settling: the kick is the larger of the two
        double reload = Firing.reloadSeconds(stack, world); // read from the held weapon itself: its own reload, whenever it began
        MotionCurves.Moves m = MotionCurves.moves(figures, shoulder, kicked, kicked ? WeaponMotion.sinceShot(moves, thisHand, false, now) : Double.NaN, kicked ? WeaponMotion.sinceShot(moves, thisHand, true, now) : Double.NaN,
                reload, Double.isNaN(reload) ? 0 : Firing.reloadLength(stack), Firing.locked(stack, tick), now / 20.0, motion);
        for (MotionCurves.Step step : MotionCurves.steps(aim, m, side, pivot)) {
            switch (step.kind()) {
                case MotionCurves.Step.ABOUT_X -> pose.mulPose(Axis.XP.rotationDegrees((float) step.x()));
                case MotionCurves.Step.ABOUT_Y -> pose.mulPose(Axis.YP.rotationDegrees((float) step.x()));
                case MotionCurves.Step.ABOUT_Z -> pose.mulPose(Axis.ZP.rotationDegrees((float) step.x()));
                default -> pose.translate((float) step.x(), (float) step.y(), (float) step.z());
            }
        }
        return true;
    }
}
