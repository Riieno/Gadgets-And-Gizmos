package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.compat.createpropulsion.PropulsionLidarGraphData;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDataProvider;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

import java.util.Map;

// Expose a Propulsion lidar's detection, filter and latest hit to the get and set data nodes
@Pseudo
@Mixin(targets = "dev.propulsionteam.propulsionsimulated.content.lidar.LidarBlockEntity", remap = false)
public abstract class PropulsionLidarGraphDataMixin implements AdvancedGraphDataProvider{
    @Override public Map<String, String> graphReadableData(){ return PropulsionLidarGraphData.readable(); }
    @Override public Map<String, String> graphWritableData(){ return PropulsionLidarGraphData.writable(); }

    @Override public AdvancedGraphDocument.Value readGraphData(String field){
        return PropulsionLidarGraphData.read((BlockEntity)(Object)this, field);
    }

    @Override public boolean writeGraphData(String field, AdvancedGraphDocument.Value val){
        return PropulsionLidarGraphData.write((BlockEntity)(Object)this, field, val);
    }
}
