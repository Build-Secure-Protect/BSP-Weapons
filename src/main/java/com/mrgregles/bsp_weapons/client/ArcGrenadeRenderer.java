package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A thrown Arc Grenade (D469, D473 to D475): the Cage Orb with its tab flipped out, its ball turning faster and faster over the
 * fuse; its ball and lamps blink, with a glow round it while lit.
 */
public class ArcGrenadeRenderer extends GrenadeRenderer<ArcGrenadeEntity> {
    /** The thrower's arc, and the darker teal of the rings on the ground. */
    static final Tint TEAL = new Tint(0.49f, 1f, 0.9f), RING = new Tint(0.1f, 0.83f, 0.69f);

    public ArcGrenadeRenderer(EntityRendererProvider.Context context) {
        super(context, 13, RING);
    }

    @Override
    protected void draw(ArcGrenadeEntity g, double seconds, boolean near, PoseStack pose, MultiBufferSource buffers, int light) {
        boolean lit = near && ArcGrenadeEntity.blinkOn(seconds);
        VertexConsumer out = buffers.getBuffer(Sheets.cutoutBlockSheet());
        var items = Minecraft.getInstance().getItemRenderer();
        // the body at the light where it is: its lamps and stud carry their own full light when lit
        items.renderModelLists(GrenadeItemRenderer.model(lit ? GrenadeItemRenderer.THROWN_ON : GrenadeItemRenderer.THROWN_OFF), g.getItem(), light, OverlayTexture.NO_OVERLAY, pose, out);
        GrenadeItemRenderer.drawBall(pose, lit ? GrenadeItemRenderer.BALL : GrenadeItemRenderer.BALL_OFF, ArcGrenadeEntity.ballTurns(seconds, true), g.getItem(), lit ? LightTexture.FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY, out);
        if (lit) { // the glow round it
            Vector3f c = GrenadeItemRenderer.ballCentre();
            float h = 0.42f;
            Matrix4f m = new Matrix4f(pose.last().pose());
            LateLight.draw(buffers, GlowType.GLOW, v -> box(v, m, c.x - h, c.y - h, c.z - h, c.x + h, c.y + h, c.z + h, TEAL.r(), TEAL.g(), TEAL.b(), 0.22f));
        }
    }
}
