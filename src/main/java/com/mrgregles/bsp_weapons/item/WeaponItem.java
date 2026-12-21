package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import com.mrgregles.bsp_weapons.weapon.Firing;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * An assembled weapon: one item per class, the {@link WeaponSpec} in its tag and nothing else. The model is the class's
 * voxel model with each slot's metal on its own tint (barrel 0, cell 1, grip 2, optic 3, stock 15), the core glow on 4 and
 * the breech lamps from 6 and a charging weapon's nodes from 16. Firing is WP-4; this item holds, shows and takes apart.
 */
public class WeaponItem extends Item {
    /** The stats the tooltip lists, in order. */
    public static final Stat[] SHOWN = {Stat.DAMAGE, Stat.PIERCING, Stat.RANGE, Stat.FIRE_RATE, Stat.CAPACITY, Stat.HEAT_CAP, Stat.DURABILITY};
    public static final Stat[] SHOWN_WHEN_SET = {Stat.CHARGE_TIME, Stat.BLOCK_DAMAGE, Stat.DISRUPTION, Stat.DRAIN, Stat.BURST, Stat.BLAST_RADIUS};
    private static final PartKind[] TINTS = {PartKind.BARREL, PartKind.CELL, PartKind.GRIP, PartKind.OPTIC};
    /** The breech lamps (D153 to D157): one for each fitted chip in fitting order, at most {@code LAMPS}; lamp i is tint {@code LAMP_TINT + i}. */
    public static final int LAMPS = 9, LAMP_TINT = 6;
    /** The stock's metal, after the lamps; and the stock types in the order a weapon's models are numbered by (the item's "stock" property). */
    public static final int STOCK_TINT = LAMP_TINT + LAMPS;
    /** The charge nodes of a weapon that has them (D244): node i is tint {@code NODE_TINT + i}, lit from the breech forward as the charge fills. */
    public static final int NODE_TINT = STOCK_TINT + 1, NODES = 5;
    /** The windows of a magazine that shows its rounds (D351): window i is tint {@code ROUND_TINT + i}, the first nearest the breech and the last to go dark. */
    public static final int ROUND_TINT = NODE_TINT + NODES, ROUNDS = 8, SHORT_HOOK_ROUNDS = 5;
    /**
     * The Siege Launcher's own (D542): its four strakes, bright while its holder keeps the trigger held; chamber k's cap in the
     * Warhead's metal and its light teal while the drum holds its rocket, both dark after; the rocket in the mouth, its warhead,
     * body, light and gold, dark while the drum is empty. Its pips are the first four windows, one a rocket.
     */
    public static final int STRAKE_TINT = ROUND_TINT + ROUNDS, CHAMBER_TINT = STRAKE_TINT + 1, CHAMBER_LIGHT_TINT = CHAMBER_TINT + 4, DRUM = 4,
            LOAD_HEAD_TINT = CHAMBER_LIGHT_TINT + DRUM, LOAD_BODY_TINT = LOAD_HEAD_TINT + 1, LOAD_LIGHT_TINT = LOAD_BODY_TINT + 1, LOAD_GOLD_TINT = LOAD_LIGHT_TINT + 1, TINT_COUNT = LOAD_GOLD_TINT + 1;
    public static final int STRAKE_DIM = 0x2E8F80, STRAKE_LIT = 0xB8FFF4, EMBER = 0xFF8A3C, LAUNCHER_TEAL = 0x19D3B0, LAUNCHER_GOLD = 0xD9B23A;
    /** Whether whoever holds this very stack keeps its trigger held; the client supplies it, and it is false where nobody asks. */
    public static java.util.function.Predicate<ItemStack> GUIDING_OF = stack -> false;
    /** An unlit lamp on a model that always carries its lamps. */
    public static final int LAMP_DARK = 0x14181E;
    public static final int NODE_DARK = 0x123B36, NODE_LIT = 0x7CFFE6, NODE_FULL = 0xFFD23A, PULSE_FULL = 0xD8FFF8;
    /** How full the charge of whoever holds this very stack is, 0 to 1; the client supplies it, and it is 0 where nobody asks. */
    public static java.util.function.ToDoubleFunction<ItemStack> CHARGE_OF = stack -> 0;

    /** A charge node's colour: dark until the charge reaches it, lit after, and every node gold once the charge is complete. */
    public static int nodeColour(int node, double share) {
        if (Double.isNaN(share) || share <= 0) return NODE_DARK;
        if (share >= 1) return NODE_FULL;
        return share * NODES > node ? NODE_LIT : NODE_DARK;
    }
    private static final List<String> STOCK_SHAPES = List.of("compact_stock", "skeleton_stock", "braced_stock");
    /** How much of its colour a burnt-out chip's lamp keeps. */
    private static final double BURNT_SHARE = 0.22;
    private final ResourceLocation pattern;

    public WeaponItem(ResourceLocation pattern, Properties properties) {
        super(properties);
        this.pattern = pattern;
    }

    public ResourceLocation pattern() {
        return pattern;
    }

    public ItemStack of(WeaponSpec spec) {
        ItemStack stack = new ItemStack(this);
        stack.getOrCreateTag().put(WeaponSpec.TAG, spec.toTag());
        boolean full = com.mrgregles.bsp_weapons.WeaponsConfig.ASSEMBLED_FULL.get();
        if (com.mrgregles.bsp_weapons.weapon.WeaponEnergy.holdsEnergy(stack)) {
            if (full) com.mrgregles.bsp_weapons.weapon.WeaponEnergy.setStored(stack, com.mrgregles.bsp_weapons.weapon.WeaponEnergy.capacity(stack));
        } else {
            Sheet sheet = Firing.sheetOf(stack);
            stack.getOrCreateTag().putInt(Firing.CHARGE, full && sheet != null ? (int) Math.round(sheet.get(Stat.CAPACITY)) : 0);
        }
        return stack;
    }

    /** The Forge Energy store of a weapon with an energy cell (D10). */
    @Override
    public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new com.mrgregles.bsp_weapons.weapon.WeaponEnergy(stack);
    }

    /**
     * Writes a new spec onto an existing weapon, keeping its charge, heat and everything else in the tag (the enhancer's way of
     * changing a weapon). A change that alters its durability (a higher Core, a chip) keeps the share of its working life it
     * has used, rounded up, as a weapon built from worn parts does (D622): no change to a weapon ever mends it. One that leaves
     * the durability as it was leaves the damage as it was.
     */
    public static void setSpec(ItemStack stack, WeaponSpec spec) {
        int damage = stack.getDamageValue(), before = stack.getMaxDamage();
        stack.getOrCreateTag().put(WeaponSpec.TAG, spec.toTag());
        int after = stack.getMaxDamage();
        if (damage > 0 && after != before) stack.setDamageValue(com.mrgregles.bsp_weapons.assembler.Assembly.rescaled(damage, before, after));
    }

    /** The weapon's spec, or null for a stack that is not a weapon or has no spec. */
    @Nullable
    public static WeaponSpec specOf(ItemStack stack) {
        if (!(stack.getItem() instanceof WeaponItem item)) return null;
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(WeaponSpec.TAG)) return null;
        WeaponSpec spec = WeaponSpec.fromTag(tag.getCompound(WeaponSpec.TAG));
        return spec.pattern().equals(item.pattern) ? spec : null; // a pistol's tag on a rifle item is no weapon
    }

    /**
     * How many of its magazine's windows are lit: the share of the magazine that is loaded, over the windows its hook
     * shows (eight, or five on the Compact Stock's short hook), any round at all lighting at least one.
     */
    public static int litWindows(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        long now = clientTime();
        int loaded = tag == null ? 0 : tag.getInt(Firing.CHARGE);
        if (tag != null && tag == litTag && now == litTick && loaded == litLoaded) return litCount; // eight windows ask in one frame: the sheet is worked out for the first
        Sheet sheet = Firing.sheetOf(stack);
        int capacity = sheet == null ? 0 : (int) Math.round(sheet.get(Stat.CAPACITY));
        int rounds = Math.max(0, Math.min(capacity, loaded));
        litLoaded = loaded;
        int lit = launcher(stack) ? Math.min(DRUM, rounds) : litWindows(rounds, capacity, stockShape(stack) == 0 ? SHORT_HOOK_ROUNDS : ROUNDS); // the launcher's pips: one a rocket
        litTag = tag;
        litTick = now;
        litCount = lit;
        return lit;
    }

    private static CompoundTag litTag;
    private static long litTick = Long.MIN_VALUE;
    private static int litCount, litLoaded;

    public static int litWindows(int rounds, int capacity, int windows) {
        if (rounds <= 0 || capacity <= 0 || windows <= 0) return 0;
        return Math.max(1, Math.min(windows, (int) Math.ceil(Math.min(rounds, capacity) * (double) windows / capacity - 1e-9)));
    }

    /** Whether the weapon's class is carried on the shoulder. */
    public static boolean shoulder(ItemStack stack) {
        WeaponSpec spec = specOf(stack);
        com.mrgregles.bsp_weapons.parts.Pattern p = spec == null ? null : WeaponData.pattern(spec.pattern());
        return p != null && p.shoulder();
    }

    /** Whether the weapon's class hangs across the back while it waits in the hotbar: a shoulder class or a slung one (D395). */
    public static boolean onBack(ItemStack stack) {
        WeaponSpec spec = specOf(stack);
        com.mrgregles.bsp_weapons.parts.Pattern p = spec == null ? null : WeaponData.pattern(spec.pattern());
        return p != null && p.onBack();
    }

    /** Whether a player's shoulder is where this very stack is drawn: its class is a shoulder class (asked first, with no reading of its tag), its build is one, and its model's fit is known. */
    public static boolean onShoulder(ItemStack stack) {
        if (!(stack.getItem() instanceof WeaponItem item)) return false;
        com.mrgregles.bsp_weapons.parts.Pattern p = WeaponData.pattern(item.pattern);
        return p != null && p.shoulder() && shoulder(stack) && com.mrgregles.bsp_weapons.weapon.ShoulderFit.of(item.pattern) != null;
    }

    /** As others see a player hold a weapon (WP-14d, R6): one arm raised to aim for the pistol, both for the rifle, the Lance and the Arc Disruptor, the hand on a shoulder weapon's grip; the client only. */
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(net.minecraft.world.entity.LivingEntity holder, InteractionHand hand, ItemStack stack) {
                return com.mrgregles.bsp_weapons.client.ThirdPersonMotion.poseFor(holder, stack); // raised to aim, or the hand on a shoulder weapon's grip (D602, R6)
            }

            /** First person: the game's own placement with way A's moves (WP-14b): the kick, the reload dip, the overheat tremble, the sway, the barrel aimed at the crosshair. */
            @Override
            public boolean applyForgeHandTransform(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.player.LocalPlayer player, net.minecraft.world.entity.HumanoidArm arm, ItemStack stack, float partial, float equip, float swing) {
                return com.mrgregles.bsp_weapons.client.WeaponMotionDriver.apply(pose, player, arm, stack, partial, equip, swing);
            }

            /** Asked only for a weapon whose item model says it is drawn by code: the Arc Disruptor, whose ball turns (D403), and the Siege Launcher, whose drum turns (D607). */
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return pattern.getPath().equals("siege_launcher") ? com.mrgregles.bsp_weapons.client.LauncherRenderer.instance() : com.mrgregles.bsp_weapons.client.ArcRenderer.instance();
            }
        });
    }

    /** How many breech lamps the weapon's model lights: its fitted chips, whether or not they have points left. */
    public static int lampCount(ItemStack stack) {
        WeaponSpec spec = specOf(stack);
        return spec == null ? 0 : Math.min(LAMPS, spec.augments().size());
    }

    private static final List<String> EMITTER_SHAPES = List.of("", "flood_cage", "needle_coil");

    /** Which emitter an EMP weapon's model shows: its barrel type's place among the shapes, 0 (the standard cage) for any other barrel. */
    public static int emitterShape(ItemStack stack) {
        WeaponSpec spec = specOf(stack);
        PartSpec barrel = spec == null ? null : spec.part(PartKind.BARREL);
        return barrel == null ? 0 : Math.max(0, EMITTER_SHAPES.indexOf(barrel.type().getPath()));
    }

    private static final List<String> LAUNCHER_BARRELS = List.of("", "wide_bore", "long_tube");
    private static final List<String> LAUNCHER_WARHEADS = List.of("standard_warhead", "breacher_warhead", "frag_warhead");

    /** Whether the weapon's class fires a rocket that bursts as a blast: the Siege Launcher. Asked of the item's class, with no reading of its tag. */
    public static boolean launcher(ItemStack stack) {
        return com.mrgregles.bsp_weapons.weapon.Steering.guides(stack);
    }

    /** Which warhead a launcher carries, by its place among the shapes: 0 Standard (and any unknown), 1 Breacher, 2 Frag. */
    public static int warheadShape(ItemStack stack) {
        WeaponSpec spec = specOf(stack);
        PartSpec warhead = spec == null ? null : spec.part(PartKind.WARHEAD);
        return warhead == null ? 0 : Math.max(0, LAUNCHER_WARHEADS.indexOf(warhead.type().getPath()));
    }

    /** How a holder carries this weapon as others see it (WP-14d, D602, R6): none (not a player, not a weapon, or a shoulder class with no build to draw on the shoulder), one arm raised, both arms raised, or the hand on a shoulder weapon's grip. */
    public static final int POSE_NONE = 0, POSE_ONE_ARM = 1, POSE_TWO_ARMS = 2, POSE_GRIP = 3;

    public static int heldPose(@Nullable net.minecraft.world.entity.LivingEntity holder, ItemStack stack) {
        if (!(holder instanceof Player) || !(stack.getItem() instanceof WeaponItem weapon)) return POSE_NONE;
        if (onShoulder(stack)) return POSE_GRIP;
        com.mrgregles.bsp_weapons.parts.Pattern pattern = WeaponData.pattern(weapon.pattern);
        if (pattern != null && pattern.shoulder()) return POSE_NONE;
        return com.mrgregles.bsp_weapons.weapon.MotionCurves.twoArms(weapon.pattern.getPath()) ? POSE_TWO_ARMS : POSE_ONE_ARM;
    }

    /** Which of the launcher's bodies its renderer draws (client/LauncherRenderer): its barrel's shape (0 any ordinary, 1 the Wide Bore, 2 the Long Tube) times three, and its warhead's; 0 for any other weapon. */
    public static int launcherShape(ItemStack stack) {
        if (!launcher(stack)) return 0;
        WeaponSpec spec = specOf(stack);
        PartSpec barrel = spec == null ? null : spec.part(PartKind.BARREL);
        int bar = barrel == null ? 0 : Math.max(0, LAUNCHER_BARRELS.indexOf(barrel.type().getPath()));
        return bar * 3 + warheadShape(stack);
    }

    /** Which stock the weapon's model shows: its stock type's place among the shapes, 0 for a weapon with none or one unknown. */
    public static int stockShape(ItemStack stack) {
        WeaponSpec spec = specOf(stack);
        PartSpec stock = spec == null ? null : spec.part(PartKind.STOCK);
        return stock == null ? 0 : Math.max(0, STOCK_SHAPES.indexOf(stock.type().getPath()));
    }

    /** A lamp's colour: its chip's augment's, dimmed to a trace when the chip is burnt out; white for a lamp with no chip. */
    private static int lampColour(WeaponSpec spec, int lamp) {
        if (lamp >= spec.augments().size()) { // a class whose model always carries its nine lamps shows the unused ones dark
            com.mrgregles.bsp_weapons.parts.Pattern p = WeaponData.pattern(spec.pattern());
            return p != null && (p.shoulder() || p.pulse() != null) ? LAMP_DARK : 0xFFFFFF;
        }
        com.mrgregles.bsp_weapons.parts.FittedChip chip = spec.augments().get(lamp);
        com.mrgregles.bsp_weapons.parts.Augment a = WeaponData.augment(chip.augment());
        int c = a == null ? com.mrgregles.bsp_weapons.parts.Augment.DEFAULT_COLOUR : a.colour();
        if (!chip.burntOut()) return c;
        return ((int) (((c >> 16) & 255) * BURNT_SHARE) << 16) | ((int) (((c >> 8) & 255) * BURNT_SHARE) << 8) | (int) ((c & 255) * BURNT_SHARE);
    }

    /**
     * Every tint of a weapon at once, into {@code out} (as long as {@link #TINT_COUNT}): a launcher's drum and mouth are worked
     * from one reading of its rockets and its two metals, not one sheet a tint, so a frame with many launchers in view stays cheap.
     */
    public static void colours(ItemStack stack, int[] out) {
        for (int i = 0; i < out.length && i < CHAMBER_TINT; i++) out[i] = colourOf(stack, i);
        boolean launcher = launcher(stack) && specOf(stack) != null;
        int loaded = launcher ? Firing.charge(stack) : 0, shape = launcher ? warheadShape(stack) : 0;
        for (int i = CHAMBER_TINT; i < out.length; i++) {
            out[i] = i > LOAD_GOLD_TINT || !launcher ? colourOf(stack, i) : launcherColour(i, loaded, out[1], out[3], shape);
        }
    }

    /** A launcher's drum and mouth tints from the rockets loaded, the Cell's and the Warhead's colours and the warhead's shape. */
    private static int launcherColour(int tint, int loaded, int cell, int head, int shape) {
        if (tint < CHAMBER_LIGHT_TINT) return tint - CHAMBER_TINT < loaded ? head : LAMP_DARK;
        if (tint < LOAD_HEAD_TINT) return tint - CHAMBER_LIGHT_TINT < loaded ? LAUNCHER_TEAL : LAMP_DARK;
        if (loaded <= 0) return LAMP_DARK; // the drum is empty: a dark mouth
        if (tint == LOAD_HEAD_TINT) return head;
        if (tint == LOAD_BODY_TINT) return cell;
        if (tint == LOAD_GOLD_TINT) return LAUNCHER_GOLD;
        return shape == 2 ? EMBER : LAUNCHER_TEAL; // the Frag's ring is an ember; the Standard's tip teal
    }

    /** The glows while an overheat locks the weapon (D605): pulsing between their teal and red, {@code seconds} by any clock, at the pistol's pace. */
    public static int glowWhileLocked(double seconds) {
        return glowWhileLocked(seconds, 1);
    }

    /** The same at a class's pace (R9): a heavier weapon's glow pulses more slowly. */
    public static int glowWhileLocked(double seconds, double pace) {
        double p = com.mrgregles.bsp_weapons.weapon.MotionCurves.lockPulse(seconds, pace);
        int r = (int) Math.round(0x19 + (0xFF - 0x19) * p), g = (int) Math.round(0xD3 + (0x6B - 0xD3) * p), b = (int) Math.round(0xB0 + (0x5C - 0xB0) * p);
        return (r << 16) | (g << 8) | b;
    }

    /** A weapon's glows while an overheat locks it, {@code seconds} by any clock: pulsing at its class's pace (R9). */
    public static int lockedGlow(ItemStack stack, double seconds) {
        WeaponSpec spec = specOf(stack);
        return glowWhileLocked(seconds, spec == null ? 1 : com.mrgregles.bsp_weapons.weapon.MotionCurves.figures(spec.pattern().getPath()).pace());
    }

    /** The tint for an index: a slot's material colour, the core's tier colour for 4 (breathing red while locked), the glows for 5 (red while hot: D66), a breech lamp's chip colour from 6, the stock's material colour for 15. */
    public static int colourOf(ItemStack stack, int tint) {
        WeaponSpec spec = specOf(stack);
        if (spec == null) return PartItem.UNKNOWN_COLOUR;
        long now = clientTime();
        if (tint == 5) {
            if (Firing.locked(stack, now)) return lockedGlow(stack, System.currentTimeMillis() / 1000.0); // the overheat pulse lasts the lock (D605, D608)
            Sheet sheet = Firing.sheetOf(stack);
            double share = sheet == null ? 0 : Firing.heat(stack, now) / Math.max(1, sheet.get(Stat.HEAT_CAP));
            boolean flash = share > 0.75 && (System.currentTimeMillis() / 120) % 2 == 0;
            return flash ? 0xFF6B5C : 0x19D3B0;
        }
        if (tint == 4) {
            int tierColour = CoreItem.TIER_COLOURS[Math.max(1, Math.min(CoreItem.TIER_COLOURS.length, spec.coreTier())) - 1];
            if (Firing.locked(stack, now)) {
                double k = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0);
                int r = (int) (0x3A + (0xFF - 0x3A) * k), g = (int) (0x0E + (0x6B - 0x0E) * k), b = (int) (0x0A + (0x5C - 0x0A) * k);
                return (r << 16) | (g << 8) | b;
            }
            return tierColour;
        }
        if (tint >= LAMP_TINT && tint < LAMP_TINT + LAMPS) return lampColour(spec, tint - LAMP_TINT);
        if (tint >= ROUND_TINT && tint < ROUND_TINT + ROUNDS) return tint - ROUND_TINT < litWindows(stack) ? NODE_LIT : NODE_DARK;
        if (tint == STRAKE_TINT) return GUIDING_OF.test(stack) ? STRAKE_LIT : STRAKE_DIM;
        if (tint >= CHAMBER_TINT && tint <= LOAD_GOLD_TINT) {
            if (!launcher(stack)) return 0xFFFFFF; // no other weapon's model asks for these
            return launcherColour(tint, Firing.charge(stack), colourOf(stack, 1), colourOf(stack, 3), warheadShape(stack));
        }
        if (tint >= NODE_TINT && tint < NODE_TINT + NODES) {
            int c = nodeColour(tint - NODE_TINT, CHARGE_OF.applyAsDouble(stack));
            com.mrgregles.bsp_weapons.parts.Pattern p = WeaponData.pattern(spec.pattern());
            return c == NODE_FULL && p != null && p.pulse() != null ? PULSE_FULL : c; // an EMP class's gaps and ball are white-teal at full charge, not gold
        }
        if (tint != STOCK_TINT && (tint < 0 || tint >= TINTS.length)) return 0xFFFFFF;
        PartSpec p = spec.part(tint == STOCK_TINT ? PartKind.STOCK : TINTS[tint]);
        if (p == null && tint == 3) p = spec.part(PartKind.WARHEAD); // a launcher's warhead sits in the optic's place and takes its tint
        WeaponMaterial m = p == null ? null : WeaponData.material(p.material());
        return m == null ? PartItem.UNKNOWN_COLOUR : m.colour();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        WeaponSpec spec = specOf(stack);
        if (spec == null) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".weapon_unassembled").withStyle(ChatFormatting.GRAY));
            return;
        }
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".weapon", Component.translatable("rarity." + BspWeapons.MODID + "." + spec.roll().id()), CoreItem.roman(spec.coreTier())).withStyle(ChatFormatting.LIGHT_PURPLE));
        Sheet sheet = SheetCalculator.compute(spec);
        // the chips (D79): how many of the sockets are used, then each chip in its augment's colour with its roll and points
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".weapon_chips", spec.augments().size(), SheetCalculator.augmentSlots(spec)).withStyle(ChatFormatting.GRAY));
        for (com.mrgregles.bsp_weapons.parts.FittedChip c : spec.augments()) {
            com.mrgregles.bsp_weapons.parts.Augment a = WeaponData.augment(c.augment());
            Component name = a == null ? Component.translatable("tooltip." + BspWeapons.MODID + ".chip_unknown") : Component.translatable(a.nameKey());
            int colour = a == null ? PartItem.UNKNOWN_COLOUR : a.colour();
            lines.add(Component.literal("  ").append(name).append(" · ").append(Component.translatable("rarity." + BspWeapons.MODID + "." + c.rarity().id()))
                    .append(" · " + c.durability() + " / " + (a == null ? "?" : String.valueOf(a.durability())))
                    .withStyle(style -> style.withColor(net.minecraft.network.chat.TextColor.fromRgb(colour))));
        }
        if (!com.mrgregles.bsp_weapons.weapon.WeaponEnergy.holdsEnergy(stack)) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".rounds", Firing.charge(stack), Math.round(sheet.get(Stat.CAPACITY))).withStyle(ChatFormatting.AQUA));
        }
        if (com.mrgregles.bsp_weapons.weapon.WeaponEnergy.holdsEnergy(stack)) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".energy", String.format(Locale.ROOT, "%,d", com.mrgregles.bsp_weapons.weapon.WeaponEnergy.stored(stack)), String.format(Locale.ROOT, "%,d", com.mrgregles.bsp_weapons.weapon.WeaponEnergy.capacity(stack))).withStyle(ChatFormatting.AQUA));
        }
        int through = Firing.throughOf(spec, WeaponData.pattern(spec.pattern()));
        if (through > 0) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".through", through).withStyle(ChatFormatting.GRAY));
        com.mrgregles.bsp_weapons.parts.Pattern shownClass = WeaponData.pattern(spec.pattern());
        int cellTicks = shownClass == null || shownClass.pulse() != null || !com.mrgregles.bsp_weapons.weapon.WeaponEnergy.holdsEnergy(stack) ? 0 : Firing.cellDisruptTicks(spec); // an EMP Cell on a weapon that throws no pulse (D385)
        if (cellTicks > 0) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".cell_disrupt", PartItem.seconds(cellTicks / 20.0)).withStyle(ChatFormatting.GRAY));
        if (shownClass != null && shownClass.pulse() != null) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".pulse").withStyle(ChatFormatting.GRAY));
        if (shownClass != null && shownClass.blast() != null) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".rocket").withStyle(ChatFormatting.GRAY));
        for (Stat s : SHOWN_WHEN_SET) { // the stats only some weapons have: listed where they are more than nothing
            if (sheet.get(s) > 0) lines.add(Component.translatable("stat." + BspWeapons.MODID + "." + s.id()).withStyle(ChatFormatting.GRAY).append(Component.literal(" " + number(s, sheet.get(s))).withStyle(ChatFormatting.AQUA)));
        }
        for (Stat s : SHOWN) {
            lines.add(Component.translatable("stat." + BspWeapons.MODID + "." + s.id()).withStyle(ChatFormatting.GRAY).append(Component.literal(" " + number(s, sheet.get(s))).withStyle(ChatFormatting.AQUA)));
        }
        for (PartSpec p : spec.parts()) {
            WeaponMaterial m = WeaponData.material(p.material());
            Component material = m == null ? Component.translatable("tooltip." + BspWeapons.MODID + ".unknown_material") : Component.translatable("material." + BspWeapons.MODID + "." + m.id().getPath());
            lines.add(Component.translatable("item." + BspWeapons.MODID + "." + p.type().getPath()).withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)).append(material.copy().withStyle(ChatFormatting.DARK_GRAY)));
        }
    }

    /** The client's game time for the tints, supplied by the client setup; 0 on a server, where no tint is ever asked for. */
    public static java.util.function.LongSupplier CLIENT_TIME = () -> 0;

    private static long clientTime() {
        return CLIENT_TIME.getAsLong();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (specOf(stack) == null) return InteractionResultHolder.pass(stack);
        if (com.mrgregles.bsp_weapons.weapon.Disruption.locks(player, stack)) return InteractionResultHolder.fail(stack); // Disrupted: no charge begins, nothing fires (D379)
        if (charges(stack)) { // held to charge, fired on release (D206); a weapon that cannot fire does not start
            if (!Firing.ready(stack, level.getGameTime())) {
                if (level instanceof ServerLevel) Firing.check(stack, level.getGameTime(), player); // an empty magazine starts its reload
                return InteractionResultHolder.fail(stack);
            }
            player.startUsingItem(hand);
            com.mrgregles.bsp_weapons.registry.ModSounds.play(player, com.mrgregles.bsp_weapons.registry.ModSounds.WEAPON_CHARGE);
            return InteractionResultHolder.consume(stack);
        }
        if (com.mrgregles.bsp_weapons.weapon.Steering.guides(stack)) { // the rocket fires on the press and is guided while the button is held (D520)
            if (level instanceof ServerLevel) com.mrgregles.bsp_weapons.weapon.Steering.press(player); // a press lets go of every rocket an earlier one fired
            if (level instanceof ServerLevel sl && Firing.tryFire(sl, player, stack) == Firing.Refusal.NONE) {
                Sheet sheet = Firing.sheetOf(stack);
                if (sheet != null) player.getCooldowns().addCooldown(this, Firing.waitTicks(stack, sheet));
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if (automatic(stack)) { // the first shot now, the rest from the held button's ticks (D188)
            if (level instanceof ServerLevel sl) Firing.tryFire(sl, player, stack);
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if (level instanceof ServerLevel sl) {
            Firing.Refusal why = Firing.tryFire(sl, player, stack);
            if (why == Firing.Refusal.NONE) {
                Sheet sheet = Firing.sheetOf(stack);
                if (sheet != null) player.getCooldowns().addCooldown(this, Firing.waitTicks(stack, sheet)); // the wait the server will hold the next shot to
            }
        }
        return InteractionResultHolder.consume(stack); // on both sides: a shot is no punch, so the arm does not swing over its kick (WP-14d)
    }

    /** A reload that has run its time is settled in the holder's hand, so the next press finds the magazine loaded on both sides. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity holder, int slot, boolean selected) {
        if (!(holder instanceof net.minecraft.world.entity.LivingEntity living)) return;
        if (!selected && living.getOffhandItem() != stack) return;
        if (living.isSprinting()) { // both sides: the holder's own client stops the sprint, the server stops it for everyone else
            WeaponSpec spec = specOf(stack);
            Firing.holdBack(living, spec == null ? null : WeaponData.pattern(spec.pattern()));
        }
        if (level.isClientSide) return;
        CompoundTag t = stack.getTag();
        if (t != null && t.contains(Firing.RELOAD_UNTIL) && launcher(stack)) reloadSounds(stack, t.getLong(Firing.RELOAD_UNTIL), level.getGameTime(), living);
        if (t != null && t.contains(Firing.RELOAD_UNTIL) && t.getLong(Firing.RELOAD_UNTIL) <= level.getGameTime()) Firing.settle(stack, level.getGameTime(), living);
    }

    /**
     * A launcher's reload is heard rocket by rocket (D549): the reload's time is split into one share for each rocket it will
     * take in (as many as the drum holds and its holder carries), each heard as a click and then, as it ends, a clunk.
     */
    static void reloadSounds(ItemStack stack, long until, long now, net.minecraft.world.entity.LivingEntity holder) {
        Sheet sheet = Firing.sheetOf(stack);
        if (sheet == null) return;
        long ticks = Math.max(1, Math.round(sheet.get(Stat.RECHARGE))); // the reload's own length (Firing.check)
        long done = ticks - (until - now);
        int rockets = holder instanceof Player player ? Math.min(DRUM, Firing.roundsCarried(player, stack)) : DRUM;
        long share = Math.max(1, ticks / DRUM);
        for (int k = 0; k < rockets; k++) {
            long end = (k + 1) * share;
            if (done == end - Math.min(6, share / 2)) com.mrgregles.bsp_weapons.registry.ModSounds.play(holder, com.mrgregles.bsp_weapons.registry.ModSounds.LAUNCHER_CLICK);
            if (done == end - 1) com.mrgregles.bsp_weapons.registry.ModSounds.play(holder, com.mrgregles.bsp_weapons.registry.ModSounds.LAUNCHER_CLUNK);
        }
    }

    /** Whether the weapon's class fires for as long as the button is held. */
    public static boolean automatic(ItemStack stack) {
        WeaponSpec spec = specOf(stack);
        com.mrgregles.bsp_weapons.parts.Pattern pattern = spec == null ? null : WeaponData.pattern(spec.pattern());
        return pattern != null && pattern.automatic();
    }

    /** Whether the weapon is held to charge and fired on release: its sheet has a Charge time. */
    public static boolean charges(ItemStack stack) {
        return Firing.chargeTicks(stack) > 0;
    }

    /** How full the charge of a holder's weapon is, 0 to 1: 0 for anyone not charging one. */
    public static double chargeShare(net.minecraft.world.entity.LivingEntity holder) {
        if (!holder.isUsingItem() || !(holder.getUseItem().getItem() instanceof WeaponItem)) return 0;
        int ticks = Firing.chargeTicks(holder.getUseItem());
        return ticks <= 0 ? 0 : Math.min(1, holder.getTicksUsingItem() / (double) ticks);
    }

    /** An automatic, charging or guiding weapon is "in use" while the button is down, like a drawn bow that never has to be let go. */
    @Override
    public int getUseDuration(ItemStack stack) {
        return automatic(stack) || charges(stack) || com.mrgregles.bsp_weapons.weapon.Steering.guides(stack) ? 72000 : 0;
    }

    /**
     * The button is let go: a weapon held for its whole Charge time fires, and one let go early does nothing and spends
     * nothing (D206), unless its class has an early shot, which then fires weaker in step with the charge (D322).
     */
    @Override
    public void releaseUsing(ItemStack stack, Level level, net.minecraft.world.entity.LivingEntity holder, int remaining) {
        if (!(level instanceof ServerLevel sl)) return;
        int needed = Firing.chargeTicks(stack);
        if (needed <= 0) return;
        WeaponSpec spec = specOf(stack);
        com.mrgregles.bsp_weapons.parts.Pattern pattern = spec == null ? null : WeaponData.pattern(spec.pattern());
        double share = Firing.chargedShare(getUseDuration(stack) - remaining, needed, pattern == null ? 0 : pattern.earlyShot());
        if (share <= 0) return;
        if (Firing.tryFire(sl, holder, stack, share) == Firing.Refusal.NONE && holder instanceof Player player) {
            Sheet sheet = Firing.sheetOf(stack);
            // the hand is held back until a charge may begin: the whole wait, or, for a class whose charge runs inside the
            // wait (D362), the wait less its Charge time; the server refuses a shot sooner than the wait whatever is held
            if (sheet != null) {
                int hold = Firing.waitTicks(stack, sheet) - (pattern != null && pattern.chargeInWait() ? needed : 0);
                if (hold > 0) player.getCooldowns().addCooldown(this, hold);
            }
        }
    }

    /** One tick of the held button: the server fires whenever the weapon's own rules allow the next shot. */
    @Override
    public void onUseTick(Level level, net.minecraft.world.entity.LivingEntity holder, ItemStack stack, int remaining) {
        if (level instanceof ServerLevel sl && automatic(stack) && !charges(stack)) Firing.tryFire(sl, holder, stack);
    }

    /** Every shot changes the weapon's tag (charge, heat); the same weapon goes on being held and fired through that. */
    @Override
    public boolean canContinueUsing(ItemStack oldStack, ItemStack newStack) {
        return oldStack.getItem() == newStack.getItem();
    }

    /** Nor does a shot make the hand lower and raise the weapon again: only another weapon, or another build of it, does. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem() || !java.util.Objects.equals(specTag(oldStack), specTag(newStack));
    }

    @Nullable
    private static CompoundTag specTag(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null || !tag.contains(WeaponSpec.TAG) ? null : tag.getCompound(WeaponSpec.TAG);
    }

    /** Durability is the sheet's (D28); a weapon with no spec has none. */
    @Override
    public int getMaxDamage(ItemStack stack) {
        Sheet sheet = Firing.sheetOf(stack);
        return sheet == null ? 0 : Math.max(1, (int) Math.round(sheet.get(Stat.DURABILITY)));
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return getMaxDamage(stack) > 0;
    }

    @Override
    public boolean canBeDepleted() {
        return true;
    }

    /** Mended only at the Weapon Enhancer (D28, D640): the crafting grid's repair of two like items, and a grindstone's, never take a weapon. */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return specOf(stack) != null;
    }

    @Override
    public int getEnchantmentValue() {
        return 10;
    }

    /** Unbreaking, Mending and the curses (D31); bow enchantments stay off. */
    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        return enchantment == Enchantments.UNBREAKING || enchantment == Enchantments.MENDING || enchantment == Enchantments.VANISHING_CURSE || enchantment == Enchantments.BINDING_CURSE;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return true;
    }

    /** "6.4", "8%", "36": one decimal where it matters, none where it does not. */
    public static String number(Stat s, double v) {
        if (s == Stat.PIERCING || s == Stat.DRAIN) return Math.round(v) + "%";
        if (s == Stat.FIRE_RATE && Math.abs(v * 10 - Math.round(v * 10)) > 0.2) return String.format(Locale.ROOT, "%.2f", v); // 0.67 a second is not 0.7
        if (s == Stat.DAMAGE || s == Stat.FIRE_RATE || s == Stat.SPREAD || s == Stat.CHARGE_TIME || s == Stat.DISRUPTION || s == Stat.BLAST_RADIUS) return String.format(Locale.ROOT, "%.1f", v);
        return String.valueOf(Math.round(v));
    }
}
