package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerMenu;
import com.mrgregles.bsp_weapons.item.CoreItem;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

/**
 * Taking apart a used weapon (WP-15a): the Assembler's WEAPON slot takes a player's weapon (D620), no hopper or pipe reaches
 * any of its slots, and a weapon is held back while it is overheat-locked or reloading (D621), until it settles.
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
}
