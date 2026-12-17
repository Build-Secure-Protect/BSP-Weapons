package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

/**
 * An Engram that lets the Weapon Fabricator make one thing rather than naming a weapon class (D477): it sits in the Fabricator's
 * catalyst slot while that job runs and is never used up. Which job it opens is the fabricating recipe's {@code engram}; the item
 * itself only names what it makes, for its tooltip. It does not fit the Assembler.
 */
public class FabricatorEngramItem extends Item {
    private final String makes;

    /** {@code makes} is the item id of what the job makes, for the tooltip. */
    public FabricatorEngramItem(String makes, Properties properties) {
        super(properties);
        this.makes = makes;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        Item made = ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(makes));
        Component name = made == null ? Component.literal(makes) : made.getDescription();
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".fabricator_engram", name).withStyle(ChatFormatting.GRAY));
    }
}
