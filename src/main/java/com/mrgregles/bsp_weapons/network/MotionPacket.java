package com.mrgregles.bsp_weapons.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A weapon's move, as the server decides it (WP-14, D600): a shot fired, a reload begun, an overheat locked. Sent to its holder
 * and to every player who can see them, so each client draws the kick, the reload dip and the red pulse at the moment the server
 * acts, in first person and on other players (D602). Nothing in it is a rule: the shot, the reload and the lock are the server's.
 */
public record MotionPacket(int who, int hand, int move, int ticks) {
    /** The moves. */
    public static final int FIRE = 0, RELOAD = 1, LOCK = 2;
    /** Which hand holds the weapon: the main hand, the off hand, or neither (a weapon fired from no hand). */
    public static final int MAIN = 0, OFF = 1, NONE = 2;
    /** The longest a reload or a lock is told as lasting, in ticks: a minute, as {@code Firing.normalise} caps a reload. */
    public static final int MOST_TICKS = 20 * 60;
    /** Who is told: the holder, for their own first person, and everyone who can see them, for the moves on others. */
    public static final PacketDistributor<net.minecraft.world.entity.Entity> TO = PacketDistributor.TRACKING_ENTITY_AND_SELF;
    /** What a client does with it; the client supplies it, and it does nothing elsewhere. */
    public static Consumer<MotionPacket> SHOWN = p -> {
    };
    /** For a test: told of every move as it is sent. */
    public static Consumer<MotionPacket> SENT = p -> {
    };

    public MotionPacket {
        hand = hand < MAIN || hand > NONE ? NONE : hand;
        move = move < FIRE || move > LOCK ? FIRE : move;
        ticks = Math.max(0, Math.min(MOST_TICKS, ticks));
    }

    /** The hand that holds this very stack, or NONE. */
    public static int handOf(LivingEntity who, ItemStack stack) {
        if (who.getItemInHand(InteractionHand.MAIN_HAND) == stack) return MAIN;
        if (who.getItemInHand(InteractionHand.OFF_HAND) == stack) return OFF;
        return NONE;
    }

    /** Tells the holder and everyone who can see them of a move of the weapon they hold; on a client, nothing. */
    public static void send(LivingEntity who, ItemStack stack, int move, long ticks) {
        if (who == null || who.level().isClientSide) return;
        MotionPacket packet = new MotionPacket(who.getId(), handOf(who, stack), move, (int) Math.max(0, Math.min(MOST_TICKS, ticks)));
        WeaponsNetwork.CHANNEL.send(TO.with(() -> who), packet);
        SENT.accept(packet);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(who);
        buf.writeByte(hand);
        buf.writeByte(move);
        buf.writeVarInt(ticks);
    }

    public static MotionPacket decode(FriendlyByteBuf buf) {
        return new MotionPacket(buf.readVarInt(), buf.readByte(), buf.readByte(), buf.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> SHOWN.accept(this));
        ctx.get().setPacketHandled(true);
    }
}
