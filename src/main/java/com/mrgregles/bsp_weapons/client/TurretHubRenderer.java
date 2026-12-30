package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.compat.Shaders;
import com.mrgregles.bsp_weapons.turret.TurretCrowd;
import com.mrgregles.bsp_weapons.turret.TurretHubBlock;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubShow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What moves on a Turret Controller Hub (D853 to D855): its levers, which rock by themselves or follow the aim of whoever fires from it,
 * the keys that go down, the rings on its mast, its dishes and the volley's lever; and its pictures, which open from a line of light
 * and show its owner's side their own turrets. Only the nearest few consoles move; the others stand at rest, and past
 * {@link #FAR} the small pieces are left out. The console itself is the ground's own mesh.
 */
public class TurretHubRenderer implements BlockEntityRenderer<TurretHubBlockEntity> {
    /** Consoles that move at once, how near they must be, and how far off levers and dishes are drawn at all, in blocks. */
    static final int MOVING = 4, NEAR = 16, FAR = 32;
    /** With a shader pack each face is sent every frame: then the pieces are drawn only on so many of the nearest, and only this near. */
    private static final int PLAIN = 8, PLAIN_FAR = 12;
    private static final int BLUE = 0x9FD8EC, ORANGE = 0xFF8A3D, DARK = 0x1B2226;
    /** How far a lever leans at rest, and without power. */
    private static final float LEAN = 0.3f, SUNK = 0.75f;
    /** Seconds in which the levers rise or sink, hands take hold of them or let go, and a shot's kick runs out. */
    private static final float RISES = 0.9f, GRIPS = 0.25f, KICK = 0.45f;
    private static final float PIXEL = 1 / 16f;

    /** What a client keeps of one console from frame to frame. */
    static final class Console {
        /** When it was last drawn, in seconds; its pictures' light, and when that changed. */
        private double drawn = -1, changed = -60, kicked = -60;
        private boolean lit, full, pieces;
        /** 0 to 1: how far its levers have risen, how much it moves by itself, how firmly it is held and how far the volley's lever is thrown. */
        private float up, moves, held, thrown;
        private double phase;
        private int shots;
        /** Its turrets as last shown, for the moment in which its pictures close. */
        @Nullable
        private List<TurretHubShow.Mark> marks;
        /** Where the knobs of its levers are, in sixteenths about the middle of its floor, its front to +z; the left one first. */
        final Vector3f[] knobs = {new Vector3f(), new Vector3f()};

        /** Whether it moved in the last moment, so that its levers are where they are said to be. */
        boolean moving() {
            return full && clock() - drawn < 0.5;
        }
    }

    private static final Map<TurretHubBlockEntity, Console> CONSOLES = new WeakHashMap<>();
    private static final TurretCrowd CROWD = new TurretCrowd(), PIECES = new TurretCrowd();

    public TurretHubRenderer(BlockEntityRendererProvider.Context context) {
    }

    static double clock() {
        return System.nanoTime() / 1e9;
    }

    @Nullable
    static Console console(TurretHubBlockEntity be) {
        return CONSOLES.get(be);
    }

    @Override
    public int getViewDistance() {
        return FAR;
    }

    private static float towards(float now, boolean on, float dt, float over) {
        return on ? Math.min(1, now + dt / over) : Math.max(0, now - dt / over);
    }

    private static float ease(double x) {
        float t = (float) Mth.clamp(x, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public void render(TurretHubBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (be.getLevel() == null || !state.hasProperty(TurretHubBlock.LIGHT) || Shaders.shadows()) return;
        double away = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(Vec3.atCenterOf(be.getBlockPos()));
        boolean kept = TurretMeshes.usable();
        if (!kept && away > PLAIN_FAR * PLAIN_FAR) return;
        Console c = CONSOLES.computeIfAbsent(be, k -> new Console());
        c.pieces = kept || PIECES.full(TurretMeshes.frame(), away, PLAIN, c.pieces);
        if (!c.pieces) return;
        TurretHubShow show = be.seen();
        boolean lit = state.getValue(TurretHubBlock.LIGHT) != TurretHubBlock.Light.OFF, fights = state.getValue(TurretHubBlock.LIGHT) == TurretHubBlock.Light.SHOOT;
        c.full = away <= NEAR * NEAR && CROWD.full(TurretMeshes.frame(), away, MOVING, c.full);
        Entity gunner = lit && show.gunner() >= 0 ? be.getLevel().getEntity(show.gunner()) : null;

        double now = clock();
        float dt = Minecraft.getInstance().isPaused() ? 0 : (float) Math.min(0.1, now - c.drawn);
        if (c.drawn < 0 || now - c.drawn > 0.5) { // it was out of view: whatever happened meanwhile has happened
            c.up = lit ? 1 : 0;
            c.moves = c.full ? 1 : 0;
            c.held = gunner != null ? 1 : 0;
            c.thrown = gunner != null && show.volley() ? 1 : 0;
            c.shots = show.shots();
            c.changed = -60;
        } else if (lit != c.lit) c.changed = now;
        c.lit = lit;
        c.drawn = now;
        if (c.shots != show.shots()) {
            c.shots = show.shots();
            c.kicked = now;
        }
        c.up = towards(c.up, lit, dt, RISES);
        c.moves = towards(c.moves, c.full, dt, 0.5f);
        c.held = towards(c.held, gunner != null && c.full, dt, GRIPS);
        c.thrown = towards(c.thrown, gunner != null && show.volley(), dt, GRIPS);
        c.phase = (c.phase + dt * (fights ? 2.6 : 1)) % (20 * Math.PI); // every motion below meets itself there
        float up = ease(c.up), moves = ease(c.moves) * up, kick = (float) Math.max(0, 1 - (now - c.kicked) / KICK);

        Direction facing = state.getValue(TurretHubBlock.FACING);
        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        stack.scale(PIXEL, PIXEL, PIXEL);
        boolean sideways = facing.getAxis() == Direction.Axis.X;
        TurretShapes.Brush brush = kept ? null : new TurretShapes.Brush(stack.last(), light, sideways);
        VertexConsumer out = kept ? null : buffers.getBuffer(RenderType.solid());
        Draw draw = (shape, at, cell) -> {
            if (brush == null) TurretMeshes.shape(stack, light, shape, at, cell);
            else {
                brush.cellColour = cell;
                brush.draw(out, shape, at);
            }
        };

        int glow = TurretAssemblerRenderer.mix(DARK, BLUE, up * (c.moves > 0 ? 0.78f + 0.22f * Mth.sin((float) c.phase * 2) : 0.78f));
        if (c.moves == 0 && c.held == 0 && (c.up == 0 || c.up == 1)) still(state, c.up == 1, draw, glow);
        else moving(state, c, draw, gunner, partial, facing, up, moves, ease(c.held), kick, glow);
        if (lit) c.marks = show.marks();
        double since = now - c.changed;
        if (c.full && (lit && c.marks != null || since < 1.1)) pictures(be, c, facing, lit, fights, since, stack, buffers, now);
        stack.popPose();
    }

    /** One that does not move: everything on it in one piece, but for the volley's lever, whose lights are of another colour. */
    private static void still(BlockState state, boolean up, Draw draw, int glow) {
        boolean mast = state.getValue(TurretHubBlock.WIRELESS), one = state.getValue(TurretHubBlock.RADIUS_1), two = state.getValue(TurretHubBlock.RADIUS_2);
        draw.at(TurretShapes.joined("hub.still." + up + mast + one + two, () -> {
            Map<Matrix4f, String> all = new IdentityHashMap<>();
            for (int i = 0; i < 2; i++) all.put(TurretShapes.place("hub.lever." + i).rotateX(up ? i == 0 ? LEAN : -LEAN : SUNK), "hub.lever");
            for (int i = 0; i < 5; i++) all.put(new Matrix4f(), "hub.keys." + i);
            for (int i = 0; mast && i < 3; i++) all.put(TurretShapes.place("hub.ring." + i), "hub.ring." + i);
            if (one) all.put(TurretShapes.place("hub.dish.0"), "hub.dish");
            if (two) all.put(TurretShapes.place("hub.dish.1"), "hub.dish");
            return all;
        }), new Matrix4f(), glow);
        if (state.getValue(TurretHubBlock.VOLLEY)) draw.at("hub.grip", TurretShapes.place("hub.grip").rotateX(0.15f), up ? ORANGE : DARK);
    }

    private static void moving(BlockState state, Console c, Draw draw, @Nullable Entity gunner, float partial, Direction facing, float up, float moves, float held, float kick, int glow) {
        // the levers: they rock by themselves, or go where their gunner looks, each shot a knock
        float side = 0, high = 0;
        if (gunner != null) {
            float turn = (gunner.getViewYRot(partial) - facing.getOpposite().toYRot()) * Mth.DEG_TO_RAD;
            side = Mth.sin(turn);
            high = Mth.clamp(-gunner.getViewXRot(partial) / 90, -1, 1) * 0.35f;
        }
        for (int i = 0; i < 2; i++) {
            float rest = i == 0 ? LEAN : -LEAN, idle = rest + 0.28f * Mth.sin((float) (c.phase * 0.9) + i * 2) * moves, fires = rest * 0.4f + high * 1.4f + kick * 0.16f;
            Matrix4f at = TurretShapes.place("hub.lever." + i).rotateZ(-side * 0.42f * held * up).rotateX(Mth.lerp(up, SUNK, Mth.lerp(held, idle, fires)));
            at.transformPosition(0, 4.3f, 0, c.knobs[i]);
            draw.at("hub.lever", at, DARK);
        }
        double beat = c.phase * 3;
        for (int i = 0; i < 5; i++) {
            float down = moves * (1 - held) > 0.5f && Math.sin(Math.floor(beat) * 12.9 + i * 78.2) > 0.7 ? 0.45f * Mth.sin((float) (beat - Math.floor(beat)) * Mth.PI) : 0;
            draw.at("hub.keys." + i, new Matrix4f().translate(0, -down, 0), DARK);
        }
        if (state.getValue(TurretHubBlock.VOLLEY))
            draw.at("hub.grip", TurretShapes.place("hub.grip").rotateX(Mth.lerp(ease(c.thrown), 0.15f, -0.55f + kick * 0.3f)), TurretAssemblerRenderer.mix(DARK, ORANGE, up));
        if (state.getValue(TurretHubBlock.WIRELESS)) for (int i = 0; i < 3; i++)
            draw.at("hub.ring." + i, TurretShapes.place("hub.ring." + i).translate(0, 0.7f * Mth.sin((float) (c.phase * 1.5) + i * 0.9f) * moves, 0), DARK);
        for (int i = 0; i < 2; i++) if (state.getValue(i == 0 ? TurretHubBlock.RADIUS_1 : TurretHubBlock.RADIUS_2))
            draw.at("hub.dish", TurretShapes.place("hub.dish." + i).rotateY(0.32f * Mth.sin((float) (c.phase * 0.8) + i * 1.8f) * moves), glow);
    }

    private interface Draw {
        void at(String shape, Matrix4f place, int cell);
    }

    /** The three pictures: the turrets of those who may use it, and what opens and closes over them, or over the plain ones. */
    private static void pictures(TurretHubBlockEntity be, Console c, Direction facing, boolean lit, boolean fights, double since, PoseStack stack, MultiBufferSource buffers, double now) {
        VertexConsumer out = buffers.getBuffer(RenderType.solid());
        for (int i = -1; i <= 1; i++) {
            HubPicture p = new HubPicture(out, stack.last(), i < 0 ? "hub.screen.left" : i > 0 ? "hub.screen.right" : "hub.screen.mid");
            int aside = Math.abs(i);
            float open = lit ? ease((since - aside * 0.45) / 0.55) : 1 - ease((since - (1 - aside) * 0.35) / 0.5);
            if (open > 0) {
                if (c.marks != null) {
                    if (i == 0) p.field(be, c.marks, facing, fights, now);
                    else if (i < 0) p.health(c.marks, fights);
                    else p.supplies(c.marks, fights, now);
                } else if (!lit) p.empty();
            }
            if (open < 1) p.shut(open);
        }
    }
}
