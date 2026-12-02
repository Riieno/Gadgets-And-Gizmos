package com.rieno.gadgetsandgizmos.content.advanced;

import com.rieno.gadgetsandgizmos.lib.graph.GraphTargetSelection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

// Detach discovery metadata while retaining Lua projection and document normalization
public final class AdvancedGraphPeripheralSnapshot{
    private AdvancedGraphPeripheralSnapshot(){}

    public static AdvancedGraphDocument copy(AdvancedGraphDocument source){
        CompoundTag graph = new CompoundTag();
        graph.putInt("Version", AdvancedGraphDocument.CURRENT_VERSION);
        graph.putInt("Revision", source.revision());
        graph.put("Nodes", nodes(source.nodes()));
        ListTag functions = new ListTag();
        for(var original : source.functions()){
            CompoundTag function = new CompoundTag();
            function.putString("Id", original.id()); function.putString("Name", original.name());
            function.put("Nodes", nodes(original.nodes()));
            functions.add(function);
        }
        graph.put("Functions", functions);
        ListTag lua = new ListTag();
        for(var function : source.luaFunctions()) lua.add(function.toTag());
        graph.put("LuaFunctions", lua);
        return AdvancedGraphDocument.fromTag(graph);
    }

    private static ListTag nodes(java.util.List<AdvancedGraphDocument.Node> source){
        ListTag nodes = new ListTag();
        for(var node : source){
            CompoundTag snapshot = new CompoundTag();
            snapshot.putString("Id", node.id()); snapshot.putString("Type", node.type()); snapshot.putString("Label", node.label());
            snapshot.putDouble("X", node.x()); snapshot.putDouble("Y", node.y());
            // Lua definitions can fill instance defaults during the existing draft projection
            snapshot.put("Data", "createthrusters:lua".equals(node.type()) ? node.data().copy() : GraphTargetSelection.discoveryData(node.data()));
            nodes.add(snapshot);
        }
        return nodes;
    }
}
