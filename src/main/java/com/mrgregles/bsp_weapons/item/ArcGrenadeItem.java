package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.weapon.GrenadeThrow;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * The Arc Grenade (D449 to D463): held, the use button winds it up with the arm drawn back over the shoulder (D467), and letting
 * go throws it ({@link GrenadeThrow}). Changing items while winding throws nothing. While its thrower waits after a throw it
 * cannot be wound up at all.
 */
public class ArcGrenadeItem extends Item {
    /** Held this long, a wind-up is simply full: there is no cooking (D455). */
    public static final int USE_TICKS = 72000;

    public ArcGrenadeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (GrenadeThrow.waiting(player) || player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return USE_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }

    /** How it is thrown, and what it does: the fuse and the reach from the grenade's own figures. */
    @Override
    public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level level, java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip." + BspWeapons.MODID + ".arc_grenade_throw").withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip." + BspWeapons.MODID + ".arc_grenade_burst",
                com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity.FUSE_TICKS / 20, (int) com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity.BURST).withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip." + BspWeapons.MODID + ".arc_grenade_wait",
                com.mrgregles.bsp_weapons.weapon.GrenadeThrow.WAIT_TICKS / 20).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    /** Drawn by code, so its ball turns (D473); the client only. */
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.mrgregles.bsp_weapons.client.GrenadeItemRenderer.instance();
            }
        });
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (entity instanceof Player player) GrenadeThrow.release(player, stack, USE_TICKS - timeLeft);
    }
}
