package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.SlugEntity;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Charge-to-fire and the slug (D204, D206, D217), with the Longshot Lance, the weapon that charges and fires one. What
 * a shooter and a watcher see and hear of the charge, and the slug's look in flight, are the client's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class ChargeGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack pistol() {
        return ModItems.weapon(PISTOL).of(new WeaponSpec(PISTOL, 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
    }

    /** A Longshot Lance of plain iron parts, loaded. */
    static ItemStack lance() {
        ResourceLocation pattern = id("longshot_lance");
        return ModItems.weapon(pattern).of(new WeaponSpec(pattern, 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
    }

    private static ServerPlayer shooter(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f); // along +x
        return p;
    }

    private static List<LaserBoltEntity> shotsOf(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(160)).stream().filter(b -> b.getOwner() == p).toList();
    }

    @GameTest(template = EMPTY, batch = "charge")
    public void a_charging_weapon_fires_on_release_after_its_charge_time_and_an_early_release_spends_nothing(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ItemStack sidearm = pistol();
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 2));
            h.assertTrue(Firing.chargeTicks(sidearm) == 0 && !WeaponItem.charges(sidearm) && sidearm.getUseDuration() == 0, "the pistol does not charge");
            h.assertTrue(Firing.chargeTicks(new Sheet().set(Stat.CHARGE_TIME, 1.5)) == 30 && Firing.chargeTicks(new Sheet().set(Stat.CHARGE_TIME, 1.05)) == 21 && Firing.chargeTicks(new Sheet().set(Stat.CHARGE_TIME, 0.01)) == 1 && Firing.chargeTicks((Sheet) null) == 0,
                    "a second and a half is thirty ticks; a part of a tick is a whole one");
            ItemStack gun = lance();
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            int full = Firing.shots(gun), need = Firing.chargeTicks(gun);
            long now = h.getLevel().getGameTime();
            h.assertTrue(need == 30 && full == 6 && WeaponItem.charges(gun) && gun.getUseDuration() == 72000 && Firing.ready(gun, now), "the Longshot Lance: thirty ticks of charge, six slugs, held like a bow; got " + need + " and " + full);
            // the press: held, heard, nothing fired
            Vec3 eyes = new Vec3(p.getX(), p.getEyeY(), p.getZ());
            HEARD.removeIf(s -> s.at().distanceToSqr(eyes) < 0.01); // what an earlier run in this same server was heard doing here
            gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            h.assertTrue(p.isUsingItem() && p.getUseItem() == gun && Firing.shots(gun) == full && shotsOf(h, p).isEmpty(), "the press starts the charge and fires nothing");
            h.assertTrue(HEARD.stream().filter(s -> s.sound().equals(id("weapon_charge")) && s.at().distanceToSqr(eyes) < 0.01).count() == 1, "the charge is heard at the shooter");
            // holding it fires nothing, however long
            for (int i = 0; i < 60; i++) gun.getItem().onUseTick(h.getLevel(), p, gun, 72000 - i);
            h.assertTrue(Firing.shots(gun) == full, "holding fires nothing");
            // let go a tick early: nothing, and nothing spent
            gun.releaseUsing(h.getLevel(), p, 72000 - (need - 1));
            h.assertTrue(Firing.shots(gun) == full && shotsOf(h, p).isEmpty() && gun.getDamageValue() == 0 && Firing.heat(gun, now) == 0 && !p.getCooldowns().isOnCooldown(gun.getItem()), "an early release fires and spends nothing");
            // let go on the last tick of the charge: one slug, at the slug's speed, and the wait begins
            gun.releaseUsing(h.getLevel(), p, 72000 - need);
            List<LaserBoltEntity> fired = shotsOf(h, p);
            h.assertTrue(fired.size() == 1 && fired.get(0) instanceof SlugEntity && fired.get(0).getType() == ModEntities.HEAVY_SLUG.get(), "a full charge fires one slug: " + fired);
            Vec3 v = fired.get(0).getDeltaMovement();
            h.assertTrue(Math.abs(v.length() - WeaponsConfig.SLUG_SPEED.get()) < 1e-6 && WeaponsConfig.SLUG_SPEED.get() == 6 && v.x > 5.9, "six blocks a tick along the aim: " + v);
            h.assertTrue(Firing.shots(gun) == full - 1 && gun.getDamageValue() == 2 && Math.abs(Firing.heat(gun, now) - 30) < 1e-6 && p.getCooldowns().isOnCooldown(gun.getItem()), "a slug, two points of wear and 30 heat are spent, and the wait between shots begins: wear " + gun.getDamageValue() + ", heat " + Firing.heat(gun, now));
            fired.forEach(net.minecraft.world.entity.Entity::discard);
            p.stopUsingItem();
            // a weapon that cannot fire does not start a charge
            ItemStack locked = lance();
            locked.getOrCreateTag().putLong(Firing.LOCKED_UNTIL, now + 100);
            ServerPlayer q = shooter(h, new BlockPos(2, 2, 4));
            q.setItemInHand(InteractionHand.MAIN_HAND, locked);
            locked.use(h.getLevel(), q, InteractionHand.MAIN_HAND);
            h.assertTrue(!Firing.ready(locked, now) && !q.isUsingItem(), "an overheated weapon does not charge");
            ItemStack worn = lance();
            worn.setDamageValue(worn.getMaxDamage() - 1);
            q.setItemInHand(InteractionHand.MAIN_HAND, worn);
            worn.use(h.getLevel(), q, InteractionHand.MAIN_HAND);
            h.assertTrue(!Firing.ready(worn, now) && !q.isUsingItem(), "nor one worn to its last point");
            ItemStack unloaded = lance();
            unloaded.getOrCreateTag().putInt(Firing.CHARGE, 0);
            q.setItemInHand(InteractionHand.MAIN_HAND, unloaded);
            unloaded.use(h.getLevel(), q, InteractionHand.MAIN_HAND);
            h.assertTrue(!Firing.ready(unloaded, now) && !q.isUsingItem(), "nor an empty one");
            // a weapon with no Charge time fires on the press
            ItemStack again = sidearm;
            ServerPlayer r = shooter(h, new BlockPos(2, 2, 6));
            r.setItemInHand(InteractionHand.MAIN_HAND, again);
            again.use(h.getLevel(), r, InteractionHand.MAIN_HAND);
            List<LaserBoltEntity> lance = shotsOf(h, r);
            h.assertTrue(lance.size() == 1 && !(lance.get(0) instanceof SlugEntity) && !r.isUsingItem(), "a weapon with no Charge time fires its lance on the press");
            lance.forEach(net.minecraft.world.entity.Entity::discard);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "charge_flight", timeoutTicks = 200)
    public void a_slug_hits_what_lies_between_one_tick_and_the_next_and_a_thin_wall_stops_it(GameTestHelper h) {
        // two lanes on one floor; a slug from x 2.5 is at 8.5 and 14.5 after its first two ticks, so both things below sit between its stops
        for (int x = 1; x <= 22; x++) for (int z = 2; z <= 10; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        TestPlayers.removeMobs(h); // the test world is kept between runs, and a zombie left on this spot by an earlier one would take the hit
        Zombie between = h.spawn(EntityType.ZOMBIE, new BlockPos(11, 2, 4));
        for (int y = 2; y <= 4; y++) for (int z = 7; z <= 9; z++) h.setBlock(new BlockPos(12, y, z), Blocks.STONE); // one block thick
        Zombie behind = h.spawn(EntityType.ZOMBIE, new BlockPos(17, 2, 8));
        between.setNoAi(true);
        behind.setNoAi(true);
        between.setBaby(false); // one zombie in twenty spawns a child, which a shot at eye height passes over
        behind.setBaby(false);
        float betweenHealth = between.getHealth(), behindHealth = behind.getHealth();
        ServerPlayer open = shooter(h, new BlockPos(2, 2, 4)), walled = shooter(h, new BlockPos(2, 2, 8));
        ItemStack a = lance(), b = lance();
        // a shot ends where the server is not running the world, and just after a start the far end of the lane may not be running yet: fire once it all is
        LaserBoltEntity[] slugs = new LaserBoltEntity[2];
        h.onEachTick(() -> {
            if (slugs[0] != null) return;
            for (int x = 0; x <= 23; x++) if (!h.getLevel().isPositionEntityTicking(h.absolutePos(new BlockPos(x, 3, 4)))) return;
            TestPlayers.removeMobsExcept(h, between, behind); // a zombie an earlier run left may only have been loaded since the start
            h.assertTrue(Firing.tryFire(h.getLevel(), open, a) == Firing.Refusal.NONE && Firing.tryFire(h.getLevel(), walled, b) == Firing.Refusal.NONE, "both fired");
            h.assertTrue(shotsOf(h, open).size() == 1 && shotsOf(h, open).get(0) instanceof SlugEntity && shotsOf(h, walled).size() == 1, "two slugs in flight");
            slugs[0] = shotsOf(h, open).get(0);
            slugs[1] = shotsOf(h, walled).get(0);
        });
        h.succeedWhen(() -> {
            h.assertTrue(slugs[0] != null, "the lane is not being run by the server yet");
            String where = " (slug " + (slugs[0].isRemoved() ? "gone" : "flying") + " at " + slugs[0].position() + " after " + slugs[0].travelled() + " blocks)";
            h.assertTrue(between.getHealth() < betweenHealth, "the zombie between two of the slug's stops was hit: " + between.getHealth() + where);
            h.assertTrue(slugs[0].isRemoved() && slugs[1].isRemoved(), "both slugs are gone");
            h.assertTrue(slugs[0].travelled() <= 12 && slugs[1].travelled() <= 12, "each within its second tick: " + slugs[0].travelled() + ", " + slugs[1].travelled());
            h.assertTrue(behind.getHealth() == behindHealth, "the wall between two stops kept the zombie behind it safe");
            h.assertTrue(between.getLastDamageSource() != null && between.getLastDamageSource().is(Damage.SLUG) && between.getLastDamageSource().getEntity() == open, "dealt as a slug's hit, the shooter's");
            TestPlayers.removeMobs(h);
        });
    }

    @GameTest(template = EMPTY, batch = "charge_range", timeoutTicks = 200)
    public void a_slug_fades_at_its_range_is_never_saved_and_tells_clients_its_true_speed(GameTestHelper h) {
        ServerPlayer p = shooter(h, new BlockPos(2, 5, 10));
        SlugEntity slug = new SlugEntity(h.getLevel(), p, 30, 20, 12, 0x19D3B0); // a twelve-block range, so its whole flight is inside the test's own space
        slug.fly(new Vec3(6, 0, 0));
        h.assertTrue(!slug.shouldBeSaved(), "a slug is not written to disk");
        var types = h.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        var holder = types.getHolderOrThrow(Damage.SLUG);
        h.assertTrue(holder.is(DamageTypeTags.BYPASSES_ARMOR) && holder.is(DamageTypeTags.IS_PROJECTILE) && types.getHolderOrThrow(Damage.LASER).is(DamageTypeTags.BYPASSES_ARMOR), "the slug's damage follows the laser's rules");
        // the spawn tells the flight whole: six blocks a tick is more than the game's own packets carry
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        slug.writeSpawnData(buf);
        SlugEntity seen = new SlugEntity(ModEntities.HEAVY_SLUG.get(), h.getLevel());
        seen.readSpawnData(buf);
        h.assertTrue(seen.getDeltaMovement().equals(new Vec3(6, 0, 0)), "a client is told six blocks a tick: " + seen.getDeltaMovement());
        FriendlyByteBuf wild = new FriendlyByteBuf(Unpooled.buffer());
        wild.writeDouble(900).writeDouble(Double.NaN).writeDouble(0);
        seen.readSpawnData(wild);
        h.assertTrue(seen.getDeltaMovement().equals(new Vec3(6, 0, 0)), "a speed that is no speed is not taken");
        // the rings of its trail: every third block of the flight, the stretch's end counted and its start not
        h.assertTrue(java.util.Arrays.equals(SlugEntity.ringsBetween(0, 6), new double[]{3, 6}) && java.util.Arrays.equals(SlugEntity.ringsBetween(6, 12), new double[]{9, 12}), "six blocks a tick: two rings a tick, none twice");
        h.assertTrue(java.util.Arrays.equals(SlugEntity.ringsBetween(4, 5), new double[0]) && java.util.Arrays.equals(SlugEntity.ringsBetween(2.5, 3.5), new double[]{3}), "a short stretch has a ring only where a third block falls in it");
        int rings = 0;
        for (double d = 0; d < 400; d += 2.4) rings += SlugEntity.ringsBetween(d, d + 2.4).length;
        h.assertTrue(rings == 133 && SlugEntity.ringsBetween(0, 1e9).length == 0 && SlugEntity.ringsBetween(5, Double.NaN).length == 0, "at any speed a 400-block flight has its 133 rings; a stretch that is no stretch has none: " + rings);
        ServerPlayer idle = shooter(h, new BlockPos(2, 5, 12));
        h.assertTrue(WeaponItem.chargeShare(idle) == 0, "nobody not charging a weapon has a charge");
        boolean[] flying = new boolean[1];
        h.onEachTick(() -> { // as in the flight test: only once the server is running the whole lane
            if (flying[0]) return;
            for (int x = 0; x <= 23; x++) if (!h.getLevel().isPositionEntityTicking(h.absolutePos(new BlockPos(x, 6, 10)))) return;
            flying[0] = h.getLevel().addFreshEntity(slug);
        });
        h.succeedWhen(() -> {
            h.assertTrue(flying[0] && slug.isRemoved(), "the slug faded; travelled " + slug.travelled());
            h.assertTrue(slug.travelled() >= 12 && slug.travelled() < 12 + 6 + 0.01, "it went its range and no further than a tick past it: " + slug.travelled());
        });
    }

    private record Heard(ResourceLocation sound, Vec3 at) {
    }

    private static final List<Heard> HEARD = new java.util.concurrent.CopyOnWriteArrayList<>();

    static {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.PlayLevelSoundEvent.AtPosition e) -> {
            if (e.getSound() != null && !e.getLevel().isClientSide) HEARD.add(new Heard(e.getSound().value().getLocation(), e.getPosition()));
        });
    }
}
