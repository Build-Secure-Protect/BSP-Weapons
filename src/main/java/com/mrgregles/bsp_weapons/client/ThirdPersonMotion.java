package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.MotionPacket;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.MotionCurves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * A weapon as others see it (WP-14d, D602, R6): a player raises one arm for the pistol and both for the rifle, the Lance and the
 * Arc Disruptor, pointing where they look, the weapon laid along the raised arm; a shoulder weapon keeps its carry, the hand on
 * its grip. Each shot's kick lifts the arms and pushes them back, the reload lowers them and rolls the weapon inward, at the
 * class's own size and pace, from what the server told this client ({@link WeaponMotion}), each hand's shots its own, checked
 * against the held weapon. The motion setting (D604) is the player's own first person only: others' kicks always show, as a bow's
 * draw does. The player's own bare arm in first person takes none of it.
 */
public final class ThirdPersonMotion {
    private static final HumanoidModel.ArmPose AIM_ONE = HumanoidModel.ArmPose.create("BSP_WEAPONS_AIM_ONE", false, (model, holder, arm) -> aim(model, holder, arm, false));
    private static final HumanoidModel.ArmPose AIM_TWO = HumanoidModel.ArmPose.create("BSP_WEAPONS_AIM_TWO", true, (model, holder, arm) -> aim(model, holder, arm, true));
    private static final HumanoidModel.ArmPose GRIP = HumanoidModel.ArmPose.create("BSP_WEAPONS_GRIP", false, ThirdPersonMotion::grip);

    private ThirdPersonMotion() {
    }

    /** Made while the mod loads, so the poses are there before any player is drawn. */
    public static void init() {
    }

    /** A player's pose for a weapon in this hand: raised with one arm or two, or the hand on a shoulder weapon's grip; null for anything else (a shoulder class with no build to draw on the shoulder among them). */
    @Nullable
    public static HumanoidModel.ArmPose poseFor(LivingEntity holder, ItemStack stack) {
        return switch (WeaponItem.heldPose(holder, stack)) {
            case WeaponItem.POSE_ONE_ARM -> AIM_ONE;
            case WeaponItem.POSE_TWO_ARMS -> AIM_TWO;
            case WeaponItem.POSE_GRIP -> GRIP;
            default -> null;
        };
    }

    /** Each arm (right, left) the poses last raised to hold a weapon: whose, in which frame, and its turn, so the in-hand turn follows only an arm really raised. */
    private static final int[] RAISED_BY = {-1, -1};
    private static final long[] RAISED_IN = {-1, -1};
    private static final float[][] RAISED_TO = new float[2][2];
    private static long frame;

    /** A new frame is begun. */
    public static void newFrame() {
        frame++;
    }

    /** The player's own arm as the first-person hand draws it: no aim pose there, so a weapon in the other hand never twists or kicks the bare arm. */
    private static boolean ownFirstPerson(LivingEntity holder) {
        Minecraft mc = Minecraft.getInstance();
        return holder == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    /** What others see of the moves of the weapon in this arm's hand, now. */
    private static MotionCurves.Seen seen(LivingEntity holder, HumanoidArm arm) {
        Minecraft mc = Minecraft.getInstance();
        InteractionHand hand = arm == holder.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack stack = holder.getItemInHand(hand);
        WeaponMotion.Moves moves = WeaponMotion.of(holder.getId());
        if (mc.level == null || moves == null || !(stack.getItem() instanceof WeaponItem weapon)) return MotionCurves.Seen.NONE;
        long tick = mc.level.getGameTime();
        double now = tick + mc.getPartialTick();
        int h = hand == InteractionHand.MAIN_HAND ? MotionPacket.MAIN : MotionPacket.OFF; // this hand's own shots
        boolean reloading = moves.reloadAt >= 0 && Firing.reloading(stack, tick); // this very weapon is reloading
        MotionCurves.Moves m = MotionCurves.moves(MotionCurves.figures(weapon.pattern().getPath()), WeaponItem.onShoulder(stack), true,
                WeaponMotion.sinceShot(moves, h, false, now), WeaponMotion.sinceShot(moves, h, true, now),
                reloading ? (now - moves.reloadAt) / 20.0 : Double.NaN, reloading ? moves.reloadTicks / 20.0 : 0, false, 0, false);
        return MotionCurves.seen(m);
    }

    private static void aim(HumanoidModel<?> model, LivingEntity holder, HumanoidArm arm, boolean both) {
        if (ownFirstPerson(holder)) return;
        int side = arm == HumanoidArm.RIGHT ? 1 : -1, i = arm == HumanoidArm.RIGHT ? 0 : 1;
        MotionCurves.Seen s = seen(holder, arm);
        ModelPart holding = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        set(holding, MotionCurves.aimedArm(true, side, model.head.xRot, model.head.yRot, s));
        if (both) set(arm == HumanoidArm.RIGHT ? model.leftArm : model.rightArm, MotionCurves.aimedArm(false, side, model.head.xRot, model.head.yRot, s));
        RAISED_BY[i] = holder.getId();
        RAISED_IN[i] = frame;
        RAISED_TO[i][0] = holding.xRot;
        RAISED_TO[i][1] = holding.yRot;
    }

    private static void set(ModelPart part, double[] pose) {
        part.xRot = (float) pose[0];
        part.yRot = (float) pose[1];
        part.z += (float) pose[2]; // the game puts it back each frame before the poses
    }

    private static void grip(HumanoidModel<?> model, LivingEntity holder, HumanoidArm arm) {
        if (ownFirstPerson(holder) || holder.isFallFlying() || holder.isVisuallySwimming()) return; // lying along the body there, the weapon has no grip in reach
        double[] pose = MotionCurves.gripArm(model.head.xRot, model.head.yRot, seen(holder, arm));
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        part.xRot = (float) pose[0];
        part.yRot = (float) pose[1];
    }

    /**
     * Called by the in-hand layer as it draws an item at a hand: a raised weapon is laid along the arm and rolled. Only if this
     * very arm was raised to hold it this frame and is still about where it was put: not while the other hand uses something
     * (then only that arm is posed), nor swimming or crawling (the game lays the arms out after the poses).
     */
    public static void beforeItem(net.minecraft.client.model.EntityModel<?> model, LivingEntity holder, ItemStack stack, HumanoidArm arm, PoseStack pose) {
        HumanoidModel.ArmPose p = poseFor(holder, stack);
        if (p != AIM_ONE && p != AIM_TWO || !(model instanceof HumanoidModel<?> humanoid)) return;
        int i = arm == HumanoidArm.RIGHT ? 0 : 1;
        ModelPart part = arm == HumanoidArm.RIGHT ? humanoid.rightArm : humanoid.leftArm;
        if (!MotionCurves.stillRaised(RAISED_BY[i] == holder.getId() && RAISED_IN[i] == frame, RAISED_TO[i][0], RAISED_TO[i][1], part.xRot, part.yRot)) return;
        apply(pose, MotionCurves.wrist(arm == HumanoidArm.RIGHT ? 1 : -1, seen(holder, arm)));
    }

    /** A shoulder weapon's kick as others see it, at the shoulder point (the shoulder layer). */
    public static void onShoulder(PoseStack pose, LivingEntity holder, boolean main) {
        HumanoidArm arm = main ? holder.getMainArm() : holder.getMainArm().getOpposite();
        apply(pose, MotionCurves.onShoulder(seen(holder, arm)));
    }

    private static void apply(PoseStack pose, java.util.List<MotionCurves.Step> steps) {
        for (MotionCurves.Step step : steps) {
            switch (step.kind()) {
                case MotionCurves.Step.ABOUT_X -> pose.mulPose(Axis.XP.rotationDegrees((float) step.x()));
                case MotionCurves.Step.ABOUT_Y -> pose.mulPose(Axis.YP.rotationDegrees((float) step.x()));
                case MotionCurves.Step.ABOUT_Z -> pose.mulPose(Axis.ZP.rotationDegrees((float) step.x()));
                default -> pose.translate((float) step.x(), (float) step.y(), (float) step.z());
            }
        }
    }
}
