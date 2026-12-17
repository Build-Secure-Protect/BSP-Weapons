package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModEffects;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.Disruption;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * What an EMP leaves on whoever it hits (D379, D381, D389, D401): the two kinds of damage, Disrupted and its lock on
 * energy weapons, the spell of safety after it, and the shock. The rules are called here as a hit would call
 * them; the Arc Disruptor's own tests fire it.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class EmpGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack pistol(String cell) {
        WeaponSpec spec = new WeaponSpec(id("laser_pistol"), 2, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id(cell), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("magnatite"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
        return ModItems.weapon(id("laser_pistol")).of(spec);
    }

    private static ServerPlayer player(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f);
        TestPlayers.setMode(p, GameType.SURVIVAL);
        return p;
    }

    /** A husk that stands where it is put: its health is the shock's doing alone. */
    private static Zombie husk(GameTestHelper h, BlockPos at) {
        Zombie z = h.spawn(EntityType.HUSK, at);
        z.setNoAi(true);
        return z;
    }

    @GameTest(template = EMPTY, batch = "emp_data")
    public void the_emp_kinds_of_damage_and_the_two_effects_are_there(GameTestHelper h) {
        DamageSource pulse = Damage.named(h.getLevel(), Damage.EMP.location(), null, null), shock = Damage.named(h.getLevel(), Damage.EMP_SHOCK.location(), null, null);
        h.assertTrue(pulse != null && shock != null, "this server knows both kinds");
        for (DamageSource s : List.of(pulse, shock)) {
            h.assertTrue(!s.is(DamageTypeTags.BYPASSES_ARMOR) && !s.is(DamageTypeTags.BYPASSES_RESISTANCE) && !s.is(DamageTypeTags.BYPASSES_EFFECTS) && !s.is(DamageTypeTags.BYPASSES_ENCHANTMENTS), "armour, Resistance and Protection all count against it");
        }
        h.assertTrue(ModEffects.DISRUPTED.get().getCurativeItems().isEmpty() && ModEffects.SHOCKED.get().getCurativeItems().isEmpty(), "nothing cures either");
        h.assertTrue(!ModEffects.DISRUPTED.get().isBeneficial() && !ModEffects.SHOCKED.get().isBeneficial(), "both are harmful");
        h.assertTrue(ModEffects.SHOCKED.get().getAttributeModifiers().containsKey(Attributes.MOVEMENT_SPEED)
                && Math.abs(ModEffects.SHOCKED.get().getAttributeModifiers().get(Attributes.MOVEMENT_SPEED).getAmount() + ModEffects.SHOCK_SLOW) < 1e-9, "Shocked slows by the game's Slowness I");
        h.assertTrue(ModEffects.DISRUPTED.get().getAttributeModifiers().isEmpty(), "Disrupted slows nobody");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "emp")
    public void disrupted_hands_cannot_fire_an_energy_weapon_and_can_fire_one_that_loads_rounds(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerPlayer p = player(h, new BlockPos(2, 2, 2));
            ItemStack gun = pistol("energy_cell"), mag = pistol("magazine");
            WeaponEnergy.setStored(gun, WeaponEnergy.capacity(gun));
            long now = h.getLevel().getGameTime();
            int full = WeaponEnergy.stored(gun);
            h.assertTrue(full > 0 && Firing.check(gun, now, p) == Firing.Refusal.NONE, "a charged pistol is ready before the hit");
            h.assertTrue(!Disruption.locks(p, gun) && !Disruption.safe(p, now), "and its holder is neither Disrupted nor safe");

            h.assertTrue(Disruption.apply(p, null, 60), "the hit takes");
            MobEffectInstance d = p.getEffect(ModEffects.DISRUPTED.get()), s = p.getEffect(ModEffects.SHOCKED.get());
            h.assertTrue(d != null && d.getDuration() == 60, "Disrupted for the time asked: " + d);
            h.assertTrue(s != null && s.getDuration() == Disruption.shockTicks() && Disruption.shockTicks() == 100, "Shocked for five seconds: " + s);
            h.assertTrue(Firing.check(gun, now, p) == Firing.Refusal.DISRUPTED, "the energy pistol is refused: " + Firing.check(gun, now, p));
            h.assertTrue(Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.DISRUPTED && WeaponEnergy.stored(gun) == full, "nothing is fired and no energy is spent");
            h.assertTrue(h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(8)).stream().noneMatch(b -> b.getOwner() == p), "no lance left the pistol");
            h.assertTrue(!Disruption.locks(p, mag) && Firing.check(mag, now, p) != Firing.Refusal.DISRUPTED, "a pistol with a Magazine is not locked: " + Firing.check(mag, now, p));
            h.assertTrue(Firing.check(gun, now, null) == Firing.Refusal.NONE, "the lock is the holder's, not the weapon's: in no hands it is ready");

            // not renewed, not lengthened (D381)
            h.assertTrue(!Disruption.apply(p, null, 400), "a second hit while it lasts does nothing");
            h.assertTrue(p.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 60 && p.getEffect(ModEffects.SHOCKED.get()).getDuration() == 100, "and neither time grew");

            // never longer than the ceiling, and never on a player in creative
            ServerPlayer q = player(h, new BlockPos(4, 2, 2));
            h.assertTrue(Disruption.apply(q, null, 100_000) && q.getEffect(ModEffects.DISRUPTED.get()).getDuration() == Disruption.MAX_DISRUPT_TICKS, "the longest Disruption is the ceiling");
            ServerPlayer c = player(h, new BlockPos(6, 2, 2));
            TestPlayers.setMode(c, GameType.CREATIVE);
            h.assertTrue(!Disruption.apply(c, null, 60) && !Disruption.disrupted(c), "a creative player is not Disrupted");
            h.assertTrue(!Disruption.apply(p, null, 0) && !Disruption.apply(p, null, -5), "no time is no hit");
            h.succeed();
        });
    }

    /** D440, D444: an EMP Cell's spell stops only a Disruption no longer than the Cell's, so it shields nobody from a pulse; a pulse's spell stops every one. */
    @GameTest(template = EMPTY, batch = "emp")
    public void an_emp_cells_spell_of_safety_stops_no_pulse_and_a_pulses_spell_stops_every_disruption(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        Zombie z = husk(h, new BlockPos(5, 2, 5));
        long now = h.getLevel().getGameTime();
        h.assertTrue(Disruption.apply(z, null, 20, false) && !z.hasEffect(ModEffects.SHOCKED.get()) && z.getPersistentData().getInt(Disruption.SAFE_FOR) == 20, "an EMP Cell's second takes and its length is kept");
        h.assertTrue(!Disruption.apply(z, null, 60), "while it lasts nothing takes, however long (D381)");
        z.removeEffect(ModEffects.DISRUPTED.get()); // as if the second had passed: the spell stands
        h.assertTrue(Disruption.safe(z, now) && Disruption.safeFrom(z, now, 20) && Disruption.safeFrom(z, now, 5) && !Disruption.safeFrom(z, now, 21), "the spell stops a second or less, and nothing longer");
        h.assertTrue(!Disruption.apply(z, null, 20, false) && !Disruption.apply(z, null, 12), "a second Cell hit does not take inside it");
        h.assertTrue(Disruption.apply(z, null, 60) && z.hasEffect(ModEffects.SHOCKED.get()) && z.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 60, "a pulse of three seconds takes whole");
        h.assertTrue(!z.getPersistentData().contains(Disruption.SAFE_FOR) && z.getPersistentData().getLong(Disruption.SAFE_UNTIL) == now + 60 + Disruption.safeTicks(), "and the spell is the pulse's own from then, with no length");
        z.removeEffect(ModEffects.DISRUPTED.get());
        h.assertTrue(Disruption.safeFrom(z, now, Disruption.MAX_DISRUPT_TICKS) && !Disruption.apply(z, null, 60) && !Disruption.apply(z, null, 20, false) && !Disruption.apply(z, null, 400), "inside a pulse's spell nothing takes: not a pulse as long, a Cell, or a longer pulse");
        z.discard();
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "emp", timeoutTicks = 400)
    public void after_disruption_ends_five_seconds_pass_before_the_next_can_take(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        Zombie z = husk(h, new BlockPos(3, 2, 3));
        long start = h.getLevel().getGameTime();
        h.assertTrue(Disruption.apply(z, null, 20), "a one-second Disruption takes on a husk");
        h.assertTrue(Disruption.safeTicks() == 100 && z.getPersistentData().getLong(Disruption.SAFE_UNTIL) == start + 120, "safe until five seconds after it ends");
        boolean[] seen = new boolean[2];
        h.succeedWhen(() -> {
            long now = h.getLevel().getGameTime();
            if (!Disruption.disrupted(z) && now < start + 115 && !seen[0]) { // ended, and well inside the spell
                h.assertTrue(Disruption.safe(z, now) && !Disruption.apply(z, null, 20) && !Disruption.disrupted(z), "inside the spell nothing takes");
                seen[0] = true;
            }
            h.assertTrue(seen[0], "the Disruption has ended once");
            h.assertTrue(now >= start + 120, "the spell has run out");
            if (!seen[1]) {
                h.assertTrue(!Disruption.safe(z, now) && Disruption.apply(z, null, 20) && Disruption.disrupted(z), "after it, the next hit takes");
                seen[1] = true;
            }
            // a time set further off than any spell could reach is no spell (a forged or stale tag)
            z.removeEffect(ModEffects.DISRUPTED.get());
            z.getPersistentData().putLong(Disruption.SAFE_UNTIL, now + 1_000_000);
            h.assertTrue(!Disruption.safe(z, now), "a spell of a million ticks is not believed");
            z.discard();
        });
    }

    @GameTest(template = EMPTY, batch = "emp", timeoutTicks = 400)
    public void the_shock_slows_and_hurts_once_a_second_for_five_seconds_and_milk_does_not_end_it(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        Zombie z = husk(h, new BlockPos(3, 2, 3));
        z.setHealth(z.getMaxHealth());
        float before = z.getHealth();
        h.assertTrue(Disruption.apply(z, null, 60), "the hit takes");
        h.assertTrue(z.curePotionEffects(new ItemStack(Items.MILK_BUCKET)) == false && Disruption.disrupted(z) && z.hasEffect(ModEffects.SHOCKED.get()), "milk cures neither");
        h.assertTrue(z.getAttribute(Attributes.MOVEMENT_SPEED).getValue() < z.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue() * 0.86, "it is slowed while Shocked");
        h.succeedWhen(() -> {
            h.assertTrue(!z.hasEffect(ModEffects.SHOCKED.get()), "the shock has run its five seconds");
            float lost = before - z.getHealth();
            // five shocks of 1, each cut a little by a husk's own two points of armour (0.94 each)
            h.assertTrue(lost > 4.4 && lost < 5.01, "five shocks of half a heart, less its armour: " + lost);
            h.assertTrue(z.getLastDamageSource() != null && z.getLastDamageSource().is(Damage.EMP_SHOCK) && z.getLastDamageSource().getEntity() == null, "with no shooter it is nobody's shock");
            h.assertTrue(Math.abs(z.getAttribute(Attributes.MOVEMENT_SPEED).getValue() - z.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue()) < 1e-9, "and its speed is its own again");
            z.discard();
        });
    }

    @GameTest(template = EMPTY, batch = "emp", timeoutTicks = 200)
    public void a_shock_is_its_shooters_hit_while_the_shooter_is_here(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        Zombie shooter = husk(h, new BlockPos(8, 2, 3)), z = husk(h, new BlockPos(3, 2, 3));
        h.assertTrue(Disruption.apply(z, shooter, 60) && z.getPersistentData().getUUID(Disruption.BY).equals(shooter.getUUID()), "the hit takes and its shooter is kept");
        h.succeedWhen(() -> {
            DamageSource last = z.getLastDamageSource();
            h.assertTrue(last != null, "a shock has landed");
            h.assertTrue(last.is(Damage.EMP) && last.getEntity() == shooter && last.getDirectEntity() == shooter, "it is the shooter's, dealt as an EMP, the shooter its source as well as its author");
            shooter.discard();
            z.discard();
        });
    }

    /** Armour stands take no EMP, so they are not counted among the sixteen things a burst acts on. */
    @GameTest(template = EMPTY, batch = "emp")
    public void armour_stands_round_a_target_do_not_use_up_the_burst(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        BlockPos at = new BlockPos(8, 2, 8);
        java.util.List<net.minecraft.world.entity.decoration.ArmorStand> stands = new java.util.ArrayList<>();
        for (int i = 0; i < com.mrgregles.bsp_weapons.weapon.EmpBurst.MAX_TARGETS + 4; i++) stands.add(h.spawn(EntityType.ARMOR_STAND, at));
        Zombie z = husk(h, new BlockPos(10, 2, 8));
        Vec3 centre = h.absoluteVec(Vec3.atBottomCenterOf(at)).add(0, 1, 0);
        // a mob spawned this tick is not found by an area search until the ground there is ticking: wait for it
        h.startSequence().thenWaitUntil(() -> h.assertTrue(z.tickCount >= 2, "the husk has ticked")).thenExecute(() -> {
            java.util.List<net.minecraft.world.entity.LivingEntity> landed = com.mrgregles.bsp_weapons.weapon.EmpBurst.detonate(h.getLevel(), centre, 3, null, 2, 60);
            h.assertTrue(landed.size() == 1 && landed.get(0) == z && Disruption.disrupted(z), "twenty armour stands nearer the middle, and the husk behind them is still hit: " + landed.size());
            stands.forEach(net.minecraft.world.entity.Entity::discard);
            z.discard();
        }).thenSucceed();
    }

    /**
     * D496: a shock the rules refuse (here a player shocked by a husk: in the game a mob's burst passes over players and
     * a single shot adds no shock, but without Region Guard nothing else refuses one, and the refusal is the same) is never
     * taken off inside its own tick, which would skip the player's other effects for that tick. It stays, hurts no more,
     * and runs out by its time while every other effect loses one tick a tick; with the husk gone after the refusal it
     * would hurt as nobody's, so the refusal is seen to hold. A new shock clears the refusal. The
     * test's player is not in the world, so its effects are ticked here by hand, one tick at a time, and its spawn
     * safety is ended by hand too, so that it can be hurt.
     */
    @GameTest(template = EMPTY, batch = "emp")
    public void a_refused_shock_runs_out_by_its_time_and_the_other_effects_tick_on(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        ServerPlayer p = player(h, new BlockPos(2, 2, 2));
        Zombie shooter = husk(h, new BlockPos(6, 2, 6));
        // a new player cannot be hurt for its first three seconds, which only the full player tick counts down: end them, so "hurt nobody" means something
        try {
            java.lang.reflect.Field spawnSafe = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            spawnSafe.setAccessible(true);
            spawnSafe.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("the test cannot end its player's spawn safety", e);
        }
        MobEffect[] others = {MobEffects.NIGHT_VISION, MobEffects.LUCK, MobEffects.GLOWING, MobEffects.DIG_SPEED,
                MobEffects.WATER_BREATHING, MobEffects.FIRE_RESISTANCE, MobEffects.INVISIBILITY, MobEffects.SLOW_FALLING};
        for (MobEffect e : others) p.addEffect(new MobEffectInstance(e, 400, 0, false, false, false));
        float health = p.getHealth();
        h.assertTrue(Disruption.apply(p, shooter, 60) && p.getEffect(ModEffects.SHOCKED.get()).getDuration() == 100, "the hit takes, with five seconds of shock");
        h.assertTrue(!p.getPersistentData().contains(Disruption.SHOCK_OFF), "and the shock is not yet refused");

        for (int i = 1; i <= 100; i++) {
            p.baseTick();
            for (MobEffect e : others) {
                MobEffectInstance on = p.getEffect(e);
                h.assertTrue(on != null && on.getDuration() == 400 - i, "after tick " + i + " " + e.getDescriptionId() + " has lost one tick a tick: " + on);
            }
            MobEffectInstance shock = p.getEffect(ModEffects.SHOCKED.get());
            if (i < 100) h.assertTrue(shock != null && shock.getDuration() == 100 - i, "after tick " + i + " the shock is still on, running out: " + shock);
            else h.assertTrue(shock == null, "after its five seconds the shock has run out: " + shock);
            h.assertTrue(p.getHealth() == health, "after tick " + i + " the refused shock has hurt nobody: " + p.getHealth());
            if (i == 20) {
                h.assertTrue(p.getPersistentData().getLong(Disruption.SHOCK_OFF) == h.getLevel().getGameTime() + 81, "by its first second the shock is refused till it ends: " + p.getPersistentData().getLong(Disruption.SHOCK_OFF));
                shooter.discard(); // from here a shock that was not held to its refusal would hurt as nobody's
            }
        }
        h.assertTrue(!Disruption.disrupted(p), "the Disruption ran its three seconds too");

        // a new shock, nobody's, is not refused and hurts
        p.getPersistentData().remove(Disruption.SAFE_UNTIL);
        h.assertTrue(Disruption.apply(p, null, 60) && !p.getPersistentData().contains(Disruption.SHOCK_OFF), "a new shock clears the refusal");
        for (int i = 1; i <= 20; i++) p.baseTick();
        h.assertTrue(p.getHealth() < health, "and its first second hurts: " + p.getHealth() + " of " + health);
        p.removeEffect(ModEffects.SHOCKED.get());

        // a refusal whose time is past holds no Shocked put on by anything else (an operator's /effect, say)
        p.getPersistentData().putLong(Disruption.SHOCK_OFF, h.getLevel().getGameTime());
        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 0; // a player's cooldown after a hurt is counted down only in the full player tick
        p.addEffect(new MobEffectInstance(ModEffects.SHOCKED.get(), 40, 0, false, true, true));
        for (int i = 1; i <= 20; i++) p.baseTick();
        h.assertTrue(p.getHealth() < p.getMaxHealth(), "a later Shocked is not held to a refusal that has ended: " + p.getHealth());
        h.succeed();
    }
}
