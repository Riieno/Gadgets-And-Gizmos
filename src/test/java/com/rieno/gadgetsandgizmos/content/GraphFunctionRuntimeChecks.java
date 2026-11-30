package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphFunctions;
import com.rieno.gadgetsandgizmos.content.advanced.GraphRuntime;
import net.minecraft.nbt.CompoundTag;

import java.util.List;
import java.util.Map;

// Exercise passive call outputs and function-tab previews across repeated samples without saving
public final class GraphFunctionRuntimeChecks{
    private static int checks;
    public static void main(String[] args){
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        var graph = new AdvancedGraphDocument();
        graph.variables().put("live", AdvancedGraphDocument.Value.number(1));
        var function = new AdvancedGraphDocument.FunctionGraph("passive", "Passive");
        var variableData = new CompoundTag(); variableData.putString("Variable", "live");
        var variable = node("reader", "variable_get", variableData);
        var outputData = new CompoundTag(); var ports = new CompoundTag(); ports.putString("value", "number");
        outputData.put("DynamicInputs", ports);
        var output = node("result", AdvancedGraphFunctions.OUTPUT_TYPE, outputData);
        function.nodes().add(variable); function.nodes().add(output);
        function.edges().add(new AdvancedGraphDocument.Edge("return", variable.id(), "value", output.id(), "value"));
        graph.functions().add(function);
        var call = node("call", AdvancedGraphFunctions.CALL_TYPE, new CompoundTag());
        AdvancedGraphFunctions.configureCall(call, function); graph.nodes().add(call);
        var runtime = new GraphRuntime(null);
        runtime.compile(graph);
        runtime.sampleRuntimePorts(null);
        check(runtime.liveOutput("call", "value").asNumber() == 1, "Passive function publishes its first live value");
        graph.variables().put("live", AdvancedGraphDocument.Value.number(2));
        runtime.sampleRuntimePorts(null);
        check(runtime.liveOutput("call", "value").asNumber() == 2, "Repeated samples refresh passive call outputs without saving or executing events");
        check(runtime.liveInput("function:passive/result", "value").asNumber() == 2,
                "Function tabs receive fresh interface inputs from the same sample");
        graph.nodes().clear(); runtime.compile(graph);
        runtime.sampleRuntimePorts(null);
        check(runtime.liveOutput("function:passive/reader", "value").asNumber() == 2,
                "Uncalled function bodies can preview live data");
        graph.variables().put("live", AdvancedGraphDocument.Value.number(3));
        runtime.sampleRuntimePorts(null);
        check(runtime.liveOutput("function:passive/reader", "value").asNumber() == 3,
                "Cached uncalled function programs refresh values between samples");
        runtime.beginPreviewSample(graph);
        check(runtime.previewFunctionOutput(graph, "passive", variable, "value").asNumber() == 3, "Function preview begins from live state");
        graph.variables().put("live", AdvancedGraphDocument.Value.number(4));
        runtime.beginPreviewSample(graph);
        check(runtime.previewFunctionOutput(graph, "passive", variable, "value").asNumber() == 4,
                "Explicit preview samples discard old function frame values");
        runtime.clear();
        System.out.println("Graph function runtime checks passed: " + checks + " assertions");
    }
    private static AdvancedGraphDocument.Node node(String id, String type, CompoundTag data){
        return new AdvancedGraphDocument.Node(id, type, id, 0, 0, data);
    }
    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
}
