package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

/** Any space of a hidden base but its main one: it keeps its own disguise and nothing else. */
public class HiddenBaseCell extends MachinePartBlockEntity implements Disguised {
    private final Disguise disguise = new Disguise(this);

    public HiddenBaseCell(BlockPos pos, BlockState state) {
        super(ModBlocks.HIDDEN_BASE_CELL.get(), pos, state);
    }

    @Override
    public Disguise disguise() {
        return disguise;
    }

    /** Pipes and cables reach the base by any of its spaces, but not through the doors. */
    @Override
    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, @javax.annotation.Nullable net.minecraft.core.Direction side) {
        HiddenBaseBlockEntity base = level == null || isRemoved() || side == getBlockState().getValue(HiddenBaseBlock.FACING)
                || !level.isLoaded(((HiddenBaseBlock) getBlockState().getBlock()).main(worldPosition, getBlockState())) ? null : HiddenBaseBlock.of(level, worldPosition);
        return base == null ? super.getCapability(cap, side) : base.getCapability(cap, side);
    }

    @Override
    public ModelData getModelData() {
        return disguise.model();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        disguise.save(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        disguise.load(tag);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
