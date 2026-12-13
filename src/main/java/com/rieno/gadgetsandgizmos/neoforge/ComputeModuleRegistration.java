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
            if(CTBlocks.COMPUTE_MODULE != null){
                ControllerDiscoveryRegistry.register(BuiltInRegistries.BLOCK.getKey(CTBlocks.COMPUTE_MODULE.get()), ControllerDiscoveryKind.UPGRADE_MODULE);
                com.simibubi.create.api.boiler.BoilerHeater.REGISTRY.register(CTBlocks.COMPUTE_MODULE.get(),
                        (level, pos, state) -> com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.boilerHeat(
                                com.rieno.gadgetsandgizmos.content.ComputeModuleBlockEntity.find(level, pos)));
            }
            if(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER != null) com.simibubi.create.api.boiler.BoilerHeater.REGISTRY.register(
                    CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get(), (level, pos, state) ->
                            com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.boilerHeat(
                                    com.rieno.gadgetsandgizmos.content.ComputeModuleBlockEntity.find(level, pos)));
            if(CTBlocks.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER != null) com.simibubi.create.api.boiler.BoilerHeater.REGISTRY.register(
                    CTBlocks.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER.get(), (level, pos, state) ->
                            com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.boilerHeat(
                                    com.rieno.gadgetsandgizmos.content.ComputeModuleBlockEntity.find(level, pos)));
        });
    }
    @SubscribeEvent public static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event){
        if(CTBlocks.COMPUTE_MODULE == null) return;
        var blocks = new java.util.ArrayList<net.minecraft.world.level.block.Block>();
        blocks.add(CTBlocks.COMPUTE_MODULE.get());
        if(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER != null) blocks.add(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get());
        if(CTBlocks.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER != null) blocks.add(CTBlocks.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER.get());
        event.registerBlock(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, (level, pos, state, entity, side) -> {
            var module = com.rieno.gadgetsandgizmos.content.ComputeModuleBlockEntity.find(level, pos);
            return module != null && (module.overclockSettings().enabled() || module.hasEnderLink()) ? module.thermalState().energyInput() : null;
        }, blocks.toArray(net.minecraft.world.level.block.Block[]::new));
        event.registerBlock(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, (level, pos, state, entity, side) -> {
            var module = com.rieno.gadgetsandgizmos.content.ComputeModuleBlockEntity.find(level, pos);
            return module != null && module.overclockSettings().enabled() ? module.coolantFlow() : null;
        }, blocks.toArray(net.minecraft.world.level.block.Block[]::new));
    }
}
