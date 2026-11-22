package com.mrgregles.bsp_weapons.weapon;

/**
 * The sums of looking down a scope (D221, D235, D238), kept apart from the client so they can be checked without one:
 * the zoom settings the wheel steps through, the field of view at a zoom, and how far the view turns for a turn of the mouse.
 */
public final class ScopeView {
    /** The lowest setting of a scope that reaches it; a weaker scope has its own Zoom as its only setting. */
    public static final double LOWEST = 2;

    private ScopeView() {
    }

    /** The lowest zoom the wheel reaches on a weapon with this sheet Zoom. */
    public static double lowest(double sheetZoom) {
        return Math.min(LOWEST, Math.max(1, sheetZoom));
    }

    /** A wanted zoom kept inside what the weapon's scope can do. */
    public static double clamp(double wanted, double sheetZoom) {
        double top = Math.max(1, sheetZoom);
        return Double.isNaN(wanted) ? lowest(sheetZoom) : Math.max(lowest(sheetZoom), Math.min(top, wanted));
    }

    /**
     * One notch of the wheel: up to the next whole zoom or the sheet's own if that is nearer, down to the whole zoom
     * below, never past either end. A Zoom of 4.3 steps 2, 3, 4, 4.3.
     */
    public static double step(double current, double sheetZoom, int notches) {
        double z = clamp(current, sheetZoom), top = Math.max(1, sheetZoom);
        for (int i = 0; i < Math.min(64, Math.abs(notches)); i++) {
            if (notches > 0) z = Math.min(top, Math.floor(z + 1e-9) + 1);
            else z = Math.max(lowest(sheetZoom), Math.ceil(z - 1e-9) - 1);
        }
        return z;
    }

    /** The field of view, in degrees, that makes things {@code zoom} times as large as they are at {@code fov}. */
    public static double fov(double fov, double zoom) {
        if (!(zoom > 1) || !(fov > 0) || fov >= 180) return fov;
        return Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(fov) / 2) / zoom));
    }

    /** How far the view turns for a turn of the mouse that would be {@code degrees} unscoped. */
    public static double turn(double degrees, double zoom) {
        return zoom > 1 ? degrees / zoom : degrees;
    }
}
