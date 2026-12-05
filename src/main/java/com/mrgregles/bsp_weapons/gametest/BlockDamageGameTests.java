package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.BlockDamage.Outcome;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.SlugEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * What a projectile weapon's hits do to blocks (D13, D26, D220): the running total a block breaks at, the ten seconds it
 * lasts, and everything that is never broken. Region Guard's answer is asked through its adapter and is yes when that
 * mod is not loaded, as in the plain test run; the cracks on a damaged block are the client's to draw.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class BlockDamageGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ServerPlayer player(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f);
        return p;
    }

    /** Places a block in the test's space and forgets anything an earlier run left counted against that spot. */
    private static BlockPos place(GameTestHelper h, int x, int y, int z, Block block) {
        BlockPos rel = new BlockPos(x, y, z);
        h.setBlock(rel, block);
        BlockPos abs = h.absolutePos(rel);
        BlockDamage.forget(h.getLevel(), abs);
        return abs;
    }

    private static void removeDrops(GameTestHelper h) {
        h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(24, 10, 24)))).forEach(net.minecraft.world.entity.Entity::discard);
    }

    @GameTest(template = EMPTY, batch = "block_damage")
    public void hits_add_up_to_a_blocks_blast_resistance_times_the_factor_and_then_it_breaks_and_drops(GameTestHelper h) {
        h.assertTrue(WeaponsConfig.BLOCK_DAMAGE.get() && WeaponsConfig.BLOCK_DAMAGE_FACTOR.get() == 2 && WeaponsConfig.BLOCK_DAMAGE_SECONDS.get() == 10, "the test server keeps the config's factor and seconds");
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new BlockPos(2, 2, 2));
        long now = level.getGameTime();
        h.assertTrue(BlockDamage.needed(Blocks.STONE.defaultBlockState()) == 12 && BlockDamage.needed(Blocks.OAK_PLANKS.defaultBlockState()) == 6 && BlockDamage.needed(Blocks.OBSIDIAN.defaultBlockState()) == 2400,
                "stone needs 12, planks 6, obsidian 2400");
        removeDrops(h); // nothing an earlier run left lying here may answer for this one
        // stone: the first hit of 8 cracks it, the second breaks it; a bare hand gets nothing from stone, and neither does a shot
        BlockPos stone = place(h, 6, 2, 2, Blocks.STONE);
        h.assertTrue(BlockDamage.hit(level, stone, 8, p, now) == Outcome.DAMAGED && level.getBlockState(stone).is(Blocks.STONE) && BlockDamage.taken(level, stone, now) == 8, "one hit of 8 leaves stone standing, counted");
        h.assertTrue(BlockDamage.hit(level, stone, 8, p, now + 40) == Outcome.BROKEN && level.getBlockState(stone).isAir() && BlockDamage.taken(level, stone, now + 40) == 0, "the second breaks it and the count is gone");
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(stone).inflate(1.5));
        h.assertTrue(drops.isEmpty(), "and stone, which needs a pickaxe, drops nothing: " + drops.stream().map(d -> d.getItem().toString()).toList());
        // planks go in one; a block with no blast resistance to speak of goes to any hit
        BlockPos planks = place(h, 6, 2, 4, Blocks.OAK_PLANKS), glass = place(h, 6, 2, 6, Blocks.GLASS);
        h.assertTrue(BlockDamage.hit(level, planks, 8, p, now) == Outcome.BROKEN && BlockDamage.hit(level, glass, 0.7, p, now) == Outcome.BROKEN, "planks in one hit of 8; glass at a touch");
        List<ItemEntity> plankDrops = level.getEntitiesOfClass(ItemEntity.class, new AABB(planks).inflate(1.5));
        h.assertTrue(plankDrops.size() == 1 && plankDrops.get(0).getItem().is(Items.OAK_PLANKS), "planks, which a hand can take, drop themselves: " + plankDrops.stream().map(d -> d.getItem().toString()).toList());
        // the count is the block's own: another block set in its place starts from nothing
        BlockPos swapped = place(h, 6, 2, 14, Blocks.STONE);
        h.assertTrue(BlockDamage.hit(level, swapped, 8, p, now) == Outcome.DAMAGED, "stone, hit once");
        level.setBlockAndUpdate(swapped, Blocks.COBBLESTONE.defaultBlockState());
        h.assertTrue(BlockDamage.taken(level, swapped, now + 1) == 0 && BlockDamage.hit(level, swapped, 8, p, now + 1) == Outcome.DAMAGED && level.getBlockState(swapped).is(Blocks.COBBLESTONE) && BlockDamage.taken(level, swapped, now + 1) == 8,
                "cobblestone set where the damaged stone stood has taken nothing, and one hit does not break it");
        // but the same block in another state is the same block: a trapdoor opened between two hits keeps what it has taken
        BlockPos hatch = place(h, 6, 2, 18, Blocks.OAK_TRAPDOOR);
        h.assertTrue(BlockDamage.needed(level.getBlockState(hatch)) == 6 && BlockDamage.hit(level, hatch, 4, p, now) == Outcome.DAMAGED, "a trapdoor needs 6 and has taken 4");
        level.setBlockAndUpdate(hatch, level.getBlockState(hatch).cycle(net.minecraft.world.level.block.TrapDoorBlock.OPEN));
        h.assertTrue(BlockDamage.taken(level, hatch, now + 1) == 4 && BlockDamage.hit(level, hatch, 4, p, now + 1) == Outcome.BROKEN, "opened, it still has: the next 4 break it");
        // outside the world border nothing is broken
        var border = level.getWorldBorder();
        double size = border.getSize(), cx = border.getCenterX(), cz = border.getCenterZ();
        BlockPos outside = place(h, 6, 2, 16, Blocks.OAK_PLANKS);
        Outcome beyond;
        try {
            border.setCenter(outside.getX() + 1000, outside.getZ());
            border.setSize(10);
            beyond = BlockDamage.hit(level, outside, 8, p, now);
        } finally { // the test world is kept: whatever happens, its border goes back
            border.setCenter(cx, cz);
            border.setSize(size);
        }
        h.assertTrue(beyond == Outcome.NONE && level.getBlockState(outside).is(Blocks.OAK_PLANKS), "a block outside the world border stands: " + beyond);
        level.setBlockAndUpdate(swapped, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(outside, Blocks.AIR.defaultBlockState());
        BlockDamage.forget(level, swapped);
        // obsidian takes everything a weapon can put into ten seconds and stands
        BlockPos obsidian = place(h, 6, 2, 8, Blocks.OBSIDIAN);
        for (int i = 0; i < 20; i++) h.assertTrue(BlockDamage.hit(level, obsidian, 8, p, now + i) == Outcome.DAMAGED, "obsidian is only ever damaged");
        h.assertTrue(level.getBlockState(obsidian).is(Blocks.OBSIDIAN) && BlockDamage.taken(level, obsidian, now + 19) == 160, "twenty hits, 160 of 2400, still standing");
        // ten seconds from the first hit, and the block is whole again
        BlockPos slow = place(h, 6, 2, 10, Blocks.STONE);
        h.assertTrue(BlockDamage.hit(level, slow, 8, p, now) == Outcome.DAMAGED && BlockDamage.taken(level, slow, now + 200) == 8 && BlockDamage.taken(level, slow, now + 201) == 0, "the count lasts ten seconds from the first hit and no longer");
        h.assertTrue(BlockDamage.hit(level, slow, 8, p, now + 201) == Outcome.DAMAGED && level.getBlockState(slow).is(Blocks.STONE) && BlockDamage.taken(level, slow, now + 201) == 8, "a hit after that starts again from nothing");
        h.assertTrue(BlockDamage.hit(level, slow, 3, p, now + 300) == Outcome.DAMAGED && BlockDamage.hit(level, slow, 1, p, now + 400) == Outcome.BROKEN, "8, 3 and 1 inside the ten seconds make the 12");
        // no hit at all is none
        BlockPos idle = place(h, 6, 2, 12, Blocks.STONE);
        h.assertTrue(BlockDamage.hit(level, idle, 0, p, now) == Outcome.NONE && BlockDamage.hit(level, idle, Double.NaN, p, now) == Outcome.NONE && BlockDamage.hit(level, idle, Double.POSITIVE_INFINITY, p, now) == Outcome.NONE && level.getBlockState(idle).is(Blocks.STONE),
                "a hit of nothing, or of no number, does nothing");
        for (BlockPos pos : List.of(stone, planks, glass, obsidian, slow, idle)) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            BlockDamage.forget(level, pos);
        }
        removeDrops(h);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "block_damage")
    public void some_blocks_and_some_shooters_never_break_anything(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new BlockPos(2, 2, 2));
        long now = level.getGameTime();
        // what the game makes unbreakable
        BlockPos bedrock = place(h, 6, 2, 2, Blocks.BEDROCK), barrier = place(h, 6, 2, 4, Blocks.BARRIER);
        h.assertTrue(BlockDamage.hit(level, bedrock, 1e9, p, now) == Outcome.NONE && BlockDamage.hit(level, barrier, 1e9, p, now) == Outcome.NONE && level.getBlockState(bedrock).is(Blocks.BEDROCK) && level.getBlockState(barrier).is(Blocks.BARRIER),
                "bedrock and barriers take nothing");
        h.assertTrue(BlockDamage.taken(level, bedrock, now) == 0 && BlockDamage.hit(level, h.absolutePos(new BlockPos(6, 4, 2)), 8, p, now) == Outcome.NONE, "nothing is counted against them, nor against air");
        // a Shatter Totem, by BSP-Core's own word and by the tag; asked of the block's state, with no totem placed
        Block totem = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("bsp_core", "shatter_totem"));
        h.assertTrue(totem != null && totem != Blocks.AIR, "BSP-Core is loaded and has its totem");
        h.assertTrue(BspCore.isTotem(totem.defaultBlockState()) && totem.defaultBlockState().is(BlockDamage.SHOT_PROOF) && BlockDamage.proof(totem.defaultBlockState(), level, bedrock), "a Shatter Totem is never broken by a shot");
        h.assertTrue(!BspCore.isTotem(Blocks.STONE.defaultBlockState()) && !Blocks.STONE.defaultBlockState().is(BlockDamage.SHOT_PROOF) && !BlockDamage.proof(Blocks.STONE.defaultBlockState(), level, bedrock), "stone is no totem");
        // shooters: nobody, something that is not a player, a spectator, a player in adventure mode
        BlockPos wall = place(h, 6, 2, 6, Blocks.OAK_PLANKS);
        var sheep = net.minecraft.world.entity.EntityType.SHEEP.create(level);
        h.assertTrue(BlockDamage.hit(level, wall, 100, null, now) == Outcome.NONE && BlockDamage.hit(level, wall, 100, sheep, now) == Outcome.NONE, "a shot with no player behind it breaks nothing");
        TestPlayers.setMode(p, GameType.SPECTATOR);
        h.assertTrue(BlockDamage.hit(level, wall, 100, p, now) == Outcome.NONE, "nor a spectator's");
        TestPlayers.setMode(p, GameType.ADVENTURE);
        h.assertTrue(BlockDamage.hit(level, wall, 100, p, now) == Outcome.NONE && !BlockDamage.allowed(level, wall, p), "nor an adventure-mode player's");
        TestPlayers.setMode(p, GameType.SURVIVAL);
        h.assertTrue(level.getBlockState(wall).is(Blocks.OAK_PLANKS) && BlockDamage.taken(level, wall, now) == 0, "the wall is whole and nothing was counted");
        // another mod's no to the block-break event leaves the block standing
        java.util.function.Consumer<net.minecraftforge.event.level.BlockEvent.BreakEvent> veto = e -> { if (e.getPos().equals(wall) && e.getPlayer() == p) e.setCanceled(true); }; // as a claim does: no to this player, yes to its owner
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(veto);
        try {
            h.assertTrue(BlockDamage.hit(level, wall, 100, p, now) == Outcome.NONE && level.getBlockState(wall).is(Blocks.OAK_PLANKS), "a refused block-break event keeps the block");
            h.assertTrue(BlockDamage.taken(level, wall, now) == BlockDamage.needed(level.getBlockState(wall)), "which stays as damaged as a block can be, not whole again: " + BlockDamage.taken(level, wall, now));
            int[] asked = {0};
            java.util.function.Consumer<net.minecraftforge.event.level.BlockEvent.BreakEvent> count = e -> { if (e.getPos().equals(wall)) asked[0]++; };
            // ahead of the refusing listener and told of refused events too, or it would count nothing either way
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGHEST, true, net.minecraftforge.event.level.BlockEvent.BreakEvent.class, count);
            try {
                for (int i = 1; i <= 5; i++) h.assertTrue(BlockDamage.hit(level, wall, 100, p, now + i) == Outcome.NONE, "further hits leave it standing");
                h.assertTrue(asked[0] == 0, "and the refusal is remembered: nobody is asked again inside the seconds, got " + asked[0]);
                h.assertTrue(BlockDamage.hit(level, wall, 100, p, now + 201) == Outcome.NONE && asked[0] == 1, "after the seconds a hit asks once more: " + asked[0]);
                // the refusal was this player's alone: one the other mod allows is asked, and breaks the block the first could not
                ServerPlayer owner = player(h, new BlockPos(2, 2, 6));
                h.assertTrue(BlockDamage.hit(level, wall, 1, owner, now + 202) == Outcome.BROKEN && asked[0] == 2 && level.getBlockState(wall).isAir(), "a player who is allowed breaks it with the next hit: asked " + asked[0]);
                level.setBlockAndUpdate(wall, Blocks.OAK_PLANKS.defaultBlockState());
            } finally {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(count);
            }
            BlockDamage.forget(level, wall);
        } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(veto);
        }
        h.assertTrue(BlockDamage.hit(level, wall, 100, p, now) == Outcome.BROKEN, "and with nobody refusing, a survival player's shot breaks it");
        for (BlockPos pos : List.of(bedrock, barrier, wall)) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        removeDrops(h);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "block_damage_shot", timeoutTicks = 200)
    public void a_slug_carries_the_sheets_block_damage_stops_at_the_block_and_a_lance_harms_none(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 1; x <= 22; x++) for (int z = 2; z <= 14; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.BEDROCK); // a floor no shot can mark
        // three lanes, a wall block at eye height nine blocks out in each, and a second block behind the first
        BlockPos planks = place(h, 11, 3, 4, Blocks.OAK_PLANKS), behind = place(h, 13, 3, 4, Blocks.OAK_PLANKS), stone = place(h, 11, 3, 8, Blocks.STONE), lanced = place(h, 11, 3, 12, Blocks.OAK_PLANKS);
        ServerPlayer a = player(h, new BlockPos(2, 2, 4)), b = player(h, new BlockPos(2, 2, 8)), c = player(h, new BlockPos(2, 2, 12));
        ItemStack gunA = ChargeGameTests.lance(), gunB = ChargeGameTests.lance(), gunC = pistol();
        LaserBoltEntity[] shots = new LaserBoltEntity[3];
        h.onEachTick(() -> {
            if (shots[0] != null) return;
            for (int x = 0; x <= 23; x++) if (!level.isPositionEntityTicking(h.absolutePos(new BlockPos(x, 3, 8)))) return; // a shot ends where the server is not running the world
            h.assertTrue(Firing.tryFire(level, a, gunA) == Firing.Refusal.NONE && Firing.tryFire(level, b, gunB) == Firing.Refusal.NONE, "two slugs fired");
            h.assertTrue(Firing.tryFire(level, c, gunC) == Firing.Refusal.NONE, "and a lance");
            shots[0] = of(h, a);
            shots[1] = of(h, b);
            shots[2] = of(h, c);
            h.assertTrue(shots[0] instanceof SlugEntity && shots[0].blockDamage() == 8 && shots[1].blockDamage() == 8, "a slug carries the sheet's 8 block damage");
            h.assertTrue(!(shots[2] instanceof SlugEntity) && shots[2].blockDamage() == 0, "a lance carries none");
        });
        h.succeedWhen(() -> {
            h.assertTrue(shots[0] != null && shots[0].isRemoved() && shots[1].isRemoved() && shots[2].isRemoved(), "all three shots have ended");
            h.assertTrue(level.getBlockState(planks).isAir(), "the slug broke the planks it hit");
            h.assertTrue(level.getBlockState(behind).is(Blocks.OAK_PLANKS), "and stopped there: the block behind is whole");
            h.assertTrue(level.getBlockState(stone).is(Blocks.STONE) && BlockDamage.taken(level, stone, level.getGameTime()) == 8, "one slug cracks stone and leaves it standing");
            h.assertTrue(level.getBlockState(lanced).is(Blocks.OAK_PLANKS) && BlockDamage.taken(level, lanced, level.getGameTime()) == 0, "the lance leaves its planks untouched");
            for (BlockPos pos : List.of(planks, behind, stone, lanced)) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                BlockDamage.forget(level, pos);
            }
            removeDrops(h);
        });
    }

    private static LaserBoltEntity of(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(40)).stream().filter(s -> s.getOwner() == p).findFirst().orElseThrow();
    }

    private static ItemStack pistol() {
        ResourceLocation pattern = id("laser_pistol");
        return ModItems.weapon(pattern).of(new WeaponSpec(pattern, 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
    }
}
