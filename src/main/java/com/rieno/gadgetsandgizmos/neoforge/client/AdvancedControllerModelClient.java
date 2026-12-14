package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlock;
import com.rieno.gadgetsandgizmos.content.ControllerEmbeddedMount;
import com.rieno.gadgetsandgizmos.lib.client.model.ConfigurableModel;
import com.rieno.gadgetsandgizmos.lib.geometry.BlockOutlineShapes;
import com.rieno.gadgetsandgizmos.lib.geometry.VoxelShapeTransforms;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Connect the local ACC model preference to cached models and three main outline boxes.
public final class AdvancedControllerModelClient{
    private static final VoxelShape SHAPE = Shapes.or(
            net.minecraft.world.level.block.Block.box(0, 0, 0, 16, 3, 16),
            net.minecraft.world.level.block.Block.box(0, 3, 7, 8, 9, 16),
            net.minecraft.world.level.block.Block.box(8, 3, 7, 16, 6, 16));
    private static final Map<BlockState, VoxelShape> MOUNTED = new ConcurrentHashMap<>();
    private static boolean previousChoice;
    private AdvancedControllerModelClient(){}
    public static boolean enabled(){ return CTConfigs.newControllerContentEnabled(); }
    public static void register(IEventBus bus){
        ConfigurableModel.register(ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "advanced_controller_model"),
                AdvancedControllerModelClient::enabled);
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            previousChoice = enabled();
            BlockOutlineShapes.register(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get(), AdvancedControllerModelClient::outline);
        }));
        bus.addListener((ModConfigEvent event) -> {
            if(event.getConfig().getSpec() != CTConfigs.SERVER_SPEC) return;
            Minecraft.getInstance().execute(() -> {
                boolean next = enabled();
                if(next != previousChoice){
                    previousChoice = next;
                    if(Minecraft.getInstance().level != null) Minecraft.getInstance().levelRenderer.allChanged();
                    CTClientFeatureVisibility.refresh();
                }
            });
        });
    }
    private static VoxelShape outline(BlockState state){
        if(!enabled()) return null;
        return MOUNTED.computeIfAbsent(state, value -> VoxelShapeTransforms.orient(SHAPE,
                value.getValue(AnalogueContraptionControllerBlock.FACING),
                value.getValue(AnalogueContraptionControllerBlock.HORIZONTAL_FACING),
                value.getValue(AnalogueContraptionControllerBlock.EMBEDDED_SLAB)
                        ? value.getValue(AnalogueContraptionControllerBlock.MOUNT_OFFSET) / (double)ControllerEmbeddedMount.PIXELS_PER_BLOCK : 0));
    }
}
