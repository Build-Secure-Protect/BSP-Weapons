package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsClientConfig;
import com.mrgregles.bsp_weapons.alarm.AlarmBlock;
import com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity;
import com.mrgregles.bsp_weapons.alarm.AlarmMenu;
import com.mrgregles.bsp_weapons.alarm.AlarmView;
import com.mrgregles.bsp_weapons.alarm.FoldOutAlarmBlock;
import com.mrgregles.bsp_weapons.alarm.Siren;
import com.mrgregles.bsp_weapons.network.AlarmActionPacket;
import com.mrgregles.bsp_weapons.network.AlarmViewPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.registry.ModItems;
import java.util.Locale;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.client.event.ClientChatReceivedEvent;

/** The screen of both alarms, as in tools/preview/alarm_block_refined.html (D892): what sets it off on the left, wired to the alarm itself, live and where it stands; the signal it gives below; its sirens on the right, and how loud this player hears any. */
public class AlarmScreen extends AbstractContainerScreen<AlarmMenu> {
    private static final int ROW_X = 6, ROW_Y = 18, ROW_W = 82, ROW_H = 13, ROW_STEP = 14, REDSTONE = AlarmView.ROWS, WIRE_X = 95, VIEW_X = 103, VIEW_Y = 18, VIEW_W = 107, VIEW_H = 105, VIEW_MID = VIEW_X + VIEW_W / 2,
            OUT_X = 118, OUT_Y = 138, OUT_W = 77, OUT_H = 20, BARE_Y = 165, FRONT_Y = 187, RIGHT = 222, RIGHT_W = 110, CARD_Y = 18, CARD_H = 25, CARD_STEP = 27, HUSH_Y = 129, TEST_Y = 149, LOUD_Y = 173, TICKS_Y = 181, TICKS_H = 14, TICK_STEP = 10,
            POWER_Y = 150, GAUGE_Y = 157, HOLE_Y = 177;
    private static final int HOT = 0xFFFF9A4A, HOT_FILL = 0xFF3A2016, HOT_EDGE = 0xFFC9662F, HOT_WIRE = 0xFFB4552A, HOT_DOT = 0xFFFFB067, COOL_WIRE = 0xFF3E6E80, COOL_DOT = 0xFF6FD0F2, DEAD_WIRE = 0xFF33373A, FAINT = 0xFF6A6E72, OFF = 0xB01B1C1E,
            HIGH = 0xFF3B4045, LOW = 0xFF1F2225;
    private static final int HUSH = 0, TEST = 1, BARE = 2;
    /** How long the last thing the server said stays, and a siren is played to the one who picks it, in milliseconds and ticks. */
    private static final int SAID = 3500, SAMPLE = 64, BLIP = 24;
    private static final String[] SIRENS = {"wail", "klaxon", "two_tone", "bell"};

    @Nullable
    private static Component said;
    private static long saidAt;

    private final AlarmPicture picture;

    public AlarmScreen(AlarmMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 338;
        imageHeight = 204;
        picture = new AlarmPicture(menu.pos());
        said = null;
        AlarmViewPacket.SHOWN = p -> {
            if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.containerMenu instanceof AlarmMenu m && m.containerId == p.window()) m.shown(p.view());
        };
    }

    private static Component words(String tail, Object... args) {
        return Component.translatable("gui." + BspWeapons.MODID + ".alarm." + tail, args);
    }

    /** What the server says over the hotbar lies under this screen, so the screen says it itself. */
    static void onSaid(ClientChatReceivedEvent.System event) {
        if (!event.isOverlay() || !(Minecraft.getInstance().screen instanceof AlarmScreen)) return;
        if (!(event.getMessage().getContents() instanceof TranslatableContents t) || !t.getKey().startsWith("message." + BspWeapons.MODID + ".alarm.")) return; // another's, which it has no room for
        said = event.getMessage();
        saidAt = Util.getMillis();
    }

    @Nullable
    private AlarmBlockEntity alarm() {
        return Minecraft.getInstance().level != null && Minecraft.getInstance().level.getBlockEntity(menu.pos()) instanceof AlarmBlockEntity be ? be : null;
    }

    private AlarmBlock.Light light() {
        AlarmBlockEntity be = alarm();
        return be != null && be.getBlockState().hasProperty(AlarmBlock.LIGHT) ? be.getBlockState().getValue(AlarmBlock.LIGHT) : AlarmBlock.Light.OFF;
    }

    private boolean folds() {
        AlarmBlockEntity be = alarm();
        return be != null && be.getBlockState().getBlock() instanceof FoldOutAlarmBlock;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        picture.tick();
        if (light() == AlarmBlock.Light.SOUND) AlarmSirens.sample(null, 0); // it is heard itself
    }

    @Override
    public void removed() {
        super.removed();
        AlarmSirens.sample(null, 0);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        double mx = mouseX - leftPos, my = mouseY - topPos;
        int row = row(mx, my);
        if (in(mx, my, ROW_X, HOLE_Y, 18, 18)) g.renderTooltip(font, TurretHubScreen.told(ModItems.WIRELESS_UPGRADE.get(), menu.view().wireless()), Optional.empty(), mouseX, mouseY);
        else if (in(mx, my, RIGHT, LOUD_Y, RIGHT_W, TICKS_Y + TICKS_H - LOUD_Y)) g.renderTooltip(font, words("only_you"), mouseX, mouseY);
        else if (in(mx, my, OUT_X, OUT_Y, OUT_W, OUT_H)) g.renderTooltip(font, words("signal_out"), mouseX, mouseY);
        else if (row == REDSTONE) g.renderTooltip(font, words("signal_in"), mouseX, mouseY);
        else if (row >= menu.view().rows().size()) g.renderTooltip(font, words("join"), mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        AlarmView v = menu.view();
        AlarmBlock.Light light = light();
        boolean off = light.tripped(), loud = light == AlarmBlock.Light.SOUND;
        g.fill(x, y, x + imageWidth, y + imageHeight, TurretBaseScreen.PANEL);
        TurretBaseScreen.bevel(g, x, y, imageWidth, imageHeight, TurretBaseScreen.EDGE, TurretBaseScreen.DEEP);
        g.drawString(font, title, x + ROW_X, y + 6, TurretBaseScreen.GOLD, false);
        say(g, v, off);

        for (int pass = 0; pass < 2; pass++) for (int i = 0; i <= REDSTONE; i++) {
            boolean hot = off && hot(v, i);
            if (i < REDSTONE && i >= v.rows().size() || hot != (pass == 1)) continue;
            int ry = ROW_Y + i * ROW_STEP + ROW_H / 2;
            wire(g, v.works(), hot, ROW_X + ROW_W, ry, WIRE_X, ry, WIRE_X, VIEW_Y + VIEW_H / 2, VIEW_X, VIEW_Y + VIEW_H / 2);
        }
        wire(g, v.works(), loud, VIEW_MID, VIEW_Y + VIEW_H, VIEW_MID, OUT_Y);
        for (int i = 0; i <= REDSTONE; i++) node(g, v, i, off && hot(v, i));

        g.fillGradient(x + VIEW_X, y + VIEW_Y, x + VIEW_X + VIEW_W, y + VIEW_Y + VIEW_H, HIGH, LOW);
        TurretBaseScreen.bevel(g, x + VIEW_X - 1, y + VIEW_Y - 1, VIEW_W + 2, VIEW_H + 2, TurretBaseScreen.DEEP, TurretBaseScreen.EDGE);
        picture.draw(g, x + VIEW_X, y + VIEW_Y, VIEW_W, VIEW_H, partial);

        box(g, OUT_X, OUT_Y, OUT_W, OUT_H, loud);
        icon(g, new ItemStack(Items.REDSTONE_TORCH), x + OUT_X + 3, y + OUT_Y + 2, 1);
        g.drawString(font, words(loud ? "signal_on" : "signal_off"), x + OUT_X + 19, y + OUT_Y + 6, loud ? HOT : TurretBaseScreen.MUTED, false);
        if (folds()) {
            key(g, VIEW_X, BARE_Y, VIEW_W, words("bare").getString(), works(BARE), key(mouseX, mouseY) == BARE);
            if (v.covered()) TurretBaseScreen.small(g, words("covered").getString(), x + VIEW_X, y + FRONT_Y, TurretBaseScreen.BAD);
        }

        if (v.more() > 0) ending(g, words("more", v.more()).getString(), ROW_X + ROW_W, POWER_Y, TurretBaseScreen.MUTED);
        TurretBaseScreen.small(g, TurretBaseScreen.words("power").getString(), x + ROW_X, y + POWER_Y, TurretBaseScreen.MUTED);
        g.fill(x + ROW_X, y + GAUGE_Y, x + ROW_X + ROW_W, y + GAUGE_Y + 9, TurretBaseScreen.DIM);
        g.fill(x + ROW_X + 1, y + GAUGE_Y + 1, x + ROW_X + ROW_W - 1, y + GAUGE_Y + 8, TurretBaseScreen.DEEP);
        g.fill(x + ROW_X + 1, y + GAUGE_Y + 1, x + ROW_X + 1 + (int) ((long) (ROW_W - 2) * Math.min(v.charge(), v.capacity()) / Math.max(1, v.capacity())), y + GAUGE_Y + 8, TurretBaseScreen.CHARGE);
        TurretBaseScreen.small(g, TurretBaseScreen.words("fe", String.format(Locale.ROOT, "%,d", v.charge())).getString(), x + ROW_X, y + GAUGE_Y + 11, TurretBaseScreen.TEXT);
        g.fill(x + ROW_X, y + HOLE_Y, x + ROW_X + 18, y + HOLE_Y + 18, TurretBaseScreen.GOLD);
        g.fill(x + ROW_X + 1, y + HOLE_Y + 1, x + ROW_X + 17, y + HOLE_Y + 17, TurretBaseScreen.SLOT);
        TurretHubScreen.upgrade(g, new ItemStack(ModItems.WIRELESS_UPGRADE.get()), x + ROW_X + 1, y + HOLE_Y + 1, v.wireless());
        TurretBaseScreen.small(g, words("wireless").getString(), x + ROW_X + 22, y + HOLE_Y + 7, TurretBaseScreen.MUTED);

        AlarmBlockEntity be = alarm();
        for (int i = 0; i < SIRENS.length; i++) card(g, Siren.of(i), be != null && be.siren().ordinal() == i, loud, partial);
        key(g, RIGHT, HUSH_Y, RIGHT_W, words(v.silenced() > 0 ? "sound_again" : "silence").getString(), works(HUSH), key(mouseX, mouseY) == HUSH);
        key(g, RIGHT, TEST_Y, RIGHT_W, words("test").getString(), works(TEST), key(mouseX, mouseY) == TEST);
        TurretBaseScreen.small(g, words("how_loud").getString(), x + RIGHT, y + LOUD_Y, TurretBaseScreen.MUTED);
        int volume = WeaponsClientConfig.ALARM_VOLUME.get();
        for (int i = 0; i <= 10; i++) {
            int tx = x + RIGHT + i * TICK_STEP;
            g.fill(tx, y + TICKS_Y, tx + TICK_STEP - 1, y + TICKS_Y + TICKS_H, TurretBaseScreen.DIM);
            g.fill(tx + 1, y + TICKS_Y + 1, tx + TICK_STEP - 2, y + TICKS_Y + TICKS_H - 1, i > 0 && i <= volume ? TurretBaseScreen.CHARGE : TurretBaseScreen.DEEP);
        }
        g.drawString(font, "x", x + RIGHT + 2, y + TICKS_Y + 3, volume == 0 ? HOT : TurretBaseScreen.MUTED, false);
    }

    private static boolean hot(AlarmView v, int row) {
        return row == REDSTONE ? v.redstone() : row < v.rows().size() && v.rows().get(row).hot();
    }

    private void box(GuiGraphics g, int x, int y, int w, int h, boolean hot) {
        x += leftPos;
        y += topPos;
        g.fill(x, y, x + w, y + h, hot ? HOT_FILL : TurretBaseScreen.KEY);
        if (hot) g.renderOutline(x, y, w, h, HOT_EDGE);
        else TurretBaseScreen.bevel(g, x, y, w, h, TurretBaseScreen.EDGE, TurretBaseScreen.DEEP);
    }

    private static void icon(GuiGraphics g, ItemStack stack, int x, int y, float size) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size, size, size);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    /** What may set it off: a turret as it was built, redstone at its back, or a place for one more turret. */
    private void node(GuiGraphics g, AlarmView v, int i, boolean hot) {
        int x = leftPos + ROW_X, y = topPos + ROW_Y + i * ROW_STEP;
        if (i < REDSTONE && i >= v.rows().size()) {
            g.fill(x, y, x + ROW_W, y + ROW_H, 0xFF161719);
            g.renderOutline(x, y, ROW_W, ROW_H, 0xFF26282B);
            g.drawString(font, words("free"), x + 16, y + 3, 0xFF55595D, false);
            return;
        }
        box(g, ROW_X, ROW_Y + i * ROW_STEP, ROW_W, ROW_H, hot);
        icon(g, i == REDSTONE ? new ItemStack(Items.REDSTONE_TORCH) : v.rows().get(i).turret(), x + 1, y, 0.8f);
        String name = i == REDSTONE ? words("redstone").getString() : name(v, i);
        int colour = hot ? HOT : TurretBaseScreen.TEXT;
        if (font.width(name) <= ROW_W - 19) g.drawString(font, name, x + 16, y + 3, colour, false);
        else TurretBaseScreen.small(g, name, x + 16, y + 5, colour);
    }

    private static String name(AlarmView v, int row) {
        String name = v.rows().get(row).name();
        return name.isEmpty() ? words("turret", row + 1).getString() : name;
    }

    /** A wire through these points, which run level or upright, with sparks that run along it: orange and fast from what set it off. */
    private void wire(GuiGraphics g, boolean live, boolean hot, int... at) {
        int colour = !live ? DEAD_WIRE : hot ? HOT_WIRE : COOL_WIRE, all = 0;
        for (int k = 0; k + 3 < at.length; k += 2) {
            int x0 = leftPos + Math.min(at[k], at[k + 2]), y0 = topPos + Math.min(at[k + 1], at[k + 3]), x1 = leftPos + Math.max(at[k], at[k + 2]), y1 = topPos + Math.max(at[k + 1], at[k + 3]);
            g.fill(x0, y0, x1 + 1, y1 + 1, colour);
            all += x1 - x0 + y1 - y0;
        }
        if (!live) return;
        for (double d = Util.getMillis() / 1000.0 * (hot ? 45 : 11) % 13; d < all; d += 13) {
            double left = d;
            for (int k = 0; k + 3 < at.length; k += 2) {
                int dx = at[k + 2] - at[k], dy = at[k + 3] - at[k + 1], far = Math.abs(dx) + Math.abs(dy);
                if (left > far) {
                    left -= far;
                    continue;
                }
                int px = leftPos + at[k] + (int) (Integer.signum(dx) * left), py = topPos + at[k + 1] + (int) (Integer.signum(dy) * left);
                g.fill(px - 1, py - 1, px + 2, py + 2, hot ? HOT_DOT : COOL_DOT);
                break;
            }
        }
    }

    /** A siren: its name, what it is like, and how its tone runs, which moves while it sounds. */
    private void card(GuiGraphics g, Siren siren, boolean on, boolean loud, float partial) {
        int i = siren.ordinal(), x = leftPos + RIGHT, y = topPos + CARD_Y + i * CARD_STEP;
        g.fill(x, y, x + RIGHT_W, y + CARD_H, TurretBaseScreen.KEY);
        if (on) g.renderOutline(x, y, RIGHT_W, CARD_H, TurretBaseScreen.GOLD);
        else TurretBaseScreen.bevel(g, x, y, RIGHT_W, CARD_H, TurretBaseScreen.EDGE, TurretBaseScreen.DEEP);
        g.drawString(font, words(SIRENS[i]), x + 6, y + 5, on ? TurretBaseScreen.GOLD : TurretBaseScreen.TEXT, false);
        TurretBaseScreen.small(g, words(SIRENS[i] + ".like").getString(), x + 6, y + 16, TurretBaseScreen.MUTED);
        boolean runs = on && loud || AlarmSirens.sampled() == siren;
        long from = runs && Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0;
        for (int k = 0; k < 39; k += 2) {
            long time = from + k * 64 / 39;
            float high = siren.held() || siren == Siren.TWO_TONE ? Mth.clamp((siren.pitch(time) - 0.65f) / 0.7f, 0, 1) : 0.3f;
            int tall = siren.held() || siren == Siren.TWO_TONE ? 2 : siren == Siren.KLAXON ? Math.floorMod(time, 22) < 12 ? 6 : 1 : 7 - (int) Math.floorMod(time, 6);
            int py = y + 18 - Math.round(high * 11);
            g.fill(x + 66 + k, py - tall / 2, x + 67 + k, py - tall / 2 + tall, runs ? HOT : on ? TurretBaseScreen.GOLD : 0xFF5C6165);
        }
    }

    private void key(GuiGraphics g, int x, int y, int w, String label, boolean works, boolean hover) {
        x += leftPos;
        y += topPos;
        TurretBaseScreen.key(g, x, y, w, label, works && hover);
        if (!works) g.fill(x + 1, y + 1, x + w - 1, y + TurretBaseScreen.KEY_H - 1, OFF);
    }

    private void ending(GuiGraphics g, String text, int right, int y, int colour) {
        TurretBaseScreen.small(g, text, leftPos + right - (font.width(text) + 1) / 2, topPos + y, colour);
    }

    /** At the top right: what the server has just said, else how the alarm stands. */
    private void say(GuiGraphics g, AlarmView v, boolean off) {
        Component text;
        int colour = TurretBaseScreen.MUTED;
        if (said != null && Util.getMillis() - saidAt < SAID) {
            text = said;
            colour = TurretBaseScreen.GOLD;
        } else if (!v.works()) {
            text = words(v.stopped() ? "say.stopped" : "say.no_power");
            colour = TurretBaseScreen.BAD;
        } else if (v.silenced() > 0) text = words("say.silenced", v.silenced() / 60 + ":" + String.format(Locale.ROOT, "%02d", v.silenced() % 60));
        else if (off && v.cause() != AlarmView.Cause.NONE) {
            String who = v.by().isEmpty() ? words("say.a_turret").getString() : v.by();
            text = switch (v.cause()) {
                case SEES -> words("say.sees", who);
                case HIT -> words("say.hit", who);
                case OPENS -> words("say.opens", who);
                case REDSTONE -> words("say.redstone");
                default -> words("say.test");
            };
            colour = HOT;
        } else {
            text = words(v.rows().isEmpty() ? "say.alone" : "say.quiet");
            if (!v.rows().isEmpty()) colour = TurretBaseScreen.GOOD;
        }
        g.drawString(font, text, leftPos + RIGHT + RIGHT_W - font.width(text), topPos + 6, colour, false);
    }

    // ---- the hand

    private boolean works(int key) {
        AlarmView v = menu.view();
        boolean off = light().tripped();
        return switch (key) {
            case HUSH -> v.silenced() > 0 || v.works() && off;
            case TEST -> v.works() && !off && v.silenced() == 0;
            default -> {
                AlarmBlockEntity be = alarm();
                yield be != null && be.disguise().face(be.getBlockState().getValue(AlarmBlock.FACING)) != null;
            }
        };
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int row(double mx, double my) {
        for (int i = 0; i <= REDSTONE; i++) if (in(mx, my, ROW_X, ROW_Y + i * ROW_STEP, ROW_W, ROW_H)) return i;
        return -1;
    }

    private int key(double mouseX, double mouseY) {
        double mx = mouseX - leftPos, my = mouseY - topPos;
        return in(mx, my, RIGHT, HUSH_Y, RIGHT_W, TurretBaseScreen.KEY_H) ? HUSH : in(mx, my, RIGHT, TEST_Y, RIGHT_W, TurretBaseScreen.KEY_H) ? TEST
                : folds() && in(mx, my, VIEW_X, BARE_Y, VIEW_W, TurretBaseScreen.KEY_H) ? BARE : -1;
    }

    private void send(int order) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        WeaponsNetwork.CHANNEL.sendToServer(new AlarmActionPacket(menu.containerId, order));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        double mx = mouseX - leftPos, my = mouseY - topPos;
        int key = key(mouseX, mouseY);
        if (key >= 0) {
            if (works(key)) send(key == HUSH ? menu.view().silenced() > 0 ? AlarmBlockEntity.HEAR : AlarmBlockEntity.SILENCE : key == TEST ? AlarmBlockEntity.TEST : AlarmBlockEntity.BARE);
            return true;
        }
        if (in(mx, my, ROW_X, HOLE_Y, 18, 18)) {
            send(AlarmBlockEntity.UPGRADE);
            return true;
        }
        boolean loud = light() == AlarmBlock.Light.SOUND;
        for (int i = 0; i < SIRENS.length; i++) if (in(mx, my, RIGHT, CARD_Y + i * CARD_STEP, RIGHT_W, CARD_H)) {
            send(AlarmBlockEntity.SIREN + i);
            if (!loud) AlarmSirens.sample(Siren.of(i), SAMPLE);
            return true;
        }
        if (in(mx, my, RIGHT, TICKS_Y, RIGHT_W, TICKS_H)) {
            WeaponsClientConfig.ALARM_VOLUME.set(Mth.clamp((int) (mx - RIGHT) / TICK_STEP, 0, 10));
            WeaponsClientConfig.ALARM_VOLUME.save();
            AlarmBlockEntity be = alarm();
            if (!loud && be != null) AlarmSirens.sample(be.siren(), BLIP);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // drawn in renderBg
    }
}
