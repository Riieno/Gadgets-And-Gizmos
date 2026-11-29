package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.content.SmartContainerConversions;
import com.rieno.gadgetsandgizmos.content.SmartContainerTablets;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Draw Smart Container panels on converted storage after its own renderers have run
public final class ConvertedSmartContainerRenderer{
    private static final double RANGE_SQUARED = 64D * 64D;
    private ConvertedSmartContainerRenderer(){}

    public static void onRenderWorld(RenderLevelStageEvent evt){
        if(evt.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if(level == null) return;
        var tracked = SmartContainerConversions.clientTracked();
        if(tracked.isEmpty()) return;
        var camera = evt.getCamera().getPosition();
        var poses = evt.getPoseStack();
        var buffers = minecraft.renderBuffers().bufferSource();
        boolean drawn = false;
        for(var target : tracked){
            if(target.getLevel() != level || SimulatedHelper.getContainingSubLevelId(target) != null) continue;
            var pos = target.getBlockPos();
            if(pos.distToCenterSqr(camera) > RANGE_SQUARED || !SmartContainerTablets.ownsPanel(target)) continue;
            poses.pushPose();
            try{
                poses.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
                SmartContainerTabletRenderer.renderConverted(target, poses, buffers);
                drawn = true;
            }finally{ poses.popPose(); }
        }
        if(drawn) buffers.endBatch();
    }
}
