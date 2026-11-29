package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.content.AccDisplayBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;

// Install connected display models for both vanilla and optional-mod runtimes
public final class AccDisplayCreateClient{
    private AccDisplayCreateClient(){}

    public static void modifyModels(ModelEvent.ModifyBakingResult evt){
        AccDisplayConnectedTextures.register();
        evt.getModels().replaceAll((key, model) -> {
            if(ModelResourceLocation.INVENTORY_VARIANT.equals(key.getVariant())) return model;
            var block = BuiltInRegistries.BLOCK.get(key.id());
            return block instanceof AccDisplayBlock ? AccDisplayConnectedTextures.wrap(block, model) : model;
        });
    }
}
