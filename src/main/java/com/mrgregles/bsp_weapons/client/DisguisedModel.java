package com.mrgregles.bsp_weapons.client;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.mrgregles.bsp_weapons.alarm.AlarmBlock;
import com.mrgregles.bsp_weapons.turret.Disguise;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;

/** A block's own model, named as {@code plain}, with each face it is disguised on drawn as that block's instead. */
final class DisguisedModel implements IUnbakedGeometry<DisguisedModel> {
    private final ResourceLocation plain;

    private DisguisedModel(ResourceLocation plain) {
        this.plain = plain;
    }

    static final class Loader implements IGeometryLoader<DisguisedModel> {
        @Override
        public DisguisedModel read(JsonObject json, JsonDeserializationContext context) {
            return new DisguisedModel(new ResourceLocation(GsonHelper.getAsString(json, "plain")));
        }
    }

    @Override
    public void resolveParents(Function<ResourceLocation, UnbakedModel> models, IGeometryBakingContext context) {
        models.apply(plain).resolveParents(models);
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides, ResourceLocation at) {
        return new Baked(baker.bake(plain, state, sprites));
    }

    private static final class Baked extends BakedModelWrapper<BakedModel> {
        Baked(BakedModel plain) {
            super(plain);
        }

        @Nullable
        private static BlockState worn(ModelData data, Direction side) {
            return data.get(Disguise.GAP) == side ? null : HiddenBaseModel.Baked.faces(data)[side.ordinal()];
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
            // what belongs to no face of it is its front, and is not there while the front is disguised, or open and drawn moving
            if (side == null && state != null && (data.get(Disguise.GAP) != null || worn(data, state.getValue(AlarmBlock.FACING)) != null)) return List.of();
            BlockState as = side == null ? null : worn(data, side);
            if (as != null) return HiddenBaseModel.Baked.worn(as, side, rand, type);
            return type == null || super.getRenderTypes(state, rand, ModelData.EMPTY).contains(type) ? super.getQuads(state, side, rand, ModelData.EMPTY, type) : List.of();
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            List<ChunkRenderTypeSet> all = new ArrayList<>(List.of(super.getRenderTypes(state, rand, ModelData.EMPTY)));
            for (BlockState as : HiddenBaseModel.Baked.faces(data)) if (as != null) all.add(HiddenBaseModel.Baked.of(as).getRenderTypes(as, rand, ModelData.EMPTY));
            return ChunkRenderTypeSet.union(all);
        }

        @Override
        public TextureAtlasSprite getParticleIcon(ModelData data) {
            for (Direction side : new Direction[]{Direction.UP, Direction.NORTH}) {
                BlockState as = HiddenBaseModel.Baked.faces(data)[side.ordinal()];
                if (as != null) return HiddenBaseModel.Baked.of(as).getParticleIcon(ModelData.EMPTY);
            }
            return super.getParticleIcon(ModelData.EMPTY);
        }
    }
}
