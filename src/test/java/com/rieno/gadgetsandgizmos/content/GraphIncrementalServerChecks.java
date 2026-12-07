package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.graph.GraphValue;
import com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode;
import com.rieno.gadgetsandgizmos.lib.graph.edit.GraphMutation;
import com.rieno.gadgetsandgizmos.lib.script.*;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.lang.reflect.Method;
import java.util.*;

// Exercise world-backed event data, script requests and authoritative creation in a disposable server.
@EventBusSubscriber(modid = "createthrusters")
public final class GraphIncrementalServerChecks{
    private static int checks;
    private static Method programFor, tickProgram;
    private static Runtime cadence;
    private static AdvancedGraphDocument cadenceGraph;
    private static int cadenceTicks, intervalPulses;

    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!Boolean.getBoolean("gadgetsngizmos.graphIncrementalChecks")) return;
        try{
            programFor = GraphRuntime.class.getDeclaredMethod("programFor", AdvancedGraphDocument.class); programFor.setAccessible(true);
            tickProgram = GraphRuntime.class.getDeclaredMethod("tickProgram", programFor.getReturnType(), long.class, boolean.class); tickProgram.setAccessible(true);
            var controller = new Host(event.getServer().overworld());
            events(controller); lua(controller); luaSchema(controller); luaLoop(controller); deprecated(controller);
            GraphStructuredServerChecks.run(event.getServer().overworld());
            publication(controller);
            cadence(controller);
        }catch(Throwable failure){
            com.mojang.logging.LogUtils.getLogger().error("GRAPH INCREMENTAL SERVER CHECKS FAILED", failure);
            event.getServer().halt(false);
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        if(cadence == null) return;
        try{
            long time = event.getServer().overworld().getGameTime();
            int period = ++cadenceTicks < 7 ? 8 : 11;
            cadenceGraph.variables().put("period", AdvancedGraphDocument.Value.number(period));
            if(cadenceTicks == 1){ cadence.engine.enqueue("pulse"); cadence.engine.enqueue("pulse"); }
            if(cadenceTicks == 8) cadence.engine.enqueue("pulse");
            cadence.tick(time);
            if(time % period == 0) intervalPulses++;
            check(count(cadence.engine, "update") == cadenceTicks, "Saved On Update fires exactly once each server tick");
            check(count(cadence.engine, "interval") == intervalPulses, "Saved On Interval preserves cadence after a cached period delta");
            check(count(cadence.engine, "ready") == 1, "On Graph Ready fires exactly once");
            if(cadenceTicks < 13) return;
            check(count(cadence.engine, "delay") == 3, "Delay preserves repeated scheduled pulses");
            check(count(cadence.engine, "debounce") == 2, "Debounce preserves its original event coalescing");
            check(count(cadence.engine, "timer") == 2, "Timer completes once per unexpired run");
            check(count(cadence.engine, "body") == 6 && count(cadence.engine, "complete") == 2, "Bounded loops retain body counts, completion and busy ownership");
            check(count(cadence.engine, "limited") == 2, "Do N retains its pulse limit");
            com.mojang.logging.LogUtils.getLogger().info("GRAPH INCREMENTAL SERVER CHECKS PASSED: {} assertions", checks);
        }catch(Throwable failure){
            com.mojang.logging.LogUtils.getLogger().error("GRAPH INCREMENTAL SERVER CHECKS FAILED", failure);
        }
        cadence.close(); cadence = null; event.getServer().halt(false);
    }

    private static double count(GraphRuntime runtime, String id){
        var value = runtime.liveOutput("count_" + id, "value"); return value == null ? 0 : value.asNumber();
    }

    private static void publication(Host controller) throws Exception{
        var graph = new AdvancedGraphDocument();
        for(int index = 0; index < 200; index++){
            var source = node("source" + index, "variable_get"); source.data().putString("Variable", source.id());
            var ports = new CompoundTag(); ports.putString("value", "number"); source.data().put("DynamicOutputs", ports);
            graph.nodes().add(source); graph.variables().put(source.id(), AdvancedGraphDocument.Value.number(0));
        }
        var trigger = node("burst", "event_trigger"); trigger.data().putString("Event", "burst");
        graph.nodes().addAll(List.of(trigger, node("counter", "count"))); wire(graph, "burst", "exec", "counter", "exec");
        var engine = controller.graphRuntimeForDraftSession(); engine.compile(graph); var program = programFor.invoke(engine, graph);
        var session = new AdvancedGraphDraftSession(controller, UUID.randomUUID());
        try{
            check(session.edit(-1, 0, true, graph.toTag()), "The active publication fixture opens an unchanged editor");
            session.observeNodes(graph.nodes().stream().map(AdvancedGraphDocument.Node::id).collect(java.util.stream.Collectors.toUnmodifiableSet()));
            session.tick(0); var previous = session.changes();
            for(int tick = 1; tick <= 20; tick++){
                for(int index = 0; index < 200; index++) graph.variables().put("source" + index, AdvancedGraphDocument.Value.number(tick));
                for(int pulse = 0; pulse < 32; pulse++) engine.enqueue("burst");
                tickProgram.invoke(engine, program, (long)tick, false); engine.sampleRuntimePorts(null);
                var expected = engine.runtimeChanges(previous.streamId(), previous.sequence(), Integer.MAX_VALUE,
                        event -> event.channel() != com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.VARIABLE);
                var actual = session.changes();
                check(expected.events().size() > 128, "The active workload exceeds the former publication cap");
                var latest = new java.util.HashMap<String, com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Event<AdvancedGraphDocument.Value>>();
                var publication = new java.util.ArrayList<com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Event<AdvancedGraphDocument.Value>>();
                for(var event : expected.events()){
                    if(event.channel() == com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.PULSE) publication.add(event);
                    else latest.put(event.channel() + "/" + event.key(), event);
                }
                publication.addAll(latest.values()); publication.sort(java.util.Comparator.comparingLong(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Event::sequence));
                check(!actual.reset() && actual.events().equals(publication) && actual.sequence() == expected.sequence(), "One GUI publication delivers every latest port value and every ordered pulse without a backlog");
                check(engine.runtimeChanges(previous.streamId(), previous.sequence(), Integer.MAX_VALUE,
                        event -> event.channel() != com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.VARIABLE).equals(expected), "GUI coalescing preserves complete execution history for independent readers");
                check(engine.liveOutput("counter", "value").asNumber() == tick * 32, "Observation preserves all repeated scheduled pulses: " + engine.liveOutput("counter", "value"));
                previous = actual;
            }
        }finally{ session.close(); engine.clear(); }
    }

    private static void counted(AdvancedGraphDocument graph, String source, String port, String counter){
        String id = "count_" + counter;
        graph.nodes().add(node(id, "count")); wire(graph, source, port, id, "exec");
    }

    private static void setting(AdvancedGraphDocument.Node node, String port, double value){
        var defaults = node.data().getCompound("Defaults"); defaults.put(port, AdvancedGraphDocument.Value.number(value).toTag()); node.data().put("Defaults", defaults);
    }

    private static void cadence(Host controller) throws Exception{
        var graph = new AdvancedGraphDocument(); cadenceGraph = graph;
        var update = node("update", "event_tick"); var interval = node("interval", "event_periodic"); var ready = node("ready", "event_graph_ready");
        var trigger = node("trigger", "event_trigger"); trigger.data().putString("Event", "pulse");
        var period = node("period", "variable_get"); period.data().putString("Variable", "period");
        var math = node("math", "add"); graph.variables().put("period", AdvancedGraphDocument.Value.number(8));
        graph.nodes().addAll(List.of(update, interval, ready, trigger, period, math));
        wire(graph, "period", "value", "math", "a"); wire(graph, "math", "value", "interval", "period");
        counted(graph, "update", "exec", "update"); counted(graph, "interval", "exec", "interval"); counted(graph, "ready", "exec", "ready");
        for(String type : List.of("delay", "debounce", "timer", "bounded_loop", "do_n")){
            var flow = node(type, type); graph.nodes().add(flow); setting(flow, "ticks", type.equals("delay") ? 2 : 3);
            setting(flow, "duration", 4); setting(flow, "iterations", 3); setting(flow, "count", 2);
            wire(graph, "trigger", "exec", type, type.equals("timer") ? "start" : "exec");
            if(type.equals("bounded_loop")){ counted(graph, type, "body", "body"); counted(graph, type, "complete", "complete"); }
            else counted(graph, type, type.equals("timer") ? "complete" : "exec", type.equals("do_n") ? "limited" : type);
        }
        cadence = new Runtime(controller, graph);
    }

    private static final class Host extends AdvancedContraptionControllerBlockEntity{
        double value;
        Host(ServerLevel level){
            super(new BlockPos(0, 100, 0), CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState());
            setLevel(level);
        }
        @Override public double getGraphBindingValue(String binding){ return value; }
        @Override public boolean synchronizeLuaFunction(String id, CompoundTag instance){ return false; }
        @Override public boolean isLuaFunctionDeleted(String id){ return false; }
    }

    private static AdvancedGraphDocument.Node node(String id, String type){
        return new AdvancedGraphDocument.Node(id, type, "", 0, 0, AdvancedGraphNodeFactory.createDefaultData(type, null));
    }
    private static void wire(AdvancedGraphDocument graph, String from, String port, String to, String input){
        graph.edges().add(new AdvancedGraphDocument.Edge("e" + graph.edges().size(), from, port, to, input));
    }
    private static void events(Host controller) throws Exception{
        for(String type : List.of("event_channel_change", "event_redstone_change")){
            var graph = new AdvancedGraphDocument(); var source = node("source", type); source.data().putString("BindingId", "test");
            var math = node("math", "add"); var count = node("counter", "count");
            graph.nodes().addAll(List.of(source, math, count));
            wire(graph, "source", "value", "math", "a"); wire(graph, "math", "value", "counter", "step"); wire(graph, "source", "exec", "counter", "exec");
            try(var runtime = new Runtime(controller, graph)){
                double expected = 0;
                for(int tick = 1; tick <= 12; tick++){
                    controller.value = tick / 12.0;
                    double step = type.equals("event_redstone_change") ? Math.round(controller.value * 15) : controller.value;
                    runtime.engine.enqueue("channel:test:changed"); runtime.engine.enqueue("channel:test:changed"); runtime.tick(tick);
                    expected += 2 * step;
                    check(Math.abs(runtime.engine.liveOutput("counter", "value").asNumber() - expected) < 1E-9,
                            "Every world-backed pulse observes the correct scalar delta: " + type);
                }
            }
        }
    }

    private static final class Runtime implements AutoCloseable{
        final GraphRuntime engine;
        final Object program;
        Runtime(Host controller, AdvancedGraphDocument graph) throws Exception{
            engine = new GraphRuntime(controller); program = programFor.invoke(engine, graph);
        }
        void tick(long tick) throws Exception{ tickProgram.invoke(engine, program, tick, false); }
        @Override public void close(){ engine.clear(); }
    }

    private static final class Session implements ScriptSession{
        final Queue<ScriptExecPulse> pulses = new ArrayDeque<>();
        ScriptRequest request;
        int registrations, invocations;
        @Override public void register(ScriptRequest request){ this.request = request; registrations++; }
        @Override public void submit(ScriptRequest request){ submit(request, "exec"); }
        @Override public void submit(ScriptRequest request, String port){
            this.request = request; invocations++;
            pulses.add(new ScriptExecPulse(request.id(), request.revision(), "done", Map.of("result", request.inputs().get("value"))));
        }
        @Override public boolean acceptsPulse(String port){ return port.equals("exec"); }
        @Override public void tick(){}
        @Override public ScriptResult poll(){ return null; }
        @Override public ScriptExecPulse pollExec(){ return pulses.poll(); }
        @Override public GraphValue output(String name){ return name.equals("result") ? GraphValue.number(3) : null; }
        @Override public void close(){}
    }

    private static void lua(Host controller) throws Exception{
        var graph = new AdvancedGraphDocument(); var lua = node("lua", "createthrusters:lua");
        var input = node("input", "variable_get"); input.data().putString("Variable", "input");
        var math = node("math", "add"); var trigger = node("trigger", "event_trigger"); trigger.data().putString("Event", "pulse");
        var counter = node("counter", "count");
        lua.data().putString(LuaGraphNode.SOURCE, "outputs.result = inputs.value");
        var inputs = new CompoundTag(); inputs.putString("value", "number"); lua.data().put("DynamicInputs", inputs);
        var outputs = new CompoundTag(); outputs.putString("result", "number"); lua.data().put("DynamicOutputs", outputs);
        var execInputs = new CompoundTag(); execInputs.putBoolean("exec", true); lua.data().put(ScriptPorts.EXEC_INPUTS, execInputs);
        var execOutputs = new CompoundTag(); execOutputs.putBoolean("done", true); lua.data().put(ScriptPorts.EXEC_OUTPUTS, execOutputs);
        graph.variables().put("input", AdvancedGraphDocument.Value.number(3)); graph.nodes().addAll(List.of(input, math, lua, trigger, counter));
        wire(graph, "input", "value", "math", "a"); wire(graph, "math", "value", "lua", "value");
        wire(graph, "trigger", "exec", "lua", "exec"); wire(graph, "lua", "done", "counter", "exec");
        Map<UUID, Session> sessions = new HashMap<>();
        var scripts = new ScriptSessions(id -> { var session = new Session(); sessions.put(id, session); return session; });
        try(var runtime = new Runtime(controller, graph)){
            var field = GraphRuntime.class.getDeclaredField("luaScripts"); field.setAccessible(true);
            field.set(runtime.engine, scripts);
            runtime.tick(1); var original = scripts.request("lua"); var session = original == null ? null : sessions.get(original.id());
            check(original != null && original.inputs().get("value").equals(GraphValue.number(3)),
                    "Lua receives the compiled math input: " + original + " / " + runtime.engine.createShutdownSnapshot());
            for(int tick = 2; tick <= 101; tick++) runtime.tick(tick);
            check(session.registrations == 1, "100 unchanged ticks do not resubmit Lua inputs");
            runtime.engine.enqueue("pulse"); runtime.engine.enqueue("pulse"); runtime.tick(102); runtime.tick(103);
            check(session.invocations == 2 && runtime.engine.liveOutput("counter", "value").asNumber() == 2,
                    "Identical Lua invocation and output pulses are never collapsed by value caching");
            graph.variables().put("input", AdvancedGraphDocument.Value.number(8)); runtime.tick(104);
            check(session.registrations == 2 && session.request.inputs().get("value").equals(GraphValue.number(8)), "A changed port reaches the VM on the next tick");
            check(original.inputs().get("value").equals(GraphValue.number(3)), "Earlier VM requests remain detached from later deltas");
        }
    }

    private static void deprecated(Host controller){
        var editor = new AdvancedGraphEditingService(controller);
        check(editor.nodeTypes().stream().anyMatch(definition -> definition.id().equals("event_periodic")), "On Interval remains available for authoritative edits");
        for(String type : List.of("event_tick")){
            check(editor.nodeTypes().stream().noneMatch(definition -> definition.id().equals(type)), "Server node library hides deprecated events");
            var result = editor.mutateDraft(controller.getDraftGraph().revision(), List.of(new GraphMutation.AddNode("", "new", type, "", "", 0, 0, null)));
            check(!result.saved() && result.diagnostics().stream().anyMatch(diagnostic -> diagnostic.code().equals("deprecated_node")),
                    "Authoritative mutations reject new deprecated nodes");
        }
    }

    private static void luaSchema(Host controller) throws Exception{
        var graph = new AdvancedGraphDocument(); var source = node("source", "createthrusters:lua"); var consumer = node("consumer", "createthrusters:lua");
        var ports = new CompoundTag(); ports.putString("result", "number"); source.data().put("DynamicOutputs", ports);
        graph.nodes().addAll(List.of(source, consumer)); wire(graph, "source", "result", "consumer", "value");
        var scripts = new ScriptSessions(id -> new Session());
        try(var runtime = new Runtime(controller, graph)){
            var field = GraphRuntime.class.getDeclaredField("luaScripts"); field.setAccessible(true); field.set(runtime.engine, scripts);
            runtime.tick(1);
            check(scripts.request("consumer").inputs().get("value").equals(GraphValue.number(3)), "A Lua-to-Lua input starts with its original numeric schema");
            var lookup = runtime.program.getClass().getDeclaredMethod("node", String.class); lookup.setAccessible(true);
            var instruction = lookup.invoke(runtime.program, "consumer");
            var data = instruction.getClass().getDeclaredMethod("data"); data.setAccessible(true);
            var configuration = (CompoundTag)data.invoke(instruction);
            configuration.getCompound("DynamicInputs").putString("extra", "any");
            var refresh = GraphRuntime.class.getDeclaredMethod("refreshLuaPorts", instruction.getClass(), runtime.program.getClass()); refresh.setAccessible(true);
            refresh.invoke(runtime.engine, instruction, runtime.program);
            runtime.tick(2);
            check(scripts.request("consumer").inputs().get("extra").equals(GraphValue.number(0))
                            && scripts.request("consumer").inputs().get("value").equals(GraphValue.number(3)),
                    "A Lua schema addition reaches the VM while preserving unchanged inputs: " + scripts.request("consumer"));
            configuration.getCompound("DynamicInputs").remove("extra");
            refresh.invoke(runtime.engine, instruction, runtime.program);
            runtime.tick(3);
            check(!scripts.request("consumer").inputs().containsKey("extra"), "Removed Lua input ports cannot remain in cached VM requests");
        }
    }

    private static void luaLoop(Host controller) throws Exception{
        var graph = new AdvancedGraphDocument(); var lua = node("lua", "createthrusters:lua"); var input = node("input", "variable_get");
        input.data().putString("Variable", "input"); graph.variables().put("input", AdvancedGraphDocument.Value.number(3));
        lua.data().putString(LuaGraphNode.SOURCE, "local n = 0\nwhile true do\n n = n + 1\n outputs.result = inputs.value\n outputs.steps = n\n sleep(0.05)\nend");
        var ports = new CompoundTag(); ports.putString("result", "number"); ports.putString("steps", "number"); lua.data().put("DynamicOutputs", ports);
        graph.nodes().addAll(List.of(input, lua)); wire(graph, "input", "value", "lua", "value");
        try(var runtime = new Runtime(controller, graph)){
            var field = GraphRuntime.class.getDeclaredField("luaScripts"); field.setAccessible(true);
            field.set(runtime.engine, new ScriptSessions(id -> new LuaJScriptSession(id, new ScriptHost(){})));
            for(int tick = 1; tick <= 30; tick++) runtime.tick(tick);
            check(runtime.engine.liveOutput("lua", "result").asNumber() == 3, "A real yielding Lua loop receives cached graph inputs");
            double steps = runtime.engine.liveOutput("lua", "steps").asNumber();
            graph.variables().put("input", AdvancedGraphDocument.Value.number(8));
            for(int tick = 31; tick <= 60; tick++) runtime.tick(tick);
            check(runtime.engine.liveOutput("lua", "result").asNumber() == 8, "Input deltas reach an already-running Lua loop");
            check(runtime.engine.liveOutput("lua", "steps").asNumber() > steps, "Input deltas preserve the running coroutine and its local state");
        }
    }
    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
}
