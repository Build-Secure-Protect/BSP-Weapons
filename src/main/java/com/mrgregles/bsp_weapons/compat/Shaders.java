package com.mrgregles.bsp_weapons.compat;

import net.minecraftforge.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Oculus, by its public api alone: whether a shader pack is drawing, and whether it is drawing its shadows right now. Without Oculus neither is ever so. */
public final class Shaders {
    private static final MethodHandle IN_USE = handle("isShaderPackInUse"), SHADOWS = handle("isRenderingShadowPass");

    private Shaders() {
    }

    private static MethodHandle handle(String name) {
        if (!ModList.get().isLoaded("oculus")) return null;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            MethodHandles.Lookup look = MethodHandles.publicLookup();
            Object it = look.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
            return look.findVirtual(api, name, MethodType.methodType(boolean.class)).bindTo(it);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean ask(MethodHandle what) {
        if (what == null) return false;
        try {
            return (boolean) what.invoke();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean inUse() {
        return ask(IN_USE);
    }

    public static boolean shadows() {
        return ask(SHADOWS);
    }
}
