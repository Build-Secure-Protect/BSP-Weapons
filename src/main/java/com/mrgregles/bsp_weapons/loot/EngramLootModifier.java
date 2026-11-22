package com.mrgregles.bsp_weapons.loot;

import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Supplier;

/**
 * Engrams in chest loot (D17, D32): when a loot table this modifier names is rolled, there is a chance of one engram more in
 * what it gives. Which tables is data ({@code data/<namespace>/loot_modifiers/}): {@code tables} are ids, or the start of an
 * id ending in {@code *}; {@code contains} is a piece of the path that marks a table whatever mod it is from
 * ({@code chests/}); {@code except} takes tables back out, written as {@code tables} are. {@code engrams} are the items one
 * is drawn from and {@code weights}, in the same order, how likely each is against the others (D191); an engram with no
 * weight written counts 1. {@code rare} picks which of the config's two chances applies: the ordinary one,
 * or the one for strongholds, bastions and end cities. Lootr's chests roll the same tables, so they are covered.
 */
public class EngramLootModifier extends LootModifier {
    public static final Supplier<Codec<EngramLootModifier>> CODEC = Suppliers.memoize(() -> RecordCodecBuilder.create(inst -> codecStart(inst)
            .and(Codec.BOOL.optionalFieldOf("rare", false).forGetter(m -> m.rare))
            .and(Codec.STRING.optionalFieldOf("contains", "").forGetter(m -> m.contains))
            .and(Codec.STRING.listOf().optionalFieldOf("tables", List.of()).forGetter(m -> m.tables))
            .and(Codec.STRING.listOf().optionalFieldOf("except", List.of()).forGetter(m -> m.except))
            .and(ForgeRegistries.ITEMS.getCodec().listOf().fieldOf("engrams").forGetter(m -> m.engrams))
            .and(Codec.INT.listOf().optionalFieldOf("weights", List.of()).forGetter(m -> m.weights))
            .apply(inst, EngramLootModifier::new)));

    private final boolean rare;
    private final String contains;
    private final List<String> tables, except;
    private final List<Item> engrams;
    private final List<Integer> weights;

    public EngramLootModifier(LootItemCondition[] conditions, boolean rare, String contains, List<String> tables, List<String> except, List<Item> engrams) {
        this(conditions, rare, contains, tables, except, engrams, List.of());
    }

    public EngramLootModifier(LootItemCondition[] conditions, boolean rare, String contains, List<String> tables, List<String> except, List<Item> engrams, List<Integer> weights) {
        super(conditions);
        this.weights = List.copyOf(weights);
        this.rare = rare;
        this.contains = contains;
        this.tables = List.copyOf(tables);
        this.except = List.copyOf(except);
        this.engrams = List.copyOf(engrams);
    }

    public boolean rare() {
        return rare;
    }

    public List<Item> engrams() {
        return engrams;
    }

    /** An engram's weight by its place in the list: what the data says, 1 where it says nothing, never less than 0. */
    public int weight(int index) {
        return index < weights.size() ? Math.max(0, weights.get(index)) : 1;
    }

    /** Whether this modifier adds to a loot table: not one of {@code except}, and either one of {@code tables} or a path holding {@code contains}. */
    public boolean matches(ResourceLocation table) {
        String id = table.toString();
        if (hits(except, id)) return false;
        if (hits(tables, id)) return true;
        return !contains.isEmpty() && table.getPath().contains(contains);
    }

    private static boolean hits(List<String> patterns, String id) {
        for (String p : patterns) {
            if (p.endsWith("*") ? id.startsWith(p.substring(0, p.length() - 1)) : id.equals(p)) return true;
        }
        return false;
    }

    /** The engram one roll adds: with the given chance one of the list, picked by weight; otherwise nothing. */
    public ItemStack roll(RandomSource random, double chance) {
        if (engrams.isEmpty() || random.nextDouble() >= chance) return ItemStack.EMPTY;
        int total = 0;
        for (int i = 0; i < engrams.size(); i++) total += weight(i);
        if (total <= 0) return ItemStack.EMPTY;
        int pick = random.nextInt(total);
        for (int i = 0; i < engrams.size(); i++) {
            pick -= weight(i);
            if (pick < 0) return new ItemStack(engrams.get(i));
        }
        return ItemStack.EMPTY;
    }

    /** The rule on plain values: adds at most one engram to the loot of a table this modifier names, when engram loot is on. True when one was added. */
    public boolean add(ResourceLocation table, List<ItemStack> loot, RandomSource random, boolean enabled, double chance) {
        if (!enabled || !matches(table)) return false;
        ItemStack engram = roll(random, chance);
        if (engram.isEmpty()) return false;
        loot.add(engram);
        return true;
    }

    /** Whether a roll is a container's loot and not what a broken block or a killed creature drops, whatever its table is called. */
    public static boolean containerRoll(LootContext context) {
        return !context.hasParam(LootContextParams.BLOCK_STATE) && !context.hasParam(LootContextParams.DAMAGE_SOURCE);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (!containerRoll(context)) return loot;
        add(context.getQueriedLootTableId(), loot, context.getRandom(), WeaponsConfig.ENGRAM_LOOT.get(), rare ? WeaponsConfig.RARE_ENGRAM_CHANCE.get() : WeaponsConfig.ENGRAM_CHANCE.get());
        return loot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC.get();
    }
}
