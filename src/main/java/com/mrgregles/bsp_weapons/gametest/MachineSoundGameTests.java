package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.enhancer.Enhancing;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlock;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The sounds the server plays for the machines (D168): one when an operation or a job starts, one when the Fabricator's
 * product reaches OUT, and none for an operation that is refused. The sounds a client plays by its own clock (the
 * Assembler's welds, the piece landing in the Enhancer) and how any of them sound run in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class MachineSoundGameTests {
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

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    /** How often a sound of ours was played at this machine's block. */
    static long heard(GameTestHelper h, BlockPos machine, RegistryObject<SoundEvent> sound) {
        Vec3 at = Vec3.atCenterOf(h.absolutePos(machine));
        return HEARD.stream().filter(s -> s.sound().equals(sound.getId()) && s.at().distanceToSqr(at) < 0.01).count();
    }

    /** How often a sound of ours was played within {@code within} of a point (absolute). */
    static long heardNear(Vec3 at, RegistryObject<SoundEvent> sound, double within) {
        return HEARD.stream().filter(s -> s.sound().equals(sound.getId()) && s.at().distanceToSqr(at) <= within * within).count();
    }

    static long heardAny(GameTestHelper h, BlockPos machine) {
        Vec3 at = Vec3.atCenterOf(h.absolutePos(machine));
        return HEARD.stream().filter(s -> s.at().distanceToSqr(at) < 0.01).count();
    }

    @GameTest(template = EMPTY, batch = "machine_sounds")
    public void the_assembler_sounds_once_for_an_operation_and_not_for_a_refusal(GameTestHelper h) {
        BlockPos master = new BlockPos(5, 2, 5);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(master), Direction.SOUTH);
        WeaponAssemblerBlockEntity be = (WeaponAssemblerBlockEntity) h.getBlockEntity(master);
        h.assertTrue(be.run(Assembly.OP_ASSEMBLE, h.getLevel().random) != null && heardAny(h, master) == 0, "a refused ASSEMBLE makes no sound");
        be.items().setStackInSlot(Assembly.ENGRAM, new ItemStack(ModItems.ENGRAMS.get(0).get()));
        be.items().setStackInSlot(Assembly.CORE, ModItems.WEAPON_CORE.get().of(2));
        be.items().setStackInSlot(Assembly.slotFor(PartKind.BARREL), ModItems.part(id("focused_barrel")).of(id("tetrium"), Rarity.NORMAL));
        be.items().setStackInSlot(Assembly.slotFor(PartKind.CELL), ModItems.part(id("energy_cell")).of(id("steel"), Rarity.NORMAL));
        be.items().setStackInSlot(Assembly.slotFor(PartKind.GRIP), ModItems.part(id("standard_grip")).of(id("magnatite"), Rarity.NORMAL));
        be.items().setStackInSlot(Assembly.slotFor(PartKind.OPTIC), ModItems.part(id("iron_sight")).of(id("tetrium"), Rarity.NORMAL));
        be.items().setStackInSlot(Assembly.ROLL, new ItemStack(ModItems.CATALYST_ITEMS.get(0).get(), 2));
        String why = be.run(Assembly.OP_ASSEMBLE, h.getLevel().random);
        h.assertTrue(why == null && heard(h, master, ModSounds.ASSEMBLER_WORK) == 1, "ASSEMBLE plays the arms' sound once: " + why);
        h.assertTrue(Assembly.BUSY.equals(be.run(Assembly.OP_TAKE_APART, h.getLevel().random)) && heardAny(h, master) == 1, "while the arms work a second press makes no sound");
        h.runAfterDelay(WeaponAssemblerBlockEntity.WORKING_TICKS + 1, () -> {
            h.assertTrue(heardAny(h, master) == 1, "the server plays nothing more while the arms work (the welds are the client's)");
            String apart = be.run(Assembly.OP_TAKE_APART, h.getLevel().random);
            h.assertTrue(apart == null && heard(h, master, ModSounds.ASSEMBLER_WORK) == 2, "TAKE APART plays it again: " + apart);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "machine_sounds")
    public void the_enhancer_sounds_once_for_an_operation_and_not_for_a_refusal(GameTestHelper h) {
        BlockPos lower = new BlockPos(5, 2, 5);
        WeaponEnhancerBlock.placeMachine(h.getLevel(), h.absolutePos(lower), Direction.SOUTH);
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(lower);
        be.energy().set(be.energy().getMaxEnergyStored());
        h.assertTrue(!be.run(Enhancing.FIT, 0).ok() && heardAny(h, lower) == 0, "a refused FIT makes no sound");
        be.items().setStackInSlot(Enhancing.WEAPON, ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 3, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("magnatite"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, List.of())));
        be.items().setStackInSlot(Enhancing.CHIP_IN, ModItems.AUGMENT_CHIP.get().of(id("coolant"), Rarity.NORMAL));
        h.assertTrue(be.run(Enhancing.FIT, 0).ok() && heard(h, lower, ModSounds.ENHANCER_WORK) == 1 && heardAny(h, lower) == 1, "FIT plays the ring's sound once and nothing else");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "machine_sounds", timeoutTicks = 400)
    public void the_fabricator_sounds_when_a_job_starts_and_when_its_product_reaches_out(GameTestHelper h) {
        // the job runs on the machine's own ticks, which begin once the test's ground is running: it starts then, and the end is
        // waited for rather than looked for at a set tick
        TestGround.whenRunning(h, () -> {
            BlockPos tower = new BlockPos(5, 2, 5);
            WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(tower), Direction.SOUTH);
            WeaponFabricatorBlockEntity be = (WeaponFabricatorBlockEntity) h.getBlockEntity(tower);
            be.energy().set(be.energy().getMaxEnergyStored());
            h.assertTrue(be.make() != null && heardAny(h, tower) == 0, "a refused MAKE makes no sound");
            be.choose(Job.part(id("focused_barrel")));
            be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 3));
            h.assertTrue(be.make() == null && heard(h, tower, ModSounds.FABRICATOR_START) == 1 && heardAny(h, tower) == 1, "MAKE plays the start once and nothing else");
            h.runAfterDelay(Fabricating.ticks() / 2, () -> h.assertTrue(heardAny(h, tower) == 1 && be.items().getStackInSlot(Fabricating.OUT).isEmpty(), "nothing more while the job runs"));
            h.startSequence().thenWaitUntil(() -> h.assertTrue(!be.items().getStackInSlot(Fabricating.OUT).isEmpty(), "the product reaches OUT")).thenExecute(() -> {
                h.assertTrue(heard(h, tower, ModSounds.FABRICATOR_DONE) == 1, "the product in OUT plays the finish once");
                h.assertTrue(heard(h, tower, ModSounds.FABRICATOR_START) == 1 && heardAny(h, tower) == 2, "and that is all the job played");
            }).thenSucceed();
        });
    }
}
