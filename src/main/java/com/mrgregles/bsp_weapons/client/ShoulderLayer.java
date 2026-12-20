package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.weapon.BackCarry;
import com.mrgregles.bsp_weapons.weapon.ShoulderFit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

/**
 * Draws a shoulder weapon on a player (D339, D345): on the shoulder of the arm whose hand holds it, pointing where the
 * carrier looks, and across the back while it waits in the hotbar. Both hang from the body. A slung weapon (D395) is
 * drawn across the back the same way and in the hands by the game. In a player's hands the
 * weapon's model is one whose in-hand transforms in third person draw nothing; this layer asks for the bare model and
 * places it by the points the model generator measured.
 */
public class ShoulderLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final float PIXEL = 1 / 16f;
    /** Across the back, in the body's own space (x to the carrier's left, y down, z to the back): the weapon lies on its side, its length from the left hip up to the right shoulder, its sight outwards. */
    private static final Quaternionf SLUNG = new Quaternionf().setFromUnnormalized(new Matrix3f(
            0, 0, 1,            // the weapon's width, away from the back
            -0.77f, 0.64f, 0,   // its height
            -0.64f, -0.77f, 0)); // its length: up and to the carrier's right

    /** Upright across the back (D544): its top away from the back, its length the same as {@link #SLUNG}'s. */
    private static final Quaternionf SLUNG_UPRIGHT = new Quaternionf().setFromUnnormalized(new Matrix3f(
            0.77f, -0.64f, 0,   // the weapon's width: down and to the carrier's left, along the back
            0, 0, 1,            // its height, away from the back
            -0.64f, -0.77f, 0)); // its length: up and to the carrier's right

    public ShoulderLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
        onShoulder(pose, buffers, light, player, player.getMainHandItem(), mainRight, 0);
        onShoulder(pose, buffers, light, player, player.getOffhandItem(), !mainRight, 1); // in the other hand, on the other shoulder (D366)
        ItemStack slung = BackCarry.seenOn(player.getId());
        if (!slung.isEmpty()) {
            ShoulderFit.Fit fit = fit(slung);
            if (fit != null) {
                pose.pushPose();
                getParentModel().body.translateAndRotate(pose);
                pose.translate(0, 6 * PIXEL, (2 + fit.depth() * ShoulderFit.VOXEL_PIXELS) * PIXEL); // the middle of the back, the weapon's near side on it
                pose.mulPose(fit.upright() ? SLUNG_UPRIGHT : SLUNG);
                place(pose, fit, fit.middle());
                draw(player, slung, pose, buffers, light);
                pose.popPose();
            }
        }
    }

    /**
     * On the top of a shoulder, pointing where the carrier looks (D365): the body's own lean and turn are taken off again, since
     * the head's pitch is not measured from it, then the head's turn and pitch are put on about the shoulder.
     */
    private void onShoulder(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, ItemStack held, boolean right, int hand) {
        if (!WeaponItem.onShoulder(held)) return;
        ShoulderFit.Fit fit = fit(held);
        if (fit == null) return;
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        pose.pushPose();
        model.body.translateAndRotate(pose);
        pose.translate((right ? -6 : 6) * PIXEL, 0, 0);
        pose.mulPose(Axis.XP.rotation(-model.body.xRot));
        pose.mulPose(Axis.YP.rotation(-model.body.yRot)); // nor does a swing's turn of the body turn the aim
        // swimming, crawling or gliding, the body lies along the way the carrier goes and looks, and the model's head is
        // set at a fixed angle to it: the weapon lies along the body, its muzzle past the head
        boolean flat = player.isVisuallySwimming() || player.isFallFlying();
        pose.mulPose(Axis.YP.rotation(flat ? 0 : model.head.yRot));
        pose.mulPose(Axis.XP.rotation(flat ? -Mth.HALF_PI : model.head.xRot));
        pose.mulPose(Axis.XP.rotationDegrees(180)); // the model's up is up, its muzzle forward
        ThirdPersonMotion.onShoulder(pose, player, hand == 0); // its kick and reload dip as others see them, about where it rests (WP-14d)
        boolean mirrored = !right && fit.mirrorLeft();
        if (mirrored) { // its outboard side stays outboard on the left shoulder. Not PoseStack.scale: for a mirror the game works the
            // normals' scale from the cube root of a negative number, which its quick root gets wrong, and every face is lit full
            pose.last().pose().scale(-1, 1, 1);
            pose.last().normal().scale(-1, 1, 1);
        }
        place(pose, fit, fit.shoulder());
        LauncherRenderer.drawingFor(player.getId(), hand); // a launcher's drum snaps round on the shoulder as its shots leave (D607)
        try {
            draw(player, held, pose, mirrored ? unculled(buffers) : buffers, light);
        } finally {
            LauncherRenderer.drawingFor(-1, 0);
        }
        pose.popPose();
    }

    private static ShoulderFit.Fit fit(ItemStack weapon) {
        return weapon.getItem() instanceof WeaponItem item ? ShoulderFit.of(item.pattern()) : null;
    }

    /** Sizes the model so a voxel is its size on a player, and moves the given point of it to where the pose stands. */
    private static void place(PoseStack pose, ShoulderFit.Fit fit, float[] point) {
        float k = ShoulderFit.VOXEL_PIXELS / fit.unit();
        pose.scale(k, k, k);
        pose.translate(-point[0] * PIXEL, -point[1] * PIXEL, -point[2] * PIXEL);
    }

    /** A mirrored model's faces wind the other way, so the item's culled sheets would show its insides: drawn without culling instead. */
    private static MultiBufferSource unculled(MultiBufferSource buffers) {
        return type -> buffers.getBuffer(type == net.minecraft.client.renderer.Sheets.translucentCullBlockSheet() || type == net.minecraft.client.renderer.Sheets.translucentItemSheet()
                ? net.minecraft.client.renderer.RenderType.entityTranslucent(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS) : type);
    }

    private static void draw(AbstractClientPlayer player, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft.getInstance().getItemRenderer().renderStatic(player, stack, ItemDisplayContext.NONE, false, pose, buffers, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
    }
}
