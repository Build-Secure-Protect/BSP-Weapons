package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.enhancer.SpireLook;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlock;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.Augment;
import com.mrgregles.bsp_weapons.parts.FittedChip;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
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

import java.util.List;

/**
 * The Spire's moving pieces (R16 to R19): the weapon standing barrel up in the socket, the ring parked under the arm or
 * running the weapon's length, the drum with a bay lit for each of the weapon's first three chips, turning while the
 * machine works, the seat lamp, and the item of the operation flying in or out; the ledge folding out of the base's front
 * while a book is in BOOK, the book open on it, or shut and glowing once filled, and the motes spiralling off the weapon
 * into it during EXTRACT (D634, R4, R5). The body is the block's baked model; these
 * are a {@link VoxelPen}'s boxes in the model's voxels (see {@link SpireLook}) and the items' own models.
 */
public class WeaponEnhancerRenderer implements BlockEntityRenderer<WeaponEnhancerBlockEntity> {
    private static final int WHITE = VoxelPen.WHITE;
    /** The standing weapon's height in voxels: the socket to the clamp. */
    private static final float WEAPON_SCALE = 16 * 0.3f, FLOWN_SCALE = 6;
    private static final int COVER = 0x7A4A26, PAGE = 0xE8E2D0, VIOLET = 0xB58CFF;
    private final ItemRenderer items;
    private final VoxelPen pen = new VoxelPen();

    public WeaponEnhancerRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
    }

    @Override
    public void render(WeaponEnhancerBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int packedLight, int overlay) {
        if (be.getLevel() == null) return;
        Direction facing = be.getBlockState().getValue(WeaponEnhancerBlock.FACING);
        float p = be.progress(partial);
        boolean working = p >= 0;
        int operation = be.lastOperation();
        ItemStack weapon = be.weaponShown();
        int seed = (int) be.getBlockPos().asLong();

        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        stack.translate(-0.5, 0, -0.5);
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        pen.begin(buffers, stack, packedLight, facing.getAxis() == Direction.Axis.X);

        float y = SpireLook.ringY(p);                                              // the ring: a gold frame with a teal mark on each side
        pen.box(3, y, 0, 7, y + 1, 1, pen.gold, WHITE, false);
        pen.box(7, y, 0, 9, y + 1, 1, pen.teal, WHITE, working);
        pen.box(9, y, 0, 13, y + 1, 1, pen.gold, WHITE, false);
        float back = 8.97f;                                                        // the back bar runs in the spine's face plate: a hair proud, so it shows
        pen.box(3, y, back, 7, y + 1, 10, pen.gold, WHITE, false);
        pen.box(7, y, back, 9, y + 1, 10, pen.teal, WHITE, working);
        pen.box(9, y, back, 13, y + 1, 10, pen.gold, WHITE, false);
        pen.box(3, y, 1, 4, y + 1, 4, pen.gold, WHITE, false);
        pen.box(3, y, 4, 4, y + 1, 6, pen.teal, WHITE, working);
        pen.box(3, y, 6, 4, y + 1, 9, pen.gold, WHITE, false);
        pen.box(12, y, 1, 13, y + 1, 4, pen.gold, WHITE, false);
        pen.box(12, y, 4, 13, y + 1, 6, pen.teal, WHITE, working);
        pen.box(12, y, 6, 13, y + 1, 9, pen.gold, WHITE, false);
        if (working) pen.box(6.97f, 6.97f, 3.97f, 9.03f, 8.03f, 6.03f, pen.teal, WHITE, true); // the seat lamp

        stack.pushPose();                                                          // the drum, about its own axis
        stack.translate(SpireLook.DRUM_X, 0, 16 - SpireLook.DRUM_Z);
        stack.mulPose(Axis.YP.rotationDegrees(SpireLook.drumTurn(p)));
        pen.frame(stack, 0);
        drum(weapon);
        stack.popPose();
        pen.frame(stack, 16);

        if (!weapon.isEmpty()) {                                                   // the weapon, muzzle up, its top to the spine
            stack.pushPose();
            stack.translate(SpireLook.HEART.x, SpireLook.HEART.y, 16 - SpireLook.HEART.z);
            stack.mulPose(Axis.XP.rotationDegrees(-90));
            float fit = WEAPON_SCALE * (weapon.getItem() instanceof com.mrgregles.bsp_weapons.item.WeaponItem standing ? com.mrgregles.bsp_weapons.assembler.AssemblerLook.fit(standing.pattern()) : 1); // every weapon stands as tall as the pistol
            stack.scale(fit, fit, fit);
            items.renderStatic(weapon, ItemDisplayContext.NONE, pen.light, OverlayTexture.NO_OVERLAY, stack, buffers, be.getLevel(), seed);
            stack.popPose();
        }
        if (working) {
            float in = SpireLook.flightIn(operation, p), out = SpireLook.flightOut(operation, p);
            Vec3 port = SpireLook.port(operation);
            if (in >= 0 && !be.flownIn().isEmpty()) fly(be, be.flownIn(), SpireLook.path(port, SpireLook.HEART, in, operation), SpireLook.size(in), 360 * in, stack, buffers, seed);
            if (out >= 0 && !be.flownOut().isEmpty()) fly(be, be.flownOut(), SpireLook.path(SpireLook.HEART, port, out, operation), SpireLook.size(1 - out), -360 * out, stack, buffers, seed);
            if (operation == com.mrgregles.bsp_weapons.enhancer.Enhancing.OP_EXTRACT) for (int i = 0; i < SpireLook.MOTES; i++) { // the motes, off the weapon into the book
                Vec3 m = SpireLook.mote(i, p);
                if (m != null) pen.box((float) m.x - 0.225f, (float) m.y - 0.225f, (float) m.z - 0.225f, (float) m.x + 0.225f, (float) m.y + 0.225f, (float) m.z + 0.225f, pen.glow, VIOLET, true);
            }
        }
        float seconds = (be.getLevel().getGameTime() % 24000L + partial) / 20f; // kept small, so the glow's pulse stays smooth in an old world
        ledge(be, operation, p, partial, seconds, stack);
        stack.popPose();
    }

    /** The ledge about its hinge, folded out while a book is in BOOK, with the book on it once it is level (R4). */
    private void ledge(WeaponEnhancerBlockEntity be, int operation, float p, float partial, float seconds, PoseStack stack) {
        float fold = be.fold(be.getLevel().getGameTime(), partial);
        int book = be.bookShown();
        stack.pushPose();
        stack.translate(SpireLook.LEDGE_HINGE.x, SpireLook.LEDGE_HINGE.y, 16 - SpireLook.LEDGE_HINGE.z);
        stack.mulPose(Axis.XP.rotationDegrees(SpireLook.ledgeAngle(fold)));
        pen.frame(stack, 0);                                                       // here a negative z reaches out in front
        float w = SpireLook.LEDGE_HALF, d = SpireLook.LEDGE_DEPTH;
        pen.box(-w, 0, -d, w, 0.5f, 0, pen.gunmetal, WHITE, false);                 // the plate
        pen.box(-w, 0.5f, -d, w, 1, -d + 0.5f, pen.gold, WHITE, false);              // the gold rim, front and sides
        pen.box(-w, 0.5f, -d + 0.5f, -w + 0.5f, 1, 0, pen.gold, WHITE, false);
        pen.box(w - 0.5f, 0.5f, -d + 0.5f, w, 1, 0, pen.gold, WHITE, false);
        pen.box(-w + 0.5f, 0.5f, -d + 0.5f, w - 0.5f, 0.55f, 0, pen.dark, WHITE, false); // the tray
        pen.box(-w - 0.4f, -0.2f, -0.6f, -w + 0.4f, 0.6f, 0.2f, pen.teal, WHITE, false); // the hinge pins
        pen.box(w - 0.4f, -0.2f, -0.6f, w + 0.4f, 0.6f, 0.2f, pen.teal, WHITE, false);
        if (book != WeaponEnhancerBlockEntity.NO_BOOK && SpireLook.bookOnLedge(fold)) {
            stack.pushPose();
            stack.translate(0, (SpireLook.BOOK.y - SpireLook.LEDGE_HINGE.y), SpireLook.LEDGE_HINGE.z - SpireLook.BOOK.z);
            stack.scale(SpireLook.BOOK_SCALE, SpireLook.BOOK_SCALE, SpireLook.BOOK_SCALE);
            if (SpireLook.bookShut(book == WeaponEnhancerBlockEntity.FILLED_BOOK, operation, p)) {
                pen.frame(stack, 0);
                float bw = SpireLook.SHUT_HALF_W, bh = SpireLook.SHUT_HALF_H, bd = SpireLook.SHUT_HALF_D;
                pen.box(-bw, -bh, -bd, bw, bh, bd, pen.glow, COVER, false);
                pen.box(-bw + 0.25f, -bh * 0.75f, -bd + 0.1f, SpireLook.PAGES_HALF_W, bh * 0.75f, bd - 0.1f, pen.glow, PAGE, false);
                pen.haze(-1.8f, -0.5f, -1.5f, 1.8f, 0.5f, 1.5f, VIOLET, 0.35f + 0.15f * Mth.sin(seconds * 4)); // it glows, filled
            } else for (int side = -1; side <= 1; side += 2) {                    // open: two halves a little raised at their edges
                stack.pushPose();
                stack.mulPose(Axis.ZP.rotation(side * 0.18f));
                pen.frame(stack, 0);
                float cx = side * 0.85f, px = side * 0.8f;
                pen.box(cx - 0.85f, -0.1f, -1.3f, cx + 0.85f, 0.1f, 1.3f, pen.glow, COVER, false);
                pen.box(px - 0.775f, 0.075f, -1.2f, px + 0.775f, 0.325f, 1.2f, pen.glow, PAGE, false);
                stack.popPose();
            }
            stack.popPose();
        }
        stack.popPose();
        pen.frame(stack, 16);
    }

    private void fly(WeaponEnhancerBlockEntity be, ItemStack item, Vec3 at, float size, float turn, PoseStack stack, MultiBufferSource buffers, int seed) {
        if (size <= 0) return;
        stack.pushPose();
        stack.translate(at.x, at.y, 16 - at.z);
        stack.mulPose(Axis.YP.rotationDegrees(turn));
        stack.scale(FLOWN_SCALE * size, FLOWN_SCALE * size, FLOWN_SCALE * size);
        items.renderStatic(item, ItemDisplayContext.FIXED, pen.light, OverlayTexture.NO_OVERLAY, stack, buffers, be.getLevel(), seed);
        stack.popPose();
    }

    /** The drum about its axis: a gunmetal body with its corners cut, a gold cap, and a bay in each side (front, right, left; the back one is always empty). */
    private void drum(ItemStack weapon) {
        WeaponSpec spec = WeaponItem.specOf(weapon);
        List<FittedChip> chips = spec == null ? List.of() : spec.augments();
        pen.box(-2, 28, -2, 2, 31, 2, pen.gunmetal, WHITE, false);
        pen.box(-2, 31, -2, 2, 32, -1, pen.gold, WHITE, false);                   // the cap
        pen.box(-2, 31, 1, 2, 32, 2, pen.gold, WHITE, false);
        pen.box(-2, 31, -1, -1, 32, 1, pen.gold, WHITE, false);
        pen.box(1, 31, -1, 2, 32, 1, pen.gold, WHITE, false);
        pen.box(-1, 31, -1, 1, 32, 1, pen.dark, WHITE, false);
        for (int side = 0; side < 4; side++) {
            int colour = side < 3 && side < chips.size() ? colourOf(chips.get(side)) : -1;
            for (int part = 0; part < 5; part++) {
                // along the side: a cheek, the bay's two voxels, a cheek; the bay holds a chip's base, crystal and tip, or a dark floor
                float a0 = part == 0 ? -2 : part == 4 ? 1 : -1, a1 = part == 0 ? -1 : part == 4 ? 2 : part == 3 ? 0 : 1;
                if (part == 3 && side == 1) { a0 = 0; a1 = 1; }                    // the right bay's tip sits to the back, as the item's drum has it
                float y0 = 28, y1 = 31;
                var sprite = pen.gunmetal;
                int tint = WHITE;
                boolean lit = false;
                if (part == 1) {
                    y1 = 29;
                    if (colour < 0) sprite = pen.dark;
                } else if (part == 2) {
                    if (colour < 0) continue;
                    y0 = 29; y1 = 30; sprite = pen.glow; tint = colour; lit = true;
                } else if (part == 3) {
                    if (colour < 0) continue;
                    y0 = 30; sprite = pen.glow; tint = colour; lit = true;
                }
                switch (side) {
                    case 0 -> pen.box(a0, y0, -3, a1, y1, -2, sprite, tint, lit);   // front
                    case 1 -> pen.box(2, y0, a0, 3, y1, a1, sprite, tint, lit);     // right
                    case 2 -> pen.box(-3, y0, a0, -2, y1, a1, sprite, tint, lit);   // left
                    default -> pen.box(a0, y0, 2, a1, y1, 3, sprite, tint, lit);    // back
                }
            }
        }
    }

    private static int colourOf(FittedChip chip) {
        Augment augment = WeaponData.augment(chip.augment());
        return augment == null ? Augment.DEFAULT_COLOUR : augment.colour();
    }
}
