package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.network.TurretHubActionPacket;
import com.mrgregles.bsp_weapons.network.TurretHubViewPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubMenu;
import com.mrgregles.bsp_weapons.turret.TurretHubReach.Way;
import com.mrgregles.bsp_weapons.turret.TurretHubView;
import com.mrgregles.bsp_weapons.turret.TurretHubView.Row;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * The Hub's screen, the Turret Line (D808): its turrets in a row, each as it was built and pointing where it points, with its health
 * and what it fires under it; below, the one chosen and what may be done with it, the Hub's four hollows and its charge.
 */
public class TurretHubScreen extends AbstractContainerScreen<TurretHubMenu> {
    private static final int PANEL = 0xFF1B1C1E, EDGE = 0xFF4A4D51, DEEP = 0xFF0C0D0E, SLOT = 0xFF101112, DIM = 0xFF3A3D41, MUTED = 0xFFB0B2B4, TEXT = 0xFFF0EEE9, GOLD = 0xFFD0A652, LIT = 0xFFE3B04E,
            GOOD = 0xFF8CCB7E, BAD = 0xFFFF8A6E, KEY = 0xFF2A2C2F, KEY_EDGE = 0xFF6E7377, BLUE = 0xFF9FD8EC, ORANGE = 0xFFFF9A56, GREY = 0xFF7D8185, WHOLE = 0xFFD8D8D8;
    private static final int PLACES = 8, LINE_X = 6, LINE_Y = 21, STEP = 41, CELL_W = 40, CELL_H = 108, STAGE_H = 88, INFO_X = 7, INFO_Y = 135, INFO_W = 155, ACTS_X = 172, ACTS_Y = 135, ACTS_W = 162, KEY_H = 17,
            HUB_Y = 200, HUM_Y = 198, FOOT_Y = 217, DARK_H = 175;
    /** GUI pixels to a sixteenth of a block, how far the row is looked down upon, and how far each turret is turned to show its side. */
    private static final float SCALE = 1.16f, SIEGE_SCALE = 0.62f, DOWN = 0.19f, ASIDE = 0.5f;
    private static final int TAKE = 0, HOLD = 1, TRAYS = 2, COPY = 3, MARK = 4;
    /** Under this share of its health, and of its rounds or charge, a bar goes red. */
    private static final float HURT = 0.7f, SHORT = 0.2f;

    private int place;
    /** The turret chosen, by its base: the list may change under the player. */
    @Nullable
    private BlockPos chosen;
    /** The turret whose settings are being copied, and those to take them over. */
    @Nullable
    private BlockPos from;
    private final Set<BlockPos> to = new HashSet<>();
    private EditBox name;
    @Nullable
    private Component note;
    private float now;

    public TurretHubScreen(TurretHubMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 340;
        imageHeight = 240;
        TurretHubViewPacket.SHOWN = p -> {
            if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.containerMenu instanceof TurretHubMenu m && m.containerId == p.window()) m.shown(p.view());
        };
    }

    private static Component words(String tail, Object... args) {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_hub." + tail, args);
    }

    @Override
    protected void init() {
        super.init();
        name = new EditBox(font, leftPos + INFO_X + 3, topPos + INFO_Y + 2, 84, 10, words("rename"));
        name.setBordered(false);
        name.setMaxLength(TurretBaseBlockEntity.LONGEST_NAME);
        name.setVisible(false);
        addWidget(name);
    }

    // ---- what is chosen

    private TurretHubView view() {
        return menu.view();
    }

    @Nullable
    private Row row(int i) {
        return i < view().rows().size() ? view().rows().get(i) : null;
    }

    /** The place chosen follows its turret when the list changes; a turret that has left it leaves the place. */
    private void follow() {
        if (chosen != null) for (int i = 0; i < PLACES; i++) if (row(i) != null && row(i).base().equals(chosen)) {
            place = i;
            return;
        }
        if (name.isVisible()) name.setVisible(false);
        chosen = row(place) == null ? null : row(place).base();
    }

    private String called(int i) {
        Row r = row(i);
        return r == null ? words("empty").getString() : r.name().isEmpty() ? words("unnamed", i + 1).getString() : r.name();
    }

    /** Whether nobody can do anything with a turret now but give it a name: out of reach, or a wreck. */
    private static boolean off(@Nullable Row r) {
        return r == null || r.out() || r.wreck();
    }

    private static Component doing(Row r) {
        return switch (r.doing()) {
            case TurretHubView.OUT -> words("state.out");
            case TurretAiBlockEntity.WRECKED -> words("state.wrecked");
            case TurretAiBlockEntity.STOPPED -> words("state.stopped");
            case TurretAiBlockEntity.NO_POWER -> words("state.no_power");
            case TurretAiBlockEntity.NO_ROUNDS -> words("state.no_rounds");
            case TurretAiBlockEntity.MANNED -> words("state.manned");
            case TurretAiBlockEntity.HELD -> words("state.held");
            case TurretAiBlockEntity.SHOOTING -> words("state.shooting");
            case TurretAiBlockEntity.WATCHING -> words("state.watching");
            default -> words("state.by_hand");
        };
    }

    private static int colour(@Nullable Row r) {
        return r == null ? GREY : switch (r.doing()) {
            case TurretHubView.OUT, TurretAiBlockEntity.HELD -> GREY;
            case TurretAiBlockEntity.WRECKED, TurretAiBlockEntity.STOPPED, TurretAiBlockEntity.NO_POWER, TurretAiBlockEntity.NO_ROUNDS -> BAD;
            case TurretAiBlockEntity.SHOOTING -> ORANGE;
            case TurretAiBlockEntity.WATCHING, TurretAiBlockEntity.MANNED -> BLUE;
            default -> TEXT;
        };
    }

    private boolean anyToHold() {
        for (Row r : view().rows()) if (r.ai() && !off(r) && !r.held()) return true;
        return false;
    }

    // ---- drawing

    @Override
    protected void containerTick() {
        super.containerTick();
        name.tick();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        now = minecraft == null || minecraft.level == null ? 0 : (minecraft.level.getGameTime() % 72000 + partial) / 20f;
        follow();
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        for (int i = 0; i < TurretHubBlockEntity.SLOTS; i++) if (in(mouseX, mouseY, hollowX(i), FOOT_Y, 18, 18)) g.renderTooltip(font, told(kind(i), view().has(i)), Optional.empty(), mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        boolean blink = (int) (now * 2) % 2 == 0;
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        bevel(g, x, y, imageWidth, imageHeight, EDGE, DEEP);
        g.drawString(font, title, x + 6, y + 7, GOLD, false);
        if (view().fights()) {
            String alarm = words("attack").getString();
            g.drawString(font, alarm, x + imageWidth - 7 - font.width(alarm), y + 7, blink ? ORANGE : 0xFF8A5530, false);
        }
        boolean works = view().works();
        for (int i = 0; i < PLACES; i++) cell(g, i, works && over(mouseX, mouseY) == i, blink);
        if (works) {
            info(g, x + INFO_X, y + INFO_Y, mouseX, mouseY, partial);
            for (int k = TAKE; k <= MARK; k++) act(g, k, mouseX, mouseY);
        } else dark(g, x, y);
        foot(g, x, y, mouseX, mouseY);
    }

    /** One place of the row: its turret on a plate, its light, its name and two bars. */
    private void cell(GuiGraphics g, int i, boolean hover, boolean blink) {
        int x = leftPos + LINE_X + i * STEP, y = topPos + LINE_Y;
        Row r = row(i);
        g.fillGradient(x, y, x + CELL_W, y + STAGE_H, 0xFF3B3E42, 0xFF1C1D1F);
        g.fill(x, y + STAGE_H, x + CELL_W, y + CELL_H, 0xFF17181A);
        boolean on = i == place;
        // the plate it stands on, looked down upon as the turret is
        int cx = x + CELL_W / 2, py = y + 73, edge = on ? LIT : EDGE;
        g.fill(cx - 17, py - 4, cx + 17, py + 3, edge);
        g.fill(cx - 16, py - 3, cx + 16, py + 2, 0xFF222427);
        g.fill(cx - 17, py + 3, cx + 17, py + 6, 0xFF0F1011);
        if (r != null) turret(g, r, cx, py);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0, 0, 300);
        int c = on ? GOLD : hover ? MUTED : DIM;
        bevel(g, x, y, CELL_W, CELL_H, c, c);
        if (r == null || !r.hit() || blink) g.fill(x + 3, y + 3, x + 8, y + 8, r != null && r.hit() ? ORANGE : colour(r));
        if (r != null && to.contains(r.base())) g.drawString(font, "\u2714", x + CELL_W - 10, y + 3, GOOD, false);
        if (r != null && r.marked() && view().has(TurretHubBlockEntity.VOLLEY)) small(g, words("volley_mark").getString(), x + 3, y + STAGE_H - 7, GOLD);
        String called = Text.cut(font, called(i), (CELL_W - 4) * 2);
        small(g, called, x + (CELL_W - font.width(called) / 2) / 2, y + STAGE_H + 4, r == null ? GREY : TEXT);
        if (r != null) {
            strip(g, x + 4, y + STAGE_H + 11, CELL_W - 8, left(r), left(r) < HURT ? BAD : WHOLE);
            strip(g, x + 4, y + STAGE_H + 15, CELL_W - 8, supply(r), supply(r) < SHORT ? BAD : fires(r) ? GOLD : BLUE);
        }
        pose.popPose();
    }

    private static boolean fires(Row r) {
        TurretBaseRenderer.Shown s = TurretBaseRenderer.Shown.of(r.turret());
        return s.spec() != null && (TurretLook.firesRounds(s.spec()) || TurretLook.lobs(s.spec()));
    }

    private static float left(Row r) {
        return r.whole() == 0 ? 0 : Math.min(1, (float) r.health() / r.whole());
    }

    /** What it fires: rounds, or charge for lasers. */
    private static float supply(Row r) {
        var spec = TurretBaseRenderer.Shown.of(r.turret()).spec();
        return spec == null ? 0 : Math.min(1, fires(r) ? (float) r.rounds() / TurretLook.racks(spec) : r.charge() * 1000f / TurretLook.store(spec));
    }

    private void turret(GuiGraphics g, Row r, int x, int y) {
        TurretBaseRenderer.Shown shown = TurretBaseRenderer.Shown.of(r.turret());
        if (shown.spec() == null) return;
        boolean live = !off(r) && r.doing() != TurretAiBlockEntity.STOPPED && r.doing() != TurretAiBlockEntity.NO_POWER, wreck = r.wreck();
        double turn = 0, up = live ? 0 : -0.35, kick = 0, out = 1;
        boolean siege = TurretLook.siege(shown.spec());
        if (minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(r.base()) instanceof TurretBaseBlockEntity base) { // one far off may not be known here: it then looks ahead
            var pointing = live ? base.gun().drawn(now) : base.gun().shown();
            turn = pointing.turn();
            if (live) up = pointing.up();
            kick = !siege ? TurretBaseRenderer.kick(base.gun().sinceFired()) : TurretLook.lobs(shown.spec()) ? TurretBaseRenderer.blow(base.gun().sinceFired()) : 0;
            if (base instanceof com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity it) out = it.out(1);
        }
        float scale = siege ? SIEGE_SCALE : SCALE;
        PoseStack pose = g.pose();
        g.flush();
        g.enableScissor(x - CELL_W / 2 + 1, topPos + LINE_Y + 1, x + CELL_W / 2 - 1, topPos + LINE_Y + STAGE_H);
        pose.pushPose();
        pose.translate(x, y, 150);
        pose.mulPoseMatrix(new Matrix4f().scaling(scale, -scale, scale)); // the screen's y runs down, a model's up
        pose.mulPose(Axis.XP.rotation(DOWN));
        pose.mulPose(Axis.YP.rotation(-ASIDE));
        if (wreck) pose.mulPose(Axis.ZP.rotation(0.1f));
        int glow = !live ? TurretBaseRenderer.DARK : r.held() ? TurretAssemblerRenderer.mix(TurretBaseRenderer.DARK, shown.glow(), 0.35f) : shown.glow();
        TurretMeshes.stood(pose, shown.spec(), shown.build(), glow, wreck, turn, up, kick, out);
        pose.popPose();
        g.disableScissor();
    }

    /** The turret chosen: its name, what it does, its health and what it fires, and how the Hub has it. */
    private void info(GuiGraphics g, int x, int y, int mouseX, int mouseY, float partial) {
        Row r = row(place);
        if (r == null) {
            g.drawString(font, words("empty_slot"), x, y + 2, GREY, false);
            int line = 0;
            for (var part : font.split(words("join"), INFO_W * 2)) {
                g.pose().pushPose();
                g.pose().translate(x, y + 16 + 7 * line++, 0);
                g.pose().scale(0.5f, 0.5f, 1);
                g.drawString(font, part, 0, 0, MUTED, false);
                g.pose().popPose();
            }
            return;
        }
        if (name.isVisible()) {
            g.fill(x - 1, y - 1, x + 88, y + 13, SLOT);
            bevel(g, x - 1, y - 1, 89, 14, GOLD, GOLD);
            name.render(g, mouseX, mouseY, partial);
        } else g.drawString(font, called(place), x, y + 2, TEXT, false);
        if (!r.out()) small(g, words("rename").getString(), leftPos + renameX(), y + 4, in(mouseX, mouseY, renameX() - 3, INFO_Y, renameW() + 6, 12) ? GOLD : MUTED);
        g.drawString(font, doing(r), x, y + 14, colour(r), false);
        bar(g, x, y + 27, "health", left(r), left(r) < HURT ? BAD : WHOLE, String.valueOf(r.health()));
        boolean fires = fires(r);
        bar(g, x, y + 37, fires ? TurretLook.lobs(TurretBaseRenderer.Shown.of(r.turret()).spec()) ? "shells" : "rounds" : "power", supply(r), supply(r) < SHORT ? BAD : fires ? GOLD : BLUE, fires ? String.valueOf(r.rounds()) : words("thousands", r.charge()).getString());
        String how = r.way() == Way.CABLE ? words("cable").getString() : r.way() == Way.WIRELESS ? words("wireless", r.away()).getString() : words("away", r.away()).getString();
        small(g, r.ai() || r.out() ? how : how + words("no_ai").getString(), x, y + 48, MUTED);
    }

    private int renameW() {
        return font.width(words("rename")) / 2;
    }

    private int renameX() {
        return INFO_X + INFO_W - renameW();
    }

    /** x, y and width of a key, from the panel's corner. */
    private static int[] at(int key) {
        int half = ACTS_W / 2 - 1;
        return key == TAKE ? new int[]{ACTS_X, ACTS_Y, ACTS_W} : new int[]{ACTS_X + (key % 2 == 0 ? half + 2 : 0), ACTS_Y + (key + 1) / 2 * (KEY_H + 2), half};
    }

    private boolean may(int key) {
        Row r = row(place);
        return r != null && switch (key) {
            case HOLD -> r.ai() && !off(r);
            case TRAYS, COPY -> r.ai() && !r.out();
            case MARK -> !off(r) && view().has(TurretHubBlockEntity.VOLLEY);
            default -> !off(r);
        };
    }

    private void act(GuiGraphics g, int key, int mouseX, int mouseY) {
        Row r = row(place);
        if (r == null) return;
        int[] k = at(key);
        boolean volley = view().has(TurretHubBlockEntity.VOLLEY);
        Component label = switch (key) {
            case HOLD -> words(r.held() ? "free" : "hold");
            case TRAYS -> words("trays");
            case COPY -> from != null ? words("copy_to", to.size()) : words("copy");
            case MARK -> words(!volley ? "no_volley" : r.marked() ? "in_volley" : "add_volley");
            default -> words("take");
        };
        key(g, leftPos + k[0], topPos + k[1], k[2], label, may(key), in(mouseX, mouseY, k[0], k[1], k[2], KEY_H), key == COPY && from != null || key == MARK && volley && r.marked());
    }

    /** Without charge, or under an EMP, the Hub shows its turrets no more. */
    private void dark(GuiGraphics g, int x, int y) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0, 0, 310);
        g.fill(x + 3, y + LINE_Y - 1, x + imageWidth - 3, y + LINE_Y + DARK_H, 0xF20C0D0E);
        Component why = words(view().stopped() ? "stopped" : "no_power"), on = words("carry_on");
        g.drawString(font, why, x + (imageWidth - font.width(why)) / 2, y + LINE_Y + 22, BAD, false);
        small(g, on.getString(), x + (imageWidth - font.width(on) / 2) / 2, y + LINE_Y + 36, MUTED);
        pose.popPose();
    }

    private void foot(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        int charge = menu.energyStored(), most = Math.max(1, menu.energyCapacity());
        bar(g, x + INFO_X, y + HUB_Y, "hub", (float) charge / most, charge < most * SHORT ? BAD : BLUE, String.format(Locale.ROOT, "%,d", charge));
        small(g, words("uses", view().draw()).getString(), x + ACTS_X, y + HUB_Y + 1, MUTED);
        key(g, x + humX(), y + HUM_Y, humW(), hum(), true, in(mouseX, mouseY, humX(), HUM_Y, humW(), KEY_H), false);
        for (int i = 0; i < TurretHubBlockEntity.SLOTS; i++) {
            int sx = x + hollowX(i), sy = y + FOOT_Y;
            boolean hover = in(mouseX, mouseY, hollowX(i), FOOT_Y, 18, 18);
            g.fill(sx, sy, sx + 18, sy + 18, SLOT);
            bevel(g, sx, sy, 18, 18, hover ? GOLD : 0xFF060607, hover ? GOLD : EDGE);
            upgrade(g, new ItemStack(kind(i)), sx + 1, sy + 1, view().has(i));
        }
        Component say = note != null ? note : from != null ? words("pick") : view().reach() > 0 ? words("reach", view().reach()) : words("cable_only");
        small(g, say.getString(), x + hollowX(TurretHubBlockEntity.SLOTS) + 3, y + FOOT_Y + 7, from != null || note != null ? GOLD : MUTED);
        Component all = all();
        key(g, x + allX(), y + FOOT_Y, allW(), all, mayAll(), in(mouseX, mouseY, allX(), FOOT_Y, allW(), KEY_H), false);
    }

    /** What its hum is, which a click turns the other way. */
    private Component hum() {
        return words(view().quiet() ? "hum_off" : "hum_on");
    }

    private int humW() {
        return Math.max(font.width(words("hum_on")), font.width(words("hum_off"))) + 12;
    }

    private int humX() {
        return imageWidth - 6 - humW();
    }

    private Component all() {
        return words(anyToHold() || !mayAll() ? "all_hold" : "all_free");
    }

    private boolean mayAll() {
        if (view().works()) for (Row r : view().rows()) if (r.ai() && !off(r)) return true;
        return false;
    }

    private int allW() {
        return Math.max(font.width(words("all_hold")), font.width(words("all_free"))) + 12;
    }

    private int allX() {
        return imageWidth - 6 - allW();
    }

    private static int hollowX(int i) {
        return LINE_X + i * 20;
    }

    private static Item kind(int slot) {
        return slot == TurretHubBlockEntity.WIRELESS ? ModItems.WIRELESS_UPGRADE.get() : slot == TurretHubBlockEntity.VOLLEY ? ModItems.VOLLEY_UPGRADE.get() : ModItems.RADIUS_UPGRADE.get();
    }

    /** An upgrade in its hollow, or the shade of the one that fits there. */
    static void upgrade(GuiGraphics g, ItemStack stack, int x, int y, boolean in) {
        g.renderItem(stack, x, y);
        if (in) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(x, y, x + 16, y + 16, 0xD0101112);
        g.pose().popPose();
    }

    /** What a hollow says: its upgrade, and what a click does. */
    static List<Component> told(Item kind, boolean in) {
        return List.of(kind.getDescription(), words(in ? "take_out" : "put_in").copy().withStyle(ChatFormatting.GRAY));
    }

    // ---- the player's hand

    /** The place of the row under the mouse, or -1. */
    private int over(double mouseX, double mouseY) {
        for (int i = 0; i < PLACES; i++) if (in(mouseX, mouseY, LINE_X + i * STEP, LINE_Y, CELL_W, CELL_H)) return i;
        return -1;
    }

    private void send(TurretHubActionPacket packet) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        WeaponsNetwork.CHANNEL.sendToServer(packet);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (name.isVisible()) {
            if (name.mouseClicked(mouseX, mouseY, button)) return true;
            enter(); // a click elsewhere keeps what was typed
        }
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        BlockPos hub = menu.pos();
        for (int i = 0; i < TurretHubBlockEntity.SLOTS; i++) if (in(mouseX, mouseY, hollowX(i), FOOT_Y, 18, 18)) {
            boolean in = !view().has(i);
            note = in && minecraft != null && minecraft.player != null && !minecraft.player.getInventory().contains(new ItemStack(kind(i))) ? words("none_carried", kind(i).getDescription().getString().toUpperCase(Locale.ROOT)) : null;
            if (note == null) send(TurretHubActionPacket.upgrade(hub, i, in));
            return true;
        }
        if (in(mouseX, mouseY, humX(), HUM_Y, humW(), KEY_H)) {
            send(TurretHubActionPacket.hum(hub, view().quiet()));
            return true;
        }
        if (!view().works()) return super.mouseClicked(mouseX, mouseY, button);
        if (mayAll() && in(mouseX, mouseY, allX(), FOOT_Y, allW(), KEY_H)) {
            send(TurretHubActionPacket.all(hub, anyToHold()));
            return true;
        }
        int i = over(mouseX, mouseY);
        if (i >= 0) {
            choose(i);
            return true;
        }
        Row r = row(place);
        if (r == null) return super.mouseClicked(mouseX, mouseY, button);
        if (!r.out() && in(mouseX, mouseY, renameX() - 3, INFO_Y, renameW() + 6, 12)) {
            name.setValue(r.name());
            name.setVisible(true);
            name.setHighlightPos(0);
            setFocused(name);
            name.setFocused(true);
            return true;
        }
        for (int k = TAKE; k <= MARK; k++) {
            int[] at = at(k);
            if (!may(k) || !in(mouseX, mouseY, at[0], at[1], at[2], KEY_H)) continue;
            note = null;
            switch (k) {
                case TAKE -> send(TurretHubActionPacket.of(hub, TurretHubActionPacket.TAKE, r.base(), true));
                case HOLD -> send(TurretHubActionPacket.of(hub, TurretHubActionPacket.HOLD, r.base(), !r.held()));
                case TRAYS -> send(TurretHubActionPacket.of(hub, TurretHubActionPacket.TRAYS, r.base(), true));
                case MARK -> send(TurretHubActionPacket.of(hub, TurretHubActionPacket.MARK, r.base(), !r.marked()));
                default -> copy(r);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** A click on a place chooses it; while settings are copied, it ticks a turret to take them over, or unticks it. */
    private void choose(int i) {
        note = null;
        Row r = row(i);
        if (from == null) {
            place = i;
            chosen = r == null ? null : r.base();
        } else if (r != null && r.ai() && !r.out() && !r.base().equals(from) && !to.remove(r.base())) to.add(r.base());
    }

    private void copy(Row r) {
        if (from == null) {
            from = r.base();
            return;
        }
        if (!to.isEmpty()) {
            send(TurretHubActionPacket.copy(menu.pos(), from, new ArrayList<>(to)));
            note = words("copied", to.size());
        }
        from = null;
        to.clear();
    }

    private void enter() {
        if (chosen != null) send(TurretHubActionPacket.name(menu.pos(), chosen, name.getValue()));
        name.setVisible(false);
        name.setFocused(false);
        setFocused(null);
    }

    /** While a name is typed, no key does anything else: the inventory key is a letter too. */
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!name.isVisible()) return super.keyPressed(key, scan, mods);
        if (key == InputConstants.KEY_ESCAPE) {
            name.setVisible(false);
            name.setFocused(false);
            setFocused(null);
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) enter();
        else name.keyPressed(key, scan, mods);
        return true;
    }

    /** Names stand in capitals, as the server keeps them. */
    @Override
    public boolean charTyped(char typed, int mods) {
        return super.charTyped(name.isVisible() ? Character.toUpperCase(typed) : typed, mods);
    }

    private boolean in(double mouseX, double mouseY, int x, int y, int w, int h) {
        double mx = mouseX - leftPos, my = mouseY - topPos;
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---- strokes

    private void bar(GuiGraphics g, int x, int y, String label, float share, int colour, String says) {
        small(g, words(label).getString(), x, y + 1, MUTED);
        g.fill(x + 32, y, x + 122, y + 6, DIM);
        strip(g, x + 33, y + 1, 88, share, colour);
        small(g, says, x + INFO_W - font.width(says) / 2, y + 1, TEXT);
    }

    private static void strip(GuiGraphics g, int x, int y, int w, float share, int colour) {
        int h = w == 88 ? 4 : 3;
        g.fill(x, y, x + w, y + h, SLOT);
        g.fill(x, y, x + Math.round(w * Math.max(0, Math.min(1, share))), y + h, colour);
    }

    private static void bevel(GuiGraphics g, int x, int y, int w, int h, int light, int dark) {
        g.fill(x, y, x + w, y + 1, light);
        g.fill(x, y, x + 1, y + h, light);
        g.fill(x, y + h - 1, x + w, y + h, dark);
        g.fill(x + w - 1, y, x + w, y + h, dark);
    }

    private void key(GuiGraphics g, int x, int y, int w, Component label, boolean may, boolean hover, boolean on) {
        g.fill(x, y, x + w, y + KEY_H, !may ? 0xFF1D1F21 : on ? 0xFF17181A : hover ? 0xFF383B3F : KEY);
        bevel(g, x, y, w, KEY_H, !may ? DIM : on ? DEEP : KEY_EDGE, !may ? DEEP : on ? KEY_EDGE : DEEP);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 5, !may ? GREY : on ? GOLD : TEXT, false);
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
