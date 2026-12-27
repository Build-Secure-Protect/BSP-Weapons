package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Locale;

/**
 * The Plasma Grenade (D667 to D692), thrown as every {@link GrenadeItem} is and made at the Weapon Fabricator from Wave Plasma. One made from a Power Cell stamped with
 * Damage carries that level (D670), a twentieth more burst damage for each (D681), and stacks only with grenades of its own level;
 * a plain one has no tag at all, so plain ones stack whatever they were made from. The level in the tag is held to 0 to
 * {@link #MAX_POWER} each time it is read, and the damage is worked out from it here, never stored.
 */
public class PlasmaGrenadeItem extends GrenadeItem {
    /** The tag a stronger grenade's level is under. */
    public static final String POWER = "PlasmaDamage";
    public static final int MAX_POWER = 10;
    /** D680: the damage at the burst's centre of a plain grenade; D681: the share of it each level adds. */
    public static final double DAMAGE = 6, SHARE_PER_LEVEL = 0.05;

    public PlasmaGrenadeItem(Properties properties) {
        super(properties, "bsp_weapons:plasma_grenade_ready_at");
    }

    @Override
    public ThrownGrenade thrownBy(Level level, Player player) {
        return new PlasmaGrenadeEntity(level, player);
    }

    /** The grenade's Damage level, 0 for a plain one and for anything else. */
    public static int powerOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null || !(stack.getItem() instanceof PlasmaGrenadeItem) ? 0 : Mth.clamp(tag.getInt(POWER), 0, MAX_POWER);
    }

    /** Gives a stack of grenades this level, held to 0 to {@link #MAX_POWER}; 0 leaves no tag behind, so it stacks with every plain one. */
    public static void setPower(ItemStack stack, int level) {
        if (!(stack.getItem() instanceof PlasmaGrenadeItem)) return;
        if (level <= 0) stack.removeTagKey(POWER);
        else stack.getOrCreateTag().putInt(POWER, Math.min(level, MAX_POWER));
    }

    /** The damage at the centre of the burst of a grenade of this level. */
    public static double burstDamage(int level) {
        return DAMAGE * (1 + SHARE_PER_LEVEL * Mth.clamp(level, 0, MAX_POWER));
    }

    /** Its fuse and reach; the damage of a grenade of this one's level and how long the plasma lies; and a stronger grenade says so, since two that differ only in this do not stack. */
    @Override
    protected void describe(ItemStack stack, List<Component> lines) {
        int power = powerOf(stack);
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".plasma_grenade_burst", ThrownGrenade.FUSE_TICKS / 20, (int) PlasmaGrenadeEntity.BURST).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".plasma_grenade_damage", figure(burstDamage(power)), PlasmaPoolEntity.LASTS / 20).withStyle(ChatFormatting.GRAY));
        if (power > 0) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".plasma_grenade_power", power, (int) Math.round(power * SHARE_PER_LEVEL * 100)).withStyle(ChatFormatting.AQUA));
    }

    /** 6, 6.3, 9: a tenth only where there is one. */
    private static String figure(double damage) {
        String s = String.format(Locale.ROOT, "%.1f", damage);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }
}
