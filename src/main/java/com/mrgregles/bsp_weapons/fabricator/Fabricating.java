package com.mrgregles.bsp_weapons.fabricator;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.item.BlankEngramItem;
import com.mrgregles.bsp_weapons.item.CatalystItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.FabricatorEngramItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem;
import com.mrgregles.bsp_weapons.parts.Augment;
import com.mrgregles.bsp_weapons.parts.Catalyst;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Rolls;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModRecipes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.Tags;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The Weapon Fabricator's rules on an inventory, a charge and a {@link Fabrication} (D99 to D104, D112 to D122; R27 to R30),
 * with no block, player or screen, so GameTests run them as they are. Slots: 0 MATERIAL (the ingots or gems, or a Rocket Casing), 1 ROLL (an
 * optional catalyst for a part's or chip's roll), 2 the second slot (the Blank Engram on the ENGRAM tab, otherwise a job's
 * second ingredient, or the Power Cell or Plasma Battery its plasma is taken from, D667: the screen labels it after the job, D113), 3 OUT, 4 CARD (a Job Card, blank or written, by hand only:
 * D652, R2). A job spends its inputs and charge when it starts
 * and rolls then (D119); the product waits in the {@link Fabrication} for the config's ticks and then goes to OUT.
 */
public final class Fabricating {
    public static final int MATERIAL = 0, ROLL = 1, EXTRA = 2, OUT = 3, CARD = 4, SLOTS = 5;

    private Fabricating() {
    }

    // ---- the catalogue -------------------------------------------------------------------------------------------------------------

    /**
     * Every job this server can make, in catalogue order: the part types that are items, the chips of the available augments
     * with ingredients, then the fabricating recipes whose needs and result exist here (D122), engrams first.
     */
    public static List<Job> catalogue(Level level) {
        List<Job> jobs = new ArrayList<>();
        for (String[] t : ModItems.PART_TYPES) {
            ResourceLocation id = new ResourceLocation(BspWeapons.MODID, t[0]);
            if (offered(Job.part(id), level)) jobs.add(Job.part(id));
        }
        WeaponData.augments().values().stream()
                .filter(a -> offered(Job.chip(a.id()), level))
                .sorted(Comparator.comparing(a -> a.id().toString()))
                .forEach(a -> jobs.add(Job.chip(a.id())));
        List<FabricatingRecipe> recipes = new ArrayList<>(level.getRecipeManager().getAllRecipesFor(ModRecipes.FABRICATING.get()));
        recipes.sort(Comparator.comparing((FabricatingRecipe r) -> tabOf(r).ordinal()).thenComparing(r -> kindOrder(r.kind())).thenComparing(r -> r.id().toString()));
        for (FabricatingRecipe r : recipes) if (r.obtainable()) jobs.add(Job.recipe(r.id()));
        return jobs;
    }

    /** Whether this server can make the job, that is whether it is in the {@link #catalogue}, without building it. */
    public static boolean offered(@Nullable Job job, Level level) {
        if (job == null) return false;
        return switch (job.kind()) {
            case PART -> {
                PartType type = WeaponData.partType(job.id());
                yield type != null && ModItems.part(job.id()) != null && (type.extra() == null || type.extra().obtainable());
            }
            case CHIP -> {
                Augment a = WeaponData.augment(job.id());
                yield a != null && a.available() && !a.ingredients().isEmpty() && a.ingredients().stream().allMatch(Need::obtainable);
            }
            case RECIPE -> {
                FabricatingRecipe r = recipe(level, job.id());
                yield r != null && r.obtainable();
            }
        };
    }

    /** The jobs of one tab, in catalogue order. */
    public static List<Job> catalogue(Level level, Job.Tab tab) {
        List<Job> out = new ArrayList<>();
        for (Job j : catalogue(level)) if (tabOf(j, level) == tab) out.add(j);
        return out;
    }

    public static Job.Tab tabOf(Job job, Level level) {
        return switch (job.kind()) {
            case PART -> Job.Tab.PARTS;
            case CHIP -> Job.Tab.CHIPS;
            case RECIPE -> {
                FabricatingRecipe r = recipe(level, job.id());
                yield r == null ? Job.Tab.MORE : tabOf(r);
            }
        };
    }

    static Job.Tab tabOf(FabricatingRecipe r) {
        return FabricatingRecipe.ENGRAM.equals(r.kind()) ? Job.Tab.ENGRAM : Job.Tab.MORE;
    }

    private static int kindOrder(String kind) {
        return switch (kind) {
            case FabricatingRecipe.ENGRAM -> 0;
            case FabricatingRecipe.CORE -> 1;
            case FabricatingRecipe.CATALYST -> 2;
            case FabricatingRecipe.ROUND -> 3;
            default -> 4;
        };
    }

    /** The fabricating recipe with this id, or null. */
    @Nullable
    public static FabricatingRecipe recipe(Level level, ResourceLocation id) {
        Optional<? extends Recipe<?>> r = level.getRecipeManager().byKey(id);
        return r.isPresent() && r.get() instanceof FabricatingRecipe f ? f : null;
    }

    // ---- what the slots take and what a job needs ------------------------------------------------------------------------------------

    /** What MATERIAL takes besides ingots and gems, and the second slot besides dusts, ingots, gems and the Blank Engram: the items recipes name there, a Rocket Casing and Blast Powder (D557), and for the second slot BSP-Core's metals, which {@code forge:ingots} does not hold. */
    public static final TagKey<net.minecraft.world.item.Item> MATERIALS = TagKey.create(Registries.ITEM, new ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "fabricator_materials")),
            EXTRAS = TagKey.create(Registries.ITEM, new ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "fabricator_extras"));

    /** What each slot takes: ingots, gems, the {@link #MATERIALS} tag and every weapon material; a catalyst or a job's Engram (D477); a second ingredient (dust, ingot, gem, Blank Engram or the {@link #EXTRAS} tag) or a cell or battery of plasma (D667); nothing (OUT is taken from). */
    public static boolean fits(int slot, ItemStack stack) {
        if (BspCore.isKit(stack)) return false; // D693
        return switch (slot) {
            case MATERIAL -> stack.is(Tags.Items.INGOTS) || stack.is(Tags.Items.GEMS) || stack.is(MATERIALS) || materialOf(stack) != null; // many mods' ingots are in their own forge:ingots/ tag alone
            case ROLL -> stack.getItem() instanceof CatalystItem || stack.getItem() instanceof FabricatorEngramItem;
            case EXTRA -> stack.is(Tags.Items.DUSTS) || stack.is(Tags.Items.INGOTS) || stack.is(Tags.Items.GEMS) || stack.getItem() instanceof BlankEngramItem || stack.is(EXTRAS) || BspCore.holdsPlasma(stack);
            case CARD -> com.mrgregles.bsp_weapons.item.JobCardItem.isCard(stack);
            default -> false;
        };
    }

    /** The material a stack of ingots or gems stands for (D34: by tag), or null when no material claims it. */
    @Nullable
    public static WeaponMaterial materialOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        WeaponMaterial found = null;
        for (WeaponMaterial m : WeaponData.materials().values()) {
            if (stack.is(TagKey.create(Registries.ITEM, m.tag())) && (found == null || m.id().compareTo(found.id()) < 0)) found = m;
        }
        return found;
    }

    /** The materials a part of this kind may be made of that exist on this server (D35, D122), by id: what the needs line cycles through (R28). */
    public static List<WeaponMaterial> materialsFor(PartKind kind) {
        List<WeaponMaterial> out = new ArrayList<>();
        for (WeaponMaterial m : WeaponData.materials().values()) {
            if (m.allows(kind) && new Need(m.tag(), true, 1).obtainable()) out.add(m);
        }
        out.sort(Comparator.comparing(m -> m.id().toString()));
        return out;
    }

    /** What the MATERIAL slot must hold for a job, or null for a part (any allowed material, {@link PartType#cost()} of it). */
    @Nullable
    public static Need materialNeed(Job job, Level level) {
        return switch (job.kind()) {
            case PART -> null;
            case CHIP -> {
                Augment a = WeaponData.augment(job.id());
                yield a == null || a.ingredients().isEmpty() ? null : a.ingredients().get(0);
            }
            case RECIPE -> {
                FabricatingRecipe r = recipe(level, job.id());
                yield r == null ? null : r.material();
            }
        };
    }

    /** What the second slot must hold for a job, or null when the job takes nothing there. */
    @Nullable
    public static Need extraNeed(Job job, Level level) {
        return switch (job.kind()) {
            case PART -> {
                PartType type = WeaponData.partType(job.id());
                yield type == null ? null : type.extra();
            }
            case CHIP -> {
                Augment a = WeaponData.augment(job.id());
                yield a == null || a.ingredients().size() < 2 ? null : a.ingredients().get(1);
            }
            case RECIPE -> {
                FabricatingRecipe r = recipe(level, job.id());
                yield r == null ? null : r.extra();
            }
        };
    }

    /** mB of plasma a job takes from the cell or battery in the second slot (D667, D669), 0 for none. */
    public static int plasmaNeed(@Nullable Job job, Level level) {
        if (job == null || job.kind() != Job.Kind.RECIPE) return 0;
        FabricatingRecipe r = recipe(level, job.id());
        return r == null ? 0 : r.plasma();
    }

    /**
     * Whether the second slot holds a cell or battery the machine's job, the card's or the chosen row's, can take no more plasma
     * from: only then may a pipe take it out (D667), so a line can bring a charged one. Under a job that takes no plasma it stays,
     * and so does a raid kit's, whatever is in it, should one be there: no slot takes one (D693).
     */
    public static boolean spentCell(IItemHandler inv, Fabrication state, @Nullable Level level) {
        ItemStack cell = inv.getStackInSlot(EXTRA);
        if (level == null || !BspCore.holdsPlasma(cell) || BspCore.kitCell(cell)) return false;
        int plasma = plasmaNeed(job(inv, state), level);
        return plasma > 0 && BspCore.plasmaIn(cell) < plasma;
    }

    /** Why the job cannot have its plasma from the second slot, or null when it can. */
    @Nullable
    private static Component cannotDrain(ItemStack cell, int plasma) {
        if (BspCore.canDrain(cell, plasma)) return null;
        if (!BspCore.holdsPlasma(cell)) return cannot("need_plasma", mB(plasma));
        if (cell.getCount() > 1) return cannot("one_cell");
        int stored = BspCore.plasmaIn(cell);
        return stored < plasma && !BspCore.kitCell(cell) ? cannot("low_plasma", mB(stored), mB(plasma)) : cannot("kit_plasma"); // a kit's cell cannot be charged either
    }

    /** An amount of plasma as the texts write it: "8,000". */
    public static String mB(int amount) {
        return String.format(Locale.ROOT, "%,d", amount);
    }

    /** The Engram a job needs in the catalyst slot (D477), or null when it needs none; never used up. */
    @Nullable
    public static net.minecraft.world.item.Item engramNeed(Job job, Level level) {
        if (job.kind() != Job.Kind.RECIPE) return null;
        FabricatingRecipe r = recipe(level, job.id());
        return r == null ? null : r.engramItem();
    }

    /** The charge a job draws when it starts (D114). */
    public static int cost(Job job, Level level) {
        return switch (job.kind()) {
            case PART -> WeaponsConfig.PART_CHARGE.get();
            case CHIP -> WeaponsConfig.CHIP_CHARGE.get();
            case RECIPE -> {
                FabricatingRecipe r = recipe(level, job.id());
                if (r == null) yield WeaponsConfig.OTHER_CHARGE.get();
                yield switch (r.kind()) {
                    case FabricatingRecipe.ENGRAM -> WeaponsConfig.ENGRAM_CHARGE.get();
                    case FabricatingRecipe.CORE -> WeaponsConfig.CORE_CHARGE_PER_TIER.get() * (r.result().getItem() instanceof CoreItem ? CoreItem.tierOf(r.result()) : 1);
                    case FabricatingRecipe.CATALYST -> WeaponsConfig.CATALYST_CHARGE.get();
                    case FabricatingRecipe.ROUND -> WeaponsConfig.ROUND_CHARGE.get();
                    default -> WeaponsConfig.OTHER_CHARGE.get();
                };
            }
        };
    }

    /** Ticks from a job's start to its product reaching OUT (D99, D114). */
    public static int ticks() {
        return WeaponsConfig.FABRICATE_TICKS.get();
    }

    /** A job's name for the screen: the part type's item name, "<Augment> Chip", or the recipe's result. */
    public static Component name(Job job, Level level) {
        return switch (job.kind()) {
            case PART -> {
                PartItem item = ModItems.part(job.id());
                yield item == null ? Component.literal(job.id().toString()) : item.getDescription();
            }
            case CHIP -> {
                Augment a = WeaponData.augment(job.id());
                yield a == null ? Component.literal(job.id().toString()) : Component.translatable("item." + BspWeapons.MODID + ".augment_chip.named", Component.translatable(a.nameKey()));
            }
            case RECIPE -> {
                FabricatingRecipe r = recipe(level, job.id());
                yield r == null ? Component.literal(job.id().toString()) : r.result().getHoverName();
            }
        };
    }

    /** The catalyst in ROLL, for the odds line (R29); null when the slot is empty. */
    @Nullable
    public static Catalyst rollCatalyst(IItemHandlerModifiable inv) {
        return CatalystItem.catalystOf(inv.getStackInSlot(ROLL));
    }

    // ---- the check: why a job cannot start right now, or null. The screen shows it before MAKE is pressed; make runs it first. ----------

    @Nullable
    public static Component cannotMake(@Nullable Job job, IItemHandlerModifiable inv, MachineEnergy energy, Fabrication state, Level level) {
        if (!offered(job, level)) return cannot("no_job");
        if (state.working()) return cannot("busy");
        if (!inv.getStackInSlot(OUT).isEmpty()) return cannot("out_full");
        ItemStack material = inv.getStackInSlot(MATERIAL), extra = inv.getStackInSlot(EXTRA);
        if (job.kind() == Job.Kind.PART) {
            PartType type = WeaponData.partType(job.id());
            if (type == null) return cannot("no_job");
            if (material.isEmpty()) return cannot("no_material", type.cost());
            WeaponMaterial m = materialOf(material);
            if (m == null) return cannot("not_a_material", material.getHoverName());
            if (!m.allows(type.kind())) return cannot("wrong_kind", materialName(m), Component.translatable("part_kind." + BspWeapons.MODID + "." + type.kind().id()));
            if (material.getCount() < type.cost()) return cannot("too_few", type.cost(), material.getHoverName(), material.getCount());
            if (type.extra() != null && !type.extra().satisfiedBy(extra)) return cannot("need_extra", type.extra().count(), type.extra().name());
        } else {
            Need needMaterial = materialNeed(job, level), needExtra = extraNeed(job, level);
            if (needMaterial == null) return cannot("no_job");
            net.minecraft.world.item.Item engram = engramNeed(job, level);
            if (engram != null && !inv.getStackInSlot(ROLL).is(engram)) return cannot("need_engram", engram.getDescription());
            if (!needMaterial.satisfiedBy(material)) return cannot("need_material", needMaterial.count(), needMaterial.name());
            if (needExtra != null && !needExtra.satisfiedBy(extra)) return cannot("need_extra", needExtra.count(), needExtra.name());
            int plasma = plasmaNeed(job, level);
            Component dry = plasma > 0 ? cannotDrain(extra, plasma) : null;
            if (dry != null) return dry;
        }
        int cost = cost(job, level);
        if (energy.getEnergyStored() < cost) return cannot("no_power", String.format(Locale.ROOT, "%,d", energy.getEnergyStored()), String.format(Locale.ROOT, "%,d", cost));
        return null;
    }

    // ---- the move ---------------------------------------------------------------------------------------------------------------------

    /**
     * MAKE: the job's inputs, its catalyst if it rolls, and its charge are spent now; the product is made (and rolled) now and held by
     * the state until {@link #ticks()} have passed (D119). Returns the refusal, or null when the job started.
     */
    @Nullable
    public static Component make(@Nullable Job job, IItemHandlerModifiable inv, MachineEnergy energy, Fabrication state, Level level, RandomSource random) {
        Component why = cannotMake(job, inv, energy, state, level);
        if (why != null) return why;
        ItemStack material = inv.getStackInSlot(MATERIAL), extra = inv.getStackInSlot(EXTRA);
        int plasma = plasmaNeed(job, level), power = plasma > 0 ? BspCore.damageOn(extra) : 0; // the cell's Damage as the job starts (D670)
        if (plasma > 0 && !BspCore.drain(extra, plasma)) return cannot("need_plasma", mB(plasma)); // first, so nothing else is spent and nothing is made without it
        ItemStack made;
        switch (job.kind()) {
            case PART -> {
                PartType type = WeaponData.partType(job.id());
                PartItem item = ModItems.part(job.id());
                WeaponMaterial m = materialOf(material);
                made = item.of(m.id(), roll(inv, random));
                material.shrink(type.cost());
                if (type.extra() != null) extra.shrink(type.extra().count());
            }
            case CHIP -> {
                Augment a = WeaponData.augment(job.id());
                made = ModItems.AUGMENT_CHIP.get().of(a.id(), roll(inv, random));
                material.shrink(a.ingredients().get(0).count());
                if (a.ingredients().size() > 1) extra.shrink(a.ingredients().get(1).count());
            }
            default -> {
                FabricatingRecipe r = recipe(level, job.id());
                made = r.result().copy();
                if (power > 0) PlasmaGrenadeItem.setPower(made, power);
                material.shrink(r.material().count());
                if (r.extra() != null) extra.shrink(r.extra().count());
            }
        }
        inv.setStackInSlot(MATERIAL, material);
        inv.setStackInSlot(EXTRA, extra);
        energy.spend(cost(job, level));
        net.minecraft.world.item.Item engram = engramNeed(job, level);
        state.start(made, ticks(), engram == null ? null : net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(engram));
        return null;
    }

    /** The roll for a part or chip: the catalyst in ROLL sets the odds and is spent; none means Normal (D29, D30). */
    static Rarity roll(IItemHandlerModifiable inv, RandomSource random) {
        ItemStack stack = inv.getStackInSlot(ROLL);
        Catalyst catalyst = CatalystItem.catalystOf(stack);
        Rarity r = Rolls.roll(random, catalyst);
        if (catalyst != null) {
            stack.shrink(1);
            inv.setStackInSlot(ROLL, stack);
        }
        return r;
    }

    /**
     * One tick of the job under way: when the time is up and OUT is empty the product goes there. True when the product was placed.
     * A job whose Engram has been taken out of the catalyst slot waits, its time held, until the Engram is back (D477).
     */
    public static boolean tick(Fabrication state, IItemHandlerModifiable inv) {
        if (held(state, inv)) return false;
        if (!state.tick()) return false;
        if (!inv.getStackInSlot(OUT).isEmpty()) return false;
        inv.setStackInSlot(OUT, state.takeProduct());
        return true;
    }

    /**
     * Whether the job under way is held for its Engram (D477, D493): it needs one, has time left, and ROLL does not hold it.
     * Once the time is up the product only waits for OUT, which is no hold.
     */
    public static boolean held(Fabrication state, IItemHandler inv) {
        if (!state.working() || state.needs() == null || state.ticksLeft() <= 0) return false;
        net.minecraft.world.item.Item engram = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(state.needs());
        return engram == null || engram == net.minecraft.world.item.Items.AIR || !inv.getStackInSlot(ROLL).is(engram);
    }

    /**
     * WRITE (D651, R3): the blank card in CARD becomes a Job Card of the chosen row's job, for nothing. Returns the refusal (no
     * card, one written already, which is crafted blank first (D656), no row chosen or the row no longer in the catalogue), or
     * null when it is written.
     */
    @Nullable
    public static Component write(IItemHandlerModifiable inv, Fabrication state, Level level) {
        ItemStack card = inv.getStackInSlot(CARD);
        if (!com.mrgregles.bsp_weapons.item.JobCardItem.isCard(card)) return cannot("no_card");
        if (carded(inv)) return cannot("card_written");
        if (!offered(state.chosen(), level)) return cannot("no_row");
        inv.setStackInSlot(CARD, ModItems.JOB_CARD.get().of(state.chosen()).copyWithCount(card.getCount())); // however many sat there
        return null;
    }

    // ---- a written card in CARD: the machine makes its job by itself (D645, D652, R4 to R6) ---------------------------------------------

    /** Whether a written card is in CARD, whether or not this server knows its job. */
    public static boolean carded(IItemHandler inv) {
        return inv.getStackInSlot(CARD).getItem() instanceof com.mrgregles.bsp_weapons.item.JobCardItem;
    }

    /** The job the machine stands at: a written card's (R4), null when it names none; with no written card the row the player chose. */
    @Nullable
    public static Job job(IItemHandler inv, @Nullable Fabrication state) {
        return carded(inv) ? com.mrgregles.bsp_weapons.item.JobCardItem.jobOf(inv.getStackInSlot(CARD)) : state == null ? null : state.chosen();
    }

    /**
     * Whether a pipe may put the stack in the slot. With no written card, what {@link #fits} says. With one, only what its job
     * takes there, so inputs that come in any order each find their own slot (the iron and the Tetrium of a Heavy Slug, which
     * MATERIAL and the second slot would both take) and nothing the job has no use for goes in; OUT and CARD never (D652).
     * A cell or battery goes in only with enough plasma for the job at hand, the card's or the chosen row's (D667).
     */
    public static boolean pipeFits(int slot, ItemStack stack, IItemHandler inv, @Nullable Fabrication state, @Nullable Level level) {
        if (slot == OUT || slot == CARD || !fits(slot, stack)) return false;
        if (slot == EXTRA && BspCore.holdsPlasma(stack) && !BspCore.canDrain(stack, level == null ? 0 : plasmaNeed(job(inv, state), level))) return false;
        if (level == null || !carded(inv)) return true;
        Job job = job(inv, null);
        return offered(job, level) && takes(job, slot, stack, level);
    }

    /** Whether the job has a use for the stack in the slot, whatever its count. */
    static boolean takes(Job job, int slot, ItemStack stack, Level level) {
        switch (slot) {
            case MATERIAL -> {
                if (job.kind() == Job.Kind.PART) {
                    PartType type = WeaponData.partType(job.id());
                    WeaponMaterial m = materialOf(stack);
                    return type != null && m != null && m.allows(type.kind());
                }
                Need need = materialNeed(job, level);
                return need != null && need.matches(stack);
            }
            case ROLL -> {
                net.minecraft.world.item.Item engram = engramNeed(job, level);
                return engram != null ? stack.is(engram) : job.rolls() && stack.getItem() instanceof CatalystItem;
            }
            case EXTRA -> {
                int plasma = plasmaNeed(job, level);
                if (plasma > 0) return BspCore.canDrain(stack, plasma);
                Need need = extraNeed(job, level);
                return need != null && need.matches(stack);
            }
            default -> {
                return false;
            }
        }
    }

    /** How AUTO's line reads: waiting for inputs (teal), something is wrong or short (red), or it waits for a slot (amber). */
    public enum Mood { WAITS, BAD, HELD }

    /** AUTO's line on the status while no job runs (R6). */
    public record Auto(Component line, Mood mood) {
    }

    /** What a written card's job waits for: a job this server has, its charge, an empty OUT, its Engram, or its inputs. */
    public static Auto auto(IItemHandlerModifiable inv, MachineEnergy energy, Level level) {
        Job job = job(inv, null);
        if (!offered(job, level)) return new Auto(cannot("no_job_here"), Mood.BAD);
        int cost = cost(job, level);
        if (energy.getEnergyStored() < cost) return new Auto(cannot("auto_power", String.format(Locale.ROOT, "%,d", cost)), Mood.BAD);
        if (!inv.getStackInSlot(OUT).isEmpty()) return new Auto(cannot("auto_out"), Mood.HELD);
        net.minecraft.world.item.Item engram = engramNeed(job, level);
        if (engram != null && !inv.getStackInSlot(ROLL).is(engram)) return new Auto(cannot("auto_engram", engram.getDescription()), Mood.HELD);
        ItemStack material = inv.getStackInSlot(MATERIAL), extra = inv.getStackInSlot(EXTRA);
        if (!material.isEmpty() && !takes(job, MATERIAL, material, level)) return new Auto(cannot("auto_wrong", material.getHoverName()), Mood.BAD);
        if (!extra.isEmpty() && extraNeed(job, level) != null && !takes(job, EXTRA, extra, level)) return new Auto(cannot("auto_wrong", extra.getHoverName()), Mood.BAD);
        int plasma = plasmaNeed(job, level);
        if (plasma > 0 && !extra.isEmpty() && !BspCore.canDrain(extra, plasma)) {
            if (!BspCore.holdsPlasma(extra)) return new Auto(cannot("auto_wrong", extra.getHoverName()), Mood.BAD);
            int stored = BspCore.plasmaIn(extra);
            return stored < plasma && !BspCore.kitCell(extra) ? new Auto(cannot("auto_plasma", mB(stored), mB(plasma)), Mood.WAITS) : new Auto(cannotDrain(extra, plasma), Mood.BAD);
        }
        ItemStack roll = inv.getStackInSlot(ROLL);
        if (job.rolls() && !roll.isEmpty() && !takes(job, ROLL, roll, level)) return new Auto(cannot("auto_wrong", roll.getHoverName()), Mood.BAD); // an Engram left there keeps catalysts out
        return new Auto(cannot("auto_waits", name(job, level)), Mood.WAITS);
    }

    /** The list's first row shown, moved from {@code scroll} no further than it takes to have {@code row} among the {@code shown} in view; -1 is no row. */
    public static int scrollTo(int row, int scroll, int shown) {
        return row < 0 ? scroll : Math.max(row - shown + 1, Math.min(row, scroll));
    }

    /** What the reader on the console holds (R7): nothing, a blank card or a written one. */
    public static int cardLook(IItemHandler inv) {
        return carded(inv) ? JobLook.WRITTEN_CARD : com.mrgregles.bsp_weapons.item.JobCardItem.isCard(inv.getStackInSlot(CARD)) ? JobLook.BLANK_CARD : JobLook.NO_CARD;
    }

    /** The reader's lamp (R7): gold while a job runs, red while the card's job is short of charge, teal while it waits for anything else; dark with no job this server makes. */
    public static int lamp(IItemHandler inv, Fabrication state, MachineEnergy energy, Level level) {
        if (!carded(inv)) return JobLook.LAMP_DARK;
        Job job = job(inv, state);
        if (!offered(job, level)) return JobLook.LAMP_DARK;
        if (state.working()) return held(state, inv) ? JobLook.LAMP_WAITS : JobLook.LAMP_RUNS;
        return energy.getEnergyStored() < cost(job, level) ? JobLook.LAMP_SHORT : JobLook.LAMP_WAITS;
    }

    static Component materialName(WeaponMaterial m) {
        return Component.translatable("material." + BspWeapons.MODID + "." + m.id().getPath());
    }

    static Component cannot(String key, Object... args) {
        return Component.translatable("fabricate." + BspWeapons.MODID + "." + key, args);
    }
}
