package com.rieno.gadgetsandgizmos.neoforge;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryKind;
import com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryRegistry;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

// Register addon-owned upgrade discovery without coupling shared ACC sources to its content
@EventBusSubscriber(modid = CreateThrusters.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class ComputeModuleRegistration{
    private ComputeModuleRegistration(){}
    @SubscribeEvent public static void setup(FMLCommonSetupEvent event){
        event.enqueueWork(() -> {
            if(CTBlocks.COMPUTE_MODULE != null) ControllerDiscoveryRegistry.register(
                    BuiltInRegistries.BLOCK.getKey(CTBlocks.COMPUTE_MODULE.get()), ControllerDiscoveryKind.UPGRADE_MODULE);
        });
    }
}
