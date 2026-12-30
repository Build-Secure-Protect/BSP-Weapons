package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.network.TurretHubShowPacket;
import com.mrgregles.bsp_weapons.turret.TurretHubBlock;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Hands on the levers (D854): whoever fires from a Hub and stands right at it is drawn facing the console with a hand on each lever, a
 * little nearer to it than they stand. Nothing but the drawing changes: they are hit where they are.
 */
public final class HubHands {
    /** Where one stands to reach the levers, in sixteenths before the middle of the console, and how far to either side of it they may be. */
    private static final double STAND = 10.2, ASIDE = 1.5;
    /** The furthest a body is drawn from where it is, in blocks. */
    private static final double SHIFT = 0.45;
    /** A player's model is drawn a little smaller than it is made, about a point so far above its feet. */
    private static final float SIZE = 0.9375f, NECK = 1.501f;
    private static final Map<Integer, BlockPos> AT = new HashMap<>();

    /** One who stands at the levers: the way they face, how far they are drawn from where they are, and where the knobs are in the world. */
    private record Stand(Direction ahead, Vec3 shift, Vec3 left, Vec3 right) {
    }

    private HubHands() {
    }

    static void register() {
        TurretHubShowPacket.SHOWN = p -> {
            var level = Minecraft.getInstance().level;
            AT.values().removeIf(p.hub()::equals);
            if (level == null || !level.isLoaded(p.hub()) || !(level.getBlockEntity(p.hub()) instanceof TurretHubBlockEntity hub)) return;
            hub.seen(p.show());
            if (p.show().gunner() >= 0) AT.put(p.show().gunner(), p.hub());
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, HubHands::before);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, HubHands::after);
        MinecraftForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel().isClientSide()) AT.clear();
        });
    }

    @Nullable
    private static Stand stand(LivingEntity who) {
        if (AT.isEmpty()) return null;
        BlockPos at = AT.get(who.getId());
        if (at == null || !(who instanceof Player) || who.isPassenger() || who.isInvisible() || who.getPose() != Pose.STANDING || !who.level().isLoaded(at) || !(who.level().getBlockEntity(at) instanceof TurretHubBlockEntity hub)) return null;
        TurretHubRenderer.Console console = TurretHubRenderer.console(hub);
        if (console == null || !console.moving() || hub.seen().gunner() != who.getId() || !hub.getBlockState().hasProperty(TurretHubBlock.LIGHT) || hub.getBlockState().getValue(TurretHubBlock.LIGHT) == TurretHubBlock.Light.OFF) return null;
        Direction facing = hub.getBlockState().getValue(TurretHubBlock.FACING), right = facing.getCounterClockWise();
        Vec3 floor = Vec3.atBottomCenterOf(at), is = who.getPosition(Minecraft.getInstance().getFrameTime()), from = is.subtract(floor);
        Vec3 r = Vec3.atLowerCornerOf(right.getNormal()), f = Vec3.atLowerCornerOf(facing.getNormal());
        double x = from.dot(r) * 16, z = from.dot(f) * 16;
        Vec3 shift = r.scale((Mth.clamp(x, -ASIDE, ASIDE) - x) / 16).add(f.scale((STAND - z) / 16));
        if (Math.abs(from.y) > 0.1 || shift.lengthSqr() > SHIFT * SHIFT) return null;
        return new Stand(facing.getOpposite(), shift, knob(floor, r, f, console.knobs[0]), knob(floor, r, f, console.knobs[1]));
    }

    private static Vec3 knob(Vec3 floor, Vec3 right, Vec3 front, Vector3f k) {
        return floor.add(right.scale(k.x / 16)).add(front.scale(k.z / 16)).add(0, k.y / 16, 0);
    }

    /** Whether this one's hands are on the levers: they are then drawn with nothing else in them. */
    public static boolean full(LivingEntity who) {
        return turned == who;
    }

    // ---- the body: it faces the console, whatever its gunner looks at from the turret

    private static final float[] WAS = new float[6];
    @Nullable
    private static Player turned;

    private static void before(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        Stand s = stand(p);
        if (s == null) return;
        e.getPoseStack().translate(s.shift.x, s.shift.y, s.shift.z);
        if (turned != null) back(); // whoever was drawn before never came to an end
        turned = p;
        float[] is = {p.yBodyRot, p.yBodyRotO, p.yHeadRot, p.yHeadRotO, p.getXRot(), p.xRotO};
        System.arraycopy(is, 0, WAS, 0, WAS.length);
        float ahead = s.ahead.toYRot();
        p.yBodyRot = p.yBodyRotO = ahead;
        p.yHeadRot = p.yHeadRotO = ahead + 20 * Mth.sin((is[2] - ahead) * Mth.DEG_TO_RAD);
        p.setXRot(12);
        p.xRotO = 12;
    }

    private static void after(RenderPlayerEvent.Post e) {
        if (turned == e.getEntity()) back();
    }

    private static void back() {
        Player p = turned;
        turned = null;
        p.yBodyRot = WAS[0];
        p.yBodyRotO = WAS[1];
        p.yHeadRot = WAS[2];
        p.yHeadRotO = WAS[3];
        p.setXRot(WAS[4]);
        p.xRotO = WAS[5];
    }

    /** Called as a player's model has taken its pose: each arm then points from its shoulder to the knob of its lever. */
    public static void pose(HumanoidModel<?> model, LivingEntity who) {
        if (turned != who) return;
        Stand s = stand(who);
        if (s == null) return;
        Vec3 feet = who.getPosition(Minecraft.getInstance().getFrameTime()).add(s.shift), ahead = Vec3.atLowerCornerOf(s.ahead.getNormal());
        reach(model.rightArm, s.right.subtract(feet), ahead);
        reach(model.leftArm, s.left.subtract(feet), ahead);
    }

    /** {@code to}: the knob from the feet, in blocks. In the model x runs to the player's left, y down and z behind them. */
    private static void reach(ModelPart arm, Vec3 to, Vec3 ahead) {
        Vec3 left = new Vec3(ahead.z, 0, -ahead.x);
        double x = to.dot(left) / SIZE * 16 - arm.x, y = (NECK - to.y / SIZE) * 16 - arm.y, z = -to.dot(ahead) / SIZE * 16 - arm.z;
        double l = Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-3) return;
        arm.xRot = (float) -Math.acos(Mth.clamp(y / l, -1, 1));
        arm.yRot = (float) Math.atan2(-x, -z);
        arm.zRot = 0;
    }
}
