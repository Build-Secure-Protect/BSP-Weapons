package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.turret.SiegeTurretBlock;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;

/** A finished Siege turret, folded up (D906): one to a slot, it slows whoever carries it ({@link SiegeWeight}), and used on a floor it is set down whole. */
public class SiegeTurretItem extends TurretItem {
    public SiegeTurretItem(ResourceLocation pattern, Properties properties) {
        super(pattern, properties);
    }

    /** In a shulker box or a bundle it would weigh its carrier down no more (D906). */
    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public InteractionResult useOn(UseOnContext on) {
        Player player = on.getPlayer();
        if (player == null || !player.mayBuild()) return InteractionResult.PASS;
        if (on.getLevel().isClientSide) return InteractionResult.SUCCESS;
        BlockPlaceContext ctx = new BlockPlaceContext(on);
        ItemStack held = on.getItemInHand();
        Component why = SiegeTurretBlock.place(ctx, held);
        if (why != null) {
            if (player instanceof ServerPlayer) player.displayClientMessage(why, true);
            return InteractionResult.FAIL;
        }
        on.getLevel().playSound(null, ctx.getClickedPos(), SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1, 0.7f);
        return InteractionResult.CONSUME;
    }
}
