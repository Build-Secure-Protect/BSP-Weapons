package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.target.RangeTargetBlock;
import com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * The Range Target's rules (D281, D292, D299, D301, D302): the signal by nearness to a face's centre, a shot of this
 * mod's read with its Block damage and never breaking it, arrows and thrown things by the game's own figures, a swing by
 * Attack Damage, what cannot be read, clearing, the signal ending, and mining with a pickaxe.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TargetGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final BlockPos AT = new BlockPos(10, 3, 6);

    private static RangeTargetBlockEntity target(GameTestHelper h) {
        h.setBlock(AT, Blocks.AIR);
        h.setBlock(AT, ModBlocks.RANGE_TARGET.get().defaultBlockState().setValue(RangeTargetBlock.FACING, Direction.WEST));
        return (RangeTargetBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(AT));
    }

    private static ServerPlayer player(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f); // looks along +x
        return p;
    }

    /** A hit on the west face, {@code up} and {@code along} blocks off its centre. */
    private static BlockHitResult west(GameTestHelper h, double up, double along) {
        BlockPos pos = h.absolutePos(AT);
        return new BlockHitResult(new Vec3(pos.getX(), pos.getY() + 0.5 + up, pos.getZ() + 0.5 + along), Direction.WEST, pos, false);
    }

    private static BlockState state(GameTestHelper h) {
        return h.getLevel().getBlockState(h.absolutePos(AT));
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-3;
    }

    @GameTest(template = EMPTY, batch = "target")
    public void the_signal_is_15_at_a_faces_centre_and_1_at_its_edge(GameTestHelper h) {
        Vec3 c = new Vec3(100, 64.5, -7.5); // the centre of a west face
        h.assertTrue(RangeTargetBlock.signalAt(Direction.WEST, c) == 15, "the centre gives 15");
        h.assertTrue(RangeTargetBlock.signalAt(Direction.WEST, c.add(0, 0.25, 0)) == 8 && RangeTargetBlock.signalAt(Direction.WEST, c.add(0, 0, -0.25)) == 8, "half way out gives 8, up or along");
        h.assertTrue(RangeTargetBlock.signalAt(Direction.WEST, c.add(0, 0.499, 0.1)) == 1, "the edge gives 1");
        h.assertTrue(RangeTargetBlock.signalAt(Direction.UP, new Vec3(100.5, 65, -7.5)) == 15 && RangeTargetBlock.signalAt(Direction.UP, new Vec3(100.9, 65, -7.5)) == 3, "the top face counts the same way");
        h.assertTrue(near(RangeTargetBlockEntity.swingDamage(7, 0, 1), 7) && near(RangeTargetBlockEntity.swingDamage(7, 1.25f, 1), 8.25) && near(RangeTargetBlockEntity.swingDamage(7, 1, 0.5f), 7 * 0.4 + 0.5),
                "a swing is the game's sum: the whole at full strength, enchantments added, less for a swing too soon");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "target_signal", timeoutTicks = 200)
    public void a_shot_of_this_mod_is_read_with_its_block_damage_and_never_breaks_the_target(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            RangeTargetBlockEntity t = target(h);
            BlockPos pos = h.absolutePos(AT);
            ServerPlayer p = player(h, new BlockPos(4, 2, 6));
            h.assertTrue(t != null && t.hits() == 0 && state(h).getValue(RangeTargetBlock.POWER) == 0, "a new target has no figures and gives no signal");
            LaserBoltEntity slug = new LaserBoltEntity(level, p, 30, 20, 40, 0xFFD23A);
            slug.blockDamage(8);
            BlockHitResult centre = west(h, 0, 0);
            state(h).onProjectileHit(level, state(h), centre, slug);
            h.assertTrue(t.hits() == 1 && t.lastHit() == 30 && t.blockDamage() == 8 && !t.unread() && t.perSecond() == -1, "the shot's 30 and its 8 of block damage are read: " + t.lastHit() + ", " + t.blockDamage());
            h.assertTrue(t.signal() == 15 && state(h).getValue(RangeTargetBlock.POWER) == 15 && state(h).getSignal(level, pos, Direction.UP) == 15, "dead centre gives a signal of 15");
            h.assertTrue(near(t.distance(), p.getEyePosition().distanceTo(centre.getLocation())) && t.distance() > 5, "and how far off the shooter stood: " + t.distance());
            h.assertTrue(t.source().getString().equals(slug.getType().getDescription().getString()), "an empty-handed shooter's shot is named for what it is: " + t.source().getString());
            h.assertTrue(BlockDamage.proof(state(h), level, pos) && BlockDamage.hit(level, pos, 100000, p) == BlockDamage.Outcome.NONE && state(h).is(ModBlocks.RANGE_TARGET.get()), "no block damage breaks it");
            state(h).onProjectileHit(level, state(h), west(h, 0.25, 0), new LaserBoltEntity(level, p, 4, 0, 24, 0x19D3B0));
            h.assertTrue(t.hits() == 2 && t.lastHit() == 4 && t.blockDamage() == 0 && t.signal() == 8 && state(h).getValue(RangeTargetBlock.POWER) == 8, "a lance half way out: 4, no block damage, a signal of 8");
            // what it sends to whoever is near reads back the same
            RangeTargetBlockEntity copy = new RangeTargetBlockEntity(pos, state(h));
            copy.load(t.getUpdateTag());
            h.assertTrue(copy.hits() == 2 && copy.lastHit() == 4 && copy.signal() == 8 && copy.total() == 34 && near(copy.distance(), t.distance()) && copy.source().getString().equals(t.source().getString()), "the figures reach a client whole");
            h.succeedWhen(() -> {
                h.assertTrue(state(h).getValue(RangeTargetBlock.POWER) == 0, "the signal ends a second after the last hit");
                h.assertTrue(t.hits() == 2 && t.lastHit() == 4, "and the figures stay");
                h.setBlock(AT, Blocks.AIR);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "target")
    public void arrows_and_thrown_things_read_by_the_games_own_figures_and_the_rest_as_a_hit_alone(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            RangeTargetBlockEntity t = target(h);
            ServerPlayer p = player(h, new BlockPos(4, 2, 6));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
            Arrow arrow = new Arrow(level, p);
            arrow.setBaseDamage(2);
            arrow.setDeltaMovement(3, 0, 0);
            state(h).onProjectileHit(level, state(h), west(h, 0, 0), arrow);
            h.assertTrue(t.hits() == 1 && t.lastHit() == 6 && !t.lastWasCritical(), "an arrow at full speed reads 6: " + t.lastHit());
            h.assertTrue(t.source().getString().equals(new ItemStack(Items.BOW).getHoverName().getString()), "and is named for the bow in the archer's hand: " + t.source().getString());
            Arrow drawn = new Arrow(level, p);
            drawn.setBaseDamage(2);
            drawn.setDeltaMovement(3, 0, 0);
            drawn.setCritArrow(true);
            state(h).onProjectileHit(level, state(h), west(h, 0, 0), drawn);
            h.assertTrue(t.lastHit() >= 6 && t.lastHit() <= 10 && t.lastWasCritical(), "a fully drawn one reads 6 to 10 and is marked: " + t.lastHit());
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            state(h).onProjectileHit(level, state(h), west(h, 0, 0), new ThrownTrident(level, p, new ItemStack(Items.TRIDENT)));
            h.assertTrue(t.lastHit() == 8 && !t.lastWasCritical(), "a trident reads 8: " + t.lastHit());
            state(h).onProjectileHit(level, state(h), west(h, 0.45, 0), new Snowball(level, p));
            h.assertTrue(t.unread() && t.hits() == 3 && t.signal() == 2, "a snowball is a hit with no figure, near the edge: " + t.signal());
            float total = t.total();
            state(h).onProjectileHit(level, state(h), west(h, 0, 0), new SmallFireball(level, p, 1, 0, 0));
            h.assertTrue(t.unread() && t.hits() == 3 && t.total() == total && t.signal() == 15, "a projectile it cannot work out is a hit with no figure, and still gives its signal");
            // another mod's arrow is built on the game's but is not the game's: its damage is its own affair
            @SuppressWarnings({"unchecked", "rawtypes"})
            AbstractArrow other = new AbstractArrow((EntityType) EntityType.SNOWBALL, level) {
                @Override
                protected ItemStack getPickupItem() {
                    return ItemStack.EMPTY;
                }
            };
            other.setBaseDamage(2);
            other.setDeltaMovement(3, 0, 0);
            state(h).onProjectileHit(level, state(h), west(h, 0, 0), other);
            h.assertTrue(t.unread() && t.hits() == 3 && t.total() == total, "an arrow that is not the game's own has no figure");
            SpectralArrow spectral = new SpectralArrow(level, p);
            spectral.setBaseDamage(2);
            spectral.setDeltaMovement(3, 0, 0);
            state(h).onProjectileHit(level, state(h), west(h, 0, 0), spectral);
            h.assertTrue(!t.unread() && t.hits() == 4 && t.lastHit() == 6, "the next one it can read, a spectral arrow, is read: " + t.lastHit());
            // an empty hand clears the figures; a full one does not
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            h.assertTrue(!state(h).use(level, p, InteractionHand.MAIN_HAND, west(h, 0, 0)).consumesAction() && t.hits() == 4, "a stick in the hand clears nothing");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            h.assertTrue(state(h).use(level, p, InteractionHand.MAIN_HAND, west(h, 0, 0)).consumesAction() && t.hits() == 0 && t.total() == 0 && t.distance() == -1, "an empty hand clears the figures");
            h.setBlock(AT, Blocks.AIR);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "target")
    public void a_swing_reads_the_weapons_attack_damage(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        RangeTargetBlockEntity t = target(h);
        BlockPos pos = h.absolutePos(AT);
        ServerPlayer p = player(h, new BlockPos(8, 2, 6)); // a block and a half from the face, eyes level with it
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        p.setItemInHand(InteractionHand.MAIN_HAND, sword);
        p.getAttributes().addTransientAttributeModifiers(sword.getAttributeModifiers(EquipmentSlot.MAINHAND)); // a test's player is not ticked, which is what gives a held item its numbers
        h.assertTrue(p.getAttributeValue(Attributes.ATTACK_DAMAGE) == 7, "a diamond sword in the hand is 7: " + p.getAttributeValue(Attributes.ATTACK_DAMAGE));
        // half way through its cooldown; a test's player is not ticked, so the count is set by hand
        try {
            java.lang.reflect.Field ticker = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("attackStrengthTicker");
            ticker.setAccessible(true);
            ticker.setInt(p, 6);
        } catch (ReflectiveOperationException e) {
            h.fail("the swing's count could not be set: " + e);
        }
        float strength = p.getAttackStrengthScale(0.5f);
        h.assertTrue(strength > 0.3f && strength < 0.9f, "a swing part way through: " + strength);
        state(h).attack(level, pos, p);
        h.assertTrue(p.getAttackStrengthScale(0.5f) == strength, "reading a swing leaves the player's cooldown as it was: " + p.getAttackStrengthScale(0.5f));
        h.assertTrue(t.hits() == 1 && near(t.lastHit(), RangeTargetBlockEntity.swingDamage(7, 0, strength)) && !t.lastWasCritical(), "the swing reads the sword at the swing's strength: " + t.lastHit());
        h.assertTrue(t.blockDamage() == 0 && t.signal() >= 1 && state(h).getValue(RangeTargetBlock.POWER) == t.signal(), "with a signal where the player was looking: " + t.signal());
        h.assertTrue(Math.abs(t.distance() - 1.5) < 0.05 && t.source().getString().equals(sword.getHoverName().getString()), "from a block and a half, named for the sword: " + t.distance());
        h.setBlock(AT, Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "target")
    public void the_last_twelve_hits_leave_marks_that_reach_a_client_while_they_last(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            RangeTargetBlockEntity t = target(h);
            BlockPos pos = h.absolutePos(AT);
            ServerPlayer p = player(h, new BlockPos(4, 2, 6));
            h.assertTrue(t.marks().isEmpty(), "a new target has no marks");
            state(h).onProjectileHit(level, state(h), west(h, 0.25, -0.125), new Snowball(level, p));
            var first = t.marks().get(0);
            h.assertTrue(t.marks().size() == 1 && first.face() == Direction.WEST && near(first.x(), 0) && near(first.y(), 0.75) && near(first.z(), 0.375) && first.at() == level.getGameTime(),
                    "a hit leaves a mark where it struck, on that face: " + first);
            for (int i = 0; i < 14; i++) state(h).onProjectileHit(level, state(h), west(h, 0, i / 40.0), new Snowball(level, p));
            h.assertTrue(t.marks().size() == RangeTargetBlockEntity.MAX_MARKS && near(t.marks().get(11).z(), 0.5 + 13 / 40.0) && near(t.marks().get(0).z(), 0.5 + 2 / 40.0), "only the last twelve are kept");
            RangeTargetBlockEntity copy = new RangeTargetBlockEntity(pos, state(h));
            copy.load(t.getUpdateTag());
            h.assertTrue(copy.marks().size() == 12 && copy.marks().get(11).equals(t.marks().get(11)), "and they reach a client as they are");
            // a client is never given more than twelve, nor a place outside the block
            var tag = t.getUpdateTag();
            var list = tag.getCompound("Figures").getList("Marks", net.minecraft.nbt.Tag.TAG_COMPOUND);
            var wild = list.getCompound(0).copy();
            wild.putFloat("X", 40f);
            wild.putFloat("Y", Float.NaN);
            for (int i = 0; i < 30; i++) list.add(0, wild.copy());
            copy.load(tag);
            h.assertTrue(copy.marks().size() == 12 && copy.marks().get(0).x() == 1 && copy.marks().get(0).y() == 0.5f, "a longer list is cut and a wild place is brought inside");
            state(h).use(level, p, InteractionHand.MAIN_HAND, west(h, 0, 0));
            h.assertTrue(t.marks().isEmpty(), "an empty hand clears the marks with the figures");
            h.assertTrue(t.getRenderBoundingBox().maxY >= pos.getY() + 3 && !state(h).canOcclude(), "the plate's space is drawn with the block, and the block hides nothing behind its cut edges");
            h.setBlock(AT, Blocks.AIR);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "target_shot", timeoutTicks = 200)
    public void a_lance_fired_at_the_target_is_read_and_stops_there(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 1; x <= 20; x++) h.setBlock(new BlockPos(x, 1, 6), Blocks.STONE);
        RangeTargetBlockEntity t = target(h);
        ServerPlayer p = player(h, new BlockPos(3, 2, 6));
        boolean[] fired = {false};
        h.onEachTick(() -> {
            if (fired[0]) return;
            for (int x = 0; x <= 23; x++) if (!level.isPositionEntityTicking(h.absolutePos(new BlockPos(x, 3, 6)))) return;
            fired[0] = true;
            LaserBoltEntity bolt = new LaserBoltEntity(level, p, 12, 0, 40, 0x19D3B0);
            bolt.blockDamage(5);
            bolt.fly(new Vec3(2, 0, 0));
            level.addFreshEntity(bolt);
        });
        h.succeedWhen(() -> {
            h.assertTrue(t.hits() == 1 && t.lastHit() == 12 && t.blockDamage() == 5, "the lance's 12 and its 5 are read: " + t.hits() + " hits, " + t.lastHit());
            h.assertTrue(state(h).is(ModBlocks.RANGE_TARGET.get()), "the target stands");
            h.assertTrue(level.getEntitiesOfClass(LaserBoltEntity.class, new AABB(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(24, 10, 24)))).stream().noneMatch(b -> b.getOwner() == p), "and the lance ends on it");
            h.setBlock(AT, Blocks.AIR);
        });
    }

    @GameTest(template = EMPTY, batch = "target")
    public void it_is_placed_facing_the_player_and_mined_with_a_pickaxe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(new BlockPos(10, 1, 16), Blocks.STONE);
        ServerPlayer p = player(h, new BlockPos(6, 2, 16));
        BlockPos on = h.absolutePos(new BlockPos(10, 1, 16)), placed = on.above();
        level.setBlockAndUpdate(placed, Blocks.AIR.defaultBlockState());
        ItemStack stack = new ItemStack(ModItems.RANGE_TARGET.get(), 2);
        h.assertTrue(ModItems.RANGE_TARGET.get().useOn(new UseOnContext(level, p, InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(on).add(0, 0.5, 0), Direction.UP, on, false))).consumesAction(), "the item places it");
        BlockState state = level.getBlockState(placed);
        h.assertTrue(state.is(ModBlocks.RANGE_TARGET.get()) && state.getValue(RangeTargetBlock.FACING) == Direction.WEST && level.getBlockEntity(placed) instanceof RangeTargetBlockEntity, "facing the player who looks along +x: " + state);
        h.assertTrue(state.requiresCorrectToolForDrops() && new ItemStack(Items.WOODEN_PICKAXE).isCorrectToolForDrops(state) && !new ItemStack(Items.IRON_AXE).isCorrectToolForDrops(state), "a pickaxe, any pickaxe, is its tool");
        h.assertTrue(state.getDestroySpeed(level, placed) == 5f && state.getBlock().getExplosionResistance() == 6f, "as hard as an iron block");
        var drops = net.minecraft.world.level.block.Block.getDrops(state, level, placed, level.getBlockEntity(placed), p, new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(drops.size() == 1 && drops.get(0).is(ModItems.RANGE_TARGET.get()), "mined, it drops itself: " + drops);
        level.setBlockAndUpdate(placed, Blocks.AIR.defaultBlockState());
        level.getEntitiesOfClass(ItemEntity.class, new AABB(placed).inflate(3)).forEach(ItemEntity::discard);
        h.succeed();
    }
}
