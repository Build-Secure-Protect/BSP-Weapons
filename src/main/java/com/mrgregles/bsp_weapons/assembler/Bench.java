package com.mrgregles.bsp_weapons.assembler;

import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.StatBars;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * The PLAN tab's layout and figures, the Bench (D269 to D277): the weapon in a window, a card of its stats beside it, a tray
 * of part pictures under it and a strip of metals. Plain maths with no client class, so the screen and the tests read the
 * same numbers. All positions are in the tab's own pixels, 340 by 240.
 */
public final class Bench {
    public static final int W = 340, H = 240;
    /** The weapon's window and the card beside it. */
    public static final int VIEW_X = 6, VIEW_Y = 18, VIEW_W = 200, VIEW_H = 112, CARD_X = 210, CARD_W = 124;
    /** The tray: its tabs, its pictures, the metals and the line that names one. */
    public static final int TABS_Y = 134, TAB_H = 13, TILES_X = 6, TILES_Y = 150, TILE_H = 50, TILES_W = 328, TILE_MAX = 108, TILE_GAP = 2;
    public static final int METALS_X = 42, METALS_Y = 204, METAL_W = 11, METAL_H = 12, METAL_PITCH = 12, METALS_SHOWN = 23, ARROW_W = 9, LEFT_X = 30, RIGHT_X = 325;
    public static final int NAME_Y = 219, NEEDS_Y = 230, SPENT_Y = 235, FROM_X = 272, FROM_Y = 226, FROM_W = 62, FROM_H = 11;
    /** The pips a stat's row has, and the stats in the card's order: a weapon shows the ones its class has. */
    public static final int PIPS = 8;
    private static final Stat[] ORDER = {Stat.DAMAGE, Stat.BLOCK_DAMAGE, Stat.BLAST_RADIUS, Stat.FIRE_RATE, Stat.CHARGE_TIME, Stat.RANGE, Stat.SPREAD, Stat.CAPACITY, Stat.RECHARGE,
            Stat.HEAT_CAP, Stat.PIERCING, Stat.ZOOM, Stat.DURABILITY};

    private Bench() {
    }

    /** The card's rows for a weapon class: every stat its base sheet has above nothing, and Armour piercing always. */
    public static List<Stat> rows(Pattern pattern) {
        List<Stat> out = new ArrayList<>();
        for (Stat s : ORDER) if (s == Stat.PIERCING || pattern.base().get(s) > 0) out.add(s);
        return out;
    }

    /** The rows stand 9 px apart, and 8 when a class has more than ten. */
    public static int rowPitch(int rows) {
        return rows > 10 ? 8 : 9;
    }

    /** Firepower: Damage times Fire rate, the damage a second of holding the trigger (D275). */
    public static double firepower(Sheet sheet) {
        return sheet.get(Stat.DAMAGE) * sheet.get(Stat.FIRE_RATE);
    }

    /** How many of a row's pips a figure lights. */
    public static int pips(Stat stat, double value) {
        return (int) Math.round(StatBars.share(stat, value) * PIPS);
    }

    /** Whether a figure is better (1), worse (-1) or the same (0) as it was; for a stat where lower is better, lower is better. */
    public static int verdict(Stat stat, double now, double was) {
        if (Math.abs(now - was) < 0.004 * Math.max(0.05, Math.abs(was))) return 0;
        return (stat.lowerIsBetter ? now < was : now > was) ? 1 : -1;
    }

    /** A picture's width in the tray when {@code count} share it: as wide as fits, never above {@link #TILE_MAX}. */
    public static int tileWidth(int count) {
        if (count <= 0) return TILE_MAX;
        return Math.max(8, Math.min(TILE_MAX, (TILES_W - (count - 1) * TILE_GAP) / count));
    }

    /** The metals of a slot in the strip's order (D276): the ones carried first, then lowest band first, then by name. */
    public static List<WeaponMaterial> metals(List<WeaponMaterial> all, Set<ResourceLocation> carried) {
        List<WeaponMaterial> out = new ArrayList<>(all);
        out.sort(Comparator.<WeaponMaterial>comparingInt(m -> carried.contains(m.id()) ? 0 : 1).thenComparingInt(WeaponMaterial::band).thenComparing(m -> m.id().toString()));
        return out;
    }

    /** The first metal shown, kept so the strip is never scrolled past its ends. */
    public static int clampScroll(int scroll, int size) {
        return Math.max(0, Math.min(Math.max(0, size - METALS_SHOWN), scroll));
    }
}
