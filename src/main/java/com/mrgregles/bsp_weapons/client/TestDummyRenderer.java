package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.dummy.HitNumbers;
import com.mrgregles.bsp_weapons.dummy.Readings;
import com.mrgregles.bsp_weapons.dummy.TestDummyEntity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import org.joml.Matrix4f;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The Test Dummy as the Sparring Frame (D293 to D295, D298, D303, D304): the frame in voxels, its body rocking on the
 * post when hit, armour as plates in the armour's colour, a halo turning over its head, and over that a plate that
 * turns to face whoever looks: what hit, the last hit, damage a second, ten hearts, the count and total, how long the
 * hearts lasted, and the unarmoured figure. A figure jumps off each hit. The plate and the figures are drawn within 32
 * blocks. Nothing of a draw is kept but each dummy's wording, which is worked out when its figures change.
 */
public class TestDummyRenderer extends EntityRenderer<TestDummyEntity> {
    private static final ResourceLocation ICONS = new ResourceLocation("textures/gui/icons.png");
    /** The plate, in the game font's pixels: 112 by 72, drawn 1.75 blocks wide. */
    private static final float PLATE_W = Plate.WIDTH, PLATE_H = 72, UNIT = 1.75f / PLATE_W;
    private static final int TEXT = Plate.TEXT, MUTED = Plate.MUTED, TEAL = Plate.TEAL, GOLD = Plate.GOLD, RED = Plate.RED;
    private final VoxelPen pen = new VoxelPen();
    private final Map<TestDummyEntity, Wording> wordings = new WeakHashMap<>();

    /** A plate's strings, with the figures they were made from. */
    private record Wording(int hits, float last, float perSecond, float total, float down, float unarmoured, Component source,
                           String name, String lastText, String rate, String count, String right, String bare) {
    }

    public TestDummyRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.4f;
    }

    @Override
    public ResourceLocation getTextureLocation(TestDummyEntity dummy) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    private static String figure(float amount) {
        return Plate.figure(amount);
    }

    private static String say(String key, Object... args) {
        return Plate.say(key, args);
    }

    private Wording wording(TestDummyEntity d) {
        Wording w = wordings.get(d);
        if (w != null && w.hits == d.hits() && w.last == d.lastHit() && w.perSecond == d.perSecond() && w.total == d.total() && w.down == d.downSeconds() && w.unarmoured == d.unarmoured() && w.source.equals(d.source())) return w;
        Font font = getFont();
        boolean any = d.hits() > 0;
        String name = Text.cut(font, any ? d.source() : d.getType().getDescription(), (int) PLATE_W - 8);
        String count = !any ? say("idle") : d.hits() == 1 ? say("hit") : say("hits", d.hits());
        String right = !any ? "" : d.downSeconds() >= 0 ? say("down", String.format(Locale.ROOT, "%.1f", d.downSeconds())) : say("in_all", figure(d.total()));
        String bare = any && d.unarmoured() - d.lastHit() > 0.05f ? say("unarmoured", figure(d.unarmoured())) : "";
        w = new Wording(d.hits(), d.lastHit(), d.perSecond(), d.total(), d.downSeconds(), d.unarmoured(), d.source(), name,
                any ? figure(d.lastHit()) : "--", d.perSecond() >= 0 ? figure(d.perSecond()) : "--", count, right, Text.cut(font, bare, (int) PLATE_W - 8));
        wordings.put(d, w);
        return w;
    }

    @Override
    public void render(TestDummyEntity dummy, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        SparringFrame.Pair frame = SparringFrame.of(SparringFrame.colourOf(dummy.getItemBySlot(EquipmentSlot.HEAD)), SparringFrame.colourOf(dummy.getItemBySlot(EquipmentSlot.CHEST)),
                SparringFrame.colourOf(dummy.getItemBySlot(EquipmentSlot.LEGS)), SparringFrame.colourOf(dummy.getItemBySlot(EquipmentSlot.FEET)));
        float scale = dummy.getBbHeight() / SparringFrame.HEIGHT;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-dummy.getYRot())); // the model's front is +z, which is where a yaw of nothing looks
        pose.scale(scale, scale, scale);
        pen.begin(buffers, pose, light, false); // looks the textures up, and takes the solid buffer
        var sprites = SparringFrame.sprites(pen);
        frame.base().draw(buffers.getBuffer(RenderType.solid()), pose.last(), sprites, light);
        // a hit rocks the body back on the post and it swings upright again
        float t = dummy.hurtTime > 0 ? Mth.clamp((dummy.hurtTime - partial) / Math.max(1, dummy.hurtDuration), 0, 1) : 0;
        pose.pushPose();
        pose.translate(0, SparringFrame.PIVOT, 0);
        pose.mulPose(Axis.XP.rotation(-0.4f * t * Mth.sin((1 - t) * Mth.PI * 3)));
        pose.translate(0, -SparringFrame.PIVOT, 0);
        frame.body().draw(buffers.getBuffer(RenderType.solid()), pose.last(), sprites, light);
        pose.popPose();
        // the halo: sixteen lit pieces turning over the head
        float turn = (dummy.tickCount + partial) * 0.06f, lift = 34.5f + 0.4f * Mth.sin((dummy.tickCount + partial) * 0.1f);
        for (int i = 0; i < 16; i++) {
            pose.pushPose();
            pose.translate(0, lift, 0);
            pose.mulPose(Axis.YP.rotation(turn + i * Mth.TWO_PI / 16));
            pen.frame(pose, 0);
            pen.box(-1f, 0, -5.6f, 1f, 0.7f, -4.9f, pen.glow, SparringFrame.LIT, true);
            pose.popPose();
        }
        pose.popPose();
        if (entityRenderDispatcher.distanceToSqr(dummy) <= TestDummyEntity.SEEN_FROM * TestDummyEntity.SEEN_FROM) {
            plate(dummy, pose, buffers);
            numbers(dummy, pose, buffers);
        }
        super.render(dummy, yaw, partial, pose, buffers, light);
    }

    /** The plate (D304): one block over the head, turned to the viewer, laid out in the font's pixels from its top left. */
    private void plate(TestDummyEntity dummy, PoseStack pose, MultiBufferSource buffers) {
        Wording w = wording(dummy);
        Font font = getFont();
        pose.pushPose();
        pose.translate(0, dummy.getBbHeight() + 1.0f + PLATE_H * UNIT, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(-UNIT, -UNIT, UNIT); // as a name tag: x to the viewer's right, y downwards
        pose.translate(-PLATE_W / 2, 0, 0);
        Plate.panel(pose, buffers, PLATE_H);
        Matrix4f m = pose.last().pose();
        // ten hearts, a player's health: the empty heart, then a whole or half one on it
        float health = Mth.clamp(dummy.hearts(), 0, Readings.HEALTH);
        int half = Mth.ceil(health);
        VertexConsumer icons = buffers.getBuffer(RenderType.text(ICONS));
        for (int i = 0; i < 10; i++) {
            float x = 16 + i * 8;
            Plate.icon(icons, m, x, 37, -0.4f, 16, 0);
            if (half >= 2 * (i + 1)) Plate.icon(icons, m, x, 37, -0.5f, 52, 0);
            else if (half >= 2 * i + 1) Plate.icon(icons, m, x, 37, -0.5f, 61, 0);
        }
        Plate.text(getFont(), w.name, (PLATE_W - font.width(w.name)) / 2f, 3, 1, TEAL, pose, buffers);
        Plate.text(getFont(), w.lastText, 6, 17, 2, dummy.lastWasCritical() && dummy.hits() > 0 ? GOLD : TEXT, pose, buffers);
        String per = say("per_second");
        float perWidth = font.width(per);
        Plate.text(getFont(), w.rate, PLATE_W - 6 - perWidth - font.width(w.rate) * 2, 17, 2, TEAL, pose, buffers);
        Plate.text(getFont(), per, PLATE_W - 6 - perWidth, 25, 1, TEAL, pose, buffers);
        Plate.text(getFont(), w.count, 6, 50, 1, MUTED, pose, buffers);
        Plate.text(getFont(), w.right, PLATE_W - 6 - font.width(w.right), 50, 1, dummy.downSeconds() >= 0 ? RED : MUTED, pose, buffers);
        Plate.text(getFont(), w.bare, (PLATE_W - font.width(w.bare)) / 2f, 61, 1, GOLD, pose, buffers);
        pose.popPose();
    }

    /** The figures jumping off the hits (D294): each rises about half a block and fades, gold and larger when critical. */
    private void numbers(TestDummyEntity dummy, PoseStack pose, MultiBufferSource buffers) {
        long now = System.currentTimeMillis();
        Font font = getFont();
        for (HitNumbers.Number n : HitNumbers.of(dummy.getId(), now)) {
            float age = Mth.clamp((now - n.at()) / (float) HitNumbers.LIFE, 0, 1);
            String s = figure(n.amount());
            float size = n.crit() ? 0.04f : 0.028f;
            int alpha = Math.max(8, (int) (255 * Math.min(1, (1 - age) / 0.3f)));
            pose.pushPose();
            pose.translate(n.x() * 1.15f, n.y() + 0.25f + 0.55f * age, n.z() * 1.15f); // a little out from the frame, so the frame does not hide it
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.scale(-size, -size, size);
            font.drawInBatch(s, -font.width(s) / 2f, 0, (alpha << 24) | (n.crit() ? 0xFFD23A : 0xFFFFFF), false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0x60000000, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }
}
