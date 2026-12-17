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
import com.mrgregles.bsp_weapons.parts.WeaponKind;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The durability a shot costs, set by the weapon class (D212): the rifle a point for every three shots, the pistol the
 * config's point a shot, and any amount a class's data names, a fraction carried on the weapon from shot to shot.
 * Unbreaking's part is the game's own and runs in no test here.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class ShotWearGameTests {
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

    /** Fires {@code shots} times, each as if the last were a second ago, and returns the weapon's wear after each. */
    private static int[] wearAfterEach(GameTestHelper h, ServerPlayer p, ItemStack gun, int shots) {
        int[] wear = new int[shots];
        for (int i = 0; i < shots; i++) {
            if (gun.getTag() != null && gun.getTag().contains(Firing.LAST_SHOT)) gun.getTag().putLong(Firing.LAST_SHOT, h.getLevel().getGameTime() - 20);
            Firing.Refusal r = Firing.tryFire(h.getLevel(), p, gun);
            h.assertTrue(r == Firing.Refusal.NONE, "shot " + (i + 1) + " fires: " + r);
            wear[i] = gun.getDamageValue();
        }
        for (LaserBoltEntity b : h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(120))) if (b.getOwner() == p) b.discard();
        return wear;
    }

    @GameTest(template = EMPTY, batch = "shot_wear")
    public void a_class_names_its_wear_a_shot_and_clients_are_told(GameTestHelper h) {
        Pattern rifle = WeaponData.pattern(RIFLE), pistol = WeaponData.pattern(PISTOL);
        h.assertTrue(Math.abs(rifle.shotWear() - 1.0 / 3) < 1e-9 && pistol.shotWear() == 0, "the rifle: a third of a point; the pistol names none: " + rifle.shotWear() + ", " + pistol.shotWear());
        h.assertTrue(Math.abs(Firing.shotWear(WeaponItem.specOf(weapon(RIFLE))) - 1.0 / 3) < 1e-9 && Firing.shotWear(WeaponItem.specOf(weapon(PISTOL))) == WeaponsConfig.WEAR_PER_SHOT.get(), "a class with no wear of its own takes the config's");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        WeaponDataPacket.current().encode(buf);
        WeaponDataPacket read = WeaponDataPacket.decode(buf);
        Pattern told = read.patterns().get(RIFLE);
        h.assertTrue(told.shotWear() == rifle.shotWear() && told.shotHeat() == 5 && told.automatic() && told.muzzles() == 2 && read.patterns().get(PISTOL).shotWear() == 0, "the packet carries it, and what follows it, to the client");
        for (double bad : new double[]{-1, 100.5, Double.NaN}) {
            boolean refused = false;
            try {
                new Pattern(id("bad"), WeaponKind.ENERGY, List.of(PartKind.BARREL), new Sheet(), null, 0, bad, 1, false, 1);
            } catch (IllegalArgumentException e) {
                refused = true;
            }
            h.assertTrue(refused, "a wear of " + bad + " is refused");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "shot_wear")
    public void the_rifle_wears_a_point_every_three_shots_and_the_pistol_a_point_a_shot(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            h.assertTrue(WeaponsConfig.WEAR_PER_SHOT.get() == 1, "the test server keeps the config's one point a shot");
            ItemStack gun = weapon(RIFLE), sidearm = weapon(PISTOL);
            int[] rifle = wearAfterEach(h, shooter(h, new BlockPos(2, 2, 2)), gun, 9);
            h.assertTrue(Arrays.equals(rifle, new int[]{0, 0, 1, 1, 1, 2, 2, 2, 3}), "nine shots, three points, on the third, sixth and ninth: " + Arrays.toString(rifle));
            h.assertTrue(!gun.getTag().contains(Firing.WEAR_CARRY), "nothing is left over after a whole point");
            wearAfterEach(h, shooter(h, new BlockPos(2, 2, 4)), gun, 1);
            h.assertTrue(gun.getDamageValue() == 3 && Math.abs(gun.getTag().getDouble(Firing.WEAR_CARRY) - 1.0 / 3) < 1e-9, "the tenth shot's third waits on the weapon");
            ItemStack copy = gun.copy(); // the fraction is the weapon's: it goes where the item goes
            int[] carried = wearAfterEach(h, shooter(h, new BlockPos(2, 2, 6)), copy, 2);
            h.assertTrue(Arrays.equals(carried, new int[]{3, 4}), "a copy of the weapon goes on from the same fraction: " + Arrays.toString(carried));
            int[] pistol = wearAfterEach(h, shooter(h, new BlockPos(4, 2, 2)), sidearm, 3);
            h.assertTrue(Arrays.equals(pistol, new int[]{1, 2, 3}) && !sidearm.getTag().contains(Firing.WEAR_CARRY), "the pistol: a point a shot, nothing carried: " + Arrays.toString(pistol));
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "shot_wear")
    public void a_fraction_is_carried_whole_numbers_are_not_and_a_forged_carry_is_bounded(GameTestHelper h) {
        CompoundTag two = new CompoundTag();
        h.assertTrue(Firing.wearPoints(two, 2) == 2 && Firing.wearPoints(two, 2) == 2 && !two.contains(Firing.WEAR_CARRY), "two points a shot, every shot");
        CompoundTag odd = new CompoundTag();
        int[] got = new int[5];
        for (int i = 0; i < got.length; i++) got[i] = Firing.wearPoints(odd, 0.4);
        h.assertTrue(Arrays.equals(got, new int[]{0, 0, 1, 0, 1}), "two fifths of a point: two points in five shots: " + Arrays.toString(got));
        CompoundTag half = new CompoundTag();
        h.assertTrue(Firing.wearPoints(half, 1.5) == 1 && Firing.wearPoints(half, 1.5) == 2, "a point and a half: one, then two");
        int thirds = 0;
        CompoundTag long_ = new CompoundTag();
        for (int i = 0; i < 3000; i++) thirds += Firing.wearPoints(long_, 1.0 / 3);
        h.assertTrue(thirds == 1000, "three thousand shots at a third are a thousand points exactly: " + thirds);
        CompoundTag none = new CompoundTag();
        h.assertTrue(Firing.wearPoints(none, 0) == 0 && !none.contains(Firing.WEAR_CARRY), "no wear is none");
        for (double forged : new double[]{99, -5, Double.NaN, Double.POSITIVE_INFINITY}) {
            CompoundTag t = new CompoundTag();
            t.putDouble(Firing.WEAR_CARRY, forged);
            int points = Firing.wearPoints(t, 1.0 / 3);
            h.assertTrue(points >= 0 && points <= 1 && t.getDouble(Firing.WEAR_CARRY) >= 0 && t.getDouble(Firing.WEAR_CARRY) < 1, "a carry of " + forged + " costs at most the one point: " + points);
        }
        h.succeed();
    }
}
