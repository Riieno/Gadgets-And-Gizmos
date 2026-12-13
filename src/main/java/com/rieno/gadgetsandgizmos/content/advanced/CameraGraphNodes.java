package com.rieno.gadgetsandgizmos.content.advanced;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.lib.view.GraphViewSource;
import com.rieno.gadgetsandgizmos.lib.view.ViewRaycast;
import net.minecraft.nbt.CompoundTag;

import java.util.function.Function;

// Adapt ACC values to the camera's library-backed configuration
public final class CameraGraphNodes{
    // Prevent construction of the node adapter
    private CameraGraphNodes(){}
    // Apply configuration and export the requested ray result
    public static AdvancedGraphDocument.Value value(AdvancedContraptionControllerBlockEntity controller,
            AdvancedGraphDocument.Node node, String port, Function<String, AdvancedGraphDocument.Value> input,
            boolean simulation){
        if("target".equals(port)){
            configure(controller, node, input, simulation);
            return AdvancedGraphDocument.Value.target(com.rieno.gadgetsandgizmos.content.BoundGlassesCamera.selection(node, input.apply("target")).copy());
        }
        if(!simulation && com.rieno.gadgetsandgizmos.content.BoundGlassesCamera.pairId(
                com.rieno.gadgetsandgizmos.content.BoundGlassesCamera.selection(node, input.apply("target"))) != null)
            return com.rieno.gadgetsandgizmos.content.BoundGlassesCamera.value(controller, node, port, input);
        GraphViewSource camera = configure(controller, node, input, simulation);
        return camera == null ? unavailable(port) : GraphRuntime.fromLibraryValue(camera.graphValue(port));
    }
    // Apply controls even when no ray output is connected or inspected
    public static GraphViewSource configure(AdvancedContraptionControllerBlockEntity controller,
            AdvancedGraphDocument.Node node, Function<String, AdvancedGraphDocument.Value> input,
            boolean simulation){
        GraphViewSource camera = controller == null || simulation ? null
                : controller.graphCamera(node, input.apply("target"));
        if(camera == null) return null;
        com.rieno.gadgetsandgizmos.lib.view.GraphViewControls.apply(camera, node.data(),
                key -> GraphRuntime.toLibraryValue(input.apply(key)));
        return camera;
    }
    // Return stable output types when a camera is unloaded or a graph is simulated
    public static AdvancedGraphDocument.Value unavailable(String port){
        String type = ViewRaycast.ports().getOrDefault(port, "number");
        return switch(port){
            case "ray_cast" -> AdvancedGraphDocument.Value.list(new CompoundTag());
            case "hit_details" -> GraphRuntime.fromLibraryValue(ViewRaycast.unavailableDetails());
            case "hit", "is_sub_level" -> AdvancedGraphDocument.Value.bool(false);
            default -> switch(type){
                case "map" -> AdvancedGraphDocument.Value.map(new CompoundTag());
                case "boolean" -> AdvancedGraphDocument.Value.bool(false);
                case "string" -> AdvancedGraphDocument.Value.string("");
                default -> AdvancedGraphDocument.Value.number(0);
            };
        };
    }
}
