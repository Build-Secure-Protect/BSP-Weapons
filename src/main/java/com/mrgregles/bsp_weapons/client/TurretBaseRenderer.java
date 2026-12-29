package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlock;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.parts.PartKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** The turret on its base, at rest: its cells pulse with charge, and with none, or held by an EMP, they go dark and its barrels droop. The base is an ordinary block and an empty one costs nothing here; beyond {@link TurretLook#FAR} blocks only the outer shape is drawn. */
public class TurretBaseRenderer implements BlockEntityRenderer<TurretBaseBlockEntity> {
    private static final int DARK = 0x15181B, EYE_OFF = 0x3A2A22;
    private static final float DROOP = -0.35f, LEAN = 0.11f;
    /** As far as the longest a turret can shoot, so that what fires at a player can be seen. */
    private static final int SEEN = 128;

    /** Seconds a muzzle flashes. */
    private static final double FLASH = 0.07;

    /** How far a shot has thrown the gun back, {@code s} seconds after it: straight back in a twentieth of a second, then a slower push home. */
    static double kick(double s) {
        return s < 0.05 ? s / 0.05 : s < 0.42 ? Math.pow(1 - (s - 0.05) / 0.37, 2) : 0;
    }

    /** A star of light before each muzzle; its gunner sees it small and faint, or it would hide what they fire at. */
    private static void flash(PoseStack stack, VertexConsumer out, TurretSpec spec, double turn, double up, double kick, boolean heavy, boolean mine, int cell) {
        boolean rounds = TurretLook.firesRounds(spec);
        int c = rounds ? 0xFFC46A : cell;
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f, size = (heavy ? 1.7f : 1) * (mine ? 0.5f : 1), a = mine ? 0.4f : 0.9f;
        for (Matrix4f at : TurretLook.muzzles(spec, turn, up, kick)) {
            Matrix4f m = new Matrix4f(stack.last().pose()).mul(at).scale(size);
            for (int i = 0; i < 5; i++) {
                float x = Mth.cos(i * Mth.PI / 5), y = Mth.sin(i * Mth.PI / 5);
                out.vertex(m, 0, 0, 11).color(r, g, b, 0).endVertex();
                out.vertex(m, x * 1.8f, y * 1.8f, 1.5f).color(r, g, b, a).endVertex();
                out.vertex(m, 0, 0, 0).color(1, 1, 1, a).endVertex();
                out.vertex(m, -x * 1.8f, -y * 1.8f, 1.5f).color(r, g, b, a).endVertex();
            }
        }
    }

    public TurretBaseRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public int getViewDistance() {
        return SEEN;
    }

    @Override
    public void render(TurretBaseBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        TurretSpec spec = TurretItem.specOf(be.turret());
        if (spec == null || spec.part(PartKind.CHASSIS) == null || be.getLevel() == null || !be.getBlockState().hasProperty(TurretBaseBlock.TURN)) return;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean far = eye.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) > TurretLook.FAR * TurretLook.FAR;
        boolean wreck = be.health().wrecked(), live = !wreck && !be.stopped() && be.energy().getEnergyStored() > 0;
        float now = (be.getLevel().getGameTime() % 72000 + partial) / 20f;
        Matrix4f frame = be.mount().frame();
        // the base is a full block to light, so the turret is lit by the space it stands in
        int lit = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(be.mount().facing()));
        stack.pushPose();
        stack.translate(0.5, 0.5, 0.5);
        stack.last().pose().mul(frame);
        stack.last().normal().mul(new Matrix3f(frame));
        stack.translate(0, -0.5, 0);
        if (wreck) stack.mulPose(com.mojang.math.Axis.ZP.rotation(LEAN));
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        TurretShapes.Brush brush = new TurretShapes.Brush(stack.last(), lit, false);
        brush.stood = new Matrix3f(frame);
        ItemStack chassis = TurretItem.chassisOf(be.turret());
        brush.metalColour = TurretItem.colourOf(be.turret());
        brush.cellColour = live ? TurretAssemblerRenderer.mix(DARK, TurretItem.glowOf(be.turret()), 0.8f + 0.2f * Mth.sin(now * 2.2f)) : DARK;
        if (!live || chassis.isEmpty()) brush.eyeColour = EYE_OFF;
        TurretAim.Pose pose = be.gun().shown();
        boolean mine = GunnerClient.manning(be.getBlockPos()), heavy = spec.part(PartKind.BORE) != null;
        double turn = pose.turn(), up = live ? pose.up() : DROOP, since = be.gun().sinceFired(), kick = kick(heavy ? since / 1.9 : since) * (heavy ? 1.45 : 1);
        brush.heat = wreck ? 0 : (float) be.gun().heat();
        if (wreck) brush.clean = 0.45f;
        TurretSmoke.over(be);
        VertexConsumer out = buffers.getBuffer(RenderType.solid());
        TurretLook.compose(spec, turn, up, live ? now * 0.5 : 0, kick, far, false, (shape, at) -> brush.draw(out, shape, at));
        if (since < FLASH) flash(stack, buffers.getBuffer(GlowType.GLOW), spec, turn, up, kick, heavy, mine, TurretItem.glowOf(be.turret()));
        if (!far && spec.part(PartKind.SHIELD) != null) shield(be, brush, buffers, spec, turn, up, now, mine);
        stack.popPose();
    }

    /** The shield while it stands, fainter as it weakens, with the ripple of a hit, and for a moment as it breaks. */
    private static void shield(TurretBaseBlockEntity be, TurretShapes.Brush brush, MultiBufferSource buffers, TurretSpec spec, double turn, double up, float now, boolean mine) {
        TurretSheet s = sheet(be);
        double left = s == null ? 0 : be.health().shieldShare(s), broke = be.health().sinceBroke(), met = be.health().sinceMet();
        boolean breaking = broke < TurretAssemblerRenderer.BREAKS && left <= 0;
        if (left <= 0 && !breaking) return;
        VertexConsumer out = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        float strength = (mine ? 0.25f : 1) * (breaking ? 0.7f : 0.45f + 0.55f * (float) left);
        if (!breaking && met >= TurretAssemblerRenderer.RIPPLE) {
            TurretAssemblerRenderer.shield(brush, out, spec, turn, up, now, new Matrix4f(), strength);
            return;
        }
        // from the world's directions into the turret's own frame, and for a barrel shield into the gun's
        boolean front = TurretLook.front(spec.part(PartKind.SHIELD));
        Matrix4f turned = new Matrix4f(be.mount().frame());
        if (front) turned.mul(TurretLook.pitch(spec, turn, up));
        org.joml.Vector3f on = turned.invert().transformDirection(be.health().met().toVector3f()).normalize(front ? 18.5f : 17.5f);
        if (!front) on.add(0, 11.5f, 0);
        TurretAssemblerRenderer.shield(brush, out, spec, turn, up, now, new Matrix4f(), strength, on, met, breaking ? broke : 60);
    }

    /** The figures of the turrets last drawn: worked out once for each stack, not each frame. */
    private static final java.util.Map<ItemStack, java.util.Optional<TurretSheet>> SHEETS = new java.util.WeakHashMap<>();

    @javax.annotation.Nullable
    private static TurretSheet sheet(TurretBaseBlockEntity be) {
        return SHEETS.computeIfAbsent(be.turret(), t -> java.util.Optional.ofNullable(be.sheet())).orElse(null);
    }
}
