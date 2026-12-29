package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.PlasmaLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ModelEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws the grenades wherever the game draws them as items: the Plasma Grenade by {@link PlasmaFlask}, and the Arc Grenade here.
 * <p>
 * The Arc Grenade wherever the game draws it as an item (D472, D473): the body with its tab shut, then the ball as a model of
 * its own, turned about its middle on a tilted axis a quarter turn a second, full bright. A piece of an ordinary item model cannot
 * move, which is why the grenade has a renderer. The thrown grenade's renderer uses the same pieces and the same turning.
 */
public final class GrenadeItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation BODY = piece("arc_grenade_body"), BALL = piece("arc_grenade_ball"), BALL_OFF = piece("arc_grenade_ball_off"),
            THROWN_ON = piece("arc_grenade_thrown_on"), THROWN_OFF = piece("arc_grenade_thrown_off");
    /** The ball's axis, tilted so its darker bands are seen to turn. */
    public static final Vector3f AXIS = new Vector3f(0.45f, 1f, 0.2f).normalize();
    private static GrenadeItemRenderer instance;
    private static Vector3f ballCentre;

    private static ResourceLocation piece(String name) {
        return new ResourceLocation(BspWeapons.MODID, "item/" + name);
    }

    private GrenadeItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static GrenadeItemRenderer instance() {
        if (instance == null) instance = new GrenadeItemRenderer();
        return instance;
    }

    /** The pieces are no item's own models, so the game is told to load them. */
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation id : new ResourceLocation[]{BODY, BALL, BALL_OFF, THROWN_ON, THROWN_OFF}) event.register(id);
        PlasmaFlask.registerModels(event);
        TurretItemRenderer.registerModels(event);
    }

    /** The models have been made afresh (a resource reload): the ball's middle is measured again. */
    public static void modelsBaked(ModelEvent.BakingCompleted event) {
        Minecraft.getInstance().execute(() -> ballCentre = null);
    }

    public static BakedModel model(ResourceLocation id) {
        return Minecraft.getInstance().getModelManager().getModel(id);
    }

    /** The middle of the ball's own quads, in block units: where it turns about. */
    public static Vector3f ballCentre() {
        if (ballCentre != null) return ballCentre;
        float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        RandomSource random = RandomSource.create(42);
        BakedModel ball = model(BALL);
        Direction[] sides = new Direction[Direction.values().length + 1];
        System.arraycopy(Direction.values(), 0, sides, 0, Direction.values().length);
        for (Direction side : sides) {
            for (BakedQuad quad : ball.getQuads(null, side, random)) {
                int[] v = quad.getVertices();
                int stride = v.length / 4;
                for (int i = 0; i < 4; i++) for (int a = 0; a < 3; a++) {
                    float f = Float.intBitsToFloat(v[i * stride + a]);
                    lo[a] = Math.min(lo[a], f);
                    hi[a] = Math.max(hi[a], f);
                }
            }
        }
        ballCentre = lo[0] > hi[0] ? new Vector3f(0.5f, 0.5f, 0.5f) : new Vector3f((lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2);
        return ballCentre;
    }

    /** The ball, turned this many turns about its middle, at this light. */
    public static void drawBall(PoseStack pose, ResourceLocation ball, double turns, ItemStack stack, int light, int overlay, VertexConsumer out) {
        Vector3f c = ballCentre();
        pose.pushPose();
        pose.translate(c.x, c.y, c.z);
        pose.mulPose(new Quaternionf().rotateAxis((float) (turns * Math.PI * 2), AXIS));
        pose.translate(-c.x, -c.y, -c.z);
        Minecraft.getInstance().getItemRenderer().renderModelLists(model(ball), stack, light, overlay, pose, out);
        pose.popPose();
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        VertexConsumer out = ItemRenderer.getFoilBufferDirect(buffers, ItemBlockRenderTypes.getRenderType(stack, true), true, stack.hasFoil());
        double seconds = (System.currentTimeMillis() % 3_600_000L) / 1000.0;
        if (stack.getItem() instanceof PlasmaGrenadeItem) {
            // what is solid on a sheet of its own, which the game draws first: on one sheet, sorted by each face's middle, the glass would come before some of the plasma behind it and hide it
            VertexConsumer solid = ItemRenderer.getFoilBufferDirect(buffers, Sheets.cutoutBlockSheet(), true, stack.hasFoil());
            PlasmaFlask.draw(stack, PlasmaLook.Look.REST, PlasmaLook.turned(seconds, false), 0, pose, solid, out, light, overlay);
            return;
        }
        Minecraft.getInstance().getItemRenderer().renderModelLists(model(BODY), stack, light, overlay, pose, out);
        drawBall(pose, BALL, ArcGrenadeEntity.ballTurns(seconds, false), stack, LightTexture.FULL_BRIGHT, overlay, out);
    }
}
