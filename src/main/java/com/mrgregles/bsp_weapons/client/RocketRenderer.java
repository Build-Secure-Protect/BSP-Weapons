package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import com.mrgregles.bsp_weapons.weapon.Steering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * The Blast Rocket in flight (D545): the page's finned rocket, its body in its Cell's metal and its warhead in its Warhead's,
 * about four fifths of a block long, laid along its course; its ember and smoke are its own trail. And the guide beam (D546):
 * seen by its shooter alone, from by their eye to the point under their aim, with a dot there, while they guide a rocket.
 */
public class RocketRenderer extends EntityRenderer<RocketEntity> {
    private static final ResourceLocation[] MODELS = {id("item/rocket_flight_0"), id("item/rocket_flight_1"), id("item/rocket_flight_2")};
    /** Two voxels a pixel: the model's voxel is a sixteenth of a block at scale 1. */
    private static final float SCALE = 0.5f;
    private static final RandomSource RANDOM = RandomSource.create();

    public RocketRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0;
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    /** The models are no item's own, so the game is told to load them. */
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation m : MODELS) event.register(m);
    }

    @Override
    public void render(RocketEntity rocket, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 dir = rocket.getDeltaMovement();
        if (dir.lengthSqr() < 1e-9) dir = new Vec3(0, 0, 1);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(dir.x, dir.z)));
        pose.mulPose(Axis.XP.rotation((float) -Math.atan2(dir.y, Math.sqrt(dir.x * dir.x + dir.z * dir.z))));
        pose.scale(SCALE, SCALE, SCALE);
        pose.translate(-0.5, -0.5, -0.5);
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(MODELS[Math.max(0, Math.min(2, rocket.warhead()))]);
        VertexConsumer out = buffers.getBuffer(Sheets.cutoutBlockSheet());
        int[] colours = {rocket.bodyColour(), rocket.headColour()};
        for (Direction side : new Direction[]{null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
            for (BakedQuad q : model.getQuads(null, side, RANDOM)) {
                int c = q.isTinted() && q.getTintIndex() < colours.length ? colours[q.getTintIndex()] : 0xFFFFFF;
                out.putBulkData(pose.last(), q, ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, light, OverlayTexture.NO_OVERLAY);
            }
        }
        pose.popPose();
        super.render(rocket, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(RocketEntity rocket) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    // ---- the guide beam ----

    /** The rocket the player here is guiding, or null: one of theirs the server says is still guided, while they hold the trigger. */
    static RocketEntity guided(Player player) {
        if (player == null || !player.isUsingItem() || !Steering.guides(player.getUseItem())) return null;
        for (Entity e : Minecraft.getInstance().level.entitiesForRendering()) {
            // a rocket older than this press was fired by an earlier one, which let it go
            if (e instanceof RocketEntity r && !r.isRemoved() && r.shooterId() == player.getId() && r.guidedSeen()) return r;
        }
        return null;
    }

    /** Draws the beam for the player here only: nobody else's client draws it, and nothing of it is sent to anyone (D546). */
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) return;
        RocketEntity rocket = guided(player);
        if (rocket == null) return;
        float partial = event.getPartialTick();
        Vec3 camera = event.getCamera().getPosition(), look = player.getViewVector(partial), up = new Vec3(0, 1, 0);
        Vec3 right = look.cross(up).lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : look.cross(up).normalize();
        Vec3 eye = player.getEyePosition(partial);
        Vec3 from = eye.add(look.scale(0.6)).add(right.scale(0.28)).add(0, -0.18, 0); // the guide box, by the eye on the right
        Vec3 to = Steering.aimPoint(player, rocket.range(), rocket);
        // every point taken from the camera in doubles before it becomes a float, so the beam holds still far from the world's middle
        Vec3 a = from.subtract(camera), b = to.subtract(camera);
        Matrix4f m = event.getPoseStack().last().pose();
        VertexConsumer v = mc.renderBuffers().bufferSource().getBuffer(GlowType.GLOW);
        beam(v, m, a, b, Vec3.ZERO, 0.012f, 0.1f, 0.83f, 0.69f, 0.55f);
        float d = (float) Math.max(0.05, Math.min(0.25, to.distanceTo(eye) * 0.01));
        ArcGrenadeRenderer.box(v, m, (float) b.x - d, (float) b.y - d, (float) b.z - d, (float) b.x + d, (float) b.y + d, (float) b.z + d, 0.49f, 1f, 0.9f, 0.8f);
        mc.renderBuffers().bufferSource().endBatch(GlowType.GLOW);
    }

    /** A flat strip from one point to another, turned to face the camera. */
    private static void beam(VertexConsumer v, Matrix4f m, Vec3 a, Vec3 b, Vec3 camera, float half, float r, float g, float bl, float alpha) {
        Vec3 along = b.subtract(a), toCamera = camera.subtract(a.add(b).scale(0.5));
        Vec3 side = along.cross(toCamera);
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize().scale(half);
        quad(v, m, a.add(side), a.subtract(side), b.subtract(side), b.add(side), r, g, bl, alpha);
    }

    private static void quad(VertexConsumer v, Matrix4f m, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a) {
        for (Vec3 p : new Vec3[]{p0, p1, p2, p3}) v.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();
    }
}
