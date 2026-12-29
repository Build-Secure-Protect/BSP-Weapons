package com.mrgregles.bsp_weapons.factory;

import com.mrgregles.bsp_weapons.BspWeapons;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/** The seven turret components a Component Factory makes, in the order its screen shows them: four from raw materials, then three from other components. */
public enum TurretComponent {
    TURRET_PLATE, SERVO_GEAR, FIELD_COIL, LOGIC_WAFER, SERVO_MOTOR, CONTROL_BOARD, EMITTER;

    private static final TurretComponent[] ALL = values();

    /** Its item's name, and its recipe's under {@code component/}. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The one recipe a factory makes it by; a datapack changes it by a recipe of the same name. */
    public ResourceLocation recipe() {
        return new ResourceLocation(BspWeapons.MODID, "component/" + id());
    }

    @Nullable
    public static TurretComponent byNumber(int n) {
        return n < 0 || n >= ALL.length ? null : ALL[n];
    }

    @Nullable
    public static TurretComponent byId(String id) {
        for (TurretComponent c : ALL) if (c.id().equals(id)) return c;
        return null;
    }
}
