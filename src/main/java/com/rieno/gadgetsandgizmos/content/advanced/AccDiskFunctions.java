package com.rieno.gadgetsandgizmos.content.advanced;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.lib.control.ComputeResources;
import com.rieno.gadgetsandgizmos.lib.graph.PortableFunctionLibrary;
import com.rieno.gadgetsandgizmos.lib.script.ScriptFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// Adapt ACC function serialization to the library's portable function archives.
public final class AccDiskFunctions{
    private static final String DIRECTORY = "createthrusters/functions";
    private AccDiskFunctions(){}

    public static PortableFunctionLibrary.Bundle capture(AdvancedGraphDocument graph, String id){
        Map<String, PortableFunctionLibrary.Definition> definitions = new LinkedHashMap<>();
        for(var function : graph.functions()) definitions.put("graph:" + function.id(), new PortableFunctionLibrary.Definition(
                "graph:" + function.id(), function.name(), function.toTag(), dependencies(function.nodes())));
        for(var function : graph.luaFunctions()) definitions.put("lua:" + function.id(), new PortableFunctionLibrary.Definition(
                "lua:" + function.id(), function.name(), function.toTag(), Set.of()));
        var bundle = PortableFunctionLibrary.capture("graph:" + id, definitions::get, new CompoundTag());
        var selected = new AdvancedGraphDocument(); selected.variables().putAll(graph.variables());
        for(var definition : bundle.definitions()) if(definition.id().startsWith("graph:"))
            selected.functions().add(AdvancedGraphDocument.FunctionGraph.fromTag(definition.data()));
        selected.removeUnusedVariables();
        return new PortableFunctionLibrary.Bundle(bundle.root(), bundle.definitions(), selected.toTag().getCompound("Variables"));
    }
    private static Set<String> dependencies(List<AdvancedGraphDocument.Node> nodes){
        Set<String> dependencies = new LinkedHashSet<>();
        for(var node : nodes){
            if(AdvancedGraphFunctions.CALL_TYPE.equals(node.type())) dependencies.add("graph:" + node.data().getString(AdvancedGraphFunctions.FUNCTION_ID));
            if(!node.data().getString(ScriptFunction.REFERENCE).isBlank()) dependencies.add("lua:" + node.data().getString(ScriptFunction.REFERENCE));
        }
        return dependencies;
    }

    // Fresh definition ids keep disk copies independent from existing functions in the destination controller.
    public static AdvancedGraphDocument copy(PortableFunctionLibrary.Bundle bundle){
        Map<String, String> ids = new LinkedHashMap<>();
        bundle.definitions().forEach(definition -> ids.put(definition.id(), UUID.randomUUID().toString()));
        var graph = new AdvancedGraphDocument();
        for(var definition : bundle.definitions()){
            var data = definition.data(); data.putString("Id", ids.get(definition.id()));
            if(definition.id().startsWith("graph:")){
                var function = AdvancedGraphDocument.FunctionGraph.fromTag(data);
                for(var node : function.nodes()){
                    if(AdvancedGraphFunctions.CALL_TYPE.equals(node.type())) node.data().putString(AdvancedGraphFunctions.FUNCTION_ID,
                            requiredId(ids, "graph:" + node.data().getString(AdvancedGraphFunctions.FUNCTION_ID)));
                    if(!node.data().getString(ScriptFunction.REFERENCE).isBlank()) node.data().putString(ScriptFunction.REFERENCE,
                            requiredId(ids, "lua:" + node.data().getString(ScriptFunction.REFERENCE)));
                }
                graph.functions().add(function);
            }else if(definition.id().startsWith("lua:")) graph.luaFunctions().add(ScriptFunction.fromTag(data));
            else throw new IllegalArgumentException("Unsupported ACC function");
        }
        var context = bundle.context();
        for(String key : context.getAllKeys()) graph.variables().put(key, AdvancedGraphDocument.Value.fromTag(context.getCompound(key)));
        graph.setTemplateId(requiredId(ids, bundle.root()));
        AdvancedLuaFunctions.synchronize(graph); AdvancedGraphFunctions.synchronizeCalls(graph);
        return graph;
    }
    private static String requiredId(Map<String, String> ids, String id){
        String result = ids.get(id);
        if(result == null) throw new IllegalArgumentException("Missing function dependency: " + id);
        return result;
    }

    public static CompoundTag handle(AdvancedContraptionControllerBlockEntity controller, ServerPlayer player,
                                     String action, CompoundTag request, String id){
        var result = new CompoundTag(); result.putString("Action", action); result.putLong("Token", request.getLong("Token"));
        try{
            var volumes = AccComputeStorage.volumes(controller, player).stream().filter(ComputeResources.Volume::removable).toList();
            if(action.equals("function_disk_catalog")){
                var entries = new ListTag(); var disks = new ListTag();
                for(var volume : volumes){
                    if(!volume.storage().readOnly("")){
                        var disk = new CompoundTag(); disk.putString("Id", volume.id().toString()); disk.putString("Label", volume.label()); disks.add(disk);
                    }
                    for(var stored : PortableFunctionLibrary.catalog(volume.storage(), DIRECTORY)){
                        if(!stored.bundle().root().startsWith("graph:")) continue;
                        var entry = new CompoundTag(); entry.putString("Volume", volume.id().toString()); entry.putString("Path", stored.path());
                        var function = AdvancedGraphDocument.FunctionGraph.fromTag(stored.bundle().entry().data());
                        var preview = new AdvancedGraphDocument.FunctionGraph(function.id(), function.name());
                        function.nodes().stream().filter(node -> AdvancedGraphFunctions.INPUT_TYPE.equals(node.type())
                                || AdvancedGraphFunctions.OUTPUT_TYPE.equals(node.type())).forEach(preview.nodes()::add);
                        entry.putString("Label", volume.label()); entry.put("Preview", preview.toTag()); entries.add(entry);
                    }
                }
                result.put("Entries", entries); result.put("Disks", disks);
                int hash = result.hashCode();
                if(request.getBoolean("Known") && request.getInt("Hash") == hash) return null;
                result.putInt("Hash", hash);
            }else{
                var volume = volumes.stream().filter(val -> val.id().toString().equals(request.getString("Volume"))).findFirst()
                        .orElseThrow(() -> new IOException("The disk is no longer connected"));
                if(action.equals("function_disk_save")){
                    var graph = AdvancedGraphDocument.fromTag(request.getCompound("Graph"));
                    for(var function : graph.luaFunctions()){
                        var stored = controller.luaFunction(function.id());
                        if(stored != null) function.data().putString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE,
                                stored.data().getString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE));
                    }
                    PortableFunctionLibrary.save(volume.storage(), DIRECTORY, capture(graph, id));
                    result.putString("Message", "Function saved to " + volume.label());
                }else if(action.equals("function_disk_import")){
                    String path = request.getString("Path");
                    if(!path.matches("createthrusters/functions/[a-f0-9-]+\\.nbt")) throw new IOException("Invalid function path");
                    var graph = copy(PortableFunctionLibrary.read(volume.storage(), path));
                    if(graph.function(graph.templateId()) == null) throw new IOException("The disk function is unavailable");
                    for(var function : graph.luaFunctions()) if(!controller.createLuaFunction(function)) throw new IOException("Could not import Lua dependency");
                    result.put("Graph", graph.toTag());
                }else throw new IOException("Unknown disk function action");
            }
            result.putBoolean("Success", true);
        }catch(IOException | RuntimeException ex){
            result.putBoolean("Success", false); result.putString("Message", ex.getMessage() == null ? "Disk is unavailable" : ex.getMessage());
        }
        return result;
    }
}
