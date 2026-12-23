package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.fabricator.JobLook;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.CatalystItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The Gantry Printer's moving pieces (R25, R26): the bridge and the head, parked at the back when idle and rastering over
 * the bed during a job; the product growing on the bed in its own steps; the console's lamp; and the finished product
 * flying to the tray and lying there. The machine's body is the block's baked model; these are a {@link VoxelPen}'s boxes of
 * the same textures, drawn in the model's voxels (see {@link JobLook}) from what the block entity last heard. A job held for
 * its Engram (D493) stands still where it was, its nozzle dark and the lamp blinking amber.
 */
public class WeaponFabricatorRenderer implements BlockEntityRenderer<WeaponFabricatorBlockEntity> {
    private static final int WHITE = VoxelPen.WHITE, ROUND_TEAL = 0x3FE0D0, AMBER = 0xFFB020, SHORT_RED = 0xFF6B5C;
    private final ItemRenderer items;
    private final VoxelPen pen = new VoxelPen();

    public WeaponFabricatorRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
    }

    @Override
    public void render(WeaponFabricatorBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int packedLight, int overlay) {
        if (be.getLevel() == null) return;
        Direction facing = be.getBlockState().getValue(WeaponFabricatorBlock.FACING);
        ItemStack product = be.shown();
        boolean working = be.working() && !product.isEmpty(), held = working && be.held();
        float p = working ? be.shownProgress(partial) : 0;
        JobLook.Build build = JobLook.of(product);

        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        stack.translate(-0.5, 0, -0.5);
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        pen.begin(buffers, stack, packedLight, facing.getAxis() == Direction.Axis.X);

        // the bridge ends a hair proud of the frame, so parked against the back posts it shows and they do not shimmer through
        float hx = JobLook.headX(build, p), hz = JobLook.headZ(build, p), hy = JobLook.headY(build, p), proud = 0.02f;
        pen.box(5 - proud, 13, hz, 27 + proud, 14, hz + 1, pen.gold, WHITE, false);              // the bridge: its gold front edge
        pen.box(5 - proud, 13, hz + 1, 27 + proud, 14, hz + 2 + proud, pen.gunmetal, WHITE, false);
        pen.box(5 - proud, 12, hz, 6 + proud, 13, hz + 2 + proud, pen.gunmetal, WHITE, false);       // its two feet on the rails
        pen.box(26 - proud, 12, hz, 27 + proud, 13, hz + 2 + proud, pen.gunmetal, WHITE, false);
        pen.box(hx, hy + 1, hz, hx + 2, hy + 4, hz + 2, pen.gunmetal, WHITE, false);     // the head, sliding up as the work grows
        pen.box(hx - 0.03f, hy + 3.97f, hz - 0.03f, hx + 2.03f, hy + 5.03f, hz + 2.03f, pen.gold, WHITE, false);
        pen.box(hx, hy, hz, hx + 2, hy + 1, hz + 2, pen.teal, WHITE, working && !held);  // its nozzle, lit while it works, dark while held
        if (working) {
            if (!held) pen.box(26.97f, 8.97f, 0.97f, 28.03f, 10.03f, 2.03f, pen.gold, WHITE, true);  // the console's job lamp
            else if (be.getLevel().getGameTime() / 5 % 2 == 0) pen.box(26.97f, 8.97f, 0.97f, 28.03f, 10.03f, 2.03f, pen.glow, AMBER, true); // held: amber, twice a second (D493)
            grow(build, product, JobLook.done(build, p));
        }

        reader(be, partial);

        ItemStack landed = be.landed();
        if (!landed.isEmpty()) {
            float t = be.landedFor(partial), e = Mth.clamp(t / JobLook.LANDING, 0, 1);
            Vec3 at = JobLook.landing(e);
            stack.pushPose();
            stack.translate(at.x, at.y, 16 - at.z);
            stack.mulPose(Axis.YP.rotationDegrees(360 * e));
            stack.mulPose(Axis.XP.rotationDegrees(90 * e));                       // it ends lying flat in the tray
            stack.scale(7, 7, 7);
            items.renderStatic(landed, ItemDisplayContext.FIXED, pen.light, OverlayTexture.NO_OVERLAY, stack, buffers, be.getLevel(), (int) be.getBlockPos().asLong());
            stack.popPose();
        }
        stack.popPose();
    }

    /** The console's reader (R7): the card upright in it, dipping as WRITE punches it, and the lamp on its front, a hair proud of the model's dark one. */
    private void reader(WeaponFabricatorBlockEntity be, float partial) {
        int card = be.cardShown(), lamp = be.lampShown();
        if (lamp != JobLook.LAMP_DARK) {
            float[] l = JobLook.LAMP;
            pen.box(l[0] - 0.03f, l[1] - 0.03f, l[2] - 0.03f, l[3] + 0.03f, l[4] + 0.03f, l[5], lamp == JobLook.LAMP_RUNS ? pen.gold : lamp == JobLook.LAMP_WAITS ? pen.teal : pen.glow, lamp == JobLook.LAMP_SHORT ? SHORT_RED : WHITE, true);
        }
        if (card == JobLook.NO_CARD) return;
        float age = be.dipAge(partial), top = JobLook.CARD_BOTTOM + JobLook.CARD_ROWS * JobLook.PIXEL - JobLook.dip(age);
        pixels(top, 2, 0, 14, 1, 0, pen.paper);                                      // the paper, its corner cut
        pixels(top, 1, 1, 13, 2, 0, pen.paper);
        pixels(top, 0, 2, 13, 9, 0, pen.paper);
        pixels(top, 13, 1, 14, 9, 0, pen.paperEdge);
        pixels(top, 0, 9, 14, 10, 0, pen.paperEdge);
        for (int x = 2; x < 13; x += 2) pixels(top, x, 2, x + 1, 8, 0.02f, pen.paperRule); // its ruled columns
        if (JobLook.punched(card, age)) for (int[] hole : JobLook.HOLES) pixels(top, hole[0], hole[1], hole[0] + 1, hole[1] + 1, 0.04f, pen.ink);
    }

    /** Pixels of the card, columns and rows from its upper left, the lower corner exclusive, {@code proud} of the paper on both sides. */
    private void pixels(float top, int x0, int y0, int x1, int y1, float proud, net.minecraft.client.renderer.texture.TextureAtlasSprite sprite) {
        pen.box(JobLook.CARD_X + x0 * JobLook.PIXEL, top - y1 * JobLook.PIXEL, JobLook.CARD_Z - 0.05f - proud, JobLook.CARD_X + x1 * JobLook.PIXEL, top - y0 * JobLook.PIXEL, JobLook.CARD_Z + 0.05f + proud, sprite, WHITE, false);
    }

    /** The product's finished steps, each drawn where the bed's teal grid is. */
    private void grow(JobLook.Build build, ItemStack product, int done) {
        switch (build) {
            case PART -> {
                int c = PartItem.colourOf(product);
                for (int i = 0; i < done; i++) {
                    float y = 7 + i;
                    if (i == 1) {                                                  // the bore: open ends, a lit muzzle
                        pen.box(10, y, 6, 22, y + 1, 7, pen.metal, c, false);
                        pen.box(10, y, 8, 22, y + 1, 9, pen.metal, c, false);
                        pen.box(11, y, 7, 20, y + 1, 8, pen.metal, c, false);
                        pen.box(21, y, 7, 22, y + 1, 8, pen.teal, WHITE, true);
                    } else {
                        pen.box(10, y, 6, 11, y + 1, 9, pen.gold, WHITE, false);
                        pen.box(20, y, 6, 22, y + 1, 9, pen.gold, WHITE, false);
                        pen.box(11, y, 6, 20, y + 1, 7, pen.metal, c, false);
                        pen.box(11, y, 8, 20, y + 1, 9, pen.metal, c, false);
                        if (i == 2) {
                            pen.box(11, y, 7, 13, y + 1, 8, pen.metal, c, false);
                            pen.box(13, y, 7, 19, y + 1, 8, pen.dark, WHITE, false);      // the vent along the top
                            pen.box(19, y, 7, 20, y + 1, 8, pen.metal, c, false);
                        } else pen.box(11, y, 7, 20, y + 1, 8, pen.metal, c, false);
                    }
                }
            }
            case CHIP -> {
                int c = AugmentChipItem.colourOf(product);
                if (done > 0) {                                                    // the clasp
                    pen.box(12, 7, 6, 20, 8, 7, pen.gunmetal, WHITE, false);
                    pen.box(12, 7, 9, 20, 8, 10, pen.gunmetal, WHITE, false);
                    pen.box(12, 7, 7, 13, 8, 9, pen.gunmetal, WHITE, false);
                    pen.box(13, 7, 7, 15, 8, 9, pen.gold, WHITE, false);
                    pen.box(15, 7, 7, 17, 8, 9, pen.gunmetal, WHITE, false);
                    pen.box(17, 7, 7, 19, 8, 9, pen.gold, WHITE, false);
                    pen.box(19, 7, 7, 20, 8, 9, pen.gunmetal, WHITE, false);
                }
                if (done > 1) {                                                    // the crystal in its gold frame
                    pen.box(12, 8, 6, 20, 9, 7, pen.gold, WHITE, false);
                    pen.box(12, 8, 9, 20, 9, 10, pen.gold, WHITE, false);
                    pen.box(12, 8, 7, 13, 9, 9, pen.gold, WHITE, false);
                    pen.box(19, 8, 7, 20, 9, 9, pen.gold, WHITE, false);
                    pen.box(13, 8, 7, 19, 9, 9, pen.glow, c, true);
                }
                if (done > 2) pen.box(14, 9, 7, 18, 10, 9, pen.glow, c, true);            // its tip
            }
            case ENGRAM -> {
                float x = JobLook.SLATE_X, z = JobLook.SLATE_Z;                    // the Slate laid on the bed
                pen.box(x, 7, z, x + 10, 7.5f, z + 1, pen.gunmetal, WHITE, false);
                pen.box(x, 7, z + 9, x + 10, 7.5f, z + 10, pen.gunmetal, WHITE, false);
                pen.box(x, 7, z + 1, x + 1, 7.5f, z + 9, pen.gunmetal, WHITE, false);
                pen.box(x + 9, 7, z + 1, x + 10, 7.5f, z + 9, pen.gunmetal, WHITE, false);
                pen.box(x + 1, 7, z + 1, x + 9, 7.4f, z + 9, pen.dark, WHITE, false);
                pen.box(x + 8, 7.5f, z + 8, x + 10, 8, z + 10, pen.gold, WHITE, false);
                for (int i = 0; i < done; i++) {                                   // the glyph, a dot at a time
                    int[] d = JobLook.GLYPH[i];
                    pen.box(x + d[0], 7.4f, z + d[1], x + d[0] + 1, 7.7f, z + d[1] + 1, pen.teal, WHITE, true);
                }
            }
            case CORE -> {
                int c = CoreItem.colourOf(product);
                for (int i = 0; i < done; i++) {
                    float y = 7 + i;
                    boolean cap = i == 0 || i == 3;                                // caps are gunmetal with a lit centre; the middle is lit on its faces
                    pen.box(14, y, 6, 15, y + 1, 7, pen.gunmetal, WHITE, false);
                    pen.box(17, y, 6, 18, y + 1, 7, pen.gunmetal, WHITE, false);
                    pen.box(14, y, 9, 15, y + 1, 10, pen.gunmetal, WHITE, false);
                    pen.box(17, y, 9, 18, y + 1, 10, pen.gunmetal, WHITE, false);
                    pen.box(15, y, 6, 17, y + 1, 7, cap ? pen.gunmetal : pen.glow, cap ? WHITE : c, !cap);
                    pen.box(15, y, 9, 17, y + 1, 10, cap ? pen.gunmetal : pen.glow, cap ? WHITE : c, !cap);
                    pen.box(14, y, 7, 15, y + 1, 9, cap ? pen.gunmetal : pen.glow, cap ? WHITE : c, !cap);
                    pen.box(17, y, 7, 18, y + 1, 9, cap ? pen.gunmetal : pen.glow, cap ? WHITE : c, !cap);
                    pen.box(15, y, 7, 17, y + 1, 9, pen.glow, c, true);
                }
            }
            case STACK -> {
                int c = product.getItem() instanceof CatalystItem ? CatalystItem.colourOf(product) : ROUND_TEAL;
                for (int i = 0; i < done; i++) {
                    float y = 7 + i, x = 13 + (i & 1);                             // three small slabs, each a step along
                    pen.box(x, y, 6, x + 1, y + 1, 9, pen.gunmetal, WHITE, false);
                    pen.box(x + 1, y, 6, x + 5, y + 1, 9, pen.glow, c, true);
                    pen.box(x + 5, y, 6, x + 6, y + 1, 9, pen.gold, WHITE, false);
                }
            }
        }
    }
}
