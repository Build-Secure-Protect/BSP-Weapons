package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.dummy.TestDummyEntity;
import com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What a Range Target shows beyond its block model (D293, D296): a spot of light for two seconds where each hit
 * struck, a faint light thrown up from the lens on its top, and in it a plate turned to the viewer with what hit, the
 * last hit, damage a second, the shot's Block damage and the signal it gave, the count and how far off the hit came
 * from. Drawn within 32 blocks. Each target's wording is worked out when its figures change.
 */
public class RangeTargetRenderer implements BlockEntityRenderer<RangeTargetBlockEntity> {
    private static final float PLATE_H = 62, UNIT = 1.4f / Plate.WIDTH;
    private final Font font;
    private final Map<RangeTargetBlockEntity, Wording> wordings = new WeakHashMap<>();

    private record Wording(int hits, float last, float perSecond, float blockDamage, float distance, int signal, boolean unread, Component source,
                           String name, String lastText, String rate, String block, String signalText, String count, String from) {
    }

    public RangeTargetRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    private Wording wording(RangeTargetBlockEntity t) {
        Wording w = wordings.get(t);
        if (w != null && w.hits == t.hits() && w.last == t.lastHit() && w.perSecond == t.perSecond() && w.blockDamage == t.blockDamage() && w.distance == t.distance() && w.signal == t.signal()
                && w.unread == t.unread() && w.source.equals(t.source())) return w;
        boolean any = t.hits() > 0 || t.unread();
        int inner = (int) Plate.WIDTH - 12;
        boolean far = t.hits() > 0 && !t.unread() && t.distance() >= 0; // a hit with no figure has the row to itself
        String name = Text.cut(font, any ? t.source() : t.getBlockState().getBlock().getName(), (int) Plate.WIDTH - 8);
        String count = t.unread() ? Plate.say("unread") : t.hits() == 0 ? Plate.say("shoot") : t.hits() == 1 ? Plate.say("hit") : Plate.say("hits", t.hits());
        w = new Wording(t.hits(), t.lastHit(), t.perSecond(), t.blockDamage(), t.distance(), t.signal(), t.unread(), t.source(), name,
                t.unread() ? "?" : t.hits() > 0 ? Plate.figure(t.lastHit()) : "--", t.perSecond() >= 0 ? Plate.figure(t.perSecond()) : "--",
                any ? Text.cut(font, Plate.say("block", Plate.figure(t.blockDamage())), inner / 2) : "", any ? Text.cut(font, Plate.say("signal", t.signal()), inner / 2) : "",
                Text.cut(font, count, far ? 44 : inner), far ? Text.cut(font, Plate.say("from", Plate.figure((float) t.distance())), 56) : "");
        wordings.put(t, w);
        return w;
    }

    @Override
    public void render(RangeTargetBlockEntity target, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (target.getLevel() == null) return;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (eye.distanceToSqr(Vec3.atCenterOf(target.getBlockPos())) > TestDummyEntity.SEEN_FROM * TestDummyEntity.SEEN_FROM) return;
        marks(target, partial, pose, buffers);
        final float bottom = 1.55f, top = bottom + PLATE_H * UNIT;
        // the light from the lens: four faint sides widening up to the plate
        Matrix4f here = new Matrix4f(pose.last().pose());
        LateLight.draw(buffers, RenderType.lightning(), glow -> lens(glow, here, bottom));
        Wording w = wording(target);
        pose.pushPose();
        pose.translate(0.5, top, 0.5);
        pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        pose.scale(-UNIT, -UNIT, UNIT); // as a name tag: x to the viewer's right, y downwards
        pose.translate(-Plate.WIDTH / 2, 0, 0);
        Plate.panel(pose, buffers, PLATE_H);
        Plate.text(font, w.name, (Plate.WIDTH - font.width(w.name)) / 2f, 3, 1, Plate.TEAL, pose, buffers);
        Plate.text(font, w.lastText, 6, 17, 2, target.lastWasCritical() && target.hits() > 0 && !target.unread() ? Plate.GOLD : Plate.TEXT, pose, buffers);
        String per = Plate.say("per_second");
        float perWidth = font.width(per);
        Plate.text(font, w.rate, Plate.WIDTH - 6 - perWidth - font.width(w.rate) * 2, 17, 2, Plate.TEAL, pose, buffers);
        Plate.text(font, per, Plate.WIDTH - 6 - perWidth, 25, 1, Plate.TEAL, pose, buffers);
        Plate.text(font, w.block, 6, 39, 1, target.blockDamage() > 0 ? Plate.GOLD : Plate.MUTED, pose, buffers);
        Plate.text(font, w.signalText, Plate.WIDTH - 6 - font.width(w.signalText), 39, 1, Plate.RED, pose, buffers);
        Plate.text(font, w.count, 6, 50, 1, Plate.MUTED, pose, buffers);
        Plate.text(font, w.from, Plate.WIDTH - 6 - font.width(w.from), 50, 1, Plate.MUTED, pose, buffers);
        pose.popPose();
    }

    private static void lens(VertexConsumer glow, Matrix4f m, float bottom) {
        float half = 0.45f;
        float[][] rim = {{0.5f - half, 0.5f - half}, {0.5f + half, 0.5f - half}, {0.5f + half, 0.5f + half}, {0.5f - half, 0.5f + half}};
        for (int i = 0; i < 4; i++) {
            float[] a = rim[i], b = rim[(i + 1) % 4];
            for (int side = 0; side < 2; side++) { // seen from inside and out
                float[] p = side == 0 ? a : b, q = side == 0 ? b : a;
                glow.vertex(m, 0.5f, 1.07f, 0.5f).color(0.1f, 0.83f, 0.69f, 0.22f).endVertex();
                glow.vertex(m, 0.5f, 1.07f, 0.5f).color(0.1f, 0.83f, 0.69f, 0.22f).endVertex();
                glow.vertex(m, p[0], bottom, p[1]).color(0.1f, 0.83f, 0.69f, 0.02f).endVertex();
                glow.vertex(m, q[0], bottom, q[1]).color(0.1f, 0.83f, 0.69f, 0.02f).endVertex();
            }
        }
    }

    /** A spot of light where each hit struck, fading over two seconds (D296): a small square lying on the face, a hair off it. */
    private void marks(RangeTargetBlockEntity target, float partial, PoseStack pose, MultiBufferSource buffers) {
        if (target.marks().isEmpty()) return;
        float now = target.getLevel().getGameTime() + partial;
        for (RangeTargetBlockEntity.Mark mark : target.marks()) {
            float age = (now - mark.at()) / RangeTargetBlockEntity.MARK_TICKS;
            if (age < 0 || age >= 1) continue;
            pose.pushPose();
            pose.translate(mark.x(), mark.y(), mark.z());
            pose.mulPose(mark.face().getRotation()); // turns "up" to the face's outward side
            Matrix4f m = new Matrix4f(pose.last().pose());
            float s = 0.07f + 0.05f * age, lift = 0.012f, a = 0.9f * (1 - age);
            LateLight.draw(buffers, RenderType.lightning(), out -> {
                for (int side = 0; side < 2; side++) {
                    float x0 = side == 0 ? -s : s, x1 = -x0;
                    out.vertex(m, x0, lift, -s).color(1f, 0.85f, 0.3f, a).endVertex();
                    out.vertex(m, x0, lift, s).color(1f, 0.85f, 0.3f, a).endVertex();
                    out.vertex(m, x1, lift, s).color(1f, 0.85f, 0.3f, a).endVertex();
                    out.vertex(m, x1, lift, -s).color(1f, 0.85f, 0.3f, a).endVertex();
                }
            });
            pose.popPose();
        }
    }
}
