package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphCatalog;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphCurve;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphNodeFactory;
import com.rieno.gadgetsandgizmos.content.advanced.GraphRuntime;
import com.rieno.gadgetsandgizmos.lib.graph.CurveGraphNode;
import com.rieno.gadgetsandgizmos.lib.graph.GraphInputDefaults;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

// Exercise curve playback through the applied and draft execution schedulers
public final class CurveRuntimeChecks{
    private static int checks;
    private static Method tickProgram;
    private static Method programFor;

    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        programFor = GraphRuntime.class.getDeclaredMethod("programFor", AdvancedGraphDocument.class);
        programFor.setAccessible(true);
        tickProgram = GraphRuntime.class.getDeclaredMethod("tickProgram", programFor.getReturnType(), long.class, boolean.class);
        tickProgram.setAccessible(true);
        api();
        for(boolean simulation : List.of(false, true)){
            targetPlayback(simulation);
            modes(simulation);
            continuation(simulation);
        }
        System.out.println("Curve runtime checks passed: " + checks);
    }

    private static void api(){
        CompoundTag data = AdvancedGraphNodeFactory.createDefaultData("curve", null);
        check(AdvancedGraphCatalog.inputs(node("curve", "curve", data)).get("reverse").equals("boolean"), "Reverse is a typed graph input");
        check(!GraphInputDefaults.booleanValue(data, "reset_on_pulse", true)
                && !GraphInputDefaults.booleanValue(data, "reverse", true), "Both modes default to false");
        ListTag points = data.getList("Points", Tag.TAG_COMPOUND);
        CompoundTag peak = new CompoundTag(); peak.putDouble("X", .5); peak.putDouble("Y", 1);
        points.add(1, peak); points.getCompound(2).putDouble("Y", 0);
        near(CurveGraphNode.sample(data, .5, -1, 1), 1, "The middle of a peaked curve reaches Max");
        near(CurveGraphNode.sample(data, 1, -1, 1), -1, "100% selects the final curve point rather than Max");
        near(CurveGraphNode.sample(data, .25, -1, 1), 0, "Curve height spans the entire output range");
        near(AdvancedGraphCurve.mapValue(data, .5, .3, -1, 1), .3, "The earlier amplitude API remains compatible");
        data.putString("CurveType", "bezier");
        near(CurveGraphNode.evaluate(data, .5), 1, "Smooth curves retain authored points");
        check(Double.isFinite(CurveGraphNode.sample(data, Double.NaN, Double.NaN, Double.POSITIVE_INFINITY)), "Non-finite inputs produce a finite output");
        var playback = CurveGraphNode.pulse(null, .6, false, false);
        playback = CurveGraphNode.advance(playback, .25);
        playback = CurveGraphNode.advance(playback, .25);
        playback = CurveGraphNode.advance(playback, .25);
        near(playback.progress(), .6, "Playback stops exactly at a fractional target");
        playback = CurveGraphNode.advance(CurveGraphNode.pulse(playback, .2, false, false), .25);
        near(playback.progress(), .35, "A lower target moves backward from the current position");
        var reset = CurveGraphNode.pulse(playback, .8, true, false);
        near(reset.progress(), 0, "Reset mode immediately resets internal progress");
        var forward = CurveGraphNode.pulse(playback, .6, true, true);
        near(forward.progress(), .35, "Reverse takes precedence over a connected true reset input");
        near(forward.target(), .6, "The first reverse pulse selects the requested target");
        var backward = CurveGraphNode.pulse(CurveGraphNode.advance(forward, .1), .6, true, true);
        near(backward.progress(), .45, "Changing direction preserves current progress");
        near(backward.target(), 0, "The second reverse pulse selects zero");
        near(CurveGraphNode.pulse(backward, .6, false, true).target(), .6, "The third reverse pulse selects the requested target again");
        near(CurveGraphNode.pulse(null, -1, false, false).target(), 0, "Negative percentages clamp to zero");
        near(CurveGraphNode.pulse(null, 2, false, false).target(), 1, "Percentages above 100% clamp to one");
        near(CurveGraphNode.pulse(null, Double.NaN, false, false).target(), 1, "Invalid targets use the default percentage");
        near(CurveGraphNode.advance(forward, 0).progress(), forward.progress(), "Zero speed holds position");
        near(CurveGraphNode.advance(forward, Double.NaN).progress(), forward.progress(), "Invalid speed holds position");
        near(CurveGraphNode.advance(forward, -.1).progress(), .45, "Negative speed retains its magnitude");
        put(data, "reset_on_pulse", AdvancedGraphDocument.Value.bool(true));
        put(data, "reverse", AdvancedGraphDocument.Value.bool(true));
        check(CurveGraphNode.synchronizeModes(data, "reverse").equals("reset_on_pulse")
                && !GraphInputDefaults.booleanValue(data, "reset_on_pulse", true), "Enabling Reverse clears authored Reset On Pulse");
        put(data, "reset_on_pulse", AdvancedGraphDocument.Value.bool(true));
        check(CurveGraphNode.synchronizeModes(data, "reset_on_pulse").equals("reverse")
                && !GraphInputDefaults.booleanValue(data, "reverse", true), "Enabling Reset On Pulse clears authored Reverse");
        var saved = data.copy(); CurveGraphNode.initialize(data);
        check(data.equals(saved), "Initializing an existing curve retains authored settings and control points");
    }

    private static void targetPlayback(boolean simulation) throws Exception{
        var fixture = new Fixture(simulation);
        fixture.variable("target", AdvancedGraphDocument.Value.number(.6));
        fixture.tick("pulse"); fixture.progress(.2, "A real pulse starts playback");
        fixture.variable("target", AdvancedGraphDocument.Value.number(.9));
        fixture.tick(); fixture.progress(.4, "Playback continues between pulses and retains its target");
        fixture.tick("unrelated"); fixture.progress(.6, "Unrelated queued events cannot starve playback");
        fixture.tick(); fixture.progress(.6, "Playback stops at the latched target");
        near(fixture.runtime.liveOutput("curve", "value").asNumber(), .2, "Output uses curve progress independently of target amplitude");
        fixture.variable("target", AdvancedGraphDocument.Value.number(.1));
        fixture.tick("pulse"); fixture.progress(.4, "A new lower target reverses ordinary playback");
        fixture.tick(); fixture.progress(.2, "Backward playback continues without further pulses");
        fixture.tick(); fixture.progress(.1, "Backward playback stops without overshooting");
        fixture.variable("target", AdvancedGraphDocument.Value.number(1));
        fixture.tick("key:jump:released"); fixture.progress(.3, "Release events obey the selected mode instead of the legacy direction rule");
        fixture.runtime.clear();
    }

    private static void modes(boolean simulation) throws Exception{
        var fixture = new Fixture(simulation);
        fixture.variable("reset", AdvancedGraphDocument.Value.bool(true));
        fixture.tick("pulse"); fixture.progress(0, "Reset mode publishes exactly zero progress on the pulse");
        fixture.tick(); fixture.progress(.2, "Reset mode starts moving on the following tick");
        fixture.tick(); fixture.progress(.4, "Internal continuation ticks do not retrigger reset");
        fixture.tick("pulse"); fixture.progress(0, "A new reset pulse restarts from zero");
        fixture.tick(); fixture.progress(.2, "Playback resumes after a repeated reset");
        fixture.runtime.clear();
        fixture = new Fixture(simulation);
        fixture.variable("reverse", AdvancedGraphDocument.Value.bool(true));
        fixture.variable("reset", AdvancedGraphDocument.Value.bool(true));
        fixture.variable("target", AdvancedGraphDocument.Value.number(.6));
        fixture.tick("pulse"); fixture.progress(.2, "The first reverse pulse moves forward");
        fixture.tick(); fixture.progress(.4, "Reverse playback continues between pulses");
        fixture.tick("pulse"); fixture.progress(.2, "The second pulse moves backward from the current position");
        fixture.tick("pulse"); fixture.progress(.4, "The third pulse moves forward without applying reset");
        fixture.tick(); fixture.progress(.6, "Reverse mode uses Curve Value rather than an unconditional 100%");
        fixture.tick("pulse"); fixture.progress(.4, "The next pulse starts returning from the requested endpoint");
        fixture.runtime.clear();
    }

    private static void continuation(boolean simulation) throws Exception{
        var fixture = new Fixture(simulation);
        fixture.tick("pulse", "pulse"); fixture.progress(.2, "Multiple pulses cannot advance progress twice in one tick");
        fixture.variable("reverse", AdvancedGraphDocument.Value.bool(true));
        fixture.variable("target", AdvancedGraphDocument.Value.number(.6));
        fixture.tick("pulse"); fixture.progress(.4, "Entering reverse mode begins with a forward pulse");
        CompoundTag snapshot = fixture.runtime.createShutdownSnapshot();
        fixture.runtime.clear();
        fixture.runtime = new GraphRuntime(null, simulation);
        fixture.runtime.compile(fixture.graph);
        fixture.runtime.restoreShutdownSnapshot(snapshot);
        fixture.tick(); fixture.progress(.6, "Saved playback resumes toward its original target");
        fixture.tick("pulse"); fixture.progress(.4, "Saved reverse direction retains its flip-flop phase");
        fixture.runtime.clear();
        fixture = new Fixture(simulation);
        fixture.variable("reverse", AdvancedGraphDocument.Value.bool(true));
        fixture.tick("pulse", "pulse"); fixture.progress(.2, "Two reverse pulses preserve the current position within a tick");
        fixture.tick(); fixture.progress(0, "The last pulse determines the continuation direction");
        fixture.runtime.clear();
        fixture = new Fixture(simulation);
        fixture.variable("target", AdvancedGraphDocument.Value.number(.6));
        fixture.tick("pulse");
        snapshot = fixture.runtime.createShutdownSnapshot();
        snapshot.getCompound("State").remove("curve:curve_target");
        snapshot.getCompound("State").remove("curve:curve_reverse_mode");
        fixture.runtime.clear();
        fixture.runtime.compile(fixture.graph);
        fixture.runtime.restoreShutdownSnapshot(snapshot);
        fixture.tick(); fixture.progress(.4, "Earlier runtime snapshots latch a progress target before resuming");
        fixture.tick(); fixture.progress(.6, "Earlier snapshots resume toward Curve Value instead of defaulting to zero");
        fixture.runtime.clear();
    }

    private static final class Fixture{
        private final AdvancedGraphDocument graph = new AdvancedGraphDocument();
        private GraphRuntime runtime;
        private long tick;

        private Fixture(boolean simulation){
            CompoundTag data = AdvancedGraphNodeFactory.createDefaultData("curve", null);
            put(data, "min", AdvancedGraphDocument.Value.number(-1));
            put(data, "speed", AdvancedGraphDocument.Value.number(.2));
            graph.nodes().add(node("curve", "curve", data));
            for(String event : List.of("pulse", "key:jump:released")){
                CompoundTag trigger = new CompoundTag(); trigger.putString("Event", event);
                graph.nodes().add(node(event, "event_trigger", trigger));
                graph.edges().add(new AdvancedGraphDocument.Edge(event, event, "exec", "curve", "exec"));
            }
            for(var input : Map.of("target", "value", "reset", "reset_on_pulse", "reverse", "reverse").entrySet()){
                CompoundTag reader = new CompoundTag(); reader.putString("Variable", input.getKey());
                graph.nodes().add(node(input.getKey(), "variable_get", reader));
                graph.edges().add(new AdvancedGraphDocument.Edge(input.getKey(), input.getKey(), "value", "curve", input.getValue()));
            }
            variable("target", AdvancedGraphDocument.Value.number(1));
            variable("reset", AdvancedGraphDocument.Value.bool(false));
            variable("reverse", AdvancedGraphDocument.Value.bool(false));
            runtime = new GraphRuntime(null, simulation);
            runtime.compile(graph);
        }

        private void variable(String name, AdvancedGraphDocument.Value val){ graph.variables().put(name, val); }

        private void tick(String... events) throws Exception{
            for(String event : events) runtime.enqueue(event);
            tickProgram.invoke(runtime, programFor.invoke(runtime, graph), ++tick, true);
            runtime.sampleRuntimePorts(null);
            check(runtime.diagnostics().stream().noneMatch(diagnostic -> "error".equals(diagnostic.severity())),
                    "Curve execution has no runtime errors: " + runtime.diagnostics());
        }

        private void progress(double expected, String message){
            near(AdvancedGraphDocument.Value.fromTag(runtime.createShutdownSnapshot().getCompound("State")
                    .getCompound("curve:curve_progress")).asNumber(), expected, message);
        }
    }

    private static AdvancedGraphDocument.Node node(String id, String type, CompoundTag data){
        return new AdvancedGraphDocument.Node(id, type, id, 0, 0, data);
    }

    private static void put(CompoundTag data, String port, AdvancedGraphDocument.Value val){
        CompoundTag defaults = data.getCompound("Defaults"); defaults.put(port, val.toTag()); data.put("Defaults", defaults);
    }

    private static void near(double actual, double expected, String message){
        check(Double.isFinite(actual) && Math.abs(actual - expected) < 1E-9, message + ": expected " + expected + ", got " + actual);
    }

    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
}
