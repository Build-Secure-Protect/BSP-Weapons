package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.network.TurretBaseActionPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity;
import com.mrgregles.bsp_weapons.turret.SiegeTurretMenu;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The Gun Deck (D916): the Siege turret large and as it is at this moment, its parts beside it, its shells or what its beam does under it. */
public class SiegeTurretScreen extends AbstractContainerScreen<SiegeTurretMenu> {
    private static final int VIEW_X = 7, VIEW_Y = 18, VIEW_W = 202, VIEW_H = 96, RIGHT = 216, RIGHT_W = 117, PARTS_Y = 20, ROWS_Y = 27, ROW = 13, HEALTH_Y = 124, GAUGE_Y = 136,
            FEED_Y = 118, POWER_Y = 147, KEYS_X = 180, KEYS_Y = 158, TAKE_W = 90, FOLD_W = 58, SAY_Y = 183, SAY_W = 152, HINT_Y = 214;
    private static final int WHOLE = 0xFF5E8F54, LOADS = 0xFF9A7434, HOT = 0xFFC4622D;
    private static final int TAKE = 0, FOLD = 1;
    private static final float SCALE = 1.75f, DOWN = 0.34f;
    /** Seconds a beam takes through stone at a mining speed of 1. */
    private static final double STONE = 2.25;
    /** How long the last thing the server said stays, in milliseconds. */
    private static final int SAID = 3500;

    @javax.annotation.Nullable
    private static Component said;
    private static long saidAt;

    private float turn = -0.62f;
    private boolean dragging;

    public SiegeTurretScreen(SiegeTurretMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 340;
        imageHeight = 239;
        said = null;
    }

    private static Component words(String tail, Object... args) {
        return Component.translatable("gui." + BspWeapons.MODID + ".siege_turret." + tail, args);
    }

    /** What the server says over the hotbar lies under this screen, so the screen says it itself. */
    static void onSaid(ClientChatReceivedEvent.System event) {
        if (!event.isOverlay() || !(Minecraft.getInstance().screen instanceof SiegeTurretScreen)) return;
        if (!(event.getMessage().getContents() instanceof TranslatableContents t) || !t.getKey().startsWith("message." + BspWeapons.MODID + ".")) return;
        said = event.getMessage();
        saidAt = net.minecraft.Util.getMillis();
    }

    private SiegeTurretBlockEntity siege() {
        return menu.siege();
    }

    private TurretBaseRenderer.Shown shown() {
        return TurretBaseRenderer.Shown.of(siege().turret());
    }

    /** What is fitted beside the chassis, each once: the barrels are one row. */
    private static List<PartSpec> parts(TurretSpec spec) {
        List<PartSpec> all = new ArrayList<>();
        boolean barrel = false;
        for (PartSpec p : spec.parts()) {
            if (p.kind() == PartKind.CHASSIS || p.kind() == PartKind.TURRET_BARREL && barrel) continue;
            barrel |= p.kind() == PartKind.TURRET_BARREL;
            all.add(p);
        }
        return all;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
        TurretSpec spec = shown().spec();
        if (spec == null || !menu.getCarried().isEmpty()) return;
        int i = in(mouseX, mouseY, RIGHT, ROWS_Y, RIGHT_W, 7 * ROW) ? (mouseY - topPos - ROWS_Y) / ROW : -1;
        List<PartSpec> parts = parts(spec);
        if (i >= 0 && i < parts.size()) g.renderTooltip(font, TurretAssemblerRenderer.item(parts.get(i)), mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, right = x + RIGHT;
        TurretBaseRenderer.Shown shown = shown();
        TurretSpec spec = shown.spec();
        TurretSheet s = shown.sheet();
        g.fill(x, y, x + imageWidth, y + imageHeight, TurretBaseScreen.PANEL);
        TurretBaseScreen.bevel(g, x, y, imageWidth, imageHeight, TurretBaseScreen.EDGE, TurretBaseScreen.DEEP);
        boolean lobs = TurretLook.lobs(spec), up = siege().raised() && !siege().folding(), wreck = siege().health().wrecked();
        ItemStack chassis = spec == null ? ItemStack.EMPTY : TurretAssemblerRenderer.item(spec.part(PartKind.CHASSIS));
        g.drawString(font, chassis.isEmpty() ? title : words("name." + spec.part(PartKind.CHASSIS).type().getPath()), x + 7, y + 6, TurretBaseScreen.GOLD, false);
        if (s != null) {
            String weight = words("weight", s.weight(), s.carries()).getString();
            TurretBaseScreen.small(g, weight, right + RIGHT_W - font.width(weight) / 2, y + 8, TurretBaseScreen.MUTED);
        }
        view(g, x + VIEW_X, y + VIEW_Y, partial, shown, wreck);

        TurretBaseScreen.small(g, words("parts").getString(), right, y + PARTS_Y, TurretBaseScreen.MUTED);
        if (spec != null) {
            List<PartSpec> parts = parts(spec);
            for (int i = 0; i < parts.size(); i++) {
                int ry = y + ROWS_Y + i * ROW;
                ItemStack part = TurretAssemblerRenderer.item(parts.get(i));
                g.pose().pushPose();
                g.pose().translate(right, ry, 0);
                g.pose().scale(0.75f, 0.75f, 1);
                g.renderItem(part, 0, 0);
                g.pose().popPose();
                Component name = Component.translatable("item." + parts.get(i).type().getNamespace() + "." + parts.get(i).type().getPath());
                int many = parts.get(i).kind() == PartKind.TURRET_BARREL ? spec.all(PartKind.TURRET_BARREL).size() : 1;
                if (many > 1) name = words("times", name, many);
                float fit = Math.min(1, (RIGHT_W - 16f) / font.width(name));
                g.pose().pushPose();
                g.pose().translate(right + 16, ry + 2, 0);
                g.pose().scale(fit, fit, 1);
                g.drawString(font, name, 0, 0, TurretBaseScreen.TEXT, false);
                g.pose().popPose();
            }
        }

        if (lobs) {
            TurretBaseScreen.small(g, words("shells").getString(), x + VIEW_X, y + FEED_Y, TurretBaseScreen.MUTED);
            String held = TurretBaseScreen.words("of", menu.rounds(), siege().rounds().getSlots() * siege().rounds().getSlotLimit(0)).getString();
            TurretBaseScreen.small(g, held, x + VIEW_X + 151 - font.width(held) / 2, y + FEED_Y, TurretBaseScreen.TEXT);
        } else {
            TurretBaseScreen.small(g, words("power_alone").getString(), x + VIEW_X, y + FEED_Y, TurretBaseScreen.MUTED);
            double speed = s == null || spec == null ? 0 : s.get(Stat.MINING) * (TurretLook.meets(spec) ? s.barrels() : 1);
            if (speed > 0 && menu.rounds() == 0) g.drawString(font, words("mines", String.format(Locale.ROOT, "%.1f", Math.max(0.1, STONE / speed))), x + VIEW_X, y + FEED_Y + 11, TurretBaseScreen.TEXT, false);
        }
        for (int i = 0; i < TurretBaseBlockEntity.RACK; i++)
            if (menu.slots.get(i).isActive()) TurretBaseScreen.slot(g, x + SiegeTurretMenu.SHELLS_X + i * SiegeTurretMenu.RACK_STEP, y + SiegeTurretMenu.SHELLS_Y);

        int charge = menu.energyStored(), most = Math.max(1, menu.energyCapacity());
        TurretBaseScreen.small(g, TurretBaseScreen.words("power").getString(), x + VIEW_X, y + POWER_Y + 2, TurretBaseScreen.MUTED);
        bar(g, x + VIEW_X + 26, y + POWER_Y, 124, (double) charge / most, TurretBaseScreen.CHARGE);
        TurretBaseScreen.small(g, TurretBaseScreen.words("fe", String.format(Locale.ROOT, "%,d", charge)).getString(), x + VIEW_X + 155, y + POWER_Y + 2, TurretBaseScreen.TEXT);
        double left = siege().health().left();
        TurretBaseScreen.small(g, words("health").getString(), right, y + HEALTH_Y + 2, TurretBaseScreen.MUTED);
        bar(g, right + 31, y + HEALTH_Y, RIGHT_W - 31, left, left > 0.3 ? WHOLE : HOT);
        TurretBaseScreen.small(g, words(lobs ? "reload" : "heat").getString(), right, y + GAUGE_Y + 2, TurretBaseScreen.MUTED);
        bar(g, right + 31, y + GAUGE_Y, RIGHT_W - 31, menu.gauge(), lobs ? LOADS : HOT);

        boolean take = takes(), fold = folds();
        key(g, KEYS_X, TAKE_W, words("take"), take, in(mouseX, mouseY, KEYS_X, KEYS_Y, TAKE_W, TurretBaseScreen.KEY_H));
        key(g, KEYS_X + TAKE_W + 4, FOLD_W, words(siege().folding() ? "unfold" : "fold"), fold, in(mouseX, mouseY, KEYS_X + TAKE_W + 4, KEYS_Y, FOLD_W, TurretBaseScreen.KEY_H));
        say(g, x + KEYS_X, y + SAY_Y, s, spec, wreck, up, lobs);
        lines(g, words("hint"), x + KEYS_X, y + HINT_Y, 2, TurretBaseScreen.MUTED);
        for (int i = 0; i < 36; i++) TurretBaseScreen.slot(g, x + SiegeTurretMenu.INVENTORY_X + i % 9 * 18, y + (i < 27 ? SiegeTurretMenu.INVENTORY_Y + i / 9 * 18 : SiegeTurretMenu.HOTBAR_Y));
    }

    /** The turret as it is now: unfolding, turning, kicking back, behind its shield. It stands on the three blocks by three it takes up. */
    private void view(GuiGraphics g, int x, int y, float partial, TurretBaseRenderer.Shown shown, boolean wreck) {
        g.fillGradient(x, y, x + VIEW_W, y + VIEW_H, 0xFF43474A, 0xFF25282A);
        TurretBaseScreen.bevel(g, x - 1, y - 1, VIEW_W + 2, VIEW_H + 2, TurretBaseScreen.DEEP, TurretBaseScreen.EDGE);
        TurretSpec spec = shown.spec();
        if (spec == null || minecraft == null || minecraft.level == null) return;
        float now = (minecraft.level.getGameTime() % 72000 + partial) / 20f;
        boolean live = !wreck && !menu.stopped() && menu.energyStored() > 0;
        TurretAim.Pose at = live ? siege().gun().drawn(now) : siege().gun().shown();
        double up = live ? at.up() : TurretBaseRenderer.DROOP, out = siege().out(partial), kick = TurretLook.lobs(spec) ? TurretBaseRenderer.blow(siege().gun().sinceFired()) : 0;
        PoseStack pose = g.pose();
        g.flush();
        g.enableScissor(x, y, x + VIEW_W, y + VIEW_H);
        pose.pushPose();
        pose.translate(x + VIEW_W / 2f, y + VIEW_H * 0.74f, 150);
        pose.mulPoseMatrix(new Matrix4f().scaling(SCALE, -SCALE, SCALE)); // the screen's y runs down, a model's up
        pose.mulPose(Axis.XP.rotation(DOWN));
        pose.mulPose(Axis.YP.rotation(turn));
        pose.pushPose();
        pose.translate(0, -0.5, 0);
        pose.mulPose(Axis.XP.rotation(Mth.HALF_PI));
        for (int i = -3; i <= 3; i++) for (int k = -3; k <= 3; k++) {
            boolean under = Math.abs(i) <= 1 && Math.abs(k) <= 1;
            g.fill(i * 16 - 8, k * 16 - 8, i * 16 + 8, k * 16 + 8, under ? 0xFF4A4438 : 0xFF2E3133);
            pose.translate(0, 0, -0.3); // above its edge, or the two flicker
            g.fill(i * 16 - 7, k * 16 - 7, i * 16 + 7, k * 16 + 7, 0, under ? 0xFF3A3A38 : 0xFF383C3E);
            pose.translate(0, 0, 0.3);
        }
        pose.popPose();
        g.flush();
        if (wreck) pose.mulPose(Axis.ZP.rotation(0.1f));
        Lighting.setupFor3DItems();
        int cell = live ? TurretAssemblerRenderer.mix(TurretBaseRenderer.DARK, shown.glow(), 0.85f + 0.15f * Math.round(Mth.sin(now * 2.2f) * 4) / 4) : TurretBaseRenderer.DARK;
        TurretMeshes.stood(pose, spec, shown.build(), cell, wreck, at.turn(), up, kick, out);
        if (live && out >= 1 && shown.sheet() != null && spec.part(PartKind.SHIELD) != null) {
            double share = siege().health().shieldShare(shown.sheet());
            if (share > 0) {
                TurretShapes.Brush brush = new TurretShapes.Brush(pose.last(), LightTexture.FULL_BRIGHT, false);
                TurretAssemblerRenderer.shield(brush, g.bufferSource().getBuffer(Sheets.translucentCullBlockSheet()), spec, at.turn(), up, now, new Matrix4f(), 0.45f + 0.55f * (float) share);
                g.flush();
            }
        }
        pose.popPose();
        g.disableScissor();
    }

    private static void bar(GuiGraphics g, int x, int y, int w, double share, int colour) {
        g.fill(x, y, x + w, y + 8, TurretBaseScreen.DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + 7, TurretBaseScreen.DEEP);
        g.fill(x + 1, y + 1, x + 1 + (int) Math.round((w - 2) * Mth.clamp(share, 0, 1)), y + 7, colour);
    }

    private void key(GuiGraphics g, int x, int w, Component label, boolean works, boolean over) {
        TurretBaseScreen.key(g, leftPos + x, topPos + KEYS_Y, w, label.getString(), works && over);
        if (!works) g.fill(leftPos + x + 1, topPos + KEYS_Y + 1, leftPos + x + w - 1, topPos + KEYS_Y + TurretBaseScreen.KEY_H - 1, 0xB01B1C1E);
    }

    /** A text in lines as wide as the column, of which so many are shown. */
    private void lines(GuiGraphics g, Component text, int x, int y, int most, int colour) {
        int n = 0;
        for (FormattedCharSequence line : font.split(text, SAY_W * 2)) {
            if (n++ >= most) return;
            g.pose().pushPose();
            g.pose().translate(x, y + (n - 1) * 6, 0);
            g.pose().scale(0.5f, 0.5f, 1);
            g.drawString(font, line, 0, 0, colour, false);
            g.pose().popPose();
        }
    }

    /** What the server has just refused, else how it stands: what keeps it from working comes first. */
    private void say(GuiGraphics g, int x, int y, @javax.annotation.Nullable TurretSheet s, @javax.annotation.Nullable TurretSpec spec, boolean wreck, boolean up, boolean lobs) {
        Component text;
        int colour;
        if (said != null && net.minecraft.Util.getMillis() - saidAt < SAID) {
            text = said;
            colour = TurretBaseScreen.GOLD;
        } else {
            String key = wreck ? "wrecked" : s == null ? "no_build" : menu.stopped() ? "stopped" : siege().folding() ? "folding" : !up ? "unfolding" : menu.energyStored() <= 0 ? "no_power"
                    : lobs && menu.rounds() < s.rounds() ? "no_shells" : menu.locked() ? "overheated" : menu.manned() ? "manned" : menu.held() ? "held" : !menu.hasAi() ? "no_ai" : menu.hunting() ? "hunting" : "watching";
            text = words("say." + key);
            colour = switch (key) {
                case "watching" -> TurretBaseScreen.GOOD;
                case "folding", "unfolding", "manned", "hunting" -> TurretBaseScreen.GOLD;
                case "no_ai", "held" -> TurretBaseScreen.MUTED;
                default -> TurretBaseScreen.BAD;
            };
        }
        int line = 0;
        for (FormattedCharSequence part : font.split(text, SAY_W)) {
            if (line >= 3) return;
            g.drawString(font, part, x, y + 10 * line++, colour, false);
        }
    }

    // ---- the hand

    private boolean takes() {
        return siege().raised() && !siege().folding() && !siege().health().wrecked() && !menu.stopped() && menu.energyStored() > 0;
    }

    private boolean folds() {
        return siege().folding() || !menu.stopped();
    }

    private boolean in(double mouseX, double mouseY, int x, int y, int w, int h) {
        double mx = mouseX - leftPos, my = mouseY - topPos;
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (menu.getCarried().isEmpty() && in(mouseX, mouseY, VIEW_X, VIEW_Y, VIEW_W, VIEW_H)) return dragging = true;
        int k = in(mouseX, mouseY, KEYS_X, KEYS_Y, TAKE_W, TurretBaseScreen.KEY_H) ? TAKE : in(mouseX, mouseY, KEYS_X + TAKE_W + 4, KEYS_Y, FOLD_W, TurretBaseScreen.KEY_H) ? FOLD : -1;
        if (k < 0) return super.mouseClicked(mouseX, mouseY, button);
        if (k == TAKE ? !takes() : !folds()) return true;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        WeaponsNetwork.CHANNEL.sendToServer(new TurretBaseActionPacket(menu.pos(), k == TAKE ? SiegeTurretBlockEntity.OP_TAKE : siege().folding() ? SiegeTurretBlockEntity.OP_UNFOLD : TurretBaseBlockEntity.OP_LIFT));
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (!dragging) return super.mouseDragged(mouseX, mouseY, button, dx, dy);
        turn = Mth.wrapDegrees((turn + (float) dx * 0.02f) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (!dragging || button != 0) return super.mouseReleased(mouseX, mouseY, button);
        dragging = false;
        return true;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // drawn in renderBg
    }
}
