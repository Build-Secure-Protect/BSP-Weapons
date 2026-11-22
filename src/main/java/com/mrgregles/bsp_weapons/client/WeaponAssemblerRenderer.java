package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.assembler.AssemblerLook;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The Assembler's moving pieces (R10; D161 to D167): the two arms, folded when idle and dipping to the work twice during an
 * operation; the hologram over the console (R11), the weapon or the loose parts in the slots drawn in translucent light
 * through {@link HologramBuffers}; the console's lamp, breathing teal when idle and gold while the arms work; and what lies on the lit plate
 * under the dome, the finished weapon or, during an operation, its parts closing into it or opening out of it. The body is
 * the block's baked model; the arms and lamp are a {@link VoxelPen}'s boxes in the model's voxels (see
 * {@link AssemblerLook}) and the weapon and parts are the items' own models.
 */
public class WeaponAssemblerRenderer implements BlockEntityRenderer<WeaponAssemblerBlockEntity> {
    private static final int WHITE = VoxelPen.WHITE, GOLD_LIGHT = 0xFFE9A0;
    /** The item models' size under the dome: sixteen of a weapon's voxels to the unit. */
    private static final float ITEM_SCALE = 16 * AssemblerLook.WEAPON_VOXEL;
    private final ItemRenderer items;
    private final VoxelPen pen = new VoxelPen();

    public WeaponAssemblerRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
    }

    @Override
    public void render(WeaponAssemblerBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int packedLight, int overlay) {
        if (be.getLevel() == null) return;
        Direction facing = be.getBlockState().getValue(WeaponAssemblerBlock.FACING);
        float p = be.progress(partial);
        boolean working = p >= 0;
        int operation = be.lastOperation();
        int seed = (int) be.getBlockPos().asLong();

        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        stack.translate(-0.5, 0, -0.5);
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        pen.begin(buffers, stack, packedLight, facing.getAxis() == Direction.Axis.X);

        // the lamp, a hair proud of the baked one: gold while the arms work, else breathing teal
        int breath = (int) (255 * AssemblerLook.breath(be.getLevel().getGameTime() + partial));
        pen.box(28.97f, 16.97f, 12.97f, 30.03f, 19.03f, 14.03f, working ? pen.gold : pen.teal, working ? GOLD_LIGHT : (breath << 16) | (breath << 8) | breath, true);

        float dip = AssemblerLook.dip(p);
        for (int arm = 0; arm < 2; arm++) {
            stack.pushPose();                                                      // the upper arm, about its shoulder
            stack.translate(AssemblerLook.ARM_X[arm], AssemblerLook.SHOULDER_Y, 16 - AssemblerLook.SHOULDER_Z);
            stack.mulPose(Axis.XP.rotationDegrees(AssemblerLook.PITCH * dip));
            pen.frame(stack, 0);
            pen.box(-1, -1, -6, 1, 1, 0, pen.gunmetal, WHITE, false);
            stack.translate(0, -AssemblerLook.ELBOW_DOWN, AssemblerLook.ELBOW_FORWARD); // the forearm hangs plumb from the elbow and swings in to the work
            stack.mulPose(Axis.XP.rotationDegrees(-AssemblerLook.PITCH * dip));
            stack.mulPose(Axis.ZP.rotationDegrees((arm == 0 ? 1 : -1) * AssemblerLook.SWING * dip));
            pen.frame(stack, 0);
            pen.box(-1, -1, -0.5f, 1, 0, 0.5f, pen.gold, WHITE, false);
            pen.box(-1, -7, -0.5f, 1, -1, 0.5f, pen.gunmetal, WHITE, false);
            pen.box(-1, -AssemblerLook.FOREARM, -0.5f, 1, -7, 0.5f, pen.teal, WHITE, working);
            stack.popPose();
        }
        pen.frame(stack, 16);

        // under the dome: the weapon lying on the plate, muzzle to the console, or its parts in the air
        ItemStack weapon = working && operation == Assembly.OP_TAKE_APART ? be.worked() : be.shown(Assembly.OUTPUT);
        stack.pushPose();
        stack.translate(AssemblerLook.DOME.x, AssemblerLook.DOME.y, 16 - AssemblerLook.DOME.z);
        stack.mulPose(Axis.XP.rotationDegrees(-90));
        stack.mulPose(Axis.YP.rotationDegrees(90));
        stack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
        if (AssemblerLook.partsShown(operation, p)) {
            WeaponSpec spec = WeaponItem.specOf(be.worked());
            if (spec != null) {
                float spread = AssemblerLook.spread(operation, p), size = AssemblerLook.partSize(operation, p);
                part(be, ModItems.WEAPON_CORE.get().of(spec.coreTier()), spec.pattern(), PartKind.CORE, spread, size, stack, buffers, seed);
                for (PartSpec ps : spec.parts()) {
                    PartItem item = ModItems.part(ps.type());
                    if (item != null) part(be, item.of(ps.material(), ps.rarity()), spec.pattern(), ps.kind(), spread, size, stack, buffers, seed);
                }
            }
        } else if (weapon.getItem() instanceof WeaponItem lying) {
            float fit = AssemblerLook.fit(lying.pattern());
            stack.scale(fit, fit, fit);
            items.renderStatic(weapon, ItemDisplayContext.NONE, pen.light, OverlayTexture.NO_OVERLAY, stack, buffers, be.getLevel(), seed);
        }
        stack.popPose();

        // the hologram over the console: the finished weapon, or the Core and parts in the slots at their places, in light
        ItemStack whole = be.hologramWeapon();
        java.util.List<ItemStack> loose = be.hologramParts();
        if (!whole.isEmpty() || !loose.isEmpty()) {
            MultiBufferSource light = new HologramBuffers(buffers, AssemblerLook.HOLO_COLOUR, AssemblerLook.HOLO_ALPHA);
            float s = 16 * AssemblerLook.HOLO_VOXEL;
            stack.pushPose();
            stack.translate(AssemblerLook.HOLO.x, AssemblerLook.HOLO.y, 16 - AssemblerLook.HOLO.z);
            stack.mulPose(Axis.YP.rotationDegrees(AssemblerLook.holoTurn(be.getLevel().getGameTime() + partial)));
            stack.scale(s, s, s);
            if (whole.getItem() instanceof WeaponItem shownWhole) {
                float fit = AssemblerLook.fit(shownWhole.pattern());
                stack.pushPose();
                stack.scale(fit, fit, fit);
                items.renderStatic(whole, ItemDisplayContext.NONE, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, stack, light, be.getLevel(), seed);
                stack.popPose();
            }
            com.mrgregles.bsp_weapons.parts.Pattern planned = com.mrgregles.bsp_weapons.item.EngramItem.patternOf(be.shown(Assembly.ENGRAM));
            net.minecraft.resources.ResourceLocation plannedId = planned == null ? null : planned.id();
            float voxel = AssemblerLook.voxel(plannedId);
            for (ItemStack piece : loose) {
                PartKind kind = piece.getItem() instanceof PartItem partItem ? partItem.kind() : PartKind.CORE;
                Vec3 at = AssemblerLook.place(plannedId, kind);
                stack.pushPose();
                stack.translate(at.x * voxel / 16, at.y * voxel / 16, at.z * voxel / 16);
                stack.scale(voxel, voxel, voxel);
                items.renderStatic(piece, ItemDisplayContext.NONE, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, stack, light, be.getLevel(), seed);
                stack.popPose();
            }
            stack.popPose();
        }
        stack.popPose();
    }

    /** One loose part at its place in the weapon, pushed out and lifted by the spread. In this frame the weapon's x points down at the plate. */
    private void part(WeaponAssemblerBlockEntity be, ItemStack item, net.minecraft.resources.ResourceLocation pattern, PartKind kind, float spread, float size, PoseStack stack, MultiBufferSource buffers, int seed) {
        if (size <= 0) return;
        Vec3 at = AssemblerLook.place(pattern, kind);
        float voxel = AssemblerLook.voxel(pattern);
        size *= voxel;
        float out = voxel * (1 + AssemblerLook.SPREAD * spread) / 16, lift = AssemblerLook.LIFT * spread / ITEM_SCALE;
        stack.pushPose();
        stack.translate(at.x * out - lift, at.y * out, at.z * out);
        stack.scale(size, size, size);
        items.renderStatic(item, ItemDisplayContext.NONE, pen.light, OverlayTexture.NO_OVERLAY, stack, buffers, be.getLevel(), seed);
        stack.popPose();
    }
}
