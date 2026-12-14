package com.rieno.gadgetsandgizmos.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.CassetteSlots;
import com.rieno.gadgetsandgizmos.content.LinkerCassetteItem;
import com.rieno.gadgetsandgizmos.lib.client.render.InsertedItemRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;

// The caller applies the controller's mounting rotation and embedded offset once.
public final class ControllerCassetteRenderer{
    private ControllerCassetteRenderer(){}
    public static void render(AnalogueContraptionControllerBlockEntity controller, PoseStack poses,
            MultiBufferSource buffers, int light, int overlay){
        var stack = controller.getStoredLinker();
        if(!(stack.getItem() instanceof LinkerCassetteItem)) return;
        var slot = CassetteSlots.controllerSlot(controller);
        InsertedItemRenderer.render(stack, CassetteSlots.MODEL, slot, Direction.SOUTH,
                CassetteSlots.INSERTION, poses, buffers, light, overlay);
    }
}
