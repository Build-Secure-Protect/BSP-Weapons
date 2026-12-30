package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The Turret Wrench (D775, D783 to D788): a right-click on a turret or its base turns it a quarter, picks it up or repairs it by an
 * ingot, as its mode says; the wheel changes the mode while sneaking. It never wears out, and works for the turret's own side only.
 */
public class TurretWrenchItem extends Item {
    public enum Mode {
        TURN(0x9FD8EC), PICK_UP(0xFFB65C), REPAIR(0xB4DA90);

        public final int colour;

        Mode(int colour) {
            this.colour = colour;
        }

        public Component title() {
            return Component.translatable("gui." + BspWeapons.MODID + ".turret_wrench.mode." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static final String MODE = "Mode";
    /** Ticks from a click until the wrench lands on the turret, and the whole of the Tap (D791). */
    public static final int LANDS = 5, TAP = 10;
    /** On a client: this player has just used it. The client supplies it. */
    public static Runnable USED = () -> {
    };

    public TurretWrenchItem(Properties properties) {
        super(properties);
    }

    public static Mode modeOf(ItemStack stack) {
        int n = stack.getTag() == null ? 0 : stack.getTag().getInt(MODE);
        return Mode.values()[Mth.clamp(n, 0, Mode.values().length - 1)];
    }

    public static void setMode(ItemStack stack, Mode mode) {
        stack.getOrCreateTag().putInt(MODE, mode.ordinal());
    }

    /** The wrench this player holds, the main hand's first, or an empty stack. */
    public static ItemStack held(Player player) {
        for (InteractionHand hand : InteractionHand.values()) if (player.getItemInHand(hand).getItem() instanceof TurretWrenchItem) return player.getItemInHand(hand);
        return ItemStack.EMPTY;
    }

    /** One mode on, or back, for a sneaking player with a wrench in hand. */
    public static void step(ServerPlayer player, boolean back) {
        ItemStack wrench = held(player);
        if (wrench.isEmpty() || !player.isShiftKeyDown() || player.isSpectator()) return;
        setMode(wrench, Mode.values()[Math.floorMod(modeOf(wrench).ordinal() + (back ? -1 : 1), Mode.values().length)]);
    }

    /** Before the block's own use, which would open the base's screen or take the turret's controls; sneaking or not. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        Player player = ctx.getPlayer();
        TurretBaseBlockEntity base = TurretBaseBlockEntity.of(ctx.getLevel(), ctx.getClickedPos());
        if (player == null || base == null) return InteractionResult.PASS;
        // to anyone else a shut hidden base is the block it looks like, which a wrench does nothing to
        if (base instanceof HiddenBaseBlockEntity hidden && hidden.shut() && !(ctx.getLevel().isClientSide ? HiddenBaseBlock.KNOWN.test(base.getBlockPos()) : base.mayUse(player))) return InteractionResult.PASS;
        if (ctx.getLevel().isClientSide) {
            if (!player.getCooldowns().isOnCooldown(this)) USED.run();
            return InteractionResult.SUCCESS;
        }
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResult.CONSUME; // a button held down
        Mode mode = modeOf(stack);
        player.getCooldowns().addCooldown(this, mode == Mode.PICK_UP ? 20 : 10);
        Component said = base.wrench(mode, player);
        if (said != null) player.displayClientMessage(said, true);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos, Player player) {
        return false;
    }

    /** A change of mode is no other item: the hand does not dip for it. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || from.getItem() != to.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        String at = "tooltip." + BspWeapons.MODID + ".turret_wrench.";
        Mode mode = modeOf(stack);
        lines.add(Component.translatable(at + "mode", mode.title().copy().withStyle(s -> s.withColor(mode.colour))).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(at + "use").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable(at + "wheel").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Drawn by code: its worm wheel turns, and the Tap raises it (D791); the client only. */
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.mrgregles.bsp_weapons.client.TurretItemRenderer.instance();
            }

            @Override
            public boolean applyForgeHandTransform(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.player.LocalPlayer player, net.minecraft.world.entity.HumanoidArm arm, ItemStack stack, float partial, float equip, float swing) {
                return com.mrgregles.bsp_weapons.client.WrenchMotion.apply(pose, arm);
            }
        });
    }
}
