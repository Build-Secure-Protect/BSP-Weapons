package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The Arc Grenade (D449 to D463): an EMP thrown by hand as every {@link GrenadeItem} is. */
public class ArcGrenadeItem extends GrenadeItem {
    public ArcGrenadeItem(Properties properties) {
        super(properties, "bsp_weapons:grenade_ready_at");
    }

    @Override
    public ThrownGrenade thrownBy(Level level, Player player) {
        return new ArcGrenadeEntity(level, player);
    }

    /** How it is thrown, and what it does: the fuse and the reach from the grenade's own figures. */
    @Override
    public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level level, java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip." + BspWeapons.MODID + ".arc_grenade_throw").withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip." + BspWeapons.MODID + ".arc_grenade_burst",
                com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity.FUSE_TICKS / 20, (int) com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity.BURST).withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip." + BspWeapons.MODID + ".arc_grenade_wait",
                com.mrgregles.bsp_weapons.weapon.GrenadeThrow.WAIT_TICKS / 20).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    /** Drawn by code, so its ball turns (D473); the client only. */
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.mrgregles.bsp_weapons.client.GrenadeItemRenderer.instance();
            }
        });
    }
}
