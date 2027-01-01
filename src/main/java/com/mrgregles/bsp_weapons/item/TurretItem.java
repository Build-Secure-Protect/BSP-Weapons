package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.TurretCalculator;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.turret.TurretValidation;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A finished turret (D701, D747): one item, told apart by the build in its tag. It has no roll of its own, and its figures are worked out from the build each time, never read from the tag. */
public class TurretItem extends Item {
    private static final String HURT = "Hurt";
    private final ResourceLocation pattern;

    public TurretItem(ResourceLocation pattern, Properties properties) {
        super(properties.stacksTo(1));
        this.pattern = pattern;
    }

    /** The turret pattern this item is the turret of. */
    public ResourceLocation pattern() {
        return pattern;
    }

    /** A turret of this build. */
    public ItemStack of(TurretSpec spec) {
        ItemStack stack = new ItemStack(this);
        stack.getOrCreateTag().put(TurretSpec.TAG, spec.toTag());
        return stack;
    }

    /** The plainest turret there is, a Tier I Core with a chassis and a barrel in iron: for a page that shows the item, which with no build is no turret. */
    public ItemStack plain() {
        ResourceLocation iron = new ResourceLocation(BspWeapons.MODID, "iron");
        boolean siege = pattern.getPath().equals("siege_turret");
        return of(new TurretSpec(pattern, 1, List.of(
                new PartSpec(PartKind.CHASSIS, new ResourceLocation(BspWeapons.MODID, siege ? "dreadnought_chassis" : "heavy_turret_chassis"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.TURRET_BARREL, new ResourceLocation(BspWeapons.MODID, siege ? "siege_barrel" : "turret_laser_barrel"), iron, Rarity.NORMAL))));
    }

    /** The build a stack holds, or null for a stack that is no turret or has none. */
    @Nullable
    public static TurretSpec specOf(ItemStack stack) {
        if (!(stack.getItem() instanceof TurretItem) || stack.getTag() == null || !stack.getTag().contains(TurretSpec.TAG, Tag.TAG_COMPOUND)) return null;
        return TurretSpec.fromTag(stack.getTag().getCompound(TurretSpec.TAG));
    }

    /** The share of a turret's whole health it has lost: 0 whole, 1 a wreck. */
    public static double hurtOf(ItemStack stack) {
        double h = stack.getTag() == null ? 0 : stack.getTag().getDouble(HURT);
        return h > 0 ? Math.min(1, h) : 0; // not a number is neither
    }

    /** Sets it; a whole turret carries no tag for it. */
    public static void setHurt(ItemStack stack, double share) {
        if (stack.isEmpty()) return;
        if (share > 0) stack.getOrCreateTag().putDouble(HURT, Math.min(1, share));
        else if (stack.getTag() != null) stack.getTag().remove(HURT);
    }

    /** The colour of the cells' glow: the chassis's metal, as on the chassis itself. */
    public static int glowOf(ItemStack stack) {
        return PartItem.glowOf(chassisOf(stack));
    }

    /** The metal of the chassis, for its inlay. */
    public static int colourOf(ItemStack stack) {
        return PartItem.colourOf(chassisOf(stack));
    }

    /** The chassis a turret was built on, as the part it was; empty for a stack with no build. */
    public static ItemStack chassisOf(ItemStack stack) {
        TurretSpec spec = specOf(stack);
        PartSpec chassis = spec == null ? null : spec.part(PartKind.CHASSIS);
        PartItem item = chassis == null ? null : ModItems.part(chassis.type());
        return item == null ? ItemStack.EMPTY : item.of(chassis.material(), chassis.rarity());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        String at = "tooltip." + BspWeapons.MODID + ".turret.";
        TurretSpec spec = specOf(stack);
        if (spec == null || !TurretValidation.isValid(spec)) {
            lines.add(Component.translatable(at + "unknown").withStyle(ChatFormatting.RED));
            return;
        }
        TurretSheet s = TurretCalculator.compute(spec);
        lines.add(Component.translatable(at + "core", CoreItem.roman(spec.coreTier())).withStyle(ChatFormatting.GRAY));
        Map<ResourceLocation, Integer> count = new LinkedHashMap<>();
        for (PartSpec p : spec.parts()) count.merge(p.type(), 1, Integer::sum);
        count.forEach((type, n) -> {
            PartItem item = ModItems.part(type);
            MutableComponent name = item == null ? Component.literal(type.toString()) : Component.translatable(item.getDescriptionId());
            lines.add(Component.literal(n > 1 ? " " + n + " x " : " ").append(name).withStyle(ChatFormatting.DARK_GRAY));
        });
        lines.add(line(at + "damage", number(s.damagePerSecond())));
        lines.add(line(at + "range", number(s.get(Stat.RANGE))));
        double hurt = hurtOf(stack), whole = s.get(Stat.HEALTH);
        if (hurt >= 1) lines.add(Component.translatable(at + "wreck").withStyle(ChatFormatting.RED));
        else if (hurt > 0) lines.add(Component.translatable(at + "health_left", Component.literal(number(Math.max(0.1, whole * (1 - hurt)))).withStyle(ChatFormatting.GOLD), number(whole)).withStyle(ChatFormatting.GRAY));
        else lines.add(line(at + "health", number(whole)));
        if (s.get(Stat.SHIELD) > 0) lines.add(line(at + "shield", number(s.get(Stat.SHIELD))));
        if (s.get(Stat.ARMOUR) > 0) lines.add(line(at + "armour", number(s.get(Stat.ARMOUR))));
        if (com.mrgregles.bsp_weapons.turret.TurretLook.siege(spec)) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".siege_turret_size").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".siege_turret_slow").withStyle(ChatFormatting.GRAY));
        }
    }

    private static Component line(String key, String value) {
        return Component.translatable(key, Component.literal(value).withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.GRAY);
    }

    /** A figure to one place, with none shown for a whole number. */
    public static String number(double v) {
        double r = Math.round(v * 10) / 10.0;
        return r == Math.rint(r) ? Long.toString(Math.round(r)) : String.format(Locale.ROOT, "%.1f", r);
    }

    /** Drawn by code: its own head and barrels, as built (D792); the client only. */
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.mrgregles.bsp_weapons.client.TurretItemRenderer.instance();
            }
        });
    }
}
