package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.lib.client.view.ViewInteractionClient;
import com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import com.rieno.gadgetsandgizmos.lib.compat.OptionalSubscriber;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

// Adapt native addon and Simulated input handlers to authenticated camera interaction
@OptionalSubscriber(modid = "createthrusters", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD, inferDependencies = false)
public final class CameraInteractionClient implements ViewInteractionClient.InputHandler{
    private CameraInteractionClient(){}
    @SubscribeEvent public static void setup(FMLClientSetupEvent event){
        event.enqueueWork(() -> {
            ViewInteractionClient.register(new CameraInteractionClient());
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(CameraInteractionClient::tick);
        });
    }

    // Surface slider dragging reuses the server's widget hit test without repeating button clicks
    private static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event){
        var mc = Minecraft.getInstance();
        if(!ViewInteractionClient.held() || mc.screen != null || mc.level == null || mc.player == null
                || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)
                || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        var clicked = com.rieno.gadgetsandgizmos.content.AccDisplayBlock.findDisplay(mc.level, hit.getBlockPos());
        if(clicked == null) return;
        var display = clicked.networkRoot();
        if(display == null || !"widgets".equals(display.displayFrame().getString("Mode"))) return;
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayWidgetInputPayload(
                com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget.of(display.getBlockPos(), SimulatedHelper.getContainingSubLevelId(display)), "", "", true));
    }

    @Override public boolean use(boolean down){
        var mc = Minecraft.getInstance();
        if(mc.player == null || mc.level == null) return false;
        var cursor = ViewInteractionContext.cursor(mc.player);
        if(cursor != null){
            var ref = cursor.target().reference();
            var controller = SimulatedHelper.findBlockEntity(mc.level, ref.subLevelId(), ref.blockPos(), com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity.class);
            if(controller != null && AccHologramControls.useFromCamera(controller, down)) return true;
        }
        if(down && cursor != null){
            var ref = cursor.target().reference();
            var display = SimulatedHelper.findBlockEntity(mc.level, ref.subLevelId(), ref.blockPos(), com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity.class);
            // Consumer integration: addon_camera_record
            if(display != null) AccHologramWidgetClient.record(display);
            // End consumer integration: addon_camera_record
        }
        return false;
    }

    private static boolean addonDragging(){
        // Consumer integration: addon_camera_dragging
        return AnalogueJoystickClientHandler.isDragging() || AccHologramWidgetClient.isDragging();
        // End consumer integration: addon_camera_dragging
    }
    @Override public boolean captured(){
        var mc = Minecraft.getInstance();
        if(mc.level != null && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit){
            var display = com.rieno.gadgetsandgizmos.content.AccDisplayBlock.findDisplay(mc.level, hit.getBlockPos());
            if(display != null && display.isSurfaceSlider(hit)) return true;
        }
        return addonDragging() || CameraWidgetClient.isDragging() || AccDisplayGuiProjection.isDragging()
                || AnalogueContraptionControllerClientHandler.physicalAdvancedController() != null;
    }
    @Override public boolean scroll(double horizontal, double vertical){
        return AnalogueContraptionControllerClientHandler.onMouseScroll(horizontal, vertical);
    }
    @Override public boolean key(int key, int scanCode, int action, int modifiers){
        if(AnalogueContraptionControllerClientHandler.onKeyInput(key, scanCode, action)) return true;
        return false;
    }
    @Override public boolean mouse(int button, int action, int modifiers){
        if(AnalogueContraptionControllerClientHandler.onMouseButton(button, action)) return true;
        return false;
    }
    @Override public void release(){
        AccHologramControls.release();
        // Consumer integration: addon_camera_release
        AnalogueJoystickClientHandler.releaseUse();
        // End consumer integration: addon_camera_release
        CameraWidgetClient.releaseWorld();
    }
}
