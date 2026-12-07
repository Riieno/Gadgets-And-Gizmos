package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.graph.GraphNodeDefinition;
import net.minecraft.nbt.CompoundTag;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;

// Compare retained execution with frame-only execution across data, pulses and saved documents.
public final class GraphIncrementalRuntimeChecks{
    private static int checks, pureTypes;
    private static Method programFor, tickProgram, output, programNode, policy;
    private static Constructor<?> frameConstructor;
    private static Field retained;
    private static volatile Object sink;

    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var loaded = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class);
        loaded.setAccessible(true); loaded.invoke(net.neoforged.fml.ModList.get(), List.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        initialize();
        passiveNodes(); statefulNodes(); pulses(); flows(); stateWrites(); lazyBranches(); cycles(); saveReload(); allocation(); deprecation();
        System.out.println("Graph incremental runtime checks passed: " + checks + " assertions across " + pureTypes + " pure node types");
    }

    private static void initialize() throws Exception{
        programFor = GraphRuntime.class.getDeclaredMethod("programFor", AdvancedGraphDocument.class); programFor.setAccessible(true);
        tickProgram = GraphRuntime.class.getDeclaredMethod("tickProgram", programFor.getReturnType(), long.class, boolean.class); tickProgram.setAccessible(true);
        programNode = programFor.getReturnType().getDeclaredMethod("node", String.class); programNode.setAccessible(true);
        Class<?> node = programNode.getReturnType();
        Class<?> frame = Arrays.stream(GraphRuntime.class.getDeclaredClasses()).filter(type -> type.getSimpleName().equals("Frame")).findFirst().orElseThrow();
        frameConstructor = frame.getDeclaredConstructor(GraphRuntime.class, programFor.getReturnType()); frameConstructor.setAccessible(true);
        output = frame.getDeclaredMethod("output", node, String.class, int[].class); output.setAccessible(true);
        retained = node.getDeclaredField("retainsOutputs"); retained.setAccessible(true);
        policy = GraphRuntime.class.getDeclaredMethod("retainsOutputs", String.class); policy.setAccessible(true);
    }

    private static AdvancedGraphDocument.Node node(String id, String type){
        return new AdvancedGraphDocument.Node(id, type, "", 0, 0, AdvancedGraphNodeFactory.createDefaultData(type, null));
    }
    private static void wire(AdvancedGraphDocument graph, String from, String output, String to, String input){
        graph.edges().add(new AdvancedGraphDocument.Edge("edge" + graph.edges().size(), from, output, to, input));
    }
    private static void value(AdvancedGraphDocument.Node node, String port, AdvancedGraphDocument.Value value){
        var defaults = node.data().getCompound("Defaults"); defaults.put(port, value.toTag()); node.data().put("Defaults", defaults);
    }
    private static AdvancedGraphDocument.Value sample(String type, int index){
        return switch(type){
            case "boolean" -> AdvancedGraphDocument.Value.bool(index % 2 == 0);
            case "string" -> AdvancedGraphDocument.Value.string(index % 2 == 0 ? "1,2,three" : "other");
            case "map", "list" -> {
                var tag = new CompoundTag();
                for(String key : List.of("x", "y", "z", "w", "0", "1")) tag.put(key, AdvancedGraphDocument.Value.number(index + 1).toTag());
                yield new AdvancedGraphDocument.Value(type, tag);
            }
            default -> AdvancedGraphDocument.Value.number(new double[]{0, 1, -3, .5, 7, Double.NaN, Double.POSITIVE_INFINITY, 2}[index % 8]);
        };
    }

    private static final class Fixture implements AutoCloseable{
        final AdvancedGraphDocument graph, previous;
        final GraphRuntime runtime = new GraphRuntime(null), reference = new GraphRuntime(null);
        Object program, previousProgram;
        long time;
        Fixture(AdvancedGraphDocument graph) throws Exception{
            this.graph = graph;
            previous = new AdvancedGraphDocument();
            for(var source : graph.nodes()) previous.nodes().add(new AdvancedGraphDocument.Node(source.id(), source.type(), source.label(), source.x(), source.y(), source.data().copy()));
            previous.edges().addAll(graph.edges()); previous.variables().putAll(graph.variables()); previous.setRevision(graph.revision());
            compile();
        }
        void compile() throws Exception{
            program = programFor.invoke(runtime, graph); previousProgram = programFor.invoke(reference, previous);
            for(var source : previous.nodes()) retained.setBoolean(programNode.invoke(previousProgram, source.id()), false);
        }
        AdvancedGraphDocument.Value read(GraphRuntime engine, Object compiled, Object frame, String id, String port) throws Exception{
            return (AdvancedGraphDocument.Value)output.invoke(frame, programNode.invoke(compiled, id), port, new int[]{0});
        }
        AdvancedGraphDocument.Value compare(String id, String port) throws Exception{
            var actual = read(runtime, program, frameConstructor.newInstance(runtime, program), id, port);
            var expected = read(reference, previousProgram, frameConstructor.newInstance(reference, previousProgram), id, port);
            check(actual.equals(expected) || actual.toTag().toString().equals(expected.toTag().toString()),
                    graph.nodes().stream().filter(node -> node.id().equals(id)).findFirst().orElseThrow().type()
                            + "." + port + " preserves frame-only output: " + actual + " / " + expected);
            return actual;
        }
        void variable(String name, AdvancedGraphDocument.Value value){ graph.variables().put(name, value); previous.variables().put(name, value); }
        void enqueue(String event){ runtime.enqueue(event); reference.enqueue(event); }
        void tick(String... events) throws Exception{
            for(String event : events) enqueue(event);
            tickProgram.invoke(runtime, program, ++time, false); tickProgram.invoke(reference, previousProgram, time, false);
            var actual = runtime.createShutdownSnapshot(); var expected = reference.createShutdownSnapshot();
            for(String key : List.of("State", "LiveInputs", "LiveOutputs", "ExecutionPulses", "Events", "Scheduled"))
                check(Objects.equals(actual.get(key), expected.get(key)) || Objects.toString(actual.get(key)).equals(Objects.toString(expected.get(key))),
                        graph.nodes().getFirst().type() + " identical " + key + " after events at tick " + time
                                + "\nActual: " + actual.get(key) + "\nExpected: " + expected.get(key));
        }
        @Override public void close(){ runtime.clear(); reference.clear(); }
    }

    private static void passiveNodes() throws Exception{
        for(GraphNodeDefinition definition : AdvancedGraphCatalog.registry().definitions()){
            if(!(boolean)policy.invoke(null, definition.id()) || AdvancedGraphCatalog.isNodeDisabled(definition.id())) continue;
            pureTypes++;
            var graph = new AdvancedGraphDocument(); var operation = node("op", definition.id()); graph.nodes().add(operation);
            var inputs = AdvancedGraphCatalog.inputs(operation);
            inputs.forEach((port, type) -> {
                if("exec".equals(type)) return;
                var source = node("input_" + port, "variable_get"); source.data().putString("Variable", port); graph.nodes().add(source);
                graph.variables().put(port, sample(type, 1)); wire(graph, source.id(), "value", "op", port);
            });
            try(var fixture = new Fixture(graph)){
                for(int iteration = 0; iteration < 10; iteration++){
                    if(iteration > 1) for(var input : inputs.entrySet()) if(!"exec".equals(input.getValue()))
                        fixture.variable(input.getKey(), sample(input.getValue(), iteration - 2));
                    for(var port : AdvancedGraphCatalog.outputs(operation).entrySet()) if(!"exec".equals(port.getValue())) fixture.compare("op", port.getKey());
                }
            }
        }
        check(pureTypes >= 80, "The suite exercises every registered retained transform, including library math nodes");
    }

    private static void statefulNodes() throws Exception{
        for(String type : List.of("math_average", "math_delta", "math_peak_tracker", "step_response", "edge_detector", "smoothing")){
            check(!(boolean)policy.invoke(null, type), "Stateful math remains non-retained: " + type);
            var graph = new AdvancedGraphDocument(); var operation = node("op", type); var source = node("source", "variable_get");
            source.data().putString("Variable", "input"); graph.nodes().addAll(List.of(source, operation)); graph.variables().put("input", AdvancedGraphDocument.Value.number(1));
            wire(graph, "source", "value", "op", type.startsWith("math_") ? "In" : "value");
            try(var fixture = new Fixture(graph)){
                for(int idx = 0; idx < 16; idx++){
                    fixture.variable("input", AdvancedGraphDocument.Value.number(idx < 4 ? 1 : idx < 10 ? 9 : 2));
                    for(var port : AdvancedGraphCatalog.outputs(operation).entrySet()) if(!"exec".equals(port.getValue())) fixture.compare("op", port.getKey());
                    check(fixture.runtime.createShutdownSnapshot().getCompound("State").equals(fixture.reference.createShutdownSnapshot().getCompound("State")), "Stateful sampling cadence is preserved: " + type);
                }
            }
        }
    }

    private static AdvancedGraphDocument counterGraph(String sourceType){
        var graph = new AdvancedGraphDocument(); var source = node("source", sourceType);
        source.data().putString("Event", "pulse"); source.data().putString("BindingId", "test"); source.data().putString("Variable", "input");
        var counter = node("counter", "count"); value(counter, "step", AdvancedGraphDocument.Value.number(1));
        var input = node("input", "variable_get"); input.data().putString("Variable", "input");
        var math = node("math", "add"); value(math, "b", AdvancedGraphDocument.Value.number(1));
        graph.variables().put("input", AdvancedGraphDocument.Value.number(0)); graph.nodes().addAll(List.of(source, counter, input, math));
        wire(graph, "input", "value", "math", "a"); wire(graph, "math", "value", "counter", "step"); wire(graph, "source", "exec", "counter", "exec");
        return graph;
    }

    private static void pulses() throws Exception{
        for(String type : List.of("event_tick", "event_periodic", "event_graph_ready", "event_trigger", "event_value_change", "pulse_on_change", "pulse_if",
                "event_variable_change", "event_named_controller", "event_physical_interaction", "watch_chat",
                "controller_channel_input", "gamepad_input", "local_redstone_input", "wireless_frequency_input")){
            var graph = counterGraph(type);
            if(type.equals("watch_chat")) value(graph.nodes().getFirst(), "start_word", AdvancedGraphDocument.Value.string("pulse"));
            if(type.equals("event_value_change") || type.equals("pulse_on_change")) wire(graph, "input", "value", "source", "value");
            if(type.equals("pulse_if")){
                wire(graph, "input", "value", "source", "a"); value(graph.nodes().getFirst(), "b", AdvancedGraphDocument.Value.number(1));
            }
            try(var fixture = new Fixture(graph)){
                for(int idx = 0; idx < (type.equals("event_periodic") ? 40 : 12); idx++){
                    fixture.variable("input", AdvancedGraphDocument.Value.number(idx / 3));
                    if(type.equals("watch_chat")){
                        fixture.runtime.enqueueChatMessage(fixture.graph, "pulse argument", null);
                        fixture.reference.enqueueChatMessage(fixture.previous, "pulse argument", null);
                    }
                    String event = switch(type){
                        case "event_trigger" -> "pulse";
                        case "event_key" -> idx % 2 == 0 ? "key:test:pressed" : "key:test:released";
                        case "event_variable_change" -> "variable:input";
                        case "event_named_controller" -> "named:pulse";
                        case "event_physical_interaction" -> "physical_interaction";
                        case "watch_chat" -> "unrelated";
                        case "controller_channel_input", "gamepad_input", "local_redstone_input", "wireless_frequency_input" -> "input:test:active";
                        default -> "unrelated";
                    };
                    fixture.tick(event, event);
                }
                if(type.equals("event_trigger")) check(fixture.runtime.liveOutput("counter", "value").asNumber() == 60,
                        "Repeated identical event pulses remain distinct even when their math inputs are cached");
                var count = fixture.runtime.liveOutput("counter", "value");
                check(count != null && count.asNumber() > 0, "The generator actually delivered pulses: " + type);
            }
        }
    }

    private static void flows() throws Exception{
        for(String type : List.of("delay", "debounce", "timer", "bounded_loop", "do_n", "flip_flop", "latch", "gate", "branch", "parallel_execution", "sequenced_execution", "exec_combine", "curve", "lerp", "ramp", "smoothing")){
            var graph = counterGraph("event_trigger"); graph.edges().removeIf(edge -> edge.fromNode().equals("source"));
            var flow = node("flow", type); graph.nodes().add(flow);
            value(flow, "ticks", AdvancedGraphDocument.Value.number(2)); value(flow, "duration", AdvancedGraphDocument.Value.number(2));
            value(flow, "iterations", AdvancedGraphDocument.Value.number(3)); value(flow, "count", AdvancedGraphDocument.Value.number(2));
            value(flow, "condition", AdvancedGraphDocument.Value.bool(true)); value(flow, "open", AdvancedGraphDocument.Value.bool(true));
            String incoming = type.equals("timer") ? "start" : "exec";
            wire(graph, "source", "exec", "flow", incoming);
            for(var port : AdvancedGraphCatalog.outputs(flow).entrySet()) if("exec".equals(port.getValue())) wire(graph, "flow", port.getKey(), "counter", "exec");
            try(var fixture = new Fixture(graph)){
                fixture.tick("pulse", "pulse"); for(int idx = 0; idx < 10; idx++) fixture.tick();
                fixture.tick("pulse"); for(int idx = 0; idx < 10; idx++) fixture.tick();
            }
        }
    }

    private static void lazyBranches() throws Exception{
        var graph = new AdvancedGraphDocument(); var branch = node("branch", "data_branch");
        var condition = node("condition", "variable_get"); var moving = node("moving", "math_delta");
        condition.data().putString("Variable", "condition"); value(moving, "In", AdvancedGraphDocument.Value.number(9));
        graph.nodes().addAll(List.of(branch, condition, moving)); graph.variables().put("condition", AdvancedGraphDocument.Value.bool(true));
        wire(graph, "condition", "value", "branch", "condition"); wire(graph, "moving", "value", "branch", "true");
        try(var fixture = new Fixture(graph)){
            fixture.compare("branch", "value"); fixture.variable("condition", AdvancedGraphDocument.Value.bool(false)); fixture.compare("branch", "value");
            check(fixture.runtime.createShutdownSnapshot().getCompound("State").equals(fixture.reference.createShutdownSnapshot().getCompound("State")), "Validation never samples an inactive stateful branch");
            fixture.variable("condition", AdvancedGraphDocument.Value.bool(true)); fixture.compare("branch", "value");
        }
    }

    private static void stateWrites() throws Exception{
        var graph = new AdvancedGraphDocument(); var trigger = node("trigger", "event_trigger"); trigger.data().putString("Event", "pulse");
        var before = node("before", "lerp"); var counter = node("counter", "count"); var after = node("after", "lerp"); var math = node("math", "add");
        value(before, "amount", AdvancedGraphDocument.Value.number(1)); value(after, "amount", AdvancedGraphDocument.Value.number(1));
        value(math, "b", AdvancedGraphDocument.Value.number(1)); graph.nodes().addAll(List.of(trigger, before, counter, after, math));
        wire(graph, "trigger", "exec", "before", "exec"); wire(graph, "before", "exec", "counter", "exec"); wire(graph, "counter", "exec", "after", "exec");
        wire(graph, "counter", "value", "math", "a"); wire(graph, "math", "value", "before", "b"); wire(graph, "math", "value", "after", "b");
        try(var fixture = new Fixture(graph)){
            for(int tick = 1; tick <= 10; tick++){
                fixture.tick("pulse");
                check(fixture.runtime.liveOutput("before", "value").asNumber() == tick, "The first branch samples state before its write");
                check(fixture.runtime.liveOutput("after", "value").asNumber() == tick + 1,
                        "An in-frame state write invalidates already-read math before the next branch: " + fixture.runtime.createShutdownSnapshot());
            }
        }
        var mutable = new AdvancedGraphDocument(); var source = node("input", "variable_get"); source.data().putString("Variable", "map");
        var split = node("split", "map_get"); value(split, "key", AdvancedGraphDocument.Value.string("x")); mutable.nodes().addAll(List.of(source, split)); wire(mutable, "input", "value", "split", "map");
        var payload = new CompoundTag(); payload.put("x", AdvancedGraphDocument.Value.number(1).toTag());
        mutable.variables().put("map", AdvancedGraphDocument.Value.map(payload));
        try(var fixture = new Fixture(mutable)){
            fixture.compare("split", "value");
            fixture.graph.variables().get("map").payload().put("x", AdvancedGraphDocument.Value.number(8).toTag());
            check(fixture.compare("split", "value").asNumber() == 8, "In-place source payload edits produce a real data delta");
        }
    }

    private static void cycles() throws Exception{
        var graph = new AdvancedGraphDocument(); graph.nodes().addAll(List.of(node("a", "add"), node("b", "add")));
        wire(graph, "a", "value", "b", "a"); wire(graph, "b", "value", "a", "a");
        try(var fixture = new Fixture(graph)){ for(int idx = 0; idx < 4; idx++) fixture.compare("a", "value"); }
    }

    private static void saveReload() throws Exception{
        var graph = counterGraph("event_tick");
        var loaded = AdvancedGraphDocument.fromTag(graph.toTag());
        check(loaded.nodes().getFirst().type().equals("event_tick"), "Legacy node identifiers survive save/load");
        var key = AdvancedGraphDocument.fromTag(counterGraph("event_key").toTag());
        check(key.nodes().getFirst().type().equals("controller_channel_input"), "Legacy key generators retain their existing channel-input migration");
        try(var fixture = new Fixture(key)){
            fixture.tick("input:test:active", "input:test:active");
            check(fixture.runtime.liveOutput("counter", "value").asNumber() == 2, "Migrated legacy key graphs retain repeated pulse delivery");
        }
        try(var fixture = new Fixture(loaded)){
            fixture.tick(); fixture.tick();
            check(fixture.runtime.liveOutput("counter", "value").asNumber() == 2, "Saved deprecated On Update graphs continue executing");
            fixture.graph.nodes().stream().filter(node -> node.id().equals("math")).findFirst().orElseThrow().data().getCompound("Defaults").put("b", AdvancedGraphDocument.Value.number(8).toTag());
            fixture.previous.nodes().stream().filter(node -> node.id().equals("math")).findFirst().orElseThrow().data().getCompound("Defaults").put("b", AdvancedGraphDocument.Value.number(8).toTag());
            fixture.graph.setRevision(fixture.graph.revision() + 1); fixture.previous.setRevision(fixture.previous.revision() + 1); fixture.compile();
            fixture.compare("math", "value");
            var state = fixture.runtime.createShutdownSnapshot(); fixture.runtime.restoreShutdownSnapshot(state); fixture.compare("math", "value");
        }
    }

    private static void allocation() throws Exception{
        var graph = new AdvancedGraphDocument(); var source = node("source", "variable_get"); source.data().putString("Variable", "input");
        graph.variables().put("input", AdvancedGraphDocument.Value.number(2)); graph.nodes().add(source);
        for(int idx = 0; idx < 100; idx++){
            var operation = node("n" + idx, "add"); value(operation, "b", AdvancedGraphDocument.Value.number(1)); graph.nodes().add(operation);
            wire(graph, idx == 0 ? "source" : "n" + (idx - 1), "value", operation.id(), "a");
        }
        try(var fixture = new Fixture(graph)){
            var first = fixture.compare("n99", "value");
            check(first == fixture.compare("n99", "value"), "Unchanged passive chains retain their actual result object");
            for(int idx = 0; idx < 100; idx++) fixture.compare("n99", "value");
            if(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean && bean.isThreadAllocatedMemorySupported()){
                bean.setThreadAllocatedMemoryEnabled(true); long thread = Thread.currentThread().threadId();
                long[] bytes = new long[2];
                for(int engine = 0; engine < 2; engine++){
                    var runtime = engine == 0 ? fixture.runtime : fixture.reference; var compiled = engine == 0 ? fixture.program : fixture.previousProgram;
                    long start = bean.getThreadAllocatedBytes(thread);
                    for(int idx = 0; idx < 200; idx++) sink = fixture.read(runtime, compiled, frameConstructor.newInstance(runtime, compiled), "n99", "value");
                    bytes[engine] = (bean.getThreadAllocatedBytes(thread) - start) / 200;
                }
                check(bytes[0] * 2 < bytes[1], "Stable chains materially reduce allocation");
                System.out.println("100-node stable chain allocation: " + bytes[1] + " -> " + bytes[0] + " bytes/sample");
            }
            fixture.variable("input", AdvancedGraphDocument.Value.number(7)); check(fixture.compare("n99", "value").asNumber() == 107, "Source deltas invalidate the entire dependent chain");
        }
    }

    private static void deprecation(){
        check(!AdvancedGraphCatalog.registry().deprecated("event_periodic") && AdvancedGraphCatalog.editorDefinition("event_periodic") != null, "On Interval remains available in the editor");
        for(String type : List.of("event_tick")){
            check(AdvancedGraphCatalog.get(type) != null, "Deprecated runtime schemas remain registered");
            check(AdvancedGraphCatalog.registry().deprecated(type), "Legacy event is deprecated");
            check(AdvancedGraphCatalog.editorDefinition(type) == null, "New creation has no editor schema");
            check(AdvancedGraphCatalog.all().stream().noneMatch(definition -> definition.id().equals(type)), "Deprecated events cannot be searched in the node library");
            check(AdvancedGraphCatalog.displayName(type).endsWith(" [DEPRECATED]"), "Default title includes the requested uppercase badge");
            check(AdvancedGraphCatalog.registry().label(type, "My timer").equals("My timer [DEPRECATED]"), "Custom title includes the badge");
            check(AdvancedGraphCatalog.registry().label(type, "My timer [DEPRECATED]").equals("My timer [DEPRECATED]"), "Badges are not duplicated");
            check(AdvancedGraphCatalog.deprecationMessage(type).contains("use On Value Change or another event node instead"), "Warning contains the requested replacement guidance");
        }
    }
    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
}
