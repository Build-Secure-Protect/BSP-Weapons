package com.mrgregles.bsp_weapons.warden;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** A Damping Ring (D410, D425): the first, second or third upgrade of a Faraday Warden, each fitting only its own slot. */
public class DampingRingItem extends Item {
    private final int tier;

    public DampingRingItem(int tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public int tier() {
        return tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".damping_ring", Warding.seconds(tier)).withStyle(ChatFormatting.GRAY));
        if (tier > 1) lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".damping_ring_needs").withStyle(ChatFormatting.DARK_GRAY));
    }
}
