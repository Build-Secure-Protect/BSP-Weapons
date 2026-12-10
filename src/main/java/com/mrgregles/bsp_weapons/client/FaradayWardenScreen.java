package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.warden.FaradayWardenBlock;
import com.mrgregles.bsp_weapons.warden.FaradayWardenMenu;
import com.mrgregles.bsp_weapons.warden.Warding;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/**
 * The Faraday Warden's screen, the Bench (D429): the block itself turning in the middle, lit as it stands in the world;
 * on the left the ingot slot, the eight charge lamps and their count; on the right the three ring slots, each with its
 * numeral and the seconds it brings a hit down to; under them one line saying whether it covers anything, and the time a
 * hit costs a covered machine in large figures. The machine's part of the screen is 148 rows over the player's
 * inventory; 300 x 232. Text is worked out when the charges or the rings change, not every frame.
 */
public class FaradayWardenScreen extends AbstractContainerScreen<FaradayWardenMenu> {
    private static final int PANEL = 0xFF10151C, SLOT = 0xFF0C0E12, DIM = 0xFF2A2F3A, MUTED = 0xFF9AA3B5, TEXT = 0xFFE6EBF2, TEAL = 0xFF19D3B0, GOLD = 0xFFFFD23A, RED = 0xFFFF6B5C;
    private static final int LAMP_ON = 0xFF7CFFE6, LAMP_OFF = 0xFF123B36, LAMP_RIM = 0xFF06080B, GHOST = 0xC80C0E12;
    private static final int[] RING_COLOUR = {0xFF19D3B0, 0xFF4DA3FF, 0xFFFFD23A};
    private static final String[] ROMAN = {"I", "II", "III"};
    private static final int VIEW_X = 105, VIEW_Y = 21, VIEW = 88, LEFT_X = 24, LEFT_W = 70, RIGHT_X = 228, STATUS_Y = 120, STATUS_W = 164, COST_RIGHT = 292, COST_W = 22, COST_LABEL_RIGHT = 242;
    private static final float TURN = 0.5f, TILT_DEGREES = 24;
    private String title = "", chargeLabel = "", ringsLabel = "", countText = "", status = "", costLabel = "", costText = "";
    private final String[] ringSeconds = new String[Warding.MAX_RINGS];
    private ItemStack ingotGhost = ItemStack.EMPTY;
    private int lastCharges = -1, lastRings = -1, statusColour = TEXT;
    private float spin = 0.7f;
    private long last = System.nanoTime();

    public FaradayWardenScreen(FaradayWardenMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 300;
        imageHeight = 232;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = -1000;
        inventoryLabelX = -1000;
        title = Text.cut(font, Component.translatable("gui." + BspWeapons.MODID + ".warden.title"), 150);
        chargeLabel = Text.cut(font, Component.translatable("gui." + BspWeapons.MODID + ".warden.charge"), LEFT_W);
        ringsLabel = Text.cut(font, Component.translatable("gui." + BspWeapons.MODID + ".warden.rings"), 64);
        var ingots = net.minecraftforge.registries.ForgeRegistries.ITEMS.tags();
        ingotGhost = ingots == null ? ItemStack.EMPTY : ingots.getTag(Warding.CHARGE).stream().findFirst().map(ItemStack::new).orElse(ItemStack.EMPTY);
        costLabel = Text.cut(font, Component.translatable("gui." + BspWeapons.MODID + ".warden.a_hit_costs"), 66);
        for (int i = 0; i < Warding.MAX_RINGS; i++) ringSeconds[i] = Text.cut(font, Component.translatable("gui." + BspWeapons.MODID + ".warden.seconds_short", Warding.seconds(i + 1)), 24);
        lastCharges = -1;
        refresh();
    }

    /** Works the changing text out again when the charges or the rings that count have changed. */
    private void refresh() {
        int charges = menu.charges(), rings = menu.rings();
        if (charges == lastCharges && rings == lastRings) return;
        lastCharges = charges;
        lastRings = rings;
        countText = Text.cut(font, Component.translatable("gui." + BspWeapons.MODID + ".warden.count", charges, Warding.MAX_CHARGES), LEFT_W);
        boolean covering = charges > 0 && rings > 0;
        status = Text.cut(font, charges == 0 ? Component.translatable("gui." + BspWeapons.MODID + ".warden.no_charge") : rings == 0 ? Component.translatable("gui." + BspWeapons.MODID + ".warden.no_ring") : Component.translatable("gui." + BspWeapons.MODID + ".warden.covering", Warding.REACH), STATUS_W);
        statusColour = covering ? TEAL : RED;
        costText = Text.cut(font, Component.translatable("gui." + BspWeapons.MODID + ".warden.seconds", Warding.seconds(covering ? rings : 0)), COST_W);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        refresh();
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, charges = lastCharges, rings = lastRings;
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        frame(g, x, y, imageWidth, imageHeight, DIM);
        g.drawString(font, title, x + 6, y + 6, GOLD, false);
        g.fill(x + 6, y + 18, x + 294, y + 19, DIM);
        // the block, turning
        g.fill(x + VIEW_X - 1, y + VIEW_Y - 1, x + VIEW_X + VIEW + 1, y + VIEW_Y + VIEW + 1, DIM);
        g.fill(x + VIEW_X, y + VIEW_Y, x + VIEW_X + VIEW, y + VIEW_Y + VIEW, SLOT);
        block(g, x + VIEW_X, y + VIEW_Y, charges, rings);
        // the left: the reserve, the eight lamps, the count
        g.drawString(font, chargeLabel, x + LEFT_X, y + 26, MUTED, false);
        slot(g, 0, ghost(Warding.INGOTS));
        for (int i = 0; i < Warding.MAX_CHARGES; i++) {
            int lx = x + LEFT_X + (i % 4) * 9, ly = y + 64 + (i / 4) * 9;
            g.fill(lx, ly, lx + 8, ly + 8, LAMP_RIM);
            g.fill(lx + 1, ly + 1, lx + 7, ly + 7, i < charges ? LAMP_ON : LAMP_OFF);
        }
        g.drawString(font, countText, x + LEFT_X, y + 86, charges > 0 ? TEXT : RED, false);
        // the right: the three rings, each with its numeral and its seconds
        g.drawString(font, ringsLabel, x + RIGHT_X, y + 26, MUTED, false);
        for (int i = 0; i < Warding.MAX_RINGS; i++) {
            slot(g, Warding.RING_1 + i, ghost(Warding.RING_1 + i));
            int sx = x + FaradayWardenMenu.SLOT_XY[Warding.RING_1 + i][0], sy = y + FaradayWardenMenu.SLOT_XY[Warding.RING_1 + i][1];
            boolean counts = i < rings;
            g.drawString(font, ROMAN[i], sx - 6 - font.width(ROMAN[i]), sy + 5, counts ? RING_COLOUR[i] : MUTED, false);
            g.drawString(font, ringSeconds[i], sx + 23, sy + 5, counts ? TEXT : MUTED, false);
        }
        // the foot: whether it covers anything, and what a hit costs
        g.fill(x + 8, y + 114, x + 292, y + 115, DIM);
        g.drawString(font, status, x + 8, y + STATUS_Y, statusColour, false);
        boolean shortened = charges > 0 && rings > 0;
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x + COST_RIGHT - font.width(costText) * 2, y + STATUS_Y - 5, 0);
        pose.scale(2, 2, 1);
        g.drawString(font, costText, 0, 0, shortened ? GOLD : RED, false);
        pose.popPose();
        g.drawString(font, costLabel, x + COST_LABEL_RIGHT - font.width(costLabel), y + STATUS_Y, MUTED, false); // at one place, whatever the figure beside it
        g.drawString(font, playerInventoryTitle, x + FaradayWardenMenu.INVENTORY_X, y + 139, MUTED, false);
        // the player's inventory
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) cell(g, x + FaradayWardenMenu.INVENTORY_X + col * 18, y + FaradayWardenMenu.INVENTORY_Y + row * 18);
        for (int col = 0; col < 9; col++) cell(g, x + FaradayWardenMenu.INVENTORY_X + col * 18, y + FaradayWardenMenu.HOTBAR_Y);
    }

    /** What an empty slot shows faintly: the thing that goes in it. */
    private ItemStack ghost(int slot) {
        if (menu.slots.get(slot).hasItem()) return ItemStack.EMPTY;
        if (slot == Warding.INGOTS) return ingotGhost;
        return new ItemStack(ModItems.DAMPING_RINGS.get(slot - Warding.RING_1).get());
    }

    private void slot(GuiGraphics g, int slot, ItemStack ghost) {
        int sx = leftPos + FaradayWardenMenu.SLOT_XY[slot][0], sy = topPos + FaradayWardenMenu.SLOT_XY[slot][1];
        cell(g, sx, sy);
        if (ghost.isEmpty()) return;
        g.renderItem(ghost, sx + 1, sy + 1);
        g.pose().pushPose();
        g.pose().translate(0, 0, 250); // over the item, under a carried stack
        g.fill(sx + 1, sy + 1, sx + 17, sy + 17, GHOST);
        g.pose().popPose();
    }

    private static void cell(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, DIM);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT);
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int colour) {
        g.fill(x, y, x + w, y + 1, colour);
        g.fill(x, y + h - 1, x + w, y + h, colour);
        g.fill(x, y, x + 1, y + h, colour);
        g.fill(x + w - 1, y, x + w, y + h, colour);
    }

    /** The block as its state draws it in the world, with these charges and rings, turning in its window. */
    private void block(GuiGraphics g, int x, int y, int charges, int rings) {
        long now = System.nanoTime();
        spin += Math.min(0.1f, (now - last) / 1e9f) * TURN;
        last = now;
        BlockState state = ModBlocks.FARADAY_WARDEN.get().defaultBlockState()
                .setValue(FaradayWardenBlock.CHARGES, Math.max(0, Math.min(Warding.MAX_CHARGES, charges))).setValue(FaradayWardenBlock.RINGS, Math.max(0, Math.min(Warding.MAX_RINGS, rings)));
        float scale = VIEW * 0.52f;
        PoseStack pose = g.pose();
        g.enableScissor(x, y, x + VIEW, y + VIEW);
        pose.pushPose();
        pose.translate(x + VIEW / 2f, y + VIEW / 2f, 150);
        pose.mulPoseMatrix(new Matrix4f().scaling(1, -1, 1)); // the screen's y runs down, a model's up: as the game does for an item in a slot
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(TILT_DEGREES));
        pose.mulPose(Axis.YP.rotation(spin));
        pose.translate(-0.5f, -0.5f, -0.5f);
        Lighting.setupFor3DItems();
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        g.flush();
        pose.popPose();
        g.disableScissor();
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // drawn in renderBg
    }
}
