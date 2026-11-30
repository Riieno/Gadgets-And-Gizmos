package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

// Render the upper compute module from its own inventory and light states
@com.rieno.gadgetsandgizmos.lib.compat.OptionalSubscriber(modid = CreateThrusters.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD, inferDependencies = false)
public final class ComputeModuleClient{
    private ComputeModuleClient(){}
    @SubscribeEvent public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event){
        event.enqueueWork(() -> com.rieno.gadgetsandgizmos.lib.client.render.BlockHoverOverlay.register(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "compute_module"), hit -> {
                    var level = net.minecraft.client.Minecraft.getInstance().level;
                    if(level == null) return null;
                    var host = com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper.findBlockEntityIncludingSubLevels(level, hit.getBlockPos());
                    if(host == null || host.getLevel() == null) return null;
                    var module = com.rieno.gadgetsandgizmos.lib.control.UpgradeModuleConnections.find(host.getLevel(), host.getBlockPos());
                    return module instanceof com.rieno.gadgetsandgizmos.content.ComputeModuleBlockEntity compute ? compute : null;
                }));
    }
    @SubscribeEvent public static void colors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event){
        for(var entry : com.rieno.gadgetsandgizmos.registry.CTItems.COMPUTE_UPGRADES.values()){
            var item = entry.get();
            if(item.kind() == com.rieno.gadgetsandgizmos.lib.control.ComputeUpgradeItem.Kind.MINIDISK)
                event.register((stack, layer) -> layer == 0 ? 0xFF000000 | item.color() : -1, item);
        }
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event){
        if(CTBlockEntities.COMPUTE_MODULE != null) event.registerBlockEntityRenderer(
                CTBlockEntities.COMPUTE_MODULE.get(), ctx -> new com.rieno.gadgetsandgizmos.lib.client.render.ComputeModuleMonitorRenderer<>(
                        (com.rieno.gadgetsandgizmos.content.ComputeModuleBlockEntity module) -> com.rieno.gadgetsandgizmos.registry.CTBlocks.ACC_DISPLAY_SLAB.get().defaultBlockState()
                                .setValue(com.rieno.gadgetsandgizmos.content.AccDisplayBlock.FACING, module.getBlockState().getValue(com.rieno.gadgetsandgizmos.content.ComputeModuleBlock.FACING))
                                .setValue(com.rieno.gadgetsandgizmos.content.AccDisplayBlock.Y_ALIGNMENT, com.rieno.gadgetsandgizmos.content.AccDisplayBlock.Alignment.NEGATIVE),
                        module -> module.getBlockState().getValue(com.rieno.gadgetsandgizmos.content.ComputeModuleBlock.FACING)));
    }
}
