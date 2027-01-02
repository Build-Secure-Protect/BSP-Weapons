package com.mrgregles.bsp_weapons.client;

import java.util.List;
import java.util.Locale;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.TurretBaseActionPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.turret.Disguised;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.HiddenBaseMenu;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.client.event.ClientChatReceivedEvent;

/** A hidden base's screen, as Cutaway in tools/preview/hidden_base_refined.html (D875): the machine cut open and live, beside what it holds, its upgrades, how far it senses, and what its owner can have it do. */
public class HiddenBaseScreen extends AbstractContainerScreen<HiddenBaseMenu> {
    private static final int VIEW_X = 7, VIEW_Y = 20, VIEW_W = 164, VIEW_H = 134, RIGHT = HiddenBaseMenu.RACK_X, RIGHT_W = 152, POWER_Y = 57, GAUGE_Y = 64, HOLLOWS_Y = 78,
            SENSES_Y = 110, BAR_Y = 118, BAR_H = 9, OPENS_Y = 133, SAY_Y = 143, KEYS_Y = 156, KEYS_STEP = 20, KEY_W = 74, KEY_STEP = 78, HINT_Y = 199, STEEL = 0xFF7C8288, BACK = 0xFF54585B, UNREACHED = 0xFF17181A;
    /** The bar has a notch for each block it can sense with both upgrades. */
    private static final int NOTCHES = HiddenBaseBlockEntity.senses(3, HiddenBaseBlockEntity.MOST_FURTHER);
    private static final int TEST = 0, TURN = 1, BARE = 2, OUT = 3;
    /** How long the last thing the server said stays, in milliseconds. */
    private static final int SAID = 3500;

    @javax.annotation.Nullable
    private static Component said;
    private static long saidAt;

    private final HiddenBaseCutaway view;
    private boolean disguised, dragging;
    /** The range asked for and not answered yet, or 0. */
    private int asked, waits;

    public HiddenBaseScreen(HiddenBaseMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 340;
        imageHeight = 239;
        view = new HiddenBaseCutaway(menu);
        said = null;
    }

    private static Component words(String tail, Object... args) {
        return Component.translatable("gui." + BspWeapons.MODID + ".hidden_base." + tail, args);
    }

    /** What the server says over the hotbar lies under this screen, so the screen says it itself. */
    static void onSaid(ClientChatReceivedEvent.System event) {
        if (!event.isOverlay() || !(Minecraft.getInstance().screen instanceof HiddenBaseScreen)) return;
        if (!(event.getMessage().getContents() instanceof TranslatableContents t) || !t.getKey().startsWith("message." + BspWeapons.MODID + ".")) return; // another mod's word has no place in its line
        said = event.getMessage();
        saidAt = net.minecraft.Util.getMillis();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        view.tick();
        disguised = false;
        var level = Minecraft.getInstance().level;
        if (level != null) for (BlockPos at : menu.base().spaces()) disguised |= level.getBlockEntity(at) instanceof Disguised it && it.disguise().whole() != null;
        if (asked != 0 && (menu.range() == asked || ++waits > 20) && !dragging) asked = 0;
    }

    private int range() {
        return Math.min(asked != 0 ? asked : menu.range(), menu.farthest());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
        if (!menu.getCarried().isEmpty()) return;
        double mx = mouseX - leftPos, my = mouseY - topPos;
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.y == HiddenBaseMenu.HOLLOW_Y + 1 && hoveredSlot.x > RIGHT) {
            int i = (hoveredSlot.x - 1 - HiddenBaseMenu.HOLLOW_X) / HiddenBaseMenu.HOLLOW_STEP;
            g.renderTooltip(font, words(menu.hollows() == 4 ? "takes_either" : i < 4 ? "takes_deployment" : "takes_detection"), mouseX, mouseY);
        } else if (in(mx, my, RIGHT, SENSES_Y - 3, RIGHT_W, BAR_Y + BAR_H - SENSES_Y + 3)) {
            g.renderComponentTooltip(font, menu.farthest() < NOTCHES ? List.of(words("range"), words("further").copy().withStyle(ChatFormatting.GRAY)) : List.of(words("range")), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, right = x + RIGHT;
        g.fill(x, y, x + imageWidth, y + imageHeight, TurretBaseScreen.PANEL);
        TurretBaseScreen.bevel(g, x, y, imageWidth, imageHeight, TurretBaseScreen.EDGE, TurretBaseScreen.DEEP);
        g.drawString(font, title, x + 6, y + 6, TurretBaseScreen.GOLD, false);
        g.fill(x + VIEW_X, y + VIEW_Y, x + VIEW_X + VIEW_W, y + VIEW_Y + VIEW_H, BACK);
        TurretBaseScreen.bevel(g, x + VIEW_X - 1, y + VIEW_Y - 1, VIEW_W + 2, VIEW_H + 2, TurretBaseScreen.DEEP, TurretBaseScreen.EDGE);
        view.draw(g, x + VIEW_X, y + VIEW_Y, VIEW_W, VIEW_H, partial);

        int rounds = menu.rounds(), charge = menu.energyStored(), most = Math.max(1, menu.energyCapacity());
        TurretBaseScreen.small(g, TurretBaseScreen.words("rounds").getString(), right, y + 25, TurretBaseScreen.MUTED);
        ending(g, TurretBaseScreen.words("of", rounds, TurretBaseBlockEntity.RACK * 64).getString(), y + 25);
        for (int i = 0; i < TurretBaseBlockEntity.RACK; i++) TurretBaseScreen.slot(g, right + i * HiddenBaseMenu.RACK_STEP, y + HiddenBaseMenu.RACK_Y);
        TurretBaseScreen.small(g, TurretBaseScreen.words("power").getString(), right, y + POWER_Y, TurretBaseScreen.MUTED);
        ending(g, TurretBaseScreen.words("fe", String.format(Locale.ROOT, "%,d", charge)).getString(), y + POWER_Y);
        g.fill(right, y + GAUGE_Y, right + RIGHT_W, y + GAUGE_Y + 9, TurretBaseScreen.DIM);
        g.fill(right + 1, y + GAUGE_Y + 1, right + RIGHT_W - 1, y + GAUGE_Y + 8, TurretBaseScreen.DEEP);
        g.fill(right + 1, y + GAUGE_Y + 1, right + 1 + (int) ((long) (RIGHT_W - 2) * Math.min(charge, most) / most), y + GAUGE_Y + 8, TurretBaseScreen.CHARGE);

        TurretBaseScreen.small(g, words("upgrades").getString(), right, y + HOLLOWS_Y, TurretBaseScreen.MUTED);
        for (int i = 0; i < menu.hollows(); i++) {
            int hx = right + i * HiddenBaseMenu.HOLLOW_STEP, hy = y + HiddenBaseMenu.HOLLOW_Y, edge = i < 4 ? TurretBaseScreen.GOLD : STEEL;
            g.fill(hx, hy, hx + 18, hy + 18, edge);
            g.fill(hx + 1, hy + 1, hx + 17, hy + 17, TurretBaseScreen.SLOT);
        }

        int range = range(), far = menu.farthest(), opens = menu.opensIn() / 20;
        TurretBaseScreen.small(g, words("senses").getString(), right, y + SENSES_Y, TurretBaseScreen.MUTED);
        value(g, words(range == 1 ? "block" : "blocks", range), y + SENSES_Y - 3);
        for (int i = 1; i <= NOTCHES; i++) {
            int from = right + notch(i - 1), to = right + notch(i) - 1;
            g.fill(from, y + BAR_Y, to, y + BAR_Y + BAR_H, i > far ? UNREACHED : TurretBaseScreen.EDGE);
            if (i <= far) g.fill(from + 1, y + BAR_Y + 1, to - 1, y + BAR_Y + BAR_H - 1, i <= range ? TurretBaseScreen.GOLD : TurretBaseScreen.DEEP);
        }
        TurretBaseScreen.small(g, words("opens").getString(), right, y + OPENS_Y, TurretBaseScreen.MUTED);
        value(g, words(opens == 1 ? "second" : "seconds", opens), y + OPENS_Y - 3);
        say(g, right, y + SAY_Y);

        String[] names = {"test", "", "bare", "out"};
        for (int k = 0; k < 4; k++) {
            int kx = right + k % 2 * KEY_STEP, ky = y + KEYS_Y + k / 2 * KEYS_STEP;
            String label = k == TURN ? TurretBaseScreen.words("turn").getString() : words(names[k]).getString();
            TurretBaseScreen.key(g, kx, ky, KEY_W, label, works(k) && key(mouseX, mouseY) == k);
            if (!works(k)) g.fill(kx + 1, ky + 1, kx + KEY_W - 1, ky + TurretBaseScreen.KEY_H - 1, 0xB01B1C1E);
        }
        int hint = lines(g, words("disguise"), right, y + HINT_Y, TurretBaseScreen.MUTED);
        if (menu.turret().isEmpty()) lines(g, words("put"), right, hint + 3, TurretBaseScreen.TEXT);
        for (int i = 0; i < 36; i++) TurretBaseScreen.slot(g, x + HiddenBaseMenu.INVENTORY_X + i % 9 * 18, y + (i < 27 ? HiddenBaseMenu.INVENTORY_Y + i / 9 * 18 : HiddenBaseMenu.HOTBAR_Y));
    }

    private static int notch(int i) {
        return i * (RIGHT_W + 1) / NOTCHES;
    }

    /** A small text that ends at the right edge. */
    private void ending(GuiGraphics g, String text, int y) {
        TurretBaseScreen.small(g, text, leftPos + RIGHT + RIGHT_W - (font.width(text) + 1) / 2, y, TurretBaseScreen.TEXT);
    }

    private void value(GuiGraphics g, Component text, int y) {
        g.drawString(font, text, leftPos + RIGHT + RIGHT_W - font.width(text), y, TurretBaseScreen.GOLD, false);
    }

    /** A text in small lines as wide as the column; how far down it came. */
    private int lines(GuiGraphics g, Component text, int x, int y, int colour) {
        for (FormattedCharSequence line : font.split(text, RIGHT_W * 2)) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.5f, 0.5f, 1);
            g.drawString(font, line, 0, 0, colour, false);
            g.pose().popPose();
            y += 6;
        }
        return y;
    }

    /** What the server has just refused, else how the base stands: what keeps it from working comes first. */
    private void say(GuiGraphics g, int x, int y) {
        if (said != null && net.minecraft.Util.getMillis() - saidAt < SAID) {
            if (font.width(said) <= RIGHT_W) g.drawString(font, said, x, y, TurretBaseScreen.BAD, false);
            else lines(g, said, x, y - 1, TurretBaseScreen.BAD);
            return;
        }
        HiddenBaseBlockEntity be = menu.base();
        double before = be.open(0), open = be.open(1);
        boolean empty = menu.turret().isEmpty();
        TurretSheet s = empty ? null : TurretBaseRenderer.Shown.of(menu.turret()).sheet();
        String key = menu.wrecked() ? "wrecked" : menu.stopped() ? "stopped" : menu.energyStored() <= 0 ? "no_power" : menu.blocked() ? "blocked" : open > before ? "opening" : open < before ? "shutting"
                : empty ? "no_turret" : s != null && s.rounds() > menu.rounds() ? "no_rounds" : open >= 1 ? "up" : menu.held() ? "held" : menu.noAi() ? "no_ai" : "watching";
        int colour = switch (key) {
            case "watching" -> TurretBaseScreen.GOOD;
            case "opening", "shutting", "up" -> TurretBaseScreen.GOLD;
            case "no_turret", "held", "no_ai" -> TurretBaseScreen.MUTED;
            default -> TurretBaseScreen.BAD;
        };
        g.drawString(font, words("say." + key), x, y, colour, false);
    }

    // ---- the hand

    private boolean works(int key) {
        return switch (key) {
            case TEST -> menu.base().open(1) <= 0 && !menu.wrecked() && !menu.stopped() && menu.energyStored() > 0 && !menu.blocked();
            case BARE -> disguised;
            case OUT -> !menu.turret().isEmpty();
            default -> true;
        };
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private int key(double mouseX, double mouseY) {
        for (int k = 0; k < 4; k++) if (in(mouseX - leftPos, mouseY - topPos, RIGHT + k % 2 * KEY_STEP, KEYS_Y + k / 2 * KEYS_STEP, KEY_W, TurretBaseScreen.KEY_H)) return k;
        return -1;
    }

    private void send(int op) {
        WeaponsNetwork.CHANNEL.sendToServer(new TurretBaseActionPacket(menu.pos(), op));
    }

    /** The notch under the mouse, as far as its upgrades let it. */
    private void range(double mouseX) {
        int to = Mth.clamp((int) ((mouseX - leftPos - RIGHT) * NOTCHES / (RIGHT_W + 1)) + 1, 1, menu.farthest());
        if (to == range()) return;
        asked = to;
        waits = 0;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double mx = mouseX - leftPos, my = mouseY - topPos;
        if (button == 0 && menu.getCarried().getItem() instanceof TurretItem && in(mx, my, VIEW_X, VIEW_Y, VIEW_W, VIEW_H)) {
            send(HiddenBaseBlockEntity.OP_PUT);
            return true;
        }
        if (button == 0 && in(mx, my, RIGHT, BAR_Y - 1, RIGHT_W, BAR_H + 2)) {
            dragging = true;
            range(mouseX);
            return true;
        }
        int k = button == 0 ? key(mouseX, mouseY) : -1;
        if (k < 0) return super.mouseClicked(mouseX, mouseY, button);
        if (!works(k)) return true;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        send(k == TEST ? HiddenBaseBlockEntity.OP_TRY : k == TURN ? TurretBaseBlockEntity.OP_TURN : k == BARE ? HiddenBaseBlockEntity.OP_BARE : TurretBaseBlockEntity.OP_LIFT);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (!dragging) return super.mouseDragged(mouseX, mouseY, button, dx, dy);
        range(mouseX);
        return true;
    }

    /** The server is told once, where the mouse lets go. */
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (!dragging || button != 0) return super.mouseReleased(mouseX, mouseY, button);
        dragging = false;
        if (asked == 0) return true;
        waits = 0;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
        send(HiddenBaseBlockEntity.OP_RANGE + asked);
        return true;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // drawn in renderBg
    }
}
