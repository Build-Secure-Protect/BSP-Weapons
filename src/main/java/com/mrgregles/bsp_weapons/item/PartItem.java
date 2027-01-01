package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.Modifiers;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A weapon part: one item per part type (a Focused Barrel, an Energy Cell), the material and the part's own roll in its
 * tag (D18, D20). Its icon is its voxel model, tinted by the material (D48); the tooltip shows the rarity and material
 * on one line and the part's own changes to the sheet under it (D50). Nothing but the ids is kept on the item.
 */
public class PartItem extends Item {
    public static final String MATERIAL = "Material", RARITY = "Rarity", WEAR = "Wear", USED = "Used";
    /** A part's wear is the share of a weapon's working life used up, in ten-thousandths: 0 whole, this much worn out (D622). */
    public static final int WEAR_SCALE = 10000;
    public static final int UNKNOWN_COLOUR = 0x9AA3B5;
    private static final float GREY = 0.12f, GLOW_SATURATION = 0.75f, GLOW_LIGHTNESS = 0.72f;
    private final PartKind kind;
    private final ResourceLocation typeId;

    public PartItem(PartKind kind, String typeName, Properties properties) {
        super(properties);
        this.kind = kind;
        this.typeId = new ResourceLocation(BspWeapons.MODID, typeName);
    }

    public PartKind kind() {
        return kind;
    }

    public ResourceLocation typeId() {
        return typeId;
    }

    /** A part of this type made of the material, with its roll. */
    public ItemStack of(ResourceLocation material, Rarity rarity) {
        ItemStack stack = new ItemStack(this);
        CompoundTag t = stack.getOrCreateTag();
        t.putString(MATERIAL, material.toString());
        t.putString(RARITY, rarity.id());
        return stack;
    }

    /** A part of this type made of the material, with its roll, carrying a weapon's wear (D622); a whole part carries no tag for it, so it stacks with new ones. */
    public ItemStack of(ResourceLocation material, Rarity rarity, int wear) {
        ItemStack stack = of(material, rarity);
        int w = Math.max(0, Math.min(WEAR_SCALE, wear));
        if (w > 0) stack.getOrCreateTag().putInt(WEAR, w);
        return stack;
    }

    /** A part as it comes out of a weapon taken apart: its wear (D622) and the mark that it was in one, so a weapon built from it leaves the Assembler with no charge (D625). */
    public ItemStack takenOut(ResourceLocation material, Rarity rarity, int wear) {
        ItemStack stack = of(material, rarity, wear);
        stack.getOrCreateTag().putBoolean(USED, true);
        return stack;
    }

    /** Whether a part came out of a weapon taken apart. */
    public static boolean usedOf(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.getBoolean(USED);
    }

    /** The wear a part carries, from 0 (whole) to {@link #WEAR_SCALE} (worn out); anything else in the tag is brought into that range. */
    public static int wearOf(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t == null ? 0 : Math.max(0, Math.min(WEAR_SCALE, t.getInt(WEAR)));
    }

    public static ResourceLocation materialOf(ItemStack stack) {
        CompoundTag t = stack.getTag();
        ResourceLocation id = t == null ? null : ResourceLocation.tryParse(t.getString(MATERIAL));
        return id == null ? new ResourceLocation(BspWeapons.MODID, "unknown") : id;
    }

    public static Rarity rarityOf(ItemStack stack) {
        CompoundTag t = stack.getTag();
        Rarity r = t == null ? null : Rarity.byId(t.getString(RARITY));
        return r == null ? Rarity.NORMAL : r;
    }

    /** The part as the weapon will remember it, or null for a stack that is not a part. */
    @Nullable
    public static PartSpec specOf(ItemStack stack) {
        if (!(stack.getItem() instanceof PartItem p)) return null;
        return new PartSpec(p.kind, p.typeId, materialOf(stack), rarityOf(stack));
    }

    /** The material's tint for the model's tinted faces, or the unknown grey. */
    public static int colourOf(ItemStack stack) {
        WeaponMaterial m = WeaponData.material(materialOf(stack));
        return m == null ? UNKNOWN_COLOUR : m.colour();
    }

    /** The glow of a turret part's cells: the material's hue, bright whatever its own shade, and a pale grey for a grey metal. */
    public static int glowOf(ItemStack stack) {
        return glow(colourOf(stack));
    }

    static int glow(int rgb) {
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), range = max - min, sum = max + min;
        float saturation = range == 0 ? 0 : sum > 1 ? range / (2 - sum) : range / sum;
        if (saturation >= GREY) saturation = Math.max(GLOW_SATURATION, saturation);
        // each channel keeps its place between the least and the greatest, which are set for the glow's lightness
        float reach = saturation * (1 - GLOW_LIGHTNESS), low = GLOW_LIGHTNESS - reach, high = GLOW_LIGHTNESS + reach;
        return channel(r, min, range, low, high) << 16 | channel(g, min, range, low, high) << 8 | channel(b, min, range, low, high);
    }

    private static int channel(float c, float min, float range, float low, float high) {
        return Math.round((range == 0 ? low : low + (c - min) / range * (high - low)) * 255);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        PartSpec spec = specOf(stack);
        if (spec == null) return;
        WeaponMaterial material = WeaponData.material(spec.material());
        Component rarity = Component.translatable("rarity." + BspWeapons.MODID + "." + spec.rarity().id());
        if (material == null) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".part", rarity, Component.translatable("tooltip." + BspWeapons.MODID + ".unknown_material")).withStyle(ChatFormatting.LIGHT_PURPLE));
            wearLines(stack, lines);
            return;
        }
        Component materialName = Component.translatable("material." + BspWeapons.MODID + "." + material.id().getPath());
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".part", rarity, materialName).withStyle(ChatFormatting.LIGHT_PURPLE));
        Modifiers m = SheetCalculator.partModifiers(spec);
        for (Map.Entry<Stat, double[]> e : m.changes().entrySet()) {
            if (e.getKey() == Stat.DAMAGE && SheetCalculator.damageShownApart(spec)) { // the part's loss and the metal's gain, each on its own line
                List<Modifiers> pieces = SheetCalculator.pieces(spec);
                for (int i = 0; i < 2; i++) {
                    lines.add(Component.translatable("stat." + BspWeapons.MODID + "." + Stat.DAMAGE.id()).withStyle(ChatFormatting.GRAY)
                            .append(Component.literal(" " + changeText(pieces.get(i).flatOf(Stat.DAMAGE), pieces.get(i).percentOf(Stat.DAMAGE)) + " ").withStyle(ChatFormatting.AQUA))
                            .append(Component.translatable(i == 0 ? "tooltip." + BspWeapons.MODID + ".from_part" : "tooltip." + BspWeapons.MODID + ".from_metal").withStyle(ChatFormatting.DARK_GRAY)));
                }
                continue;
            }
            double flat = e.getValue()[0], percent = e.getValue()[1];
            if (flat == 0 && percent == 0) continue;
            StringBuilder v = new StringBuilder();
            if (flat != 0) v.append(signed(flat, false));
            if (percent != 0) v.append(flat != 0 ? " " : "").append(signed(percent, true));
            lines.add(Component.translatable("stat." + BspWeapons.MODID + "." + e.getKey().id()).withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(" " + v).withStyle(ChatFormatting.AQUA)));
        }
        com.mrgregles.bsp_weapons.parts.PartType type = WeaponData.partType(spec.type());
        // an EMP Cell's own effect on a weapon that throws no pulse (D385); on one that does, its Disruption line above is what it gives
        if (type != null && type.disrupt() > 0) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".part_disrupt", seconds(type.disrupt())).withStyle(ChatFormatting.GRAY));
        if (type != null && type.through() > 0) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".part_through", type.through()).withStyle(ChatFormatting.GRAY));
        if (type != null && spec.kind() == com.mrgregles.bsp_weapons.parts.PartKind.STOCK && material.band() > 1) {
            // what this stock's metal adds on a class whose magazine grows with it (D347, D357), class by class in id order
            WeaponData.patterns().values().stream().filter(p -> p.stockRounds() > 0 && type.allowedOn(p.id())).sorted(java.util.Comparator.comparing(p -> p.id().toString()))
                    .forEach(p -> lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ((material.band() - 1) * p.stockRounds() == 1 ? ".stock_round" : ".stock_rounds"), Component.translatable("item." + p.id().getNamespace() + "." + p.id().getPath()),
                            signed((material.band() - 1) * p.stockRounds(), false).substring(1)).withStyle(ChatFormatting.GRAY)));
        }
        if (type != null && type.turret() != null) turretLines(type, lines);
        wearLines(stack, lines);
    }

    /** What a turret's part has besides its changes (D711): the weight it takes or carries, what a shot spends, what it covers and what it fits. */
    private static void turretLines(com.mrgregles.bsp_weapons.parts.PartType type, List<Component> lines) {
        com.mrgregles.bsp_weapons.turret.TurretTraits t = type.turret();
        String at = "tooltip." + BspWeapons.MODID;
        if (t.energy() > 0) lines.add(Component.translatable(at + (t.held() ? ".turret_energy_tick" : ".turret_energy"), t.energy()).withStyle(ChatFormatting.GRAY));
        if (t.rounds() > 0) lines.add(Component.translatable(at + (type.id().getPath().equals("siege_barrel") ? ".turret_shells" : ".turret_rounds"), t.rounds()).withStyle(ChatFormatting.GRAY));
        if (t.uses() > 1) lines.add(Component.translatable(at + ".turret_uses", t.uses()).withStyle(ChatFormatting.GRAY));
        if (type.kind() == PartKind.BORE) lines.add(Component.translatable(at + ".turret_bore").withStyle(ChatFormatting.GRAY));
        if (t.fullCircle()) lines.add(Component.translatable(at + ".turret_full_circle").withStyle(ChatFormatting.GRAY));
        if (t.arc() > 0) lines.add((t.arc() >= com.mrgregles.bsp_weapons.turret.TurretTraits.FULL_ARC ? Component.translatable(at + ".turret_all_round") : Component.translatable(at + ".turret_front", t.arc())).withStyle(ChatFormatting.GRAY));
        t.chassis().stream().sorted().forEach(c -> lines.add(Component.translatable(at + ".turret_only", Component.translatable("item." + c.getNamespace() + "." + c.getPath())).withStyle(ChatFormatting.GRAY)));
        lines.add((t.carries() > 0 ? Component.translatable(at + ".turret_carries", t.carries()) : Component.translatable(at + ".turret_weight", t.weight())).withStyle(ChatFormatting.GOLD));
    }

    /** A part out of a weapon taken apart: how worn it is, and that a weapon built with it is as worn and starts with no charge (D622, D637). */
    static void wearLines(ItemStack stack, List<Component> lines) {
        int wear = wearOf(stack);
        if (wear > 0) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + (stack.getItem() instanceof PartItem p && p.kind() == com.mrgregles.bsp_weapons.parts.PartKind.CHASSIS ? ".chassis_wear" : ".part_wear"), wearPercent(wear)).withStyle(ChatFormatting.GOLD));
        if (usedOf(stack)) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".part_used").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** A part's wear as the tooltip gives it, in whole percent rounded up: any wear at all shows as at least 1. */
    public static int wearPercent(int wear) {
        int w = Math.max(0, Math.min(WEAR_SCALE, wear));
        return (w * 100 + WEAR_SCALE - 1) / WEAR_SCALE;
    }

    /** Seconds as a tooltip writes them: whole where they are whole, else to a tenth. */
    public static String seconds(double s) {
        return Math.abs(s - Math.round(s)) < 1e-9 ? String.valueOf(Math.round(s)) : String.format(java.util.Locale.ROOT, "%.1f", s);
    }

    /** A change as the tooltip writes it: the flat amount, then the percentage. */
    public static String changeText(double flat, double percent) {
        StringBuilder v = new StringBuilder();
        if (flat != 0) v.append(signed(flat, false));
        if (percent != 0) v.append(flat != 0 ? " " : "").append(signed(percent, true));
        return v.toString();
    }

    /** "+14%", "-30%", "+60", "+1.5": a sign always, no trailing zeros. */
    static String signed(double v, boolean percent) {
        String n = Math.abs(v - Math.rint(v)) < 1e-9 ? String.valueOf((long) Math.rint(v)) : String.format(Locale.ROOT, "%.1f", v);
        return (v > 0 ? "+" : "") + n + (percent ? "%" : "");
    }
}
