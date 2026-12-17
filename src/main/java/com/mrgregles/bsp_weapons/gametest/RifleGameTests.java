package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.AssemblerLook;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerMenu;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * The Pulse Repeater Rifle (D183 to D189, D192): its pattern and sheet, its Engram and item, building it and taking it apart at
 * the assembler with a stock, which stock and colours its model is told to show, and how it lies under the dome and stands in
 * the hologram. Its model's look, its held size and its sound are client matters and run in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class RifleGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation RIFLE = id("pulse_repeater_rifle"), PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack rifle(String stock, String stockMaterial) {
        List<PartSpec> parts = new ArrayList<>(List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)));
        if (stock != null) parts.add(new PartSpec(PartKind.STOCK, id(stock), id(stockMaterial), Rarity.NORMAL));
        return ModItems.weapon(RIFLE).of(new WeaponSpec(RIFLE, 1, parts, Rarity.NORMAL, List.of()));
    }

    private static void fill(ItemStackHandler inv, boolean withStock) {
        inv.setStackInSlot(Assembly.ENGRAM, new ItemStack(ModItems.ENGRAMS.get(1).get()));
        inv.setStackInSlot(Assembly.CORE, ModItems.WEAPON_CORE.get().of(2));
        inv.setStackInSlot(Assembly.slotFor(PartKind.BARREL), ModItems.part(id("pulse_barrel")).of(id("iron"), Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.CELL), ModItems.part(id("energy_cell")).of(id("iron"), Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.GRIP), ModItems.part(id("standard_grip")).of(id("iron"), Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.OPTIC), ModItems.part(id("holo_sight")).of(id("iron"), Rarity.NORMAL));
        if (withStock) inv.setStackInSlot(Assembly.STOCK, ModItems.part(id("braced_stock")).of(id("gold"), Rarity.NORMAL));
    }

    @GameTest(template = EMPTY, batch = "rifle")
    public void the_rifle_is_a_weapon_of_five_slots_with_its_own_sheet_engram_and_item(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            Pattern p = WeaponData.pattern(RIFLE);
            h.assertTrue(p != null && p.slots().equals(List.of(PartKind.BARREL, PartKind.CELL, PartKind.GRIP, PartKind.OPTIC, PartKind.STOCK)), "barrel, cell, grip, optic and stock");
            Sheet b = p.base();
            h.assertTrue(b.get(Stat.DAMAGE) == 3 && b.get(Stat.FIRE_RATE) == 8 && b.get(Stat.RANGE) == 40 && b.get(Stat.CAPACITY) == 60 && b.get(Stat.SPREAD) == 3 && b.get(Stat.HEAT_CAP) == 80 && b.get(Stat.RECHARGE) == 80 && b.get(Stat.DURABILITY) == 500, "the sheet as decided (D189): " + b);
            h.assertTrue(ModItems.WEAPONS.length == 5 && ModItems.WEAPONS[1].equals("pulse_repeater_rifle") && ModItems.weapon(RIFLE) != null && ModItems.weapon(RIFLE).pattern().equals(RIFLE), "the rifle is an item");
            ItemStack engram = new ItemStack(ModItems.ENGRAMS.get(1).get());
            h.assertTrue(EngramItem.patternOf(engram) == p && EngramItem.patternOf(new ItemStack(ModItems.ENGRAMS.get(0).get())).id().equals(PISTOL), "its Engram names it, the pistol's the pistol");
            // the item: its durability, its charge and that it fires
            ItemStack gun = rifle("skeleton_stock", "iron");
            Sheet sheet = Firing.sheetOf(gun);
            h.assertTrue(sheet != null && gun.getMaxDamage() == Math.round(sheet.get(Stat.DURABILITY)) && gun.getMaxDamage() >= 500, "durability from its sheet: " + gun.getMaxDamage());
            h.assertTrue(WeaponEnergy.holdsEnergy(gun) && Firing.shots(gun) == Math.round(sheet.get(Stat.CAPACITY)) && Firing.shots(gun) >= 60, "an energy cell, full when made: " + Firing.shots(gun));
            h.assertTrue(Firing.sheetOf(rifle(null, null)) == null, "without a stock it is no weapon and has no sheet");
            ServerPlayer shooter = TestPlayers.mockServerPlayer(h);
            Vec3 at = h.absoluteVec(new Vec3(2.5, 2, 2.5));
            shooter.moveTo(at.x, at.y, at.z, -90f, 0f);
            h.assertTrue(Firing.tryFire(h.getLevel(), shooter, gun) == Firing.Refusal.NONE && Firing.shots(gun) == Math.round(sheet.get(Stat.CAPACITY)) - 1, "it fires and spends a shot");
            h.assertTrue(Firing.tryFire(h.getLevel(), shooter, rifle(null, null)) == Firing.Refusal.INVALID, "one without a stock does not");
            h.getLevel().getEntitiesOfClass(com.mrgregles.bsp_weapons.weapon.LaserBoltEntity.class, shooter.getBoundingBox().inflate(40)).stream().filter(e -> e.getOwner() == shooter).forEach(net.minecraft.world.entity.Entity::discard);
            // what the model is told: which stock, and the stock's colour on its own tint
            h.assertTrue(WeaponItem.stockShape(rifle("compact_stock", "iron")) == 0 && WeaponItem.stockShape(gun) == 1 && WeaponItem.stockShape(rifle("braced_stock", "iron")) == 2, "the model shows the stock that is fitted");
            ItemStack golden = rifle("braced_stock", "gold");
            h.assertTrue(WeaponItem.STOCK_TINT == 15 && WeaponItem.colourOf(golden, WeaponItem.STOCK_TINT) == WeaponData.material(id("gold")).colour() && WeaponItem.colourOf(golden, 2) == WeaponData.material(id("iron")).colour(), "the stock's tint is its own material's, the grip's its own");
            h.assertTrue(WeaponItem.lampCount(gun) == 0 && WeaponItem.colourOf(gun, WeaponItem.LAMP_TINT) == 0xFFFFFF, "no chips, no lit lamp");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "rifle")
    public void the_assembler_builds_the_rifle_only_with_a_stock_and_takes_it_apart_again(GameTestHelper h) {
        BlockPos master = new BlockPos(5, 2, 5);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(master), Direction.SOUTH);
        WeaponAssemblerBlockEntity be = (WeaponAssemblerBlockEntity) h.getBlockEntity(master);
        fill(be.items(), false);
        h.assertTrue(Assembly.takes(be.items(), PartKind.STOCK) && Assembly.stockOffered(be.items()), "the rifle's Engram offers the Stock slot");
        ServerPlayer player = TestPlayers.mockServerPlayer(h);
        WeaponAssemblerMenu menu = new WeaponAssemblerMenu(1, player.getInventory(), be);
        ItemStack stock = ModItems.part(id("braced_stock")).of(id("gold"), Rarity.NORMAL);
        h.assertTrue(menu.slots.get(Assembly.STOCK).isActive() && menu.slots.get(Assembly.STOCK).mayPlace(stock) && !menu.slots.get(Assembly.STOCK).mayPlace(be.items().getStackInSlot(Assembly.slotFor(PartKind.GRIP))), "the slot is open to a stock and nothing else");
        h.assertTrue("The stock slot is empty.".equals(Assembly.cannotAssemble(be.items())) && be.run(Assembly.OP_ASSEMBLE, h.getLevel().random) != null && be.items().getStackInSlot(Assembly.OUTPUT).isEmpty(), "without a stock: " + Assembly.cannotAssemble(be.items()));
        h.assertTrue(be.hologramParts().size() == 5, "the hologram shows the Core and four parts");
        player.getInventory().setItem(9, stock.copy());
        menu.quickMoveStack(player, Assembly.SLOTS);
        h.assertTrue(be.items().getStackInSlot(Assembly.STOCK).getItem() == stock.getItem() && player.getInventory().getItem(9).isEmpty(), "a shift-click puts the stock in its slot");
        h.assertTrue(be.hologramParts().size() == 6 && be.getUpdateTag().getList("Shown", 10).size() == 7, "the hologram gains the stock, and clients hear of it");
        String why = be.run(Assembly.OP_ASSEMBLE, h.getLevel().random);
        ItemStack made = be.items().getStackInSlot(Assembly.OUTPUT);
        WeaponSpec spec = WeaponItem.specOf(made);
        h.assertTrue(why == null && made.getItem() == ModItems.weapon(RIFLE) && spec != null && spec.pattern().equals(RIFLE) && spec.coreTier() == 2 && spec.parts().size() == 5, "the rifle is made: " + why);
        h.assertTrue(spec.part(PartKind.STOCK).type().equals(id("braced_stock")) && spec.part(PartKind.STOCK).material().equals(id("gold")) && spec.part(PartKind.BARREL).type().equals(id("pulse_barrel")), "with the stock and the barrel that went in");
        h.assertTrue(be.items().getStackInSlot(Assembly.STOCK).isEmpty() && be.items().getStackInSlot(Assembly.CORE).isEmpty() && !be.items().getStackInSlot(Assembly.ENGRAM).isEmpty(), "the stock and Core are used, the Engram stays");
        h.assertTrue(!be.hologramWeapon().isEmpty() && be.hologramParts().isEmpty() && WeaponItem.stockShape(made) == 2, "the hologram shows the whole rifle, and its model the Braced Stock");
        // taking it apart gives the stock back to its own slot, for a catalyst
        be.items().setStackInSlot(Assembly.ROLL, new ItemStack(ModItems.CATALYST_ITEMS.get(0).get(), 1));
        h.runAfterDelay(WeaponAssemblerBlockEntity.WORKING_TICKS + 1, () -> {
            String apart = be.run(Assembly.OP_TAKE_APART, h.getLevel().random);
            ItemStack back = be.items().getStackInSlot(Assembly.STOCK);
            h.assertTrue(apart == null && be.items().getStackInSlot(Assembly.OUTPUT).isEmpty() && back.getItem() == stock.getItem() && com.mrgregles.bsp_weapons.item.PartItem.materialOf(back).equals(id("gold")), "TAKE APART returns the gold Braced Stock: " + apart);
            h.assertTrue(be.items().getStackInSlot(Assembly.ROLL).isEmpty() && !be.items().getStackInSlot(Assembly.CORE).isEmpty() && !be.items().getStackInSlot(Assembly.slotFor(PartKind.OPTIC)).isEmpty(), "for one catalyst, with the Core and the other parts");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "rifle")
    public void the_rifle_lies_under_the_dome_and_stands_in_the_hologram_as_long_as_the_pistol(GameTestHelper h) {
        h.assertTrue(AssemblerLook.voxel(PISTOL) == 1 && AssemblerLook.fit(PISTOL) == 1 && AssemblerLook.voxel(null) == 1, "the pistol is the measure");
        float voxel = AssemblerLook.voxel(RIFLE);
        h.assertTrue(Math.abs(voxel * AssemblerLook.RIFLE_LENGTH - AssemblerLook.PISTOL_LENGTH) < 1e-4 && Math.abs(AssemblerLook.fit(RIFLE) - voxel / AssemblerLook.RIFLE_UNIT) < 1e-6, "the rifle's voxel is smaller, so it lies as long as the pistol");
        for (PartKind kind : PartKind.values()) {
            h.assertTrue(AssemblerLook.place(PISTOL, kind).equals(AssemblerLook.place(kind)), "the pistol's places are as they were");
            Vec3 place = AssemblerLook.place(RIFLE, kind);
            for (float spread : new float[]{0, 1}) {
                double along = AssemblerLook.DOME.x + place.z * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL * voxel;
                double deep = AssemblerLook.DOME.z + place.y * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL * voxel;
                h.assertTrue(along > 1.5 && along < 14.5 && deep > 1.5 && deep < 9.5, "the rifle's " + kind + " at spread " + spread + " stays under the dome: " + along + ", " + deep);
            }
        }
        h.assertTrue(AssemblerLook.place(RIFLE, PartKind.STOCK).z < AssemblerLook.place(RIFLE, PartKind.GRIP).z && AssemblerLook.place(RIFLE, PartKind.BARREL).z > AssemblerLook.place(RIFLE, PartKind.CELL).z, "stock behind the grip, barrels ahead of the drum");
        double reach = 31.5 * AssemblerLook.HOLO_VOXEL * voxel; // half the rifle's length with its longest stock
        h.assertTrue(AssemblerLook.HOLO.x - reach > 16 && AssemblerLook.HOLO.x + reach < 32 && AssemblerLook.HOLO.z + reach < 11 && AssemblerLook.HOLO.z - reach > 0, "the turning rifle stays over the console, clear of the panel");
        h.succeed();
    }
}
