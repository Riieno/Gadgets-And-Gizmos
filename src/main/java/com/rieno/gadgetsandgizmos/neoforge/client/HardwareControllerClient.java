package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.lib.client.control.HardwareControllers;

// Route independent device snapshots to controller sessions on the client thread
public final class HardwareControllerClient{
    private HardwareControllerClient(){}

    // Publish automatic bindings for existing controls and scoped bindings for selected devices
    public static void tick(){
        boolean joystick = com.rieno.gadgetsandgizmos.registry.CTBlockEntities.ANALOGUE_JOYSTICK != null;
        // Consumer integration: addon_HardwareControllerClient_1
        if(!AnalogueContraptionControllerClientHandler.acceptsHardwareControllerInput()
                && (!joystick || !AnalogueJoystickClientHandler.acceptsHardwareControllerInput())) return;
        // End consumer integration: addon_HardwareControllerClient_1
        var snapshot = HardwareControllers.snapshot();
        AnalogueContraptionControllerClientHandler.onHardwareControllerInput(snapshot.values());
        // Consumer integration: addon_HardwareControllerClient_2
        if(joystick) AnalogueJoystickClientHandler.onHardwareControllerInput(snapshot.automatic());
        // End consumer integration: addon_HardwareControllerClient_2
    }
}
