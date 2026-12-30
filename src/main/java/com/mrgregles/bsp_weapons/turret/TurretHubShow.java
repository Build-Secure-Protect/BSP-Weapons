package com.mrgregles.bsp_weapons.turret;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * What the pictures and the levers of a Hub show to one who stands near it (D853, D854). Who fires from it and how often is seen by
 * anyone who looks; its turrets are told only to those who may use the Hub, and the others see pictures that say nothing.
 *
 * @param gunner the entity id of whoever fires from it, or -1
 * @param shots  goes up with each shot they fire, and starts again after 255
 * @param volley whether the marked turrets fire along
 * @param marks  its turrets, or null for one who may not use it
 */
public record TurretHubShow(int gunner, int shots, boolean volley, @Nullable List<Mark> marks) {
    public static final TurretHubShow NOTHING = new TurretHubShow(-1, 0, false, null);
    private static final int MOST = 64;

    /**
     * One turret on the pictures.
     *
     * @param base   where its base stands
     * @param turn   which way it points, in 256ths of a circle from the south, as a player's yaw goes
     * @param health what it has left, in hundredths; 0 for a wreck
     * @param supply its rounds or its charge, in hundredths
     * @param rounds whether it fires rounds
     * @param out    whether the Hub does not have it in reach; nothing else is then known of it
     * @param foe    where what it shoots at stands, or null
     */
    public record Mark(BlockPos base, int turn, int health, int supply, boolean rounds, boolean out, @Nullable BlockPos foe) {
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(gunner + 1);
        buf.writeByte(shots);
        buf.writeByte((volley ? 1 : 0) | (marks != null ? 2 : 0));
        if (marks != null) buf.writeCollection(marks, (b, m) -> {
            b.writeBlockPos(m.base);
            b.writeByte(m.turn);
            b.writeByte(m.health);
            b.writeByte(m.supply);
            b.writeByte((m.rounds ? 1 : 0) | (m.out ? 2 : 0));
            b.writeNullable(m.foe, FriendlyByteBuf::writeBlockPos);
        });
    }

    public static TurretHubShow read(FriendlyByteBuf buf) {
        int gunner = buf.readVarInt() - 1, shots = buf.readUnsignedByte(), is = buf.readByte();
        List<Mark> marks = null;
        if ((is & 2) != 0) marks = List.copyOf(buf.<Mark, List<Mark>>readCollection(FriendlyByteBuf.limitValue(ArrayList::new, MOST), b -> {
            BlockPos base = b.readBlockPos();
            int turn = b.readUnsignedByte(), health = Math.min(100, b.readUnsignedByte()), supply = Math.min(100, b.readUnsignedByte()), of = b.readByte();
            return new Mark(base, turn, health, supply, (of & 1) != 0, (of & 2) != 0, b.readNullable(FriendlyByteBuf::readBlockPos));
        }));
        return new TurretHubShow(gunner, shots, (is & 1) != 0, marks);
    }
}
