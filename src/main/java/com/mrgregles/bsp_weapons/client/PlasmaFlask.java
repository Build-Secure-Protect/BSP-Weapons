package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem;
import com.mrgregles.bsp_weapons.weapon.PlasmaLook;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ModelEvent;

/**
 * Draws the Plasma Grenade, the Cell Flask (D683, D685, D686), from its pieces (tools/gen_part_models.py): the frame, the gold
 * lamps its Damage level lights, the lever, the plasma turning in the tube, the stud and, last, the glass round the plasma. The
 * item and the thrown grenade are both drawn here.
 */
public final class PlasmaFlask {
    private static final ResourceLocation FRAME = piece("frame"), LEVER = piece("lever"), GLASS = piece("glass"), GLASS_LIT = piece("glass_lit");
    private static final ResourceLocation[] LAMPS = new ResourceLocation[6], CORE = new ResourceLocation[PlasmaLook.Look.values().length], STUD = new ResourceLocation[CORE.length];

    static {
        for (int i = 0; i < LAMPS.length; i++) LAMPS[i] = piece("lamps_" + i);
        for (PlasmaLook.Look look : PlasmaLook.Look.values()) {
            CORE[look.ordinal()] = piece("core_" + look.id());
            STUD[look.ordinal()] = piece("stud_" + look.id());
        }
    }

    private PlasmaFlask() {
    }

    private static ResourceLocation piece(String name) {
        return new ResourceLocation(BspWeapons.MODID, "item/plasma_grenade_" + name);
    }

    /** The pieces are no item's own models, so the game is told to load them. */
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation id : new ResourceLocation[]{FRAME, LEVER, GLASS, GLASS_LIT}) event.register(id);
        for (ResourceLocation[] set : new ResourceLocation[][]{LAMPS, CORE, STUD}) for (ResourceLocation id : set) event.register(id);
    }

    /**
     * The flask in its model's block of space. {@code turned} and {@code lever} are in radians ({@link PlasmaLook}); {@code glass}
     * takes the see-through part, so it is given a sheet that blends.
     */
    public static void draw(ItemStack stack, PlasmaLook.Look look, double turned, double lever, PoseStack pose, VertexConsumer solid, VertexConsumer glass, int light, int overlay) {
        part(FRAME, stack, pose, solid, light, overlay);
        part(LAMPS[PlasmaLook.lamps(PlasmaGrenadeItem.powerOf(stack))], stack, pose, solid, light, overlay);
        part(STUD[look.ordinal()], stack, pose, solid, light, overlay);
        pose.pushPose();
        pose.translate(PlasmaLook.HINGE_X, PlasmaLook.HINGE_Y, 0);
        pose.mulPose(Axis.ZP.rotation((float) lever));
        pose.translate(-PlasmaLook.HINGE_X, -PlasmaLook.HINGE_Y, 0);
        part(LEVER, stack, pose, solid, light, overlay);
        pose.popPose();
        pose.pushPose();
        pose.translate(PlasmaLook.AXIS_X, 0, PlasmaLook.AXIS_Z);
        pose.mulPose(Axis.YP.rotation((float) (turned % (Math.PI * 2))));
        pose.translate(-PlasmaLook.AXIS_X, 0, -PlasmaLook.AXIS_Z);
        part(CORE[look.ordinal()], stack, pose, solid, light, overlay);
        pose.popPose();
        part(look == PlasmaLook.Look.LIT ? GLASS_LIT : GLASS, stack, pose, glass, light, overlay);
    }

    private static void part(ResourceLocation id, ItemStack stack, PoseStack pose, VertexConsumer out, int light, int overlay) {
        Minecraft.getInstance().getItemRenderer().renderModelLists(GrenadeItemRenderer.model(id), stack, light, overlay, pose, out);
    }
}
