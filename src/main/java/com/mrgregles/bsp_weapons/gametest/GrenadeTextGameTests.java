package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.GrenadeThrow;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity;
import com.mrgregles.bsp_weapons.weapon.PulseEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * WP-12e and WP-17e, the grenades' texts and the Arc Grenade's burst sound (D481): the tooltip tells how it is thrown, its fuse, its reach and the wait,
 * the figures read from the grenade's own; a thrown grenade is heard leaving the hand and bursting, and the Arc Disruptor's ball is
 * heard bursting with the same sound. How any of it reads or sounds on a client is not tested here.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class GrenadeTextGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final List<Heard> HEARD = new CopyOnWriteArrayList<>();

    private record Heard(ResourceLocation sound, Vec3 at) {
    }

    static {
        MinecraftForge.EVENT_BUS.addListener((PlayLevelSoundEvent.AtPosition e) -> {
            if (e.getSound() == null || e.getLevel().isClientSide) return;
            ResourceLocation id = e.getSound().value().getLocation();
            if (id.getNamespace().equals(BspWeapons.MODID)) HEARD.add(new Heard(id, e.getPosition()));
        });
    }

    private static long heardNear(ResourceLocation sound, Vec3 at, double within) {
        return HEARD.stream().filter(s -> s.sound().equals(sound) && s.at().distanceTo(at) <= within).count();
    }

    private static String key(Component c) {
        return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    private static List<String> args(Component c) {
        List<String> out = new ArrayList<>();
        if (c.getContents() instanceof TranslatableContents t) for (Object a : t.getArgs()) out.add(String.valueOf(a));
        return out;
    }

    @GameTest(template = EMPTY, batch = "grenade_text")
    public void the_tooltip_tells_the_throw_the_fuse_the_reach_and_the_wait(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            List<Component> lines = new ArrayList<>();
            ItemStack grenade = new ItemStack(ModItems.ARC_GRENADE.get());
            grenade.getItem().appendHoverText(grenade, h.getLevel(), lines, TooltipFlag.NORMAL);
            String mod = "tooltip." + BspWeapons.MODID + ".";
            h.assertTrue(lines.size() == 3 && key(lines.get(0)).equals(mod + "grenade_throw"), "how it is thrown, first: " + lines);
            h.assertTrue(key(lines.get(1)).equals(mod + "arc_grenade_burst") && args(lines.get(1)).equals(List.of(String.valueOf(ArcGrenadeEntity.FUSE_TICKS / 20), String.valueOf((int) ArcGrenadeEntity.BURST))), "then its fuse and reach, from the grenade's own figures: " + args(lines.get(1)));
            h.assertTrue(key(lines.get(2)).equals(mod + "grenade_wait") && args(lines.get(2)).equals(List.of(String.valueOf(GrenadeThrow.WAIT_TICKS / 20))), "and the wait: " + args(lines.get(2)));
            h.assertTrue(args(lines.get(1)).equals(List.of("3", "4")) && args(lines.get(2)).equals(List.of("20")), "three seconds, four blocks, twenty seconds (D455, D457, D459)");
            h.succeed();
        });
    }

    /** A Plasma Grenade's tooltip lines at a Damage level, each a key's tail and its arguments. */
    private static List<String> plasma(GameTestHelper h, int level) {
        ItemStack grenade = new ItemStack(ModItems.PLASMA_GRENADE.get());
        PlasmaGrenadeItem.setPower(grenade, level);
        List<Component> lines = new ArrayList<>();
        grenade.getItem().appendHoverText(grenade, h.getLevel(), lines, TooltipFlag.NORMAL);
        String mod = "tooltip." + BspWeapons.MODID + ".";
        return lines.stream().map(c -> key(c).replace(mod, "") + args(c)).toList();
    }

    @GameTest(template = EMPTY, batch = "grenade_text")
    public void the_plasma_grenades_tooltip_tells_the_same_and_the_damage_of_its_own_level(GameTestHelper h) {
        String fuse = String.valueOf(PlasmaGrenadeEntity.FUSE_TICKS / 20), reach = String.valueOf((int) PlasmaGrenadeEntity.BURST), pool = String.valueOf(PlasmaPoolEntity.LASTS / 20), wait = String.valueOf(GrenadeThrow.WAIT_TICKS / 20);
        h.assertTrue(List.of(fuse, reach, pool, wait).equals(List.of("3", "4", "8", "20")), "three seconds, four blocks, eight seconds, twenty seconds (D672, D673, D677)");
        List<String> plain = plasma(h, 0);
        h.assertTrue(plain.equals(List.of("grenade_throw[]", "plasma_grenade_burst[" + fuse + ", " + reach + "]", "plasma_grenade_damage[6, " + pool + "]", "grenade_wait[" + wait + "]")), "a plain one: the throw, the fuse and reach, the damage and the pool, the wait: " + plain);
        String[] damage = {"6", "6.3", "6.6", "6.9", "7.2", "7.5", "7.8", "8.1", "8.4", "8.7", "9"};
        for (int level = 1; level <= PlasmaGrenadeItem.MAX_POWER; level++) {
            List<String> strong = plasma(h, level);
            h.assertTrue(strong.size() == 5 && strong.get(2).equals("plasma_grenade_damage[" + damage[level] + ", " + pool + "]") && strong.get(3).equals("plasma_grenade_power[" + level + ", " + 5 * level + "]"), "one of level " + level + " tells the damage it deals (D681), then its level: " + strong);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "grenade_text", timeoutTicks = 200)
    public void a_grenade_is_heard_leaving_the_hand_and_bursting_and_the_rifles_ball_bursts_alike(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 6; y++) for (int x = 16; x < 20; x++) h.setBlock(new BlockPos(x, y, 20), Blocks.STONE);
            ServerPlayer player = TestPlayers.mockServerPlayer(h);
            Vec3 stand = h.absoluteVec(new Vec3(4.5, 2, 4.5));
            player.moveTo(stand.x, stand.y, stand.z, -45f, 0f);
            player.setOnGround(true);
            new ItemStack(ModItems.ARC_GRENADE.get()).releaseUsing(h.getLevel(), player, com.mrgregles.bsp_weapons.item.ArcGrenadeItem.USE_TICKS - 1); // a tap: about six blocks off, far from the ball's wall
            h.assertTrue(heardNear(ModSounds.GRENADE_ARM.getId(), player.getEyePosition(), 0.5) >= 1, "the tab's click is heard at the thrower as it leaves the hand (D479)");
            ArcGrenadeEntity g = h.getLevel().getEntitiesOfClass(ArcGrenadeEntity.class, player.getBoundingBox().inflate(3), e -> e.getOwner() == player).stream().findFirst().orElse(null);
            if (g == null) { h.fail("the throw put a grenade in the world"); return; }
            // the rifle's ball, fired straight at a stone wall
            Vec3 from = h.absoluteVec(new Vec3(18, 3.5, 14));
            PulseEntity ball = new PulseEntity(h.getLevel(), player, 2, 32, 0x19D3B0, 3, 60);
            ball.setPos(from.x, from.y, from.z);
            ball.setDeltaMovement(0, 0, 1);
            h.getLevel().addFreshEntity(ball);
            Vec3[] grenadeAt = new Vec3[1], ballAt = new Vec3[1];
            h.onEachTick(() -> {
                if (!g.isRemoved()) grenadeAt[0] = g.position();
                if (!ball.isRemoved()) ballAt[0] = ball.position();
            });
            h.succeedWhen(() -> {
                h.assertTrue(g.isRemoved() && ball.isRemoved(), "both burst");
                h.assertTrue(grenadeAt[0].distanceTo(ballAt[0]) > 6, "the two bursts are far enough apart to be told apart: " + grenadeAt[0].distanceTo(ballAt[0]));
                h.assertTrue(heardNear(ModSounds.EMP_BURST.getId(), grenadeAt[0], 1.5) >= 1, "the grenade's burst is heard where it lay");
                h.assertTrue(heardNear(ModSounds.EMP_BURST.getId(), ballAt[0], 2.5) >= 1, "and the ball's, with the same sound (D481)");
                for (int x = 0; x < 24; x++) for (int y = 1; y < 6; y++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            });
        });
    }
}
