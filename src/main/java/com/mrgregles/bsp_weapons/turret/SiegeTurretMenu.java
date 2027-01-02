package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

/** WP-21d, a Siege turret's screen, the Gun Deck (D916): its shells, its charge, how it stands and what it is doing. */
public class SiegeTurretMenu extends TurretBaseMenu {
    public static final int SHELLS_X = 7, SHELLS_Y = 126;
    private static final int LOCKED = 1, MANNED = 2, AI = 4, HELD = 8, HUNTING = 16;
    private final SiegeTurretBlockEntity siege;

    /** On a client; one that does not have the turret gets a menu that {@link #stillValid} closes. */
    public SiegeTurretMenu(int windowId, Inventory inventory, BlockPos pos) {
        this(windowId, inventory, inventory.player.level().getBlockEntity(pos) instanceof SiegeTurretBlockEntity be ? be
                : new SiegeTurretBlockEntity(pos, ModBlocks.SIEGE_TURRET.get().defaultBlockState()));
    }

    public SiegeTurretMenu(int windowId, Inventory inventory, SiegeTurretBlockEntity be) {
        super(ModBlocks.SIEGE_TURRET_MENU.get(), windowId, inventory, be, 2, SHELLS_X, SHELLS_Y);
        this.siege = be;
    }

    public SiegeTurretBlockEntity siege() {
        return siege;
    }

    @Override
    protected boolean racked() {
        return TurretLook.lobs(TurretItem.specOf(blockEntity().turret()));
    }

    @Override
    protected int tell(int i) {
        TurretGun gun = siege.gun();
        if (i == 0) return (int) Math.round(1000 * (racked() ? gun.reloaded() : gun.heat()));
        TurretMind mind = siege.mind();
        return (gun.locked() ? LOCKED : 0) | (gun.gunner() != null || gun.inVolley() ? MANNED : 0) | (mind.ai() != null ? AI : 0) | (siege.held() ? HELD : 0) | (mind.target() != null ? HUNTING : 0);
    }

    @Override
    protected boolean there(Player player) {
        return player.level().getBlockEntity(pos()) == siege && siege.near(player);
    }

    /** How far its next shells are loaded, or how hot its beam is, 0 to 1. */
    public double gauge() {
        return told(0) / 1000.0;
    }

    public boolean locked() {
        return (told(1) & LOCKED) != 0;
    }

    public boolean manned() {
        return (told(1) & MANNED) != 0;
    }

    public boolean hasAi() {
        return (told(1) & AI) != 0;
    }

    public boolean held() {
        return (told(1) & HELD) != 0;
    }

    public boolean hunting() {
        return (told(1) & HUNTING) != 0;
    }
}
