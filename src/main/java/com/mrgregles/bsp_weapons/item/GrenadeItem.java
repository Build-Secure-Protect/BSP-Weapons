package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.weapon.GrenadeThrow;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * A grenade in the hand (D449 to D463): held, the use button winds it up with the arm drawn back over the shoulder (D467), and
 * letting go throws it ({@link GrenadeThrow}). Changing items while winding throws nothing. While its thrower waits after a throw
 * of the same kind it cannot be wound up at all; each kind has a wait of its own (D677).
 */
public abstract class GrenadeItem extends Item {
    /** Held this long, a wind-up is simply full: there is no cooking (D455). */
    public static final int USE_TICKS = 72000;
    private final String readyAt;

    /** {@code readyAt} is what this kind's wait is kept under in its thrower's saved data. */
    protected GrenadeItem(Properties properties, String readyAt) {
        super(properties);
        this.readyAt = readyAt;
    }

    /** In the player's own saved data: the game time their next grenade of this kind may be thrown. */
    public String readyAt() {
        return readyAt;
    }

    /** The grenade that leaves the hand, this player's, not yet in the world. */
    public abstract ThrownGrenade thrownBy(Level level, Player player);

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (GrenadeThrow.waiting(player, this) || player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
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

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (entity instanceof Player player) GrenadeThrow.release(player, stack, USE_TICKS - timeLeft);
    }

    /** Drawn by code, so its ball or its plasma turns (D473, D686); the client only. */
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.mrgregles.bsp_weapons.client.GrenadeItemRenderer.instance();
            }
        });
    }
}
