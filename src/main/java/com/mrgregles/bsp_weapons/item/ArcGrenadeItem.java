package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

/** The Arc Grenade (D449 to D463): an EMP thrown by hand as every {@link GrenadeItem} is. */
public class ArcGrenadeItem extends GrenadeItem {
    public ArcGrenadeItem(Properties properties) {
        super(properties, "bsp_weapons:grenade_ready_at");
    }

    @Override
    public ThrownGrenade thrownBy(Level level, Player player) {
        return new ArcGrenadeEntity(level, player);
    }

    @Override
    protected void describe(ItemStack stack, List<Component> lines) {
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".arc_grenade_burst", ThrownGrenade.FUSE_TICKS / 20, (int) ArcGrenadeEntity.BURST).withStyle(ChatFormatting.GRAY));
    }
}
