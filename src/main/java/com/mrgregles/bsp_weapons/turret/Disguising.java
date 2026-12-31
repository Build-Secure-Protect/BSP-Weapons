package com.mrgregles.bsp_weapons.turret;

import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;

/** A block that can wear another one's look (D864, D897): a space of a hidden turret base, or a Fold-out Alarm. Its block entity is {@link Disguised}, and the one that knows whose it is {@link Sided}. */
public interface Disguising {
    /** The block entity that says whose it is. */
    interface Sided {
        boolean mayUse(Player player);
    }

    /** On a client: whether what stands here is known to be of the viewer's side. The client supplies it. */
    final class Known {
        public static Predicate<BlockPos> TEST = main -> false;

        private Known() {
        }
    }

    /** Where the block entity is that says whose it is. */
    BlockPos main(BlockPos pos, BlockState state);

    /** Whether this face can wear anything. */
    boolean outer(BlockState state, Direction side);

    /** Whether this player is of its owner's side: the server asks its teams, a client goes by what the server told it. */
    static boolean ours(Level level, BlockPos pos, BlockState state, Player player) {
        if (!(state.getBlock() instanceof Disguising block)) return false;
        BlockPos main = block.main(pos, state);
        return level.isClientSide ? Known.TEST.test(main) : level.isLoaded(main) && level.getBlockEntity(main) instanceof Sided it && it.mayUse(player);
    }

    /** What this face passes for to {@code player}, or null when they see what it is: it has no disguise there, or it is their side's. */
    @Nullable
    static BlockState passesFor(BlockGetter level, BlockPos pos, Direction side, Player player) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof Disguising) || !(level.getBlockEntity(pos) instanceof Disguised it)) return null;
        BlockState as = it.disguise().face(side);
        return as == null || ours(player.level(), pos, state, player) ? null : as;
    }

    /** What it passes for as a whole, or null. */
    @Nullable
    static BlockState whole(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Disguised it ? it.disguise().whole() : null;
    }

    /** The state a block in the hand would disguise the clicked face as, or null when it is no block for that. */
    @Nullable
    static BlockState disguiseOf(Player player, InteractionHand hand, ItemStack held, BlockHitResult hit) {
        if (!(held.getItem() instanceof BlockItem item) || !Disguise.suits(item.getBlock().defaultBlockState())) return null;
        BlockState lying = item.getBlock().getStateForPlacement(new BlockPlaceContext(player, hand, held, hit));
        return lying != null && Disguise.suits(lying) ? lying : item.getBlock().defaultBlockState();
    }

    /** The dust of a fall is sent by its state alone, so it goes out as the disguise's. */
    static boolean landed(ServerLevel level, BlockPos pos, LivingEntity entity, int numberOfParticles) {
        BlockState as = whole(level, pos);
        if (as == null) return false;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, as), entity.getX(), entity.getY(), entity.getZ(), numberOfParticles, 0, 0, 0, 0.15);
        return true;
    }

    /** Sneaking with a block in the hand passes over a block's own use; disguising is let through, and the block's use asks whose it is. */
    static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!player.isSecondaryUseActive() || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof Disguising)) return;
        if (disguiseOf(player, event.getHand(), event.getItemStack(), event.getHitVec()) != null) event.setUseBlock(Event.Result.ALLOW);
    }
}
