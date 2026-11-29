package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.client.input.ClientInputHandlers;
import net.minecraft.resources.ResourceLocation;

// Bind this distribution's controller input to the shared routing API
public final class AccClientInput{
    private AccClientInput(){}
    public static void register(){
        ClientInputHandlers.register(ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "controller"), new ClientInputHandlers.Handler(){
            @Override public boolean key(int key, int scanCode, int action){ return AnalogueContraptionControllerClientHandler.onKeyInput(key, scanCode, action); }
            @Override public boolean move(double yaw, double pitch){ return AnalogueContraptionControllerClientHandler.onMouseMove(yaw, pitch); }
            @Override public boolean button(int button, int action){ return AnalogueContraptionControllerClientHandler.onMouseButton(button, action); }
            @Override public boolean scroll(double horizontal, double vertical){ return AnalogueContraptionControllerClientHandler.onMouseScroll(horizontal, vertical); }
        });
    }
}
