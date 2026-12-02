package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.graph.GraphStructuredFields;
import net.minecraft.nbt.*;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.util.*;

// Compare selective fields with full decoding and exercise fresh applied, simulated and mirrored evaluations
public final class GraphPerformanceRuntimeChecks{
    private static int checks;
    private static volatile Object sink;
    private static Method full;
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var loaded = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class);
        loaded.setAccessible(true); loaded.invoke(net.neoforged.fml.ModList.get(), List.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        full = GraphRuntime.class.getDeclaredMethod("splitListEntries", AdvancedGraphDocument.Value.class); full.setAccessible(true);
        fields(); freshGraphs(); allocation(); ComputePerformanceChecks.run();
        System.out.println("Graph performance runtime checks passed: " + checks + " assertions");
    }
    @SuppressWarnings("unchecked")
    private static AdvancedGraphDocument.Value previous(AdvancedGraphDocument.Value val, String key) throws Exception{
        var entries = (Map<String, AdvancedGraphDocument.Value>) full.invoke(null, val);
        return entries.getOrDefault(key, AdvancedGraphDocument.Value.number(0));
    }
    private static void fields() throws Exception{
        var raw = new CompoundTag(); raw.putInt("raw", 7); raw.putString("", "empty key");
        raw.put("child.with:punctuation", AdvancedGraphDocument.Value.string("literal").toTag());
        var list = new ListTag(); list.add(AdvancedGraphDocument.Value.number(4).toTag()); list.add(AdvancedGraphDocument.Value.string("line").toTag()); raw.put("0", list);
        var nested = new CompoundTag(); nested.putBoolean("active", true); nested.putLongArray("array", new long[]{3, 9}); raw.put("nested", nested);
        var typed = new CompoundTag(); typed.put("rich", new AdvancedGraphDocument.Value("image", nested).toTag()); raw.put("typed", AdvancedGraphDocument.Value.map(typed).toTag());
        List<AdvancedGraphDocument.Value> values = new ArrayList<>(); values.add(null);
        for(String type : List.of("map", "list", "player")) values.add(new AdvancedGraphDocument.Value(type, raw));
        for(String json : List.of("{\"raw\":7,\"\":null,\"nested\":{\"active\":true},\"child.with:punctuation\":[1,2]}",
                "[null,1,{\"raw\":false}]", "null", "true", "7", "\"text\"", "{broken", "", "  ")){
            values.add(AdvancedGraphDocument.Value.string(json));
            var any = new CompoundTag(); any.putString("Value", json); values.add(new AdvancedGraphDocument.Value("any", any));
        }
        for(var val : values) for(String key : Arrays.asList("raw", "", "nested", "typed", "rich", "0", "1", "2", "-0", "00", "+1", "2147483648", "missing", "child.with:punctuation", null))
            check(GraphRuntime.structuredValue(val, key).equals(previous(val, key)), "Selective decoding preserves existing fields, JSON, literal keys and missing values: " + key);
        var val = AdvancedGraphDocument.Value.map(raw);
        var first = GraphRuntime.structuredValue(val, "nested");
        val.payload().getCompound("nested").putInt("new", 9);
        check(!first.payload().contains("new"), "A selected child remains detached when its source changes");
        check(GraphRuntime.structuredValue(val, "nested").payload().contains("new"), "The next read observes source changes immediately");
        first.payload().putString("private", "changed");
        check(!GraphRuntime.structuredValue(val, "nested").payload().contains("private"), "Mutating an output cannot corrupt its source");
        val.payload().putInt("late", 8); val.payload().remove("raw");
        for(String key : List.of("late", "raw")) check(GraphRuntime.structuredValue(val, key).equals(previous(val, key)), "Authored entry visibility is preserved after payload edits");
        int[] decoded = {0};
        GraphStructuredFields.select(raw, raw.getAllKeys(), "raw", tag -> { decoded[0]++; return tag; }, () -> null);
        check(decoded[0] == 1, "The shared selector decodes exactly one child");
    }
    private static AdvancedGraphDocument.Node node(String id, String type, CompoundTag data){
        return new AdvancedGraphDocument.Node(id, type, id, 0, 0, data);
    }
    private static AdvancedGraphDocument.Value data(int n){
        var map = new CompoundTag(); map.put("selected", AdvancedGraphDocument.Value.number(n).toTag());
        map.put("other", AdvancedGraphDocument.Value.string("value " + n).toTag());
        return AdvancedGraphDocument.Value.map(map, List.of("other", "selected"));
    }
    private static void freshGraphs(){
        var graph = new AdvancedGraphDocument(); graph.variables().put("live", data(1));
        var config = new CompoundTag(); config.putString("Variable", "live");
        var outputs = new CompoundTag(); outputs.putString("selected", "number"); config.put("DynamicOutputs", outputs);
        var mappings = new CompoundTag(); var field = new CompoundTag(); field.putString("Source", "value"); field.putString("Key", "selected"); mappings.put("selected", field); config.put("InlineMapOutputs", mappings);
        var source = node("source", "variable_get", config); graph.nodes().add(source);
        var splitData = new CompoundTag(); splitData.put("DynamicOutputs", outputs.copy());
        var split = node("split", "split_list", splitData); graph.nodes().add(split);
        graph.edges().add(new AdvancedGraphDocument.Edge("split", "source", "value", "split", "value"));
        var runtime = new GraphRuntime(null); var simulated = new GraphRuntime(null, true);
        runtime.compile(graph); simulated.compile(graph);
        for(int n = 1; n <= 25; n++){
            graph.variables().put("live", data(n));
            runtime.tick(graph); simulated.tick(graph);
            runtime.sampleRuntimePorts(UUID.randomUUID()); simulated.sampleRuntimePorts(UUID.randomUUID());
            for(var engine : List.of(runtime, simulated)){
                check(engine.liveOutput("source", "selected").asNumber() == n, "Inline map outputs refresh in both applied and simulated sampling");
                check(engine.liveOutput("split", "selected").asNumber() == n, "Breakout fields refresh in both applied and simulated sampling");
                engine.beginPreviewSample(graph);
                check(engine.previewOutput(graph, source, "selected").asNumber() == n, "A new preview frame never retains a previous field");
            }
        }
        var draft = graph.copy(); draft.setRevision(graph.revision() + 1);
        var variables = new HashMap<String, AdvancedGraphDocument.Value>(); variables.put("live", data(40));
        simulated.beginPreviewSample(draft, graph, variables, Map.of());
        check(simulated.previewOutput(draft, draft.nodes().getFirst(), "selected").asNumber() == 40,
                "Server-mirrored variables feed a fresh draft preview");
        variables.put("live", data(41)); simulated.beginPreviewSample(draft, graph, variables, Map.of());
        check(simulated.previewOutput(draft, draft.nodes().getFirst(), "selected").asNumber() == 41,
                "A new mirror sample updates an unchanged graph without saving");
        check(runtime.liveOutput("source", "selected").asNumber() == 25, "Draft observation cannot write into the applied runtime");
        var loaded = AdvancedGraphDocument.fromTag(graph.toTag());
        var reloaded = new GraphRuntime(null, true); reloaded.compile(loaded); reloaded.sampleRuntimePorts(null);
        check(reloaded.liveOutput("split", "selected").asNumber() == 25, "Saved graph port identities and field values survive reload");
        runtime.clear(); simulated.clear(); reloaded.clear();
    }
    private static void allocation() throws Exception{
        var payload = new CompoundTag();
        for(int idx = 0; idx < 512; idx++) payload.put("entry" + idx, data(idx).toTag());
        var val = AdvancedGraphDocument.Value.map(payload);
        for(int idx = 0; idx < 40; idx++){ sink = previous(val, "entry256"); sink = GraphRuntime.structuredValue(val, "entry256"); }
        if(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean && bean.isThreadAllocatedMemorySupported()){
            bean.setThreadAllocatedMemoryEnabled(true); long thread = Thread.currentThread().threadId();
            long start = bean.getThreadAllocatedBytes(thread);
            for(int idx = 0; idx < 60; idx++) sink = previous(val, "entry256");
            long oldBytes = (bean.getThreadAllocatedBytes(thread) - start) / 60;
            start = bean.getThreadAllocatedBytes(thread);
            for(int idx = 0; idx < 1000; idx++) sink = GraphRuntime.structuredValue(val, "entry256");
            long newBytes = (bean.getThreadAllocatedBytes(thread) - start) / 1000;
            check(newBytes * 20 < oldBytes, "Selecting one field avoids allocating all sibling values");
            System.out.println("Structured field allocation: " + oldBytes + " -> " + newBytes + " bytes/read on a 512-entry value");
        }
    }
    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
}
