package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphSnapshotPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ContraptionNetworkLinkerSnapshotPayload;
import com.rieno.gadgetsandgizmos.registry.CTFeatureToggles;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// Handle common client events
public final class CTClientEvents {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the CT client events
    private CTClientEvents() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Handle the client tick event
    public static void onClientTick(ClientTickEvent.Pre evt) {
        AnalogueContraptionControllerClientHandler.tick();
        AnalogueJoystickClientHandler.tick();
        HardwareControllerClient.tick();
        DoubleButtonClientHandler.tick();
        DoubleButtonSlotRenderer.tick();
        CTPhysicsGogglesClient.tick();
        CTActionKeys.tick();
        EntityLauncherClientInputHandler.tick();
        PhysicsStaffActionClient.tick();
        DiagnosticTabletClientInteraction.tick();
        ArmorStandPoseClientState.tick();
        PoweredZiplinePlacementHandler.clientTick();
        PoweredZiplineRidingHandler.clientTick();
        ShippingManifestClientHandler.tick();
        ThrusterSoundManager.tick();
        com.rieno.gadgetsandgizmos.lib.client.sound.AmbientSoundManager.tick();
        PhysicsGantryBeltWheelConnectionParticles.tick();
    }

    // Handle the screen render event
    public static void onScreenRender(ScreenEvent.Render.Post evt) {
        ClawDepthDebugHud.onRenderGuiLayer(evt);
        ArmorStandPoseClientState.renderOverlayButton(evt);
    }

    // Handle the screen mouse pressed event
    public static void onScreenMousePressed(ScreenEvent.MouseButtonPressed.Pre evt) {
        ArmorStandPoseClientState.handleOverlayClick(evt);
    }

    // Handle the client logout event
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut evt) {
        com.rieno.gadgetsandgizmos.lib.client.sound.AmbientSoundManager.clear();
        AdvancedControllerGraphSnapshotPayload.clearClientState();
        ContraptionNetworkLinkerSnapshotPayload.clearClientState();
        com.rieno.gadgetsandgizmos.lib.control.ControllerLinkerSnapshots.clear();
        AdvancedHudImageClient.clearServerImages();
        AccDisplayGuiProjection.clear();
        AccHologramWidgetClient.clear();
        CameraWidgetClient.clear();
        DiagnosticTabletGuiProjection.clear();
        DiagnosticTabletClientAppData.clear();
        com.rieno.gadgetsandgizmos.lib.tablet.TabletAppIconStyles.clear();
        com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.DigisablePlacementClient.clear();
        DoubleButtonClientHandler.reset();
        ArmorStandPoseClientState.reset();
        PhysicsGantryBeltWheelConnectionParticles.clear();
        PhysicsGantryBeltWheelShearsClient.clear();
        PoweredZiplineHandoffRenderer.clear();
        ShippingRouteSplineClient.clear();
        ShipDockApproachClient.clear();
        CTFeatureToggles.clearServerOverrides();
    }
}
