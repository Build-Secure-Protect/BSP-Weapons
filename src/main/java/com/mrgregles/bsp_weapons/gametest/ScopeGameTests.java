package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.network.GlintPacket;
import com.mrgregles.bsp_weapons.network.ScopePacket;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponKind;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.Glints;
import com.mrgregles.bsp_weapons.weapon.ScopeView;
import com.mrgregles.bsp_weapons.weapon.Scoping;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Looking down a scope, as the server holds it (D208, D209, D224): who may, when it is forgotten, what it does to a
 * shot's Spread, and who catches the glint. The sums of the wheel, the view and the mouse are checked; the key, the frame and the glint's drawing are the client's
 * and run in no headless test; nor does the server's own round of telling watchers, which needs players a test server
 * does not have in its list.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class ScopeGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack pistol(String optic) {
        return ModItems.weapon(PISTOL).of(new WeaponSpec(PISTOL, 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id(optic), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
    }

    /** A mock player with their feet at a place in the test's own space, turned by yaw and pitch. */
    private static ServerPlayer at(GameTestHelper h, double x, double y, double z, float yaw, float pitch) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(new Vec3(x, y, z));
        p.moveTo(pos.x, pos.y, pos.z, yaw, pitch);
        return p;
    }

    @GameTest(template = EMPTY, batch = "scope")
    public void only_a_weapon_with_a_scope_can_be_looked_down_and_it_is_forgotten_with_the_weapon(GameTestHelper h) {
        ItemStack scopedGun = pistol("scope"), holo = pistol("holo_sight"), plain = pistol("iron_sight");
        h.assertTrue(Scoping.zoomOf(scopedGun) >= 4 && Scoping.zoomOf(holo) >= 2 && Scoping.zoomOf(plain) < Scoping.MIN_ZOOM && Scoping.zoomOf(new ItemStack(Items.SPYGLASS)) == 1,
                "Zoom: a Scope " + Scoping.zoomOf(scopedGun) + ", a Holo Sight " + Scoping.zoomOf(holo) + ", an Iron Sight " + Scoping.zoomOf(plain));
        ServerPlayer p = at(h, 2.5, 2, 2.5, -90, 0);
        h.assertTrue(!Scoping.scoped(p) && !Scoping.set(p, true), "empty hands: nothing to look down");
        p.setItemInHand(InteractionHand.MAIN_HAND, plain);
        h.assertTrue(!Scoping.set(p, true) && !Scoping.scoped(p, plain), "an Iron Sight is no scope");
        p.setItemInHand(InteractionHand.MAIN_HAND, scopedGun);
        long t = h.getLevel().getGameTime();
        h.assertTrue(Scoping.set(p, true, t) && Scoping.scoped(p), "a Scope is");
        // raising it takes half a second: until then a shot is still from the hip, and asking again does not start the count afresh or skip it
        h.assertTrue(Scoping.RAISE_TICKS == 10 && !Scoping.scoped(p, scopedGun, t) && !Scoping.scoped(p, scopedGun, t + 9) && Scoping.scoped(p, scopedGun, t + 10), "a shot is fired down the scope ten ticks after the asking, not before");
        h.assertTrue(Scoping.set(p, true, t + 9) && Scoping.scoped(p, scopedGun, t + 10), "asking again while looking changes nothing");
        h.assertTrue(!Scoping.set(p, false) && Scoping.set(p, true, t - Scoping.RAISE_TICKS) && Scoping.scoped(p, scopedGun), "stopping and asking again starts the count again");
        // another weapon with a scope, taken up while looking: it has to be raised in its turn
        ItemStack second = pistol("scope");
        p.setItemInHand(InteractionHand.MAIN_HAND, second);
        h.assertTrue(Scoping.scoped(p) && !Scoping.scoped(p, second, t) && !Scoping.scoped(p, second, t + 9) && Scoping.scoped(p, second, t + 10), "a second scoped weapon is not fired down the scope until ten ticks after it is taken up");
        p.setItemInHand(InteractionHand.MAIN_HAND, scopedGun);
        h.assertTrue(!Scoping.scoped(p, scopedGun, t + 10) && Scoping.scoped(p, scopedGun, t + 20), "nor the first when it comes back");
        // the swap is also noticed when the client asks again (its heartbeat), not only at a shot; the server's own round is not run here (a test's player is not on the server's list)
        Scoping.set(p, false);
        Scoping.set(p, true, t - 100);
        p.setItemInHand(InteractionHand.MAIN_HAND, second);
        Scoping.set(p, true, t - 5);
        h.assertTrue(!Scoping.scoped(p, second, t + 4) && Scoping.scoped(p, second, t + 5), "asking again with another weapon in hand starts its count at that asking");
        p.setItemInHand(InteractionHand.MAIN_HAND, scopedGun);
        Scoping.set(p, false);
        Scoping.set(p, true, t - Scoping.RAISE_TICKS);
        h.assertTrue(!Scoping.scoped(p, holo) && !Scoping.scoped(p, scopedGun.copy()), "only the weapon in the hand is fired down the scope");
        h.assertTrue(!Scoping.set(p, false) && !Scoping.scoped(p), "and they can stop");
        // forgotten with the weapon: another slot, and asking again is needed
        Scoping.set(p, true);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        h.assertTrue(!Scoping.scoped(p), "another item in the hand ends it");
        p.setItemInHand(InteractionHand.MAIN_HAND, scopedGun);
        h.assertTrue(!Scoping.scoped(p), "and taking the weapon up again does not bring it back");
        // the other hand's weapon when the main hand has none to look down
        p.setItemInHand(InteractionHand.MAIN_HAND, plain);
        p.setItemInHand(InteractionHand.OFF_HAND, holo);
        h.assertTrue(Scoping.scopeWeapon(p) == holo && Scoping.set(p, true, t - Scoping.RAISE_TICKS) && Scoping.scoped(p, holo) && !Scoping.scoped(p, plain), "a Holo Sight in the other hand is looked down; the plain pistol's shots are not scoped");
        // a spectator and the dead look down nothing
        TestPlayers.setMode(p, GameType.SPECTATOR);
        h.assertTrue(!Scoping.scoped(p) && !Scoping.set(p, true), "a spectator does not");
        TestPlayers.setMode(p, GameType.SURVIVAL);
        h.assertTrue(Scoping.set(p, true), "back in the world they may");
        p.setHealth(0);
        h.assertTrue(!Scoping.scoped(p), "the dead do not");
        // the packet says one thing, on or off
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new ScopePacket(true).encode(buf);
        h.assertTrue(ScopePacket.decode(buf).on() && buf.readableBytes() == 0, "the request is a single yes or no");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "scope")
    public void a_class_names_its_hip_fire_spread_and_the_scope_takes_it_away(GameTestHelper h) {
        Pattern pistol = WeaponData.pattern(PISTOL), rifle = WeaponData.pattern(id("pulse_repeater_rifle"));
        h.assertTrue(pistol.hipSpread() == 1 && rifle.hipSpread() == 1, "the pistol and the rifle fire the same scoped or not");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        WeaponDataPacket.current().encode(buf);
        Pattern told = WeaponDataPacket.decode(buf).patterns().get(id("pulse_repeater_rifle"));
        h.assertTrue(told.hipSpread() == 1 && told.shotWear() == rifle.shotWear() && told.automatic() && told.muzzles() == 2, "the packet carries it, and what follows it");
        Sheet sheet = new Sheet().set(Stat.SPREAD, 0.1);
        Pattern lance = new Pattern(id("test_lance"), WeaponKind.PROJECTILE, List.of(PartKind.BARREL), sheet, null, 0, 0, 8, false, 1);
        h.assertTrue(Math.abs(Firing.spread(sheet, lance, false) - 0.8) < 1e-9 && Math.abs(Firing.spread(sheet, lance, true) - 0.1) < 1e-9, "eight times wider from the hip, the sheet's down the scope");
        h.assertTrue(Firing.spread(sheet, pistol, false) == 0.1 && Firing.spread(sheet, null, false) == 0.1, "a class that names none is the sheet's either way");
        for (double bad : new double[]{0.5, 101, Double.NaN}) {
            boolean refused = false;
            try {
                new Pattern(id("bad"), WeaponKind.ENERGY, List.of(PartKind.BARREL), new Sheet(), null, 0, 0, bad, false, 1);
            } catch (IllegalArgumentException e) {
                refused = true;
            }
            h.assertTrue(refused, "a hip-fire spread of " + bad + " is refused");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "scope")
    public void the_glint_is_caught_by_an_aim_within_fifteen_degrees_in_range_with_a_clear_line(GameTestHelper h) {
        h.assertTrue(WeaponsConfig.GLINT_RANGE.get() == 128 && WeaponsConfig.GLINT_ANGLE.get() == 15, "the test server keeps the config's range and angle");
        ServerPlayer scoped = at(h, 9.5, 2, 2.5, 90, 0);
        // the watcher six blocks west of them, facing east (yaw -90)
        h.assertTrue(Scoping.sees(at(h, 3.5, 2, 2.5, -90, 0), scoped), "looking straight at them");
        h.assertTrue(Scoping.sees(at(h, 3.5, 2, 2.5, -76, 0), scoped) && Scoping.sees(at(h, 3.5, 2, 2.5, -90, -14), scoped), "fourteen degrees off, to the side or upward");
        h.assertTrue(!Scoping.sees(at(h, 3.5, 2, 2.5, -74, 0), scoped) && !Scoping.sees(at(h, 3.5, 2, 2.5, -90, 16), scoped) && !Scoping.sees(at(h, 3.5, 2, 2.5, 90, 0), scoped), "sixteen degrees off, or facing away: nothing");
        h.assertTrue(!Scoping.sees(scoped, scoped), "nobody catches their own");
        // a wall between their eyes hides it; glass does not
        ServerPlayer watcher = at(h, 3.5, 2, 2.5, -90, 0);
        BlockPos between = new BlockPos(6, 3, 2);
        h.setBlock(between, Blocks.STONE);
        h.assertTrue(!Scoping.sees(watcher, scoped), "never through a wall");
        h.setBlock(between, Blocks.GLASS);
        h.assertTrue(Scoping.sees(watcher, scoped), "through glass it is");
        h.setBlock(between, Blocks.AIR);
        // the unseen give off no glint
        scoped.setInvisible(true);
        h.assertTrue(!Scoping.sees(watcher, scoped), "an invisible player's scope shows nothing");
        scoped.setInvisible(false);
        h.assertTrue(Scoping.sees(watcher, scoped), "seen again, it does");
        // range, measured high in the open sky (the test world has ground above the test's own space), straight down
        ServerPlayer high = at(h, 9.5, 200, 2.5, 90, 0);
        h.assertTrue(high.getY() > 120 && high.getY() + 131 < h.getLevel().getMaxBuildHeight(), "the sky the range is measured in: " + high.getY());
        h.assertTrue(Scoping.sees(at(h, 9.5, 200 + 127, 2.5, 0, 90), high), "from 127 blocks");
        h.assertTrue(!Scoping.sees(at(h, 9.5, 200 + 129, 2.5, 0, 90), high), "not from 129");
        // what a watcher's client is told, and how long it keeps it
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new GlintPacket(scoped.getId(), scoped.getEyePosition()).encode(buf);
        GlintPacket read = GlintPacket.decode(buf);
        h.assertTrue(read.who() == scoped.getId() && read.at().equals(scoped.getEyePosition()), "the packet names the place");
        int who = -scoped.getId() - 1000; // a name no real glint has, so other tests' are not touched
        Glints.seen(who, read.at(), 1000);
        Glints.seen(who, read.at().add(1, 0, 0), 1100);
        long mine = Glints.alight(1100 + Glints.LIFE).stream().filter(g -> g.at().equals(read.at().add(1, 0, 0))).count();
        h.assertTrue(mine == 1 && Glints.LIFE > 50L * Scoping.GLINT_EVERY, "a repeated glint is one glint, moved, and outlasts the gap between the server's looks");
        h.assertTrue(Glints.alight(1101 + Glints.LIFE).stream().noneMatch(g -> g.at().equals(read.at().add(1, 0, 0))), "one that is not repeated goes out");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "scope")
    public void the_wheel_steps_whole_zooms_from_two_to_the_sheets_and_the_view_and_mouse_follow(GameTestHelper h) {
        // a Zoom of 4: two, three, four, and no further either way
        h.assertTrue(ScopeView.lowest(4) == 2 && ScopeView.step(2, 4, 1) == 3 && ScopeView.step(3, 4, 1) == 4 && ScopeView.step(4, 4, 1) == 4, "up: 2, 3, 4, 4");
        h.assertTrue(ScopeView.step(4, 4, -1) == 3 && ScopeView.step(2, 4, -1) == 2 && ScopeView.step(2, 4, 5) == 4 && ScopeView.step(4, 4, -5) == 2, "down to 2 and no lower; several notches at once");
        // a Zoom between whole numbers ends on its own figure and steps back to the whole one below
        h.assertTrue(ScopeView.step(4, 4.3, 1) == 4.3 && ScopeView.step(4.3, 4.3, -1) == 4 && ScopeView.step(2, 10, 8) == 10, "4.3 steps 2, 3, 4, 4.3; a Long Scope's 10 is eight notches up");
        // a scope weaker than 2 has one setting
        h.assertTrue(ScopeView.lowest(1.6) == 1.6 && ScopeView.step(1.6, 1.6, 1) == 1.6 && ScopeView.step(1.6, 1.6, -1) == 1.6, "a 1.6 scope is 1.6");
        // what was remembered for another build is brought inside this one's range
        h.assertTrue(ScopeView.clamp(10, 4) == 4 && ScopeView.clamp(0, 4) == 2 && ScopeView.clamp(Double.NaN, 4) == 2 && ScopeView.clamp(3, 4) == 3, "a wanted zoom is kept inside the scope's range");
        // the view: things are zoom times as large
        double fov = 70, narrowed = ScopeView.fov(fov, 4);
        h.assertTrue(Math.abs(Math.tan(Math.toRadians(fov) / 2) / Math.tan(Math.toRadians(narrowed) / 2) - 4) < 1e-9 && narrowed > 19 && narrowed < 21, "70 degrees at 4x is about 20: " + narrowed);
        h.assertTrue(ScopeView.fov(70, 1) == 70 && ScopeView.fov(70, 0.5) == 70 && ScopeView.fov(70, Double.NaN) == 70, "no zoom, or a figure that is none, leaves the view alone");
        // the mouse: a quarter of the turn at 4x
        h.assertTrue(ScopeView.turn(8, 4) == 2 && ScopeView.turn(-8, 4) == -2 && ScopeView.turn(8, 1) == 8, "the mouse turns the view a quarter as far at 4x");
        h.succeed();
    }
}
