package com.mrgregles.bsp_weapons.alarm;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/**
 * What an alarm's screen shows that no client knows by itself, told to whoever has it open: the turrets it goes off for, what set it
 * off, its charge and how long it is still silenced, in seconds. {@code more}: turrets beyond the eight shown.
 */
public record AlarmView(List<Row> rows, int more, Cause cause, String by, boolean redstone, boolean works, boolean stopped, boolean covered, boolean wireless, int charge, int capacity, int silenced) {
    /** What set it off last: nothing, a turret that found someone, one that was hit, a hidden one that opens, redstone at its back, or its own test. */
    public enum Cause {
        NONE, SEES, HIT, OPENS, REDSTONE, TEST;
    }

    /** A turret it is joined to: as it was built, its name or nothing, and whether it is what keeps the alarm going. */
    public record Row(ItemStack turret, String name, boolean hot) {
    }

    /** How many turrets its screen has room for. */
    public static final int ROWS = 8;

    public void write(FriendlyByteBuf buf) {
        buf.writeCollection(rows, (b, r) -> {
            b.writeItem(r.turret);
            b.writeUtf(r.name);
            b.writeBoolean(r.hot);
        });
        buf.writeVarInt(more);
        buf.writeEnum(cause);
        buf.writeUtf(by);
        buf.writeByte((redstone ? 1 : 0) | (works ? 2 : 0) | (stopped ? 4 : 0) | (covered ? 8 : 0) | (wireless ? 16 : 0));
        buf.writeVarInt(charge);
        buf.writeVarInt(capacity);
        buf.writeVarInt(silenced);
    }

    public static AlarmView read(FriendlyByteBuf buf) {
        List<Row> rows = buf.readCollection(ArrayList::new, b -> new Row(b.readItem(), b.readUtf(), b.readBoolean()));
        int more = buf.readVarInt();
        Cause cause = buf.readEnum(Cause.class);
        String by = buf.readUtf();
        int is = buf.readByte();
        return new AlarmView(rows, more, cause, by, (is & 1) != 0, (is & 2) != 0, (is & 4) != 0, (is & 8) != 0, (is & 16) != 0, buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }
}
