package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import net.minecraft.nbt.CompoundTag;

import java.lang.management.ManagementFactory;
import java.lang.reflect.*;
import java.util.*;

// Compare event-driven observation with the original complete preview evaluation.
public final class GraphObservationRuntimeChecks{
    private static int checks, types;
    private static Method programFor, value, output, putInput, putOutput;
    private static Constructor<?> frame;

    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var loaded = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class); loaded.setAccessible(true);
        loaded.invoke(net.neoforged.fml.ModList.get(), List.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        programFor = GraphRuntime.class.getDeclaredMethod("programFor", AdvancedGraphDocument.class); programFor.setAccessible(true);
        Class<?> program = programFor.getReturnType();
        Class<?> node = Arrays.stream(GraphRuntime.class.getDeclaredClasses()).filter(type -> type.getSimpleName().equals("NodeInstruction")).findFirst().orElseThrow();
        Class<?> frameType = Arrays.stream(GraphRuntime.class.getDeclaredClasses()).filter(type -> type.getSimpleName().equals("Frame")).findFirst().orElseThrow();
        frame = frameType.getDeclaredConstructor(GraphRuntime.class, program, boolean.class, boolean.class); frame.setAccessible(true);
        value = frameType.getDeclaredMethod("value", node, String.class, int[].class); value.setAccessible(true);
        output = frameType.getDeclaredMethod("output", node, String.class, int[].class); output.setAccessible(true);
        putInput = GraphRuntime.class.getDeclaredMethod("putLiveInput", String.class, AdvancedGraphDocument.Value.class); putInput.setAccessible(true);
        putOutput = GraphRuntime.class.getDeclaredMethod("putLiveOutput", String.class, AdvancedGraphDocument.Value.class); putOutput.setAccessible(true);
        transforms(); mixedGradients(); gradientEdits(); idle(); execution();
        System.out.println("Graph observation runtime checks passed: " + checks + " assertions across " + types + " node types");
    }

    private static AdvancedGraphDocument.Node node(String id, String type){
        return new AdvancedGraphDocument.Node(id, type, "", 0, 0, AdvancedGraphNodeFactory.createDefaultData(type, null));
    }

    private static AdvancedGraphDocument.Value sample(String type, int index){
        return switch(type){
            case "boolean" -> AdvancedGraphDocument.Value.bool(index % 2 == 0);
            case "string" -> AdvancedGraphDocument.Value.string(index % 2 == 0 ? "1,2,three" : "other");
            case "map", "list" -> {
                var tag = new CompoundTag();
                for(String key : List.of("x", "y", "z", "w", "0", "1")) tag.put(key, AdvancedGraphDocument.Value.number(index).toTag());
                yield new AdvancedGraphDocument.Value(type, tag);
            }
            default -> AdvancedGraphDocument.Value.number(index % 3 == 0 ? 0 : index % 2 == 0 ? -3 : .5);
        };
    }

    private static void reference(GraphRuntime engine, AdvancedGraphDocument graph) throws Exception{
        Object program = programFor.invoke(engine, graph);
        var nodes = program.getClass().getDeclaredMethod("nodes"); nodes.setAccessible(true);
        Object evaluation = frame.newInstance(engine, program, false, true);
        for(Object instruction : ((Map<?, ?>)nodes.invoke(program)).values()){
            var id = instruction.getClass().getDeclaredMethod("id"); id.setAccessible(true);
            for(boolean out : new boolean[]{false, true}){
                var ports = instruction.getClass().getDeclaredMethod(out ? "outputTypes" : "inputTypes"); ports.setAccessible(true);
                for(var port : ((Map<String, String>)ports.invoke(instruction)).entrySet()){
                    if("exec".equals(port.getValue())) continue;
                    Object val = (out ? output : value).invoke(evaluation, instruction, port.getKey(), new int[]{0});
                    (out ? putOutput : putInput).invoke(engine, id.invoke(instruction) + ":" + port.getKey(), val);
                }
            }
        }
    }

    private static void transforms() throws Exception{
        Method retained = GraphRuntime.class.getDeclaredMethod("retainsOutputs", String.class); retained.setAccessible(true);
        for(var definition : AdvancedGraphCatalog.registry().definitions()){
            boolean stateful = List.of("math_average", "math_delta", "math_peak_tracker", "step_response", "edge_detector", "smoothing", "pid", "adrc", "adrc_nth_order", "lqr").contains(definition.id());
            if(!(boolean)retained.invoke(null, definition.id()) && !stateful || AdvancedGraphCatalog.isNodeDisabled(definition.id())) continue;
            types++;
            var graph = new AdvancedGraphDocument(); var operation = node("operation", definition.id()); graph.nodes().add(operation);
            var ports = AdvancedGraphCatalog.inputs(operation);
            for(var port : ports.entrySet()){
                if("exec".equals(port.getValue())) continue;
                var source = node("input_" + port.getKey(), "variable_get"); source.data().putString("Variable", port.getKey());
                graph.nodes().add(source); graph.variables().put(port.getKey(), sample(port.getValue(), 1));
                graph.edges().add(new AdvancedGraphDocument.Edge("edge" + graph.edges().size(), source.id(), "value", operation.id(), port.getKey()));
            }
            for(boolean simulation : new boolean[]{false, true}){
                var previous = graph.copy(); var actual = new GraphRuntime(null, simulation); var expected = new GraphRuntime(null, simulation);
                actual.compile(graph); expected.compile(previous);
                for(int step = 0; step < 8; step++){
                    for(var port : ports.entrySet()) if(!"exec".equals(port.getValue())){
                        var val = sample(port.getValue(), step / 2); graph.variables().put(port.getKey(), val); previous.variables().put(port.getKey(), val);
                    }
                    actual.sampleRuntimePorts(null); reference(expected, previous);
                    for(var port : AdvancedGraphCatalog.outputs(operation).entrySet()) if(!"exec".equals(port.getValue())){
                        var left = actual.liveOutput("operation", port.getKey()); var right = expected.liveOutput("operation", port.getKey());
                        check(Objects.equals(left, right) || left != null && right != null && left.toTag().toString().equals(right.toTag().toString()),
                                definition.id() + "." + port.getKey() + " retains preview values, simulation=" + simulation + " step=" + step + ": " + left + " / " + right);
                    }
                    check(actual.createShutdownSnapshot().getCompound("State").equals(expected.createShutdownSnapshot().getCompound("State")), "Observation preserves stored runtime state");
                }
                actual.clear(); expected.clear();
            }
        }
        check(types >= 80, "Every registered pure transform is covered");
    }

    private static void mixedGradients() throws Exception{
        var graph = new AdvancedGraphDocument(); var source = node("motion", "variable_get"); source.data().putString("Variable", "motion"); graph.nodes().add(source);
        graph.variables().put("motion", AdvancedGraphDocument.Value.number(0));
        for(int index = 0; index < 32; index++){
            var gradient = node("gradient" + index, "createthrusters:gradient");
            var stops = new ArrayList<com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Stop>();
            for(int stop = 0; stop < 16; stop++) stops.add(new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Stop(stop / 15f, (stop * 0x123457 + index * 0x10203) & 0xFFFFFF));
            gradient.data().put(com.rieno.gadgetsandgizmos.lib.graph.GradientGraphNode.PRESET,
                    new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset(com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Mode.GRADIENT, 0, stops, false).write());
            var map = node("map" + index, "map_create");
            map.data().getCompound(AdvancedGraphCatalog.INPUT_LABELS_TAG).putString("field_1", "ramp");
            graph.nodes().addAll(List.of(gradient, map));
            if(index < 16) graph.edges().add(new AdvancedGraphDocument.Edge("position" + index, "motion", "value", gradient.id(), "value"));
            graph.edges().add(new AdvancedGraphDocument.Edge("map" + index, gradient.id(), "gradient", map.id(), "field_1"));
        }
        for(boolean simulation : new boolean[]{false, true}){
            var previous = graph.copy(); var actual = new GraphRuntime(null, simulation); var expected = new GraphRuntime(null, simulation);
            actual.compile(graph); expected.compile(previous);
            for(int tick = 0; tick < 120; tick++){
                var motion = AdvancedGraphDocument.Value.number(tick / 3 % 101); graph.variables().put("motion", motion); previous.variables().put("motion", motion);
                var before = actual.createShutdownSnapshot().getCompound("State");
                actual.sampleRuntimePorts(null); reference(expected, previous);
                for(int index = 0; index < 32; index++){
                    for(String port : List.of("color", "gradient")) check(Objects.equals(actual.liveOutput("gradient" + index, port), expected.liveOutput("gradient" + index, port)), "Mixed 16-stop gradients match complete sampling for " + port);
                    check(Objects.equals(actual.liveOutput("map" + index, "map"), expected.liveOutput("map" + index, "map")), "Nested gradient maps preserve complete values across changed and unchanged inputs");
                    check(actual.liveOutput("map" + index, "map").payload().getCompound("ramp").getCompound("Payload").size() == 100, "Nested maps carry the full hundred-sample gradient");
                }
                check(actual.createShutdownSnapshot().getCompound("State").equals(before), "Expensive previews preserve execution state");
            }
            actual.clear(); expected.clear();
        }
        System.out.println("Mixed gradient parity passed: 32 gradients, 16 stops, 100 samples, nested maps, 120 ticks in applied and simulated runtimes");
    }

    private static void gradientEdits(){
        for(boolean simulation : new boolean[]{false, true}){
            var graph = new AdvancedGraphDocument(); var gradient = node("gradient", "createthrusters:gradient"); graph.nodes().add(gradient);
            var engine = new GraphRuntime(null, simulation); engine.compile(graph); engine.sampleRuntimePorts(null);
            var original = engine.liveOutput("gradient", "gradient");
            for(int edit = 0; edit < 4; edit++){
                var next = graph.copy(); int color = 0x123456 + edit * 0x10203;
                var preset = new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset(com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Mode.GRADIENT, 0,
                        List.of(new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Stop(0, color), new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Stop(1, color)), false);
                next.nodes().getFirst().data().put(com.rieno.gadgetsandgizmos.lib.graph.GradientGraphNode.PRESET, preset.write()); next.setRevision(graph.revision() + 1);
                if(simulation) engine.replaceSimulationGraph(graph, next); else engine.compile(next);
                graph = next; engine.sampleRuntimePorts(null);
                check(engine.liveOutput("gradient", "color").asNumber() == (0xFF000000 | color), "Applied and simulated preset edits invalidate compiled gradient colors");
                var expected = GraphRuntime.fromLibraryValue(com.rieno.gadgetsandgizmos.lib.graph.GradientGraphNode.execute(graph.nodes().getFirst().data(), 0).get("gradient"));
                check(Objects.equals(engine.liveOutput("gradient", "gradient"), expected), "Preset edits replace every cached sample without stale values");
                check(!Objects.equals(original, engine.liveOutput("gradient", "gradient")), "Later preset edits preserve previously published immutable values");
            }
            engine.clear();
        }
    }

    private static void idle() throws Exception{
        var graph = new AdvancedGraphDocument();
        for(int idx = 0; idx < 512; idx++){
            var node = node("constant" + idx, "constant_number"); node.data().putDouble("Value", idx); graph.nodes().add(node);
        }
        var actual = new GraphRuntime(null); var expected = new GraphRuntime(null);
        actual.compile(graph); expected.compile(graph.copy()); var roots = graph.nodes().stream().map(AdvancedGraphDocument.Node::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
        Object first = new Object(), second = new Object();
        actual.sampleRuntimePorts(first, null, roots); actual.sampleRuntimePorts(second, null, roots);
        long refreshes = actual.observationRefreshes();
        long[] bytes = new long[2], nanos = new long[2];
        var bean = ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean memory ? memory : null;
        if(bean != null) bean.setThreadAllocatedMemoryEnabled(true);
        for(int mode = 0; mode < 2; mode++){
            long startBytes = bean == null ? 0 : bean.getThreadAllocatedBytes(Thread.currentThread().threadId()); long start = System.nanoTime();
            for(int tick = 0; tick < 100; tick++){
                if(mode == 0){ actual.sampleRuntimePorts(first, null, roots); actual.sampleRuntimePorts(second, null, roots); }
                else reference(expected, graph);
            }
            nanos[mode] = (System.nanoTime() - start) / 100;
            bytes[mode] = bean == null ? 0 : (bean.getThreadAllocatedBytes(Thread.currentThread().threadId()) - startBytes) / 100;
        }
        check(actual.observationRefreshes() == refreshes, "Two open editors perform zero repeated evaluations across 512 constants");
        check(actual.liveOutput("constant511", "value").asNumber() == 511, "Disconnected values remain populated");
        if(bean != null) check(bytes[0] * 10 < bytes[1], "Idle observation avoids graph-wide allocation");
        actual.releaseRuntimePorts(first); actual.releaseRuntimePorts(second);
        System.out.println("512-node observation bytes/tick (two readers vs full reference): " + bytes[0] + " vs " + bytes[1] + "; nanos/tick " + nanos[0] + " vs " + nanos[1]);
        actual.clear(); expected.clear();
    }

    private static void execution() throws Exception{
        var graph = new AdvancedGraphDocument(); graph.nodes().add(node("tick", "event_tick")); graph.nodes().add(node("count", "count"));
        graph.edges().add(new AdvancedGraphDocument.Edge("wire", "tick", "exec", "count", "exec"));
        var actual = new GraphRuntime(null); var expected = new GraphRuntime(null);
        actual.compile(graph); expected.compile(graph.copy());
        for(int tick = 0; tick < 100; tick++){
            actual.tick(graph, false); expected.tick(graph, false);
            var before = actual.createShutdownSnapshot().getCompound("State");
            actual.sampleRuntimePorts(null);
            check(actual.createShutdownSnapshot().getCompound("State").equals(before), "Opening the editor never advances stateful nodes");
            check(actual.createShutdownSnapshot().getCompound("State").equals(expected.createShutdownSnapshot().getCompound("State")), "Observed and unobserved execution remain identical");
        }
        actual.clear(); expected.clear();
    }

    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
}
