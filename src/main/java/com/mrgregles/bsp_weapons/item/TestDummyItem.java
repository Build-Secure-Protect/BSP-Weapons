package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.dummy.TestDummyEntity;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Places a Test Dummy as an armour stand is placed: on the block used, facing the player, where there is room, where
 * that player may place blocks (D287) and while the chunk holds fewer than its limit (D305).
 */
public class TestDummyItem extends Item {
    public TestDummyItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".test_dummy").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** The Test Dummies standing in the chunk that holds {@code pos}. */
    public static int inChunk(ServerLevel level, BlockPos pos) {
        ChunkPos chunk = new ChunkPos(pos);
        AABB box = new AABB(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(), chunk.getMaxBlockX() + 1, level.getMaxBuildHeight(), chunk.getMaxBlockZ() + 1);
        return level.getEntitiesOfClass(TestDummyEntity.class, box, d -> d.chunkPosition().equals(chunk)).size();
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() == Direction.DOWN) return InteractionResult.FAIL;
        Level level = context.getLevel();
        BlockPos pos = new BlockPlaceContext(context).getClickedPos();
        ItemStack stack = context.getItemInHand();
        Vec3 at = Vec3.atBottomCenterOf(pos);
        AABB box = ModEntities.TEST_DUMMY.get().getDimensions().makeBoundingBox(at.x, at.y, at.z);
        if (!level.noCollision(null, box) || !level.getEntities(null, box).isEmpty()) return InteractionResult.FAIL;
        if (level instanceof ServerLevel sl) {
            Player player = context.getPlayer();
            if (player != null && (!player.mayUseItemAt(pos, context.getClickedFace(), stack) || !RegionGuard.blockPlaceAllowed(sl, pos, player))) return InteractionResult.FAIL;
            int limit = WeaponsConfig.DUMMIES_PER_CHUNK.get();
            if (inChunk(sl, pos) >= limit) {
                if (player != null) player.displayClientMessage(Component.translatable("message." + BspWeapons.MODID + ".dummy_limit", limit), true);
                return InteractionResult.FAIL;
            }
            TestDummyEntity dummy = ModEntities.TEST_DUMMY.get().create(sl);
            if (dummy == null) return InteractionResult.FAIL;
            float yaw = Mth.floor((Mth.wrapDegrees(context.getRotation() - 180f) + 22.5f) / 45f) * 45f; // towards the player, in eighths of a turn
            dummy.moveTo(at.x, at.y, at.z, yaw, 0f);
            dummy.yBodyRot = dummy.yBodyRotO = dummy.yHeadRot = dummy.yHeadRotO = yaw;
            sl.addFreshEntity(dummy);
            level.playSound(null, dummy.getX(), dummy.getY(), dummy.getZ(), SoundEvents.ARMOR_STAND_PLACE, SoundSource.BLOCKS, 0.75f, 0.8f);
            dummy.gameEvent(GameEvent.ENTITY_PLACE, player);
            stack.shrink(1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
