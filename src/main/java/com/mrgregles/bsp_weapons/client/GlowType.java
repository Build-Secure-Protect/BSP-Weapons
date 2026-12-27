package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * A see-through glow of plain coloured quads, added to what is behind it as lightning is, but writing no depth: drawn before the
 * models it surrounds (the game draws such buffers first), it must not hide them. On Fabulous graphics it draws to the item-entity
 * target, which the game gives the world's depth before entities are drawn, so the ground and blocks in front of it hide it; an
 * entity there is drawn over it, wherever it stands. Used for the grenades' glow, their rings and the thrower's arc.
 * <p>
 * {@link #PLASMA}, the Plasma Grenade's dome and pool, is not light added but a thing of its own colour, so it shows against a bright
 * sky and snow. It writes depth, so what is in it, behind it and in front of it is drawn where it stands on every graphics setting;
 * for that it is drawn with the entities, before water and glass, which, but on Fabulous graphics, a part of it in front of them covers whole. Its colours are given already multiplied by their opacity: the
 * lightning shader fades all four in fog, and so the fog's own colour takes its place and not black.
 */
public final class GlowType extends RenderType {
    public static final RenderType GLOW = create("bsp_weapons_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1024, false, true,
            CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setWriteMaskState(COLOR_WRITE).setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setOutputState(ITEM_ENTITY_TARGET).setCullState(NO_CULL).createCompositeState(false));

    private static final TransparencyStateShard PREMULTIPLIED = new TransparencyStateShard("bsp_weapons_premultiplied", () -> {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }, () -> {
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });
    public static final RenderType PLASMA = create("bsp_weapons_plasma", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, true,
            CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setWriteMaskState(COLOR_DEPTH_WRITE).setTransparencyState(PREMULTIPLIED)
                    .setOutputState(ITEM_ENTITY_TARGET).setCullState(NO_CULL).createCompositeState(false));

    private GlowType(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }
}
