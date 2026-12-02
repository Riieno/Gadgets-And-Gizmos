package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode;
import com.rieno.gadgetsandgizmos.lib.script.*;
import net.minecraft.nbt.CompoundTag;
import java.util.*;

public final class LuaEditorSyncChecks{
    private static int checks;
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var loaded = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class);
        loaded.setAccessible(true); loaded.invoke(net.neoforged.fml.ModList.get(), List.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        for(String method : List.of("addInputPort", "addOutputPort", "addExecIn", "addExecOut")) typing(method);
        System.out.println("Lua editor synchronization checks passed: " + checks);
    }
    private static void typing(String method){
        boolean output = method.equals("addOutputPort") || method.equals("addExecOut"), execution = method.startsWith("addExec");
        String schema = execution ? output ? ScriptPorts.EXEC_OUTPUTS : ScriptPorts.EXEC_INPUTS : output ? "DynamicOutputs" : "DynamicInputs";
        var graph = new AdvancedGraphDocument();
        String source = "node." + method + "(\"t\")\nterm.attach()";
        var data = new CompoundTag(); data.putString(LuaGraphNode.SOURCE, source);
        ScriptPorts.programmatic(data, "t", output, execution, false, ScriptPortDeclarations.read(source).getFirst().key());
        var function = new ScriptFunction(UUID.randomUUID().toString(), "Test", data); graph.luaFunctions().add(function);
        var instances = new ArrayList<AdvancedGraphDocument.Node>();
        for(int idx = 0; idx < 2; idx++){
            var instance = new AdvancedGraphDocument.Node("instance" + idx, "createthrusters:lua", "Test", 0, 0, new CompoundTag());
            function.apply(instance.data()); graph.nodes().add(instance); instances.add(instance);
            var defaults = new CompoundTag(); defaults.put("t", AdvancedGraphDocument.Value.number(7 + idx).toTag()); instance.data().put("Defaults", defaults);
            graph.edges().add(output ? new AdvancedGraphDocument.Edge("wire" + idx, instance.id(), "t", "sink", "value")
                    : new AdvancedGraphDocument.Edge("wire" + idx, "source", "value", instance.id(), "t"));
        }
        AdvancedLuaFunctions.synchronize(graph);
        var runtime = instances.getFirst().data().copy();
        check(!function.applyRuntime(runtime), "Matching runtime source and ports require no updates");
        String previous = "t";
        for(int length = 2; length <= "this is a test".length(); length++){
            String name = "this is a test".substring(0, length);
            source = "node." + method + "(\"" + name + "\")\nterm.attach()";
            String oldSource = function.data().getString(LuaGraphNode.SOURCE);
            var stale = ScriptPorts.snapshot(function.data());
            AdvancedLuaFunctions.updateSource(graph, function, source);
            var expected = runtime.copy(); expected.putString(LuaGraphNode.SOURCE, function.data().getString(LuaGraphNode.SOURCE));
            ScriptPorts.apply(expected, ScriptPorts.snapshot(function.data()));
            check(function.applyRuntime(runtime) && runtime.equals(expected), "Runtime deltas match complete source and port synchronization");
            var retainedSchema = runtime.get(schema);
            check(!function.applyRuntime(runtime) && runtime.get(schema) == retainedSchema, "Unchanged runtime refreshes retain schema objects");
            check(runtime.getCompound("Defaults").getCompound("t").getCompound("Payload").getDouble("Value") == 7,
                    "Source and port updates leave configured instance values intact");
            for(int refresh = 0; refresh < 3; refresh++) AdvancedLuaFunctions.synchronize(graph);
            check(function.data().getString(LuaGraphNode.SOURCE).equals(source), "Refresh keeps the newest source for " + method);
            check(function.data().getCompound(schema).getAllKeys().equals(Set.of(name)), "Exactly one current port remains");
            for(int idx = 0; idx < instances.size(); idx++){
                var instance = instances.get(idx);
                check(instance.data().getString(LuaGraphNode.SOURCE).equals(source), "Each placed instance has the newest source");
                check(instance.data().getInt(ScriptFunction.APPLIED_VERSION) == ScriptFunction.fingerprint(instance.data()), "Instance fingerprint is published atomically");
                check(AdvancedGraphDocument.Value.fromTag(instance.data().getCompound("Defaults").getCompound(name)).asNumber() == 7 + idx,
                        "Each instance retains its own configured value");
            }
            check(graph.edges().size() == 2 && graph.edges().stream().allMatch(edge -> (output ? edge.fromPort() : edge.toPort()).equals(name)),
                    "All wires retain the renamed port: " + method + " " + name + " " + graph.edges());
            ScriptPorts.programmatic(function.data(), previous, output, execution, false, ScriptPortDeclarations.read(oldSource).getFirst().key());
            ScriptPorts.apply(function.data(), stale);
            AdvancedLuaFunctions.synchronize(graph);
            check(function.data().getString(LuaGraphNode.SOURCE).equals(source) && function.data().getCompound(schema).getAllKeys().equals(Set.of(name)),
                    "Delayed runtime feedback cannot restore source or old ports");
            var loaded = AdvancedGraphDocument.fromTag(graph.toTag()); AdvancedLuaFunctions.synchronize(loaded);
            var reopened = AdvancedLuaFunctions.find(loaded, function.id());
            check(reopened.data().getString(LuaGraphNode.SOURCE).equals(source) && reopened.data().getCompound(schema).getAllKeys().equals(Set.of(name)),
                    "Save and reload retain only the current port and source");
            check(loaded.edges().size() == 2 && loaded.edges().stream().allMatch(edge -> (output ? edge.fromPort() : edge.toPort()).equals(name)),
                    "Save and reload retain exact port IDs, including a space during typing");
            previous = name;
        }
    }
    private static void check(boolean valid, String message){checks++;if(!valid)throw new AssertionError(message);}
}
