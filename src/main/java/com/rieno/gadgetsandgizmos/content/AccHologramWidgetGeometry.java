package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.display.HologramPlane;
import com.rieno.gadgetsandgizmos.lib.display.WidgetCanvasPicking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// Resolve the same visible widget and plane geometry on client and server
public final class AccHologramWidgetGeometry{
    private AccHologramWidgetGeometry(){}
    public static AdvancedGraphDocument.Value value(AdvancedContraptionControllerBlockEntity controller, AdvancedGraphDocument.Node node, String port){
        if(controller.getLevel() != null && !controller.getLevel().isClientSide) return controller.hologramWidgetValue(node, port);
        var live = controller.getGraphLiveInput(node.id(), port);
        if(live == null) live = controller.getGraphLiveOutput(node.id(), port);
        if(live != null && live.value() != null) return live.value();
        CompoundTag defaults = node.data().getCompound("Defaults");
        if(defaults.contains(port, Tag.TAG_COMPOUND)) return AdvancedGraphDocument.Value.fromTag(defaults.getCompound(port));
        return "visible".equals(port) || "emissive".equals(port) ? AdvancedGraphDocument.Value.bool(true) : AdvancedGraphDocument.Value.number(0);
    }
    public static @Nullable Hit pick(AdvancedContraptionControllerBlockEntity controller, Vec3 eye, Vec3 direction, double reach){
        Hit best = null;
        var origin = Vec3.atLowerCornerOf(controller.getBlockPos());
        for(var node : controller.hologramWidgets()){
            if(!value(controller, node, "visible").asBoolean()) continue;
            HologramPlane plane = controller.hologramPlane(node.id()).transform(
                    point -> com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.toWorldPosition(controller, point.add(origin)),
                    vector -> com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.toWorldDirection(controller, vector));
            var hit = plane.intersect(eye, direction, reach);
            if(hit == null || best != null && best.distance() <= hit.distance()) continue;
            int width = plane.canvasWidth(), height = plane.canvasHeight();
            var pointer = plane.canvasPoint(hit);
            var widget = WidgetCanvasPicking.pick(node.data().getList("WidgetElements", Tag.TAG_COMPOUND), width, height,
                    pointer.x(), pointer.y(), false,
                    element -> AdvancedHudElementBinding.resolvedCopy(element, port -> value(controller, node, port)),
                    element -> AdvancedHudInteractions.isInteractiveType(element.getString("Type")));
            if(widget != null) best = new Hit(node, widget.element(), hit.distance(), widget.x(), widget.y());
        }
        return best;
    }
    public record Hit(AdvancedGraphDocument.Node node, CompoundTag element, double distance, double x, double y){}
}
