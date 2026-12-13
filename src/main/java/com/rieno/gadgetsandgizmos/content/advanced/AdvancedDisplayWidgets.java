package com.rieno.gadgetsandgizmos.content.advanced;

import com.rieno.gadgetsandgizmos.lib.display.WidgetCanvasProjection;
import com.rieno.gadgetsandgizmos.lib.graph.GraphTargetSelection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.Set;
import java.util.HashSet;

// Connect designer canvases to ACC display nodes without overriding authored elements
public final class AdvancedDisplayWidgets{
    private static final Set<String> LEGACY_PORTS = Set.of("x", "y", "width", "height", "rotation", "scale",
            "font_size", "color", "background_color", "accent_color", "track_color", "border_color",
            "border_width", "border_radius", "minimum", "maximum");
    private AdvancedDisplayWidgets(){}

    // Retain the same display backdrop, connected tiles and taskbar used by the designer
    public static CompoundTag canvasAppearance(AdvancedGraphDocument.Node node, @Nullable Level level,
                                               @Nullable AdvancedGraphDocument.Value target){
        boolean display = "acc_display_widget".equals(node.type());
        CompoundTag appearance = canvasAppearance(node.data(), display, null);
        if(!display || level == null) return appearance;
        CompoundTag binding = GraphTargetSelection.resolveBinding(node.data().getCompound("TargetData"),
                target == null ? null : target.type(), target == null ? null : target.readPayload());
        if(!binding.contains("BlockPos")) return appearance;
        var resolved = com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity.resolveGraphDataTarget(level, node, com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryNode.fromTag(binding));
var block = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.find(
                resolved == null ? null : resolved.level().getBlockEntity(resolved.pos()), com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity.class);
        if(block == null) return appearance;

        return canvasAppearance(node.data(), true, block.networkRoot());
    }

    // Share appearance defaults without requiring a loaded display target
    public static CompoundTag canvasAppearance(CompoundTag data, boolean display, @Nullable com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity block){
        CompoundTag appearance = new CompoundTag();
        appearance.putBoolean("Display", display);
        appearance.putInt("Columns", block == null ? Math.max(1, (int)Math.round(
                (WidgetCanvasProjection.canvasWidth(data) + 24) / 96.0D)) : Math.max(1, block.networkWidth()));
        appearance.putInt("Rows", block == null ? Math.max(1, (int)Math.round(
                (WidgetCanvasProjection.canvasHeight(data) + 24) / 96.0D)) : Math.max(1, block.networkHeight()));
        appearance.putBoolean("HalfHeight", block != null && com.rieno.gadgetsandgizmos.content.AccDisplaySurfaceLayout.visiblePixelsPerRow(block.getBlockState())
                < com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.PIXELS_PER_BLOCK);
        appearance.putInt("TaskbarHeight", block != null && block.displayFrame().getList("Sources", Tag.TAG_COMPOUND).size() > 1
                ? com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.TASKBAR_PIXELS : 0);
        return appearance;
    }

    // Project unbound hologram widgets from their owning ACC instead of requiring a display
    public static boolean isUntargetedHologram(AdvancedGraphDocument.Node node, AdvancedGraphDocument.Value target){
        return node != null && "acc_hologram_widget".equals(node.type());
    }

    private static void hologramControls(CompoundTag data){
        var defaults = data.getCompound("Defaults");
        if(!defaults.contains("locked", Tag.TAG_COMPOUND)) defaults.put("locked", AdvancedGraphDocument.Value.bool(false).toTag());
        if(!defaults.contains("emissive", Tag.TAG_COMPOUND)) defaults.put("emissive", AdvancedGraphDocument.Value.bool(true).toTag());
        data.put("Defaults", defaults);
        var labels = data.getCompound("InputLabels");
        if(!labels.contains("locked")) labels.putString("locked", "Lock/Unlock");
        if(!labels.contains("emissive")) labels.putString("emissive", "Emissive");
        data.put("InputLabels", labels);
    }
    public static boolean hologramLocked(AdvancedGraphDocument.Node node, java.util.function.Function<String, AdvancedGraphDocument.Value> values){
        if(node == null || !"acc_hologram_widget".equals(node.type())) return false;
        var value = values.apply("locked");
        return value != null && value.asBoolean();
    }

    public static boolean hologramEmissive(AdvancedGraphDocument.Node node, java.util.function.Function<String, AdvancedGraphDocument.Value> values){
        if(node == null || !"acc_hologram_widget".equals(node.type())) return false;
        var value = values.apply("emissive");
        return value == null || value.asBoolean();
    }

    public static void initialize(String type, CompoundTag data){
        data.putBoolean("DesignerWidget", true);
        data.remove("WidgetType");
        data.put("WidgetElements", new ListTag());
        CompoundTag defaults = data.getCompound("Defaults");
        LEGACY_PORTS.forEach(defaults::remove);
        if("acc_hologram_widget".equals(type)){
            com.rieno.gadgetsandgizmos.lib.display.HologramPlane.migrateInputs(data);
            int pixels = com.rieno.gadgetsandgizmos.lib.display.HologramPlane.DEFAULT_PIXELS;
            data.putInt("WidgetWidth", pixels); data.putInt("WidgetHeight", pixels);
        }
        data.put("Defaults", defaults);
        if("acc_hologram_widget".equals(type)) hologramControls(data);
        clearTitle(data);
    }

    public static void migrate(AdvancedGraphDocument.Node node, List<AdvancedGraphDocument.Edge> edges){
        CompoundTag data = node.data();
        clearTitle(data);
        if("acc_hologram_widget".equals(node.type())) hologramControls(data);
        if("acc_hologram_widget".equals(node.type()) && com.rieno.gadgetsandgizmos.lib.display.HologramPlane.migrateInputs(data)){
            edges.removeIf(edge -> node.id().equals(edge.toNode()) && com.rieno.gadgetsandgizmos.lib.display.HologramPlane.LEGACY_INPUTS.contains(edge.toPort()));
        }
        edges.removeIf(edge -> node.id().equals(edge.toNode()) && "label".equals(edge.toPort()));
        if(data.getBoolean("DesignerWidget")) return;
        Set<String> connected = new HashSet<>();
        for(var edge : edges) if(node.id().equals(edge.toNode())) connected.add(edge.toPort());
        CompoundTag defaults = data.getCompound("Defaults");
        CompoundTag inputs = data.getCompound("DynamicInputs");
        ListTag elements = data.getList("WidgetElements", Tag.TAG_COMPOUND);
        for(int i = 0; i < elements.size(); i++){
            CompoundTag elm = elements.getCompound(i);
            if(!elm.getBoolean("ManagedWidget")) continue;
            CompoundTag resolved = AdvancedHudElementBinding.resolvedCopy(elm, port -> stored(defaults, port));
            CompoundTag bindings = elm.getCompound(AdvancedHudElementBinding.BINDINGS_TAG).copy();
            for(String property : Set.copyOf(bindings.getAllKeys())){
                String port = bindings.getString(property);
                if(!connected.contains(port)) bindings.remove(property);
                else inputs.putString(port, legacyType(port));
            }
            resolved.remove("ManagedWidget");
            resolved.put(AdvancedHudElementBinding.BINDINGS_TAG, bindings);
            elements.set(i, resolved);
        }
        for(String port : LEGACY_PORTS){
            if(connected.contains(port)) inputs.putString(port, legacyType(port));
        }
        data.put("WidgetElements", elements); data.put("DynamicInputs", inputs);

        data.put("Defaults", defaults);
        data.remove("WidgetType"); data.putBoolean("DesignerWidget", true);
    }

    // Retire the container title without changing text authored inside the designer
    private static void clearTitle(CompoundTag data){
        data.remove("Label");
        for(String key : List.of("Defaults", "DynamicInputs", "InputLabels", "InputOptions", "HudFieldLabels")){
            data.getCompound(key).remove("label");
        }
        for(Tag raw : data.getList("WidgetElements", Tag.TAG_COMPOUND)){
            CompoundTag elm = (CompoundTag)raw;
            CompoundTag bindings = elm.getCompound(AdvancedHudElementBinding.BINDINGS_TAG);
            for(String property : Set.copyOf(bindings.getAllKeys())){
                if(!"label".equals(bindings.getString(property))) continue;
                AdvancedHudElementBinding.bind(elm, property, "");
                if("Text".equals(property)) elm.putString("Text", "");
            }
        }
    }

    private static String legacyType(String port){
        if("image".equals(port)) return "image";
        if("label".equals(port)) return "string";
        return port.endsWith("color") ? "color" : "number";
    }

    private static AdvancedGraphDocument.Value stored(CompoundTag defaults, String port){
        CompoundTag encoded = defaults.getCompound(port);
        return new AdvancedGraphDocument.Value(encoded.getString("Type"), encoded.getCompound("Payload"));
    }

    // Preserve the layout's proportions when its display changes size
    public static void resizeCanvas(AdvancedGraphDocument.Node node, int width, int height){
        WidgetCanvasProjection.resizeCanvas(node.data(), width, height);
    }
}
