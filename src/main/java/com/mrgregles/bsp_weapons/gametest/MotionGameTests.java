package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.network.MotionPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * WP-14a: the server tells a weapon's holder and everyone who can see them of its moves (D600, D602): a shot fired, a reload begun
 * with its length, an overheat locked with its length, and which hand holds it. How a client draws them is 14b's and TESTING's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class MotionGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    /** A pistol with an Energy Cell. */
    private static ItemStack energyPistol() {
        WeaponSpec spec = new WeaponSpec(id("laser_pistol"), 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
        return ModItems.weapon(id("laser_pistol")).of(spec);
    }

    /** A pistol with a Magazine, loaded. */
    private static ItemStack pistol() {
        WeaponSpec spec = new WeaponSpec(id("laser_pistol"), 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("magazine"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
        ItemStack gun = ModItems.weapon(id("laser_pistol")).of(spec);
        gun.getOrCreateTag().putInt(Firing.CHARGE, 10);
        return gun;
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(2, 2, 2)));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f);
        return p;
    }

    /** Runs {@code body} with every move sent noted, and gives back those of this entity. */
    private static List<MotionPacket> heard(int who, Runnable body) {
        List<MotionPacket> all = Collections.synchronizedList(new ArrayList<>());
        Consumer<MotionPacket> before = MotionPacket.SENT;
        MotionPacket.SENT = p -> { all.add(p); before.accept(p); };
        try {
            body.run();
        } finally {
            MotionPacket.SENT = before;
        }
        List<MotionPacket> mine = new ArrayList<>();
        synchronized (all) { for (MotionPacket p : all) if (p.who() == who) mine.add(p); }
        return mine;
    }

    @GameTest(template = EMPTY, batch = "motion", timeoutTicks = 100)
    public void a_shot_tells_its_holder_and_onlookers_of_its_kick_and_a_refused_one_tells_nobody(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerPlayer p = player(h);
            ItemStack gun = pistol();
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            List<MotionPacket> first = heard(p.getId(), () -> Firing.tryFire(h.getLevel(), p, gun));
            h.assertTrue(first.size() == 1 && first.get(0).move() == MotionPacket.FIRE && first.get(0).hand() == MotionPacket.MAIN, "a shot from the main hand is told once, as a shot from that hand: " + first);
            List<MotionPacket> refused = heard(p.getId(), () -> h.assertTrue(Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.COOLDOWN, "the next, at once, waits"));
            h.assertTrue(refused.isEmpty(), "a shot that is refused tells nobody: " + refused);
            ItemStack left = pistol();
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, left);
            List<MotionPacket> off = heard(p.getId(), () -> Firing.tryFire(h.getLevel(), p, left));
            h.assertTrue(off.size() == 1 && off.get(0).hand() == MotionPacket.OFF, "from the off hand, the off hand: " + off);
            ItemStack loose = pistol();
            List<MotionPacket> none = heard(p.getId(), () -> Firing.tryFire(h.getLevel(), p, loose));
            h.assertTrue(none.size() == 1 && none.get(0).hand() == MotionPacket.NONE, "a weapon in neither hand fires as from no hand: " + none);
            p.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "motion", timeoutTicks = 100)
    public void a_reload_begun_is_told_once_with_its_length_and_none_without_rounds(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerPlayer p = player(h);
            ItemStack gun = pistol();
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            gun.getOrCreateTag().putInt(Firing.CHARGE, 0);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            long now = h.getLevel().getGameTime();
            List<MotionPacket> without = heard(p.getId(), () -> Firing.check(gun, now, p));
            h.assertTrue(without.isEmpty() && !Firing.reloading(gun, now), "no rounds carried: no reload, nothing told: " + without);
            p.getInventory().add(new ItemStack(ModItems.ENERGY_ROUND.get(), 32));
            List<MotionPacket> begun = heard(p.getId(), () -> { Firing.check(gun, now, p); Firing.check(gun, now, p); Firing.check(gun, now + 3, p); });
            long length = gun.getTag().getLong(Firing.RELOAD_UNTIL) - now;
            Sheet sheet = Firing.sheetOf(gun);
            h.assertTrue(begun.size() == 1 && begun.get(0).move() == MotionPacket.RELOAD && begun.get(0).ticks() == length && length == Math.round(sheet.get(Stat.RECHARGE)) && begun.get(0).hand() == MotionPacket.MAIN,
                    "the reload is told once as it begins, with its length, the weapon's Recharge: " + begun + ", " + length);
            // the weapon itself says how long its reload is, so anyone drawing it, whenever they came, draws the same dip
            h.assertTrue(gun.getTag().getLong(Firing.RELOAD_FOR) == length && Math.abs(Firing.reloadLength(gun) - length / 20.0) < 1e-9, "the weapon carries its reload's length: " + gun.getTag().getLong(Firing.RELOAD_FOR));
            h.assertTrue(Firing.reloadSeconds(gun, now) == 0 && Math.abs(Firing.reloadSeconds(gun, now + length / 2.0) - length / 40.0) < 1e-9 && Double.isNaN(Firing.reloadSeconds(gun, now + length)),
                    "the dip read from it: begun at the start, halfway at the middle, over at the end");
            Firing.settle(gun, now + length, p);
            h.assertTrue(!gun.getTag().contains(Firing.RELOAD_FOR) && !gun.getTag().contains(Firing.RELOAD_UNTIL) && Double.isNaN(Firing.reloadSeconds(gun, now + length)), "both go as the reload settles");
            // a weapon whose cell holds energy never reloads, so never plays the dip (D608 R4)
            ItemStack cellGun = energyPistol();
            p.setItemInHand(InteractionHand.MAIN_HAND, cellGun);
            com.mrgregles.bsp_weapons.weapon.WeaponEnergy.setStored(cellGun, 0);
            List<MotionPacket> cell = heard(p.getId(), () -> Firing.check(cellGun, now, p));
            h.assertTrue(cell.isEmpty() && !Firing.reloading(cellGun, now) && Double.isNaN(Firing.reloadSeconds(cellGun, now)), "an empty energy cell with rounds carried: no reload, nothing told: " + cell);
            p.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "motion", timeoutTicks = 100)
    public void an_overheat_lock_is_told_with_its_length(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerPlayer p = player(h);
            ItemStack gun = pistol();
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            long now = h.getLevel().getGameTime();
            CompoundTag t = gun.getOrCreateTag();
            t.putDouble(Firing.HEAT, Firing.sheetOf(gun).get(Stat.HEAT_CAP));
            t.putLong(Firing.HEAT_AT, now);
            List<MotionPacket> moves = heard(p.getId(), () -> Firing.tryFire(h.getLevel(), p, gun));
            long lock = t.getLong(Firing.LOCKED_UNTIL) - now;
            h.assertTrue(Firing.locked(gun, now) && lock > 0, "the shot over the cap locks it");
            h.assertTrue(moves.size() == 2 && moves.get(0).move() == MotionPacket.FIRE && moves.get(1).move() == MotionPacket.LOCK && moves.get(1).ticks() == lock,
                    "the shot and then the lock, with its length: " + moves + ", " + lock);
            p.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "motion")
    public void the_moves_packet_keeps_what_it_carries_within_bounds(GameTestHelper h) {
        MotionPacket wild = new MotionPacket(42, 7, 9, -5);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new MotionPacket(42, MotionPacket.OFF, MotionPacket.LOCK, 30).encode(buf);
        MotionPacket read = MotionPacket.decode(buf);
        h.assertTrue(read.equals(new MotionPacket(42, MotionPacket.OFF, MotionPacket.LOCK, 30)), "it reads back as written: " + read);
        h.assertTrue(wild.hand() == MotionPacket.NONE && wild.move() == MotionPacket.FIRE && wild.ticks() == 0 && new MotionPacket(1, 0, 1, 1 << 30).ticks() == MotionPacket.MOST_TICKS,
                "a hand, move or length out of bounds is brought within them: " + wild);
        h.assertTrue(Integer.parseInt(WeaponsNetwork.PROTOCOL) >= 11, "the protocol is 11 or later: a client without the moves cannot join");
        h.assertTrue(MotionPacket.TO == net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF, "a move goes to its holder and to everyone who can see them");
        h.succeed();
    }
}
