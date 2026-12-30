package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.TurretBaseActionPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.turret.FieldOfFire;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlock;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseMenu;
import com.mrgregles.bsp_weapons.turret.TurretMount;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;

import java.util.Locale;

/**
 * The base's screen, the Field of Fire (D750): the ground round the turret from above, gold where it can hit a player and dark
 * where a wall or its blind side is, with TURN to swing its front a quarter round; beside it the rack of rounds, the charge and
 * how long both keep the turret firing. The map is worked out on this client from the blocks it already has, a few rows a frame.
 */
public class TurretBaseScreen extends AbstractContainerScreen<TurretBaseMenu> {
    static final int PANEL = 0xFF1B1C1E, EDGE = 0xFF4A4D51, DEEP = 0xFF0C0D0E, SLOT = 0xFF101112, DIM = 0xFF3A3D41, MUTED = 0xFFB0B2B4, TEXT = 0xFFF0EEE9, GOLD = 0xFFD0A652,
            GOOD = 0xFF8CCB7E, BAD = 0xFFFF8A6E, KEY = 0xFF2A2C2F, KEY_EDGE = 0xFF6E7377, CHARGE = 0xFF4F7E94;
    private static final int MAP_X = 7, MAP_Y = 20, MAP_W = 164, MAP_H = 134, RIGHT = TurretBaseMenu.RACK_X, RIGHT_W = 152, POWER_Y = 60, GAUGE_Y = 71, LASTS_Y = 91, SAY_Y = 125,
            TURN_Y = 137, TURN_W = 38, LIFT_Y = 215, LIFT_W = 92;
    static final int KEY_H = 17;
    /** The map: this many squares to each side of the base, two pixels a square, a few rows of it looked at each frame, and all of it anew every so many ticks. */
    private static final int REACH = 32, ACROSS = REACH * 2 + 1, ROWS = 6, ANEW = 40;
    /** Under this many seconds of fire the base says what runs short. */
    private static final int SHORT = 30;

    private final byte[] map = new byte[ACROSS * ACROSS];
    private int row, step = 1, wait;
    private FieldOfFire field;

    public TurretBaseScreen(TurretBaseMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 340;
        imageHeight = 239;
    }

    static Component words(String tail, Object... args) {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_base." + tail, args);
    }

    private TurretBaseBlockEntity base() {
        return menu.blockEntity();
    }

    private TurretMount mount() {
        Level level = Minecraft.getInstance().level;
        var state = level == null ? base().getBlockState() : level.getBlockState(menu.pos());
        return TurretBaseBlock.mount(state.hasProperty(TurretBaseBlock.TURN) ? state : base().getBlockState());
    }

    /** Looks at the next rows of the map; a turn of the base or another turret on it starts it over at once. */
    private void look() {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        FieldOfFire now = FieldOfFire.of(menu.pos(), mount(), TurretItem.specOf(base().turret()), base().sheet());
        if (!now.equals(field)) {
            field = now;
            step = Math.max(1, (int) Math.ceil(now.range() / REACH));
            row = 0;
        }
        BlockPos at = menu.pos();
        for (int n = 0; n < ROWS && row < ACROSS; n++, row++)
            for (int i = 0; i < ACROSS; i++) map[row * ACROSS + i] = field.look(level, at.getX() + (i - REACH) * step, at.getZ() + (row - REACH) * step);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (++wait >= ANEW) {
            wait = 0;
            if (row >= ACROSS) row = 0;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        look();
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, right = x + RIGHT;
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        bevel(g, x, y, imageWidth, imageHeight, EDGE, DEEP);
        g.drawString(font, title, x + 6, y + 6, GOLD, false);
        map(g, x + MAP_X, y + MAP_Y);

        TurretSheet s = base().sheet();
        int rounds = menu.rounds(), charge = menu.energyStored(), most = Math.max(1, menu.energyCapacity());
        boolean fed = s == null || s.rounds() > 0;
        small(g, words("rounds").getString(), right, y + 25, MUTED);
        String held = words("of", rounds, TurretBaseBlockEntity.RACK * 64).getString();
        small(g, held, right + RIGHT_W - font.width(held) / 2, y + 25, fed ? TEXT : MUTED);
        for (int i = 0; i < TurretBaseBlockEntity.RACK; i++) slot(g, right + i * TurretBaseMenu.RACK_STEP, y + TurretBaseMenu.RACK_Y);
        small(g, words("power").getString(), right, y + POWER_Y + 3, MUTED);
        String fe = words("fe", String.format(Locale.ROOT, "%,d", charge)).getString();
        small(g, fe, right + RIGHT_W - font.width(fe) / 2, y + POWER_Y + 3, TEXT);
        g.fill(right, y + GAUGE_Y, right + RIGHT_W, y + GAUGE_Y + 11, DIM);
        g.fill(right + 1, y + GAUGE_Y + 1, right + RIGHT_W - 1, y + GAUGE_Y + 10, DEEP);
        g.fill(right + 1, y + GAUGE_Y + 1, right + 1 + (int) ((long) (RIGHT_W - 2) * Math.min(charge, most) / most), y + GAUGE_Y + 10, CHARGE);

        int lasts = s == null ? 0 : TurretBaseBlockEntity.lasts(s, charge, rounds);
        small(g, words("lasts").getString(), right, y + LASTS_Y, MUTED);
        g.pose().pushPose();
        g.pose().translate(right, y + LASTS_Y + 9, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, lasts / 60 + ":" + String.format(Locale.ROOT, "%02d", lasts % 60), 0, 0, TEXT, false);
        g.pose().popPose();
        boolean bare = base().turret().isEmpty();
        String say = bare ? "no_turret" : s == null || menu.blockEntity().health().wrecked() ? "wrecked" : menu.stopped() ? "stopped" : charge < Math.max(1, s.energy()) ? "no_power" : s.rounds() > rounds ? "no_rounds"
                : lasts >= SHORT ? "ready" : TurretBaseBlockEntity.lasts(s, charge, Integer.MAX_VALUE) <= lasts ? "low_power" : "low_rounds";
        g.drawString(font, words(say), right, y + SAY_Y, bare ? MUTED : say.equals("ready") ? GOOD : BAD, false);

        key(g, right, y + TURN_Y, TURN_W, words("turn").getString(), over(mouseX, mouseY, RIGHT, TURN_Y, TURN_W));
        small(g, words("faces." + mount().front().getName()).getString(), right + TURN_W + 7, y + TURN_Y + 7, MUTED);
        if (!bare) {
            g.renderItem(base().turret(), right + LIFT_W + 6, y + LIFT_Y);
            key(g, right, y + LIFT_Y, LIFT_W, words("lift").getString(), over(mouseX, mouseY, RIGHT, LIFT_Y, LIFT_W));
        }
        for (int i = 0; i < 36; i++) slot(g, x + TurretBaseMenu.INVENTORY_X + i % 9 * 18, y + (i < 27 ? TurretBaseMenu.INVENTORY_Y + i / 9 * 18 : TurretBaseMenu.HOTBAR_Y));
    }

    /** North is up, as on a map. */
    private void map(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + MAP_W, y + MAP_H, DEEP);
        int ox = x + (MAP_W - ACROSS * 2) / 2, oy = y + (MAP_H - ACROSS * 2) / 2;
        g.drawManaged(() -> { // its squares go in one draw, not in thousands
            for (int r = 0; r < ACROSS; r++) for (int from = 0; from < ACROSS; ) {
                int colour = square(from, r), to = from + 1;
                while (to < ACROSS && square(to, r) == colour) to++;
                if (colour != 0) g.fill(ox + from * 2, oy + r * 2, ox + to * 2, oy + r * 2 + 2, colour);
                from = to;
            }
        });
        bevel(g, x, y, MAP_W, MAP_H, DEEP, EDGE);
        int cx = ox + REACH * 2 + 1, cy = oy + REACH * 2 + 1;
        g.fill(cx - 4, cy - 4, cx + 4, cy + 4, GOLD);
        g.fill(cx - 3, cy - 3, cx + 3, cy + 3, SLOT);
        Direction front = mount().front();
        if (front.getAxis().isHorizontal()) {
            int bx = cx + front.getStepX() * 6, by = cy + front.getStepZ() * 6, w = front.getStepX() != 0 ? 2 : 1, h = front.getStepZ() != 0 ? 2 : 1;
            g.fill(bx - w, by - h, bx + w, by + h, GOLD);
        }
    }

    private int square(int i, int r) {
        boolean odd = (i + r & 1) == 0;
        return switch (map[r * ACROSS + i]) {
            case FieldOfFire.WALL -> 0xFF777B7F;
            case FieldOfFire.SAFE -> odd ? 0xFF2A2C2F : 0xFF2D2F32;
            case FieldOfFire.HIT -> odd ? 0xFF7A6536 : 0xFF806A39;
            default -> 0;
        };
    }

    private boolean over(double mouseX, double mouseY, int x, int y, int w) {
        double mx = mouseX - leftPos, my = mouseY - topPos;
        return mx >= x && mx < x + w && my >= y && my < y + KEY_H;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int op = button != 0 ? -1 : over(mouseX, mouseY, RIGHT, TURN_Y, TURN_W) ? TurretBaseBlockEntity.OP_TURN
                : !base().turret().isEmpty() && over(mouseX, mouseY, RIGHT, LIFT_Y, LIFT_W) ? TurretBaseBlockEntity.OP_LIFT : -1;
        if (op < 0) return super.mouseClicked(mouseX, mouseY, button);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        WeaponsNetwork.CHANNEL.sendToServer(new TurretBaseActionPacket(menu.pos(), op));
        return true;
    }

    static void slot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT);
        bevel(g, x, y, 18, 18, 0xFF060607, EDGE);
    }

    static void bevel(GuiGraphics g, int x, int y, int w, int h, int light, int dark) {
        g.fill(x, y, x + w, y + 1, light);
        g.fill(x, y, x + 1, y + h, light);
        g.fill(x, y + h - 1, x + w, y + h, dark);
        g.fill(x + w - 1, y, x + w, y + h, dark);
    }

    static void key(GuiGraphics g, int x, int y, int w, String label, boolean hover) {
        var font = Minecraft.getInstance().font;
        g.fill(x, y, x + w, y + KEY_H, hover ? 0xFF383B3F : KEY);
        bevel(g, x, y, w, KEY_H, KEY_EDGE, DEEP);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 5, TEXT, false);
    }

    static void small(GuiGraphics g, String text, int x, int y, int colour) {
        var font = Minecraft.getInstance().font;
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
