package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ModelEvent;
import org.joml.Quaternionf;

import java.util.List;

/** Draws the turret items that move or differ by their build: a finished turret as its own head and barrels (D792), and the Turret Wrench, whose worm wheel turns (D791). */
public final class TurretItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation BODY = new ResourceLocation(BspWeapons.MODID, "item/turret_wrench_body"), WHEEL = new ResourceLocation(BspWeapons.MODID, "item/turret_wrench_wheel");
    /** The middle of the wheel in the wrench's model, in blocks; tools/gen_part_models.py says where it is. */
    private static final float WHEEL_Y = 14.5f / 16, WHEEL_Z = 8f / 16;
    /** What a turret with no build in it is drawn as. */
    private static final TurretSpec PLAIN = new TurretSpec(id("anti_personnel_turret"), 1, List.of(plain(PartKind.CHASSIS, "heavy_turret_chassis"), plain(PartKind.TURRET_BARREL, "turret_laser_barrel")));
    private static final TurretSpec SIEGE = new TurretSpec(id("siege_turret"), 1, List.of(plain(PartKind.CHASSIS, "dreadnought_chassis"), plain(PartKind.TURRET_BARREL, "siege_barrel")));
    private static TurretItemRenderer instance;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static PartSpec plain(PartKind kind, String type) {
        return new PartSpec(kind, id(type), id("iron"), Rarity.values()[0]);
    }

    private TurretItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static TurretItemRenderer instance() {
        if (instance == null) instance = new TurretItemRenderer();
        return instance;
    }

    /** The wrench's two pieces are no item's own models, so the game is told to load them. */
    static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(BODY);
        event.register(WHEEL);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (stack.getItem() instanceof TurretWrenchItem) {
            wrench(stack, pose, buffers, light, overlay);
            return;
        }
        TurretBaseRenderer.Shown shown = TurretBaseRenderer.Shown.of(stack);
        TurretSpec bare = stack.is(com.mrgregles.bsp_weapons.registry.ModItems.SIEGE_TURRET.get()) ? SIEGE : PLAIN, spec = shown.spec() == null ? bare : shown.spec();
        TurretMeshes.Build build = shown.spec() == null ? TurretMeshes.Build.of(bare, 0xB8B8B8) : shown.build();
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        TurretMeshes.item(pose, buffers, light, spec, build, shown.spec() == null ? 0x9FC4D2 : shown.glow(), TurretItem.hurtOf(stack) >= 1, context == ItemDisplayContext.GUI);
        pose.popPose();
    }

    private static void wrench(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        var out = ItemRenderer.getFoilBufferDirect(buffers, ItemBlockRenderTypes.getRenderType(stack, true), true, stack.hasFoil());
        ItemRenderer items = mc.getItemRenderer();
        items.renderModelLists(mc.getModelManager().getModel(BODY), stack, light, overlay, pose, out);
        pose.pushPose();
        if (mc.player != null && TurretWrenchItem.held(mc.player) == stack) {
            pose.translate(0, WHEEL_Y, WHEEL_Z);
            pose.mulPose(new Quaternionf().rotateX((float) WrenchMotion.wheel(stack)));
            pose.translate(0, -WHEEL_Y, -WHEEL_Z);
        }
        items.renderModelLists(mc.getModelManager().getModel(WHEEL), stack, light, overlay, pose, out);
        pose.popPose();
    }
}
