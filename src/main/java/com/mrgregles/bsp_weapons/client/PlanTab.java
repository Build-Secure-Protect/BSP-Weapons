package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.assembler.Plan;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The assembler's PLAN tab, Sheet first (D19, D174): the loadout as rows on the left (pattern, Core, the pattern's slots,
 * the roll), the chosen row's choices as a list in the middle, the sheet as ten bars on the right with a mark for the value
 * before the last change and the difference, and what the Weapon Fabricator needs for the parts. The plan lives on this
 * client (D177) and nothing here reaches the server. Every string is worked out when the plan changes, not every frame.
 */
final class PlanTab {
    private static final int SLOT = 0xFF0C0E12, DIM = 0xFF2A2F3A, MUTED = 0xFF9AA3B5, TEXT = 0xFFE6EBF2, TEAL = 0xFF19D3B0, VIOLET = 0xFFB58CFF, RED = 0xFFFF6B5C, FAINT = 0xFF3A4150, LINE = 0xFF1A1F27, GREEN = 0xFF6FD08C, GOLD = 0xFFFFD23A;
    private static final int[] ROLL_COLOURS = {0xFF9AA3B5, 0xFF4DA3FF, 0xFFB58CFF, 0xFFFFD23A};
    private static final Stat[] STATS = {Stat.DAMAGE, Stat.PIERCING, Stat.RANGE, Stat.FIRE_RATE, Stat.CAPACITY, Stat.RECHARGE, Stat.SPREAD, Stat.ZOOM, Stat.HEAT_CAP, Stat.DURABILITY};
    private static final double[] STAT_MAX = {20, 75, 160, 12, 100, 120, 6, 6, 200, 2000};
    static final int ROWS_X = 6, ROW_W = 112, VALUE_W = 88;
    /** Seven rows (a weapon of four slots) stand 22 px apart from y 22; more close up to 20 px from y 21, and the lines under them move down 3 px (D198). */
    static final int MANY_ROWS = 8;
    static final int LIST_X = 122, LIST_Y = 22, LIST_W = 86, LIST_H = 206, ENTRY = 11, ENTRY_W = 76;
    static final int TOP_Y = 31, TOP_ROWS = 4, BOTTOM_Y = 86, BOTTOM_ROWS = 12, ONE_ROWS = 17;
    static final int SHEET_X = 212, SHEET_W = 82, STAT_PITCH = 18;
    static final int NEEDS_W = 112, FROM_X = 6, FROM_Y = 214, FROM_W = 76, KEY_H = 14;
    /** The plan this player is working on, kept while they stay in the world (D177). */
    @Nullable
    private static Plan kept;

    private final Font font;
    private final ItemStackHandler build;
    private final Inventory inventory;
    private Plan plan;
    private Sheet before;
    private int chosen = 2, topScroll, bottomScroll;
    private boolean dirty = true;
    private int rowsY = 22, rowH = 21, rowPitch = 22, underY = 180;

    private record Row(String label, String value, String sub, int colour, ItemStack icon, String glyph) {
    }

    /** One choice in a list; {@code full} is its whole name when the label had to be cut, shown under the pointer. */
    private record Entry(String label, int swatch, String right, String full, boolean on, boolean carried, Runnable pick) {
    }

    private final List<Row> rows = new ArrayList<>();
    private final List<Entry> top = new ArrayList<>(), bottom = new ArrayList<>();
    private String topHead = "", bottomHead = "", bandHead = "", note = "", carriedNote = "", needsHead = "", nothingSpent = "", fromBuild = "";
    private final List<String> needs = new ArrayList<>();
    private boolean complete;
    private final String[] statNames = new String[STATS.length], statValues = new String[STATS.length], statDelta = new String[STATS.length];
    private final int[] statFill = new int[STATS.length], statMark = new int[STATS.length], statDeltaColour = new int[STATS.length];
    private ItemStack weapon = ItemStack.EMPTY;

    PlanTab(Font font, ItemStackHandler build, Inventory inventory) {
        this.font = font;
        this.build = build;
        this.inventory = inventory;
        if (kept == null || WeaponData.pattern(kept.pattern()) == null) kept = Plan.from(build);
        plan = kept;
        before = plan == null ? new Sheet() : plan.sheet();
    }

    /** Leaving the world forgets the plan (D177). */
    static void forget() {
        kept = null;
    }

    private static String key(String tail) {
        return "gui." + BspWeapons.MODID + ".assembler.plan." + tail;
    }

    private String words(String tail, int width, Object... args) {
        return Text.cut(font, Component.translatable(key(tail), args), width);
    }

    private void change(Runnable what) {
        before = plan.sheet();
        what.run();
        dirty = true;
    }

    /** Works out every string and number the tab draws from the plan as it now is. */
    private void rebuild() {
        dirty = false;
        rows.clear(); top.clear(); bottom.clear(); needs.clear();
        topHead = bottomHead = bandHead = note = carriedNote = "";
        nothingSpent = words("nothing_spent", NEEDS_W * 2);
        fromBuild = words("from_build", FROM_W - 8);
        if (plan == null) return;
        List<PartKind> slots = plan.slots();
        chosen = Math.max(0, Math.min(slots.size() + 2, chosen));
        boolean many = slots.size() + 3 >= MANY_ROWS;
        rowsY = many ? 21 : 22;
        rowH = many ? 19 : 21;
        rowPitch = many ? 20 : 22;
        underY = many ? 183 : 180;
        ItemStack engram = ItemStack.EMPTY;
        for (RegistryObject<EngramItem> e : ModItems.ENGRAMS) if (e.get().pattern().equals(plan.pattern())) engram = new ItemStack(e.get());
        rows.add(new Row(words("pattern", VALUE_W * 2), Text.cut(font, patternName(plan.pattern()), VALUE_W), "", TEXT, engram, ""));
        int tierColour = 0xFF000000 | CoreItem.tierColour(plan.tier());
        rows.add(new Row(words("core", VALUE_W * 2), words("tier", VALUE_W, CoreItem.roman(plan.tier())), "", tierColour, ModItems.WEAPON_CORE.get().of(plan.tier()), ""));
        for (PartKind kind : slots) {
            PartSpec p = plan.part(kind);
            String label = Text.cut(font, Component.translatable("slot." + BspWeapons.MODID + "." + kind.id()), VALUE_W * 2);
            if (p == null) rows.add(new Row(label, words("empty", VALUE_W), "", FAINT, ItemStack.EMPTY, ""));
            else {
                PartItem item = ModItems.part(p.type());
                rows.add(new Row(label, Text.cut(font, typeName(p.type()), VALUE_W), Text.cut(font, materialName(p.material()), VALUE_W), TEXT, item == null ? ItemStack.EMPTY : item.of(p.material(), plan.roll()), ""));
            }
        }
        String rollName = Component.translatable("rarity." + BspWeapons.MODID + "." + plan.roll().id()).getString();
        rows.add(new Row(words("roll", VALUE_W * 2), Text.cut(font, rollName, VALUE_W), "", ROLL_COLOURS[plan.roll().ordinal()], ItemStack.EMPTY, rollName.substring(0, 1)));
        // the chosen row's choices
        if (chosen == 0) {
            topHead = words("pattern", ENTRY_W * 2);
            WeaponData.patterns().keySet().stream().sorted().forEach(id -> top.add(entry(patternName(id), ENTRY_W, 0, "", id.equals(plan.pattern()), false, () -> change(() -> plan.pattern(id)))));
        } else if (chosen == 1) {
            topHead = words("core_tier", ENTRY_W * 2);
            for (int t = 1; t <= WeaponsConfig.tiers(); t++) {
                final int tier = t;
                String mult = "x" + String.format(Locale.ROOT, "%.2f", WeaponsConfig.tierMultiplier(t));
                top.add(new Entry(words("tier", ENTRY_W - 9 - font.width(mult) - 2, CoreItem.roman(t)), 0xFF000000 | CoreItem.tierColour(t), mult, "", plan.tier() == t, false, () -> change(() -> plan.tier(tier))));
            }
        } else if (chosen == slots.size() + 2) {
            topHead = words("assumed_roll", ENTRY_W * 2);
            note = words("roll_note", ENTRY_W * 2);
            for (Rarity r : Rarity.values()) {
                String name = Component.translatable("rarity." + BspWeapons.MODID + "." + r.id()).getString();
                top.add(entry(name, ENTRY_W - 9, ROLL_COLOURS[r.ordinal()], "", plan.roll() == r, false, () -> change(() -> plan.roll(r))));
            }
        } else {
            PartKind kind = slots.get(chosen - 2);
            PartSpec p = plan.part(kind);
            topHead = words("type", ENTRY_W);
            bottomHead = words("material", ENTRY_W);
            bandHead = words("band", 40);
            carriedNote = words("carried", ENTRY_W * 2 - 10);
            for (PartType t : Plan.typesFor(plan.pattern(), kind)) {
                boolean on = p != null && p.type().equals(t.id());
                top.add(entry(typeName(t.id()), ENTRY_W, 0, "", on, false, () -> change(() -> { if (on) plan.clear(kind); else plan.type(kind, t.id()); })));
            }
            Set<ResourceLocation> carried = carried(kind);
            for (WeaponMaterial m : Plan.materialsFor(kind)) {
                boolean has = carried.contains(m.id());
                String band = String.valueOf(m.band());
                bottom.add(entry(materialName(m.id()), ENTRY_W - 9 - 10 - (has ? 5 : 0), 0xFF000000 | m.colour(), band, p != null && p.material().equals(m.id()), has, () -> change(() -> plan.material(kind, m.id()))));
            }
        }
        topScroll = clampScroll(topScroll, top.size(), bottom.isEmpty() ? ONE_ROWS : TOP_ROWS);
        bottomScroll = clampScroll(bottomScroll, bottom.size(), BOTTOM_ROWS);
        // the sheet, against the value before the last change
        Sheet sheet = plan.sheet();
        for (int i = 0; i < STATS.length; i++) {
            double now = sheet.get(STATS[i]), was = before.get(STATS[i]);
            statNames[i] = Component.translatable("stat." + BspWeapons.MODID + "." + STATS[i].id()).getString();
            statValues[i] = WeaponItem.number(STATS[i], now);
            statFill[i] = (int) Math.round((SHEET_W - 2) * Math.min(1, now / STAT_MAX[i]));
            statMark[i] = 1 + (int) Math.round((SHEET_W - 3) * Math.min(1, was / STAT_MAX[i]));
            long pct = was == 0 ? 0 : Math.round((now - was) / was * 100);
            statDelta[i] = was == 0 && now > 0 ? "+" + statValues[i] : pct == 0 ? "" : (pct > 0 ? "+" : "") + pct + "%";
            statDeltaColour[i] = (STATS[i].lowerIsBetter ? now < was : now > was) ? GREEN : RED;
        }
        // what is missing, or what the Fabricator needs
        String problem = plan.problem();
        complete = problem == null;
        needsHead = complete ? words("fabricator_needs", NEEDS_W * 2) : words("not_complete", NEEDS_W * 2);
        if (!complete) needs.addAll(wrap(List.of(problem.split(" ")), " "));
        else {
            List<String> each = new ArrayList<>();
            for (Map.Entry<ResourceLocation, Integer> e : plan.needs().entrySet()) each.add(e.getValue() + " " + materialName(e.getKey()));
            needs.addAll(wrap(each, ", "));
        }
        WeaponItem item = complete ? ModItems.weapon(plan.pattern()) : null;
        weapon = item == null ? ItemStack.EMPTY : item.of(plan.spec());
    }

    private Entry entry(String name, int width, int swatch, String right, boolean on, boolean carried, Runnable pick) {
        String label = Text.cut(font, name, width);
        return new Entry(label, swatch, right, label.equals(name) ? "" : name, on, carried, pick);
    }

    /** Words joined into at most two lines of the needs box; the last line is cut if more remains. */
    private List<String> wrap(List<String> pieces, String joint) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < pieces.size(); i++) {
            String add = (line.length() == 0 ? "" : joint) + pieces.get(i);
            if (line.length() > 0 && font.width(line + add) > NEEDS_W && lines.isEmpty()) {
                lines.add(Text.cut(font, line.toString(), NEEDS_W));
                line = new StringBuilder(pieces.get(i));
            } else line.append(add);
        }
        if (line.length() > 0) lines.add(Text.cut(font, line.toString(), NEEDS_W));
        return lines;
    }

    private Set<ResourceLocation> carried(PartKind kind) {
        Set<ResourceLocation> out = new HashSet<>();
        for (WeaponMaterial m : Plan.materialsFor(kind)) {
            var tag = ItemTags.create(m.tag());
            for (ItemStack s : inventory.items) if (!s.isEmpty() && s.is(tag)) { out.add(m.id()); break; }
        }
        return out;
    }

    private static int clampScroll(int scroll, int size, int rows) {
        return Math.max(0, Math.min(Math.max(0, size - rows), scroll));
    }

    private static String patternName(ResourceLocation id) {
        return Component.translatable("item." + id.getNamespace() + "." + id.getPath()).getString();
    }

    private static String typeName(ResourceLocation id) {
        return Component.translatable("item." + id.getNamespace() + "." + id.getPath()).getString();
    }

    private static String materialName(ResourceLocation id) {
        return Component.translatable("material." + id.getNamespace() + "." + id.getPath()).getString();
    }

    void render(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        if (dirty) rebuild();
        // the loadout
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int ry = y + rowsY + i * rowPitch, tight = rowH < 21 ? 1 : 0;
            boolean on = i == chosen;
            g.fill(x + ROWS_X, ry, x + ROWS_X + ROW_W, ry + rowH, SLOT);
            WeaponAssemblerScreen.frame(g, x + ROWS_X, ry, ROW_W, rowH, on ? TEAL : LINE);
            if (!row.icon.isEmpty()) g.renderItem(row.icon, x + ROWS_X + 2, ry + 2 - tight);
            else if (!row.glyph.isEmpty()) g.drawString(font, row.glyph, x + ROWS_X + 10 - font.width(row.glyph) / 2, ry + 6, row.colour, false);
            else WeaponAssemblerScreen.frame(g, x + ROWS_X + 2, ry + 2 - tight, 16, 16, FAINT);
            if (row.sub.isEmpty()) {
                small(g, row.label, x + ROWS_X + 21, ry + 3 - tight, on ? TEAL : MUTED);
                g.drawString(font, row.value, x + ROWS_X + 21, ry + 10 - tight, row.colour, false);
            } else {
                g.drawString(font, row.value, x + ROWS_X + 21, ry + 2 - tight, row.colour, false);
                g.drawString(font, row.sub, x + ROWS_X + 21, ry + 11 - tight, MUTED, false);
            }
        }
        // what it takes
        small(g, needsHead, x + ROWS_X, y + underY, complete ? VIOLET : RED);
        for (int i = 0; i < needs.size(); i++) g.drawString(font, needs.get(i), x + ROWS_X, y + underY + (underY > 180 ? 5 : 7) + i * 10, complete ? TEXT : RED, false);
        small(g, nothingSpent, x + ROWS_X, y + 208, FAINT);
        boolean over = inside(mouseX - x, mouseY - y, FROM_X, FROM_Y, FROM_W, KEY_H);
        g.fill(x + FROM_X, y + FROM_Y, x + FROM_X + FROM_W, y + FROM_Y + KEY_H, over ? 0xFF1A2129 : SLOT);
        WeaponAssemblerScreen.frame(g, x + FROM_X, y + FROM_Y, FROM_W, KEY_H, MUTED);
        g.drawString(font, fromBuild, x + FROM_X + 4, y + FROM_Y + 3, MUTED, false);
        // the chosen row's lists
        g.fill(x + LIST_X, y + LIST_Y, x + LIST_X + LIST_W, y + LIST_Y + LIST_H, SLOT);
        WeaponAssemblerScreen.frame(g, x + LIST_X, y + LIST_Y, LIST_W, LIST_H, LINE);
        small(g, topHead, x + LIST_X + 3, y + LIST_Y + 3, TEAL);
        entries(g, x, y, top, TOP_Y, bottom.isEmpty() ? ONE_ROWS : TOP_ROWS, topScroll);
        if (!bottom.isEmpty()) {
            g.fill(x + LIST_X + 3, y + 77, x + LIST_X + LIST_W - 3, y + 78, DIM);
            small(g, bottomHead, x + LIST_X + 3, y + 80, TEAL);
            small(g, bandHead, x + LIST_X + LIST_W - 6 - font.width(bandHead) / 2, y + 80, MUTED);
            entries(g, x, y, bottom, BOTTOM_Y, BOTTOM_ROWS, bottomScroll);
            g.fill(x + LIST_X + 4, y + 221, x + LIST_X + 6, y + 223, GOLD);
            small(g, carriedNote, x + LIST_X + 8, y + 219, FAINT);
        } else if (!note.isEmpty()) small(g, note, x + LIST_X + 4, y + TOP_Y + top.size() * ENTRY + 4, FAINT);
        // the sheet
        for (int i = 0; i < STATS.length; i++) {
            int sy = y + 22 + i * STAT_PITCH, sx = x + SHEET_X;
            small(g, statNames[i], sx, sy + 1, MUTED);
            g.drawString(font, statValues[i], sx + SHEET_W - font.width(statValues[i]), sy + 4, TEXT, false);
            if (!statDelta[i].isEmpty()) small(g, statDelta[i], sx, sy + 7, statDeltaColour[i]);
            g.fill(sx, sy + 13, sx + SHEET_W, sy + 17, SLOT);
            WeaponAssemblerScreen.frame(g, sx, sy + 13, SHEET_W, 4, DIM);
            g.fill(sx + 1, sy + 14, sx + 1 + statFill[i], sy + 16, TEAL);
            g.fill(sx + statMark[i], sy + 12, sx + statMark[i] + 1, sy + 18, TEXT);
        }
        if (!weapon.isEmpty()) g.renderItem(weapon, x + SHEET_X + 33, y + 206);
    }

    /** The whole name of a cut choice under the pointer, drawn last so it lies over the tab. */
    void tooltip(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        int mx = mouseX - x, my = mouseY - y;
        Entry e = at(mx, my, top, TOP_Y, bottom.isEmpty() ? ONE_ROWS : TOP_ROWS, topScroll);
        if (e == null) e = at(mx, my, bottom, BOTTOM_Y, BOTTOM_ROWS, bottomScroll);
        if (e != null && !e.full.isEmpty()) g.renderTooltip(font, Component.literal(e.full), mouseX, mouseY);
    }

    @Nullable
    private static Entry at(int mx, int my, List<Entry> list, int top, int rows, int scroll) {
        for (int r = 0; r < rows && scroll + r < list.size(); r++) if (inside(mx, my, LIST_X + 2, top + r * ENTRY, LIST_W - 8, ENTRY)) return list.get(scroll + r);
        return null;
    }

    private void entries(GuiGraphics g, int x, int y, List<Entry> list, int top, int rows, int scroll) {
        int lx = x + LIST_X + 2;
        for (int r = 0; r < rows && scroll + r < list.size(); r++) {
            Entry e = list.get(scroll + r);
            int ey = y + top + r * ENTRY, tx = lx + 2;
            if (e.on) {
                g.fill(lx, ey, lx + LIST_W - 8, ey + ENTRY, SLOT);
                WeaponAssemblerScreen.frame(g, lx, ey, LIST_W - 8, ENTRY, TEAL);
            }
            if (e.swatch != 0) {
                g.fill(tx, ey + 2, tx + 6, ey + 8, e.swatch);
                tx += 9;
            }
            g.drawString(font, e.label, tx, ey + 1, e.on ? TEAL : TEXT, false);
            if (e.carried) g.fill(tx + font.width(e.label) + 1, ey + 4, tx + font.width(e.label) + 3, ey + 6, GOLD);
            if (!e.right.isEmpty()) g.drawString(font, e.right, lx + LIST_W - 10 - font.width(e.right), ey + 1, MUTED, false);
        }
        if (list.size() > rows) {
            int h = rows * ENTRY, bx = x + LIST_X + LIST_W - 4;
            g.fill(bx, y + top, bx + 2, y + top + h, LINE);
            int at = Math.round((float) h * scroll / list.size()), len = Math.max(4, Math.round((float) h * rows / list.size()));
            g.fill(bx, y + top + at, bx + 2, y + top + Math.min(h, at + len), MUTED);
        }
    }

    private void small(GuiGraphics g, String text, int x, int y, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.5f, 0.5f, 1);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** A click at a point of the screen's own pixels; true when the tab took it. */
    boolean click(int mx, int my) {
        if (dirty) rebuild();
        for (int i = 0; i < rows.size(); i++) {
            if (inside(mx, my, ROWS_X, rowsY + i * rowPitch, ROW_W, rowH)) {
                chosen = i;
                topScroll = bottomScroll = 0;
                dirty = true;
                return true;
            }
        }
        if (inside(mx, my, FROM_X, FROM_Y, FROM_W, KEY_H)) {
            Plan fresh = Plan.from(build);
            if (fresh != null) {
                before = plan == null ? fresh.sheet() : plan.sheet();
                plan = kept = fresh;
                dirty = true;
            }
            return true;
        }
        if (plan == null) return false;
        return pick(mx, my, top, TOP_Y, bottom.isEmpty() ? ONE_ROWS : TOP_ROWS, topScroll) || pick(mx, my, bottom, BOTTOM_Y, BOTTOM_ROWS, bottomScroll);
    }

    private boolean pick(int mx, int my, List<Entry> list, int top, int rows, int scroll) {
        Entry e = at(mx, my, list, top, rows, scroll);
        if (e != null) e.pick.run();
        return e != null;
    }

    /** The wheel over a list moves it two rows. */
    boolean scroll(int mx, int my, double delta) {
        int step = delta > 0 ? -2 : 2;
        int topRows = bottom.isEmpty() ? ONE_ROWS : TOP_ROWS;
        if (inside(mx, my, LIST_X, TOP_Y, LIST_W, topRows * ENTRY)) {
            topScroll = clampScroll(topScroll + step, top.size(), topRows);
            return true;
        }
        if (!bottom.isEmpty() && inside(mx, my, LIST_X, BOTTOM_Y, LIST_W, BOTTOM_ROWS * ENTRY)) {
            bottomScroll = clampScroll(bottomScroll + step, bottom.size(), BOTTOM_ROWS);
            return true;
        }
        return false;
    }
}
