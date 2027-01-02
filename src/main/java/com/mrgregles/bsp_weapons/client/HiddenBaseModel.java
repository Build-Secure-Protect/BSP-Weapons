package com.mrgregles.bsp_weapons.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import javax.annotation.Nullable;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.mrgregles.bsp_weapons.turret.Disguise;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.IDynamicBakedModel;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;
import net.minecraftforge.client.model.pipeline.QuadBakingVertexConsumer;

/**
 * How a space of a hidden base is drawn, by the ground's own mesh like any block: on each outer face the disguise's own picture, or
 * where it has none its share of the picture of that whole side. One model serves every space of a base, for the state says which.
 */
public final class HiddenBaseModel implements IUnbakedGeometry<HiddenBaseModel> {
    static void register(ModelEvent.RegisterGeometryLoaders event) {
        event.register("hidden_base", new Loader());
        event.register("disguised", new DisguisedModel.Loader());
    }

    private static final class Loader implements IGeometryLoader<HiddenBaseModel> {
        @Override
        public HiddenBaseModel read(JsonObject json, JsonDeserializationContext context) {
            return new HiddenBaseModel();
        }
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides, ResourceLocation at) {
        return new Baked(sprites.apply(context.getMaterial("side")), sprites.apply(context.getMaterial("doors")), sprites.apply(context.getMaterial("back")));
    }

    private record Face(BlockState state, Direction side) {
    }

    static final class Baked implements IDynamicBakedModel {
        private static final ChunkRenderTypeSet PLATES = ChunkRenderTypeSet.of(RenderType.solid());
        private final TextureAtlasSprite side, doors, back;
        /** Its own plates, made once for each face of each state that is looked at. */
        private final Map<Face, BakedQuad> plates = new ConcurrentHashMap<>();

        Baked(TextureAtlasSprite side, TextureAtlasSprite doors, TextureAtlasSprite back) {
            this.side = side;
            this.doors = doors;
            this.back = back;
        }

        static BlockState[] faces(ModelData data) {
            BlockState[] faces = data.get(Disguise.FACES);
            return faces == null ? new BlockState[6] : faces;
        }

        static BakedModel of(BlockState as) {
            return Minecraft.getInstance().getBlockRenderer().getBlockModel(as);
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
            if (state == null || side == null || !(state.getBlock() instanceof HiddenBaseBlock block) || !block.outer(state, side) || data.get(Disguise.GAP) == side) return List.of();
            BlockState as = faces(data)[side.ordinal()];
            if (as == null) return type == null || type == RenderType.solid() ? List.of(plates.computeIfAbsent(new Face(state, side), f -> plate(block, state, side))) : List.of();
            return worn(as, side, rand, type);
        }

        /** This face of the block it is disguised as. */
        static List<BakedQuad> worn(BlockState as, Direction side, RandomSource rand, @Nullable RenderType type) {
            BakedModel model = of(as);
            long seed = rand.nextLong();
            if (type != null && !model.getRenderTypes(as, RandomSource.create(seed), ModelData.EMPTY).contains(type)) return List.of();
            List<BakedQuad> out = new ArrayList<>();
            for (Direction from : new Direction[]{side, null}) {
                for (BakedQuad q : model.getQuads(as, from, RandomSource.create(seed), ModelData.EMPTY, type)) {
                    if (from == null && q.getDirection() != side) continue;
                    out.add(q.isTinted() ? new BakedQuad(q.getVertices(), HiddenBaseClient.tint(side, q.getTintIndex()), q.getDirection(), q.getSprite(), q.isShade(), q.hasAmbientOcclusion()) : q);
                }
            }
            return out;
        }

        /** This space's share of a whole side's picture. A picture's top is where the doors are; on the doors' side it is one end of the line between them. */
        private BakedQuad plate(HiddenBaseBlock block, BlockState state, Direction side) {
            Direction facing = state.getValue(HiddenBaseBlock.FACING), a = HiddenBaseBlock.firstWay(facing), b = HiddenBaseBlock.secondWay(facing);
            boolean level = side.getAxis() == facing.getAxis();
            Vec3 up = way(level ? state.getValue(HiddenBaseBlock.ACROSS) ? a : b : facing), out = way(side), right = up.cross(out);
            TextureAtlasSprite sprite = side == facing ? doors : level ? back : this.side;
            int n = block.size(), part = state.getValue(block.part());
            Vec3 cell = way(a).scale(part % n).add(way(b).scale(part / n % n)).add(way(facing).scale(part / (n * n))), mid = way(a).add(way(b)).scale((n - 1) / 2.0).add(way(facing).scale((block.deep() - 1) / 2.0));
            BakedQuad[] made = new BakedQuad[1];
            QuadBakingVertexConsumer to = new QuadBakingVertexConsumer(q -> made[0] = q);
            to.setSprite(sprite);
            to.setDirection(side);
            to.setShade(true);
            to.setHasAmbientOcclusion(true);
            for (int[] c : new int[][]{{-1, 1}, {-1, -1}, {1, -1}, {1, 1}}) { // counter-clockwise from outside, from the upper left
                Vec3 at = right.scale(c[0] / 2.0).add(up.scale(c[1] / 2.0)).add(out.scale(0.5)), whole = cell.subtract(mid).add(at);
                double u = whole.dot(right) / n + 0.5, v = 0.5 - whole.dot(up) / (level ? n : block.deep());
                to.vertex(at.x + 0.5, at.y + 0.5, at.z + 0.5).color(255, 255, 255, 255).uv(sprite.getU(u * 16), sprite.getV(v * 16)).uv2(0).normal((float) out.x, (float) out.y, (float) out.z).endVertex();
            }
            return made[0];
        }

        private static Vec3 way(Direction d) {
            Vec3i n = d.getNormal();
            return new Vec3(n.getX(), n.getY(), n.getZ());
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            List<ChunkRenderTypeSet> all = new ArrayList<>(List.of(PLATES));
            for (BlockState as : faces(data)) if (as != null) all.add(of(as).getRenderTypes(as, rand, ModelData.EMPTY));
            return ChunkRenderTypeSet.union(all);
        }

        @Override
        public boolean useAmbientOcclusion() {
            return true;
        }

        @Override
        public boolean isGui3d() {
            return true;
        }

        @Override
        public boolean usesBlockLight() {
            return true;
        }

        @Override
        public boolean isCustomRenderer() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleIcon() {
            return side;
        }

        /** Its dust is its disguise's: the upper face's, else the first it has. */
        @Override
        public TextureAtlasSprite getParticleIcon(ModelData data) {
            BlockState[] faces = faces(data);
            BlockState as = faces[Direction.UP.ordinal()];
            for (int i = 0; as == null && i < 6; i++) as = faces[i];
            return as == null ? side : of(as).getParticleIcon(ModelData.EMPTY);
        }

        @Override
        public ItemOverrides getOverrides() {
            return ItemOverrides.EMPTY;
        }
    }
}
