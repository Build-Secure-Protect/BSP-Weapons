package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** An Engram that names a turret (D728): what turret to build, never used up. It names no weapon class, so the Weapon Assembler does not take it. */
public class TurretEngramItem extends Item {
    private final ResourceLocation turret;

    public TurretEngramItem(ResourceLocation turret, Properties properties) {
        super(properties);
        this.turret = turret;
    }

    /** The turret pattern it names. */
    public ResourceLocation turret() {
        return turret;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".turret_engram").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".turret_engram_more").withStyle(ChatFormatting.DARK_GRAY));
    }
}
