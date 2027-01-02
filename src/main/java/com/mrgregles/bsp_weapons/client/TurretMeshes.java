package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.compat.Shaders;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.Sheets;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The turrets' shapes kept on the graphics card (the rules for many turrets, 3): what of a turret moves as one is one mesh, made once
 * for a build and shared by every turret of that build, and a frame only says where each stands. Its body is lit by which way it
 * turns; its cells, its eyes and its hot muzzles are meshes of their own, drawn in the colour of the moment.
 *
 * <p>All turrets of a frame are drawn together once every block entity has been asked, each mesh bound once. That is only while the
 * world's block entities are drawn and with no shader pack, which lays its vertices out its own way: otherwise {@link #turret} sends
 * every face as it always did.
 */
public final class TurretMeshes {
    /** The meshes kept at most; the one unused longest goes first. */
    private static final int KEPT = 1024;
    /** Steps of the gun's tip, in radians, and of a link of the belt, that the belt and the rams are kept in: a fifth of a pixel at the gun, and a third of a link that is gone in a quarter of a second. */
    private static final double TIP = 0.05;
    private static final int BELT = 3;

    /** What a build's meshes depend on: its parts' types and the colour of its metal. */
    record Build(String parts, int metal) {
        static Build of(TurretSpec spec, int metal) {
            StringBuilder b = new StringBuilder(spec.pattern().toString());
            for (PartSpec p : spec.parts()) b.append('|').append(p.type());
            return new Build(b.toString(), metal);
        }
    }

    /** The colours of the moment: the cells', the eyes', how hot the muzzles are and how much of its own colour a wreck has left. */
    record Paint(int cell, int eye, float heat, float clean) {
    }

    /** Where everything stands: the gun, the drum, the recoil and the belt. */
    record Stance(double turn, double up, double spin, double kick, double belt) {
    }

    /** The faces of a mesh: everything lit by the world, the cells, the eyes, the muzzles cold and hot. */
    enum Faces {
        BODY, CELLS, EYES, COLD, HOT;

        boolean lit() {
            return this == BODY || this == COLD;
        }
    }

    private record Key(Object what, Object group, boolean far, int bend, Faces faces, int light) {
    }

    /** A mesh, or none for a group with no such faces. */
    private static final class Mesh {
        @javax.annotation.Nullable
        final VertexBuffer buffer;
        /** The last frame it was asked for in. */
        long used = frame;

        Mesh(@javax.annotation.Nullable VertexBuffer buffer) {
            this.buffer = buffer;
        }
    }

    private record Placed(Matrix4f at, Matrix3f turn, float r, float g, float b, float a) {
    }

    private static final Map<Key, Mesh> MESHES = new LinkedHashMap<>(64, 0.75f, true);
    private static final Map<RenderType, Map<VertexBuffer, List<Placed>>> WAITING = new LinkedHashMap<>(), GLASS = new LinkedHashMap<>();
    private static final List<Consumer<MultiBufferSource>> AFTER = new ArrayList<>();
    private static final Matrix4f VIEW = new Matrix4f();
    private static BufferBuilder builder;
    private static boolean inWorld;
    private static long frame;
    private static int known;
    /** For a measurement: how many meshes have been made. */
    static int made;

    private TurretMeshes() {
    }

    static void register(IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                frame++;
                inWorld = true;
                VIEW.set(e.getPoseStack().last().pose());
            } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
                inWorld = false;
                flush();
            }
        });
        // the textures were put together again (a resource pack): the kept meshes point at the old places
        modBus.addListener((TextureStitchEvent.Post e) -> RenderSystem.recordRenderCall(TurretMeshes::clear));
    }

    private static void clear() {
        for (Mesh m : MESHES.values()) if (m.buffer != null) m.buffer.close();
        MESHES.clear();
    }

    /** Whether meshes may be drawn right now. */
    static boolean usable() {
        return inWorld && !Shaders.inUse();
    }

    /** Counts the frames in which the world's block entities were drawn. */
    static long frame() {
        return frame;
    }

    // ---- a turret

    /** Only faces at least this big, in square sixteenths of a block, throw a Siege turret's shadow. */
    private static final float SHADE = 18;

    /**
     * Draws a turret at {@code stack}'s place, in sixteenths of a block, without its base. {@code stood} is the turn of its frame for one
     * on a wall or a ceiling, or null; {@code sideways} is as {@link TurretShapes.Brush} has it.
     */
    static void turret(PoseStack stack, MultiBufferSource buffers, int light, TurretSpec spec, Build build, Paint paint, Stance s, boolean far, @javax.annotation.Nullable Matrix3f stood, boolean sideways) {
        if (!usable()) {
            TurretShapes.Brush brush = new TurretShapes.Brush(stack.last(), light, sideways);
            brush.stood = stood;
            brush.metalColour = build.metal;
            brush.cellColour = paint.cell;
            brush.eyeColour = paint.eye;
            brush.heat = paint.heat;
            brush.clean = paint.clean;
            boolean shadow = Shaders.shadows();
            brush.culls = inWorld && !shadow;
            if (shadow && TurretLook.siege(spec)) brush.least = SHADE;
            VertexConsumer out = buffers.getBuffer(RenderType.solid());
            TurretLook.compose(spec, s.turn, s.up, s.spin, s.kick, s.belt, far, false, (shape, at) -> brush.draw(out, shape, at));
            return;
        }
        int tip = (int) Math.round(s.up / TIP), on = spec.part(PartKind.FEED) == null ? 0 : Math.floorMod((int) Math.floor(s.belt * BELT), BELT);
        boolean hot = paint.heat > 0.02f;
        for (TurretLook.Group group : TurretLook.Group.values()) {
            if (group == TurretLook.Group.HINGE && (far || !TurretLook.bends(spec))) continue;
            Matrix4f in = TurretLook.frame(spec, group, s.turn, s.up, s.spin, s.kick), at = new Matrix4f(stack.last().pose()).mul(in);
            Matrix3f turn = new Matrix3f(VIEW).transpose().mul(new Matrix3f(stack.last().normal())).mul(new Matrix3f(in)).transpose();
            boolean hinge = group == TurretLook.Group.HINGE;
            for (Faces faces : Faces.values()) {
                if (faces == (hot ? Faces.COLD : Faces.HOT)) continue;
                Key key = new Key(build, group, far, hinge ? tip * BELT + on : 0, faces, faces.lit() ? light : 0);
                VertexBuffer mesh = mesh(key, faces.lit(), (out) -> {
                    TurretShapes.Brush brush = new TurretShapes.Brush(new PoseStack().last(), light, false);
                    brush.metalColour = build.metal;
                    TurretLook.pieces(spec, group, tip * TIP, (double) on / BELT, far, (shape, place) -> brush.plain(out, shape, place, faces));
                });
                if (mesh == null) continue;
                int c = switch (faces) {
                    case CELLS -> paint.cell;
                    case EYES -> paint.eye;
                    case HOT -> TurretAssemblerRenderer.mix(0xB0A8A0, 0xFF6A20, paint.heat);
                    default -> 0xFFFFFF;
                };
                float k = faces.lit() ? paint.clean : 1;
                queue(WAITING, faces.lit() ? Sheets.solidBlockSheet() : RenderType.solid(), mesh, new Placed(at, turn, (c >> 16 & 255) / 255f * k, (c >> 8 & 255) / 255f * k, (c & 255) / 255f * k, 1));
            }
        }
    }

    /** One shape at a place of the frame, its cells in the colour of the moment, for a machine whose moving things are few (the Component Factory). Only while {@link #usable}. */
    static void shape(PoseStack stack, int light, String shape, Matrix4f place, int cell) {
        for (Faces faces : PLAIN) {
            VertexBuffer mesh = mesh(new Key(shape, PLAIN, false, 0, faces, faces.lit() ? light : 0), faces.lit(), out -> new TurretShapes.Brush(new PoseStack().last(), light, false).plain(out, shape, new Matrix4f(), faces));
            int c = faces.lit() ? 0xFFFFFF : cell;
            if (mesh != null) queue(WAITING, faces.lit() ? Sheets.solidBlockSheet() : RenderType.solid(), mesh, new Placed(new Matrix4f(stack.last().pose()).mul(place), turned(stack, place), (c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, 1));
        }
    }

    private static final Faces[] PLAIN = {Faces.BODY, Faces.CELLS};

    /** An item's own model at a place of the frame, in blocks from its corner, kept like the shapes: many machines show the same few. Only while {@link #usable}. */
    static void model(PoseStack stack, int light, net.minecraft.world.item.ItemStack item, Matrix4f place) {
        VertexBuffer mesh = mesh(new Key(item.getItem(), PLAIN, false, 0, Faces.BODY, light), true, out -> model(new PoseStack(), out, light, item));
        if (mesh != null) queue(WAITING, Sheets.solidBlockSheet(), mesh, new Placed(new Matrix4f(stack.last().pose()).mul(place), turned(stack, place), 1, 1, 1, 1));
    }

    static void model(PoseStack stack, VertexConsumer out, int light, net.minecraft.world.item.ItemStack item) {
        var items = Minecraft.getInstance().getItemRenderer();
        items.renderModelLists(items.getItemModelShaper().getItemModel(item), item, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, stack, out);
    }

    /** Which way the world's lights fall on what stands so in the frame. */
    private static Matrix3f turned(PoseStack stack, Matrix4f place) {
        return new Matrix3f(VIEW).transpose().mul(new Matrix3f(stack.last().normal())).mul(place.normalize3x3(new Matrix3f())).transpose();
    }

    /** A see-through shape in one colour, evenly bright, after everything solid. Only while {@link #usable}. */
    static void haze(PoseStack stack, String shape, Matrix4f place, int colour, float alpha) {
        VertexBuffer mesh = mesh(new Key(shape, null, false, 0, Faces.CELLS, 0), true, out -> new TurretShapes.Brush(new PoseStack().last(), 0, false).haze(out, shape, new Matrix4f(), 0xFFFFFF, 1));
        // every face looks up in the mesh, and the lights are given as the world's: evenly bright however it stands
        if (mesh != null) queue(GLASS, Sheets.translucentCullBlockSheet(), mesh, new Placed(new Matrix4f(stack.last().pose()).mul(place), new Matrix3f(), (colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f, (colour & 255) / 255f, alpha));
    }

    /** Has light added after the turrets themselves, which would else be drawn over it. At once where they are not kept waiting. */
    static void after(MultiBufferSource buffers, Consumer<MultiBufferSource> draw) {
        if (usable()) AFTER.add(draw);
        else draw.accept(buffers);
    }

    /**
     * The turret as an item (D792): its head and barrels, about the middle of the head, in sixteenths. One mesh for a build, shaded as it
     * is made, and drawn at once: a chest full of turrets is as many draws as turrets. {@code onScreen}: in a screen, where a shader pack has no say.
     */
    static void item(PoseStack stack, MultiBufferSource buffers, int light, TurretSpec spec, Build build, int cell, boolean wreck, boolean onScreen) {
        TurretLook.Out[] all = new TurretLook.Out[1];
        java.util.function.BiConsumer<VertexConsumer, PoseStack.Pose> faces = (out, pose) -> {
            TurretShapes.Brush brush = new TurretShapes.Brush(pose, light, false);
            brush.metalColour = build.metal;
            brush.cellColour = wreck ? TurretBaseRenderer.DARK : cell;
            if (wreck) brush.eyeColour = TurretBaseRenderer.EYE_OFF;
            brush.clean = wreck ? TurretBaseRenderer.SCORCHED : 1;
            Matrix4f low = new Matrix4f().translate(0, (float) (-16 * TurretLook.pivot(spec)), -2);
            all[0] = (shape, at) -> brush.draw(out, shape, new Matrix4f(low).mul(at));
            if (TurretLook.siege(spec)) TurretLook.folded(spec, (shape, at) -> brush.draw(out, shape, new Matrix4f().scale(0.5f).translate(0, -15, 0).mul(at)));
            else TurretLook.compose(spec, 0.1, 0, 0, false, false, all[0]);
        };
        if (!onScreen && Shaders.inUse()) {
            faces.accept(buffers.getBuffer(RenderType.solid()), stack.last());
            return;
        }
        VertexBuffer mesh = mesh(new Key(build, "item", wreck, cell, Faces.BODY, light), false, out -> faces.accept(out, new PoseStack().last()));
        if (mesh == null) return;
        RenderType layer = RenderType.solid();
        layer.setupRenderState();
        mesh.bind();
        mesh.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.last().pose()), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
        VertexBuffer.unbind();
        layer.clearRenderState();
    }

    /** Tells the meshes of a turret in a screen from those of the same build in the world. */
    private record Stood(Build build) {
    }

    /**
     * A turret on its foot in a screen, about the middle of that foot, in sixteenths, pointing where it points. Each group is one mesh,
     * shaded as it is made and drawn at once: a row of eight costs some fifty small draws, and nothing is built anew while it turns.
     */
    static void stood(PoseStack stack, TurretSpec spec, Build build, int cell, boolean wreck, double turn, double up, double kick) {
        stood(stack, spec, build, cell, wreck, turn, up, kick, 1);
    }

    /** The colours of a shape that is drawn by itself. */
    private record Tinted(String shape, int metal, boolean wreck) {
    }

    /** The same, a Siege turret with so much of it unfolded, 0 to 1: its legs go out, then its house comes up and its barrels slide out. */
    static void stood(PoseStack stack, TurretSpec spec, Build build, int cell, boolean wreck, double turn, double up, double kick, double out) {
        TurretLook.Unfolded u = out < 1 && TurretLook.siege(spec) ? TurretLook.unfolded(spec, out) : null;
        if (u != null) {
            TurretLook.foot(spec, u.legs(), (shape, at) -> {
                VertexBuffer mesh = mesh(new Key(new Tinted(shape, build.metal, wreck), "screen", wreck, 0, Faces.BODY, cell), false, to -> {
                    TurretShapes.Brush brush = new TurretShapes.Brush(new PoseStack().last(), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, false);
                    brush.metalColour = build.metal;
                    brush.cellColour = cell;
                    brush.clean = wreck ? TurretBaseRenderer.SCORCHED : 1;
                    brush.draw(to, shape, new Matrix4f());
                });
                if (mesh == null) return;
                RenderType.solid().setupRenderState();
                mesh.bind();
                mesh.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.last().pose()).mul(at), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
                VertexBuffer.unbind();
                RenderType.solid().clearRenderState();
            });
            stack.pushPose();
            stack.translate(0, -u.down(), 0);
            turn *= u.out();
            up *= u.out();
            kick = kick * u.out() + TurretLook.tucked(spec) * (1 - u.out());
        }
        groups(stack, spec, build, cell, wreck, turn, up, kick, u == null);
        if (u != null) stack.popPose();
    }

    private static void groups(PoseStack stack, TurretSpec spec, Build build, int cell, boolean wreck, double turn, double up, double kick, boolean foot) {
        RenderType layer = RenderType.solid();
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.last().pose());
        Stood of = new Stood(build);
        int tip = (int) Math.round(up / TIP);
        for (int i = foot ? -1 : 0; i < TurretLook.Group.values().length; i++) {
            TurretLook.Group group = i < 0 ? null : TurretLook.Group.values()[i];
            boolean hinge = group == TurretLook.Group.HINGE;
            if (hinge && !TurretLook.bends(spec)) continue;
            VertexBuffer mesh = mesh(new Key(of, group == null ? "foot" : group, wreck, hinge ? tip : 0, Faces.BODY, cell), false, out -> {
                TurretShapes.Brush brush = new TurretShapes.Brush(new PoseStack().last(), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, false);
                brush.metalColour = build.metal;
                brush.cellColour = cell;
                if (wreck) brush.eyeColour = TurretBaseRenderer.EYE_OFF;
                brush.clean = wreck ? TurretBaseRenderer.SCORCHED : 1;
                TurretLook.Out to = (shape, at) -> brush.draw(out, shape, at);
                if (group == null) TurretLook.foot(spec, false, to);
                else TurretLook.pieces(spec, group, tip * TIP, 0, false, to);
            });
            if (mesh == null) continue;
            layer.setupRenderState();
            mesh.bind();
            mesh.drawWithShader(group == null ? view : new Matrix4f(view).mul(TurretLook.frame(spec, group, turn, up, 0, kick)), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            VertexBuffer.unbind();
            layer.clearRenderState();
        }
    }

    /** One shape at a place of the frame in a screen, shaded as it is made and drawn at once like {@link #stood}. A colour is a mesh of its own, so cells that pulse are not for this. */
    static void onScreen(PoseStack stack, String shape, Matrix4f place, int cell) {
        VertexBuffer mesh = mesh(new Key(shape, "screen", false, 0, Faces.BODY, cell), false, out -> {
            TurretShapes.Brush brush = new TurretShapes.Brush(new PoseStack().last(), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, false);
            brush.cellColour = cell;
            brush.draw(out, shape, new Matrix4f());
        });
        if (mesh == null) return;
        RenderType layer = RenderType.solid();
        layer.setupRenderState();
        mesh.bind();
        mesh.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.last().pose()).mul(place), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
        VertexBuffer.unbind();
        layer.clearRenderState();
    }

    // ---- the meshes

    @javax.annotation.Nullable
    private static VertexBuffer mesh(Key key, boolean entity, Consumer<VertexConsumer> faces) {
        if (known != WeaponData.changes()) { // a part may fire something else now, on this server or on another
            known = WeaponData.changes();
            clear();
        }
        Mesh m = MESHES.get(key);
        if (m != null) {
            m.used = frame;
            return m.buffer;
        }
        if (builder == null) builder = new BufferBuilder(1 << 16); // one, kept: its native memory is never given back
        RenderType layer = entity ? Sheets.solidBlockSheet() : RenderType.solid();
        builder.begin(layer.mode(), layer.format());
        faces.accept(builder);
        BufferBuilder.RenderedBuffer done = builder.end();
        VertexBuffer buffer = null;
        if (done.drawState().vertexCount() == 0) done.release();
        else {
            made++;
            buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            buffer.bind();
            buffer.upload(done);
            VertexBuffer.unbind();
        }
        MESHES.put(key, new Mesh(buffer));
        // the longest unused goes first, and none that this frame or the last one drew: a crowd that needs more than are kept has them all, not each made again every frame
        for (Iterator<Mesh> oldest = MESHES.values().iterator(); MESHES.size() > KEPT && oldest.hasNext(); ) {
            Mesh gone = oldest.next();
            if (gone.used >= frame - 1) break;
            if (gone.buffer != null) gone.buffer.close();
            oldest.remove();
        }
        return buffer;
    }

    private static void queue(Map<RenderType, Map<VertexBuffer, List<Placed>>> to, RenderType layer, VertexBuffer mesh, Placed at) {
        to.computeIfAbsent(layer, k -> new LinkedHashMap<>()).computeIfAbsent(mesh, k -> new ArrayList<>()).add(at);
    }

    private static void flush() {
        draw(WAITING);
        draw(GLASS);
        if (AFTER.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        for (Consumer<MultiBufferSource> d : AFTER) d.accept(buffers);
        buffers.endBatch(GlowType.GLOW);
        AFTER.clear();
    }

    private static void lights(Matrix4f turn) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.effects().constantAmbientLight()) Lighting.setupNetherLevel(turn);
        else Lighting.setupLevel(turn);
    }

    /** Every place of a mesh after another: only where it stands, how it is turned to the lights and its colour change between them. */
    private static void draw(Map<RenderType, Map<VertexBuffer, List<Placed>>> waiting) {
        if (waiting.isEmpty()) return;
        Matrix4f view = RenderSystem.getModelViewMatrix(), projection = RenderSystem.getProjectionMatrix(), model = new Matrix4f();
        Matrix3f fog = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());
        RenderSystem.setInverseViewRotationMatrix(new Matrix3f()); // the entity layers measure fog through the camera's turn, which is in the model's matrix here
        waiting.forEach((layer, meshes) -> {
            layer.setupRenderState();
            ShaderInstance shader = RenderSystem.getShader();
            boolean lit = shader.LIGHT0_DIRECTION != null && shader.LIGHT1_DIRECTION != null;
            meshes.forEach((mesh, places) -> {
                if (mesh.isInvalid()) return; // thrown out this very frame to make room: it is made again next frame
                mesh.bind();
                for (int i = 0; i < places.size(); i++) {
                    Placed p = places.get(i);
                    if (lit) lights(new Matrix4f(p.turn));
                    model.set(view).mul(p.at);
                    if (i == 0) {
                        RenderSystem.setShaderColor(p.r, p.g, p.b, p.a);
                        mesh.drawWithShader(model, projection, shader);
                        shader.apply(); // everything not set below stays as the first draw set it
                        continue;
                    }
                    if (lit) {
                        RenderSystem.setupShaderLights(shader);
                        shader.LIGHT0_DIRECTION.upload();
                        shader.LIGHT1_DIRECTION.upload();
                    }
                    if (shader.COLOR_MODULATOR != null) {
                        shader.COLOR_MODULATOR.set(p.r, p.g, p.b, p.a);
                        shader.COLOR_MODULATOR.upload();
                    }
                    if (shader.MODEL_VIEW_MATRIX != null) {
                        shader.MODEL_VIEW_MATRIX.set(model);
                        shader.MODEL_VIEW_MATRIX.upload();
                    }
                    mesh.draw();
                }
                shader.clear();
            });
            RenderSystem.setShaderColor(1, 1, 1, 1);
            layer.clearRenderState();
        });
        VertexBuffer.unbind();
        RenderSystem.setInverseViewRotationMatrix(fog);
        lights(VIEW);
        waiting.clear();
    }
}
