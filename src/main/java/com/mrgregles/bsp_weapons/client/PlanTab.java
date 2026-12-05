package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.assembler.Bench;
import com.mrgregles.bsp_weapons.assembler.Plan;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.Modifiers;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Pattern;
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
import java.util.function.Consumer;

/**
 * The assembler's PLAN tab, the Bench (D269 to D277; it replaces the list-and-bars tab of D19 and D174): the planned weapon
 * turning in a window, built from its parts' own models ({@link WeaponPreview}); a card of its stats beside it, led by
 * Firepower; under it a tray with a tab for the weapon, each of its slots, the Core and the roll, holding a picture of
 * every choice; and for a slot, a strip of the metals it can be made of. A picture or a metal under the pointer is tried
 * on the weapon, the card showing what it would gain and lose; a click keeps it. The plan lives on this client (D177) and
 * nothing here reaches the server. Positions and figures are {@link Bench}'s.
 */
final class PlanTab {
    private static final int SLOT = 0xFF0C0E12, DIM = 0xFF2A2F3A, MUTED = 0xFF9AA3B5, TEXT = 0xFFE6EBF2, TEAL = 0xFF19D3B0, VIOLET = 0xFFB58CFF, RED = 0xFFFF6B5C, FAINT = 0xFF3A4150,
            LINE = 0xFF1A1F27, GREEN = 0xFF6FD08C, GOLD = 0xFFFFD23A, PIP = 0xFF1B222B, VIEW = 0xFF0A0D11, KEPT = 0xFF0F3D36;
    private static final int[] ROLL_COLOURS = {0xFF9AA3B5, 0xFF4DA3FF, 0xFFB58CFF, 0xFFFFD23A};
    /** The plan this player is working on, kept while they stay in the world (D177). */
    @Nullable
    private static Plan kept;

    private final Font font;
    private final ItemStackHandler build;
    private final Inventory inventory;
    private final WeaponPreview preview = new WeaponPreview();
    private Plan plan;
    /** The plan as it was before the last choice that was kept: what the card measures a kept choice against. */
    private Plan before;
    /** The plan with the choice under the pointer made, and what that choice is; null with nothing under it. */
    @Nullable
    private Plan tried;
    private String triedKey = "";
    private int tab = 1;
    private final Map<PartKind, Integer> scroll = new java.util.EnumMap<>(PartKind.class);
    private boolean dirty = true, dragging;

    private record Tab(String label, int x, int w, @Nullable PartKind kind, String what) {
    }

    /** One picture in the tray: what it is called, what it shows, whether it is the plan's, and what choosing it does to a plan. */
    private record Tile(String key, String label, String full, int colour, ItemStack icon, int gem, boolean on, Consumer<Plan> apply) {
    }

    private record Metal(WeaponMaterial material, boolean on, boolean carried) {
    }

    private record Row(String name, String value, int valueColour, int lit, int litBefore, int verdict) {
    }

    private final List<Tab> tabs = new ArrayList<>();
    private final List<Tile> tiles = new ArrayList<>();
    private final List<Metal> metals = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private int tileW = Bench.TILE_MAX, rowPitch = 9, metalScroll;
    private String firepower = "", firepowerLabel = "", firepowerSub = "", hint = "", metalLabel = "", metalName = "", metalBand = "", metalAdds = "", metalCount = "", note = "",
            needsHead = "", needsLine = "", nothingSpent = "", fromBuild = "", weaponName = "";
    private int firepowerColour = GOLD, metalNameColour = TEAL;
    private boolean complete;

    PlanTab(Font font, ItemStackHandler build, Inventory inventory) {
        this.font = font;
        this.build = build;
        this.inventory = inventory;
        if (kept == null || WeaponData.pattern(kept.pattern()) == null) kept = Plan.from(build);
        plan = kept;
        before = plan == null ? null : plan.copy();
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

    private static String name(String prefix, ResourceLocation id) {
        return Component.translatable(prefix + "." + id.getNamespace() + "." + id.getPath()).getString();
    }

    /** Keeps a choice: the plan as it was becomes what the card measures against. */
    private void keep(String key, Consumer<Plan> what) {
        before = plan.copy();
        what.accept(plan);
        tried = null;
        triedKey = key; // the pointer is still on it: it is not tried again until the pointer has been somewhere else
        dirty = true;
    }

    /** Tries the choice under the pointer on a copy of the plan, or stops trying when nothing is under it. */
    private void tryOn(String what, @Nullable Consumer<Plan> change) {
        if (what.equals(triedKey)) return;
        triedKey = what;
        tried = null;
        if (change != null && plan != null) {
            tried = plan.copy();
            change.accept(tried);
        }
        dirty = true;
    }

    /** Works out every string, picture and number the tab draws from the plan as it now is and what is being tried. */
    private void rebuild() {
        dirty = false;
        tabs.clear(); tiles.clear(); metals.clear(); rows.clear();
        note = metalName = metalBand = metalAdds = metalCount = needsLine = "";
        nothingSpent = words("nothing_spent", 260);
        fromBuild = words("from_build", Bench.FROM_W - 6);
        firepowerLabel = words("firepower", 120);
        firepowerSub = words("firepower_sub", 120);
        metalLabel = words("metal", 44);
        if (plan == null) return;
        Plan showing = tried == null ? plan : tried;
        Pattern pattern = WeaponData.pattern(showing.pattern());
        weaponName = Text.cut(font, name("item", plan.pattern()), 116);
        hint = tried == null ? words("turn", 380) : words("trying", 380);
        // the tray's tabs: the weapon, each of its slots, the Core, the roll
        List<PartKind> slots = plan.slots();
        int x = Bench.TILES_X;
        x = addTab(x, "weapon", null, "weapon");
        for (PartKind kind : slots) x = addTab(x, kind.id(), kind, "slot");
        x = addTab(x, "core", null, "core");
        addTab(x, "roll", null, "roll");
        tab = Math.max(0, Math.min(tabs.size() - 1, tab));
        Tab open = tabs.get(tab);
        // the pictures
        int tierColour = 0xFF000000 | CoreItem.tierColour(showing.tier());
        if (open.kind != null) {
            PartKind kind = open.kind;
            PartSpec p = plan.part(kind), shown = showing.part(kind);
            ResourceLocation metal = shown != null ? shown.material() : firstMetal(kind);
            for (PartType t : Plan.typesFor(plan.pattern(), kind)) {
                boolean on = p != null && p.type().equals(t.id());
                PartItem item = ModItems.part(t.id());
                ItemStack icon = item == null || metal == null ? ItemStack.EMPTY : item.of(metal, Rarity.NORMAL);
                String full = name("item", t.id());
                tiles.add(new Tile("type:" + t.id(), shorter(full, kind), full, TEXT, icon, 0, on, on ? pl -> pl.clear(kind) : pl -> pl.type(kind, t.id())));
            }
            Set<ResourceLocation> carried = carried(kind);
            List<WeaponMaterial> all = Bench.metals(Plan.materialsFor(kind), carried);
            metalScroll = Bench.clampScroll(scroll.getOrDefault(kind, 0), all.size());
            scroll.put(kind, metalScroll);
            for (WeaponMaterial m : all) metals.add(new Metal(m, p != null && p.material().equals(m.id()), carried.contains(m.id())));
            WeaponMaterial named = triedKey.startsWith("metal:") ? WeaponData.material(new ResourceLocation(triedKey.substring(6))) : p == null ? null : WeaponData.material(p.material());
            if (named != null) {
                metalName = Text.cut(font, name("material", named.id()), 110);
                metalNameColour = triedKey.startsWith("metal:") ? GOLD : TEAL;
                metalBand = words("band_n", 60, named.band());
            }
            if (!all.isEmpty()) metalCount = words("shown", 160, metalScroll + 1, Math.min(all.size(), metalScroll + Bench.METALS_SHOWN), all.size());
            if (named != null) { // what it adds takes the room between the band and the count, and no more
                int from = Bench.TILES_X + font.width(metalName) + 6 + font.width(metalBand) / 2 + 8, to = Bench.W - 6 - font.width(metalCount) / 2 - 6;
                metalAdds = adds(named, kind, Math.max(0, to - from) * 2);
            }
        } else if (open.what.equals("weapon")) {
            WeaponData.patterns().keySet().stream().sorted().forEach(id -> {
                ItemStack icon = ItemStack.EMPTY;
                for (RegistryObject<EngramItem> e : ModItems.ENGRAMS) if (e.get().pattern().equals(id)) icon = new ItemStack(e.get());
                String full = name("item", id);
                tiles.add(new Tile("weapon:" + id, full, full, TEXT, icon, 0, id.equals(plan.pattern()), pl -> pl.pattern(id)));
            });
            note = words("weapon_note", 640);
        } else if (open.what.equals("core")) {
            for (int t = 1; t <= WeaponsConfig.tiers(); t++) {
                final int tier = t;
                String label = words("tier", 60, CoreItem.roman(t));
                tiles.add(new Tile("tier:" + t, label, label, 0xFF000000 | CoreItem.tierColour(t), ModItems.WEAPON_CORE.get().of(t), 0, plan.tier() == t, pl -> pl.tier(tier)));
            }
            note = words("core_note", 640);
        } else {
            for (Rarity r : Rarity.values()) {
                String label = Component.translatable("rarity." + BspWeapons.MODID + "." + r.id()).getString();
                tiles.add(new Tile("roll:" + r.id(), label, label, ROLL_COLOURS[r.ordinal()], ItemStack.EMPTY, ROLL_COLOURS[r.ordinal()], plan.roll() == r, pl -> pl.roll(r)));
            }
            note = words("roll_note", 640);
        }
        tileW = Bench.tileWidth(tiles.size());
        for (int i = 0; i < tiles.size(); i++) {
            Tile t = tiles.get(i);
            String cut = Text.cut(font, t.label, tileW - 4);
            if (!cut.equals(t.label)) tiles.set(i, new Tile(t.key, cut, t.full, t.colour, t.icon, t.gem, t.on, t.apply));
        }
        // the card: what is shown against the plan when trying, against the plan before the last kept choice otherwise
        Sheet now = showing.sheet(), was = (tried != null ? plan : before == null ? plan : before).sheet();
        double fp = Bench.firepower(now), fpWas = Bench.firepower(was);
        firepower = String.format(Locale.ROOT, "%.1f", fp);
        firepowerColour = Math.abs(fp - fpWas) < 0.05 ? GOLD : fp > fpWas ? GREEN : RED;
        if (pattern != null) {
            List<Stat> stats = Bench.rows(pattern);
            rowPitch = Bench.rowPitch(stats.size());
            for (Stat s : stats) {
                int v = Bench.verdict(s, now.get(s), was.get(s));
                rows.add(new Row(Text.cut(font, Component.translatable("stat." + BspWeapons.MODID + "." + s.id()).getString().toUpperCase(Locale.ROOT), 92), WeaponItem.number(s, now.get(s)),
                        v > 0 ? GREEN : v < 0 ? RED : TEXT, Bench.pips(s, now.get(s)), Bench.pips(s, was.get(s)), v));
            }
        }
        // what is missing, or what the Fabricator needs
        String problem = plan.problem();
        complete = problem == null;
        needsHead = complete ? words("fabricator_needs", 200) : words("not_complete", 200);
        int room = (Bench.FROM_X - 12 - font.width(needsHead) / 2 - 5) * 2;
        if (!complete) needsLine = Text.cut(font, problem, room);
        else {
            StringBuilder each = new StringBuilder();
            for (Map.Entry<ResourceLocation, Integer> e : plan.needs().entrySet()) each.append(each.length() == 0 ? "" : ", ").append(e.getValue()).append(' ').append(name("material", e.getKey()));
            needsLine = Text.cut(font, each.toString(), room);
        }
    }

    private int addTab(int x, String slotKey, @Nullable PartKind kind, String what) {
        String label = Text.cut(font, Component.translatable("slot." + BspWeapons.MODID + "." + slotKey), 44);
        int w = font.width(label) + 9;
        tabs.add(new Tab(label, x, w, kind, what));
        return x + w + 2;
    }

    /** A part's name without its kind where the tab already says it: "Focused Barrel" under BARREL is "Focused". */
    private static String shorter(String full, PartKind kind) {
        for (String word : new String[]{" " + kind.id().substring(0, 1).toUpperCase(Locale.ROOT) + kind.id().substring(1), kind == PartKind.BARREL ? " Rails" : " Sight"}) {
            if (full.endsWith(word) && full.length() > word.length()) return full.substring(0, full.length() - word.length());
        }
        return full;
    }

    @Nullable
    private ResourceLocation firstMetal(PartKind kind) {
        List<WeaponMaterial> all = Plan.materialsFor(kind);
        return all.isEmpty() ? null : all.get(0).id();
    }

    /** What a metal adds to a part of this kind, its band's share and its own, as the tooltips write a change. */
    private String adds(WeaponMaterial m, PartKind kind, int width) {
        Modifiers all = WeaponData.band(m.band()).forKind(kind).plus(m.own(kind));
        StringBuilder out = new StringBuilder();
        for (Map.Entry<Stat, double[]> e : all.changes().entrySet()) {
            if (e.getValue()[0] == 0 && e.getValue()[1] == 0) continue;
            out.append(out.length() == 0 ? "" : "  ").append(Component.translatable("stat." + BspWeapons.MODID + "." + e.getKey().id()).getString().toUpperCase(Locale.ROOT)).append(' ').append(PartItem.changeText(e.getValue()[0], e.getValue()[1]));
        }
        return Text.cut(font, out.toString(), width);
    }

    private Set<ResourceLocation> carried(PartKind kind) {
        Set<ResourceLocation> out = new HashSet<>();
        for (WeaponMaterial m : Plan.materialsFor(kind)) {
            var tag = ItemTags.create(m.tag());
            for (ItemStack s : inventory.items) if (!s.isEmpty() && s.is(tag)) { out.add(m.id()); break; }
        }
        return out;
    }

    /** What is under the pointer that can be tried: a picture or a metal. */
    private void hover(int mx, int my) {
        if (plan == null || dragging) return;
        Tile t = tileAt(mx, my);
        if (t != null && !t.on) { tryOn(t.key, t.apply); return; }
        Metal m = metalAt(mx, my);
        Tab open = tabs.isEmpty() ? null : tabs.get(tab);
        if (m != null && open != null && open.kind != null) {
            PartKind kind = open.kind;
            ResourceLocation id = m.material.id();
            tryOn("metal:" + id, m.on ? null : pl -> pl.material(kind, id));
            return;
        }
        tryOn("", null);
    }

    @Nullable
    private Tile tileAt(int mx, int my) {
        for (int i = 0; i < tiles.size(); i++) if (inside(mx, my, Bench.TILES_X + i * (tileW + Bench.TILE_GAP), Bench.TILES_Y, tileW, Bench.TILE_H)) return tiles.get(i);
        return null;
    }

    @Nullable
    private Metal metalAt(int mx, int my) {
        for (int i = 0; i < Bench.METALS_SHOWN && metalScroll + i < metals.size(); i++) if (inside(mx, my, Bench.METALS_X + i * Bench.METAL_PITCH, Bench.METALS_Y, Bench.METAL_W, Bench.METAL_H)) return metals.get(metalScroll + i);
        return null;
    }

    void render(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        int mx = mouseX - x, my = mouseY - y;
        if (dirty) rebuild();
        hover(mx, my);
        if (dirty) rebuild();
        g.drawString(font, weaponName, x + Bench.W / 2 + 58 - font.width(weaponName), y + 6, TEXT, false); // it ends before the tab keys, clear of the title
        // the weapon
        g.fill(x + Bench.VIEW_X, y + Bench.VIEW_Y, x + Bench.VIEW_X + Bench.VIEW_W, y + Bench.VIEW_Y + Bench.VIEW_H, VIEW);
        WeaponAssemblerScreen.frame(g, x + Bench.VIEW_X, y + Bench.VIEW_Y, Bench.VIEW_W, Bench.VIEW_H, LINE);
        if (plan != null) preview.render(g, x + Bench.VIEW_X, y + Bench.VIEW_Y, Bench.VIEW_W, Bench.VIEW_H, tried == null ? plan : tried);
        g.pose().pushPose();
        g.pose().translate(0, 0, 350); // over the weapon, which is drawn deep
        small(g, hint, x + Bench.VIEW_X + 4, y + Bench.VIEW_Y + Bench.VIEW_H - 7, tried == null ? FAINT : GOLD);
        g.pose().popPose();
        // the card
        int cx = x + Bench.CARD_X, cy = y + Bench.VIEW_Y;
        g.fill(cx, cy, cx + Bench.CARD_W, cy + Bench.VIEW_H, SLOT);
        WeaponAssemblerScreen.frame(g, cx, cy, Bench.CARD_W, Bench.VIEW_H, LINE);
        g.pose().pushPose();
        g.pose().translate(cx + 4, cy + 2, 0);
        g.pose().scale(1.5f, 1.5f, 1);
        g.drawString(font, firepower, 0, 0, firepowerColour, false);
        g.pose().popPose();
        int fx = cx + 4 + (int) Math.ceil(font.width(firepower) * 1.5f) + 4;
        small(g, firepowerLabel, fx, cy + 3, MUTED);
        small(g, firepowerSub, fx, cy + 9, FAINT);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int ry = cy + 15 + (rows.size() > 10 ? 0 : 2) + i * rowPitch;
            small(g, r.name, cx + 4, ry + 2, MUTED);
            for (int p = 0; p < Bench.PIPS; p++) {
                // the pips that changed take the change's colour, whichever way the row grew: a tighter Spread is shorter and green
                int colour = p < Math.min(r.lit, r.litBefore) ? TEAL : p < Math.max(r.lit, r.litBefore) ? (r.verdict > 0 ? GREEN : r.verdict < 0 ? RED : p < r.lit ? TEAL : PIP) : PIP;
                g.fill(cx + 52 + p * 4, ry + 1, cx + 55 + p * 4, ry + 6, colour);
            }
            g.drawString(font, r.value, cx + Bench.CARD_W - 3 - font.width(r.value), ry - 1, r.valueColour, false);
        }
        // the tray's tabs
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            boolean on = i == tab, over = inside(mx, my, t.x, Bench.TABS_Y, t.w, Bench.TAB_H);
            g.fill(x + t.x, y + Bench.TABS_Y, x + t.x + t.w, y + Bench.TABS_Y + Bench.TAB_H, SLOT);
            WeaponAssemblerScreen.frame(g, x + t.x, y + Bench.TABS_Y, t.w, Bench.TAB_H, on ? TEAL : over ? MUTED : DIM);
            g.drawString(font, t.label, x + t.x + 5, y + Bench.TABS_Y + 3, on ? TEAL : MUTED, false);
        }
        // the pictures
        for (int i = 0; i < tiles.size(); i++) {
            Tile t = tiles.get(i);
            int tx = x + Bench.TILES_X + i * (tileW + Bench.TILE_GAP), ty = y + Bench.TILES_Y;
            boolean over = inside(mx, my, Bench.TILES_X + i * (tileW + Bench.TILE_GAP), Bench.TILES_Y, tileW, Bench.TILE_H);
            g.fill(tx, ty, tx + tileW, ty + Bench.TILE_H, SLOT);
            WeaponAssemblerScreen.frame(g, tx, ty, tileW, Bench.TILE_H, t.on ? TEAL : over ? MUTED : LINE);
            if (t.on) WeaponAssemblerScreen.frame(g, tx + 1, ty + 1, tileW - 2, Bench.TILE_H - 2, KEPT);
            if (!t.icon.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(tx + tileW / 2f - 16, ty + 3, 0);
                g.pose().scale(2, 2, 2);
                g.renderItem(t.icon, 0, 0);
                g.pose().popPose();
            } else if (t.gem != 0) gem(g, tx + tileW / 2, ty + 20, t.gem);
            g.drawString(font, t.label, tx + (tileW - font.width(t.label)) / 2, ty + Bench.TILE_H - 11, t.on ? TEAL : t.colour, false);
        }
        // the metals, or the tab's note
        if (!metals.isEmpty()) {
            small(g, metalLabel, x + Bench.TILES_X, y + Bench.METALS_Y + 4, MUTED);
            arrow(g, x + Bench.LEFT_X, y + Bench.METALS_Y, "<", metalScroll > 0);
            arrow(g, x + Bench.RIGHT_X, y + Bench.METALS_Y, ">", metalScroll + Bench.METALS_SHOWN < metals.size());
            for (int i = 0; i < Bench.METALS_SHOWN && metalScroll + i < metals.size(); i++) {
                Metal m = metals.get(metalScroll + i);
                int ix = x + Bench.METALS_X + i * Bench.METAL_PITCH, iy = y + Bench.METALS_Y;
                boolean over = inside(mx, my, Bench.METALS_X + i * Bench.METAL_PITCH, Bench.METALS_Y, Bench.METAL_W, Bench.METAL_H);
                g.fill(ix, iy, ix + Bench.METAL_W, iy + Bench.METAL_H, 0xFF000000 | m.material.colour());
                g.fill(ix + 1, iy + 1, ix + Bench.METAL_W - 1, iy + 3, 0x59FFFFFF);
                g.fill(ix + 1, iy + Bench.METAL_H - 3, ix + Bench.METAL_W - 1, iy + Bench.METAL_H - 1, 0x4D000000);
                WeaponAssemblerScreen.frame(g, ix, iy, Bench.METAL_W, Bench.METAL_H, m.on ? TEXT : over ? MUTED : LINE);
                if (m.carried) g.fill(ix + Bench.METAL_W - 3, iy + 1, ix + Bench.METAL_W - 1, iy + 3, GOLD);
            }
            int nx = x + Bench.TILES_X;
            g.drawString(font, metalName, nx, y + Bench.NAME_Y, metalNameColour, false);
            nx += font.width(metalName) + (metalName.isEmpty() ? 0 : 6);
            small(g, metalBand, nx, y + Bench.NAME_Y + 3, MUTED);
            nx += font.width(metalBand) / 2 + 8;
            small(g, metalAdds, nx, y + Bench.NAME_Y + 3, MUTED);
            small(g, metalCount, x + Bench.W - 6 - font.width(metalCount) / 2, y + Bench.NAME_Y + 3, FAINT);
        } else small(g, note, x + Bench.TILES_X, y + Bench.METALS_Y + 4, MUTED);
        // the foot
        small(g, needsHead, x + Bench.TILES_X, y + Bench.NEEDS_Y, complete ? VIOLET : RED);
        small(g, needsLine, x + Bench.TILES_X + font.width(needsHead) / 2 + 5, y + Bench.NEEDS_Y, complete ? TEXT : RED);
        small(g, nothingSpent, x + Bench.TILES_X, y + Bench.SPENT_Y, FAINT);
        boolean overFrom = inside(mx, my, Bench.FROM_X, Bench.FROM_Y, Bench.FROM_W, Bench.FROM_H);
        g.fill(x + Bench.FROM_X, y + Bench.FROM_Y, x + Bench.FROM_X + Bench.FROM_W, y + Bench.FROM_Y + Bench.FROM_H, overFrom ? 0xFF1A2129 : SLOT);
        WeaponAssemblerScreen.frame(g, x + Bench.FROM_X, y + Bench.FROM_Y, Bench.FROM_W, Bench.FROM_H, overFrom ? TEAL : MUTED);
        g.drawString(font, fromBuild, x + Bench.FROM_X + 4, y + Bench.FROM_Y + 2, overFrom ? TEAL : MUTED, false);
    }

    private void arrow(GuiGraphics g, int x, int y, String glyph, boolean live) {
        g.fill(x, y, x + Bench.ARROW_W, y + Bench.METAL_H, SLOT);
        WeaponAssemblerScreen.frame(g, x, y, Bench.ARROW_W, Bench.METAL_H, live ? MUTED : LINE);
        g.drawString(font, glyph, x + 2, y + 2, live ? TEAL : FAINT, false);
    }

    /** A roll's gem: seven rows narrowing to a point at the foot. */
    private static void gem(GuiGraphics g, int cx, int cy, int colour) {
        int[] half = {4, 7, 7, 6, 4, 3, 1};
        for (int i = 0; i < half.length; i++) g.fill(cx - half[i], cy - 10 + i * 3, cx + half[i], cy - 7 + i * 3, i == 1 ? 0xFFFFFFFF & (colour | 0xFF303030) : colour);
    }

    /** The whole name of a cut picture's label or the name of a metal under the pointer, drawn last so it lies over the tab. */
    void tooltip(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        Tile t = tileAt(mouseX - x, mouseY - y);
        if (t != null && !t.full.equals(t.label)) g.renderTooltip(font, Component.literal(t.full), mouseX, mouseY);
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

    /** A click at a point of the tab's own pixels; true when the tab took it. */
    boolean click(int mx, int my) {
        if (dirty) rebuild();
        dragging = inside(mx, my, Bench.VIEW_X, Bench.VIEW_Y, Bench.VIEW_W, Bench.VIEW_H);
        if (dragging) return true;
        for (int i = 0; i < tabs.size(); i++) {
            if (inside(mx, my, tabs.get(i).x, Bench.TABS_Y, tabs.get(i).w, Bench.TAB_H)) {
                tab = i;
                tried = null;
                triedKey = "";
                dirty = true;
                return true;
            }
        }
        if (inside(mx, my, Bench.FROM_X, Bench.FROM_Y, Bench.FROM_W, Bench.FROM_H)) {
            Plan fresh = Plan.from(build);
            if (fresh != null) {
                before = fresh.copy(); // nothing to measure a fresh plan against but itself
                plan = kept = fresh;
                tab = 1;
                tried = null;
                triedKey = "";
                dirty = true;
            }
            return true;
        }
        if (plan == null) return false;
        Tile t = tileAt(mx, my);
        if (t != null) {
            keep(t.key, t.apply);
            return true;
        }
        Tab open = tabs.isEmpty() ? null : tabs.get(tab);
        if (open == null || open.kind == null) return false;
        PartKind kind = open.kind;
        Metal m = metalAt(mx, my);
        if (m != null) {
            ResourceLocation id = m.material.id();
            if (!m.on) keep("metal:" + id, pl -> pl.material(kind, id));
            return true;
        }
        if (inside(mx, my, Bench.LEFT_X, Bench.METALS_Y, Bench.ARROW_W, Bench.METAL_H)) return move(kind, -8);
        if (inside(mx, my, Bench.RIGHT_X, Bench.METALS_Y, Bench.ARROW_W, Bench.METAL_H)) return move(kind, 8);
        return false;
    }

    private boolean move(PartKind kind, int by) {
        scroll.put(kind, Bench.clampScroll(metalScroll + by, metals.size()));
        dirty = true;
        return true;
    }

    /** The button let go: a drag of the weapon ends. */
    void release() {
        dragging = false;
    }

    /** The pointer moved with the button down: across the weapon's window it turns the weapon. */
    boolean drag(double dx) {
        if (!dragging) return false;
        preview.drag(dx);
        return true;
    }

    /** The wheel over the metals moves along them four at a time. */
    boolean scroll(int mx, int my, double delta) {
        Tab open = tabs.isEmpty() ? null : tabs.get(tab);
        if (open == null || open.kind == null || !inside(mx, my, Bench.LEFT_X, Bench.METALS_Y - 2, Bench.RIGHT_X + Bench.ARROW_W - Bench.LEFT_X, Bench.METAL_H + 4)) return false;
        return move(open.kind, delta > 0 ? -4 : 4);
    }
}
