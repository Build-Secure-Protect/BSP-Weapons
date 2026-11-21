package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.AssemblerLook;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.util.HashSet;
import java.util.Set;

/**
 * What the Assembler's operations look like, as far as a server can check it (R10; D161 to D167): the three seconds the
 * machine is busy, what clients are told of its slots and of the weapon being worked, and the maths the renderer and the
 * sparks read. The drawing itself is client code and runs in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class AssemblerLookGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static void fill(ItemStackHandler inv) {
        inv.setStackInSlot(Assembly.ENGRAM, new ItemStack(ModItems.ENGRAMS.get(0).get()));
        inv.setStackInSlot(Assembly.CORE, ModItems.WEAPON_CORE.get().of(2));
        inv.setStackInSlot(Assembly.slotFor(PartKind.BARREL), ModItems.part(id("focused_barrel")).of(id("tetrium"), Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.CELL), ModItems.part(id("energy_cell")).of(id("steel"), Rarity.RARE));
        inv.setStackInSlot(Assembly.slotFor(PartKind.GRIP), ModItems.part(id("standard_grip")).of(id("magnatite"), Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.OPTIC), ModItems.part(id("iron_sight")).of(id("tetrium"), Rarity.NORMAL));
        inv.setStackInSlot(Assembly.ROLL, new ItemStack(ModItems.CATALYST_ITEMS.get(0).get(), 2));
    }

    /** The same stack as a client reads it: both sides go through a tag, since reading one writes a damageable item's Damage of 0. */
    private static boolean same(ItemStack a, ItemStack b) {
        return ItemStack.of(a.save(new CompoundTag())).save(new CompoundTag()).equals(ItemStack.of(b.save(new CompoundTag())).save(new CompoundTag()));
    }

    private static Set<Integer> slotsTold(CompoundTag tag) {
        Set<Integer> slots = new HashSet<>();
        ListTag list = tag.getList("Shown", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) slots.add((int) list.getCompound(i).getByte("Slot"));
        return slots;
    }

    @GameTest(template = EMPTY, batch = "assembler_look", timeoutTicks = 300)
    public void an_operation_keeps_the_arms_busy_three_seconds_and_clients_hear_every_slot_but_the_catalyst(GameTestHelper h) {
        BlockPos master = new BlockPos(5, 2, 5);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(master), Direction.SOUTH);
        WeaponAssemblerBlockEntity be = (WeaponAssemblerBlockEntity) h.getBlockEntity(master);
        CompoundTag empty = be.getUpdateTag();
        h.assertTrue(slotsTold(empty).isEmpty() && !empty.contains("Items") && !empty.contains("Worked"), "an empty machine tells of no item");
        h.assertTrue(be.run(Assembly.OP_ASSEMBLE, h.getLevel().random) != null && !be.working() && be.progress(0) < 0, "ASSEMBLE with nothing in is refused and no arm moves");
        fill(be.items());
        // the hologram: the Core and the parts in the slots, and what is missing is missing
        h.assertTrue(be.hologramWeapon().isEmpty() && be.hologramParts().size() == 5, "five loose pieces in the hologram before a weapon is made");
        be.items().setStackInSlot(Assembly.slotFor(PartKind.BARREL), ItemStack.EMPTY);
        h.assertTrue(be.hologramParts().size() == 4 && be.hologramParts().stream().noneMatch(p -> p.getItem() == ModItems.part(id("focused_barrel"))), "with the barrel out, the hologram has no barrel");
        fill(be.items());
        CompoundTag idle = be.getUpdateTag();
        h.assertTrue(slotsTold(idle).equals(Set.of(Assembly.ENGRAM, Assembly.CORE, 2, 3, 4, 5)), "idle: the engram, Core and parts are told: " + slotsTold(idle));
        h.assertTrue(!slotsTold(idle).contains(Assembly.ROLL) && !idle.contains("Items") && !idle.contains("Worked"), "never the catalyst, never the slots as a save holds them, and no weapon is being worked");
        // ASSEMBLE: the weapon is in the output at once, and the arms work for three seconds
        h.assertTrue(be.run(Assembly.OP_ASSEMBLE, h.getLevel().random) == null, "the weapon is assembled");
        ItemStack weapon = be.items().getStackInSlot(Assembly.OUTPUT).copy();
        h.assertTrue(weapon.getItem() instanceof WeaponItem, "and is in the output at once, whatever the arms show");
        h.assertTrue(be.working() && be.lastOperation() == Assembly.OP_ASSEMBLE && be.progress(0) == 0, "the arms start");
        CompoundTag working = be.getUpdateTag();
        h.assertTrue(same(ItemStack.of(working.getCompound("Worked")), weapon), "working: the weapon being assembled is told");
        h.assertTrue(slotsTold(working).equals(Set.of(Assembly.ENGRAM, Assembly.OUTPUT)) && working.getLong("WorkingUntil") == be.workingUntil(), "with the output and the engram that stays, and until when");
        // a second click while the arms work does nothing
        ItemStack catalysts = be.items().getStackInSlot(Assembly.ROLL).copy();
        h.assertTrue(Assembly.BUSY.equals(be.run(Assembly.OP_TAKE_APART, h.getLevel().random)), "TAKE APART while the arms work is refused as busy");
        h.assertTrue(same(be.items().getStackInSlot(Assembly.OUTPUT), weapon) && same(be.items().getStackInSlot(Assembly.ROLL), catalysts), "and spends nothing");
        // a block entity that hears the tag shows the weapon; one that reads the save keeps the operation
        WeaponAssemblerBlockEntity heard = new WeaponAssemblerBlockEntity(be.getBlockPos(), be.getBlockState());
        heard.setLevel(h.getLevel());
        heard.load(working);
        h.assertTrue(same(heard.worked(), weapon) && heard.working() && heard.lastOperation() == Assembly.OP_ASSEMBLE, "the hearer knows the operation and its weapon");
        h.assertTrue(heard.items().getStackInSlot(Assembly.OUTPUT).isEmpty(), "and its own slots are left to the menu");
        h.assertTrue(be.hologramParts().isEmpty() && same(be.hologramWeapon(), weapon), "the hologram shows the finished weapon whole and no loose piece");
        WeaponAssemblerBlockEntity reloaded = new WeaponAssemblerBlockEntity(be.getBlockPos(), be.getBlockState());
        reloaded.setLevel(h.getLevel());
        reloaded.load(be.saveWithoutMetadata());
        h.assertTrue(reloaded.working() && same(reloaded.worked(), weapon) && same(reloaded.items().getStackInSlot(Assembly.OUTPUT), weapon), "a save keeps the operation under way");
        h.runAfterDelay(WeaponAssemblerBlockEntity.WORKING_TICKS / 2, () -> {
            float p = be.progress(0);
            h.assertTrue(Math.abs(p - 0.5f) < 0.05f && Math.abs(heard.progress(0) - p) < 1e-4f, "half way after a second and a half, for the hearer too: " + p);
        });
        h.runAfterDelay(WeaponAssemblerBlockEntity.WORKING_TICKS + 1, () -> {
            h.assertTrue(!be.working() && be.progress(0) < 0, "after three seconds the arms rest");
            h.assertTrue(!be.getUpdateTag().contains("Worked"), "and no weapon is told as worked");
            // TAKE APART: the parts are back at once, the weapon that was is told while the arms work
            h.assertTrue(be.run(Assembly.OP_TAKE_APART, h.getLevel().random) == null, "the weapon is taken apart");
            h.assertTrue(be.items().getStackInSlot(Assembly.OUTPUT).isEmpty() && !be.items().getStackInSlot(Assembly.CORE).isEmpty(), "its Core and parts are in their slots at once");
            CompoundTag apart = be.getUpdateTag();
            h.assertTrue(be.working() && be.lastOperation() == Assembly.OP_TAKE_APART && same(ItemStack.of(apart.getCompound("Worked")), weapon), "and the weapon that was is told while the arms work");
            h.assertTrue(slotsTold(apart).equals(Set.of(Assembly.ENGRAM, Assembly.CORE, 2, 3, 4, 5)), "with the slots as they now are: " + slotsTold(apart));
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "assembler_look")
    public void the_arms_rest_folded_dip_to_the_work_twice_and_the_parts_close_into_the_weapon(GameTestHelper h) {
        for (int arm = 0; arm < 2; arm++) {
            Vec3 rest = AssemblerLook.tip(arm, -1);
            h.assertTrue(Math.abs(rest.x - AssemblerLook.ARM_X[arm]) < 1e-4 && Math.abs(rest.y - 14) < 1e-4 && Math.abs(rest.z - 6.5) < 1e-4, "arm " + arm + " rests where the item's model has its tip: " + rest);
            h.assertTrue(AssemblerLook.tip(arm, 0).equals(rest) && AssemblerLook.tip(arm, 1).distanceTo(rest) < 1e-4 && AssemblerLook.tip(arm, 0.5f).distanceTo(rest) < 1e-3, "folded at the start, between the dips and at the end");
            for (int i = 0; i <= 200; i++) {
                Vec3 tip = AssemblerLook.tip(arm, i / 200f);
                h.assertTrue(tip.y > AssemblerLook.DOME.y + 1 && tip.y <= 14.0001, "arm " + arm + " at " + i / 200f + ": the tip stays over the weapon and never rises past its rest: " + tip);
                h.assertTrue(tip.x > 1 && tip.x < 15 && tip.z > 1 && tip.z < 10, "and inside the dome: " + tip);
            }
        }
        for (float deep : new float[]{0.25f, 0.75f}) {
            Vec3 left = AssemblerLook.tip(0, deep), right = AssemblerLook.tip(1, deep);
            h.assertTrue(AssemblerLook.dip(deep) > 0.999f, "the dips are deepest at a quarter and three quarters");
            h.assertTrue(left.x < right.x && right.x - left.x < 3 && Math.abs((left.x + right.x) / 2 - AssemblerLook.DOME.x) < 1e-3, "the tips meet over the weapon's middle without crossing: " + left.x + ", " + right.x);
            h.assertTrue(left.y < 13 && Math.abs(left.y - right.y) < 1e-4, "about two voxels over it: " + left.y);
        }
        h.assertTrue(AssemblerLook.dip(-1) == 0 && AssemblerLook.dip(0) == 0 && AssemblerLook.dip(1) == 0, "idle and at both ends the arms are folded");
        // the weapon and its parts under the dome
        int make = Assembly.OP_ASSEMBLE, apart = Assembly.OP_TAKE_APART;
        h.assertTrue(AssemblerLook.weaponShown(make, -1) && !AssemblerLook.partsShown(make, -1), "idle: the weapon in the output lies on the plate, no loose parts");
        h.assertTrue(AssemblerLook.partsShown(make, 0) && !AssemblerLook.weaponShown(make, 0.69f) && AssemblerLook.weaponShown(make, 0.7f), "ASSEMBLE: parts until they have closed, then the weapon");
        h.assertTrue(AssemblerLook.spread(make, 0) == 1 && AssemblerLook.spread(make, AssemblerLook.JOINED_AT) == 0, "they start apart and are in their places when the weapon takes over");
        h.assertTrue(AssemblerLook.partSize(make, 0) == 0 && AssemblerLook.partSize(make, 0.1f) == 1, "growing in over the first tenth");
        h.assertTrue(AssemblerLook.weaponShown(apart, 0) && AssemblerLook.partsShown(apart, AssemblerLook.OPENS_AT) && AssemblerLook.spread(apart, AssemblerLook.OPENS_AT) == 0, "TAKE APART: the weapon, then its parts from their places");
        h.assertTrue(AssemblerLook.spread(apart, 0.8f) > 0.999f && AssemblerLook.partSize(apart, 0.8f) > 0.999f && AssemblerLook.partSize(apart, 1) == 0, "spreading, then shrinking away over the last fifth");
        float last = 1;
        for (int i = 0; i <= 100; i++) {
            float s = AssemblerLook.spread(make, i / 100f);
            h.assertTrue(s <= last + 1e-6f && s >= 0 && s <= 1, "ASSEMBLE only ever closes");
            last = s;
        }
        // every part's place keeps it inside the dome, apart or closed, lying flat with the muzzle to the console
        for (PartKind kind : PartKind.values()) {
            Vec3 place = AssemblerLook.place(kind);
            for (float spread : new float[]{0, 1}) {
                double along = AssemblerLook.DOME.x + place.z * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL;
                double deep = AssemblerLook.DOME.z + place.y * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL;
                double high = AssemblerLook.DOME.y + AssemblerLook.LIFT * spread;
                h.assertTrue(along > 1.5 && along < 14.5 && deep > 1.5 && deep < 9.5 && high >= AssemblerLook.PLATE_Y && high < 17, kind + " at spread " + spread + " stays under the dome: " + along + ", " + high + ", " + deep);
            }
        }
        // the hologram turns in front of the panel and over the desk, never reaching either or the block's top
        double reach = 20 * AssemblerLook.HOLO_VOXEL, tall = 12 * AssemblerLook.HOLO_VOXEL; // half the pistol's length and the most it stands over or under its middle
        h.assertTrue(AssemblerLook.HOLO.x - reach > 16 && AssemblerLook.HOLO.x + reach < 32, "the hologram stays over the console");
        h.assertTrue(AssemblerLook.HOLO.z + reach < 11 && AssemblerLook.HOLO.z - reach > 0, "between the machine's front and the panel");
        h.assertTrue(AssemblerLook.HOLO.y - tall > 16 && AssemblerLook.HOLO.y + tall < 24, "over the desk and under the block's top");
        h.assertTrue(AssemblerLook.holoTurn(0) == 0 && Math.abs(AssemblerLook.holoTurn(120) - 180) < 1e-3 && AssemblerLook.holoTurn(240) < 1e-3, "one turn in twelve seconds");
        h.assertTrue(AssemblerLook.breath(0) > 0.5f && AssemblerLook.breath(20) <= 1.0001f && AssemblerLook.breath(60) >= 0.5499f, "the idle lamp breathes between about half and whole");
        h.succeed();
    }
}
