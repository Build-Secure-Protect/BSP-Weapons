package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.turret.TurretHubReach.Way;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/**
 * What a Hub's screen shows (D808), as the server says it: the console itself and a row for each of its turrets. Nothing in it is
 * a rule; every click is asked again on the server.
 *
 * @param fights whether one of its turrets shoots, or was hit a moment ago
 * @param quiet  whether its hum is turned off
 * @param reach  how far it reaches without cable, 0 for not at all
 * @param fitted a bit for each hollow that holds its upgrade
 */
public record TurretHubView(boolean works, boolean stopped, boolean fights, boolean quiet, int draw, int reach, int fitted, List<Row> rows) {
    /** What a turret does that the Hub does not have in reach; the others are {@link TurretAiBlockEntity}'s words. */
    public static final int OUT = 15;

    /**
     * One turret.
     *
     * @param ai     whether an AI block runs it
     * @param hit    whether it was hit a moment ago
     * @param health what it has left, of {@code whole}
     * @param charge its base's charge, in thousands of FE
     */
    public record Row(BlockPos base, Way way, int away, int doing, boolean ai, boolean held, boolean marked, boolean hit, String name, int health, int whole, int rounds, int charge, ItemStack turret) {
        public boolean out() {
            return doing == OUT;
        }

        public boolean wreck() {
            return doing == TurretAiBlockEntity.WRECKED;
        }
    }

    public boolean has(int slot) {
        return (fitted >> slot & 1) != 0;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeByte((works ? 1 : 0) | (stopped ? 2 : 0) | (fights ? 4 : 0) | (quiet ? 8 : 0));
        buf.writeVarInt(draw);
        buf.writeVarInt(reach);
        buf.writeByte(fitted);
        buf.writeCollection(rows, (b, r) -> {
            b.writeBlockPos(r.base);
            b.writeEnum(r.way);
            b.writeVarInt(r.away);
            b.writeByte(r.doing);
            b.writeByte((r.ai ? 1 : 0) | (r.held ? 2 : 0) | (r.marked ? 4 : 0) | (r.hit ? 8 : 0));
            b.writeUtf(r.name);
            b.writeVarInt(r.health);
            b.writeVarInt(r.whole);
            b.writeVarInt(r.rounds);
            b.writeVarInt(r.charge);
            b.writeItem(r.turret);
        });
    }

    public static TurretHubView read(FriendlyByteBuf buf) {
        int is = buf.readByte();
        return new TurretHubView((is & 1) != 0, (is & 2) != 0, (is & 4) != 0, (is & 8) != 0, buf.readVarInt(), buf.readVarInt(), buf.readByte(), buf.readList(b -> {
            BlockPos base = b.readBlockPos();
            Way way = b.readEnum(Way.class);
            int away = b.readVarInt(), doing = b.readByte(), on = b.readByte();
            return new Row(base, way, away, doing, (on & 1) != 0, (on & 2) != 0, (on & 4) != 0, (on & 8) != 0, b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readItem());
        }));
    }
}
