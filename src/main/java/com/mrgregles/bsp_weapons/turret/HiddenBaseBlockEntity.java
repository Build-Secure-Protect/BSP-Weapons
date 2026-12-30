package com.mrgregles.bsp_weapons.turret;

import java.util.UUID;

import javax.annotation.Nullable;

import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

/** The main space of a hidden turret base: whose it is, which way its turret points at rest, and its own disguise. */
public class HiddenBaseBlockEntity extends BlockEntity implements Disguised {
    private final Disguise disguise = new Disguise(this);
    /** Whoever placed it; null for one no player placed, which anyone may use. */
    @Nullable
    private UUID owner;
    private String ownerName = "";
    /** The turret's front, in quarter turns as {@link TurretMount} counts them. */
    private int turn;

    public HiddenBaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.HIDDEN_BASE_ENTITY.get(), pos, state);
    }

    @Override
    public Disguise disguise() {
        return disguise;
    }

    public TurretMount mount() {
        return TurretMount.of(getBlockState().getValue(HiddenBaseBlock.FACING), turn);
    }

    /** Told as it is placed: whose it is, and how it lies. */
    void placed(@Nullable Player by, TurretMount mount) {
        turn = mount.turn();
        if (by != null) {
            owner = by.getUUID();
            ownerName = by.getGameProfile().getName();
        }
        setChanged();
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    /** Whether this player is of its side, by the Turret Base's rule (D751). Asked on the server. */
    public boolean mayUse(Player player) {
        return TurretBaseBlockEntity.ofSide(owner, player);
    }

    @Override
    public ModelData getModelData() {
        return disguise.model();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.putByte("Turn", (byte) turn);
        disguise.save(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        turn = tag.getByte("Turn") & 3;
        disguise.load(tag);
    }

    /** What clients get: how it looks. Whose it is, nobody is told but by asking for themselves (D869). */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putByte("Turn", (byte) turn);
        disguise.save(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
