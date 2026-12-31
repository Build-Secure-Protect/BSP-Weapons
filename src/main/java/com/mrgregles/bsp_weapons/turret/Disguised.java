package com.mrgregles.bsp_weapons.turret;

/** A space of a hidden turret base, or a Fold-out Alarm: it keeps what each of its own faces is disguised as. */
public interface Disguised {
    Disguise disguise();

    /** The face that is not drawn with the block, because it is out of its place. A hidden base says so for its spaces. */
    @javax.annotation.Nullable
    default net.minecraft.core.Direction gap() {
        return null;
    }
}
