package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.client.render.ModelParts;
import net.minecraft.resources.ResourceLocation;

// Share controller geometry with the vanilla model loader
public final class ControllerModelParts{
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final ResourceLocation ANALOGUE_CONTROLLER_BASE = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/block");
    public static final ResourceLocation ANALOGUE_CONTROLLER_JOYSTICK = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/joystick");
    public static final ResourceLocation ANALOGUE_CONTROLLER_THROTTLE = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/throttle_lever");
    public static final ResourceLocation ANALOGUE_CONTROLLER_CLOCK = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/clock");
    public static final ResourceLocation ANALOGUE_CONTROLLER_BUTTON_1 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/button_1");
    public static final ResourceLocation ANALOGUE_CONTROLLER_BUTTON_2 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/button_2");
    public static final ResourceLocation ANALOGUE_CONTROLLER_BUTTON_3 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/button_3");
    public static final ResourceLocation ANALOGUE_CONTROLLER_BUTTON_4 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/button_4");
    public static final ResourceLocation ANALOGUE_CONTROLLER_BUTTON_5 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/button_5");
    public static final ResourceLocation ANALOGUE_CONTROLLER_BUTTON_6 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/button_6");
    public static final ResourceLocation ANALOGUE_CONTROLLER_BUTTON_7 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/button_7");
    public static final ResourceLocation ANALOGUE_CONTROLLER_BUTTON_8 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/button_8");
    public static final ResourceLocation ANALOGUE_CONTROLLER_BUTTON_9 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/button_9");
    public static final ResourceLocation ANALOGUE_CONTROLLER_OMETER_0 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/ometer_0");
    public static final ResourceLocation ANALOGUE_CONTROLLER_OMETER_1 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_controller/ometer_1");
    public static final ResourceLocation ANALOGUE_CONTRAPTION_CONTROLLER_BODY = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_contraption_controller/block");
    public static final ResourceLocation ADVANCED_CONTROLLER_BASE = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/block");
    public static final ResourceLocation ADVANCED_CONTROLLER_JOYSTICK = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/joystick");
    public static final ResourceLocation ADVANCED_CONTROLLER_THROTTLE = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/throttle_lever");
    public static final ResourceLocation ADVANCED_CONTROLLER_CLOCK = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/clock");
    public static final ResourceLocation ADVANCED_CONTROLLER_BUTTON_1 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/button_1");
    public static final ResourceLocation ADVANCED_CONTROLLER_BUTTON_2 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/button_2");
    public static final ResourceLocation ADVANCED_CONTROLLER_BUTTON_3 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/button_3");
    public static final ResourceLocation ADVANCED_CONTROLLER_BUTTON_4 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/button_4");
    public static final ResourceLocation ADVANCED_CONTROLLER_BUTTON_5 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/button_5");
    public static final ResourceLocation ADVANCED_CONTROLLER_BUTTON_6 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/button_6");
    public static final ResourceLocation ADVANCED_CONTROLLER_BUTTON_7 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/button_7");
    public static final ResourceLocation ADVANCED_CONTROLLER_BUTTON_8 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/button_8");
    public static final ResourceLocation ADVANCED_CONTROLLER_BUTTON_9 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/button_9");
    public static final ResourceLocation ADVANCED_CONTROLLER_OMETER_0 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/ometer_0");
    public static final ResourceLocation ADVANCED_CONTROLLER_OMETER_1 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/ometer_1");
    public static final ResourceLocation ADVANCED_CONTRAPTION_CONTROLLER_BODY = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_contraption_controller/block");

    public static final ResourceLocation ANALOGUE_CONTRAPTION_CONTROLLER_OMETER_0 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_contraption_controller/ometer_0");

    public static final ResourceLocation ANALOGUE_CONTRAPTION_CONTROLLER_OMETER_1 = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_contraption_controller/ometer_1");

    private ControllerModelParts(){}
    public static void init(){ init(true); }
    public static void init(boolean portable){
        ModelParts.request(ANALOGUE_CONTRAPTION_CONTROLLER_BODY);
        ModelParts.request(ADVANCED_CONTRAPTION_CONTROLLER_BODY);
        ModelParts.request(ANALOGUE_CONTRAPTION_CONTROLLER_OMETER_0);
        ModelParts.request(ANALOGUE_CONTRAPTION_CONTROLLER_OMETER_1);
        if(!portable) return;
        ModelParts.request(ANALOGUE_CONTROLLER_BASE);
        ModelParts.request(ANALOGUE_CONTROLLER_JOYSTICK);
        ModelParts.request(ANALOGUE_CONTROLLER_THROTTLE);
        ModelParts.request(ANALOGUE_CONTROLLER_CLOCK);
        ModelParts.request(ANALOGUE_CONTROLLER_BUTTON_1);
        ModelParts.request(ANALOGUE_CONTROLLER_BUTTON_2);
        ModelParts.request(ANALOGUE_CONTROLLER_BUTTON_3);
        ModelParts.request(ANALOGUE_CONTROLLER_BUTTON_4);
        ModelParts.request(ANALOGUE_CONTROLLER_BUTTON_5);
        ModelParts.request(ANALOGUE_CONTROLLER_BUTTON_6);
        ModelParts.request(ANALOGUE_CONTROLLER_BUTTON_7);
        ModelParts.request(ANALOGUE_CONTROLLER_BUTTON_8);
        ModelParts.request(ANALOGUE_CONTROLLER_BUTTON_9);
        ModelParts.request(ANALOGUE_CONTROLLER_OMETER_0);
        ModelParts.request(ANALOGUE_CONTROLLER_OMETER_1);
        ModelParts.request(ADVANCED_CONTROLLER_BASE);
        ModelParts.request(ADVANCED_CONTROLLER_JOYSTICK);
        ModelParts.request(ADVANCED_CONTROLLER_THROTTLE);
        ModelParts.request(ADVANCED_CONTROLLER_CLOCK);
        ModelParts.request(ADVANCED_CONTROLLER_BUTTON_1);
        ModelParts.request(ADVANCED_CONTROLLER_BUTTON_2);
        ModelParts.request(ADVANCED_CONTROLLER_BUTTON_3);
        ModelParts.request(ADVANCED_CONTROLLER_BUTTON_4);
        ModelParts.request(ADVANCED_CONTROLLER_BUTTON_5);
        ModelParts.request(ADVANCED_CONTROLLER_BUTTON_6);
        ModelParts.request(ADVANCED_CONTROLLER_BUTTON_7);
        ModelParts.request(ADVANCED_CONTROLLER_BUTTON_8);
        ModelParts.request(ADVANCED_CONTROLLER_BUTTON_9);
        ModelParts.request(ADVANCED_CONTROLLER_OMETER_0);
        ModelParts.request(ADVANCED_CONTROLLER_OMETER_1);
    }
}
