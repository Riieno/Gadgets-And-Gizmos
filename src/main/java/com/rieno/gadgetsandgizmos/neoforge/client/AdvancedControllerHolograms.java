package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.lib.display.HologramPlane;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedDisplayWidgets;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudCameraSource;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudElementBinding;
import com.rieno.gadgetsandgizmos.lib.client.render.GuiTextureRegion;
import com.rieno.gadgetsandgizmos.lib.client.ui.HudWidgetRenderer;
import com.rieno.gadgetsandgizmos.lib.client.ui.HologramPlaneCanvasRenderer;
import com.rieno.gadgetsandgizmos.lib.client.view.ViewFeedRenderer;
import com.rieno.gadgetsandgizmos.lib.view.ViewReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

// Render unbound ACC holograms using the same widget painter as displays and the designer
final class AdvancedControllerHolograms{
    // Keep the block renderer's local projection policy outside the reusable canvas API
    private AdvancedControllerHolograms(){}

    // Allow a visible hologram to survive culling of the smaller controller block
    static boolean hasWidgets(AdvancedContraptionControllerBlockEntity controller){
        return controller.hasClientHologramWidgets() && controller.clientHudNodes().stream().anyMatch(node -> AdvancedDisplayWidgets.isUntargetedHologram(
                node, value(controller, node, "target")) && value(controller, node, "visible").asBoolean());
    }

    // Paint each independently placed plane using its authored pixel coordinates
    static void render(AdvancedContraptionControllerBlockEntity controller, PoseStack poses, MultiBufferSource buffers){
        if(!controller.hasClientHologramWidgets()) return;
        AnalogueContraptionControllerClientHandler.ensureRuntimeBaseline(controller, -1);
        var font = Minecraft.getInstance().font;
        for(var node : controller.clientHudNodes()){
            if(!AdvancedDisplayWidgets.isUntargetedHologram(node, value(controller, node, "target"))
                    || !value(controller, node, "visible").asBoolean()) continue;
            HologramPlane plane = AccHologramPlaneClient.plane(controller, node.id());
            boolean emissive = AdvancedDisplayWidgets.hologramEmissive(node, port -> value(controller, node, port));
            int light = emissive ? LightTexture.FULL_BRIGHT : ambientLight(controller, plane);
            AccHologramPlaneClient.record(controller);
            HologramPlaneCanvasRenderer.render(poses, plane, node.data().getList("WidgetElements", Tag.TAG_COMPOUND),
                    elm -> {
                        var resolved = AdvancedHudElementBinding.resolvedCopy(elm, port -> value(controller, node, port));
                        AdvancedHudWidgetRenderer.growTextElement(font, resolved, port -> value(controller, node, port));
                        return resolved;
                    }, (elm, w, h) -> {
                        var surface = HologramPlaneCanvasRenderer.surface(poses, buffers, font, emissive, light);
                        if("image".equals(elm.getString("Type"))){
                            var texture = AdvancedHudImageClient.resolveTexture(AdvancedHudWidgetRenderer.imageSource(
                                    elm, port -> value(controller, node, port)));
                            if(texture == null) HudWidgetRenderer.placeholder(surface, font, "IMG", w, h);
                            else surface.draw(new GuiTextureRegion(texture, 1, 1, 0, 0, 1, 1), 0, 0, w, h);
                        }else if(AdvancedHudCameraSource.TYPE.equals(elm.getString("Type"))){
                            ViewReference ref = ViewReference.fromTag(value(controller, node, AdvancedHudCameraSource.runtimePort(elm)).payload());
                            ViewFeedRenderer.drawSurface(surface, font, ref, w, h, -.01F, poses, buffers, emissive, light);
                            AccHologramControls.renderCamera(controller, node.id(), elm.getString("InteractionId"), ref, w, h, poses, buffers, light);
                        }else AdvancedHudWidgetRenderer.draw(surface, font, elm, w, h,
                                port -> value(controller, node, port), false);
                    });
            AccHologramPlaneClient.renderHandles(controller, node.id(), plane, poses, buffers);
        }
    }

    private static int ambientLight(AdvancedContraptionControllerBlockEntity controller, HologramPlane plane){
        var level = Minecraft.getInstance().level;
        if(level == null) return LightTexture.FULL_BRIGHT;
        var position = com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.toWorldPosition(controller, Vec3.atLowerCornerOf(controller.getBlockPos()).add(plane.center()));
        return LevelRenderer.getLightColor(level, BlockPos.containing(position));
    }

    // Read complete streamed inputs before falling back to the element's authored defaults
    static AdvancedGraphDocument.Value value(AdvancedContraptionControllerBlockEntity controller,
                                                       AdvancedGraphDocument.Node node, String port){
        return com.rieno.gadgetsandgizmos.content.AccHologramWidgetGeometry.value(controller, node, port);
    }
}
