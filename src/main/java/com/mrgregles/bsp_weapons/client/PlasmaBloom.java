package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.PlasmaLook;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * A Plasma Grenade's burst, the Bloom (D684): a white flash, then a dome of plasma that swells to exactly the burst's reach, so
 * everyone sees how far it went, and falls flat onto the ground under it, where the pool takes over ({@link PlasmaPoolRenderer});
 * where there is no ground within its reach it flattens in the air. The client only.
 */
public final class PlasmaBloom {
    private static final int MOST = 32, REACH = (int) Math.ceil(PlasmaGrenadeEntity.BURST), ACROSS = 2 * REACH + 1;

    private record Bloom(ClientLevel level, Vec3 at, long start) {
    }

    private static final List<Bloom> BLOOMS = new ArrayList<>();

    private PlasmaBloom() {
    }

    /** One went off here. */
    public static void show(Vec3 at) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (BLOOMS.size() >= MOST) BLOOMS.remove(0);
        BLOOMS.add(new Bloom(level, at, Util.getMillis()));
    }

    /** The player has left the server: none outlives the world it was in. */
    public static void forget() {
        BLOOMS.clear();
    }

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || BLOOMS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis(); // the clock, not the game's, which a lagging server pulls back
        BLOOMS.removeIf(b -> b.level() != mc.level || now < b.start() || now - b.start() >= PlasmaLook.BLOOM * 1000);
        if (BLOOMS.isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        // the items held and lying about, and the patterns of banners and shields, which would otherwise come after the dome and be hidden whole behind it
        buffers.endBatch(Sheets.translucentCullBlockSheet());
        buffers.endBatch(Sheets.bannerSheet());
        buffers.endBatch(Sheets.shieldSheet());
        VertexConsumer v = buffers.getBuffer(GlowType.PLASMA);
        for (Bloom b : BLOOMS) draw(v, event.getPoseStack().last().pose(), b, b.at().subtract(camera), (now - b.start()) / 1000.0);
        buffers.endBatch(GlowType.PLASMA);
    }

    /** How far under the burst the ground is in each column its dome can fall on, as it is now: the burst's hole reaches a client a moment after the burst does. */
    private static double[] ground(Bloom bloom) {
        double[] down = new double[ACROSS * ACROSS];
        for (int i = 0; i < down.length; i++) {
            Vec3 at = bloom.at().add(i % ACROSS - REACH, 0, i / ACROSS - REACH);
            down[i] = Math.min(0, BlastLook.groundBelow(bloom.level(), at, REACH) - at.y);
        }
        return down;
    }

    /** {@code c} is the burst from the camera, {@code b} the seconds since. */
    private static void draw(VertexConsumer v, Matrix4f m, Bloom bloom, Vec3 c, double b) {
        if (b < 0.18) for (int i = 0; i < 3; i++) { // the flash
            double s = 0.5 + b * 9, w = s * (1 - i * 0.2) / 2, h = s * (0.6 + i * 0.2) / 2;
            faces(v, m, c.x - w, c.y - h, c.z - w, c.x + w, c.y + h, c.z + w, 1, 1, 1, 0.78f);
        }
        double r = PlasmaGrenadeEntity.BURST * PlasmaLook.swell(b), fall = PlasmaLook.fallen(b);
        double[] down = fall > 0 ? ground(bloom) : null;
        int flicker = (int) (b * 24);
        for (int i = 0; i < PlasmaLook.CUBES; i++) { // points spread evenly over half a sphere
            double y = (i + 0.5) / PlasmaLook.CUBES, ring = Math.sqrt(1 - y * y) * r, a = i * 2.39996;
            double q = 0.15 * (1 - 0.6 * fall) * (0.45 + PlasmaLook.roll(i, 4, 4) * 0.6);
            float white = (float) (Math.pow(PlasmaLook.roll(i, flicker, 1), 3) * (1 - fall));
            double dx = Math.cos(a) * ring, dz = Math.sin(a) * ring, low = down == null ? 0 : down[(int) Math.round(dx) + REACH + ((int) Math.round(dz) + REACH) * ACROSS] * fall * fall;
            double cx = c.x + dx, cy = c.y + y * r * (1 - fall * fall) + low, cz = c.z + dz;
            faces(v, m, cx - q, cy - q, cz - q, cx + q, cy + q, cz + q, mix(0.31f, 1, white), mix(0.72f, 1, white), 1, 0.78f);
        }
    }

    static float mix(float a, float b, float share) {
        return a + (b - a) * share;
    }

    /** The faces of a box that are turned to the camera, which is at the origin: three at most. */
    static void faces(VertexConsumer v, Matrix4f m, double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float a) {
        if (x0 > 0 || x1 < 0) side(v, m, x0 > 0 ? x0 : x1, y0, z0, x0 > 0 ? x0 : x1, y1, z1, r, g, b, a);
        if (z0 > 0 || z1 < 0) side(v, m, x0, y0, z0 > 0 ? z0 : z1, x1, y1, z0 > 0 ? z0 : z1, r, g, b, a);
        if (y0 > 0 || y1 < 0) flat(v, m, x0, z0, x1, z1, y0 > 0 ? y0 : y1, r, g, b, a);
    }

    /** An upright face between two corners that share an x or a z. Its colour is multiplied by its opacity here, as {@link GlowType#PLASMA} wants it. */
    static void side(VertexConsumer v, Matrix4f m, double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float a) {
        v.vertex(m, (float) x0, (float) y0, (float) z0).color(r * a, g * a, b * a, a).endVertex();
        v.vertex(m, (float) x1, (float) y0, (float) z1).color(r * a, g * a, b * a, a).endVertex();
        v.vertex(m, (float) x1, (float) y1, (float) z1).color(r * a, g * a, b * a, a).endVertex();
        v.vertex(m, (float) x0, (float) y1, (float) z0).color(r * a, g * a, b * a, a).endVertex();
    }

    static void flat(VertexConsumer v, Matrix4f m, double x0, double z0, double x1, double z1, double y, float r, float g, float b, float a) {
        v.vertex(m, (float) x0, (float) y, (float) z0).color(r * a, g * a, b * a, a).endVertex();
        v.vertex(m, (float) x0, (float) y, (float) z1).color(r * a, g * a, b * a, a).endVertex();
        v.vertex(m, (float) x1, (float) y, (float) z1).color(r * a, g * a, b * a, a).endVertex();
        v.vertex(m, (float) x1, (float) y, (float) z0).color(r * a, g * a, b * a, a).endVertex();
    }
}
