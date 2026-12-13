package com.rieno.gadgetsandgizmos.content.advanced;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryNode;
import com.rieno.gadgetsandgizmos.lib.graph.GraphTargetPortLayout;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.List;

// Request only selected endpoint schemas, keeping graph documents and runtime values out of discovery
public final class AdvancedGraphTargetSchemas{
    private static final List<String> SELECTION_KEYS = List.of("TargetData", AdvancedGraphCatalog.DATA_TARGETS_TAG,
            AdvancedGraphCatalog.DATA_TARGET_FACES_TAG, com.rieno.gadgetsandgizmos.lib.graph.GraphTargetSelection.ALIASES_TAG, "DataTargetPortIds", AdvancedGraphCatalog.MERGE_LIKE_PORTS_TAG);
    private AdvancedGraphTargetSchemas(){}
    public static CompoundTag query(AdvancedGraphDocument.Node node){
        var query = new CompoundTag(); query.putString("Node", node.id()); query.putString("Type", node.type());
        var selection = new CompoundTag();
        for(var key : SELECTION_KEYS) if(node.data().contains(key)) selection.put(key, node.data().get(key).copy());
        var face = node.data().getCompound("Defaults").getCompound("face");
        if(!face.isEmpty()){ var defaults = new CompoundTag(); defaults.put("face", face.copy()); selection.put("Defaults", defaults); }
        query.put("Selection", selection); return query;
    }
    public static CompoundTag describe(AdvancedContraptionControllerBlockEntity owner, CompoundTag query){
        var result = new CompoundTag(); result.put("Query", query.copy());
        var node = new AdvancedGraphDocument.Node(query.getString("Node"), query.getString("Type"), "", 0, 0, query.getCompound("Selection").copy());
        boolean multi = AdvancedGraphTargets.multiple(node);
        boolean writable = "set_block_data".equals(node.type()) || "direct_target_output".equals(node.type()) || "linker_face_output".equals(node.type());
        if(!multi && !List.of("direct_target_output", "linker_face_output", "discovered_target_input", "linker_face_input").contains(node.type())) return result;
        var targets = new java.util.ArrayList<ControllerDiscoveryNode>();
        if(multi) for(var raw : node.data().getList(AdvancedGraphCatalog.DATA_TARGETS_TAG, Tag.TAG_COMPOUND)){
            var target = ControllerDiscoveryNode.fromTag((CompoundTag)raw); if(target != null) targets.add(target);
        }
        if(targets.isEmpty()){
            var target = ControllerDiscoveryNode.fromTag(node.data().getCompound("TargetData")); if(target != null) targets.add(target);
        }
        var schemas = new ListTag();
        for(var target : targets){
            var schema = multi ? AdvancedContraptionControllerBlockEntity.graphDataTargetPortLayout(owner, node, target, writable)
                    : owner.graphSignalTargetPortLayout(node, target, writable);
            if(schema == null) return result;
            schemas.add(schema.toTag());
        }
        result.put("Schemas", schemas);
        result.put("Conditions", node.data().getCompound(com.rieno.gadgetsandgizmos.lib.graph.GraphInputVisibility.CONDITIONS_TAG).copy());
        return result;
    }
    public static boolean apply(AdvancedGraphDocument.Node node, CompoundTag result){
        var requested = result.getCompound("Query").copy(); requested.remove("Request");
        if(!query(node).equals(requested) || !result.contains("Schemas")) return false;
        var schemas = result.getList("Schemas", Tag.TAG_COMPOUND).stream().map(raw -> GraphTargetPortLayout.Target.fromTag((CompoundTag)raw)).toList();
        boolean writable = "set_block_data".equals(node.type()) || "direct_target_output".equals(node.type()) || "linker_face_output".equals(node.type());
        if(AdvancedGraphTargets.multiple(node)) AdvancedContraptionControllerBlockEntity.applyDataTargetPortLayout(node, schemas, writable);
        else{
            var ports = new CompoundTag(); if(!schemas.isEmpty()) for(var port : schemas.getFirst().ports()) ports.putString(port.id(), port.type());
            AdvancedContraptionControllerBlockEntity.clearDataPortGroups(node);
            node.data().remove("DynamicInputs"); node.data().remove("DynamicOutputs");
            node.data().put(writable ? "DynamicInputs" : "DynamicOutputs", ports);
        }
        node.data().put(com.rieno.gadgetsandgizmos.lib.graph.GraphInputVisibility.CONDITIONS_TAG, result.getCompound("Conditions").copy());
        var primary = ControllerDiscoveryNode.fromTag(node.data().getCompound("TargetData"));
        AdvancedContraptionControllerBlockEntity.configureDataTargetFaceOptions(node, primary);
        AdvancedContraptionControllerBlockEntity.configureLinkerFaceInputOptions(node, primary);
        return true;
    }
}
