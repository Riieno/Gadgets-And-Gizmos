package com.rieno.gadgetsandgizmos.neoforge;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.neoforge.network.*;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Share controller packet registration independently of unrelated addon content
public final class AccNetworkPackets{
    private AccNetworkPackets(){}
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static void register(RegisterPayloadHandlersEvent event){
        PayloadRegistrar registrar = event.registrar("4");
        CTPayloadTransfers.CHANNEL.register(registrar);
        CTPayloadTransfers.DISPLAY_DATA.register(registrar);
// Consumer integration: addon_AccNetworkPackets_1
// End consumer integration: addon_AccNetworkPackets_1

        registerPackets(registrar);
    }
    public static void registerPackets(PayloadRegistrar registrar){
        registrar.playToServer(PhysicsGogglesDataRequestPayload.TYPE, PhysicsGogglesDataRequestPayload.STREAM_CODEC, PhysicsGogglesDataRequestPayload::handle);
        registrar.playToServer(PhysicsGogglesHeightPayload.TYPE, PhysicsGogglesHeightPayload.STREAM_CODEC, PhysicsGogglesHeightPayload::handle);
        registrar.playToClient(PhysicsGogglesDataPayload.TYPE, PhysicsGogglesDataPayload.STREAM_CODEC, PhysicsGogglesDataPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, FunctionPlotterDataPayload.TYPE,
                FunctionPlotterDataPayload.STREAM_CODEC, FunctionPlotterDataPayload::handle);
        registrar.playToClient(FeatureToggleSyncPayload.TYPE, FeatureToggleSyncPayload.STREAM_CODEC, FeatureToggleSyncPayload::handle);
        registrar.playToServer(AnalogueContraptionControllerGhostSlotsPayload.TYPE, AnalogueContraptionControllerGhostSlotsPayload.STREAM_CODEC,
                                AnalogueContraptionControllerGhostSlotsPayload::handle);
        registrar.playToServer(AnalogueContraptionControllerDiscoveryRequestPayload.TYPE, AnalogueContraptionControllerDiscoveryRequestPayload.STREAM_CODEC,
                                AnalogueContraptionControllerDiscoveryRequestPayload::handle);
        registrar.playToServer(AnalogueContraptionControllerDiscoveryNodePayload.TYPE, AnalogueContraptionControllerDiscoveryNodePayload.STREAM_CODEC,
                                AnalogueContraptionControllerDiscoveryNodePayload::handle);
        registrar.playToServer(AnalogueContraptionControllerKeyPayload.TYPE, AnalogueContraptionControllerKeyPayload.STREAM_CODEC,
                                AnalogueContraptionControllerKeyPayload::handle);
        registrar.playToServer(AnalogueContraptionControllerConfigPayload.TYPE, AnalogueContraptionControllerConfigPayload.STREAM_CODEC,
                                AnalogueContraptionControllerConfigPayload::handle);
        registrar.playToServer(AnalogueContraptionControllerCustomKeyPayload.TYPE, AnalogueContraptionControllerCustomKeyPayload.STREAM_CODEC,
                                AnalogueContraptionControllerCustomKeyPayload::handle);
        CTPayloadTransfers.CHANNEL.playToServer(registrar, AdvancedContraptionControllerGraphPayload.TYPE, AdvancedContraptionControllerGraphPayload.STREAM_CODEC,
                                AdvancedContraptionControllerGraphPayload::handle);
        registrar.playToServer(AdvancedControllerMouseInputPayload.TYPE, AdvancedControllerMouseInputPayload.STREAM_CODEC,
                                AdvancedControllerMouseInputPayload::handle);
        registrar.playToClient(AdvancedControllerMouseCapturePayload.TYPE, AdvancedControllerMouseCapturePayload.STREAM_CODEC,
                                AdvancedControllerMouseCapturePayload::handle);
        registrar.playToServer(AdvancedControllerPhysicalInteractionPayload.TYPE,
                                AdvancedControllerPhysicalInteractionPayload.STREAM_CODEC,
                                AdvancedControllerPhysicalInteractionPayload::handle);
        registrar.playToServer(HardwareControllerInputPayload.TYPE, HardwareControllerInputPayload.STREAM_CODEC,
                                HardwareControllerInputPayload::handle);
        registrar.playToServer(AdvancedControllerProfilerPayload.TYPE, AdvancedControllerProfilerPayload.STREAM_CODEC,
                                AdvancedControllerProfilerPayload::handle);
        registrar.playToServer(com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphProfilerRequestPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphProfilerRequestPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphProfilerRequestPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphProfilePayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphProfilePayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphProfilePayload::handle);
        registrar.playToClient(com.rieno.gadgetsandgizmos.acc.AccComputeBudgetPayload.TYPE,
                                com.rieno.gadgetsandgizmos.acc.AccComputeBudgetPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.acc.AccComputeBudgetPayload::handle);
        registrar.playToServer(AdvancedHudImageRequestPayload.TYPE, AdvancedHudImageRequestPayload.STREAM_CODEC,
                                AdvancedHudImageRequestPayload::handle);
        registrar.playToServer(AdvancedHudImageUploadPayload.TYPE, AdvancedHudImageUploadPayload.STREAM_CODEC,
                                AdvancedHudImageUploadPayload::handle);
        registrar.playToServer(com.rieno.gadgetsandgizmos.neoforge.network.AccHologramControlPayload.TYPE,
                com.rieno.gadgetsandgizmos.neoforge.network.AccHologramControlPayload.STREAM_CODEC,
                com.rieno.gadgetsandgizmos.neoforge.network.AccHologramControlPayload::handle);
        registrar.playToServer(com.rieno.gadgetsandgizmos.neoforge.network.AccHologramPlanePayload.TYPE,
                com.rieno.gadgetsandgizmos.neoforge.network.AccHologramPlanePayload.STREAM_CODEC,
                com.rieno.gadgetsandgizmos.neoforge.network.AccHologramPlanePayload::handle);
        registrar.playToServer(AdvancedHudInteractionPayload.TYPE, AdvancedHudInteractionPayload.STREAM_CODEC,
                                AdvancedHudInteractionPayload::handle);
// Consumer integration: addon_AccNetworkPackets_2
registrar.playToServer(com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayAttackPayload.TYPE,
                        com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayAttackPayload.STREAM_CODEC,
                        com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayAttackPayload::handle);
                registrar.playToServer(AccDisplayWidgetInputPayload.TYPE, AccDisplayWidgetInputPayload.STREAM_CODEC,
                                AccDisplayWidgetInputPayload::handle);

registrar.playToServer(AccDisplayTextInputPayload.TYPE, AccDisplayTextInputPayload.STREAM_CODEC,
                                AccDisplayTextInputPayload::handle);

registrar.playToServer(AccDisplayDropdownSelectPayload.TYPE,
                        AccDisplayDropdownSelectPayload.STREAM_CODEC,
                        AccDisplayDropdownSelectPayload::handle);

registrar.playToServer(AccDisplayModePayload.TYPE, AccDisplayModePayload.STREAM_CODEC,
                                AccDisplayModePayload::handle);

registrar.playToServer(AccDisplayTextScalePayload.TYPE, AccDisplayTextScalePayload.STREAM_CODEC,
                                AccDisplayTextScalePayload::handle);

registrar.playToServer(AccDisplayComputerInputPayload.TYPE,
                                AccDisplayComputerInputPayload.STREAM_CODEC,
                                AccDisplayComputerInputPayload::handle);

registrar.playToServer(AccDisplayCameraControlPayload.TYPE,
                                AccDisplayCameraControlPayload.STREAM_CODEC,
                                AccDisplayCameraControlPayload::handle);

registrar.playToServer(AccDisplayCameraTakeoverPayload.TYPE,
                                AccDisplayCameraTakeoverPayload.STREAM_CODEC, AccDisplayCameraTakeoverPayload::handle);

registrar.playToServer(AccDisplayCameraInteractPayload.TYPE,
                                AccDisplayCameraInteractPayload.STREAM_CODEC, AccDisplayCameraInteractPayload::handle);

registrar.playToServer(ShippingManifestRefreshPayload.TYPE, ShippingManifestRefreshPayload.STREAM_CODEC,
                                ShippingManifestRefreshPayload::handle);

registrar.playToServer(ShippingManifestUsesPayload.TYPE, ShippingManifestUsesPayload.STREAM_CODEC,
                                ShippingManifestUsesPayload::handle);
// End consumer integration: addon_AccNetworkPackets_2

        registrar.playToServer(ShippingAutoRefuelPayload.TYPE, ShippingAutoRefuelPayload.STREAM_CODEC,
                                ShippingAutoRefuelPayload::handle);
        registrar.playToServer(ShippingRouteVisibilityPayload.TYPE,
                                ShippingRouteVisibilityPayload.STREAM_CODEC,
                                ShippingRouteVisibilityPayload::handle);
        registrar.playToServer(ShippingRouteEditPayload.TYPE,
                                ShippingRouteEditPayload.STREAM_CODEC,
                                ShippingRouteEditPayload::handle);
        CTPayloadTransfers.CHANNEL.playToServer(registrar, ContraptionNetworkLinkerSyncPayload.TYPE, ContraptionNetworkLinkerSyncPayload.STREAM_CODEC,
                                ContraptionNetworkLinkerSyncPayload::handle);
        registrar.playToServer(ContraptionNetworkLinkerAreaAdjustPayload.TYPE,
                                ContraptionNetworkLinkerAreaAdjustPayload.STREAM_CODEC,
                                ContraptionNetworkLinkerAreaAdjustPayload::handle);
        registrar.playToClient(AnalogueContraptionControllerDiscoveryResultsPayload.TYPE, AnalogueContraptionControllerDiscoveryResultsPayload.STREAM_CODEC,
                                AnalogueContraptionControllerDiscoveryResultsPayload::handle);
// Consumer integration: addon_AccNetworkPackets_3
if(net.neoforged.fml.ModList.get().isLoaded("create"))
            registrar.playToClient(ShippingManifestOpenPayload.TYPE, ShippingManifestOpenPayload.STREAM_CODEC,
                                    ShippingManifestOpenPayload::handle);
// End consumer integration: addon_AccNetworkPackets_3

        CTPayloadTransfers.CHANNEL.playToClient(registrar, AdvancedControllerStoredTargetsPayload.TYPE, AdvancedControllerStoredTargetsPayload.STREAM_CODEC,
                                AdvancedControllerStoredTargetsPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, AdvancedControllerSharedGraphsPayload.TYPE, AdvancedControllerSharedGraphsPayload.STREAM_CODEC,
                                AdvancedControllerSharedGraphsPayload::handle);
        registrar.playToClient(AdvancedControllerPublicSharePayload.TYPE,
                                AdvancedControllerPublicSharePayload.STREAM_CODEC,
                                AdvancedControllerPublicSharePayload::handle);
        registrar.playToClient(AdvancedControllerGraphActionResultPayload.TYPE, AdvancedControllerGraphActionResultPayload.STREAM_CODEC,
                                AdvancedControllerGraphActionResultPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerLuaSourceResultPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerLuaSourceResultPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerLuaSourceResultPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerFilesPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerFilesPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerFilesPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerLuaPeripheralsPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerLuaPeripheralsPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerLuaPeripheralsPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerTargetPreviewPayload.TYPE,
                        com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerTargetPreviewPayload.STREAM_CODEC,
                        com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerTargetPreviewPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, AdvancedControllerGraphHistoryPayload.TYPE, AdvancedControllerGraphHistoryPayload.STREAM_CODEC,
                                AdvancedControllerGraphHistoryPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, AdvancedControllerGraphSnapshotPayload.TYPE,
                                AdvancedControllerGraphSnapshotPayload.STREAM_CODEC,
                                AdvancedControllerGraphSnapshotPayload::handle);
        registrar.playToClient(ScmConfigurationSnapshotPayload.TYPE,
                                ScmConfigurationSnapshotPayload.STREAM_CODEC,
                                ScmConfigurationSnapshotPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, AdvancedControllerRuntimePayload.TYPE, AdvancedControllerRuntimePayload.STREAM_CODEC,
                                AdvancedControllerRuntimePayload::handle);
        CTPayloadTransfers.CHANNEL.playToServer(registrar, com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftRuntimePayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftRuntimePayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftRuntimePayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeEventsPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeEventsPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeEventsPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeDeltaPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeDeltaPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeDeltaPayload::handle);
        registrar.playToClient(AdvancedHudImageCatalogPayload.TYPE, AdvancedHudImageCatalogPayload.STREAM_CODEC,
                                AdvancedHudImageCatalogPayload::handle);
        registrar.playToClient(AdvancedHudImageDataPayload.TYPE, AdvancedHudImageDataPayload.STREAM_CODEC,
                                AdvancedHudImageDataPayload::handle);
registrar.playToClient(AccDisplayTextInputOpenPayload.TYPE, AccDisplayTextInputOpenPayload.STREAM_CODEC,
                                AccDisplayTextInputOpenPayload::handle);

registrar.playToClient(AccDisplayDropdownOpenPayload.TYPE,
                        AccDisplayDropdownOpenPayload.STREAM_CODEC,
                        AccDisplayDropdownOpenPayload::handle);

        registrar.playToClient(ShippingRouteSplinePayload.TYPE,
                                ShippingRouteSplinePayload.STREAM_CODEC,
                                ShippingRouteSplinePayload::handle);
        registrar.playToClient(ControllerRuntimeSyncPayload.TYPE, ControllerRuntimeSyncPayload.STREAM_CODEC,
                                ControllerRuntimeSyncPayload::handle);
        CTPayloadTransfers.CHANNEL.playToClient(registrar, ContraptionNetworkLinkerSnapshotPayload.TYPE,
                                ContraptionNetworkLinkerSnapshotPayload.STREAM_CODEC,
                                ContraptionNetworkLinkerSnapshotPayload::handle);
        registrar.playToClient(GraphV2ThemeSyncPayload.TYPE,
                                                GraphV2ThemeSyncPayload.STREAM_CODEC,
                                                GraphV2ThemeSyncPayload::handle);
        registrar.playToClient(GraphSoundPayload.TYPE,
                                GraphSoundPayload.STREAM_CODEC,
                                GraphSoundPayload::handle);
    }
}
