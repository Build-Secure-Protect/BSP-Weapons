package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerMenu;
import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.parts.FittedChip;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Taking apart a used weapon (WP-15a): the Assembler's WEAPON slot takes a player's weapon (D620), no hopper or pipe reaches
 * any of its slots, and a weapon is held back while it is overheat-locked or reloading (D621), until it settles. What comes
 * back (WP-15b): each part carries the weapon's wear and a weapon built from worn parts is as worn as the most worn (D622),
 * fitted chips come back as chips (D623), and stored energy is lost, a weapon built from parts out of one leaving empty (D625).
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TakeApartGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** A finished pistol in the output, with a catalyst left to pay for taking it apart. */
    private static ItemStackHandler built(int seed) {
        ItemStackHandler inv = AssemblerGameTests.filled("lapis_catalyst");
        Assembly.assemble(inv, RandomSource.create(seed));
        return inv;
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack catalyst() {
        for (var c : ModItems.CATALYST_ITEMS) if (c.getId().getPath().equals("lapis_catalyst")) return new ItemStack(c.get());
        throw new IllegalStateException("no lapis catalyst");
    }

    /** The share of its working life a weapon has used: a weapon stops firing a point short of its durability. */
    private static double share(ItemStack weapon) {
        return weapon.getDamageValue() / (double) (weapon.getMaxDamage() - 1);
    }

    /** The parts in the machine's part slots. */
    private static List<ItemStack> parts(ItemStackHandler inv) {
        List<ItemStack> parts = new ArrayList<>();
        for (int slot : Assembly.PART_SLOTS) if (!inv.getStackInSlot(slot).isEmpty()) parts.add(inv.getStackInSlot(slot));
        return parts;
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void a_part_comes_back_carrying_the_weapons_wear_and_a_weapon_built_from_it_is_as_worn(GameTestHelper h) {
        long now = h.getLevel().getGameTime();
        ItemStackHandler inv = built(11);
        ItemStack gun = inv.getStackInSlot(Assembly.OUTPUT);
        gun.setDamageValue((gun.getMaxDamage() - 1) * 2 / 5);
        double share = share(gun);
        int wear = Assembly.wearOf(gun);
        h.assertTrue(share > 0.3 && wear >= share * PartItem.WEAR_SCALE && wear < share * PartItem.WEAR_SCALE + 1, "the weapon's wear, rounded up: " + wear + " for " + share);
        h.assertTrue(Assembly.takeApart(inv, now) == null, "taken apart");
        List<ItemStack> parts = parts(inv);
        h.assertTrue(parts.size() == 4, "four parts back: " + parts);
        for (ItemStack part : parts) h.assertTrue(PartItem.wearOf(part) == wear && PartItem.usedOf(part), "each part carries the weapon's wear (D622): " + part.getTag());
        h.assertTrue(inv.getStackInSlot(Assembly.CORE).getItem() instanceof CoreItem && (inv.getStackInSlot(Assembly.CORE).getTag() == null || !inv.getStackInSlot(Assembly.CORE).getTag().contains(PartItem.WEAR)), "the Core carries none");
        // built again, as worn as it was, however its new roll sets its durability; round after round it never mends
        double last = share;
        for (int round = 0; round < 6; round++) {
            inv.setStackInSlot(Assembly.ROLL, catalyst());
            h.assertTrue(Assembly.assemble(inv, RandomSource.create(20 + round)) == null, "built again, round " + round);
            ItemStack again = inv.getStackInSlot(Assembly.OUTPUT);
            h.assertTrue(share(again) >= last && Assembly.wearOf(again) >= wear, "built as worn or more, never mended: " + share(again) + " after " + last);
            last = share(again);
            wear = Assembly.wearOf(again);
            inv.setStackInSlot(Assembly.ROLL, catalyst());
            h.assertTrue(Assembly.takeApart(inv, now) == null, "taken apart again, round " + round);
        }
        h.assertTrue(last < 0.5, "and rounding takes no more than a sliver each round: " + last);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void a_worn_out_weapon_gives_worn_out_parts_and_a_whole_one_gives_whole_parts(GameTestHelper h) {
        long now = h.getLevel().getGameTime();
        // worn out: it no longer fires, and nothing built from its parts does
        ItemStackHandler inv = built(13);
        ItemStack gun = inv.getStackInSlot(Assembly.OUTPUT);
        gun.setDamageValue(gun.getMaxDamage() - 1);
        h.assertTrue(Assembly.wearOf(gun) == PartItem.WEAR_SCALE, "a weapon that no longer fires is worn out: " + Assembly.wearOf(gun));
        h.assertTrue(Assembly.takeApart(inv, now) == null, "taken apart");
        for (ItemStack part : parts(inv)) h.assertTrue(PartItem.wearOf(part) == PartItem.WEAR_SCALE, "worn-out parts: " + part.getTag());
        inv.setStackInSlot(Assembly.ROLL, catalyst());
        h.assertTrue(Assembly.assemble(inv, RandomSource.create(3)) == null, "built again");
        ItemStack again = inv.getStackInSlot(Assembly.OUTPUT);
        h.assertTrue(again.getDamageValue() == again.getMaxDamage() - 1, "and it does not fire: " + again.getDamageValue() + " of " + again.getMaxDamage());
        // whole: its parts carry no wear and stack with new ones of the same roll
        ItemStackHandler whole = built(14);
        h.assertTrue(Assembly.wearOf(whole.getStackInSlot(Assembly.OUTPUT)) == 0, "a whole weapon has no wear");
        h.assertTrue(Assembly.takeApart(whole, now) == null, "taken apart");
        for (ItemStack part : parts(whole)) {
            h.assertTrue(PartItem.wearOf(part) == 0 && (part.getTag() == null || !part.getTag().contains(PartItem.WEAR)), "a whole part carries no wear: " + part.getTag());
            PartItem item = (PartItem) part.getItem();
            com.mrgregles.bsp_weapons.parts.PartSpec p = PartItem.specOf(part);
            h.assertTrue(ItemStack.isSameItemSameTags(part, item.takenOut(p.material(), p.rarity(), 0)) && !ItemStack.isSameItemSameTags(part, item.of(p.material(), p.rarity())), "it stacks with a whole part out of another weapon, not with a new one: " + part.getTag());
        }
        h.assertTrue(Assembly.assemble(whole, RandomSource.create(4)) == null && whole.getStackInSlot(Assembly.OUTPUT).getDamageValue() == 0, "and one built from them is whole");
        // a tag claiming more than worn out, or less than whole, is brought back into range
        ItemStack odd = ModItems.part(id("focused_barrel")).of(id("tetrium"), Rarity.NORMAL);
        odd.getOrCreateTag().putInt(PartItem.WEAR, 99999);
        h.assertTrue(PartItem.wearOf(odd) == PartItem.WEAR_SCALE, "too much reads as worn out");
        odd.getOrCreateTag().putInt(PartItem.WEAR, -5);
        h.assertTrue(PartItem.wearOf(odd) == 0, "too little as whole");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void a_weapon_built_from_parts_of_different_wear_is_as_worn_as_the_most_worn(GameTestHelper h) {
        ItemStackHandler inv = AssemblerGameTests.filled("lapis_catalyst");
        int barrel = Assembly.slotFor(com.mrgregles.bsp_weapons.parts.PartKind.BARREL), grip = Assembly.slotFor(com.mrgregles.bsp_weapons.parts.PartKind.GRIP);
        inv.getStackInSlot(barrel).getOrCreateTag().putInt(PartItem.WEAR, 6000);
        inv.getStackInSlot(grip).getOrCreateTag().putInt(PartItem.WEAR, 1500);
        h.assertTrue(Assembly.assemble(inv, RandomSource.create(5)) == null, "built");
        ItemStack gun = inv.getStackInSlot(Assembly.OUTPUT);
        h.assertTrue(gun.getDamageValue() == Assembly.damageFor(6000, gun.getMaxDamage()) && share(gun) >= 0.6 && share(gun) <= 0.6 + 1.0 / (gun.getMaxDamage() - 1), "as worn as the barrel, the most worn: " + share(gun));
        h.assertTrue(Assembly.cannotTakeApart(inv, h.getLevel().getGameTime()) == null && Assembly.takeApart(inv, h.getLevel().getGameTime()) == null, "taken apart");
        for (ItemStack part : parts(inv)) h.assertTrue(PartItem.wearOf(part) >= 6000, "every part now carries the weapon's wear: " + part.getTag());
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void stored_energy_is_lost_and_a_weapon_built_from_parts_out_of_one_leaves_empty(GameTestHelper h) {
        long now = h.getLevel().getGameTime();
        ItemStackHandler inv = built(15);
        ItemStack gun = inv.getStackInSlot(Assembly.OUTPUT);
        h.assertTrue(WeaponEnergy.holdsEnergy(gun) && WeaponEnergy.stored(gun) == WeaponEnergy.capacity(gun) && WeaponEnergy.capacity(gun) > 0, "a pistol built from new parts leaves full, as assembledFull says: " + WeaponEnergy.stored(gun));
        WeaponEnergy.setStored(gun, 0); // drained by firing
        gun.enchant(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, 3);
        h.assertTrue(Assembly.takeApart(inv, now) == null, "taken apart");
        h.assertTrue(Assembly.loadedRounds(gun).isEmpty(), "an energy weapon gives back no rounds");
        for (ItemStack part : parts(inv)) h.assertTrue(!part.isEnchanted(), "no part carries an enchantment: " + part.getTag());
        inv.setStackInSlot(Assembly.ROLL, catalyst());
        h.assertTrue(Assembly.assemble(inv, RandomSource.create(6)) == null, "built again from its parts");
        ItemStack again = inv.getStackInSlot(Assembly.OUTPUT);
        h.assertTrue(WeaponEnergy.holdsEnergy(again) && WeaponEnergy.stored(again) == 0, "it leaves empty: taking a weapon apart never charges it (D625): " + WeaponEnergy.stored(again));
        h.assertTrue(!again.isEnchanted(), "and its enchantments are lost with it");
        // one used part is enough
        ItemStackHandler mixed = AssemblerGameTests.filled("lapis_catalyst");
        int cell = Assembly.slotFor(com.mrgregles.bsp_weapons.parts.PartKind.CELL);
        mixed.getStackInSlot(cell).getOrCreateTag().putBoolean(PartItem.USED, true);
        h.assertTrue(Assembly.assemble(mixed, RandomSource.create(7)) == null && WeaponEnergy.stored(mixed.getStackInSlot(Assembly.OUTPUT)) == 0, "one part out of a weapon is enough to leave it empty");
        h.succeed();
    }

    /** A Laser Pistol of a Core tier, with no chips, as the Enhancer's tests make one. */
    private static ItemStack pistol(int tier) {
        return ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), tier, List.of(
                new PartSpec(com.mrgregles.bsp_weapons.parts.PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(com.mrgregles.bsp_weapons.parts.PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                new PartSpec(com.mrgregles.bsp_weapons.parts.PartKind.GRIP, id("standard_grip"), id("magnatite"), Rarity.NORMAL),
                new PartSpec(com.mrgregles.bsp_weapons.parts.PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void a_higher_core_keeps_a_weapons_wear_so_cycling_cores_through_the_two_machines_never_mends_it(GameTestHelper h) {
        long now = h.getLevel().getGameTime();
        ItemStack gun = pistol(1);
        int lowMax = gun.getMaxDamage();
        gun.setDamageValue((lowMax - 1) * 9 / 10);
        double start = share(gun);
        // the Enhancer's UPGRADE raises the durability; the weapon keeps the share of its life it has used
        ItemStackHandler enh = new ItemStackHandler(com.mrgregles.bsp_weapons.enhancer.Enhancing.SLOTS);
        enh.setStackInSlot(com.mrgregles.bsp_weapons.enhancer.Enhancing.WEAPON, gun);
        enh.setStackInSlot(com.mrgregles.bsp_weapons.enhancer.Enhancing.CORE, ModItems.WEAPON_CORE.get().of(5));
        com.mrgregles.bsp_weapons.enhancer.MachineEnergy energy = new com.mrgregles.bsp_weapons.enhancer.MachineEnergy(100000, 100000, 100000);
        h.assertTrue(com.mrgregles.bsp_weapons.enhancer.Enhancing.upgrade(enh, energy).ok(), "upgraded to Tier V");
        ItemStack up = enh.getStackInSlot(com.mrgregles.bsp_weapons.enhancer.Enhancing.WEAPON);
        h.assertTrue(up.getMaxDamage() > lowMax, "a higher Core raises the durability: " + up.getMaxDamage() + " from " + lowMax);
        h.assertTrue(share(up) >= start, "and the weapon is as worn as it was: " + share(up) + " from " + start);
        // the loop: taken apart, built again with a Tier I Core, upgraded with the Tier V one it gave back, three times over
        double last = share(up);
        ItemStack low = enh.getStackInSlot(com.mrgregles.bsp_weapons.enhancer.Enhancing.CORE).copy(); // the Tier I Core
        for (int round = 0; round < 3; round++) {
            ItemStackHandler asm = new ItemStackHandler(Assembly.SLOTS);
            asm.setStackInSlot(Assembly.ENGRAM, new ItemStack(ModItems.ENGRAMS.get(0).get()));
            asm.setStackInSlot(Assembly.OUTPUT, enh.getStackInSlot(com.mrgregles.bsp_weapons.enhancer.Enhancing.WEAPON).copy());
            asm.setStackInSlot(Assembly.ROLL, catalyst());
            h.assertTrue(Assembly.takeApart(asm, now) == null, "taken apart, round " + round + ": " + Assembly.cannotTakeApart(asm, now));
            ItemStack high = asm.getStackInSlot(Assembly.CORE).copy();
            asm.setStackInSlot(Assembly.CORE, low);
            h.assertTrue(Assembly.assemble(asm, RandomSource.create(round)) == null, "built with the Tier I Core: " + Assembly.cannotAssemble(asm));
            enh.setStackInSlot(com.mrgregles.bsp_weapons.enhancer.Enhancing.WEAPON, asm.getStackInSlot(Assembly.OUTPUT).copy());
            enh.setStackInSlot(com.mrgregles.bsp_weapons.enhancer.Enhancing.CORE, high);
            h.assertTrue(com.mrgregles.bsp_weapons.enhancer.Enhancing.upgrade(enh, energy).ok(), "upgraded again, round " + round);
            ItemStack after = enh.getStackInSlot(com.mrgregles.bsp_weapons.enhancer.Enhancing.WEAPON);
            h.assertTrue(share(after) >= last, "never mended: " + share(after) + " after " + last + ", round " + round);
            last = share(after);
            low = enh.getStackInSlot(com.mrgregles.bsp_weapons.enhancer.Enhancing.CORE).copy();
        }
        // any change of spec keeps the share, down as well as up
        ItemStack down = pistol(5);
        down.setDamageValue((down.getMaxDamage() - 1) / 2);
        double half = share(down);
        com.mrgregles.bsp_weapons.item.WeaponItem.setSpec(down, com.mrgregles.bsp_weapons.item.WeaponItem.specOf(pistol(1)));
        h.assertTrue(share(down) >= half && share(down) <= half + 1.0 / (down.getMaxDamage() - 1) + 1.0 / PartItem.WEAR_SCALE, "a lower durability keeps the share too: " + share(down) + " from " + half);
        ItemStack same = pistol(3);
        same.setDamageValue(7);
        com.mrgregles.bsp_weapons.item.WeaponItem.setSpec(same, com.mrgregles.bsp_weapons.item.WeaponItem.specOf(pistol(3)));
        h.assertTrue(same.getDamageValue() == 7, "a change that leaves the durability as it was leaves the damage as it was: " + same.getDamageValue());
        h.assertTrue(Assembly.rescaled(5, 0, 300) == 5 && Assembly.rescaled(5, 300, 0) == 5 && Assembly.rescaled(299, 300, 1000) == 999 && Assembly.rescaled(1, 1000, 300) == 1, "the edges: no durability before or after keeps the damage, worn out stays worn out, a sliver stays a point");
        h.assertTrue(Assembly.rescaled(Assembly.rescaled(50, 101, 1), 1, 101) == 50, "passing through a durability of one never mends: " + Assembly.rescaled(Assembly.rescaled(50, 101, 1), 1, 101));
        ItemStack whole = pistol(1);
        com.mrgregles.bsp_weapons.item.WeaponItem.setSpec(whole, com.mrgregles.bsp_weapons.item.WeaponItem.specOf(pistol(5)));
        h.assertTrue(whole.getDamageValue() == 0, "and a whole weapon stays whole");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void a_weapons_wear_is_its_share_of_life_used_rounded_up_at_every_point(GameTestHelper h) {
        ItemStack gun = pistol(3);
        int max = gun.getMaxDamage();
        long life = max - 1;
        for (int d = 0; d <= life; d++) {
            gun.setDamageValue(d);
            long w = Assembly.wearOf(gun);
            h.assertTrue(w * life >= (long) d * PartItem.WEAR_SCALE && (w == 0 || (w - 1) * life < (long) d * PartItem.WEAR_SCALE), "wear rounded up at damage " + d + " of " + max + ": " + w);
            int back = Assembly.damageFor((int) w, max);
            h.assertTrue(back >= d && back <= life, "and a weapon built from it is as worn, at damage " + d + ": " + back);
        }
        gun.setDamageValue(max + 50);
        h.assertTrue(Assembly.wearOf(gun) == PartItem.WEAR_SCALE, "damage past the end reads as worn out");
        // spot checks where rounding down would differ
        h.assertTrue(Assembly.damageFor(1, 1001) == 1 && Assembly.damageFor(PartItem.WEAR_SCALE, 1) == 0 && Assembly.damageFor(5000, 0) == 0, "the edges: the least wear, a weapon of one point, none");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void fitted_chips_come_back_as_chips_on_top_of_the_machine(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        WeaponAssemblerBlockEntity be = (WeaponAssemblerBlockEntity) h.getBlockEntity(at);
        AABB around = new AABB(h.absolutePos(at)).inflate(3);
        try {
            List<FittedChip> chips = List.of(new FittedChip(id("piercing"), Rarity.RARE, 9), new FittedChip(id("coolant"), Rarity.S, 3));
            ItemStack gun = ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 5, List.of(
                    new PartSpec(com.mrgregles.bsp_weapons.parts.PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                    new PartSpec(com.mrgregles.bsp_weapons.parts.PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                    new PartSpec(com.mrgregles.bsp_weapons.parts.PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                    new PartSpec(com.mrgregles.bsp_weapons.parts.PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, chips));
            be.items().setStackInSlot(Assembly.OUTPUT, gun);
            be.items().setStackInSlot(Assembly.ROLL, catalyst());
            for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) e.discard();
            String why = be.run(Assembly.OP_TAKE_APART, RandomSource.create(1));
            h.assertTrue(why == null, "taken apart: " + why);
            List<FittedChip> back = new ArrayList<>();
            List<ItemEntity> dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, around);
            for (ItemEntity e : dropped) {
                FittedChip c = AugmentChipItem.chipOf(e.getItem());
                h.assertTrue(c != null, "only chips come out of an energy weapon: " + e.getItem());
                for (int i = 0; i < e.getItem().getCount(); i++) back.add(c);
            }
            h.assertTrue(back.size() == 2 && back.containsAll(chips), "each chip comes back with its own roll and points (D623): " + back);
            // a chip with no points left is gone, as it is from a weapon
            ItemStack spent = ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 5, List.of(), Rarity.NORMAL,
                    List.of(new FittedChip(id("piercing"), Rarity.NORMAL, 0), new FittedChip(id("coolant"), Rarity.NORMAL, 2))));
            List<ItemStack> out = Assembly.fittedChips(spent);
            h.assertTrue(out.size() == 1 && new FittedChip(id("coolant"), Rarity.NORMAL, 2).equals(AugmentChipItem.chipOf(out.get(0))), "a spent chip does not come back: " + out);
            h.assertTrue(Assembly.fittedChips(new ItemStack(Items.STICK)).isEmpty(), "and nothing from no weapon");
            // a chip claiming more points than its augment's data gives comes back with the data's
            ItemStack forged = ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 5, List.of(), Rarity.NORMAL, List.of(new FittedChip(id("piercing"), Rarity.NORMAL, 200))));
            int most = com.mrgregles.bsp_weapons.data.WeaponData.augment(id("piercing")).durability();
            h.assertTrue(most < 200 && AugmentChipItem.chipOf(Assembly.fittedChips(forged).get(0)).durability() == most, "a chip comes back with no more points than its data gives: " + Assembly.fittedChips(forged));
        } finally {
            for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) e.discard();
            h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void a_players_weapon_goes_in_the_weapon_slot_by_hand_and_no_hopper_reaches_the_machine(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        WeaponAssemblerBlockEntity be = (WeaponAssemblerBlockEntity) h.getBlockEntity(at);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            WeaponAssemblerMenu menu = new WeaponAssemblerMenu(1, p.getInventory(), be);
            ItemStack gun = built(3).getStackInSlot(Assembly.OUTPUT).copy();
            h.assertTrue(menu.slots.get(Assembly.OUTPUT).mayPlace(gun), "the WEAPON slot takes a weapon put in by hand (D620)");
            h.assertTrue(!menu.slots.get(Assembly.OUTPUT).mayPlace(new ItemStack(Items.STICK)) && !menu.slots.get(Assembly.OUTPUT).mayPlace(ModItems.WEAPON_CORE.get().of(1)), "and nothing that is no weapon");
            h.assertTrue(menu.slots.get(Assembly.OUTPUT).getMaxStackSize() == 1, "one weapon at a time");
            // shift-clicked from the inventory, a weapon finds the WEAPON slot
            net.minecraft.world.item.Item kind = gun.getItem();
            p.getInventory().setItem(9, gun);
            menu.quickMoveStack(p, Assembly.SLOTS); // the first of the inventory's slots in the menu
            h.assertTrue(be.items().getStackInSlot(Assembly.OUTPUT).getItem() == kind && p.getInventory().getItem(9).isEmpty(), "a weapon shift-clicked goes into the WEAPON slot: " + be.items().getStackInSlot(Assembly.OUTPUT));
            // no hopper or pipe reaches the machine, from any side
            for (Direction d : Direction.values()) h.assertTrue(!be.getCapability(ForgeCapabilities.ITEM_HANDLER, d).isPresent(), "no item handler on the " + d + " side");
            h.assertTrue(!be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent(), "nor sideless");
            // put in by hand, taken apart by the machine
            for (var c : ModItems.CATALYST_ITEMS) if (c.getId().getPath().equals("lapis_catalyst")) be.items().setStackInSlot(Assembly.ROLL, new ItemStack(c.get()));
            String why = be.run(Assembly.OP_TAKE_APART, RandomSource.create(1));
            h.assertTrue(why == null && be.items().getStackInSlot(Assembly.OUTPUT).isEmpty() && be.items().getStackInSlot(Assembly.CORE).getItem() instanceof CoreItem
                    && !be.items().getStackInSlot(Assembly.slotFor(PartKind.BARREL)).isEmpty(), "a weapon put in by hand is taken apart: " + why);
        } finally {
            p.discard();
            h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void a_weapon_is_held_back_while_it_is_overheat_locked_or_reloading_until_it_settles(GameTestHelper h) {
        long now = h.getLevel().getGameTime();
        // overheat-locked: held back until the lock ends
        ItemStackHandler inv = built(4);
        ItemStack gun = inv.getStackInSlot(Assembly.OUTPUT);
        CompoundTag t = gun.getOrCreateTag();
        t.putLong(Firing.LOCKED_UNTIL, now + 50);
        h.assertTrue(Assembly.LOCKED.equals(Assembly.cannotTakeApart(inv, now)), "locked: held back: " + Assembly.cannotTakeApart(inv, now));
        h.assertTrue(Assembly.LOCKED.equals(Assembly.takeApart(inv, now)) && !inv.getStackInSlot(Assembly.OUTPUT).isEmpty() && inv.getStackInSlot(Assembly.CORE).isEmpty(), "and nothing comes out of it");
        h.assertTrue(Assembly.cannotTakeApart(inv, now + 50) == null && Assembly.takeApart(inv, now + 50) == null && inv.getStackInSlot(Assembly.CORE).getItem() instanceof CoreItem, "cooled, it is taken apart");
        // reloading: held back until the reload ends
        ItemStackHandler second = built(5);
        CompoundTag t2 = second.getStackInSlot(Assembly.OUTPUT).getOrCreateTag();
        t2.putLong(Firing.RELOAD_UNTIL, now + 30);
        t2.putLong(Firing.RELOAD_FOR, 30);
        h.assertTrue(Assembly.RELOADING.equals(Assembly.cannotTakeApart(second, now + 29)) && Assembly.RELOADING.equals(Assembly.takeApart(second, now + 29)) && !second.getStackInSlot(Assembly.OUTPUT).isEmpty(), "reloading: held back");
        h.assertTrue(Assembly.takeApart(second, now + 30) == null, "the reload over, it is taken apart");
        // a lock stamped by a clock far ahead (a weapon from another world) holds it back no longer than its own lock
        ItemStackHandler third = built(6);
        ItemStack far = third.getStackInSlot(Assembly.OUTPUT);
        far.getOrCreateTag().putLong(Firing.LOCKED_UNTIL, now + 1_000_000_000L);
        int lock = Firing.overheatLockTicks(far);
        h.assertTrue(Assembly.LOCKED.equals(Assembly.takeApart(third, now)), "locked by its stamp at first");
        h.assertTrue(far.getTag().getLong(Firing.LOCKED_UNTIL) <= now + lock, "the stamp is brought back to its own lock's length: " + (far.getTag().getLong(Firing.LOCKED_UNTIL) - now) + " against " + lock);
        h.assertTrue(Assembly.takeApart(third, now + lock) == null, "and once that has passed it is taken apart");
        // a used weapon with nothing pending: heat, a last shot and wear do not hold it back
        ItemStackHandler fourth = built(7);
        ItemStack used = fourth.getStackInSlot(Assembly.OUTPUT);
        used.getOrCreateTag().putDouble(Firing.HEAT, 20);
        used.getOrCreateTag().putLong(Firing.HEAT_AT, now - 5);
        used.getOrCreateTag().putLong(Firing.LAST_SHOT, now - 5);
        used.setDamageValue(40);
        h.assertTrue(Assembly.cannotTakeApart(fourth, now) == null && Assembly.takeApart(fourth, now) == null, "a used weapon, settled, is taken apart");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void a_weapon_put_in_with_another_worlds_clock_is_brought_back_at_once(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        WeaponAssemblerBlockEntity be = (WeaponAssemblerBlockEntity) h.getBlockEntity(at);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            WeaponAssemblerMenu menu = new WeaponAssemblerMenu(1, p.getInventory(), be);
            ItemStack gun = built(9).getStackInSlot(Assembly.OUTPUT).copy();
            long now = h.getLevel().getGameTime();
            gun.getOrCreateTag().putLong(Firing.LOCKED_UNTIL, now + 1_000_000_000L);
            int lock = Firing.overheatLockTicks(gun);
            menu.slots.get(Assembly.OUTPUT).set(gun); // put in by hand
            long until = be.items().getStackInSlot(Assembly.OUTPUT).getTag().getLong(Firing.LOCKED_UNTIL);
            h.assertTrue(until <= now + lock && until > now, "its lock is brought back to its own length as it goes in, so the screen and the machine agree: " + (until - now) + " against " + lock);
        } finally {
            p.discard();
            h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void the_machine_holds_back_a_locked_weapon_put_in_by_hand(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        WeaponAssemblerBlockEntity be = (WeaponAssemblerBlockEntity) h.getBlockEntity(at);
        try {
            ItemStackHandler inv = built(8);
            for (int i = 0; i < Assembly.SLOTS; i++) be.items().setStackInSlot(i, inv.getStackInSlot(i).copy());
            be.items().getStackInSlot(Assembly.OUTPUT).getOrCreateTag().putLong(Firing.LOCKED_UNTIL, h.getLevel().getGameTime() + 200);
            String why = be.run(Assembly.OP_TAKE_APART, RandomSource.create(1));
            h.assertTrue(Assembly.LOCKED.equals(why) && !be.items().getStackInSlot(Assembly.OUTPUT).isEmpty() && !be.working(), "the machine refuses, by the world's clock, and its arms stay still: " + why);
            // a lock that ended a tick ago holds nothing back: the machine reads the world's clock, not a stale one
            be.items().getStackInSlot(Assembly.OUTPUT).getOrCreateTag().putLong(Firing.LOCKED_UNTIL, h.getLevel().getGameTime() - 1);
            String after = be.run(Assembly.OP_TAKE_APART, RandomSource.create(1));
            h.assertTrue(after == null && be.items().getStackInSlot(Assembly.OUTPUT).isEmpty(), "a lock that has ended holds nothing back: " + after);
        } finally {
            h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart")
    public void only_a_look_under_way_holds_the_arms_and_only_the_two_keys_run(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        WeaponAssemblerBlockEntity be = (WeaponAssemblerBlockEntity) h.getBlockEntity(at);
        AABB around = new AABB(h.absolutePos(at)).inflate(3);
        try {
            long now = h.getLevel().getGameTime();
            CompoundTag tag = be.saveWithoutMetadata();
            tag.putLong("WorkingUntil", now + WeaponAssemblerBlockEntity.WORKING_TICKS);
            be.load(tag);
            h.assertTrue(be.working() && Assembly.BUSY.equals(be.run(Assembly.OP_TAKE_APART, RandomSource.create(1))), "a look just begun holds the arms");
            tag.putLong("WorkingUntil", now + 100_000);
            be.load(tag);
            h.assertTrue(!be.working(), "a machine brought from a world whose clock ran ahead is not at work for ever");
            ItemStack loaded = ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 5, List.of(
                    new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                    new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                    new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                    new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, List.of(new FittedChip(id("piercing"), Rarity.RARE, 9))));
            be.items().setStackInSlot(Assembly.OUTPUT, loaded);
            be.items().setStackInSlot(Assembly.ROLL, catalyst());
            for (int forged : new int[] {2, -1, 127}) {
                String why = be.run(forged, RandomSource.create(1));
                h.assertTrue(Assembly.NO_SUCH_OPERATION.equals(why) && be.items().getStackInSlot(Assembly.OUTPUT) == loaded && !be.items().getStackInSlot(Assembly.ROLL).isEmpty(), "a click naming no operation (" + forged + ") is refused and the weapon stays whole: " + why);
            }
            be.items().setStackInSlot(Assembly.OUTPUT, ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 5, List.of(
                    new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                    new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                    new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                    new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, List.of())));
            be.items().setStackInSlot(Assembly.ROLL, catalyst());
            String why = be.run(Assembly.OP_TAKE_APART, RandomSource.create(1));
            h.assertTrue(why == null, "and TAKE APART runs: " + why);
        } finally {
            for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) e.discard();
            h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }
}
