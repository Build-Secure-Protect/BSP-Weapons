package com.mrgregles.bsp_weapons.alarm;

import com.mrgregles.bsp_weapons.network.AlarmViewPacket;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** An alarm's screen has no slots: it carries what the server last said of the alarm, told again as it changes. */
public class AlarmMenu extends AbstractContainerMenu {
    /** Ticks between two looks at what has changed by itself; an order shows at once. */
    private static final int EVERY = 5;
    @Nullable
    private final AlarmBlockEntity alarm;
    private final BlockPos pos;
    @Nullable
    private final ServerPlayer viewer;
    private AlarmView view;
    private byte[] sent = {};
    private int wait;

    /** On a client, from the server's word. */
    public AlarmMenu(int windowId, Inventory inventory, FriendlyByteBuf buf) {
        super(ModBlocks.ALARM_MENU.get(), windowId);
        alarm = null;
        viewer = null;
        pos = buf.readBlockPos();
        view = AlarmView.read(buf);
    }

    public AlarmMenu(int windowId, AlarmBlockEntity be, @Nullable ServerPlayer viewer) {
        super(ModBlocks.ALARM_MENU.get(), windowId);
        alarm = be;
        this.viewer = viewer;
        pos = be.getBlockPos();
        view = be.view();
    }

    public BlockPos pos() {
        return pos;
    }

    /** The alarm it is of; null on a client. */
    @Nullable
    public AlarmBlockEntity alarm() {
        return alarm;
    }

    public AlarmView view() {
        return view;
    }

    /** On a client: the server's word. */
    public void shown(AlarmView now) {
        view = now;
    }

    /** An order was carried out: what it changed is told with the next look, this tick. */
    void ordered() {
        wait = 0;
    }

    /** Sends the view to whoever looks at it, if it is another than they have. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (alarm == null || viewer == null || --wait > 0) return;
        wait = EVERY;
        view = alarm.view();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        view.write(buf);
        byte[] now = new byte[buf.readableBytes()];
        buf.readBytes(now);
        buf.release();
        if (Arrays.equals(now, sent)) return;
        sent = now;
        AlarmViewPacket.send(viewer, containerId, view);
    }

    /** Closed the moment its player may no longer use it, or it is gone. */
    @Override
    public boolean stillValid(Player player) {
        return alarm == null || !alarm.isRemoved() && player.level() == alarm.getLevel() && alarm.mayUse(player) && player.distanceToSqr(pos.getCenter()) <= 64;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
