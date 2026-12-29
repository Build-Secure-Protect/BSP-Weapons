package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.network.TurretHubViewPacket;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** The Hub's screen has no slots: it carries what the server last said of the console and its turrets, told again as it changes, and the Hub's charge. */
public class TurretHubMenu extends AbstractContainerMenu {
    /** Ticks between two looks at what has changed by itself; an order shows at once. */
    private static final int EVERY = 10;
    @Nullable
    private final TurretHubBlockEntity hub;
    private final BlockPos pos;
    private final ContainerData data;
    private TurretHubView view;
    private byte[] sent = {};
    private int wait, told;
    @Nullable
    private ServerPlayer viewer;

    /** On a client, from the server's word. */
    public TurretHubMenu(int windowId, Inventory inventory, FriendlyByteBuf buf) {
        super(ModBlocks.TURRET_HUB_MENU.get(), windowId);
        hub = null;
        pos = buf.readBlockPos();
        view = TurretHubView.read(buf);
        addDataSlots(data = new SimpleContainerData(4));
    }

    public TurretHubMenu(int windowId, TurretHubBlockEntity be) {
        super(ModBlocks.TURRET_HUB_MENU.get(), windowId);
        hub = be;
        pos = be.getBlockPos();
        view = be.view((ServerLevel) be.getLevel());
        addDataSlots(data = new ContainerData() {
            @Override
            public int get(int i) {
                int v = i < 2 ? be.energy().getEnergyStored() : be.energy().getMaxEnergyStored();
                return (i % 2 == 0 ? v : v >>> 16) & 0xFFFF;
            }

            @Override
            public void set(int i, int value) {
                // the server's store is written by the Hub, never by a client
            }

            @Override
            public int getCount() {
                return 4;
            }
        });
    }

    /** The Hub it is of; null on a client. */
    @Nullable
    public TurretHubBlockEntity hub() {
        return hub;
    }

    public BlockPos pos() {
        return pos;
    }

    public TurretHubView view() {
        return view;
    }

    /** On a client: the server's word. */
    public void shown(TurretHubView now) {
        view = now;
    }

    public int energyStored() {
        return data.get(0) & 0xFFFF | (data.get(1) & 0xFFFF) << 16;
    }

    public int energyCapacity() {
        return data.get(2) & 0xFFFF | (data.get(3) & 0xFFFF) << 16;
    }

    /** Sends the view to whoever looks at it, if it is another than they have. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (hub == null || viewer == null || --wait > 0 && told == hub.told()) return;
        wait = EVERY;
        told = hub.told();
        view = hub.view(viewer.serverLevel());
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        view.write(buf);
        byte[] now = new byte[buf.readableBytes()];
        buf.readBytes(now);
        buf.release();
        if (Arrays.equals(now, sent)) return;
        sent = now;
        TurretHubViewPacket.send(viewer, containerId, view);
    }

    void by(ServerPlayer player) {
        viewer = player;
    }

    /** Whether a player is at the Hub and may use it; its AI trays ask the same. */
    static boolean at(TurretHubBlockEntity hub, Player player) {
        return hub.getLevel() != null && !hub.isRemoved() && stillValid(ContainerLevelAccess.create(hub.getLevel(), hub.getBlockPos()), player, ModBlocks.TURRET_HUB.get()) && hub.mayUse(player);
    }

    /** Closed the moment its player may no longer use it. */
    @Override
    public boolean stillValid(Player player) {
        return hub == null || at(hub, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
