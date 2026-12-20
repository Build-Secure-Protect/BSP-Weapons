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
 * and the idle sway. The moves come from what the server told this client ({@link WeaponMotion}), each checked against the held
 * weapon itself, so a reload begun on another weapon is never shown on this one. The sway and the kick follow the client setting
 * (D604); the reload and the overheat always show.
 */
public final class WeaponMotionDriver {
    /** How quickly the aim follows a change of distance under the crosshair: most of the way in about a third of a second. */
    private static final double AIM_EASE_SECONDS = 0.12;
    /** A shoulder weapon dips and rolls this share of a held one's while it reloads, so its long body stays clear of the eye (its own figures are to come). */
    private static final double SHOULDER_RELOAD = 0.2;
    private static double aimDistance = MotionCurves.AIM_DEFAULT;
    private static long lastFrame;

    private WeaponMotionDriver() {
    }

    /** Once a frame: the distance to the first block under the crosshair, out to the farthest the aim reaches, eased by the frame's own length. */
    public static void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        long frame = System.nanoTime();
        double dt = lastFrame == 0 ? 0 : Math.min(1, (frame - lastFrame) / 1e9);
        lastFrame = frame;
        if (mc.player == null || mc.level == null) return;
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
        double now = tick + partial;
        boolean motion = WeaponsClientConfig.WEAPON_MOTION.get();
        // the turn that makes the weapon's own bore line meet the point under the crosshair, from its first-person display
        double[] bore = FirstPersonFit.bore(weapon.pattern());
        if (bore != null) {
            boolean left = side < 0;
            ItemTransform t = mc.getItemRenderer().getModel(stack, mc.level, player, 0).getTransforms().getTransform(left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
            double[] at = MotionCurves.placed(left, new double[]{t.translation.x(), t.translation.y(), t.translation.z()}, new double[]{t.rotation.x(), t.rotation.y(), t.rotation.z()},
                    new double[]{t.scale.x(), t.scale.y(), t.scale.z()}, bore);
            double[] turn = MotionCurves.aimAt(new double[]{side * MotionCurves.HAND_X, MotionCurves.HAND_Y, MotionCurves.HAND_Z}, at, WeaponItem.onShoulder(stack) ? Math.max(aimDistance, MotionCurves.SHOULDER_AIM_NEAREST) : aimDistance);
            pose.mulPose(Axis.YP.rotationDegrees((float) turn[0]));
            pose.mulPose(Axis.XP.rotationDegrees((float) turn[1]));
        }
        WeaponMotion.Moves moves = WeaponMotion.of(player.getId());
        int thisHand = hand == InteractionHand.MAIN_HAND ? MotionPacket.MAIN : MotionPacket.OFF;
        double back = 0, rise = 0, dip = 0, roll = 0, drop = 0, tremble = 0;
        if (moves != null && moves.hand == thisHand && motion) { // the shot before is still settling: the kick is the larger of the two
            double k = Math.max(MotionCurves.kick((now - moves.fireAt) / 20.0, 1), MotionCurves.kick((now - moves.fireBefore) / 20.0, 1));
            back = MotionCurves.KICK_BACK * k;
            rise = MotionCurves.KICK_RISE * k;
        }
        if (moves != null && moves.reloadAt >= 0 && Firing.reloading(stack, tick)) { // the held weapon itself is reloading
            double e = MotionCurves.reload((now - moves.reloadAt) / 20.0, moves.reloadTicks / 20.0, 1) * (WeaponItem.onShoulder(stack) ? SHOULDER_RELOAD : 1);
            dip = MotionCurves.RELOAD_DIP * e;
            roll = MotionCurves.RELOAD_ROLL * e;
            drop = MotionCurves.RELOAD_DROP * e;
        }
        if (Firing.locked(stack, tick)) tremble = 0.15 * 0.3 / 16 * Math.sin(now / 20.0 * 60); // part of the overheat, which always shows
        double[] sway = motion ? MotionCurves.sway(now / 20.0, 1) : new double[]{0, 0};
        pose.translate(tremble, -drop, back);
        pose.mulPose(Axis.YP.rotationDegrees((float) (side * sway[0])));
        pose.mulPose(Axis.XP.rotationDegrees((float) (rise - dip + sway[1])));
        pose.mulPose(Axis.ZP.rotationDegrees((float) (side * roll)));
        return true;
    }
}
