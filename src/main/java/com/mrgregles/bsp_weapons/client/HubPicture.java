package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubShow.Mark;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** Draws on one of a Hub's three pictures, in hundredths of its width from its lower left corner: flat strokes, each kind a hair before the last so that they never fight for the same place. */
final class HubPicture {
    private static final int BACK = 0x0D1417, SHUT = 0x08090A, BLUE = 0x9FD8EC, ORANGE = 0xFF8A3D, RED = 0xE0503C, GOLD = 0xD0A652, GREY = 0x5A6064, LINE = 0xE8F7FC;
    /** Under this share of its health a turret is shown red, and of its rounds or charge its bar. */
    private static final float HURT = 0.4f, SHORT = 0.2f;
    /** How far before the screen each layer lies, in sixteenths. */
    private static final float LAYER = 0.035f;
    /** The nearest the edge of the map ever is, in blocks. */
    private static final double LEAST = 12;
    private static final int PLACES = 8, ROUND = 28;

    private final VertexConsumer out;
    private final Matrix4f pose;
    private final Vector3f corner, across, up, ahead, n, v = new Vector3f();
    private final float u0, v0, high;
    private int layer = 1;

    HubPicture(VertexConsumer out, PoseStack.Pose frame, String screen) {
        this.out = out;
        pose = frame.pose();
        Vector3f[] c = TurretShapes.corners(screen);
        corner = c[0];
        across = new Vector3f(c[1]).sub(c[0]);
        up = new Vector3f(c[3]).sub(c[0]);
        float px = across.length() / 100;
        high = up.length() / px;
        across.div(100);
        up.div(high);
        ahead = new Vector3f(across).cross(up).normalize();
        n = frame.normal().transform(new Vector3f(ahead)).normalize();
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(new ResourceLocation(BspWeapons.MODID, "item/part_glow"));
        u0 = white.getU(8);
        v0 = white.getV(8);
    }

    private void point(float x, float y, int colour) {
        float lift = layer * LAYER;
        v.set(corner).add(across.x * x + up.x * y + ahead.x * lift, across.y * x + up.y * y + ahead.y * lift, across.z * x + up.z * y + ahead.z * lift);
        pose.transformPosition(v);
        out.vertex(v.x, v.y, v.z).color(colour >> 16 & 255, colour >> 8 & 255, colour & 255, 255).uv(u0, v0).uv2(LightTexture.FULL_BRIGHT).normal(n.x, n.y, n.z).endVertex();
    }

    private void box(float x, float y, float w, float h, int colour) {
        point(x, y, colour);
        point(x + w, y, colour);
        point(x + w, y + h, colour);
        point(x, y + h, colour);
    }

    private void line(float x0, float y0, float x1, float y1, float wide, int colour) {
        float dx = x1 - x0, dy = y1 - y0, l = Mth.sqrt(dx * dx + dy * dy);
        if (l < 1e-3f) return;
        float a = -dy / l * wide / 2, b = dx / l * wide / 2;
        point(x0 - a, y0 - b, colour);
        point(x1 - a, y1 - b, colour);
        point(x1 + a, y1 + b, colour);
        point(x0 + a, y0 + b, colour);
    }

    private static int faint(int colour, float share) {
        return TurretAssemblerRenderer.mix(BACK, colour, share);
    }

    void empty() {
        layer = 1;
        box(0, 0, 100, high, BACK);
    }

    /** From above, its front below: where each turret stands round the Hub, where it points and what it shoots at. */
    void field(TurretHubBlockEntity hub, List<Mark> marks, Direction facing, boolean fights, double now) {
        empty();
        int col = fights ? ORANGE : BLUE;
        float cx = 50, cy = high / 2, r = Math.min(50, cy) * 0.9f;
        layer = 2;
        for (float q : new float[]{1, 0.55f}) for (int i = 0; i < ROUND; i++) {
            float a = i * Mth.TWO_PI / ROUND, b = (i + 1) * Mth.TWO_PI / ROUND;
            line(cx + Mth.cos(a) * r * q, cy + Mth.sin(a) * r * q, cx + Mth.cos(b) * r * q, cy + Mth.sin(b) * r * q, 1.5f, faint(col, 0.35f));
        }
        Vec3 here = Vec3.atCenterOf(hub.getBlockPos());
        double far = LEAST;
        for (Mark m : marks) far = Math.max(far, Math.hypot(m.base().getX() + 0.5 - here.x, m.base().getZ() + 0.5 - here.z));
        float scale = (float) (r * 0.82 / far);
        layer = 5;
        box(cx - 6, cy - 2, 12, 4, GOLD);
        Level level = hub.getLevel();
        float seconds = level == null ? 0 : (level.getGameTime() % 72000 + Minecraft.getInstance().getFrameTime()) / 20f;
        for (int i = 0; i < marks.size(); i++) {
            Mark m = marks.get(i);
            float[] at = spot(m.base(), here, facing, scale, r);
            float x = cx + at[0], y = cy + at[1];
            int own = m.out() ? GREY : m.health() < HURT * 100 ? RED : col;
            if (!m.out() && m.health() > 0) {
                double yaw = m.turn() / 256.0 * Math.PI * 2, wx = -Math.sin(yaw), wz = Math.cos(yaw);
                if (level != null && level.isLoaded(m.base()) && level.getBlockEntity(m.base()) instanceof TurretBaseBlockEntity base && !base.turret().isEmpty()) { // as this client draws it
                    Vec3 way = TurretAim.way(base.mount(), base.gun().drawn(seconds));
                    wx = way.x;
                    wz = way.z;
                }
                float px = (float) (wx * right(facing).getStepX() + wz * right(facing).getStepZ()), py = (float) -(wx * facing.getStepX() + wz * facing.getStepZ());
                layer = 4;
                line(x, y, x + px * 11, y + py * 11, 2.4f, col);
                if (m.foe() != null) {
                    float[] to = spot(m.foe(), here, facing, scale, r);
                    if (Math.floorMod((int) (now * 6) + i, 3) == 0) {
                        layer = 3;
                        line(x, y, cx + to[0], cy + to[1], 1.2f, faint(ORANGE, 0.7f));
                    }
                    layer = 6;
                    box(cx + to[0] - 3.5f, cy + to[1] - 3.5f, 7, 7, RED);
                }
            }
            layer = 5;
            box(x - 2.8f, y - 2.8f, 5.6f, 5.6f, own);
        }
    }

    private static Direction right(Direction facing) {
        return facing.getCounterClockWise(); // of whoever looks at the console
    }

    /** Where a place in the world is on the map, from its middle; no further than its edge. */
    private static float[] spot(BlockPos at, Vec3 here, Direction facing, float scale, float r) {
        double dx = at.getX() + 0.5 - here.x, dz = at.getZ() + 0.5 - here.z;
        float x = (float) (dx * right(facing).getStepX() + dz * right(facing).getStepZ()) * scale, y = (float) -(dx * facing.getStepX() + dz * facing.getStepZ()) * scale, l = Mth.sqrt(x * x + y * y);
        return l <= r ? new float[]{x, y} : new float[]{x / l * r, y / l * r};
    }

    /** What each turret has left of its health, in the Hub's order. */
    void health(List<Mark> marks, boolean fights) {
        empty();
        for (int i = 0; i < Math.min(PLACES, marks.size()); i++) {
            Mark m = marks.get(i);
            float x = 4 + i * 11.8f, h = high - 16, share = m.health() / 100f;
            int c = m.out() ? GREY : share < HURT ? RED : fights ? ORANGE : BLUE;
            layer = 2;
            box(x, 8, 8.5f, h, faint(c, 0.25f));
            layer = 3;
            if (share > 0) box(x, 8, 8.5f, h * share, c);
        }
    }

    /** The rounds or the charge each has, a line for each, gold for rounds; one that shoots blinks. */
    void supplies(List<Mark> marks, boolean fights, double now) {
        empty();
        float step = (high - 12) / PLACES;
        for (int i = 0; i < Math.min(PLACES, marks.size()); i++) {
            Mark m = marks.get(i);
            float y = high - 6 - (i + 1) * step + step * 0.2f, share = m.supply() / 100f, h = step * 0.6f;
            int col = fights ? ORANGE : BLUE, c = m.out() ? GREY : share < SHORT ? RED : m.rounds() ? GOLD : col;
            layer = 2;
            box(5, y, 8, h, m.foe() != null && (int) (now * 5) % 2 == 0 ? RED : m.out() ? GREY : col);
            box(20, y, 75, h, faint(c, 0.25f));
            layer = 3;
            if (share > 0) box(20, y, 75 * share, h, c);
        }
    }

    /** Dark above and below a gap that is {@code open} of the picture's height, with a line of light at each edge of it. */
    void shut(float open) {
        float half = high / 2 * open;
        layer = 8;
        box(0, 0, 100, high / 2 - half, SHUT);
        box(0, high / 2 + half, 100, high / 2 - half, SHUT);
        if (open <= 0) return;
        layer = 9;
        box(0, high / 2 - half - 1, 100, 2, LINE);
        box(0, high / 2 + half - 1, 100, 2, LINE);
    }
}
