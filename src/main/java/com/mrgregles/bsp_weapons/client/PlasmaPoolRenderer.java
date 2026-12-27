package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.weapon.PlasmaLook;
import com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

/**
 * The plasma a Plasma Grenade leaves (D673, D684): patches a quarter of a block wide on every floor it lies on, heaving in deep
 * blue, plasma blue and white, spitting sparks, there once the dome has come down and drying up from the edge in its last moments.
 * It is drawn where it burns and nowhere else. The swell follows the world, so pools that overlap show as one, as they burn (D690).
 */
public class PlasmaPoolRenderer extends EntityRenderer<PlasmaPoolEntity> {
    private static final int SPARKS = 26;
    private static final double SPARK_LIFE = 0.55;

    public PlasmaPoolRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(PlasmaPoolEntity pool, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        List<PlasmaPoolEntity.Patch> patches = pool.patches();
        double b = pool.seconds(partial), time = (pool.level().getGameTime() % 72000 + partial) / 20;
        if (patches.isEmpty() || b >= PlasmaPoolEntity.LASTS / 20.0) return;
        int tick = (int) (time * 8), n = patches.size();
        double[] wave = new double[n], top = new double[n];
        for (int i = 0; i < n; i++) {
            PlasmaPoolEntity.Patch p = patches.get(i);
            double floor = pool.seenAt(p.spot());
            boolean there = !Double.isNaN(floor) && PlasmaLook.patch(b, p.away(), p.roll());
            wave[i] = there ? PlasmaLook.wave(p.x(), p.z(), time) : 0;
            top[i] = there ? floor + PlasmaLook.height(wave[i]) : Double.NaN;
        }
        // everything is drawn from the camera, so the faces turned away from it are left out
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        pose.pushPose();
        pose.translate(eye.x - pool.getX(), eye.y - pool.getY(), eye.z - pool.getZ());
        Matrix4f m = pose.last().pose();
        VertexConsumer v = buffers.getBuffer(GlowType.PLASMA);
        for (int i = 0; i < n; i++) {
            if (Double.isNaN(top[i])) continue;
            PlasmaPoolEntity.Patch p = patches.get(i);
            float r = 1, g = 1, bl = 1;
            if (wave[i] <= 1.5 && PlasmaLook.roll((int) Math.floor(p.x() * 4), tick, (int) Math.floor(p.z() * 4)) <= 0.988f) { // deep blue in the troughs, plasma blue on the swell, white at its height and here and there
                float up = (float) Math.max(0, Math.min(1, (wave[i] + 1.8) / 2.6));
                r = PlasmaBloom.mix(0.11f, 0.31f, up);
                g = PlasmaBloom.mix(0.34f, 0.72f, up);
                bl = PlasmaBloom.mix(0.78f, 1, up);
            }
            double x0 = p.x() - 0.125 - eye.x, x1 = x0 + 0.25, z0 = p.z() - 0.125 - eye.z, z1 = z0 + 0.25, y = top[i] - eye.y, floor = pool.seenAt(p.spot()) - eye.y;
            if (y < 0) PlasmaBloom.flat(v, m, x0, z0, x1, z1, y, r, g, bl, 0.95f);
            for (int side = 0; side < 4; side++) {
                if (!(side == 0 ? x1 < 0 : side == 1 ? z1 < 0 : side == 2 ? x0 > 0 : z0 > 0)) continue;
                int next = p.beside()[side];
                double from = next < 0 || Double.isNaN(top[next]) ? floor : top[next] - eye.y;
                if (from >= y) continue; // the one beside it stands higher
                float shade = 0.8f; // a side a little darker than the top, so the swell is seen
                if (side == 0 || side == 2) PlasmaBloom.side(v, m, side == 0 ? x1 : x0, from, z0, side == 0 ? x1 : x0, y, z1, r * shade, g * shade, bl * shade, 0.95f);
                else PlasmaBloom.side(v, m, x0, from, side == 1 ? z1 : z0, x1, y, side == 1 ? z1 : z0, r * shade, g * shade, bl * shade, 0.95f);
            }
        }
        for (int i = 0; i < SPARKS; i++) {
            double at = b / SPARK_LIFE + PlasmaLook.roll(i, 9, 9);
            int cycle = (int) at, k = Math.min(n - 1, (int) (PlasmaLook.roll(i, cycle, 3 + pool.getId()) * n));
            double u = at - cycle, h = 0.1 * (1 - u), w = 0.04 * (1 - u);
            if (Double.isNaN(top[k])) continue;
            PlasmaPoolEntity.Patch p = patches.get(k);
            double x = p.x() - eye.x, y = pool.seenAt(p.spot()) + 0.1 + u * 0.9 - eye.y, z = p.z() - eye.z;
            boolean white = u < 0.4;
            PlasmaBloom.faces(v, m, x - w, y - h, z - w, x + w, y + h, z + w, white ? 1 : 0.31f, white ? 1 : 0.72f, 1, 0.78f);
        }
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(PlasmaPoolEntity pool) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
