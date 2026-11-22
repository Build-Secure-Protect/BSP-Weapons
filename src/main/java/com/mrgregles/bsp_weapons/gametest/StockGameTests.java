package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.assembler.Plan;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerMenu;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Stock (D186, D187, D193, D194, D197 to D199): the fifth part kind, its three types and what they are made of, the
 * assembler's ninth slot and the machines placed before it, and the rifle's stock on its sheet and in a plan.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class StockGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation RIFLE = id("pulse_repeater_rifle"), PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static WeaponSpec rifle(String stock, String stockMaterial) {
        List<PartSpec> parts = new ArrayList<>(List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)));
        if (stock != null) parts.add(new PartSpec(PartKind.STOCK, id(stock), id(stockMaterial), Rarity.NORMAL));
        return new WeaponSpec(RIFLE, 1, parts, Rarity.NORMAL, List.of());
    }

    @GameTest(template = EMPTY, batch = "stock")
    public void the_three_stocks_are_rifle_parts_made_of_metal_at_the_fabricator(GameTestHelper h) {
        for (String name : new String[]{"compact_stock", "skeleton_stock", "braced_stock"}) {
            PartType t = WeaponData.partType(id(name));
            h.assertTrue(t != null && t.kind() == PartKind.STOCK && ModItems.part(id(name)) != null && ModItems.part(id(name)).kind() == PartKind.STOCK, name + " is a stock with an item");
            h.assertTrue(t.allowedOn(RIFLE) && !t.allowedOn(PISTOL), name + " fits the rifle and not the pistol");
            h.assertTrue(t.cost() == (name.equals("braced_stock") ? 3 : 2), name + " costs " + t.cost());
            h.assertTrue(Fabricating.catalogue(h.getLevel()).contains(Job.part(id(name))), "the Fabricator lists " + name);
        }
        h.assertTrue(WeaponData.partType(id("focused_barrel")).allowedOn(RIFLE) && WeaponData.partType(id("scope")).allowedOn(RIFLE), "the parts that existed fit the rifle too (D200)");
        // what a stock is made of: every metal a grip is, never a gem
        for (WeaponMaterial m : WeaponData.materials().values()) h.assertTrue(m.allows(PartKind.STOCK) == m.allows(PartKind.GRIP), m.id() + ": a stock where a grip");
        h.assertTrue(!WeaponData.material(id("diamond")).allows(PartKind.STOCK), "no stock of diamond");
        List<WeaponMaterial> listed = Plan.materialsFor(PartKind.STOCK);
        h.assertTrue(!listed.isEmpty() && listed.stream().allMatch(m -> m.allows(PartKind.STOCK)), "the plan lists metals for a stock");
        // the band's steadiness: 0, 3, 6, 9, 12 per cent tighter
        double[] tighter = {0, 3, 6, 9, 12};
        for (int band = 1; band <= 5; band++) h.assertTrue(Math.abs(WeaponData.band(band).forKind(PartKind.STOCK).percentOf(Stat.SPREAD) + tighter[band - 1]) < 1e-9, "band " + band + " tightens a stock's spread by " + tighter[band - 1]);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "stock")
    public void the_assembler_has_a_ninth_slot_for_the_stock_and_old_machines_keep_their_items(GameTestHelper h) {
        h.assertTrue(Assembly.SLOTS == 9 && Assembly.slotFor(PartKind.STOCK) == 8 && Assembly.kindOf(8) == PartKind.STOCK, "the stock's slot is the ninth");
        h.assertTrue(Assembly.slotFor(PartKind.BARREL) == 2 && Assembly.slotFor(PartKind.CELL) == 3 && Assembly.slotFor(PartKind.GRIP) == 4 && Assembly.slotFor(PartKind.OPTIC) == 5 && Assembly.ROLL == 6 && Assembly.OUTPUT == 7, "every older slot is where it was");
        h.assertTrue(Assembly.kindOf(Assembly.ROLL) == null && Assembly.kindOf(Assembly.OUTPUT) == null && Assembly.kindOf(5) == PartKind.OPTIC, "the roll and output slots hold no part");
        ItemStack stock = ModItems.part(id("skeleton_stock")).of(id("iron"), Rarity.NORMAL), grip = ModItems.part(id("standard_grip")).of(id("iron"), Rarity.NORMAL);
        h.assertTrue(Assembly.fits(Assembly.STOCK, stock) && !Assembly.fits(Assembly.STOCK, grip) && !Assembly.fits(Assembly.slotFor(PartKind.GRIP), stock), "only a stock fits the stock slot, and it fits no other");
        // a machine saved with eight slots
        BlockPos master = new BlockPos(5, 2, 5);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(master), Direction.SOUTH);
        WeaponAssemblerBlockEntity be = (WeaponAssemblerBlockEntity) h.getBlockEntity(master);
        ItemStackHandler old = new ItemStackHandler(8);
        old.setStackInSlot(Assembly.ENGRAM, new ItemStack(ModItems.ENGRAMS.get(0).get()));
        old.setStackInSlot(Assembly.slotFor(PartKind.GRIP), grip.copy());
        old.setStackInSlot(Assembly.ROLL, new ItemStack(ModItems.CATALYST_ITEMS.get(0).get(), 3));
        CompoundTag saved = be.saveWithoutMetadata();
        saved.put("Items", old.serializeNBT());
        be.load(saved);
        h.assertTrue(be.items().getSlots() == 9 && be.items().getStackInSlot(Assembly.ROLL).getCount() == 3 && be.items().getStackInSlot(Assembly.slotFor(PartKind.GRIP)).getItem() == grip.getItem() && be.items().getStackInSlot(Assembly.STOCK).isEmpty(),
                "an eight-slot save loads into nine slots with its items where they were");
        h.assertTrue(be.saveWithoutMetadata().getCompound("Items").getInt("Size") == 9, "and saves as nine");
        // the pistol's engram: no stock slot offered, none placed by hand or by a shift-click
        h.assertTrue(!Assembly.takes(be.items(), PartKind.STOCK) && !Assembly.stockOffered(be.items()) && Assembly.takes(be.items(), PartKind.GRIP), "the pistol has no stock slot");
        ServerPlayer player = TestPlayers.mockServerPlayer(h);
        WeaponAssemblerMenu menu = new WeaponAssemblerMenu(1, player.getInventory(), be);
        h.assertTrue(!menu.slots.get(Assembly.STOCK).mayPlace(stock) && !menu.slots.get(Assembly.STOCK).isActive() && menu.slots.get(Assembly.slotFor(PartKind.GRIP)).isActive(), "the menu's stock slot is shut and hidden");
        player.getInventory().setItem(9, stock.copy());
        menu.quickMoveStack(player, Assembly.SLOTS); // the first inventory slot of the menu
        h.assertTrue(be.items().getStackInSlot(Assembly.STOCK).isEmpty() && player.getInventory().getItem(9).getItem() == stock.getItem(), "a shift-click leaves the stock in the inventory");
        // a stock left in the slot is still offered, so it can be taken out
        be.items().setStackInSlot(Assembly.STOCK, stock.copy());
        h.assertTrue(Assembly.stockOffered(be.items()) && menu.slots.get(Assembly.STOCK).isActive() && be.getUpdateTag().getList("Shown", 10).size() == 3, "a stock lying in the slot is shown and told to clients");
        h.assertTrue(Assembly.cannotAssemble(be.items()) != null, "and the pistol is still not complete (no Core, barrel, cell or optic)");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "stock")
    public void a_weapon_with_a_stock_slot_needs_one_and_its_stock_is_on_the_sheet_and_in_the_plan(GameTestHelper h) {
        // the pistol takes no stock
        WeaponSpec pistolWithStock = new WeaponSpec(PISTOL, 1, List.of(new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
        h.assertTrue(Validation.problems(pistolWithStock).stream().anyMatch(p -> p.contains("no stock slot")), "a pistol has no stock slot: " + Validation.problems(pistolWithStock));
        Plan pistol = new Plan(PISTOL);
        h.assertTrue(!pistol.type(PartKind.STOCK, id("skeleton_stock")) && pistol.part(PartKind.STOCK) == null && Plan.typesFor(PISTOL, PartKind.STOCK).isEmpty(), "and a pistol's plan takes none");
        {
            h.assertTrue(Validation.problems(rifle(null, null)).contains("The stock slot is empty."), "without a stock the rifle is not complete: " + Validation.problems(rifle(null, null)));
            h.assertTrue(Validation.isValid(rifle("skeleton_stock", "iron")), "with one it is: " + Validation.problems(rifle("skeleton_stock", "iron")));
            h.assertTrue(!Validation.isValid(rifle("standard_grip", "iron")) && !Validation.isValid(rifle("skeleton_stock", "diamond")), "a grip is no stock, and no stock is of diamond");
            // the sheet: iron is band 1, so only the type counts
            double bare = SheetCalculator.compute(rifle(null, null)).get(Stat.SPREAD);
            Sheet skeleton = SheetCalculator.compute(rifle("skeleton_stock", "iron")), braced = SheetCalculator.compute(rifle("braced_stock", "iron")), compact = SheetCalculator.compute(rifle("compact_stock", "iron"));
            h.assertTrue(Math.abs(skeleton.get(Stat.SPREAD) - bare * 0.85) < 1e-6, "Skeleton: Spread 15 % tighter");
            h.assertTrue(Math.abs(braced.get(Stat.SPREAD) - bare * 0.70) < 1e-6 && Math.abs(braced.get(Stat.FIRE_RATE) - skeleton.get(Stat.FIRE_RATE) * 0.92) < 1e-6 && Math.abs(braced.get(Stat.DURABILITY) - skeleton.get(Stat.DURABILITY) - 60) < 1e-6, "Braced: Spread 30 % tighter, Fire rate 8 % slower, Durability +60");
            h.assertTrue(Math.abs(compact.get(Stat.SPREAD) - bare * 1.10) < 1e-6 && Math.abs(compact.get(Stat.RECHARGE) - skeleton.get(Stat.RECHARGE) * 0.85) < 1e-6, "Compact: Spread 10 % wider, Recharge 15 % quicker");
            // a band 5 stock steadies it 12 % more on top of its type
            WeaponMaterial top = WeaponData.materials().values().stream().filter(m -> m.band() == 5 && m.allows(PartKind.STOCK) && m.own(PartKind.STOCK).isEmpty()).findFirst().orElseThrow();
            double topSpread = SheetCalculator.compute(rifle("skeleton_stock", top.id().getPath())).get(Stat.SPREAD);
            h.assertTrue(Math.abs(topSpread - bare * (1 - 0.15 - 0.12)) < 1e-6, "a band 5 Skeleton Stock: 27 % tighter in all, got " + topSpread + " from " + bare);
            // the plan: five slots, three stock types, the stock's ingots among the needs
            Plan plan = new Plan(RIFLE);
            h.assertTrue(plan.slots().size() == 5 && Plan.typesFor(RIFLE, PartKind.STOCK).size() == 3 && Plan.typesFor(RIFLE, PartKind.BARREL).size() == 4, "the rifle's plan has five slots, three stocks and every barrel");
            h.assertTrue(plan.type(PartKind.STOCK, id("braced_stock")) && plan.material(PartKind.STOCK, id("iron")) && plan.needs().equals(Map.of(id("iron"), 3)), "a Braced Stock of iron needs 3 iron: " + plan.needs());
            h.assertTrue(plan.problem() != null && plan.spec().part(PartKind.STOCK) != null, "the plan carries the stock and still wants its other parts");
        }
        h.succeed();
    }
}
