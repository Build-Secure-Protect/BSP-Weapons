package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.Curios;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Grounding Charm (D413, D414, D416, D418), the Cage Locket. Worn, it halves every time an EMP puts on its wearer
 * (the Disruption, the slow and shock, the jetpack and suit) and the share of energy they lose. It is worn in a Curios
 * charm slot where Curios is installed, and held in the off hand where it is not. It has thirty points: each pulse it
 * softens costs one, and at none it breaks; Unbreaking and Mending work on it as on anything that wears.
 */
public class GroundingCharmItem extends Item {
    public static final int POINTS = 30;
    /** What is left of a time or a share with the charm worn. */
    public static final double SHARE = 0.5;

    public GroundingCharmItem(Properties properties) {
        super(properties.durability(POINTS));
    }

    /** The charm a living thing wears where it counts, the stack itself, or the empty stack: a Curios slot with Curios, the off hand without. */
    public static ItemStack on(LivingEntity wearer) {
        if (Curios.isLoaded()) {
            for (ItemStack stack : Curios.worn(wearer)) if (stack.getItem() instanceof GroundingCharmItem) return stack;
            return ItemStack.EMPTY;
        }
        ItemStack held = wearer.getOffhandItem();
        return held.getItem() instanceof GroundingCharmItem ? held : ItemStack.EMPTY;
    }

    /** A time in ticks as the charm leaves it: half, and never less than one tick of a time that was any. */
    public static int halved(int ticks) {
        return ticks <= 0 ? 0 : Math.max(1, (int) Math.round(ticks * SHARE));
    }

    /** One pulse softened: a point of wear, and at none the charm breaks with the sound of a thing breaking. */
    public static void wear(LivingEntity wearer, ItemStack charm) {
        if (charm.isEmpty() || !(charm.getItem() instanceof GroundingCharmItem) || wearer.level().isClientSide) return;
        charm.hurtAndBreak(1, wearer, w -> w.level().playSound(null, w.getX(), w.getY(), w.getZ(), SoundEvents.ITEM_BREAK, w.getSoundSource(), 0.8f, 1.2f));
    }

    @Override
    public int getEnchantmentValue() {
        return 10;
    }

    /** It is worn, not put on as armour: nothing equips it by a right click. */
    @Nullable
    @Override
    public EquipmentSlot getEquipmentSlot(ItemStack stack) {
        return null;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".grounding_charm").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(Curios.isLoaded() ? "tooltip." + BspWeapons.MODID + ".grounding_charm_slot" : "tooltip." + BspWeapons.MODID + ".grounding_charm_hand").withStyle(ChatFormatting.DARK_GRAY));
    }
}
