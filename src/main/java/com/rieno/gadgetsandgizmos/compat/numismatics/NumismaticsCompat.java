package com.rieno.gadgetsandgizmos.compat.numismatics;

import com.rieno.gadgetsandgizmos.lib.compat.numismatics.NumismaticsStorageAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

// Make the optional shop buffers available to the addon's smart storage network
public final class NumismaticsCompat{
    private NumismaticsCompat(){}

    @SuppressWarnings("unchecked")
    public static void registerCapabilities(RegisterCapabilitiesEvent event){
        for(var entry : BuiltInRegistries.BLOCK_ENTITY_TYPE.entrySet()){
            var id = entry.getKey().location();
            if(!"numismatics".equals(id.getNamespace()) || !"salepoint".equals(id.getPath())) continue;
            var type = (BlockEntityType<BlockEntity>)entry.getValue();
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (target, face) -> NumismaticsStorageAccess.items(target));
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, type, (target, face) -> NumismaticsStorageAccess.fluids(target));
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (target, face) -> NumismaticsStorageAccess.energy(target));
        }
    }
}
