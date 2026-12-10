package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mrgregles.bsp_weapons.warden.FaradayWardenBlock;
import com.mrgregles.bsp_weapons.warden.Warding;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderHighlightEvent;

/** While a Faraday Warden is looked at, faint lines mark the box it covers (D422): four blocks from it in each direction. */
final class WardenReach {
    private WardenReach() {
    }

    static void onHighlight(RenderHighlightEvent.Block event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BlockPos pos = event.getTarget().getBlockPos();
        if (!(mc.level.getBlockState(pos).getBlock() instanceof FaradayWardenBlock)) return;
        Vec3 cam = event.getCamera().getPosition();
        AABB box = new AABB(pos).inflate(Warding.REACH).move(-cam.x, -cam.y, -cam.z);
        PoseStack pose = event.getPoseStack();
        boolean covering = mc.level.getBlockState(pos).getValue(FaradayWardenBlock.CHARGES) > 0 && mc.level.getBlockState(pos).getValue(FaradayWardenBlock.RINGS) > 0;
        // teal while it covers, grey while it covers nothing
        LevelRenderer.renderLineBox(pose, event.getMultiBufferSource().getBuffer(RenderType.lines()), box, covering ? 0.1f : 0.6f, covering ? 0.83f : 0.64f, covering ? 0.69f : 0.71f, 0.35f);
    }
}
