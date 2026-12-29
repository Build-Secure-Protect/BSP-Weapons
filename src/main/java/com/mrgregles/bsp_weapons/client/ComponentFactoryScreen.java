package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlock;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity.Status;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryMenu;
import com.mrgregles.bsp_weapons.factory.ComponentRecipe;
import com.mrgregles.bsp_weapons.factory.TurretComponent;
import com.mrgregles.bsp_weapons.network.ComponentFactoryActionPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/**
 * The Component Factory's screen, the Factory Floor (D827): the player's own machine at work in the middle, its ingredients to the
 * left, its two ports, what is done, its upgrades and its power to the right, and the seven components to choose from below. A
 * space that is empty shows faintly what belongs in it. Choosing and setting a port go to the server, which decides.
 */
public class ComponentFactoryScreen extends AbstractContainerScreen<ComponentFactoryMenu> {
    private static final int PANEL = 0xFF1B1C1E, EDGE = 0xFF4A4D51, DEEP = 0xFF0C0D0E, SLOT = 0xFF101112, DIM = 0xFF3A3D41, MUTED = 0xFFB0B2B4, TEXT = 0xFFF0EEE9, GOLD = 0xFFD0A652, FAINT = 0xFF7D8184,
            BAD = 0xFFFF8A6E, KEY = 0xFF2A2C2F, KEY_EDGE = 0xFF6E7377, KEY_OVER = 0xFF383B3F, CHOSEN = 0xFF4A3A1E, CHARGE = 0xFF4F7E94, BLUE = 0xFF9FD8EC, AMBER = 0xFFE08A3C, UNLIT = 0xFF24282B, VEIL = 0xB4101112;
    /** The gold bar over the words under the stage: a click there opens the recipe pages. */
    public static final int PAGES_X = 39, PAGES_Y = 145, PAGES_W = 186, PAGES_H = 16;
    private static final int STAGE_X = 39, STAGE_Y = 20, STAGE_W = 186, STAGE_H = 124, BAR_Y = 146, SAY_Y = 152, TAB_X = 243, TAB_Y = 4, TAB_W = 45, TAB_H = 13, RIGHT = 231, RIGHT_W = 103,
            PORT_Y = 20, PORT_H = 19, PORT_STEP = 21, POWER_Y = 98, GAUGE_Y = 105, GAUGE_H = 9, RATE_Y = 119, HINT_Y = 128, CARD_X = 175, CARD_Y = 161, CARD_W = 39, CARD_H = 37, ACROSS = 4, DONE_Y = 67;
    private static final float SCALE = 3.35f;
    private static final String[] PORTS = {"line_1", "line_2", "both", "shut"};
    /** The line each player last looked at, kept from one factory to the next. */
    private static int line;

    private final ItemStack[] icons = new ItemStack[TurretComponent.values().length];
    private final String[] names = new String[icons.length];
    private float turn;
    private boolean dragging;

    public ComponentFactoryScreen(ComponentFactoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 340;
        imageHeight = 240;
    }

    private static net.minecraft.network.chat.MutableComponent words(String tail, Object... args) {
        return Component.translatable("gui." + BspWeapons.MODID + ".component_factory." + tail, args);
    }

    private ComponentFactoryBlockEntity machine() {
        return menu.blockEntity();
    }

    @Override
    protected void init() {
        super.init();
        for (TurretComponent c : TurretComponent.values()) {
            icons[c.ordinal()] = new ItemStack(ModItems.COMPONENTS.get(c).get());
            names[c.ordinal()] = Text.cut(font, icons[c.ordinal()].getHoverName(), (CARD_W - 1) * 2);
        }
    }

    /** The line looked at: the second only while the machine has it. */
    private int line() {
        return machine().live(line) ? line : 0;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, line = line();
        ComponentFactoryBlockEntity be = machine();
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        bevel(g, x, y, imageWidth, imageHeight, EDGE, DEEP);
        g.drawString(font, title, x + 6, y + 6, GOLD, false);
        for (int i = 0; i < ComponentFactoryBlockEntity.LINES; i++) {
            boolean live = be.live(i), over = live && over(mouseX, mouseY, TAB_X + i * (TAB_W + 1), TAB_Y, TAB_W, TAB_H);
            int tx = x + TAB_X + i * (TAB_W + 1), ty = y + TAB_Y;
            g.fill(tx, ty, tx + TAB_W, ty + TAB_H, i == line ? CHOSEN : over ? KEY_OVER : KEY);
            bevel(g, tx, ty, TAB_W, TAB_H, i == line ? GOLD : KEY_EDGE, DEEP);
            g.fill(tx + 3, ty + 5, tx + 6, ty + 8, lamp(i));
            g.drawString(font, words(PORTS[i]), tx + 9, ty + 3, live ? i == line ? TEXT : MUTED : DIM, false);
        }
        stage(g, x + STAGE_X, y + STAGE_Y, partial);
        // how far the job is, and what the line is doing or waits for
        g.fill(x + STAGE_X, y + BAR_Y, x + STAGE_X + STAGE_W, y + BAR_Y + 4, DEEP);
        g.fill(x + STAGE_X, y + BAR_Y, x + STAGE_X + (int) (STAGE_W * be.progress(line, partial)), y + BAR_Y + 4, GOLD);
        Status s = status(line);
        g.drawString(font, Text.cut(font, say(line, s), STAGE_W), x + STAGE_X, y + SAY_Y, s == Status.WORKING ? TEXT : s == Status.NO_COMPONENT ? GOLD : BAD, false);

        for (int i = 0; i < ComponentFactoryBlockEntity.SLOTS; i++) {
            if (!menu.shows(i)) continue;
            int sx = x + ComponentFactoryMenu.SLOT_XY[i][0], sy = y + ComponentFactoryMenu.SLOT_XY[i][1];
            slot(g, sx, sy);
            ItemStack belongs = belongs(i);
            if (be.items().getStackInSlot(i).isEmpty() && !belongs.isEmpty()) {
                g.renderItem(belongs, sx + 1, sy + 1);
                g.pose().pushPose();
                g.pose().translate(0, 0, 200); // over the picture
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, VEIL);
                g.pose().popPose();
            }
        }
        small(g, words("in", 1).getString(), x + 7, y + 21, MUTED);
        if (menu.shows(ComponentRecipe.MOST)) small(g, words("in", 2).getString(), x + 7, y + 71, MUTED);
        for (int p = 0; p < 2; p++) port(g, x + RIGHT, y + PORT_Y + p * PORT_STEP, p, over(mouseX, mouseY, RIGHT, PORT_Y + p * PORT_STEP, RIGHT_W, PORT_H));
        small(g, words("done").getString(), x + RIGHT, y + DONE_Y, MUTED);
        small(g, words("upgrades").getString(), x + 277, y + DONE_Y, MUTED);

        int charge = menu.energyStored(), most = Math.max(1, menu.energyCapacity()), speeds = be.speeds();
        small(g, words("power").getString(), x + RIGHT, y + POWER_Y, MUTED);
        String fe = words("fe", grouped(charge)).getString();
        small(g, fe, x + RIGHT + RIGHT_W - font.width(fe) / 2, y + POWER_Y, TEXT);
        g.fill(x + RIGHT, y + GAUGE_Y, x + RIGHT + RIGHT_W, y + GAUGE_Y + GAUGE_H, DIM);
        g.fill(x + RIGHT + 1, y + GAUGE_Y + 1, x + RIGHT + RIGHT_W - 1, y + GAUGE_Y + GAUGE_H - 1, DEEP);
        g.fill(x + RIGHT + 1, y + GAUGE_Y + 1, x + RIGHT + 1 + (int) ((long) (RIGHT_W - 2) * Math.min(charge, most) / most), y + GAUGE_Y + GAUGE_H - 1, CHARGE);
        String seconds = String.format(Locale.ROOT, "%.1f", ComponentFactoryBlockEntity.jobTicks(speeds) / 20f).replace(".0", "");
        small(g, Text.cut(font, words("rate", seconds, grouped(ComponentFactoryBlockEntity.jobCharge(speeds))), RIGHT_W * 2), x + RIGHT, y + RATE_Y, TEXT);
        small(g, Text.cut(font, words("hint"), RIGHT_W * 2), x + RIGHT, y + HINT_Y, FAINT);

        for (int i = 0; i < icons.length; i++) card(g, i, be.component(line) == TurretComponent.values()[i], i == card(mouseX, mouseY));
        for (int i = 0; i < 36; i++) slot(g, x + ComponentFactoryMenu.INVENTORY_X + i % 9 * 18, y + (i < 27 ? ComponentFactoryMenu.INVENTORY_Y + i / 9 * 18 : ComponentFactoryMenu.HOTBAR_Y));
    }

    private static String grouped(int n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    private Status status(int line) {
        return menu.stopped() ? Status.STOPPED : machine().status(line);
    }

    /** A line's own small light, as the machine shows it. */
    private int lamp(int line) {
        BlockState state = state();
        return switch (state.getValue(line == 0 ? ComponentFactoryBlock.LINE_1 : ComponentFactoryBlock.LINE_2)) {
            case OFF -> UNLIT;
            case WAIT -> AMBER;
            case WORK -> BLUE;
        };
    }

    private BlockState state() {
        var level = Minecraft.getInstance().level;
        BlockState state = level == null ? machine().getBlockState() : level.getBlockState(menu.pos());
        return state.hasProperty(ComponentFactoryBlock.LINE_1) ? state : machine().getBlockState();
    }

    private Component say(int line, Status status) {
        TurretComponent c = machine().component(line);
        Need short_ = status == Status.WAITING ? missing(line) : null;
        return switch (status) {
            case NO_LINE -> words("say.no_line");
            case STOPPED -> words("say.stopped");
            case SIGNAL -> words("say.signal");
            case WORKING -> words("say.working", c == null ? "" : icons[c.ordinal()].getHoverName());
            case NO_COMPONENT -> words("say.no_component");
            case FULL -> words("say.full");
            case WAITING -> short_ == null ? words("say.waiting_any") : words("say.waiting", short_.count(), picture(short_).getHoverName());
            case NO_POWER -> words("say.no_power");
        };
    }

    /** The first thing a line has too little of. */
    @Nullable
    private Need missing(int line) {
        ComponentRecipe recipe = machine().recipe(line);
        if (recipe != null) for (int n = 0; n < recipe.needs().size(); n++) if (!recipe.needs().get(n).satisfiedBy(machine().items().getStackInSlot(line * ComponentRecipe.MOST + n))) return recipe.needs().get(n);
        return null;
    }

    private static ItemStack picture(Need need) {
        ItemStack[] all = need.ingredient().getItems();
        return all.length == 0 ? ItemStack.EMPTY : all[0].copyWithCount(1);
    }

    /** What an empty space is for: its line's ingredient, its line's component or an upgrade. */
    private ItemStack belongs(int slot) {
        if (slot >= ComponentFactoryBlockEntity.SPEED) return new ItemStack(ModItems.SPEED_UPGRADE.get());
        if (slot == ComponentFactoryBlockEntity.SECOND) return new ItemStack(ModItems.SECOND_LINE.get());
        if (slot >= ComponentFactoryBlockEntity.DONE) {
            TurretComponent c = machine().component(slot - ComponentFactoryBlockEntity.DONE);
            return c == null ? ItemStack.EMPTY : icons[c.ordinal()];
        }
        ComponentRecipe recipe = machine().recipe(slot / ComponentRecipe.MOST);
        int n = slot % ComponentRecipe.MOST;
        return recipe == null || n >= recipe.needs().size() ? ItemStack.EMPTY : picture(recipe.needs().get(n));
    }

    private void port(GuiGraphics g, int x, int y, int port, boolean over) {
        int gives = machine().port(port);
        g.fill(x, y, x + RIGHT_W, y + PORT_H, over ? KEY_OVER : KEY);
        bevel(g, x, y, RIGHT_W, PORT_H, KEY_EDGE, DEEP);
        small(g, words("port", port + 1).getString(), x + 4, y + 8, MUTED);
        int at = x + 28;
        for (int i = 0; i < ComponentFactoryBlockEntity.LINES; i++) {
            TurretComponent c = machine().component(i);
            if (c == null || !machine().live(i) || gives != i && gives != ComponentFactoryBlockEntity.BOTH) continue;
            g.renderItem(icons[c.ordinal()], at, y + 1);
            at += 17;
        }
        Component word = words(PORTS[gives]);
        g.drawString(font, word, x + RIGHT_W - 4 - font.width(word), y + 6, gives == ComponentFactoryBlockEntity.SHUT ? FAINT : TEXT, false);
    }

    private void card(GuiGraphics g, int i, boolean chosen, boolean over) {
        int x = leftPos + CARD_X + i % ACROSS * (CARD_W + 1), y = topPos + CARD_Y + i / ACROSS * (CARD_H + 2);
        g.fill(x, y, x + CARD_W, y + CARD_H, chosen ? CHOSEN : over ? KEY_OVER : KEY);
        bevel(g, x, y, CARD_W, CARD_H, chosen ? GOLD : KEY_EDGE, chosen ? GOLD : DEEP);
        g.pose().pushPose();
        g.pose().translate(x + CARD_W / 2f - 13, y + 2, 0);
        g.pose().scale(1.6f, 1.6f, 1);
        g.renderItem(icons[i], 0, 0);
        g.pose().popPose();
        small(g, names[i], x + (CARD_W - font.width(names[i]) / 2) / 2, y + CARD_H - 7, chosen ? TEXT : MUTED);
    }

    /** The machine itself, as it stands in the world with its upgrades and its lights, at work. */
    private void stage(GuiGraphics g, int x, int y, float partial) {
        g.fillGradient(x, y, x + STAGE_W, y + STAGE_H, 0xFF43474A, 0xFF2C2E31);
        bevel(g, x, y, STAGE_W, STAGE_H, DEEP, EDGE);
        PoseStack pose = g.pose();
        g.flush();
        g.enableScissor(x + 1, y + 1, x + STAGE_W - 1, y + STAGE_H - 1);
        pose.pushPose();
        pose.translate(x + STAGE_W / 2f, y + STAGE_H / 2f, 150);
        pose.mulPoseMatrix(new Matrix4f().scaling(1, -1, 1)); // the screen's y runs down, a model's up: as the game does for an item in a slot
        pose.scale(SCALE, SCALE, SCALE);
        pose.mulPose(Axis.XP.rotation(0.17f));
        pose.mulPose(Axis.YP.rotation(-0.2f + turn));
        pose.translate(0, -16, 0);
        Lighting.setupFor3DItems();
        BlockState state = state().setValue(ComponentFactoryBlock.FACING, Direction.SOUTH);
        ComponentFactoryRenderer.moving(machine(), partial, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, false);
        pose.pushPose();
        pose.translate(-16, 0, -8);
        pose.scale(16, 16, 16);
        // its glass is drawn last of all, over what moves behind it
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();
        g.flush();
        pose.popPose();
        g.disableScissor();
        Lighting.setupFor3DItems();
    }

    private boolean over(double mouseX, double mouseY, int x, int y, int w, int h) {
        double mx = mouseX - leftPos, my = mouseY - topPos;
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private int card(double mouseX, double mouseY) {
        for (int i = 0; i < icons.length; i++) if (over(mouseX, mouseY, CARD_X + i % ACROSS * (CARD_W + 1), CARD_Y + i / ACROSS * (CARD_H + 2), CARD_W, CARD_H)) return i;
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = 0; i < ComponentFactoryBlockEntity.LINES; i++) if (machine().live(i) && over(mouseX, mouseY, TAB_X + i * (TAB_W + 1), TAB_Y, TAB_W, TAB_H)) {
                line = i;
                click();
                return true;
            }
            for (int p = 0; p < 2; p++) if (over(mouseX, mouseY, RIGHT, PORT_Y + p * PORT_STEP, RIGHT_W, PORT_H)) return send(ComponentFactoryActionPacket.PORT, p, 0);
            int card = card(mouseX, mouseY);
            if (card >= 0) return send(ComponentFactoryActionPacket.CHOOSE, line(), card);
            if (over(mouseX, mouseY, STAGE_X, STAGE_Y, STAGE_W, STAGE_H)) return dragging = true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean send(int action, int which, int component) {
        click();
        WeaponsNetwork.CHANNEL.sendToServer(new ComponentFactoryActionPacket(menu.pos(), action, which, component));
        return true;
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (!dragging) return super.mouseDragged(mouseX, mouseY, button, dx, dy);
        turn = Mth.wrapDegrees((turn + (float) dx * 0.02f) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int mouseX, int mouseY) {
        super.renderTooltip(g, mouseX, mouseY);
        if (!menu.getCarried().isEmpty() || hoveredSlot != null && hoveredSlot.hasItem()) return;
        int card = card(mouseX, mouseY);
        if (card >= 0) {
            TurretComponent c = TurretComponent.values()[card];
            List<Component> lines = new ArrayList<>(List.of(icons[card].getHoverName()));
            ComponentRecipe recipe = ComponentRecipe.of(Minecraft.getInstance().level, c);
            if (recipe != null) {
                lines.add(words("makes", recipe.result().getCount()).withStyle(net.minecraft.ChatFormatting.GRAY));
                for (Need n : recipe.needs()) lines.add(words("need", n.count(), picture(n).getHoverName()).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        if (hoveredSlot == null || hoveredSlot.index >= ComponentFactoryBlockEntity.SLOTS || !menu.shows(hoveredSlot.index)) return;
        ItemStack belongs = belongs(hoveredSlot.index);
        if (!belongs.isEmpty()) g.renderTooltip(font, belongs.getHoverName(), mouseX, mouseY);
    }

    private static void slot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT);
        bevel(g, x, y, 18, 18, 0xFF060607, EDGE);
    }

    private static void bevel(GuiGraphics g, int x, int y, int w, int h, int light, int dark) {
        g.fill(x, y, x + w, y + 1, light);
        g.fill(x, y, x + 1, y + h, light);
        g.fill(x, y + h - 1, x + w, y + h, dark);
        g.fill(x + w - 1, y, x + w, y + h, dark);
    }

    private void small(GuiGraphics g, String text, int x, int y, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.5f, 0.5f, 1);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // drawn in renderBg
    }
}
