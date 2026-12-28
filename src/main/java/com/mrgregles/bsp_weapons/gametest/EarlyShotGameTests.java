package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponKind;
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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A shot let go early, the shove, the shooter's push and no sprinting (D322, D329, D335, D342). The rules are tried on
 * a class made here and on the Longshot Lance, which names none of them and must fire as it always did.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class EarlyShotGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static Pattern driver(double early, double shove, double kick, boolean noSprint) {
        return new Pattern(id("test_driver"), WeaponKind.PROJECTILE, List.of(PartKind.BARREL), new Sheet(), null, 0, 0, 1, false, 1, 1, null, 3, 0.25, early, shove, kick, noSprint);
    }

    private static ServerPlayer shooter(GameTestHelper h, BlockPos at, float pitch) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, pitch); // along +x
        return p;
    }

    private static List<LaserBoltEntity> shotsOf(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(160)).stream().filter(b -> b.getOwner() == p).toList();
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    @GameTest(template = EMPTY, batch = "early_shot")
    public void a_charge_let_go_from_its_least_share_on_fires_in_step_and_sooner_fires_nothing(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            // sixteen ticks of charge, as 0.8 seconds is
            h.assertTrue(Firing.chargeTicks(new Sheet().set(Stat.CHARGE_TIME, 0.8)) == 16, "0.8 seconds is sixteen ticks");
            h.assertTrue(Firing.chargedShare(16, 16, 0.5) == 1 && Firing.chargedShare(400, 16, 0.5) == 1, "a whole charge, held however long, is a whole shot");
            h.assertTrue(Firing.chargedShare(8, 16, 0.5) == 0.5 && Firing.chargedShare(12, 16, 0.5) == 0.75, "from half on, the share held");
            h.assertTrue(Firing.chargedShare(7, 16, 0.5) == 0 && Firing.chargedShare(0, 16, 0.5) == 0 && Firing.chargedShare(-3, 16, 0.5) == 0, "sooner than half fires nothing");
            h.assertTrue(Firing.chargedShare(15, 16, 0) == 0 && Firing.chargedShare(15, 16, Double.NaN) == 0 && Firing.chargedShare(16, 16, 0) == 1, "a class with no early shot fires only when full");
            h.assertTrue(Firing.chargedShare(0, 0, 0) == 1 && Firing.chargedShare(5, 30, 1) == 0 && Firing.chargedShare(1, 30, 0.01) == 1 / 30.0, "no Charge time is always a whole shot; a least share of the whole is full only");
            // the Longshot Lance names no early shot: a tick short still fires nothing (the charge batch tries it through the item)
            Pattern lance = WeaponData.pattern(id("longshot_lance"));
            h.assertTrue(lance.earlyShot() == 0 && lance.shove() == 0 && lance.kick() == 0 && !lance.noSprint(), "the Lance names none of these");
            // a shot of half: half the Damage, Range and block damage, the same cost
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 2), 0);
            ItemStack whole = ChargeGameTests.lance(), half = ChargeGameTests.lance();
            long now = h.getLevel().getGameTime();
            h.assertTrue(Firing.tryFire(h.getLevel(), p, whole) == Firing.Refusal.NONE, "a whole shot");
            LaserBoltEntity full = shotsOf(h, p).get(0);
            full.discard();
            h.assertTrue(Firing.tryFire(h.getLevel(), p, half, 0.5) == Firing.Refusal.NONE, "a shot of half");
            List<LaserBoltEntity> second = shotsOf(h, p);
            h.assertTrue(second.size() == 1, "one slug: " + second);
            LaserBoltEntity weak = second.get(0);
            h.assertTrue(near(full.damage(), 30) && near(weak.damage(), 15) && near(full.range(), 400) && near(weak.range(), 200) && near(full.blockDamage(), 8) && near(weak.blockDamage(), 4),
                    "half of each: " + weak.damage() + ", " + weak.range() + ", " + weak.blockDamage());
            h.assertTrue(near(weak.piercing(), full.piercing()) && Firing.shots(half) == Firing.shots(whole) && half.getDamageValue() == whole.getDamageValue() && near(Firing.heat(half, now), Firing.heat(whole, now)),
                    "its piercing is whole, and it costs the round, wear and heat of any shot");
            weak.discard();
            // a share that is no share fires nothing; one above the whole is the whole
            ItemStack odd = ChargeGameTests.lance();
            h.assertTrue(Firing.tryFire(h.getLevel(), p, odd, 0) == Firing.Refusal.INVALID && Firing.tryFire(h.getLevel(), p, odd, Double.NaN) == Firing.Refusal.INVALID && Firing.tryFire(h.getLevel(), p, odd, -1) == Firing.Refusal.INVALID && shotsOf(h, p).isEmpty(), "no share, no shot");
            h.assertTrue(Firing.tryFire(h.getLevel(), p, odd, 7) == Firing.Refusal.NONE && near(shotsOf(h, p).get(0).damage(), 30), "more than whole is whole");
            shotsOf(h, p).forEach(LaserBoltEntity::discard);
            // through the item: a Lance let go a tick short still fires nothing, so the least share is the class's alone
            ItemStack gun = ChargeGameTests.lance();
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            gun.releaseUsing(h.getLevel(), p, 72000 - 29);
            h.assertTrue(shotsOf(h, p).isEmpty() && Firing.shots(gun) == 6, "the Lance has no early shot");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "early_shot")
    public void a_class_shoves_its_target_and_a_full_charge_pushes_its_shooter_back(GameTestHelper h) {
        Pattern driver = driver(0.5, 1, 0.5, true), none = driver(0.5, 0, 0, false);
        var spec = WeaponItem.specOf(ChargeGameTests.lance());
        h.assertTrue(near(Firing.pushOf(spec, none), Firing.pushOf(spec)) && near(Firing.pushOf(spec, driver), Firing.pushOf(spec) + WeaponsConfig.PUSH_SCALE.get()) && near(Firing.pushOf(spec, null), Firing.pushOf(spec)),
                "a class's shove is added to its chips' push: a block for this one");
        ServerPlayer p = shooter(h, new BlockPos(4, 2, 4), 30f); // aiming a little down along +x: only the level part counts
        h.assertTrue(!Firing.kick(p, driver, 0.99) && !Firing.kick(p, driver, 0.5) && p.getDeltaMovement().horizontalDistance() < 1e-9, "a shot short of the whole does not push the shooter");
        h.assertTrue(!Firing.kick(p, none, 1) && !Firing.kick(p, null, 1) && p.getDeltaMovement().horizontalDistance() < 1e-9, "nor does a class with no kick");
        h.assertTrue(Firing.kick(p, driver, 1), "a full charge does");
        Vec3 v = p.getDeltaMovement();
        h.assertTrue(near(v.x, -0.2 * WeaponsConfig.PUSH_SCALE.get()) && Math.abs(v.z) < 1e-6 && Math.abs(v.y) < 0.1 && p.hurtMarked, "back along the level of the aim, half a block's worth, and the shooter's client is told: " + v);
        ServerPlayer up = shooter(h, new BlockPos(4, 2, 6), -90f);
        h.assertTrue(!Firing.kick(up, driver, 1) && up.getDeltaMovement().horizontalDistance() < 1e-9, "an aim straight up pushes nowhere");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "early_shot")
    public void a_class_that_forbids_it_cannot_be_sprinted_with(GameTestHelper h) {
        Pattern driver = driver(0.5, 1, 0.5, true), free = driver(0.5, 1, 0.5, false);
        ServerPlayer p = shooter(h, new BlockPos(6, 2, 2), 0);
        p.setSprinting(true);
        h.assertTrue(!Firing.holdBack(p, free) && !Firing.holdBack(p, null) && p.isSprinting(), "a class that allows it leaves the sprint alone");
        h.assertTrue(Firing.holdBack(p, driver) && !p.isSprinting(), "one that forbids it stops the sprint");
        h.assertTrue(!Firing.holdBack(p, driver), "and has nothing to stop in someone walking");
        // a Lance in hand, through the item's own tick, leaves a sprint alone
        ItemStack gun = ChargeGameTests.lance();
        p.setItemInHand(InteractionHand.MAIN_HAND, gun);
        p.setSprinting(true);
        gun.inventoryTick(h.getLevel(), p, p.getInventory().selected, true);
        h.assertTrue(p.isSprinting(), "the Lance may be sprinted with");
        p.setSprinting(false);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "early_shot")
    public void clients_are_told_a_class_s_figures_and_wild_ones_are_refused(GameTestHelper h) {
        Pattern driver = driver(0.5, 1, 0.5, true);
        Map<ResourceLocation, Pattern> patterns = new HashMap<>(WeaponData.patterns());
        patterns.put(driver.id(), driver);
        WeaponDataPacket current = WeaponDataPacket.current();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new WeaponDataPacket(current.materials(), current.bands(), current.partTypes(), patterns, current.catalysts(), current.augments(), current.turrets()).encode(buf);
        WeaponDataPacket read = WeaponDataPacket.decode(buf);
        Pattern told = read.patterns().get(driver.id()), lance = read.patterns().get(id("longshot_lance"));
        h.assertTrue(told != null && told.through() == 3 && told.passLoss() == 0.25 && told.earlyShot() == 0.5 && told.shove() == 1 && told.kick() == 0.5 && told.noSprint(), "the packet carries all six: " + told);
        h.assertTrue(lance.through() == 0 && lance.earlyShot() == 0 && lance.shove() == 0 && lance.kick() == 0 && !lance.noSprint() && lance.damageGrowth() == 0.193, "and none for the Lance, whose other figures still arrive");
        for (double bad : new double[]{-0.1, 1.1, Double.NaN}) {
            try {
                driver(bad, 1, 0.5, true);
                h.fail("an early shot of " + bad + " was taken");
            } catch (IllegalArgumentException expected) {
                // refused
            }
        }
        for (double bad : new double[]{-1, Pattern.MAX_SHOVE + 0.5, Double.NaN}) {
            try {
                driver(0.5, bad, 0.5, true);
                h.fail("a shove of " + bad + " was taken");
            } catch (IllegalArgumentException expected) {
                // refused
            }
            try {
                driver(0.5, 1, bad, true);
                h.fail("a kick of " + bad + " was taken");
            } catch (IllegalArgumentException expected) {
                // refused
            }
        }
        h.succeed();
    }
}
