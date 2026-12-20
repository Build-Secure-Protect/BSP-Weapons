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

    /** Each arm (right, left) the poses last raised to hold a weapon: whose, and in which frame, so the in-hand turn follows only an arm really raised. */
    private static final int[] RAISED_BY = {-1, -1};
    private static final long[] RAISED_IN = {-1, -1};
    private static long frame;

    /** A new frame is begun. */
    public static void newFrame() {
        frame++;
        bareArm = false;
        if (!turnSeen && !warned && raisedFrames > 600) { // ten seconds and more of raised arms, and the in-hand turn never ran
            warned = true;
            com.mrgregles.bsp_weapons.BspWeapons.LOGGER.warn("A weapon raised to aim is never laid along the arm: another mod has replaced the game's drawing of a held item, so aimed weapons point up.");
        }
    }

    /** Set while the game draws the player's own bare arm in first person, until the player is next drawn whole (in the world or in a screen). */
    private static boolean bareArm;
    /** The mixin's turn has run at least once, and how many frames have raised an arm; a warning once if arms are raised but the turn never runs. */
    private static boolean turnSeen, warned;
    private static int raisedFrames;

    /** The game is about to draw the player's own arm in first person (an empty hand, a map). */
    public static void onRenderArm(net.minecraftforge.client.event.RenderArmEvent e) {
        bareArm = true;
    }

    /** A player is being drawn whole: in the world, the inventory's figure, another mod's body in first person. */
    public static void onRenderPlayer(net.minecraftforge.client.event.RenderPlayerEvent.Pre e) {
        bareArm = false;
    }

    /** The player's own arm as the first-person hand draws it: no aim pose there, so a weapon in the other hand never twists or kicks the bare arm. */
    private static boolean ownFirstPerson(LivingEntity holder) {
        return bareArm && holder == Minecraft.getInstance().player;
    }

    /** What others see of the moves of the weapon in this arm's hand, now. */
    private static MotionCurves.Seen seen(LivingEntity holder, HumanoidArm arm) {
        Minecraft mc = Minecraft.getInstance();
        InteractionHand hand = arm == holder.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack stack = holder.getItemInHand(hand);
        WeaponMotion.Moves moves = WeaponMotion.of(holder.getId());
        if (mc.level == null || !(stack.getItem() instanceof WeaponItem weapon)) return MotionCurves.Seen.NONE;
        float partial = mc.getPartialTick();
        double now = WeaponMotion.now(partial); // the animation's own clock
        int h = hand == InteractionHand.MAIN_HAND ? MotionPacket.MAIN : MotionPacket.OFF; // this hand's own shots
        double reload = Firing.reloadSeconds(stack, mc.level.getGameTime() + partial); // this very weapon's reload, read from it: seen by one who came after it began too
        MotionCurves.Moves m = MotionCurves.moves(MotionCurves.figures(weapon.pattern().getPath()), WeaponItem.onShoulder(stack), moves != null,
                moves == null ? Double.NaN : WeaponMotion.sinceShot(moves, h, false, now), moves == null ? Double.NaN : WeaponMotion.sinceShot(moves, h, true, now),
                reload, Double.isNaN(reload) ? 0 : Firing.reloadLength(stack), false, 0, false);
        return MotionCurves.seen(m);
    }

    private static void aim(HumanoidModel<?> model, LivingEntity holder, HumanoidArm arm, boolean both) {
        if (ownFirstPerson(holder) || holder.isSleeping() || holder.isFallFlying()) return; // in bed or gliding the weapon is simply held
        int side = arm == HumanoidArm.RIGHT ? 1 : -1, i = arm == HumanoidArm.RIGHT ? 0 : 1;
        MotionCurves.Seen s = seen(holder, arm);
        ModelPart holding = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        set(holding, MotionCurves.aimedArm(true, side, model.head.xRot, model.head.yRot, s), model.crouching);
        if (both) set(arm == HumanoidArm.RIGHT ? model.leftArm : model.rightArm, MotionCurves.aimedArm(false, side, model.head.xRot, model.head.yRot, s), model.crouching);
        if (raisedFrames < Integer.MAX_VALUE) raisedFrames++;
        RAISED_BY[i] = holder.getId();
        RAISED_IN[i] = frame;
    }

    private static void set(ModelPart part, double[] pose, boolean crouching) {
        part.xRot = (float) MotionCurves.crouched(pose[0], crouching);
        part.yRot = (float) pose[1];
        part.z = (float) pose[2]; // the game puts it at 0 each frame before the poses; set, not added, so an arm posed twice is pushed back once
    }

    private static void grip(HumanoidModel<?> model, LivingEntity holder, HumanoidArm arm) {
        if (ownFirstPerson(holder) || holder.isSleeping() || holder.isFallFlying() || holder.isVisuallySwimming()) return; // lying along the body there, the weapon has no grip in reach
        double[] pose = MotionCurves.gripArm(model.head.xRot, model.head.yRot, seen(holder, arm));
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        part.xRot = (float) MotionCurves.crouched(pose[0], model.crouching);
        part.yRot = (float) pose[1];
    }

    /**
     * Called by the in-hand layer as it draws an item at a hand: a raised weapon is laid along the arm and rolled. Only if this
     * very arm was raised to hold it this frame: not while the other hand uses something (then only that arm is posed), nor
     * swimming or crawling (the game lays the arms out after the poses). A swing moves the arm and the weapon with it.
     */
    public static void beforeItem(net.minecraft.client.model.EntityModel<?> model, LivingEntity holder, ItemStack stack, HumanoidArm arm, PoseStack pose) {
        turnSeen = true;
        HumanoidModel.ArmPose p = poseFor(holder, stack);
        if (p != AIM_ONE && p != AIM_TWO || !(model instanceof HumanoidModel<?> humanoid)) return;
        int i = arm == HumanoidArm.RIGHT ? 0 : 1;
        if (!MotionCurves.stillRaised(RAISED_BY[i] == holder.getId() && RAISED_IN[i] == frame, humanoid.swimAmount)) return;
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
