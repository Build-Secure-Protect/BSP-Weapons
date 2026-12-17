package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * A see-through glow of plain coloured quads, added to what is behind it as lightning is, but writing no depth: drawn before the
 * models it surrounds (the game draws such buffers first), it must not hide them. On Fabulous graphics it draws to the item-entity
 * target, which the game gives the world's depth before entities are drawn, so it is hidden by what stands in front of it and
 * nothing else. Used for the Arc Grenade's glow, its ring and the thrower's arc.
 */
public final class GlowType extends RenderType {
    public static final RenderType GLOW = create("bsp_weapons_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1024, false, true,
            CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setWriteMaskState(COLOR_WRITE).setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setOutputState(ITEM_ENTITY_TARGET).setCullState(NO_CULL).createCompositeState(false));

    private GlowType(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }
}
