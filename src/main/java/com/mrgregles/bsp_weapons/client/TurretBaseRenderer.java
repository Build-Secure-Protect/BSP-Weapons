package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.WeaponsClientConfig;
import com.mrgregles.bsp_weapons.compat.Shaders;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.turret.SiegeMotion;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretCalculator;
import com.mrgregles.bsp_weapons.turret.TurretCrowd;
import com.mrgregles.bsp_weapons.turret.TurretSweep;
import com.mrgregles.bsp_weapons.turret.TurretValidation;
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

import javax.annotation.Nullable;
import java.util.Map;
import java.util.WeakHashMap;

/** The turret on its base, at rest: its cells pulse with charge, and with none, or held by an EMP, they go dark and its barrels droop. The base is an ordinary block and an empty one costs nothing here; beyond {@link TurretLook#FAR} blocks only the outer shape is drawn. */
public class TurretBaseRenderer implements BlockEntityRenderer<TurretBaseBlockEntity> {
    static final int DARK = 0x15181B, EYE_OFF = 0x3A2A22;
    /** How much of its own colour a wreck has left. */
    static final float SCORCHED = 0.45f;
    static final float DROOP = -0.35f, LEAN = 0.11f;
    /** As far as the longest a turret can shoot, so that what fires at a player can be seen. */
    private static final int SEEN = 128;

    /** Seconds a muzzle flashes. */
    private static final double FLASH = 0.07;

    /** How far a shot has thrown the gun back, {@code s} seconds after it: straight back in a twentieth of a second, then a slower push home. */
    static double kick(double s) {
        return s < 0.05 ? s / 0.05 : s < 0.42 ? Math.pow(1 - (s - 0.05) / 0.37, 2) : 0;
    }

    /** The same for a Siege turret's barrels: back in less than a tenth of a second, home in a second and a half. */
    static double blow(double s) {
        return SiegeMotion.blow(s);
    }

    /** Seconds the belt takes to draw one link on after a shot. */
    private static final double LINK = 0.25;

    /** A star of light before each muzzle; its gunner sees it small and faint, or it would hide what they fire at. */
    private static void flash(Matrix4f frame, VertexConsumer out, TurretSpec spec, double turn, double up, double kick, boolean heavy, boolean mine, int cell) {
        boolean rounds = TurretLook.firesRounds(spec) || TurretLook.lobs(spec);
        int c = rounds ? 0xFFC46A : cell;
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f, size = (heavy ? 1.7f : 1) * (mine ? 0.5f : 1), a = mine ? 0.4f : 0.9f;
        for (Matrix4f at : TurretLook.muzzles(spec, turn, up, kick)) {
            Matrix4f m = new Matrix4f(frame).mul(at).scale(size);
            for (int i = 0; i < 5; i++) {
                float x = Mth.cos(i * Mth.PI / 5), y = Mth.sin(i * Mth.PI / 5);
                out.vertex(m, 0, 0, 11).color(r, g, b, 0).endVertex();
                out.vertex(m, x * 1.8f, y * 1.8f, 1.5f).color(r, g, b, a).endVertex();
                out.vertex(m, 0, 0, 0).color(1, 1, 1, a).endVertex();
                out.vertex(m, -x * 1.8f, -y * 1.8f, 1.5f).color(r, g, b, a).endVertex();
            }
        }
    }

    /** What a stack is drawn as: read once for as long as the stack is the same, not each frame. */
    record Shown(@Nullable TurretSpec spec, TurretMeshes.Build build, int glow, @Nullable TurretSheet sheet) {
        private static final Map<ItemStack, Shown> KEPT = new WeakHashMap<>();
        private static int known;

        static Shown of(ItemStack turret) {
            if (known != WeaponData.changes()) { // the server's parts and metals have changed under it
                known = WeaponData.changes();
                KEPT.clear();
            }
            return KEPT.computeIfAbsent(turret, t -> {
                TurretSpec spec = TurretItem.specOf(t);
                if (spec != null && spec.part(PartKind.CHASSIS) == null) spec = null;
                return new Shown(spec, spec == null ? null : TurretMeshes.Build.of(spec, TurretItem.colourOf(t)), TurretItem.glowOf(t), spec == null || !TurretValidation.isValid(spec) ? null : TurretCalculator.compute(spec));
            });
        }
    }

    private static final TurretCrowd CROWD = new TurretCrowd(), SIEGES = new TurretCrowd();

    public TurretBaseRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public int getViewDistance() {
        return SEEN;
    }

    @Override
    public void render(TurretBaseBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        // the base is a full block to light, so the turret is lit by the space it stands in
        if (be.getLevel() != null && be.getBlockState().hasProperty(TurretBaseBlock.TURN)) turret(be, partial, stack, buffers, LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(be.mount().facing())), 0, 1, 0);
    }

    /**
     * The turret where it stands, or {@code sunk} blocks lower on a lift. {@code ready} is 1 for one that works; below that it goes over to
     * how it is stowed: ahead and level, its shield folded away, or with {@code drawn} its barrels drawn in by so many pixels, and up unless it is a Siege turret.
     */
    static void turret(TurretBaseBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int lit, double sunk, double ready, double drawn) {
        Shown shown = be.turret().isEmpty() ? null : Shown.of(be.turret());
        if (shown == null || shown.spec == null) return;
        TurretSpec spec = shown.spec;
        double away = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(be.stand()), reach = WeaponsClientConfig.TURRET_DETAIL.get();
        boolean near = away <= reach * reach, shadow = Shaders.shadows(), far = shadow || !near;
        if (shadow && !near) return; // with a shader pack only the near ones throw a shadow
        if (near && !shadow) {
            int most = WeaponsClientConfig.TURRETS_IN_FULL.get();
            boolean few = TurretLook.siege(spec) && Shaders.inUse(); // each has as many faces as four small ones, and a shader pack has them all written anew each frame
            be.gun().drawnInFull = (few ? SIEGES : CROWD).full(TurretMeshes.frame(), away, few ? (most + 3) / 4 : most, be.gun().drawnInFull);
            far = !be.gun().drawnInFull;
        }
        boolean wreck = be.health().left() <= 0 || shown.sheet == null, live = !wreck && !be.stopped() && be.energy().getEnergyStored() > 0;
        float now = (be.getLevel().getGameTime() % 72000 + partial) / 20f;
        Matrix4f frame = be.mount().frame();
        stack.pushPose();
        Vec3 stand = be.stand().subtract(Vec3.atLowerCornerOf(be.getBlockPos()));
        stack.translate(stand.x, stand.y, stand.z);
        stack.last().pose().mul(frame);
        stack.last().normal().mul(new Matrix3f(frame));
        stack.translate(0, -0.5 - sunk, 0);
        if (wreck) stack.mulPose(com.mojang.math.Axis.ZP.rotation(LEAN));
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        boolean mine = GunnerClient.manning(be.getBlockPos()), heavy = spec.part(PartKind.BORE) != null || TurretLook.siege(spec);
        TurretAim.Pose pose = live && !mine ? be.gun().drawn(now) : be.gun().shown();
        if (!live) pose = new TurretAim.Pose(pose.turn(), DROOP);
        if (ready < 1) pose = new TurretAim.Pose(0, drawn > 0 && !TurretLook.siege(spec) ? Math.PI / 2 : 0).lerp(pose, ready);
        double turn = pose.turn(), up = pose.up(), since = be.gun().sinceFired(), stowed = drawn / TurretLook.thrown(spec) * (1 - ready), thrown, spin = live ? now * 0.5 : 0;
        float hot = (float) be.gun().heat();
        Matrix4f house = null;
        if (TurretLook.siege(spec)) {
            boolean shells = TurretLook.lobs(spec), burns = live && !shells && be.gun().burning();
            double chambers = shells ? 0 : be.gun().chambers(burns ? SiegeMotion.BURNS : live ? SiegeMotion.IDLES : 0);
            thrown = shells ? blow(since) : burns ? SiegeMotion.strains(spec, now) : 0;
            if (shells) {
                hot = (float) SiegeMotion.glows(since);
                int shots = be.gun().shots();
                chambers = shots == 0 || shown.sheet == null ? 0 : (shots - 1) % 6 + SiegeMotion.turned(since, 1 / Math.max(0.05, shown.sheet.get(Stat.FIRE_RATE)));
            }
            spin = chambers * SiegeMotion.chamber(spec);
            double rocks = shells ? SiegeMotion.rocks(since) : 0, leans = shells ? 0 : Mth.clamp((be.gun().chambersFast() - SiegeMotion.IDLES) / (SiegeMotion.BURNS - SiegeMotion.IDLES), 0, 1);
            if (ready >= 1 && !wreck && (rocks > 0.001 || leans > 0.01)) house = SiegeMotion.house(spec, turn, rocks, leans, now);
        } else thrown = kick(heavy ? since / 1.9 : since) * (heavy ? 1.45 : 1);
        double kick = thrown + stowed;
        TurretMeshes.Paint paint = new TurretMeshes.Paint(live ? TurretAssemblerRenderer.mix(DARK, shown.glow, 0.8f + 0.2f * Mth.sin(now * 2.2f)) : DARK, live ? TurretShapes.EYE : EYE_OFF,
                wreck ? 0 : hot, wreck ? SCORCHED : 1);
        TurretMeshes.Stance stance = new TurretMeshes.Stance(turn, up, spin, kick, since < LINK ? TurretSweep.ease(since / LINK) : 0);
        if (house != null) {
            stack.pushPose();
            stack.last().pose().mul(house);
            stack.last().normal().mul(new Matrix3f(house));
        }
        TurretMeshes.turret(stack, buffers, lit, spec, shown.build, paint, stance, far, new Matrix3f(frame), false);
        if (!shadow) {
            TurretSmoke.over(be);
            if (since < FLASH) {
                Matrix4f at = new Matrix4f(stack.last().pose());
                if (LateLight.waits()) LateLight.draw(buffers, GlowType.GLOW, to -> flash(at, to, spec, turn, up, kick, heavy, mine, shown.glow));
                else TurretMeshes.after(buffers, to -> flash(at, to.getBuffer(GlowType.GLOW), spec, turn, up, kick, heavy, mine, shown.glow));
            }
            if (house != null && spec.part(PartKind.SHIELD) != null && !TurretLook.front(spec.part(PartKind.SHIELD))) { // only what its barrels wear moves with them
                stack.popPose();
                house = null;
            }
            if (near && ready >= 1 && spec.part(PartKind.SHIELD) != null) shield(be, stack, buffers, lit, spec, shown, turn, up, now, mine);
        }
        if (house != null) stack.popPose();
        stack.popPose();
    }

    /** The shield while it stands, fainter as it weakens, with the ripple of a hit, and for a moment as it breaks. */
    private static void shield(TurretBaseBlockEntity be, PoseStack stack, MultiBufferSource buffers, int lit, TurretSpec spec, Shown shown, double turn, double up, float now, boolean mine) {
        TurretSheet s = shown.sheet;
        double left = s == null ? 0 : be.health().shieldShare(s), broke = be.health().sinceBroke(), met = be.health().sinceMet();
        boolean breaking = broke < TurretAssemblerRenderer.BREAKS && left <= 0;
        if (left <= 0 && !breaking) return;
        float strength = (mine ? 0.25f : 1) * (breaking ? 0.7f : 0.45f + 0.55f * (float) left);
        boolean still = !breaking && met >= TurretAssemblerRenderer.RIPPLE;
        if (still && TurretMeshes.usable()) {
            TurretAssemblerRenderer.shield(stack, spec, shown.glow, turn, up, now, strength);
            return;
        }
        TurretShapes.Brush brush = new TurretShapes.Brush(stack.last(), lit, false);
        brush.panes = !Shaders.inUse();
        VertexConsumer out = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        if (still) {
            TurretAssemblerRenderer.shield(brush, out, spec, turn, up, now, new Matrix4f(), strength);
            return;
        }
        // from the world's directions into the turret's own frame, and for a barrel shield into the gun's
        boolean front = TurretLook.front(spec.part(PartKind.SHIELD)), siege = TurretLook.siege(spec);
        Matrix4f turned = new Matrix4f(be.mount().frame());
        if (front) turned.mul(TurretLook.pitch(spec, turn, up));
        org.joml.Vector3f on = turned.invert().transformDirection(be.health().met().toVector3f()).normalize((float) (siege ? TurretLook.shell(spec) : front ? 18.5 : 17.5));
        if (siege && front) on.add(0, 0, (float) TurretLook.dome(spec));
        if (!front) on.add(0, siege ? 14 : 11.5f, 0);
        TurretAssemblerRenderer.shield(brush, out, spec, turn, up, now, new Matrix4f(), strength, on, met, breaking ? broke : 60);
    }
}
