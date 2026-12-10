package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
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

import java.util.HashMap;
import java.util.Map;

/**
 * Draws the Arc Disruptor wherever the game draws it as an item (D403): its body, the model for the stock and the
 * emitter fitted, and then the ball in its cage as a model of its own, turned about its own middle, slowly at rest and
 * fast at full charge. A piece of an ordinary item model cannot move, which is why this weapon alone has a renderer.
 * The tints, the charge lights among them, are the item's own as for every weapon.
 */
public final class ArcRenderer extends BlockEntityWithoutLevelRenderer {
    public static final int STOCKS = 3, EMITTERS = 3;
    private static ArcRenderer instance;
    private static final Map<ResourceLocation, Vector3f> CENTRES = new HashMap<>();
    private static final Vector3f AXIS = new Vector3f(0.35f, 1f, 0.2f).normalize();

    private ArcRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static ArcRenderer instance() {
        if (instance == null) instance = new ArcRenderer();
        return instance;
    }

    private static final ResourceLocation[][] BODIES = new ResourceLocation[STOCKS][EMITTERS];
    private static final ResourceLocation[] ORBS = new ResourceLocation[EMITTERS];

    static {
        for (int e = 0; e < EMITTERS; e++) {
            ORBS[e] = new ResourceLocation(BspWeapons.MODID, "item/arc_orb_e" + e);
            for (int s = 0; s < STOCKS; s++) BODIES[s][e] = new ResourceLocation(BspWeapons.MODID, "item/arc_disruptor_body_s" + s + "_e" + e);
        }
    }

    private static ResourceLocation body(int stock, int emitter) {
        return BODIES[stock][emitter];
    }

    private static ResourceLocation orb(int emitter) {
        return ORBS[emitter];
    }

    /** The body and ball models are no item's own, so the game is told to load them. */
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (int e = 0; e < EMITTERS; e++) {
            event.register(orb(e));
            for (int s = 0; s < STOCKS; s++) event.register(body(s, e));
        }
    }

    /** The models have been made afresh (a resource reload): the balls' middles are measured again from them. */
    public static void modelsBaked(ModelEvent.BakingCompleted event) {
        Minecraft.getInstance().execute(CENTRES::clear);
    }

    /** The middle of a model's own quads, in block units: where the ball turns about. */
    private static Vector3f centre(ResourceLocation id, BakedModel model) {
        return CENTRES.computeIfAbsent(id, k -> {
            float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            RandomSource random = RandomSource.create(42);
            Direction[] sides = new Direction[Direction.values().length + 1];
            System.arraycopy(Direction.values(), 0, sides, 0, Direction.values().length);
            for (Direction side : sides) {
                for (BakedQuad quad : model.getQuads(null, side, random)) {
                    int[] v = quad.getVertices();
                    int stride = v.length / 4;
                    for (int i = 0; i < 4; i++) for (int a = 0; a < 3; a++) {
                        float f = Float.intBitsToFloat(v[i * stride + a]);
                        lo[a] = Math.min(lo[a], f);
                        hi[a] = Math.max(hi[a], f);
                    }
                }
            }
            return lo[0] > hi[0] ? new Vector3f(0.5f, 0.5f, 0.5f) : new Vector3f((lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2);
        });
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        int stock = Math.max(0, Math.min(STOCKS - 1, WeaponItem.stockShape(stack))), emitter = Math.max(0, Math.min(EMITTERS - 1, WeaponItem.emitterShape(stack)));
        BakedModel body = mc.getModelManager().getModel(body(stock, emitter)), ball = mc.getModelManager().getModel(orb(emitter));
        ItemRenderer items = mc.getItemRenderer();
        VertexConsumer out = ItemRenderer.getFoilBufferDirect(buffers, ItemBlockRenderTypes.getRenderType(stack, true), true, stack.hasFoil());
        items.renderModelLists(body, stack, light, overlay, pose, out);
        Vector3f c = centre(orb(emitter), ball);
        boolean full = WeaponItem.CHARGE_OF.applyAsDouble(stack) >= 1;
        float angle = (float) ((System.currentTimeMillis() % 3_600_000L) / 1000.0 * (full ? 7.0 : 1.6));
        pose.pushPose();
        pose.translate(c.x, c.y, c.z);
        pose.mulPose(new Quaternionf().rotateAxis(angle, AXIS));
        pose.translate(-c.x, -c.y, -c.z);
        items.renderModelLists(ball, stack, LightTexture.FULL_BRIGHT, overlay, pose, out);
        pose.popPose();
    }
}
