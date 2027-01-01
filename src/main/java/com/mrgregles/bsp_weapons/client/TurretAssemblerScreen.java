package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Plan;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.TurretEngramItem;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.TurretAssemblerActionPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.TurretAssembly;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerMenu;
import com.mrgregles.bsp_weapons.turret.TurretCalculator;
import com.mrgregles.bsp_weapons.turret.TurretFitting;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretPattern;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.turret.TurretValidation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Turret Assembler's screen, the Exploded View (D743 to D749): the turret in the middle, built from its parts' own shapes, a
 * slot for every part round it and a gold line from each to where that part sits. A part under the pointer is tried on the
 * turret, and the figures show what it would gain and lose; a click fits it, and pushes out what it replaces. EVERY PART shows
 * all sixteen parts in any metal, so a turret can be planned from parts nobody has made yet: a planned part is this client's
 * alone, never an item, and BUILD waits until each is really there. Every move of an item is an ordinary click on the
 * container's slots, which the server checks as it does any other.
 */
public class TurretAssemblerScreen extends AbstractContainerScreen<TurretAssemblerMenu> {
    private static final int PANEL = 0xFF1B1C1E, EDGE = 0xFF4A4D51, DEEP = 0xFF0C0D0E, SLOT = 0xFF101112, VIEW = 0xFF2C2E31, DIM = 0xFF3A3D41, MUTED = 0xFFB0B2B4, TEXT = 0xFFF0EEE9, GOLD = 0xFFD0A652,
            GOOD = 0xFF8CCB7E, BAD = 0xFFFF8A6E, FAINT = 0xFF7D8184, BRASS = 0xFF6B5226, ASH = 0xFF54575B, KEY = 0xFF2A2C2F, KEY_EDGE = 0xFF6E7377, GO = 0xFF5B4520, GO_TEXT = 0xFFFFE9BD, VEIL = 0xA0101112;
    private static final int VIEW_X = 34, VIEW_Y = 17, VIEW_W = 172, VIEW_H = 118, CARD_X = 241, CARD_W = 93, LOAD_Y = 137, LOAD_H = 12, SAY_Y = 151, FRAME = TurretAssemblerMenu.FRAME,
            POWER_Y = 4, POWER_H = 9, TAB_Y = 162, TAB_H = 14, TAB_1 = 175, TAB_2 = 254, TAB_W = 76, KEY_Y = 216, KEY_H = 17, OUT_X = 298, OUT_W = 33,
            TILE = 20, TILES_X = 6, TILES_Y = 162, ACROSS = 8, METAL_X = 21, METAL_Y = 205, METAL_PITCH = 22, METAL_SIZE = 18, METALS = 6;
    private static final float SCALE = 3.42f, SIEGE_SCALE = 1.66f;
    /** How far right of the window's middle a Siege turret stands, clear of the two slots at its left. */
    private static final int ASIDE = 12;
    private static final String[] SLOT_NAMES = {"engram", "core", "chassis", "barrel", "second", "feed", "drive", "sensor", "armour", "shield", "out", "third", "lens"};
    /** What a player last planned here and the metal they looked at, kept while they stay in the world. */
    private static final PartSpec[] PLAN = new PartSpec[TurretAssembly.SLOTS];
    private static int planCore, metalAt;

    private final ItemStackHandler items;
    private float turn, tilt, clock;
    private long last = System.nanoTime();
    /** Whether a click has just said something: it stands until the pointer comes to something else. */
    private boolean dirty = true, dragging, settled;

    /** A build with something tried on it, or null; the words that go with it, and what they are about. */
    @Nullable
    private PartSpec[] tried;
    private int triedCore;
    private String triedKey = "", note = "";
    private int noteColour = MUTED;

    // worked out in rebuild(): a tick at a time, and as the pointer moves
    private record Row(String name, String value, int colour) {
    }

    private record Share(ItemStack icon, int width) {
    }

    private final List<Row> rows = new ArrayList<>();
    private final List<Share> load = new ArrayList<>();
    private final List<PartItem> tiles = new ArrayList<>();
    private final List<WeaponMaterial> metals = new ArrayList<>();
    private final Map<ResourceLocation, ItemStack> ingots = new HashMap<>();
    private final ItemStack[] tileIcons = new ItemStack[16], planIcons = new ItemStack[TurretAssembly.SLOTS];
    private final boolean[] tileOwned = new boolean[16];
    private final String[] labels = new String[TurretAssembly.SLOTS];
    private String big = "", bigLabel = "", carry = "", say = "", power = "", tabPack = "", tabEvery = "", takeLabel = "", buildLabel = "", metalName = "";
    private PartSpec[] own = new PartSpec[TurretAssembly.SLOTS];
    private int bigColour = TEXT, sayColour = MUTED, cost;
    private boolean canBuild, canTake, overloaded;
    private ItemStack ghost = ItemStack.EMPTY;
    @Nullable
    private TurretPattern pattern;
    @Nullable
    private TurretSpec shown;

    public TurretAssemblerScreen(TurretAssemblerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.items = menu.blockEntity().items();
        imageWidth = 340;
        imageHeight = 240;
    }

    /** Leaving the world forgets the plan. */
    static void forget() {
        java.util.Arrays.fill(PLAN, null);
        planCore = 0;
        metalAt = 0;
    }

    private static Component words(String tail, Object... args) {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_assembler." + tail, args);
    }

    private static String name(String prefix, ResourceLocation id) {
        return Component.translatable(prefix + "." + id.getNamespace() + "." + id.getPath()).getString();
    }

    private static String name(PartSpec p) {
        return words("part_of", name("material", p.material()), name("item", p.type())).getString();
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < labels.length; i++) labels[i] = Text.cut(font, words("slot." + SLOT_NAMES[i]), 58);
        bigLabel = Text.cut(font, words("damage_a_second"), CARD_W * 2);
        tabPack = Text.cut(font, words("your_pack"), TAB_W - 6);
        tabEvery = Text.cut(font, words("every_part"), TAB_W - 6);
        takeLabel = Text.cut(font, words("take_apart"), TAB_W - 6);
        buildLabel = Text.cut(font, words("build"), TAB_W - 6);
        dirty = true;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        dirty = true;
    }

    @Override
    public void removed() {
        menu.planning = false;
        super.removed();
    }

    // ---- the build

    private boolean working() {
        return menu.blockEntity().working();
    }

    private boolean real(int slot) {
        return !items.getStackInSlot(slot).isEmpty();
    }

    /** Whether a slot is there for this turret. */
    private boolean there(int slot) {
        return !TurretAssembly.siege(slot) || menu.siege() || PLAN[slot] != null;
    }

    /** What is in each slot, a planned part where there is no real one. */
    private PartSpec[] parts() {
        PartSpec[] out = new PartSpec[TurretAssembly.SLOTS];
        for (int s : TurretAssembly.PART_SLOTS) out[s] = real(s) ? PartItem.specOf(items.getStackInSlot(s)) : PLAN[s];
        return out;
    }

    private int core() {
        return real(TurretAssembly.CORE) ? CoreItem.tierOf(items.getStackInSlot(TurretAssembly.CORE)) : planCore;
    }

    private static boolean any(PartSpec[] parts) {
        for (PartSpec p : parts) if (p != null) return true;
        return false;
    }

    private TurretSpec spec(PartSpec[] parts, int core) {
        return new TurretSpec(pattern == null ? new ResourceLocation(BspWeapons.MODID, "unknown") : pattern.id(), Math.max(1, core), TurretFitting.list(parts));
    }

    /** The turret the Engram names, or the first there is while the slot is empty, so a turret can be planned without one. */
    @Nullable
    private TurretPattern pattern() {
        if (items.getStackInSlot(TurretAssembly.ENGRAM).getItem() instanceof TurretEngramItem e) return WeaponData.turret(e.turret());
        return WeaponData.turrets().values().stream().min(Comparator.comparing(p -> p.id().toString())).orElse(null);
    }

    private static String one(double v) {
        return TurretItem.number(v);
    }

    /** Works out every string, picture and number from the slots, the plan and what is being tried. */
    private void rebuild() {
        dirty = false;
        pattern = pattern();
        for (int s : TurretAssembly.PART_SLOTS) if (real(s)) PLAN[s] = null;
        if (real(TurretAssembly.CORE)) planCore = 0;
        own = parts();
        TurretSpec job = menu.blockEntity().job(), out = TurretItem.specOf(items.getStackInSlot(TurretAssembly.OUTPUT));
        boolean busy = working(), stopped = menu.stopped(), has = any(own), rest = busy || !has && out != null;
        if (busy) tried = null;
        TurretSpec mine = spec(own, core()), was = tried != null && has ? mine : null;
        shown = busy ? job : tried != null ? spec(tried, triedCore) : rest ? out : mine;
        figures(TurretCalculator.compute(shown), was == null ? null : TurretCalculator.compute(was));
        // the slots' planned parts and the finished turret to come
        for (int s = 0; s < planIcons.length; s++) planIcons[s] = PLAN[s] == null ? ItemStack.EMPTY : TurretAssemblerRenderer.item(PLAN[s]);
        planIcons[TurretAssembly.CORE] = planCore > 0 ? ModItems.WEAPON_CORE.get().of(planCore) : ItemStack.EMPTY;
        TurretItem item = job == null || menu.blockEntity().takingApart() ? null : ModItems.turret(job.pattern());
        ghost = item == null ? ItemStack.EMPTY : item.of(job);
        // the power
        int stored = menu.energyStored();
        cost = busy || rest && tried == null ? 0 : TurretAssembly.charge(shown.parts().size());
        power = words("fe", grouped(stored)).getString();
        // what can be done, and why not
        String missing = missing();
        Component why = !missing.isEmpty() ? null : TurretAssembly.cannotBuild(items, stored);
        canBuild = !busy && !stopped && missing.isEmpty() && why == null;
        canTake = !busy && !stopped && TurretAssembly.cannotTakeApart(items) == null;
        if (stopped) line(TurretAssembly.cannot("stopped"), BAD);
        else if (busy) line(words(menu.blockEntity().takingApart() ? "taking_apart" : "working", (int) Math.ceil((1 - menu.blockEntity().progress(0)) * menu.blockEntity().ticksTotal() / 20)), MUTED);
        else if (!note.isEmpty()) line(Component.literal(note), noteColour);
        else if (rest) line(words("built"), GOOD);
        else if (has && out != null) line(TurretAssembly.cannot("out_full"), BAD);
        else if (own[TurretAssembly.CHASSIS] == null) line(TurretAssembly.cannot("no_chassis"), MUTED);
        else if (own[TurretAssembly.BARREL] == null && own[TurretAssembly.SECOND] == null) line(TurretAssembly.cannot("no_barrel"), MUTED);
        else if (core() < 1) line(TurretAssembly.cannot("no_core"), MUTED);
        else if (!missing.isEmpty()) {
            List<String> problems = TurretValidation.problems(mine);
            line(problems.isEmpty() ? words("still_to_make", missing) : Component.literal(problems.get(0)), problems.isEmpty() ? MUTED : BAD);
        } else if (why != null) line(why, BAD);
        else line(words("ready", grouped(cost)), GOOD);
        if (menu.planning) every();
    }

    private static String grouped(int n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    private void line(Component text, int colour) {
        say = Text.cut(font, text, 328);
        sayColour = colour;
    }

    /** What the plan still needs made, each part with the metal and the components it takes at the Weapon Fabricator. */
    private String missing() {
        StringBuilder out = new StringBuilder();
        if (planCore > 0) out.append(words("core_of", CoreItem.roman(planCore)).getString());
        for (int s : TurretAssembly.PART_SLOTS) {
            if (PLAN[s] == null) continue;
            PartType type = WeaponData.partType(PLAN[s].type());
            out.append(out.length() == 0 ? "" : ", ").append((type == null || type.extra() == null
                    ? words("part_cost", name("item", PLAN[s].type()), type == null ? 0 : type.cost(), name("material", PLAN[s].material()))
                    : words("part_cost_also", name("item", PLAN[s].type()), type.cost(), name("material", PLAN[s].material()), type.extra().count(), type.extra().name())).getString());
        }
        return out.toString();
    }

    private void figures(TurretSheet s, @Nullable TurretSheet w) {
        big = one(s.damagePerSecond());
        bigColour = w == null ? TEXT : colour(s.damagePerSecond(), w.damagePerSecond(), false);
        rows.clear();
        row("hit", one(s.volley()), s.volley(), w == null ? null : w.volley(), false);
        boolean siege = pattern != null && pattern.barrels() > 2; // a Siege turret's shells are seconds apart, and its beam mines
        if (siege && s.get(Stat.MINING) > 0) row("mining", one(s.get(Stat.MINING) * s.barrels()), s.get(Stat.MINING) * s.barrels(), w == null ? null : w.get(Stat.MINING) * w.barrels(), false);
        else if (siege)
            row("reload", s.barrels() == 0 ? "-" : words("seconds", one(every(s))).getString(), every(s), w == null ? null : every(w), true);
        else row("shots", one(s.get(Stat.FIRE_RATE)), s.get(Stat.FIRE_RATE), w == null ? null : w.get(Stat.FIRE_RATE), false);
        row("reach", words("blocks", one(s.get(Stat.RANGE))).getString(), s.get(Stat.RANGE), w == null ? null : w.get(Stat.RANGE), false);
        row("health", String.valueOf(Math.round(s.get(Stat.HEALTH))), s.get(Stat.HEALTH), w == null ? null : w.get(Stat.HEALTH), false);
        row(s.shieldArc() > 0 && s.shieldArc() < 360 ? "shield_front" : "shield", String.valueOf(Math.round(s.get(Stat.SHIELD))), s.get(Stat.SHIELD), w == null ? null : w.get(Stat.SHIELD), false);
        row("armour", Math.round(s.get(Stat.ARMOUR)) + "%", s.get(Stat.ARMOUR), w == null ? null : w.get(Stat.ARMOUR), false);
        row(s.fullCircle() ? "turns_round" : "turns_front", words("degrees", Math.round(s.get(Stat.TURN_RATE))).getString(), s.get(Stat.TURN_RATE), w == null ? null : w.get(Stat.TURN_RATE), false);
        boolean rounds = s.rounds() > 0;
        boolean same = w != null && (w.rounds() > 0) == rounds; // energy and rounds are not measured against each other
        row(siege && !rounds && s.barrels() > 0 ? "uses_tick" : "uses", s.barrels() == 0 ? "-" : rounds ? words(s.rounds() == 1 ? siege ? "shell" : "round" : siege ? "shells" : "rounds", s.rounds()).getString() : words("fe", grouped(s.energy())).getString(),
                rounds ? s.rounds() : s.energy(), same ? (double) (rounds ? w.rounds() : w.energy()) : null, true);
        // the load: a share of the bar for every part that weighs something
        load.clear();
        int carries = s.carries(), left = VIEW_W - 2;
        overloaded = s.weight() > carries;
        carry = carries > 0 ? s.weight() + "/" + carries : "";
        for (PartSpec p : shown.parts()) {
            PartType type = WeaponData.partType(p.type());
            int weight = type == null || type.turret() == null ? 0 : type.turret().weight();
            if (weight == 0 || left <= 0) continue;
            int wide = Math.min(left, Math.round((VIEW_W - 2) * weight / (float) Math.max(Math.max(1, carries), s.weight())));
            left -= wide;
            load.add(new Share(TurretAssemblerRenderer.item(p), wide));
        }
    }

    /** The seconds between two shots. */
    private static double every(TurretSheet s) {
        return s.get(Stat.FIRE_RATE) > 0 ? 1 / s.get(Stat.FIRE_RATE) : 0;
    }

    private void row(String key, String value, double now, @Nullable Double was, boolean lowerIsBetter) {
        rows.add(new Row(Text.cut(font, words("row." + key), 100), value, was == null ? TEXT : colour(now, was, lowerIsBetter)));
    }

    private static int colour(double now, double was, boolean lowerIsBetter) {
        return Math.abs(now - was) < 0.05 ? TEXT : now > was != lowerIsBetter ? GOOD : BAD;
    }

    /** The EVERY PART tray: each of this turret's sixteen in the chosen metal, and which of them the player has. */
    private void every() {
        tiles.clear();
        for (var p : ModItems.PARTS) {
            PartType type = p.get().kind().turret() ? WeaponData.partType(p.get().typeId()) : null;
            if (type != null && pattern != null && (type.classes().isEmpty() || type.classes().contains(pattern.id())) && tiles.size() < tileIcons.length) tiles.add(p.get());
        }
        metals.clear();
        metals.addAll(Plan.materialsFor(PartKind.CHASSIS));
        metalAt = Mth.clamp(metalAt, 0, Math.max(0, metals.size() - 1));
        if (metals.isEmpty()) return;
        WeaponMaterial metal = metals.get(metalAt);
        metalName = Text.cut(font, words("metal", name("material", metal.id()).toUpperCase(Locale.ROOT), metal.band()), 322);
        for (int i = 0; i < tiles.size(); i++) {
            int own = owned(tiles.get(i).typeId(), metal.id());
            tileOwned[i] = own >= 0;
            tileIcons[i] = own >= 0 ? menu.slots.get(own).getItem().copyWithCount(1) : tiles.get(i).of(metal.id(), Rarity.NORMAL);
        }
    }

    /** The pack's slot with this part in this metal, its best roll first, or -1. */
    private int owned(ResourceLocation type, ResourceLocation metal) {
        int best = -1, roll = -1;
        for (int i = TurretAssembly.SLOTS; i < menu.slots.size(); i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            PartSpec p = PartItem.specOf(stack);
            if (p == null || !p.type().equals(type) || !p.material().equals(metal) || p.rarity().ordinal() <= roll || com.mrgregles.bsp_weapons.compat.BspCore.isKit(stack)) continue;
            best = i;
            roll = p.rarity().ordinal();
        }
        return best;
    }

    private int ownedCore(int tier) {
        for (int i = TurretAssembly.SLOTS; i < menu.slots.size(); i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            if (stack.getItem() instanceof CoreItem && CoreItem.tierOf(stack) == tier && !com.mrgregles.bsp_weapons.compat.BspCore.isKit(stack)) return i;
        }
        return -1;
    }

    // ---- moving things, always by the container's own clicks

    private void click(int slot, int button, ClickType type) {
        if (minecraft != null && minecraft.gameMode != null && minecraft.player != null) minecraft.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, minecraft.player);
    }

    /** Takes what is in a slot off into the pack; false when the pack has no room for it. */
    private boolean off(int slot) {
        if (slot != TurretAssembly.CORE) PLAN[slot] = null;
        else planCore = 0;
        if (!real(slot)) return true;
        click(slot, 0, ClickType.QUICK_MOVE);
        if (!real(slot)) return true;
        tell(words("pack_full").getString(), BAD);
        return false;
    }

    /** One of a stack in the pack into an empty slot of the machine. */
    private boolean put(int from, int slot) {
        click(from, 0, ClickType.PICKUP);
        click(slot, 1, ClickType.PICKUP);
        if (!menu.getCarried().isEmpty()) click(from, 0, ClickType.PICKUP);
        return real(slot);
    }

    private void tell(String text, int colour) {
        note = text;
        noteColour = colour;
        tried = null;
        settled = dirty = true;
    }

    /** Fits a part from the pack's slot {@code from}, or plans it when that is -1. */
    private void fit(PartSpec part, int from) {
        PartSpec[] now = parts();
        TurretFitting.Result r = pattern == null ? null : TurretFitting.fit(pattern, now, part);
        if (r == null) return;
        if (r.why() != null) {
            tell(r.why(), BAD);
            return;
        }
        for (int s : TurretAssembly.PART_SLOTS) if (now[s] != null && r.parts()[s] != now[s] && !off(s)) return;
        if (from < 0) PLAN[r.slot()] = part;
        else if (!put(from, r.slot())) {
            tell(words("not_here").getString(), BAD);
            return;
        }
        tell(words(from < 0 ? "planned" : "fitted", name(part)).getString(), MUTED);
    }

    private void fitCore(int from, int tier) {
        if (!off(TurretAssembly.CORE)) return;
        if (from < 0) planCore = tier;
        else if (!put(from, TurretAssembly.CORE)) {
            tell(words("not_here").getString(), BAD);
            return;
        }
        tell(words(from < 0 ? "planned" : "fitted", words("core_of", CoreItem.roman(tier))).getString(), MUTED);
    }

    /** Takes a part off; the last barrel moves over to its place, so none is left on its own. */
    private void takeOff(int slot) {
        PartSpec part = parts()[slot];
        if (part == null || !off(slot)) return;
        int last = -1;
        boolean after = false;
        for (int s : new int[]{TurretAssembly.BARREL, TurretAssembly.SECOND, TurretAssembly.THIRD}) {
            PartSpec p = after ? parts()[s] : null;
            if (p != null && p.kind() == PartKind.TURRET_BARREL) last = s;
            after |= s == slot;
        }
        if (last >= 0 && real(last)) {
            click(last, 0, ClickType.PICKUP);
            click(slot, 0, ClickType.PICKUP);
        } else if (last >= 0) {
            PLAN[slot] = PLAN[last];
            PLAN[last] = null;
        }
        tell(words("taken_off", name(part)).getString(), MUTED);
    }

    /** Between the player's own things and every part there is; coming back, whatever of the plan is in the pack by then is fitted. */
    private void show(boolean every) {
        menu.planning = every;
        tried = null;
        triedKey = note = "";
        if (!every && !working() && menu.getCarried().isEmpty()) {
            for (int s : TurretAssembly.PART_SLOTS) {
                int from = PLAN[s] == null || real(s) ? -1 : owned(PLAN[s].type(), PLAN[s].material());
                if (from >= 0 && put(from, s)) PLAN[s] = null;
            }
            int from = planCore == 0 || real(TurretAssembly.CORE) ? -1 : ownedCore(planCore);
            if (from >= 0 && put(from, TurretAssembly.CORE)) planCore = 0;
        }
        dirty = true;
    }

    // ---- what is under the pointer

    private boolean over(double mouseX, double mouseY, int x, int y, int w, int h) {
        double mx = mouseX - leftPos, my = mouseY - topPos;
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private int tileAt(double mouseX, double mouseY) {
        if (!menu.planning || metals.isEmpty()) return -1;
        for (int i = 0; i < tiles.size(); i++) if (over(mouseX, mouseY, TILES_X + i % ACROSS * TILE, TILES_Y + i / ACROSS * TILE, TILE, TILE)) return i;
        return -1;
    }

    /** The first metal on the strip: the chosen one stands in the middle where it can. */
    private int metalFrom() {
        return Mth.clamp(metalAt - METALS / 2 + 1, 0, Math.max(0, metals.size() - METALS));
    }

    private int machineSlotAt(double mouseX, double mouseY) {
        for (int s = 0; s < TurretAssembly.SLOTS; s++) if (s != TurretAssembly.OUTPUT && there(s) && over(mouseX, mouseY, TurretAssemblerMenu.SLOT_XY[s][0], TurretAssemblerMenu.SLOT_XY[s][1], FRAME, FRAME)) return s;
        return over(mouseX, mouseY, OUT_X, TurretAssemblerMenu.SLOT_XY[TurretAssembly.OUTPUT][1], OUT_W, FRAME) ? TurretAssembly.OUTPUT : -1;
    }

    /** Tries what the pointer is on, once for each thing it comes to. */
    private void hover(double mouseX, double mouseY) {
        String key = "";
        PartSpec part = null;
        int tier = 0;
        if (!working() && menu.getCarried().isEmpty() && !dragging) {
            int tile = tileAt(mouseX, mouseY);
            Slot slot = getSlotUnderMouse();
            ItemStack stack = tile >= 0 && tileIcons[tile] != null ? tileIcons[tile] : slot != null && slot.index >= TurretAssembly.SLOTS ? slot.getItem() : ItemStack.EMPTY;
            part = PartItem.specOf(stack);
            if (part != null && !part.kind().turret()) part = null;
            if (stack.getItem() instanceof CoreItem) tier = CoreItem.tierOf(stack);
            if (part != null || tier > 0) key = (tile >= 0 ? "t" + tile : "s" + slot.index) + "/" + part + "/" + tier;
        }
        if (over(mouseX, mouseY, CARD_X, POWER_Y, CARD_W, POWER_H)) key = "power";
        if (settled) {
            settled = false;
            triedKey = key;
            return;
        }
        if (key.equals(triedKey)) return;
        triedKey = key;
        tried = null;
        note = "";
        dirty = true;
        if (key.equals("power")) {
            note = words("power", grouped(menu.energyStored()), grouped(menu.energyCapacity())).getString();
            noteColour = MUTED;
        } else if (tier > 0) {
            tried = parts();
            triedCore = tier;
        } else if (part != null && pattern != null) {
            TurretFitting.Result r = TurretFitting.fit(pattern, parts(), part);
            tried = r.parts();
            triedCore = core();
            note = r.why() == null ? name(part) : r.why();
            noteColour = r.why() == null ? MUTED : BAD;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (dirty) rebuild();
        if (over(mouseX, mouseY, TAB_1, TAB_Y, TAB_W, TAB_H) || over(mouseX, mouseY, TAB_2, TAB_Y, TAB_W, TAB_H)) {
            show(over(mouseX, mouseY, TAB_2, TAB_Y, TAB_W, TAB_H));
            return true;
        }
        if (over(mouseX, mouseY, TAB_2, KEY_Y, TAB_W, KEY_H)) return act(canBuild, TurretAssembly.OP_BUILD);
        if (over(mouseX, mouseY, TAB_1, KEY_Y, TAB_W, KEY_H)) return act(canTake, TurretAssembly.OP_TAKE_APART);
        dragging = button == 0 && over(mouseX, mouseY, VIEW_X, VIEW_Y, VIEW_W, VIEW_H);
        if (dragging) return true;
        if (menu.planning && !metals.isEmpty()) {
            int tile = tileAt(mouseX, mouseY);
            if (tile >= 0) {
                PartSpec part = PartItem.specOf(tileIcons[tile]);
                if (!working() && part != null && menu.getCarried().isEmpty()) fit(part, owned(part.type(), part.material()));
                return true;
            }
            for (int i = 0; i < METALS && metalFrom() + i < metals.size(); i++) if (over(mouseX, mouseY, METAL_X + i * METAL_PITCH, METAL_Y, METAL_SIZE, METAL_SIZE)) return metal(metalFrom() + i);
            if (over(mouseX, mouseY, TILES_X, METAL_Y, METAL_X - TILES_X, METAL_SIZE)) return metal(metalAt - 1);
            if (over(mouseX, mouseY, METAL_X + METALS * METAL_PITCH - 4, METAL_Y, 15, METAL_SIZE)) return metal(metalAt + 1);
        }
        if (button == 0 && !hasShiftDown() && menu.getCarried().isEmpty() && !working() && ours(mouseX, mouseY)) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** A plain click with an empty hand on something of a turret's: it is fitted or taken off at once. */
    private boolean ours(double mouseX, double mouseY) {
        int at = machineSlotAt(mouseX, mouseY);
        if (at >= 0 && TurretAssembly.partSlot(at)) {
            takeOff(at);
            return true;
        }
        if (at == TurretAssembly.CORE) {
            if (menu.planning) {
                int next = core() % com.mrgregles.bsp_weapons.WeaponsConfig.tiers() + 1;
                fitCore(real(TurretAssembly.CORE) && CoreItem.tierOf(items.getStackInSlot(at)) == next ? -1 : ownedCore(next), next);
            } else if (core() > 0 && off(at)) dirty = true;
            return true;
        }
        if (at >= 0) {
            off(at);
            return true;
        }
        Slot slot = getSlotUnderMouse();
        if (slot == null || slot.index < TurretAssembly.SLOTS) return false;
        ItemStack stack = slot.getItem();
        PartSpec part = PartItem.specOf(stack);
        if (part != null && part.kind().turret()) fit(part, slot.index);
        else if (stack.getItem() instanceof CoreItem) fitCore(slot.index, CoreItem.tierOf(stack));
        else if (stack.getItem() instanceof TurretItem || stack.getItem() instanceof TurretEngramItem) {
            click(slot.index, 0, ClickType.QUICK_MOVE);
            dirty = true;
        } else return false;
        return true;
    }

    private boolean metal(int to) {
        metalAt = Mth.clamp(to, 0, Math.max(0, metals.size() - 1));
        triedKey = "?"; // the same tile is another part
        dirty = true;
        return true;
    }

    private boolean act(boolean can, int action) {
        if (!can) return true;
        if (action == TurretAssembly.OP_TAKE_APART) forgetPlan();
        note = "";
        tried = null;
        WeaponsNetwork.CHANNEL.sendToServer(new TurretAssemblerActionPacket(menu.pos(), action));
        return true;
    }

    private static void forgetPlan() {
        java.util.Arrays.fill(PLAN, null);
        planCore = 0;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!dragging) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        turn -= (float) dragX * 0.024f;
        tilt = Mth.clamp(tilt + (float) dragY * 0.016f, -0.25f, 1);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (menu.planning && over(mouseX, mouseY, TILES_X, TILES_Y, TILE * ACROSS, KEY_Y + KEY_H - TILES_Y)) return metal(metalAt + (delta > 0 ? -1 : 1));
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        hover(mouseX, mouseY);
        if (dirty) rebuild();
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
        if (!menu.getCarried().isEmpty()) return;
        int tile = tileAt(mouseX, mouseY), at = machineSlotAt(mouseX, mouseY);
        if (tile >= 0) g.renderTooltip(font, tileIcons[tile], mouseX, mouseY);
        else if (at >= 0 && !real(at) && !planIcons[at].isEmpty()) g.renderTooltip(font, planIcons[at], mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        bevel(g, x, y, imageWidth, imageHeight, EDGE, DEEP);
        g.drawString(font, title, x + 6, y + 5, GOLD, false);
        gauge(g, x + CARD_X, y + POWER_Y);
        view(g, x, y);
        // the figures
        g.pose().pushPose();
        g.pose().translate(x + CARD_X, y + VIEW_Y, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, big, 0, 0, bigColour, false);
        g.pose().popPose();
        small(g, bigLabel, x + CARD_X, y + VIEW_Y + 18, MUTED);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int ry = y + 49 + i * 12;
            small(g, r.name, x + CARD_X, ry + 2, MUTED);
            g.drawString(font, r.value, x + CARD_X + CARD_W - font.width(r.value), ry, r.colour, false);
        }
        // the load the chassis carries
        int lx = x + VIEW_X, ly = y + LOAD_Y;
        g.fill(lx, ly, lx + VIEW_W, ly + LOAD_H, overloaded ? BAD : DIM);
        g.fill(lx + 1, ly + 1, lx + VIEW_W - 1, ly + LOAD_H - 1, DEEP);
        for (int i = 0, sx = lx + 1; i < load.size(); i++) {
            Share s = load.get(i);
            g.fill(sx, ly + 1, sx + s.width - 1, ly + LOAD_H - 1, i % 2 == 0 ? BRASS : ASH);
            if (s.width >= 13) icon(g, s.icon, sx + (s.width - 1) / 2f - 5, ly + 1, 10 / 16f);
            sx += s.width;
        }
        small(g, carry, x + 19 - font.width(carry) / 4, ly + 4, overloaded ? BAD : MUTED);
        g.drawString(font, say, x + 6, y + SAY_Y, sayColour, false);
        // the slots
        boolean hold = working();
        for (int s = 0; s < TurretAssembly.SLOTS; s++) {
            if (!there(s)) continue;
            boolean out = s == TurretAssembly.OUTPUT;
            int sx = x + (out ? OUT_X : TurretAssemblerMenu.SLOT_XY[s][0]), sy = y + TurretAssemblerMenu.SLOT_XY[s][1], w = out ? OUT_W : FRAME;
            boolean hit = machineSlotAt(mouseX, mouseY) == s, tries = tried != null && TurretAssembly.partSlot(s) && !java.util.Objects.equals(tried[s], own[s]);
            slot(g, sx, sy, w, FRAME, hit || tries || out);
            if (!real(s) && !planIcons[s].isEmpty()) planned(g, planIcons[s], sx, sy, w, FRAME);
            if (out && hold && !real(s) && !ghost.isEmpty()) {
                g.renderItem(ghost, x + TurretAssemblerMenu.SLOT_XY[s][0] + 4, sy + 4);
                veil(g, sx + 1, sy + 1, w - 2, FRAME - 2);
            }
            small(g, labels[s], sx + w / 2 - font.width(labels[s]) / 4, sy + FRAME + 1, MUTED);
        }
        g.fill(x + 236, y + 191, x + 288, y + 193, FAINT); // from the Core to OUT
        for (int i = 0; i < 5; i++) g.fill(x + 288 + i, y + 188 + i, x + 289 + i, y + 196 - i, FAINT);
        if (menu.planning) everyPart(g, x, y, mouseX, mouseY);
        else for (int i = 0; i < 36; i++) slot(g, x + TurretAssemblerMenu.INVENTORY_X + i % 9 * 18, y + (i < 27 ? TurretAssemblerMenu.INVENTORY_Y + i / 9 * 18 : TurretAssemblerMenu.HOTBAR_Y), 18, 18, false);
        // the tabs and the keys
        tab(g, x + TAB_1, y + TAB_Y, tabPack, !menu.planning);
        tab(g, x + TAB_2, y + TAB_Y, tabEvery, menu.planning);
        key(g, x + TAB_1, y + KEY_Y, takeLabel, canTake, false, over(mouseX, mouseY, TAB_1, KEY_Y, TAB_W, KEY_H));
        key(g, x + TAB_2, y + KEY_Y, buildLabel, canBuild, true, over(mouseX, mouseY, TAB_2, KEY_Y, TAB_W, KEY_H));
    }

    /** The store, its gold end what this build takes; all of it dull red while there is too little. */
    private void gauge(GuiGraphics g, int x, int y) {
        int stored = menu.energyStored(), most = Math.max(1, menu.energyCapacity()), wide = CARD_W - 2;
        boolean low = cost > stored;
        g.fill(x, y, x + CARD_W, y + POWER_H, DIM);
        g.fill(x + 1, y + 1, x + 1 + wide, y + POWER_H - 1, DEEP);
        int full = (int) ((long) wide * Math.min(stored, most) / most), part = low ? 0 : Math.min(full, (int) Math.ceil((double) wide * cost / most));
        g.fill(x + 1, y + 1, x + 1 + full, y + POWER_H - 1, low ? 0xFF6E3A30 : 0xFF3E5660);
        g.fill(x + 1 + full - part, y + 1, x + 1 + full, y + POWER_H - 1, 0xFF9A7434);
        small(g, power, x + CARD_W / 2 - font.width(power) / 4, y + 3, TEXT);
    }

    /** The turret in its window, and the gold lines from the slots to their parts. */
    private void view(GuiGraphics g, int x, int y) {
        long nano = System.nanoTime();
        float dt = Math.min(0.1f, (nano - last) / 1e9f);
        last = nano;
        if (!menu.stopped()) clock += dt;
        int vx = x + VIEW_X, vy = y + VIEW_Y;
        g.fillGradient(vx, vy, vx + VIEW_W, vy + VIEW_H, 0xFF43474A, VIEW);
        bevel(g, vx, vy, VIEW_W, VIEW_H, DEEP, EDGE);
        TurretSpec spec = shown;
        if (spec == null) return;
        float round = 0.55f + Mth.sin(clock * 0.35f) * 0.22f + turn, high = 0.3f + tilt;
        double sway = Math.sin(clock * 0.5) * 0.12;
        boolean siege = TurretLook.siege(spec);
        float scale = siege ? SIEGE_SCALE : SCALE, middle = siege ? -14 : -11, cx = vx + VIEW_W / 2f + (pattern != null && pattern.barrels() > 2 ? ASIDE : 0), cy = vy + VIEW_H / 2f;
        PoseStack pose = g.pose();
        g.flush();
        g.enableScissor(vx + 1, vy + 1, vx + VIEW_W - 1, vy + VIEW_H - 1);
        pose.pushPose();
        pose.translate(cx, cy, 150);
        pose.mulPoseMatrix(new Matrix4f().scaling(1, -1, 1)); // the screen's y runs down, a model's up: as the game does for an item in a slot
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.XP.rotation(high));
        pose.mulPose(Axis.YP.rotation(-round));
        pose.translate(0, middle, 0);
        Lighting.setupFor3DItems();
        TurretShapes.Brush brush = new TurretShapes.Brush(pose.last(), LightTexture.FULL_BRIGHT, false);
        ItemStack chassis = TurretAssemblerRenderer.item(spec.part(PartKind.CHASSIS));
        int glow = chassis.isEmpty() ? 0x9FC4D2 : PartItem.glowOf(chassis);
        brush.metalColour = chassis.isEmpty() ? 0xB8B8B8 : PartItem.colourOf(chassis);
        brush.cellColour = TurretAssemblerRenderer.mix(0x1B2226, glow, 0.86f + 0.14f * Mth.sin(clock * 3.2f));
        var solid = g.bufferSource().getBuffer(RenderType.solid());
        TurretLook.compose(spec, sway, 0, clock * 0.5, false, true, (shape, at) -> brush.draw(solid, shape, at));
        g.flush();
        if (spec.part(PartKind.SHIELD) != null && !chassis.isEmpty()) {
            TurretAssemblerRenderer.shield(brush, g.bufferSource().getBuffer(Sheets.translucentCullBlockSheet()), spec, sway, 0, clock, new Matrix4f());
            g.flush();
        }
        pose.popPose();
        g.disableScissor();
        // the lines, over the turret
        if (chassis.isEmpty() || working()) return;
        PartSpec[] fitted = tried != null ? tried : own;
        Matrix4f to = new Matrix4f().translate(cx, cy, 0).scale(scale, -scale, 1).rotateX(high).rotateY(-round).translate(0, middle, 0);
        pose.pushPose();
        pose.translate(0, 0, 260);
        for (int s : TurretAssembly.PART_SLOTS) {
            if (fitted[s] == null) continue;
            Vector3f end = to.transformPosition(TurretLook.anchor(spec, s, sway));
            int[] at = TurretAssemblerMenu.SLOT_XY[s];
            boolean left = at[0] < VIEW_X + VIEW_W / 2;
            float sy = y + at[1] + FRAME / 2f + (siege && left ? at[0] < VIEW_X ? -5 : 5 : 0), turnX = left ? Math.max(vx, x + at[0] + FRAME) + 6 : vx + VIEW_W - 6;
            line(g, left ? x + at[0] + FRAME : x + at[0], sy, turnX, sy);
            line(g, turnX, sy, end.x, end.y);
            g.fill(Math.round(end.x) - 1, Math.round(end.y) - 1, Math.round(end.x) + 2, Math.round(end.y) + 2, GOLD);
        }
        pose.popPose();
    }

    private static void line(GuiGraphics g, float x0, float y0, float x1, float y1) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x0, y0, 0);
        pose.mulPose(Axis.ZP.rotation((float) Math.atan2(y1 - y0, x1 - x0)));
        pose.scale((float) Math.hypot(x1 - x0, y1 - y0), 1, 1);
        g.fill(0, 0, 1, 1, GOLD);
        pose.popPose();
    }

    private void everyPart(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        if (metals.isEmpty()) return;
        int hit = tileAt(mouseX, mouseY);
        for (int i = 0; i < tiles.size(); i++) {
            int tx = x + TILES_X + i % ACROSS * TILE, ty = y + TILES_Y + i / ACROSS * TILE;
            slot(g, tx, ty, TILE, TILE, i == hit);
            if (tileIcons[i] == null) continue;
            if (tileOwned[i]) g.renderItem(tileIcons[i], tx + 2, ty + 2);
            else planned(g, tileIcons[i], tx, ty, TILE, TILE);
        }
        int from = metalFrom();
        for (int i = 0; i < METALS && from + i < metals.size(); i++) {
            WeaponMaterial m = metals.get(from + i);
            int mx = x + METAL_X + i * METAL_PITCH, my = y + METAL_Y;
            slot(g, mx, my, METAL_SIZE, METAL_SIZE, from + i == metalAt || over(mouseX, mouseY, METAL_X + i * METAL_PITCH, METAL_Y, METAL_SIZE, METAL_SIZE));
            ItemStack ingot = ingots.computeIfAbsent(m.id(), id -> ingot(m));
            if (ingot.isEmpty()) g.fill(mx + 3, my + 5, mx + METAL_SIZE - 3, my + METAL_SIZE - 5, 0xFF000000 | m.colour());
            else g.renderItem(ingot, mx + 1, my + 1);
        }
        g.drawString(font, "<", x + TILES_X + 3, y + METAL_Y + 5, metalAt > 0 ? GOLD : FAINT, false);
        g.drawString(font, ">", x + METAL_X + METALS * METAL_PITCH, y + METAL_Y + 5, metalAt < metals.size() - 1 ? GOLD : FAINT, false);
        small(g, metalName, x + TILES_X + TILE * ACROSS / 2 - font.width(metalName) / 4, y + METAL_Y + METAL_SIZE + 4, MUTED);
    }

    /** The ingot or gem a metal is made from, for its picture. */
    private static ItemStack ingot(WeaponMaterial m) {
        var tags = ForgeRegistries.ITEMS.tags();
        return tags == null ? ItemStack.EMPTY : tags.getTag(ItemTags.create(m.tag())).stream().findFirst().map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    /** A part that is planned and not there: dulled, in a dashed frame. */
    private static void planned(GuiGraphics g, ItemStack icon, int x, int y, int w, int h) {
        g.renderItem(icon, x + (w - 16) / 2, y + (h - 16) / 2);
        veil(g, x + 1, y + 1, w - 2, h - 2);
        for (int i = 1; i < w - 2; i += 4) {
            g.fill(x + i, y, x + i + 2, y + 1, GOLD);
            g.fill(x + i, y + h - 1, x + i + 2, y + h, GOLD);
        }
        for (int i = 1; i < h - 2; i += 4) {
            g.fill(x, y + i, x + 1, y + i + 2, GOLD);
            g.fill(x + w - 1, y + i, x + w, y + i + 2, GOLD);
        }
    }

    private static void veil(GuiGraphics g, int x, int y, int w, int h) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 200); // over the item, which is drawn deep
        g.fill(x, y, x + w, y + h, VEIL);
        g.pose().popPose();
    }

    private static void icon(GuiGraphics g, ItemStack stack, float x, float y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, scale);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    private static void slot(GuiGraphics g, int x, int y, int w, int h, boolean on) {
        g.fill(x, y, x + w, y + h, SLOT);
        if (on) WeaponAssemblerScreen.frame(g, x, y, w, h, GOLD);
        else bevel(g, x, y, w, h, 0xFF060607, EDGE);
    }

    private static void bevel(GuiGraphics g, int x, int y, int w, int h, int light, int dark) {
        g.fill(x, y, x + w, y + 1, light);
        g.fill(x, y, x + 1, y + h, light);
        g.fill(x, y + h - 1, x + w, y + h, dark);
        g.fill(x + w - 1, y, x + w, y + h, dark);
    }

    private void tab(GuiGraphics g, int x, int y, String label, boolean on) {
        g.fill(x, y, x + TAB_W, y + TAB_H, on ? KEY : 0xFF222426);
        WeaponAssemblerScreen.frame(g, x, y, TAB_W, TAB_H, on ? GOLD : DEEP);
        g.drawString(font, label, x + (TAB_W - font.width(label)) / 2, y + 3, on ? GOLD : MUTED, false);
    }

    private void key(GuiGraphics g, int x, int y, String label, boolean live, boolean go, boolean hover) {
        g.fill(x, y, x + TAB_W, y + KEY_H, !live ? 0xFF222426 : go ? hover ? 0xFF6E5427 : GO : hover ? 0xFF383B3F : KEY);
        bevel(g, x, y, TAB_W, KEY_H, !live ? DIM : go ? GOLD : KEY_EDGE, DEEP);
        g.drawString(font, label, x + (TAB_W - font.width(label)) / 2, y + 5, !live ? FAINT : go ? GO_TEXT : TEXT, false);
    }

    private void small(GuiGraphics g, String text, int x, int y, int colour) {
        if (text.isEmpty()) return;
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
