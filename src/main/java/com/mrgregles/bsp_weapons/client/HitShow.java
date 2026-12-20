package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.network.HitPacket;
import com.mrgregles.bsp_weapons.network.StrikePacket;
import com.mrgregles.bsp_weapons.weapon.HitLook;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import org.joml.Vector3f;

/**
 * A hit as both ends see it (D599, D605 A): the marker, four ticks on the diagonals round the crosshair in the shot's colour,
 * fading over three tenths of a second; and eight sparks of that colour thrown back off the point a lance or a slug struck.
 * Neither moves the weapon, so the motion setting leaves both (R8). The client only.
 */
public final class HitShow {
    private static long markedAt = Long.MIN_VALUE;
    private static int markColour;

    private HitShow() {
    }

    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "hit_marker", HitShow::draw);
    }

    /** One of this player's hits landed: the marker starts again in its colour. */
    public static void marked(HitPacket p) {
        markedAt = Util.getMillis();
        markColour = p.colour();
    }

    /** The player has left the server: no marker outlives it. */
    public static void forget() {
        markedAt = Long.MIN_VALUE;
    }

    /** The marker, where the crosshair is drawn: in first person, the scope's view included, with the interface shown. */
    private static void draw(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (markedAt == Long.MIN_VALUE || mc.player == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()) return;
        float alpha = HitLook.markAlpha(Util.getMillis() - markedAt);
        if (alpha <= 0) return;
        int argb = Math.max(1, Math.round(alpha * 255)) << 24 | markColour;
        // the game draws its crosshair as fifteen pixels from (width - 15) / 2: its middle pixel is seven in; the scope's aim dot
        // (drawn in the crosshair's stead) is centred on the middle of the screen
        boolean scope = ScopeClient.crosshairHidden(); // as the scope opens, the game's crosshair shows until it is half open
        int cx = scope ? width / 2 : (width - 15) / 2 + 7, cy = scope ? height / 2 : (height - 15) / 2 + 7;
        for (int dx = -1; dx <= 1; dx += 2) for (int dy = -1; dy <= 1; dy += 2) {
            for (int k = HitLook.MARK_FROM; k <= HitLook.MARK_TO; k++) {
                int x = cx + dx * k, y = cy + dy * k;
                g.fill(x, y, x + 1, y + 1, argb);
            }
        }
    }

    /** A lance or a slug struck something near this player: the sparks off the point, back against the shot. */
    public static void struck(StrikePacket p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double share = switch (mc.options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 0.5;
            case MINIMAL -> 0.1;
        };
        int c = p.colour();
        float r = ((c >> 16) & 255) / 255f, gr = ((c >> 8) & 255) / 255f, b = (c & 255) / 255f;
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(r, gr, b), 0.9f);
        RandomSource rand = mc.level.random;
        Vec3 at = p.at(), back = p.course().scale(-1);
        for (int i = 0, n = HitLook.sparks(share); i < n; i++) {
            // back off the face the shot met, spread wide and a little up, as on the page
            Vec3 d = back.scale(0.8).add(rand.nextGaussian() * 0.6, rand.nextGaussian() * 0.6 + 0.25, rand.nextGaussian() * 0.6);
            if (d.lengthSqr() < 1e-6) d = back;
            d = HitLook.sparkCourse(d.normalize(), back);
            Particle spark = mc.particleEngine.createParticle(dust, at.x, at.y, at.z, 0, 0, 0);
            if (spark == null) continue;
            spark.setLifetime(HitLook.SPARK_TICKS);
            spark.setColor(r, gr, b); // the shot's own colour: the game darkens each dust mote at random
            double speed = HitLook.sparkSpeed(HitLook.SPARK_REACH * (0.7 + 0.6 * rand.nextDouble()), HitLook.SPARK_TICKS);
            spark.setParticleSpeed(d.x * speed, d.y * speed, d.z * speed);
        }
    }
}
