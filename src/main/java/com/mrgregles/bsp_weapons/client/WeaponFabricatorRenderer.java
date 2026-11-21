package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.fabricator.JobLook;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.CatalystItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The Gantry Printer's moving pieces (R25, R26): the bridge and the head, parked at the back when idle and rastering over
 * the bed during a job; the product growing on the bed in its own steps; the console's lamp; and the finished product
 * flying to the tray and lying there. The machine's body is the block's baked model; these are boxes of the same textures,
 * drawn in the model's voxels (see {@link JobLook}) from what the block entity last heard. Nothing is kept across calls.
 */
public class WeaponFabricatorRenderer implements BlockEntityRenderer<WeaponFabricatorBlockEntity> {
    private static final int WHITE = 0xFFFFFF, CRYSTAL_GOLD = 0xFFD23A, ROUND_TEAL = 0x3FE0D0;
    private final ItemRenderer items;
    private final TextureAtlasSprite gunmetal, gold, dark, teal, metal, glow;

    // one draw's state: set at the top of render, read by box
    private VertexConsumer out;
    private Matrix4f pose;
    private Matrix3f normal;
    private int light;
    private boolean turned;

    public WeaponFabricatorRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
        gunmetal = sprite("part_gunmetal");
        gold = sprite("part_gold");
        dark = sprite("part_dark");
        teal = sprite("part_teal");
        metal = sprite("part_metal");
        glow = sprite("part_glow");
    }

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(new ResourceLocation(BspWeapons.MODID, "item/" + name));
    }

    @Override
    public void render(WeaponFabricatorBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int packedLight, int overlay) {
        if (be.getLevel() == null) return;
        Direction facing = be.getBlockState().getValue(WeaponFabricatorBlock.FACING);
        ItemStack product = be.shown();
        boolean working = be.working() && !product.isEmpty();
        float p = working ? be.shownProgress(partial) : 0;
        JobLook.Build build = JobLook.of(product);

        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        stack.translate(-0.5, 0, -0.5);
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        out = buffers.getBuffer(RenderType.solid());
        pose = stack.last().pose();
        normal = stack.last().normal();
        light = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
        turned = facing.getAxis() == Direction.Axis.X;

        float hx = JobLook.headX(build, p), hz = JobLook.headZ(build, p);
        box(5, 13, hz, 27, 14, hz + 1, gold, WHITE, false);                       // the bridge: its gold front edge
        box(5, 13, hz + 1, 27, 14, hz + 2, gunmetal, WHITE, false);
        box(5, 12, hz, 6, 13, hz + 2, gunmetal, WHITE, false);                    // its two feet on the rails
        box(26, 12, hz, 27, 13, hz + 2, gunmetal, WHITE, false);
        box(hx, 10, hz, hx + 2, 13, hz + 2, gunmetal, WHITE, false);              // the head
        box(hx - 0.03f, 12.97f, hz - 0.03f, hx + 2.03f, 14.03f, hz + 2.03f, gold, WHITE, false);
        box(hx, 9, hz, hx + 2, 10, hz + 2, teal, WHITE, working);                 // its nozzle, lit while it works
        if (working) {
            box(26.97f, 8.97f, 0.97f, 28.03f, 10.03f, 2.03f, gold, WHITE, true);  // the console's job lamp
            grow(build, product, JobLook.done(build, p));
        }
        out = null;

        ItemStack landed = be.landed();
        if (!landed.isEmpty()) {
            float t = be.landedFor(partial), e = Mth.clamp(t / JobLook.LANDING, 0, 1);
            Vec3 at = JobLook.landing(e);
            stack.pushPose();
            stack.translate(at.x, at.y, 16 - at.z);
            stack.mulPose(Axis.YP.rotationDegrees(360 * e));
            stack.mulPose(Axis.XP.rotationDegrees(90 * e));                       // it ends lying flat in the tray
            stack.scale(7, 7, 7);
            items.renderStatic(landed, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, stack, buffers, be.getLevel(), (int) be.getBlockPos().asLong());
            stack.popPose();
        }
        stack.popPose();
    }

    /** The product's finished steps, each drawn where the bed's teal grid is. */
    private void grow(JobLook.Build build, ItemStack product, int done) {
        switch (build) {
            case PART -> {
                int c = PartItem.colourOf(product);
                for (int i = 0; i < done; i++) {
                    float y = 7 + i;
                    if (i == 1) {                                                  // the bore: open ends, a lit muzzle
                        box(10, y, 6, 22, y + 1, 7, metal, c, false);
                        box(10, y, 8, 22, y + 1, 9, metal, c, false);
                        box(11, y, 7, 20, y + 1, 8, metal, c, false);
                        box(21, y, 7, 22, y + 1, 8, teal, WHITE, true);
                    } else {
                        box(10, y, 6, 11, y + 1, 9, gold, WHITE, false);
                        box(20, y, 6, 22, y + 1, 9, gold, WHITE, false);
                        box(11, y, 6, 20, y + 1, 7, metal, c, false);
                        box(11, y, 8, 20, y + 1, 9, metal, c, false);
                        if (i == 2) {
                            box(11, y, 7, 13, y + 1, 8, metal, c, false);
                            box(13, y, 7, 19, y + 1, 8, dark, WHITE, false);      // the vent along the top
                            box(19, y, 7, 20, y + 1, 8, metal, c, false);
                        } else box(11, y, 7, 20, y + 1, 8, metal, c, false);
                    }
                }
            }
            case CHIP -> {
                int c = AugmentChipItem.colourOf(product);
                if (done > 0) {                                                    // the clasp
                    box(12, 7, 6, 20, 8, 7, gunmetal, WHITE, false);
                    box(12, 7, 9, 20, 8, 10, gunmetal, WHITE, false);
                    box(12, 7, 7, 13, 8, 9, gunmetal, WHITE, false);
                    box(13, 7, 7, 15, 8, 9, gold, WHITE, false);
                    box(15, 7, 7, 17, 8, 9, gunmetal, WHITE, false);
                    box(17, 7, 7, 19, 8, 9, gold, WHITE, false);
                    box(19, 7, 7, 20, 8, 9, gunmetal, WHITE, false);
                }
                if (done > 1) {                                                    // the crystal in its gold frame
                    box(12, 8, 6, 20, 9, 7, gold, WHITE, false);
                    box(12, 8, 9, 20, 9, 10, gold, WHITE, false);
                    box(12, 8, 7, 13, 9, 9, gold, WHITE, false);
                    box(19, 8, 7, 20, 9, 9, gold, WHITE, false);
                    box(13, 8, 7, 19, 9, 9, glow, c, true);
                }
                if (done > 2) box(14, 9, 7, 18, 10, 9, glow, c, true);            // its tip
            }
            case ENGRAM -> {
                float x = JobLook.SLATE_X, z = JobLook.SLATE_Z;                    // the Slate laid on the bed
                box(x, 7, z, x + 10, 7.5f, z + 1, gunmetal, WHITE, false);
                box(x, 7, z + 9, x + 10, 7.5f, z + 10, gunmetal, WHITE, false);
                box(x, 7, z + 1, x + 1, 7.5f, z + 9, gunmetal, WHITE, false);
                box(x + 9, 7, z + 1, x + 10, 7.5f, z + 9, gunmetal, WHITE, false);
                box(x + 1, 7, z + 1, x + 9, 7.4f, z + 9, dark, WHITE, false);
                box(x + 8, 7.5f, z + 8, x + 10, 8, z + 10, gold, WHITE, false);
                for (int i = 0; i < done; i++) {                                   // the glyph, a dot at a time
                    int[] d = JobLook.GLYPH[i];
                    box(x + d[0], 7.4f, z + d[1], x + d[0] + 1, 7.7f, z + d[1] + 1, teal, WHITE, true);
                }
            }
            case CORE -> {
                int c = CoreItem.colourOf(product);
                for (int i = 0; i < done; i++) {
                    float y = 7 + i;
                    boolean cap = i == 0 || i == 3;                                // caps are gunmetal with a lit centre; the middle is lit on its faces
                    box(14, y, 6, 15, y + 1, 7, gunmetal, WHITE, false);
                    box(17, y, 6, 18, y + 1, 7, gunmetal, WHITE, false);
                    box(14, y, 9, 15, y + 1, 10, gunmetal, WHITE, false);
                    box(17, y, 9, 18, y + 1, 10, gunmetal, WHITE, false);
                    box(15, y, 6, 17, y + 1, 7, cap ? gunmetal : glow, cap ? WHITE : c, !cap);
                    box(15, y, 9, 17, y + 1, 10, cap ? gunmetal : glow, cap ? WHITE : c, !cap);
                    box(14, y, 7, 15, y + 1, 9, cap ? gunmetal : glow, cap ? WHITE : c, !cap);
                    box(17, y, 7, 18, y + 1, 9, cap ? gunmetal : glow, cap ? WHITE : c, !cap);
                    box(15, y, 7, 17, y + 1, 9, glow, c, true);
                }
            }
            case STACK -> {
                int c = product.getItem() instanceof CatalystItem ? CatalystItem.colourOf(product) : ROUND_TEAL;
                for (int i = 0; i < done; i++) {
                    float y = 7 + i, x = 13 + (i & 1);                             // three small slabs, each a step along
                    box(x, y, 6, x + 1, y + 1, 9, gunmetal, WHITE, false);
                    box(x + 1, y, 6, x + 5, y + 1, 9, glow, c, true);
                    box(x + 5, y, 6, x + 6, y + 1, 9, gold, WHITE, false);
                }
            }
        }
    }

    /**
     * A box in the model's voxels (z 0 at the machine's front), textured a texel to the voxel and shaded as the game shades
     * block faces; {@code lit} draws it at full brightness.
     */
    private void box(float x0, float y0, float pz0, float x1, float y1, float pz1, TextureAtlasSprite sprite, int colour, boolean lit) {
        float z0 = 16 - pz1, z1 = 16 - pz0;                                        // the model's front is its south face
        float w = Math.min(16, x1 - x0), h = Math.min(16, y1 - y0), d = Math.min(16, z1 - z0);
        float side = lit ? 1 : turned ? 0.8f : 0.6f, face = lit ? 1 : turned ? 0.6f : 0.8f;
        int l = lit ? LightTexture.FULL_BRIGHT : light;
        quad(sprite, colour, 1, l, w, d, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(sprite, colour, lit ? 1 : 0.5f, l, w, d, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(sprite, colour, face, l, w, h, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(sprite, colour, face, l, w, h, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(sprite, colour, side, l, d, h, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(sprite, colour, side, l, d, h, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private void quad(TextureAtlasSprite sprite, int colour, float shade, int l, float us, float vs, float nx, float ny, float nz,
                      float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        float r = ((colour >> 16) & 255) / 255f * shade, g = ((colour >> 8) & 255) / 255f * shade, b = (colour & 255) / 255f * shade;
        float u0 = sprite.getU(0), u1 = sprite.getU(us), v0 = sprite.getV(0), v1 = sprite.getV(vs);
        out.vertex(pose, ax, ay, az).color(r, g, b, 1).uv(u0, v0).uv2(l).normal(normal, nx, ny, nz).endVertex();
        out.vertex(pose, bx, by, bz).color(r, g, b, 1).uv(u0, v1).uv2(l).normal(normal, nx, ny, nz).endVertex();
        out.vertex(pose, cx, cy, cz).color(r, g, b, 1).uv(u1, v1).uv2(l).normal(normal, nx, ny, nz).endVertex();
        out.vertex(pose, dx, dy, dz).color(r, g, b, 1).uv(u1, v0).uv2(l).normal(normal, nx, ny, nz).endVertex();
    }
}
