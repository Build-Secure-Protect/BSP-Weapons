package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * How a weapon class fires (D188, D195, D196): the rifle for as long as the button is held, at its sheet's eight shots a
 * second on a twenty-tick clock, with its own heat a shot and its shots leaving two muzzles in turn; the pistol once a
 * press, as before. That the held button reaches the server, and that the shooter is not slowed, are the game's and the
 * client's doing and run in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class AutoFireGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation RIFLE = id("pulse_repeater_rifle"), PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack weapon(ResourceLocation pattern) {
        List<PartSpec> parts = new ArrayList<>(List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)));
        if (pattern.equals(RIFLE)) parts.add(new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL));
        return ModItems.weapon(pattern).of(new WeaponSpec(pattern, 1, parts, Rarity.NORMAL, List.of()));
    }

    private static ServerPlayer shooter(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f);
        return p;
    }

    private static List<LaserBoltEntity> boltsOf(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(120)).stream().filter(b -> b.getOwner() == p).sorted(Comparator.comparingInt(LaserBoltEntity::getId)).toList();
    }

    @GameTest(template = EMPTY, batch = "auto_fire")
    public void a_class_names_how_it_fires_and_clients_are_told(GameTestHelper h) {
        Pattern rifle = WeaponData.pattern(RIFLE), pistol = WeaponData.pattern(PISTOL);
        h.assertTrue(rifle.automatic() && rifle.shotHeat() == 5 && rifle.muzzles() == 2, "the rifle: automatic, 5 heat a shot, two muzzles");
        h.assertTrue(!pistol.automatic() && pistol.shotHeat() == 0 && pistol.muzzles() == 1, "the pistol: a shot a press, the config's heat, one muzzle");
        h.assertTrue(Firing.shotHeat(WeaponItem.specOf(weapon(RIFLE))) == 5 && Firing.shotHeat(WeaponItem.specOf(weapon(PISTOL))) == WeaponsConfig.SHOT_HEAT.get(), "a class with no heat of its own takes the config's");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        WeaponDataPacket.current().encode(buf);
        WeaponDataPacket read = WeaponDataPacket.decode(buf);
        Pattern told = read.patterns().get(RIFLE);
        h.assertTrue(told.automatic() && told.shotHeat() == 5 && told.muzzles() == 2 && !read.patterns().get(PISTOL).automatic() && told.slots().equals(rifle.slots()), "the packet carries it to the client");
        h.assertTrue(WeaponItem.automatic(weapon(RIFLE)) && !WeaponItem.automatic(weapon(PISTOL)) && !WeaponItem.automatic(new ItemStack(ModItems.weapon(RIFLE))), "the item knows; a rifle with no build is nothing");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "auto_fire", timeoutTicks = 200)
    public void the_rifle_fires_eight_a_second_while_held_without_overheating_and_the_pistol_once_a_press(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ItemStack gun = weapon(RIFLE), sidearm = weapon(PISTOL);
            Sheet sheet = Firing.sheetOf(gun);
            h.assertTrue(Math.abs(sheet.get(Stat.FIRE_RATE) - 8) < 1e-9 && Math.abs(sheet.get(Stat.HEAT_CAP) - 80) < 1e-9, "an iron rifle keeps the class's rate and heat capacity");
            int full = Firing.shots(gun);
            // pressing the button: the rifle starts being used, the pistol does not
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 2));
            p.setItemInHand(InteractionHand.MAIN_HAND, sidearm);
            sidearm.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            h.assertTrue(!p.isUsingItem() && sidearm.getUseDuration() == 0 && Firing.shots(sidearm) == Firing.shots(weapon(PISTOL)) - 1, "a press fires the pistol once and holds nothing");
            h.assertTrue(Math.abs(Firing.heat(sidearm, h.getLevel().getGameTime()) - WeaponsConfig.SHOT_HEAT.get()) < 1e-6, "its shot adds the config's heat");
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            h.assertTrue(p.isUsingItem() && p.getUseItem() == gun && gun.getUseDuration() == 72000 && Firing.shots(gun) == full - 1, "a press fires the rifle and holds it in use");
            h.assertTrue(Math.abs(Firing.heat(gun, h.getLevel().getGameTime()) - 5) < 1e-6, "its shot adds 5 heat");
            // every shot rewrites the tag: the weapon goes on being used and the hand does not re-raise it
            ItemStack after = gun.copy();
            after.getOrCreateTag().putInt("Whatever", 7);
            h.assertTrue(gun.getItem().canContinueUsing(gun, after) && !gun.getItem().shouldCauseReequipAnimation(gun, after, false), "a changed charge is the same weapon in the hand");
            h.assertTrue(gun.getItem().shouldCauseReequipAnimation(gun, weapon(RIFLE).copy(), true) && gun.getItem().shouldCauseReequipAnimation(gun, sidearm, false), "another slot or another weapon is not");
            // the held button, tick by tick, for two seconds
            long start = h.getLevel().getGameTime();
            h.onEachTick(() -> {
                if (h.getLevel().getGameTime() - start <= 40) gun.getItem().onUseTick(h.getLevel(), p, gun, 72000);
            });
            h.runAfterDelay(42, () -> {
                int fired = full - Firing.shots(gun);
                h.assertTrue(fired >= 16 && fired <= 17, "two seconds held: sixteen shots (eight a second), got " + fired);
                h.assertTrue(!Firing.locked(gun, h.getLevel().getGameTime()) && Firing.heat(gun, h.getLevel().getGameTime()) < 80, "and it has not overheated: " + Firing.heat(gun, h.getLevel().getGameTime()));
                h.assertTrue(16 * WeaponsConfig.SHOT_HEAT.get() - 40 * (80.0 / (WeaponsConfig.HEAT_COOL_SECONDS.get() * 20)) > 80, "the config's heat a shot would have locked it");
                boltsOf(h, p).forEach(net.minecraft.world.entity.Entity::discard);
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = "auto_fire")
    public void the_wait_between_shots_keeps_a_rate_that_does_not_divide_the_second_and_two_muzzles_take_turns(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ItemStack gun = weapon(RIFLE);
            Sheet sheet = Firing.sheetOf(gun);
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 6));
            long now = h.getLevel().getGameTime();
            // two and a half ticks: three, two, three, two
            h.assertTrue(Firing.waitTicks(gun, sheet) == 3, "the first wait rounds two and a half up to three");
            h.assertTrue(Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.NONE, "a shot");
            int[] waits = new int[4];
            for (int i = 0; i < waits.length; i++) {
                waits[i] = Firing.waitTicks(gun, sheet);
                gun.getTag().putLong(Firing.LAST_SHOT, now - waits[i]); // as if exactly that long ago
                h.assertTrue(Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.NONE, "the next shot on the tick it is allowed");
            }
            h.assertTrue(waits[0] == 3 && waits[1] == 2 && waits[2] == 3 && waits[3] == 2, "three, two, three, two: " + java.util.Arrays.toString(waits));
            gun.getTag().putLong(Firing.LAST_SHOT, now - 2);
            h.assertTrue(Firing.waitTicks(gun, sheet) == 3 && Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.COOLDOWN, "a tick too soon is refused");
            gun.getTag().putLong(Firing.LAST_SHOT, now - 30);
            h.assertTrue(Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.NONE && Firing.waitTicks(gun, sheet) == 3, "after a pause nothing is carried over: the next wait is three again");
            // the lances start one muzzle gap apart, top first, turn about
            List<LaserBoltEntity> bolts = boltsOf(h, p);
            h.assertTrue(bolts.size() == 6, "six lances of this shooter's: " + bolts.size());
            double top = bolts.get(0).getY(), low = bolts.get(1).getY();
            h.assertTrue(Math.abs(top - low - Firing.MUZZLE_GAP) < 1e-6 && Math.abs(bolts.get(2).getY() - top) < 1e-6 && Math.abs(bolts.get(3).getY() - low) < 1e-6, "top, bottom, top, bottom, a gap apart: " + top + ", " + low);
            h.assertTrue(Math.abs((top + low) / 2 - (p.getEyeY() - 0.1)) < 1e-6, "about the height one muzzle fires from");
            bolts.forEach(net.minecraft.world.entity.Entity::discard);
            // the pistol's wait is a whole eight ticks and its lances all start at one height
            ItemStack sidearm = weapon(PISTOL);
            ServerPlayer q = shooter(h, new BlockPos(2, 2, 9));
            h.assertTrue(Firing.waitTicks(sidearm, Firing.sheetOf(sidearm)) == 8, "the pistol waits eight ticks");
            Firing.tryFire(h.getLevel(), q, sidearm);
            sidearm.getTag().putLong(Firing.LAST_SHOT, now - 8);
            Firing.tryFire(h.getLevel(), q, sidearm);
            List<LaserBoltEntity> two = boltsOf(h, q);
            h.assertTrue(two.size() == 2 && Math.abs(two.get(0).getY() - two.get(1).getY()) < 1e-9 && Firing.waitTicks(sidearm, Firing.sheetOf(sidearm)) == 8, "two pistol lances from one muzzle, and still eight ticks");
            two.forEach(net.minecraft.world.entity.Entity::discard);
            h.succeed();
        });
    }
}
