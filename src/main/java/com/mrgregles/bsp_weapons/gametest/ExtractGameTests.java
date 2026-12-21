package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.enhancer.Enhancing;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlock;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerMenu;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.EnhancerActionPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.FittedChip;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * EXTRACT at the Weapon Enhancer (WP-15c; D628 to D633, D635 R2, R3, R6): a plain Book in BOOK takes the chosen
 * enchantment off the weapon at its level and comes out an Enchanted Book in the same slot, for the fit charge; a curse
 * stays; no chip wears; the weapon keeps all else; one Book at a time, by hand only; the ring at work refuses it.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class ExtractGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation UNBREAKING = new ResourceLocation("unbreaking"), MENDING = new ResourceLocation("mending"), VANISHING = new ResourceLocation("vanishing_curse"), FIRE = new ResourceLocation("fire_aspect");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static String key(Component c) {
        return c == null ? null : c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    private static String refusal(String key) {
        return "enhance." + BspWeapons.MODID + "." + key;
    }

    /** A worn Tier III Laser Pistol with a Piercing chip, half charged, with Unbreaking III, Mending and Curse of Vanishing. */
    private static ItemStack gun() {
        ItemStack gun = ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 3, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("magnatite"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.RARE, List.of(new FittedChip(id("piercing"), Rarity.RARE, 9))));
        gun.setDamageValue(37);
        WeaponEnergy.setStored(gun, WeaponEnergy.capacity(gun) / 2);
        gun.enchant(Enchantments.UNBREAKING, 3);
        gun.enchant(Enchantments.MENDING, 1);
        gun.enchant(Enchantments.VANISHING_CURSE, 1);
        return gun;
    }

    private static ItemStackHandler inv(ItemStack weapon, ItemStack book) {
        ItemStackHandler inv = new ItemStackHandler(Enhancing.SLOTS);
        inv.setStackInSlot(Enhancing.WEAPON, weapon);
        inv.setStackInSlot(Enhancing.BOOK, book);
        return inv;
    }

    private static MachineEnergy charged() {
        return new MachineEnergy(20000, 1000, 20000);
    }

    /** The weapon's tag without its enchantments: what EXTRACT must leave as it was. */
    private static CompoundTag rest(ItemStack gun) {
        CompoundTag t = gun.getOrCreateTag().copy();
        t.remove("Enchantments");
        return t;
    }

    private static List<ResourceLocation> ids(Map<Enchantment, Integer> map) {
        List<ResourceLocation> out = new ArrayList<>();
        for (Enchantment e : map.keySet()) out.add(net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getKey(e));
        return out;
    }

    @GameTest(template = EMPTY, batch = "extract")
    public void extract_takes_the_chosen_enchantment_into_the_book_and_the_weapon_keeps_all_else(GameTestHelper h) {
        ItemStack gun = gun();
        CompoundTag before = rest(gun);
        ItemStackHandler inv = inv(gun, new ItemStack(Items.BOOK));
        MachineEnergy energy = charged();
        h.assertTrue(ids(Enhancing.enchantments(inv)).equals(List.of(UNBREAKING, MENDING, VANISHING)) && Enhancing.anyToExtract(inv), "the weapon's list, in its own order: " + ids(Enhancing.enchantments(inv)));
        h.assertTrue(Enhancing.cannotExtract(inv, energy, UNBREAKING) == null, "Unbreaking can be taken: " + key(Enhancing.cannotExtract(inv, energy, UNBREAKING)));
        Enhancing.Report r = Enhancing.run(Enhancing.OP_EXTRACT, inv, energy, 0, UNBREAKING);
        h.assertTrue(r.ok(), "extracted: " + key(r.message()));
        ItemStack book = inv.getStackInSlot(Enhancing.BOOK);
        Map<Enchantment, Integer> stored = EnchantmentHelper.deserializeEnchantments(EnchantedBookItem.getEnchantments(book));
        h.assertTrue(book.is(Items.ENCHANTED_BOOK) && book.getCount() == 1 && stored.size() == 1 && stored.get(Enchantments.UNBREAKING) == 3, "the Book is an Enchanted Book of Unbreaking III, in the same slot (D629): " + book.getTag());
        ItemStack after = inv.getStackInSlot(Enhancing.WEAPON);
        h.assertTrue(ids(EnchantmentHelper.getEnchantments(after)).equals(List.of(MENDING, VANISHING)) && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.MENDING, after) == 1, "the rest stay, in order (D630): " + ids(EnchantmentHelper.getEnchantments(after)));
        h.assertTrue(rest(after).equals(before), "and all else the weapon carries is as it was: its wear, charge, chips, roll (R6, D633): " + rest(after) + " / " + before);
        h.assertTrue(WeaponItem.specOf(after).augments().equals(List.of(new FittedChip(id("piercing"), Rarity.RARE, 9))) && after.getDamageValue() == 37, "the chip wore no point (D633) and the wear is as it was");
        h.assertTrue(energy.getEnergyStored() == 20000 - Enhancing.fitCost() && Enhancing.fitCost() == 400, "the fit charge, 400 FE, is spent (D632): " + energy.getEnergyStored());
        // the next, once the Enchanted Book is taken out and another Book put in
        h.assertTrue(key(Enhancing.cannotExtract(inv, energy, MENDING)).equals(refusal("book_full")), "a filled book waits to be taken out first (R2)");
        inv.setStackInSlot(Enhancing.BOOK, new ItemStack(Items.BOOK));
        h.assertTrue(Enhancing.extract(inv, energy, MENDING) == null, "Mending next");
        h.assertTrue(ids(EnchantmentHelper.getEnchantments(inv.getStackInSlot(Enhancing.WEAPON))).equals(List.of(VANISHING)) && !Enhancing.anyToExtract(inv), "only the curse is left, and nothing to take");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "extract")
    public void extract_edits_the_weapons_list_in_place_keeping_what_the_game_no_longer_knows(GameTestHelper h) {
        ItemStack gun = ModItems.weapon(id("laser_pistol")).of(WeaponItem.specOf(gun()));
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        list.add(EnchantmentHelper.storeEnchantment(UNBREAKING, 3));
        list.add(EnchantmentHelper.storeEnchantment(new ResourceLocation("gone_mod", "gone"), 2)); // a mod since removed
        list.add(EnchantmentHelper.storeEnchantment(UNBREAKING, 1)); // a second entry, as a command can make
        list.add(EnchantmentHelper.storeEnchantment(MENDING, 1));
        gun.getOrCreateTag().put(ItemStack.TAG_ENCH, list);
        h.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.UNBREAKING, gun) == 3, "the game reads the first entry: III");
        ItemStackHandler inv = inv(gun, new ItemStack(Items.BOOK));
        h.assertTrue(Enhancing.extract(inv, charged(), UNBREAKING) == null, "extracted");
        Map<Enchantment, Integer> stored = EnchantmentHelper.deserializeEnchantments(EnchantedBookItem.getEnchantments(inv.getStackInSlot(Enhancing.BOOK)));
        h.assertTrue(stored.get(Enchantments.UNBREAKING) == 3, "the book takes the level the weapon used, III: " + stored);
        net.minecraft.nbt.ListTag left = inv.getStackInSlot(Enhancing.WEAPON).getEnchantmentTags();
        net.minecraft.nbt.ListTag expected = new net.minecraft.nbt.ListTag();
        expected.add(EnchantmentHelper.storeEnchantment(new ResourceLocation("gone_mod", "gone"), 2));
        expected.add(EnchantmentHelper.storeEnchantment(MENDING, 1));
        h.assertTrue(left.equals(expected), "every Unbreaking entry leaves; the unknown one and Mending stay as they were, in order: " + left);
        // the last one taken, the weapon has no list left
        inv.setStackInSlot(Enhancing.BOOK, new ItemStack(Items.BOOK));
        ItemStack single = gun();
        single.removeTagKey(ItemStack.TAG_ENCH);
        single.enchant(Enchantments.MENDING, 1);
        ItemStackHandler one = inv(single, new ItemStack(Items.BOOK));
        h.assertTrue(Enhancing.extract(one, charged(), MENDING) == null && !one.getStackInSlot(Enhancing.WEAPON).getOrCreateTag().contains(ItemStack.TAG_ENCH) && !one.getStackInSlot(Enhancing.WEAPON).isEnchanted(), "the last taken, no list is left");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "extract")
    public void extract_refuses_with_a_reason_and_changes_nothing(GameTestHelper h) {
        MachineEnergy energy = charged();
        h.assertTrue(key(Enhancing.cannotExtract(inv(ItemStack.EMPTY, new ItemStack(Items.BOOK)), energy, UNBREAKING)).equals(refusal("no_weapon")), "no weapon");
        ItemStack gun = gun();
        CompoundTag whole = gun.getOrCreateTag().copy();
        ItemStackHandler none = inv(gun, ItemStack.EMPTY);
        h.assertTrue(key(Enhancing.cannotExtract(none, energy, UNBREAKING)).equals(refusal("no_book")), "no Book");
        ItemStackHandler other = inv(gun, new ItemStack(Items.PAPER));
        h.assertTrue(key(Enhancing.cannotExtract(other, energy, UNBREAKING)).equals(refusal("no_book")), "paper is no Book");
        ItemStack two = new ItemStack(Items.BOOK, 2);
        h.assertTrue(key(Enhancing.cannotExtract(inv(gun, two), energy, UNBREAKING)).equals(refusal("one_book_at_a_time")), "two Books at once (a stack put in by a mod) are refused");
        ItemStackHandler inv = inv(gun, new ItemStack(Items.BOOK));
        h.assertTrue(key(Enhancing.cannotExtract(inv, energy, null)).equals(refusal("no_enchantment")), "nothing chosen");
        h.assertTrue(key(Enhancing.cannotExtract(inv, energy, FIRE)).equals(refusal("no_enchantment")), "an enchantment the weapon does not hold");
        h.assertTrue(key(Enhancing.cannotExtract(inv, energy, new ResourceLocation("bsp_weapons", "no_such"))).equals(refusal("no_enchantment")), "an id that names nothing");
        h.assertTrue(key(Enhancing.cannotExtract(inv, energy, VANISHING)).equals(refusal("curse")), "a curse cannot be taken off (D631)");
        MachineEnergy low = new MachineEnergy(20000, 1000, Enhancing.fitCost() - 1);
        Component lowWhy = Enhancing.cannotExtract(inv, low, UNBREAKING);
        h.assertTrue(key(lowWhy).equals(refusal("no_power_extract")) && ((TranslatableContents) lowWhy.getContents()).getArgs()[0].equals("400"), "not enough charge names what EXTRACT needs");
        for (ResourceLocation tried : new ResourceLocation[] {VANISHING, FIRE, null}) h.assertTrue(Enhancing.run(Enhancing.OP_EXTRACT, inv, energy, 0, tried).message() != null, "refused: " + tried);
        h.assertTrue(Enhancing.extract(inv, low, UNBREAKING) != null, "refused for charge");
        h.assertTrue(gun.getTag().equals(whole) && inv.getStackInSlot(Enhancing.BOOK).is(Items.BOOK) && inv.getStackInSlot(Enhancing.BOOK).getCount() == 1 && energy.getEnergyStored() == 20000 && low.getEnergyStored() == Enhancing.fitCost() - 1,
                "and nothing changed: the weapon, the Book, the charge");
        // a weapon without enchantments has nothing to take
        ItemStack plain = ModItems.weapon(id("laser_pistol")).of(WeaponItem.specOf(gun));
        ItemStackHandler bare = inv(plain, new ItemStack(Items.BOOK));
        h.assertTrue(Enhancing.enchantments(bare).isEmpty() && !Enhancing.anyToExtract(bare) && key(Enhancing.cannotExtract(bare, energy, UNBREAKING)).equals(refusal("no_enchantment")), "a weapon with none");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "extract")
    public void the_book_slot_takes_one_plain_book_by_hand_and_an_old_machine_gains_it(GameTestHelper h) {
        h.assertTrue(Enhancing.fits(Enhancing.BOOK, new ItemStack(Items.BOOK)) && !Enhancing.fits(Enhancing.BOOK, EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(Enchantments.MENDING, 1)))
                && !Enhancing.fits(Enhancing.BOOK, new ItemStack(Items.PAPER)) && !Enhancing.fits(Enhancing.BOOK, gun()), "BOOK takes a plain Book and nothing else, an Enchanted Book included (R2)");
        h.assertTrue(!Enhancing.fits(Enhancing.CHIP_IN, new ItemStack(Items.BOOK)) && !Enhancing.fits(Enhancing.REPAIR, new ItemStack(Items.BOOK)), "and no other slot takes a Book");
        BlockPos at = new BlockPos(3, 2, 3);
        WeaponEnhancerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(at);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            h.assertTrue(be.items().getSlots() == Enhancing.SLOTS && be.items().getSlotLimit(Enhancing.BOOK) == 1, "five slots, BOOK holding one");
            WeaponEnhancerMenu menu = new WeaponEnhancerMenu(1, p.getInventory(), be);
            h.assertTrue(menu.slots.get(Enhancing.BOOK).mayPlace(new ItemStack(Items.BOOK)) && !menu.slots.get(Enhancing.BOOK).mayPlace(new ItemStack(Items.ENCHANTED_BOOK)), "the menu's BOOK takes a Book, not an Enchanted Book");
            // shift-clicked, a stack of Books puts one in BOOK and keeps the rest
            p.getInventory().setItem(9, new ItemStack(Items.BOOK, 5));
            menu.quickMoveStack(p, Enhancing.SLOTS);
            h.assertTrue(be.items().getStackInSlot(Enhancing.BOOK).getCount() == 1 && p.getInventory().getItem(9).getCount() == 4, "one Book goes in, four stay: " + be.items().getStackInSlot(Enhancing.BOOK) + " / " + p.getInventory().getItem(9));
            // the machine's own store holds one too, whatever puts them in
            be.items().setStackInSlot(Enhancing.BOOK, ItemStack.EMPTY);
            ItemStack rest = be.items().insertItem(Enhancing.BOOK, new ItemStack(Items.BOOK, 5), false);
            h.assertTrue(be.items().getStackInSlot(Enhancing.BOOK).getCount() == 1 && rest.getCount() == 4, "the store takes one of five: " + rest);
            // no hopper or pipe reaches it
            for (Direction d : Direction.values()) h.assertTrue(!be.getCapability(ForgeCapabilities.ITEM_HANDLER, d).isPresent(), "no item handler on the " + d + " side");
            // a machine saved with four slots loads into five, keeping what it held
            CompoundTag old = new CompoundTag();
            ItemStackHandler four = new ItemStackHandler(4);
            four.setStackInSlot(Enhancing.REPAIR, new ItemStack(Items.IRON_INGOT, 3));
            old.put("Items", four.serializeNBT());
            old.putInt("Energy", 0);
            be.load(old);
            h.assertTrue(be.items().getSlots() == Enhancing.SLOTS && be.items().getStackInSlot(Enhancing.REPAIR).getCount() == 3 && be.items().getStackInSlot(Enhancing.BOOK).isEmpty(), "an old machine has its BOOK slot and keeps its ingots: " + be.items().getSlots());
            // broken, it drops what is in BOOK
            be.items().setStackInSlot(Enhancing.BOOK, new ItemStack(Items.BOOK));
            net.minecraft.world.phys.AABB around = new net.minecraft.world.phys.AABB(h.absolutePos(at)).inflate(3);
            for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around)) e.discard();
            h.getLevel().destroyBlock(h.absolutePos(at), true);
            boolean dropped = false;
            for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around)) { if (e.getItem().is(Items.BOOK)) dropped = true; e.discard(); }
            h.assertTrue(dropped, "a broken machine drops the Book in BOOK");
        } finally {
            p.discard();
            h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "extract")
    public void the_machine_extracts_by_the_packet_once_and_refuses_while_the_ring_is_at_work(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        WeaponEnhancerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(at);
        try {
            be.energy().set(be.energy().getMaxEnergyStored());
            be.items().setStackInSlot(Enhancing.WEAPON, gun());
            be.items().setStackInSlot(Enhancing.BOOK, new ItemStack(Items.BOOK));
            int full = be.energy().getEnergyStored();
            // the packet carries the enchantment by its id, and none as none
            for (EnhancerActionPacket sent : new EnhancerActionPacket[] {new EnhancerActionPacket(h.absolutePos(at), Enhancing.OP_EXTRACT, 0, UNBREAKING), new EnhancerActionPacket(h.absolutePos(at), Enhancing.FIT, 1)}) {
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                sent.encode(buf);
                EnhancerActionPacket back = EnhancerActionPacket.decode(buf);
                h.assertTrue(back.equals(sent), "the packet round-trips: " + back + " / " + sent);
            }
            h.assertTrue(Integer.parseInt(WeaponsNetwork.PROTOCOL) >= 13, "the packet changed, so the protocol did: 13 or later");
            // the packet as the server receives it: for a player with this machine's screen open, in reach
            ServerPlayer p = TestPlayers.mockServerPlayer(h);
            Enhancing.Report r;
            try {
                BlockPos abs = h.absolutePos(at);
                p.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() + 2.5);
                EnhancerActionPacket click = new EnhancerActionPacket(abs, Enhancing.OP_EXTRACT, 0, UNBREAKING);
                h.assertTrue(click.apply(p) == null && be.items().getStackInSlot(Enhancing.BOOK).is(Items.BOOK), "with no screen open the click does nothing");
                p.containerMenu = new WeaponEnhancerMenu(1, p.getInventory(), be);
                h.assertTrue(new EnhancerActionPacket(abs.above(5), Enhancing.OP_EXTRACT, 0, UNBREAKING).apply(p) == null && be.items().getStackInSlot(Enhancing.BOOK).is(Items.BOOK), "nor for another position");
                r = click.apply(p);
            } finally {
                p.discard();
            }
            h.assertTrue(r != null && r.ok() && be.working() && be.lastOperation() == Enhancing.OP_EXTRACT, "extracted by the packet, and the ring runs as for every operation (R5): " + (r == null ? null : key(r.message())));
            h.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.UNBREAKING, be.items().getStackInSlot(Enhancing.WEAPON)) == 0, "the enchantment the packet named left the weapon");
            h.assertTrue(be.items().getStackInSlot(Enhancing.BOOK).is(Items.ENCHANTED_BOOK) && be.energy().getEnergyStored() == full - Enhancing.fitCost(), "the book is filled and the charge spent");
            // the ring still at work: a second Book waits for it
            be.items().setStackInSlot(Enhancing.BOOK, new ItemStack(Items.BOOK));
            Enhancing.Report busy = be.run(Enhancing.OP_EXTRACT, 0, MENDING);
            h.assertTrue(!busy.ok() && key(busy.message()).equals(refusal("busy")) && be.items().getStackInSlot(Enhancing.BOOK).is(Items.BOOK) && be.energy().getEnergyStored() == full - Enhancing.fitCost() && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.MENDING, be.items().getStackInSlot(Enhancing.WEAPON)) == 1,
                    "the ring is at work: refused, nothing taken (R3): " + key(busy.message()));
            // once the work is over, it runs
            h.runAfterDelay(WeaponEnhancerBlockEntity.WORKING_TICKS + 1, () -> {
                try {
                    Enhancing.Report later = be.run(Enhancing.OP_EXTRACT, 0, MENDING);
                    h.assertTrue(later.ok() && be.items().getStackInSlot(Enhancing.BOOK).is(Items.ENCHANTED_BOOK), "after the work, Mending is taken: " + key(later.message()));
                } finally {
                    h.getLevel().destroyBlock(h.absolutePos(at), false);
                }
                h.succeed();
            });
        } catch (RuntimeException e) {
            h.getLevel().destroyBlock(h.absolutePos(at), false);
            throw e;
        }
    }

    /** An alias the registry follows, as a mod's rename leaves one (ForgeRegistry keeps them in a private map, filled before the registries lock). */
    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, ResourceLocation> aliases() throws ReflectiveOperationException {
        java.lang.reflect.Field f = net.minecraftforge.registries.ForgeRegistry.class.getDeclaredField("aliases");
        f.setAccessible(true);
        return (Map<ResourceLocation, ResourceLocation>) f.get(net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS);
    }

    @GameTest(template = EMPTY, batch = "extract")
    public void extract_reads_an_entry_under_a_renamed_id_as_the_game_does(GameTestHelper h) throws ReflectiveOperationException {
        ResourceLocation old = id("test_old_unbreaking");
        Map<ResourceLocation, ResourceLocation> aliases = aliases();
        aliases.put(old, UNBREAKING);
        try {
            // a weapon enchanted under the old name: the game lists it as Unbreaking III, the screen sends Unbreaking's own id
            ItemStack gun = ModItems.weapon(id("laser_pistol")).of(WeaponItem.specOf(gun()));
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            list.add(EnchantmentHelper.storeEnchantment(old, 3));
            list.add(EnchantmentHelper.storeEnchantment(MENDING, 1));
            gun.getOrCreateTag().put("Enchantments", list);
            h.assertTrue(ids(EnchantmentHelper.getEnchantments(gun)).equals(List.of(UNBREAKING, MENDING)) && EnchantmentHelper.getEnchantments(gun).get(Enchantments.UNBREAKING) == 3, "the game lists the old name as Unbreaking III, as the screen does");
            ItemStackHandler inv = inv(gun, new ItemStack(Items.BOOK));
            h.assertTrue(Enhancing.extract(inv, charged(), UNBREAKING) == null, "taken");
            Map<Enchantment, Integer> stored = EnchantmentHelper.deserializeEnchantments(EnchantedBookItem.getEnchantments(inv.getStackInSlot(Enhancing.BOOK)));
            h.assertTrue(stored.size() == 1 && stored.get(Enchantments.UNBREAKING) == 3, "the book holds Unbreaking III, not level 0: " + stored);
            h.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.UNBREAKING, inv.getStackInSlot(Enhancing.WEAPON)) == 0 && ids(EnchantmentHelper.getEnchantments(inv.getStackInSlot(Enhancing.WEAPON))).equals(List.of(MENDING)), "and it left the weapon");
            // a packet naming the old name for a weapon holding Unbreaking under its own: it still leaves the weapon, never copied
            ItemStackHandler inv2 = inv(gun(), new ItemStack(Items.BOOK));
            h.assertTrue(Enhancing.extract(inv2, charged(), old) == null, "taken under the old name");
            h.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.UNBREAKING, inv2.getStackInSlot(Enhancing.WEAPON)) == 0, "Unbreaking left the weapon: one enchantment, one book");
            Map<Enchantment, Integer> stored2 = EnchantmentHelper.deserializeEnchantments(EnchantedBookItem.getEnchantments(inv2.getStackInSlot(Enhancing.BOOK)));
            h.assertTrue(stored2.size() == 1 && stored2.get(Enchantments.UNBREAKING) == 3, "the book holds Unbreaking III: " + stored2);
        } finally {
            aliases.remove(old);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "extract")
    public void a_work_end_further_off_than_one_look_is_no_work(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        WeaponEnhancerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(at);
        try {
            long now = h.getLevel().getGameTime();
            CompoundTag tag = be.saveWithoutMetadata();
            tag.putLong("WorkingUntil", now + WeaponEnhancerBlockEntity.WORKING_TICKS);
            be.load(tag);
            h.assertTrue(be.working(), "a look just begun runs");
            tag.putLong("WorkingUntil", now + WeaponEnhancerBlockEntity.WORKING_TICKS + 2);
            be.load(tag);
            h.assertTrue(be.working() && be.progress(0) == 0, "heard by a client whose clock trails by two ticks: just begun, not idle (a filled book lies open): " + be.progress(0));
            tag.putLong("WorkingUntil", now + 100_000);
            be.load(tag);
            h.assertTrue(!be.working(), "a machine brought from a world whose clock ran ahead is not at work for ever");
            be.energy().set(be.energy().getMaxEnergyStored());
            be.items().setStackInSlot(Enhancing.WEAPON, gun());
            be.items().setStackInSlot(Enhancing.BOOK, new ItemStack(Items.BOOK));
            Enhancing.Report r = be.run(Enhancing.OP_EXTRACT, 0, UNBREAKING);
            h.assertTrue(r.ok(), "and EXTRACT runs: " + key(r.message()));
        } finally {
            h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }
}
