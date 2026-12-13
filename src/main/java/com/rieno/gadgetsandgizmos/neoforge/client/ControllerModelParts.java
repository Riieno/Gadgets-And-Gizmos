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
    public static final ResourceLocation ANALOGUE_CONTRAPTION_CONTROLLER_BODY = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/analogue_contraption_controller/block");
    public static final ResourceLocation ADVANCED_CONTROLLER_BASE = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_controller/block");
    public static final ResourceLocation ADVANCED_CONTRAPTION_CONTROLLER_BODY = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_contraption_controller/block");
    public static final ResourceLocation CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER_BODY = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/creative_advanced_contraption_controller/block");

    public static final ResourceLocation ADVANCED_CONTRAPTION_CONTROLLER_NEW_BODY = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_contraption_controller/block_new");
    public static final ResourceLocation ADVANCED_CONTRAPTION_CONTROLLER_LID = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_contraption_controller/lid");
    public static final ResourceLocation ADVANCED_CONTRAPTION_CONTROLLER_TRANSLUCENT_LID = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/advanced_contraption_controller/lid_translucent");

    private ControllerModelParts(){}
    public static void init(){ init(true); }
    public static void init(boolean portable){
        ModelParts.request(ANALOGUE_CONTRAPTION_CONTROLLER_BODY);
        ModelParts.request(ADVANCED_CONTRAPTION_CONTROLLER_BODY);
        ModelParts.request(ADVANCED_CONTRAPTION_CONTROLLER_NEW_BODY);
        ModelParts.request(ADVANCED_CONTRAPTION_CONTROLLER_TRANSLUCENT_LID);
        ModelParts.request(CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER_BODY);
        if(!portable) return;
        ModelParts.request(ANALOGUE_CONTROLLER_BASE);
        ModelParts.request(ADVANCED_CONTROLLER_BASE);
    }
}
