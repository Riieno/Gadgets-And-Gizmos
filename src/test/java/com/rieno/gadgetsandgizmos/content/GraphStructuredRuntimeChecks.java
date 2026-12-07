package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.graph.GraphPortOrder;
import net.minecraft.nbt.*;

import java.lang.management.ManagementFactory;
import java.lang.reflect.*;
import java.util.*;

// Compare encoded collection transforms with the prior implementation and stress large exposed MAP fields.
public final class GraphStructuredRuntimeChecks{
    private static int checks;
    private static volatile Object sink;

    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var loaded = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class); loaded.setAccessible(true); loaded.invoke(net.neoforged.fml.ModList.get(), List.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        collections(); fanout();
        System.out.println("Structured ACC runtime checks passed: " + checks + " assertions");
    }

    private static Method operation(boolean previous, String name, Class<?>... arguments) throws Exception{
        Class<?> type = Class.forName("com.rieno.gadgetsandgizmos.content.advanced." + (previous ? "LegacyCollectionOperations" : "AdvancedGraphNodeOperations"));
        Method method = type.getDeclaredMethod(name, arguments); method.setAccessible(true); return method;
    }

    private static Object invoke(boolean previous, String name, Object... arguments) throws Exception{
        Class<?>[] types = new Class<?>[arguments.length];
        for(int index = 0; index < types.length; index++) types[index] = arguments[index] instanceof Double ? double.class : arguments[index] instanceof Boolean ? boolean.class : AdvancedGraphDocument.Value.class;
        return operation(previous, name, types).invoke(null, arguments);
    }

    private static void compare(String name, Object... arguments) throws Exception{
        Object actual = invoke(false, name, arguments), expected = invoke(true, name, arguments);
        check(Objects.equals(actual, expected), "Encoded " + name + " preserves collection semantics: " + actual + " / " + expected);
    }

    private static void collections() throws Exception{
        var raw = new CompoundTag();
        for(String key : List.of("-2", "0", "00", "+1", "3", "2147483648", "metadata")) raw.put(key, AdvancedGraphDocument.Value.number(key.length()).toTag());
        raw.put("2", StringTag.valueOf("malformed"));
        var nested = new CompoundTag(); nested.put("first", AdvancedGraphDocument.Value.number(1).toTag()); nested.put("second", AdvancedGraphDocument.Value.string("hello").toTag());
        var item = AdvancedGraphDocument.Value.map(nested, List.of("second", "first"));
        raw.put("4", item.toTag());
        var authored = item.toTag(); authored.putString("Type", " map "); authored.remove(GraphPortOrder.ENTRY_ORDER); raw.put("5", authored);
        var normal = new CompoundTag(); for(int index = 0; index < 20; index++) normal.put(Integer.toString(index), item.toTag());
        List<AdvancedGraphDocument.Value> inputs = List.of(AdvancedGraphDocument.Value.list(raw), AdvancedGraphDocument.Value.list(normal),
                AdvancedGraphDocument.Value.list(new CompoundTag()), item, AdvancedGraphDocument.Value.number(3));
        for(var first : inputs){
            compare("length", first);
            for(var second : inputs){ compare("append", first, second); compare("merge", first, second); }
            compare("add", first, item, false); compare("add", first, item, true);
            for(double index : new double[]{-100, -2.9, -.5, 0, .5, 1.9, 3, 100, Double.NaN, Double.POSITIVE_INFINITY}){
                compare("get", first, index); compare("insert", first, item, index); compare("remove", first, index);
                for(double end : new double[]{-1, 0, 5, 100, Double.NaN}) compare("slice", first, index, end);
            }
        }
        var huge = new CompoundTag(); for(int index = 0; index < 240; index++) huge.put(Integer.toString(index), item.toTag());
        var values = AdvancedGraphDocument.Value.list(huge);
        for(int iteration = 0; iteration < 40; iteration++){ sink = invoke(false, "add", values, item, false); sink = invoke(true, "add", values, item, false); }
        if(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean && bean.isThreadAllocatedMemorySupported()){
            bean.setThreadAllocatedMemoryEnabled(true); long thread = Thread.currentThread().threadId(); long[] bytes = new long[2];
            for(int previous = 0; previous < 2; previous++){
                long start = bean.getThreadAllocatedBytes(thread);
                for(int iteration = 0; iteration < 40; iteration++) sink = invoke(previous == 1, "add", values, item, false);
                bytes[previous] = (bean.getThreadAllocatedBytes(thread) - start) / 40;
            }
            check(bytes[0] * 2 < bytes[1], "Appending an encoded map list avoids decoding and copying every sibling repeatedly");
            System.out.println("240-entry MAP append allocation: " + bytes[1] + " -> " + bytes[0] + " bytes/append");
        }
    }

    private static void fanout() throws Exception{
        var graph = new AdvancedGraphDocument(); var payload = new CompoundTag();
        for(int index = 0; index < 2048; index++){
            var child = new CompoundTag(); for(int field = 0; field < 4; field++) child.put("field" + field, AdvancedGraphDocument.Value.number(index + field).toTag());
            payload.put("entry" + index, AdvancedGraphDocument.Value.map(child).toTag());
        }
        graph.variables().put("data", AdvancedGraphDocument.Value.map(payload));
        var sourceData = new CompoundTag(); sourceData.putString("Variable", "data");
        var mappings = new CompoundTag(); var ports = new CompoundTag();
        for(int field = 0; field < 128; field++){
            var mapping = new CompoundTag(); mapping.putString("Source", "value"); mapping.putString("Key", "entry" + field);
            mappings.put("field" + field, mapping); ports.putString("field" + field, "map");
        }
        sourceData.put(AdvancedGraphCatalog.INLINE_MAP_OUTPUTS_TAG, mappings); sourceData.put("DynamicOutputs", ports);
        var source = new AdvancedGraphDocument.Node("source", "variable_get", "", 0, 0, sourceData);
        graph.nodes().add(source);
        var unusedData = new CompoundTag(); unusedData.putDouble("Value", 37);
        graph.nodes().add(new AdvancedGraphDocument.Node("unused", "constant_number", "", 0, 0, unusedData));
        var runtime = new GraphRuntime(null); runtime.compile(graph);
        Method programFor = GraphRuntime.class.getDeclaredMethod("programFor", AdvancedGraphDocument.class); programFor.setAccessible(true);
        Object program = programFor.invoke(runtime, graph);
        Method lookup = program.getClass().getDeclaredMethod("node", String.class); lookup.setAccessible(true);
        Object instruction = lookup.invoke(program, "source");
        Class<?> frameType = Arrays.stream(GraphRuntime.class.getDeclaredClasses()).filter(type -> type.getSimpleName().equals("Frame")).findFirst().orElseThrow();
        Constructor<?> constructor = frameType.getDeclaredConstructor(GraphRuntime.class, program.getClass()); constructor.setAccessible(true);
        Method output = frameType.getDeclaredMethod("output", instruction.getClass(), String.class, int[].class); output.setAccessible(true);
        Object frame = constructor.newInstance(runtime, program);
        Object[] first = new Object[128];
        for(int field = 0; field < 128; field++) first[field] = output.invoke(frame, instruction, "field" + field, new int[]{0});
        long revision = runtime.liveValueRevision();
        for(int tick = 0; tick < 40; tick++){
            frame = constructor.newInstance(runtime, program);
            for(int field = 0; field < 128; field++) check(output.invoke(frame, instruction, "field" + field, new int[]{0}) == first[field], "An unchanged exposed field reuses its value across frames");
        }
        check(runtime.liveValueRevision() == revision, "Stable large-MAP fan-out performs no repeated publication");
        runtime.sampleRuntimePorts(null, Set.of("source"));
        check(runtime.liveOutput("unused", "value") == null, "Unobserved editor nodes are not sampled");
        runtime.sampleRuntimePorts(null, Set.of("unused"));
        check(runtime.liveOutput("unused", "value").asNumber() == 37, "Changing the editor subscription samples the newly observed node");
        runtime.sampleRuntimePorts(null); long observed = runtime.liveValueRevision();
        for(int tick = 0; tick < 20; tick++) runtime.sampleRuntimePorts(null);
        check(runtime.liveValueRevision() == observed, "Leaving the GUI open after telemetry stops produces no new value revisions");
        var baseline = runtime.runtimeChanges(null, 0);
        var changed = graph.variables().get("data").payload(); changed.put("entry0", AdvancedGraphDocument.Value.map(new CompoundTag()).toTag());
        frame = constructor.newInstance(runtime, program);
        check(output.invoke(frame, instruction, "field0", new int[]{0}) != first[0], "A changed field advances its own result");
        check(output.invoke(frame, instruction, "field1", new int[]{0}) == first[1], "Changing one field preserves the other field's retained identity");
        var delta = runtime.runtimeChanges(baseline.streamId(), baseline.sequence());
        check(delta.events().stream().anyMatch(event -> event.key().equals("source:value")), "An in-place external MAP change publishes its parent revision to editor readers");
        check(delta.events().stream().noneMatch(event -> event.key().equals("source:field1")), "Unchanged child fields do not republish with their changed parent");
        runtime.clear();
    }

    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
}
