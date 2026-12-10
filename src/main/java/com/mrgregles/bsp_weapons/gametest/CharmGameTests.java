package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.Curios;
import com.mrgregles.bsp_weapons.item.GroundingCharmItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModEffects;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Disruption;
import com.mrgregles.bsp_weapons.weapon.EmpBurst;
import com.mrgregles.bsp_weapons.weapon.EmpDrain;
import com.mrgregles.bsp_weapons.weapon.Grounding;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The Grounding Charm (D413, D414, D416): it halves the times an EMP puts on its wearer and the energy they lose, wears
 * a point for each pulse it softens and breaks at none; it counts in the off hand without Curios and in a Curios slot
 * with it. The same tests run both ways: a run with {@code -PwithCurios} puts the charm in the charm slot this mod's
 * data gives players, and a mob, which has no such slot, is then not shielded at all.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class CharmGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack charm() {
        return new ItemStack(ModItems.GROUNDING_CHARM.get());
    }

    private static ItemStack pistol() {
        WeaponSpec spec = new WeaponSpec(id("laser_pistol"), 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
        ItemStack stack = ModItems.weapon(id("laser_pistol")).of(spec);
        WeaponEnergy.setStored(stack, WeaponEnergy.capacity(stack));
        return stack;
    }

    private static ServerPlayer player(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f);
        TestPlayers.setMode(p, GameType.SURVIVAL);
        return p;
    }

    /** Puts a charm on where it counts on this server: the charm slot with Curios, the off hand without. Returns the stack worn. */
    private static ItemStack wear(GameTestHelper h, LivingEntity wearer) {
        ItemStack stack = charm();
        if (Curios.isLoaded()) h.assertTrue(Curios.wear(wearer, "charm", stack), "with Curios a player has the charm slot this mod's data gives them");
        else wearer.setItemInHand(InteractionHand.OFF_HAND, stack);
        return stack;
    }

    private static void forget(LivingEntity e) {
        e.removeEffect(ModEffects.DISRUPTED.get());
        e.removeEffect(ModEffects.SHOCKED.get());
        e.getPersistentData().remove(Disruption.SAFE_UNTIL);
        e.getPersistentData().remove(Disruption.SAFE_FOR);
    }

    @GameTest(template = EMPTY, batch = "charm")
    public void the_charm_is_an_item_that_wears_and_its_slot_and_tag_are_in_the_mods_data(GameTestHelper h) {
        ItemStack stack = charm();
        h.assertTrue(stack.getMaxDamage() == GroundingCharmItem.POINTS && GroundingCharmItem.POINTS == 30 && stack.getMaxStackSize() == 1 && stack.isDamageableItem(), "thirty points, one to a stack");
        h.assertTrue(Enchantments.UNBREAKING.canEnchant(stack) && Enchantments.MENDING.canEnchant(stack) && stack.getItem().getEnchantmentValue(stack) > 0, "Unbreaking and Mending go on it (D414)");
        h.assertTrue(GroundingCharmItem.halved(60) == 30 && GroundingCharmItem.halved(100) == 50 && GroundingCharmItem.halved(5) == 3 && GroundingCharmItem.halved(1) == 1 && GroundingCharmItem.halved(0) == 0 && GroundingCharmItem.halved(-4) == 0, "a time is halved, and a time that was any is never none");
        h.assertTrue(CharmGameTests.class.getResource("/data/" + BspWeapons.MODID + "/curios/entities/charm.json") != null, "the file that gives players a charm slot is among the mod's files");
        h.assertTrue(stack.is(TagKey.create(Registries.ITEM, new ResourceLocation("curios", "charm"))), "the charm is in Curios' charm tag, with Curios or without");
        ServerPlayer p = player(h, new BlockPos(2, 2, 2));
        h.assertTrue(GroundingCharmItem.on(p).isEmpty(), "a player with none wears none");
        p.setItemInHand(InteractionHand.MAIN_HAND, charm());
        p.getInventory().setItem(20, charm());
        h.assertTrue(GroundingCharmItem.on(p).isEmpty(), "one in the main hand or the pack does not count");
        p.setItemInHand(InteractionHand.OFF_HAND, charm());
        h.assertTrue(GroundingCharmItem.on(p).isEmpty() == Curios.isLoaded(), "one in the off hand counts only where Curios is not installed (D416)");
        if (Curios.isLoaded()) {
            ItemStack worn = wear(h, p);
            h.assertTrue(GroundingCharmItem.on(p) == worn && Curios.find(p, worn.getItem()) == worn && Curios.worn(p).size() == 1, "worn in the charm slot it counts, and it is the very stack");
            Zombie z = h.spawn(EntityType.HUSK, new BlockPos(4, 2, 2));
            z.setItemInHand(InteractionHand.OFF_HAND, charm());
            h.assertTrue(GroundingCharmItem.on(z).isEmpty() && Curios.worn(z).isEmpty() && !Curios.wear(z, "charm", charm()), "a mob has no charm slot, and with Curios its off hand does not count");
            z.discard();
        } else {
            h.assertTrue(Curios.worn(p).isEmpty() && Curios.find(p, stack.getItem()).isEmpty() && !Curios.wear(p, "charm", stack), "without Curios its adapter finds nothing and does nothing");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "charm")
    public void worn_it_halves_the_disruption_the_shock_and_the_grounding_and_wears_a_point_a_pulse(GameTestHelper h) {
        ServerPlayer p = player(h, new BlockPos(2, 2, 6));
        ItemStack worn = wear(h, p);
        long now = h.getLevel().getGameTime();
        h.assertTrue(Disruption.shockTicks() == 100 && Grounding.ticks() == 200, "five seconds of shock and ten of grounding as configured");
        h.assertTrue(Disruption.apply(p, null, 60), "a three-second pulse takes on the wearer");
        h.assertTrue(p.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 30 && p.getEffect(ModEffects.SHOCKED.get()).getDuration() == 50, "Disrupted for a second and a half, Shocked for two and a half");
        h.assertTrue(p.getPersistentData().getLong(Grounding.UNTIL) == now + 100 && Grounding.grounded(p), "their jetpack and suit are off for five seconds, not ten");
        h.assertTrue(p.getPersistentData().getLong(Disruption.SAFE_UNTIL) == now + 30 + Disruption.safeTicks(), "the five seconds of safety follow the shorter Disruption whole");
        h.assertTrue(worn.getDamageValue() == 1, "the pulse it softened cost it one point: " + worn.getDamageValue());
        h.assertTrue(!Disruption.apply(p, null, 60) && worn.getDamageValue() == 1, "a pulse that does not take costs it nothing");
        // an EMP Cell's second is halved too, and costs a point
        forget(p);
        h.assertTrue(Disruption.apply(p, null, 20, false) && p.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 10 && !p.hasEffect(ModEffects.SHOCKED.get()) && worn.getDamageValue() == 2, "an EMP Cell's hit lasts half a second on the wearer");
        // without the charm the same pulse is whole
        ServerPlayer bare = player(h, new BlockPos(4, 2, 6));
        h.assertTrue(Disruption.apply(bare, null, 60) && bare.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 60 && bare.getEffect(ModEffects.SHOCKED.get()).getDuration() == 100 && bare.getPersistentData().getLong(Grounding.UNTIL) == now + 200, "a player with no charm takes it whole");
        // the caller that says the charm's part itself (a burst) is not charged twice
        forget(p);
        h.assertTrue(Disruption.apply(p, null, 60, true, true) && p.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 30 && worn.getDamageValue() == 2, "told it is softened, it halves and leaves the wear to its caller");
        // at its last point it breaks
        forget(p);
        worn.setDamageValue(GroundingCharmItem.POINTS - 1);
        h.assertTrue(Disruption.apply(p, null, 60) && p.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 30, "its last pulse is still softened");
        h.assertTrue(worn.isEmpty() && GroundingCharmItem.on(p).isEmpty(), "and then it is gone");
        forget(p);
        h.assertTrue(Disruption.apply(p, null, 60) && p.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 60, "the next pulse is whole");
        Grounding.tick(p);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "charm")
    public void it_halves_the_energy_lost_and_a_burst_costs_it_one_point_however_much_it_softened(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        // what a burst does to a mob that wears one: only where a mob can wear one, which is the off hand without Curios
        Zombie z = h.spawn(EntityType.HUSK, new BlockPos(3, 2, 10));
        z.setNoAi(true);
        ItemStack gun = pistol(), worn = charm();
        int full = WeaponEnergy.stored(gun);
        z.setItemInHand(InteractionHand.MAIN_HAND, gun);
        z.setItemInHand(InteractionHand.OFF_HAND, worn);
        Vec3 at = z.position().add(0, 1, 0);
        // a mob spawned this tick is not found by an area search until the ground there is ticking: wait for it
        h.startSequence().thenWaitUntil(() -> h.assertTrue(z.tickCount >= 2, "the husk has ticked")).thenExecute(() -> {
            boolean shielded = !Curios.isLoaded();
            h.assertTrue(EmpBurst.detonate(h.getLevel(), at, 3, null, 0, 60, 0.5).contains(z), "the burst lands on the husk");
            h.assertTrue(z.getEffect(ModEffects.DISRUPTED.get()).getDuration() == (shielded ? 30 : 60), "Disrupted for " + (shielded ? "half the time" : "the whole time, a mob having no charm slot"));
            h.assertTrue(WeaponEnergy.stored(gun) == (int) Math.floor(full * (shielded ? 0.75 : 0.5)), "its weapon loses " + (shielded ? "a quarter, half of the half" : "the half") + ": " + WeaponEnergy.stored(gun) + " of " + full);
            h.assertTrue(worn.getDamageValue() == (shielded ? 1 : 0), "one point for the one pulse, though it softened the Disruption and the loss both: " + worn.getDamageValue());
            // inside the spell of safety the loss still lands, softened, and costs a point; with nothing left to lose it costs none
            int before = WeaponEnergy.stored(gun);
            EmpBurst.detonate(h.getLevel(), at, 3, null, 0, 60, 0.5);
            h.assertTrue(WeaponEnergy.stored(gun) == (int) Math.floor(before * (shielded ? 0.75 : 0.5)) && worn.getDamageValue() == (shielded ? 2 : 0), "a second pulse takes its softened share and a second point");
            z.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            EmpBurst.detonate(h.getLevel(), at, 3, null, 0, 60, 0.5);
            h.assertTrue(worn.getDamageValue() == (shielded ? 2 : 0), "a pulse that neither Disrupts nor takes energy costs the charm nothing");
            z.discard();
            // what a wearer has in a Curios slot loses energy like what they hold (D380, with the adapter)
            ServerPlayer p = player(h, new BlockPos(6, 2, 10));
            ItemStack carried = pistol();
            if (Curios.isLoaded()) {
                h.assertTrue(Curios.wear(p, "charm", carried) && EmpDrain.drain(p, 0.5) == 1 && WeaponEnergy.stored(carried) == (int) Math.floor(full * 0.5), "a thing worn in a Curios slot loses its share: " + WeaponEnergy.stored(carried));
            } else {
                p.getInventory().setItem(20, carried);
                h.assertTrue(EmpDrain.drain(p, 0.5) == 0 && WeaponEnergy.stored(carried) == full, "what is only carried loses nothing");
            }
        }).thenSucceed();
    }
}
