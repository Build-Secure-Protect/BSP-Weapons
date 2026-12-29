package com.mrgregles.bsp_weapons.turret;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeHooks;

/**
 * A block that is part of a turret, or that runs one. While the turret stands, a machine that breaks blocks and asks no player for
 * it finds the block as hard as bedrock: how hard a block is, is the one thing they all ask ({@code BlockStateBaseMixin}).
 */
public interface Guarded {
    /** Whether its turret stands. Asked on the server. */
    boolean guarded(BlockGetter level, BlockPos pos, BlockState state);

    /** A player's headway on it in a tick, by how hard the block itself is. */
    static float progress(BlockState state, Player player, BlockPos pos) {
        return player.getDigSpeed(state, pos) / state.getBlock().defaultDestroyTime() / (ForgeHooks.isCorrectToolForDrops(state, player) ? 30 : 100);
    }
}
