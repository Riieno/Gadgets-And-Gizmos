package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.neoforge.network.AccHologramPlanePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccHologramControlPayload;
import com.rieno.gadgetsandgizmos.lib.display.HologramPlane;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import net.minecraft.nbt.*;
import net.minecraft.core.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.util.*;

public final class HologramWorkflowChecks{
    private static int checks;
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var loaded = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class);
        loaded.setAccessible(true); loaded.invoke(net.neoforged.fml.ModList.get(), List.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        var data = AdvancedGraphNodeFactory.createDefaultData("acc_hologram_widget", AdvancedGraphNodeFactory.Context.EMPTY);
        var node = new AdvancedGraphDocument.Node("holo", "acc_hologram_widget", "Hologram", 0, 0, data);
        var inputs = AdvancedGraphCatalog.inputs(node);
        check(inputs.containsKey("visible"), "Holograms retain their visibility input");
        check("boolean".equals(inputs.get("emissive")), "Holograms expose an Emissive boolean input");
        check(AdvancedDisplayWidgets.hologramEmissive(node, port -> AdvancedGraphDocument.Value.fromTag(node.data().getCompound("Defaults").getCompound(port))),
                "New holograms default to emissive to retain their existing appearance");
        check("boolean".equals(inputs.get("locked")), "Holograms expose a boolean Lock/Unlock input");
        check(data.getCompound("InputLabels").getString("locked").equals("Lock/Unlock"), "Lock control has a clear editable label");
        check(!AdvancedDisplayWidgets.hologramLocked(node, port -> AdvancedGraphDocument.Value.fromTag(data.getCompound("Defaults").getCompound(port))),
                "New holograms are unlocked by default");
        for(String key : HologramPlane.LEGACY_INPUTS) check(!inputs.containsKey(key), "Hologram placement no longer requires input " + key);
        check(AdvancedGraphCatalog.outputs(node).containsKey("widget"), "Holograms remain usable as widget values");
        check(data.getInt("WidgetWidth") == HologramPlane.DEFAULT_PIXELS && data.getInt("WidgetHeight") == HologramPlane.DEFAULT_PIXELS,
                "Default authored canvas matches the one-block-square plane");
        var old = new CompoundTag(); old.putBoolean("DesignerWidget", true);old.putInt("WidgetWidth", 200);old.putInt("WidgetHeight", 120);
        var defaults = new CompoundTag();for(String key : HologramPlane.LEGACY_INPUTS)defaults.put(key, AdvancedGraphDocument.Value.number(4).toTag());old.put("Defaults", defaults);
        var target = new CompoundTag(); target.putLong("BlockPos", new BlockPos(3, 4, 5).asLong());old.put("TargetData", target);
        var elements = new ListTag(); var button = new CompoundTag();button.putString("Type", "button");button.putString("InteractionId", "existing-button");button.putInt("W", 80);button.putInt("H", 20);elements.add(button);old.put("WidgetElements", elements);
        var legacy = new AdvancedGraphDocument.Node("legacy", "acc_hologram_widget", "Existing", 0, 0, old);
        check(AdvancedDisplayWidgets.isUntargetedHologram(legacy, AdvancedGraphDocument.Value.target(target)), "Legacy targeted holograms become independent planes");
        var edges = new ArrayList<AdvancedGraphDocument.Edge>();
        edges.add(new AdvancedGraphDocument.Edge("target-edge", "source", "value", "legacy", "target"));
        edges.add(new AdvancedGraphDocument.Edge("size-edge", "source", "value", "legacy", "size_x"));
        edges.add(new AdvancedGraphDocument.Edge("value-edge", "source", "value", "legacy", "custom_value"));
        AdvancedDisplayWidgets.migrate(legacy, edges);
        check(AdvancedGraphDocument.Value.fromTag(legacy.data().getCompound("Defaults").getCompound("emissive")).asBoolean(),
                "Existing holograms migrate to emissive without changing their artwork");
        check(legacy.data().getCompound("Defaults").getCompound("locked").getString("Type").equals("boolean")
                && !AdvancedGraphDocument.Value.fromTag(legacy.data().getCompound("Defaults").getCompound("locked")).asBoolean(),
                "Old holograms migrate to an unlocked boolean without changing existing placements");
        check(edges.size() == 1 && edges.getFirst().toPort().equals("custom_value"), "Migration removes only retired physical placement links");
        check(old.getInt("WidgetWidth") == 200 && old.getInt("WidgetHeight") == 120 && old.getList("WidgetElements", Tag.TAG_COMPOUND).getCompound(0).getString("InteractionId").equals("existing-button"),
                "Existing artwork, resolution and interactive control identity survive migration");
        var display = new AdvancedGraphDocument.Node("display", "acc_display_widget", "Display", 0, 0,
                AdvancedGraphNodeFactory.createDefaultData("acc_display_widget", AdvancedGraphNodeFactory.Context.EMPTY));
        check(AdvancedGraphCatalog.inputs(display).containsKey("target"), "Physical display widgets retain their display targeting behavior");
        var graph = new AdvancedGraphDocument();graph.nodes().add(node);graph.nodes().add(legacy);
        var roundTrip = AdvancedGraphDocument.fromTag(graph.toTag());
        check(roundTrip.nodes().size() == 2 && roundTrip.nodes().get(1).data().getList("WidgetElements", Tag.TAG_COMPOUND).size() == 1, "Graph save/reload retains hologram artwork");
        var plane = HologramPlane.above(Direction.EAST).resize(HologramPlane.Handle.TOP_RIGHT, new net.minecraft.world.phys.Vec3(2, 3, 2));
        var artworkBefore = old.getList("WidgetElements", Tag.TAG_COMPOUND).copy();
        plane.updateCanvas(old);
        check(old.getInt("WidgetWidth") == plane.canvasWidth() && old.getInt("WidgetHeight") == plane.canvasHeight(),
                "Editor and widget output dimensions follow the saved plane");
        check(old.getList("WidgetElements", Tag.TAG_COMPOUND).equals(artworkBefore),
                "Changing plane dimensions leaves widget bounds and interaction identities intact");
        var owner = MenuConfigTarget.of(new BlockPos(1, 2, 3), UUID.randomUUID());
        var buffer = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), RegistryAccess.EMPTY);
        try{
            var payload = new AccHologramPlanePayload(owner, "holo", plane.toTag());
            AccHologramPlanePayload.STREAM_CODEC.encode(buffer, payload);
            var decoded = AccHologramPlanePayload.STREAM_CODEC.decode(buffer);
            check(decoded.target().equals(owner) && decoded.nodeId().equals("holo") && decoded.plane().equals(plane.toTag()), "Plane packets preserve scope, node identity, angle and dimensions");
            var command = new CompoundTag(); command.putString("Action", "text"); command.putString("Text", "typed value");
            AccHologramControlPayload.STREAM_CODEC.encode(buffer, new AccHologramControlPayload(owner, "holo", "existing-button", command));
            var input = AccHologramControlPayload.STREAM_CODEC.decode(buffer);
            check(input.command().equals(command) && input.target().equals(owner) && input.interactionId().equals("existing-button"), "Direct widget input packets retain identity and contents");
        }finally{buffer.release();}
        var lockGraph = new AdvancedGraphDocument();
        lockGraph.variables().put("freeze", AdvancedGraphDocument.Value.bool(false));
        var variableData = new CompoundTag(); variableData.putString("Variable", "freeze");
        var variable = new AdvancedGraphDocument.Node("lock-source", "variable_get", "Lock", 0, 0, variableData);
        lockGraph.nodes().add(variable); lockGraph.nodes().add(node);
        lockGraph.edges().add(new AdvancedGraphDocument.Edge("lock-wire", variable.id(), "value", node.id(), "locked"));
        var runtime = new GraphRuntime(null); runtime.compile(lockGraph); runtime.sampleRuntimePorts(null);
        check(!AdvancedDisplayWidgets.hologramLocked(node, port -> runtime.liveInput(node.id(), port)), "A live false signal permits wrench editing");
        lockGraph.variables().put("freeze", AdvancedGraphDocument.Value.bool(true)); runtime.sampleRuntimePorts(null);
        check(AdvancedDisplayWidgets.hologramLocked(node, port -> runtime.liveInput(node.id(), port)), "A live true signal locks wrench editing without recompiling the graph");
        lockGraph.variables().put("freeze", AdvancedGraphDocument.Value.bool(false)); runtime.sampleRuntimePorts(null);
        check(!AdvancedDisplayWidgets.hologramLocked(node, port -> runtime.liveInput(node.id(), port)), "A live false signal unlocks editing again");
        node.data().getCompound("Defaults").put("locked", AdvancedGraphDocument.Value.bool(true).toTag());
        var savedLock = AdvancedGraphDocument.fromTag(graph.toTag()).nodes().getFirst();
        check(AdvancedDisplayWidgets.hologramLocked(savedLock, port -> AdvancedGraphDocument.Value.fromTag(savedLock.data().getCompound("Defaults").getCompound(port))),
                "Authored lock state survives graph save/reload");
        var lightGraph = new AdvancedGraphDocument();
        lightGraph.variables().put("glow", AdvancedGraphDocument.Value.bool(true));
        var lightSourceData = new CompoundTag(); lightSourceData.putString("Variable", "glow");
        var lightSource = new AdvancedGraphDocument.Node("light-source", "variable_get", "Emissive", 0, 0, lightSourceData);
        lightGraph.nodes().add(lightSource); lightGraph.nodes().add(node);
        lightGraph.edges().add(new AdvancedGraphDocument.Edge("light-wire", lightSource.id(), "value", node.id(), "emissive"));
        var lightRuntime = new GraphRuntime(null); lightRuntime.compile(lightGraph); lightRuntime.sampleRuntimePorts(null);
        check(AdvancedDisplayWidgets.hologramEmissive(node, port -> lightRuntime.liveInput(node.id(), port)), "A live true signal enables emissive rendering");
        lightGraph.variables().put("glow", AdvancedGraphDocument.Value.bool(false)); lightRuntime.sampleRuntimePorts(null);
        check(!AdvancedDisplayWidgets.hologramEmissive(node, port -> lightRuntime.liveInput(node.id(), port)), "A live false signal disables emissive rendering without recompilation");
        node.data().getCompound("Defaults").put("emissive", AdvancedGraphDocument.Value.bool(false).toTag());
        var reloaded = AdvancedGraphDocument.fromTag(graph.toTag()).nodes().getFirst();
        check(!AdvancedDisplayWidgets.hologramEmissive(reloaded, port -> AdvancedGraphDocument.Value.fromTag(reloaded.data().getCompound("Defaults").getCompound(port))),
                "Non-emissive configuration survives graph save/reload");
        AdvancedDisplayWidgets.migrate(reloaded, new ArrayList<>());
        check(!AdvancedGraphDocument.Value.fromTag(reloaded.data().getCompound("Defaults").getCompound("emissive")).asBoolean(),
                "Repeated migration preserves a configured non-emissive value");
        System.out.println("Hologram workflow checks passed: " + checks);
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
