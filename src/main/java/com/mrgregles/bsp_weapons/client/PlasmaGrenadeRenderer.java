package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.PlasmaLook;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;

/**
 * A thrown Plasma Grenade (D683 to D687): the Cell Flask with its lever sprung open, its plasma turning faster and faster over the
 * fuse and blinking as the Arc Grenade does, nearly white in the last second, with a glow round the tube while lit.
 */
public class PlasmaGrenadeRenderer extends GrenadeRenderer<PlasmaGrenadeEntity> {
    /** BSP-Core's plasma blue. */
    static final Tint BLUE = new Tint(0.31f, 0.72f, 1f);

    public PlasmaGrenadeRenderer(EntityRendererProvider.Context context) {
        super(context, 15, BLUE);
    }

    @Override
    protected void draw(PlasmaGrenadeEntity g, double seconds, boolean near, PoseStack pose, MultiBufferSource buffers, int light) {
        PlasmaLook.Look look = PlasmaLook.thrown(seconds, near);
        PlasmaFlask.draw(g.getItem(), look, PlasmaLook.turned(seconds, true), PlasmaLook.lever(seconds), pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), buffers.getBuffer(Sheets.translucentCullBlockSheet()),
                light, OverlayTexture.NO_OVERLAY);
        if (look == PlasmaLook.Look.DARK) return;
        Matrix4f m = new Matrix4f(pose.last().pose());
        LateLight.draw(buffers, GlowType.GLOW, v -> box(v, m, 0.1f, 0.05f, 0.13f, 0.84f, 0.89f, 0.87f, BLUE.r(), BLUE.g(), BLUE.b(), look == PlasmaLook.Look.WHITE ? 0.35f : 0.22f));
    }
}
