package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.ForgeRegistry;

import javax.annotation.Nullable;

/** The AI block's screen has no slots: it carries the orders as the server last told them, what the turret does and at whom. */
public class TurretAiMenu extends AbstractContainerMenu {
    @Nullable
    private final TurretAiBlockEntity blockEntity;
    private final BlockPos pos;
    private final ContainerLevelAccess access;
    private final ContainerData data;
    private final String owner;
    private TurretOrders shown;
    /** The Hub it was opened at, or null at the block itself; on a client only where that Hub stands. */
    @Nullable
    private final TurretHubBlockEntity hub;
    @Nullable
    private final BlockPos hubPos;

    public static void write(FriendlyByteBuf buf, TurretAiBlockEntity be, @Nullable TurretHubBlockEntity hub) {
        buf.writeNullable(hub == null ? null : hub.getBlockPos(), FriendlyByteBuf::writeBlockPos);
        buf.writeBlockPos(be.getBlockPos());
        buf.writeUtf(be.ownerName());
        buf.writeNbt(be.orders().save());
    }

    /** On a client, from the server's word. */
    public TurretAiMenu(int windowId, Inventory inventory, FriendlyByteBuf buf) {
        super(ModBlocks.TURRET_AI_MENU.get(), windowId);
        hub = null;
        hubPos = buf.readNullable(FriendlyByteBuf::readBlockPos);
        pos = buf.readBlockPos();
        owner = buf.readUtf();
        CompoundTag tag = buf.readNbt();
        shown = TurretOrders.load(tag == null ? new CompoundTag() : tag);
        blockEntity = null;
        access = ContainerLevelAccess.NULL;
        addDataSlots(data = new SimpleContainerData(4));
    }

    public TurretAiMenu(int windowId, Inventory inventory, TurretAiBlockEntity be) {
        this(windowId, inventory, be, null);
    }

    public TurretAiMenu(int windowId, Inventory inventory, TurretAiBlockEntity be, @Nullable TurretHubBlockEntity hub) {
        super(ModBlocks.TURRET_AI_MENU.get(), windowId);
        this.hub = hub;
        hubPos = hub == null ? null : hub.getBlockPos();
        blockEntity = be;
        pos = be.getBlockPos();
        owner = be.ownerName();
        shown = be.orders();
        access = be.getLevel() == null ? ContainerLevelAccess.NULL : ContainerLevelAccess.create(be.getLevel(), pos);
        addDataSlots(data = new ContainerData() {
            @Override
            public int get(int i) {
                if (i == 0) return be.doing();
                if (i == 1) {
                    LivingEntity target = be.target();
                    return target == null ? 0 : (((ForgeRegistry<EntityType<?>>) ForgeRegistries.ENTITY_TYPES).getID(target.getType()) + 1) & 0xFFFF;
                }
                if (i == 3) return be.wireless() ? 1 : 0;
                TurretBaseBlockEntity base = be.base();
                if (base == null) return 0;
                BlockPos d = base.getBlockPos().subtract(pos);
                return 1 << 12 | (d.getX() + 8 & 15) << 8 | (d.getY() + 8 & 15) << 4 | d.getZ() + 8 & 15;
            }

            @Override
            public void set(int i, int value) {
                // the server's own, written by nobody
            }

            @Override
            public int getCount() {
                return 4;
            }
        });
    }

    /** The block it is of; null on a client. */
    @Nullable
    public TurretAiBlockEntity blockEntity() {
        return blockEntity;
    }

    /** The Hub it was opened at; null on a client. */
    @Nullable
    public TurretHubBlockEntity hub() {
        return hub;
    }

    /** Where the Hub stands it was opened at, or null at the block itself. */
    @Nullable
    public BlockPos hubPos() {
        return hubPos;
    }

    /** Whether the block has its Wireless Upgrade. */
    public boolean wireless() {
        return data.get(3) == 1;
    }

    public BlockPos pos() {
        return pos;
    }

    public String owner() {
        return owner;
    }

    public TurretOrders orders() {
        return blockEntity != null ? blockEntity.orders() : shown;
    }

    /** On a client: the server's word on the orders. */
    public void told(TurretOrders orders) {
        shown = orders;
    }

    /** One of {@link TurretAiBlockEntity}'s words. */
    public int doing() {
        return data.get(0);
    }

    @Nullable
    public EntityType<?> target() {
        int id = data.get(1) & 0xFFFF;
        return id == 0 ? null : ((ForgeRegistry<EntityType<?>>) ForgeRegistries.ENTITY_TYPES).getValue(id - 1);
    }

    /** Where the base stands that it runs, or null. */
    @Nullable
    public BlockPos base() {
        int d = data.get(2);
        return d == 0 ? null : pos.offset((d >> 8 & 15) - 8, (d >> 4 & 15) - 8, (d & 15) - 8);
    }

    /** Closed the moment its player may no longer use it: at a Hub, when the Hub no longer has the turret. */
    @Override
    public boolean stillValid(Player player) {
        if (hub != null) return blockEntity.runs() != null && TurretHubMenu.at(hub, player) && hub.trays(player, blockEntity.runs()) == blockEntity;
        return blockEntity == null || !blockEntity.isRemoved() && stillValid(access, player, ModBlocks.TURRET_AI.get()) && blockEntity.mayUse(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
