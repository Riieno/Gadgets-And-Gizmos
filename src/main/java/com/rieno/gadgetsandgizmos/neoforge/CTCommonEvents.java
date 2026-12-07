package com.rieno.gadgetsandgizmos.neoforge;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayDropdownSelectPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayDropdownOpenPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers;
import com.rieno.gadgetsandgizmos.neoforge.network.WorldHologramDataPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.WorldHologramConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.WorldHologramRequestPayload;
import com.mojang.logging.LogUtils;
import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.content.AdvancedNavigationTableBlockEntity;
import com.rieno.gadgetsandgizmos.content.AlternatorBlockEntity;
import com.rieno.gadgetsandgizmos.content.AndesiteCableBlockEntity;
import com.rieno.gadgetsandgizmos.content.IndustrialMotorBlockEntity;
import com.rieno.gadgetsandgizmos.content.FuelOxidizerBlockEntity;
import com.rieno.gadgetsandgizmos.content.PlayerMannequinEntity;
import com.rieno.gadgetsandgizmos.content.ThrusterBearingBlockEntity;
import com.rieno.gadgetsandgizmos.content.ThrusterBlockEntity;
import com.rieno.gadgetsandgizmos.content.VectorBearingBlockEntity;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueContraptionControllerConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueContraptionControllerCustomKeyPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueContraptionControllerDiscoveryNodePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueContraptionControllerDiscoveryRequestPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueContraptionControllerDiscoveryResultsPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueContraptionControllerGhostSlotsPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueContraptionControllerKeyPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedContraptionControllerGraphPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphActionResultPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphHistoryPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphSnapshotPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ScmConfigurationSnapshotPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerPublicSharePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerSharedGraphsPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerStoredTargetsPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerMouseInputPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerMouseCapturePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerPhysicalInteractionPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerProfilerPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedHudImageCatalogPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedHudImageDataPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedHudImageRequestPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedHudImageUploadPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedHudInteractionPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayTextInputOpenPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayTextInputPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayWidgetInputPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayModePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayTextScalePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayComputerInputPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayCameraControlPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayCameraTakeoverPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayCameraInteractPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AileronBearingConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueJoystickConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueJoystickDragPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueJoystickGhostSlotsPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ArmorStandPoseOpenPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ArmorStandPosePreferencePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ArmorStandPoseSyncPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.MannequinSkinChangePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.MannequinSkinChangeResultPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ClawGhostSlotsPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ContraptionNetworkLinkerSnapshotPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ContraptionNetworkLinkerSyncPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ContraptionNetworkLinkerAreaConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ContraptionNetworkLinkerAreaAdjustPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ControllerRuntimeSyncPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.BiDirectionalGearshiftConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DoubleButtonAppearancePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DoubleButtonConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DoubleButtonHoldPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletActionPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletAppSnapshotPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletAppIconsPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletRemoteOpenPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletReopenPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.FeatureToggleSyncPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.GizmosLinkHighlightPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.PathfinderDebugRendererPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.GraphV2ThemeSyncPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.GraphSoundPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.HardwareControllerInputPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.GyroscopeLinkConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.LecternPortableContraptionControllerKeyPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.LecternPortableContraptionControllerModePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.NavigationTableActionPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.FunctionPlotterDataPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.PhysicsGogglesDataPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.TeleportFrameResetPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.PhysicsGogglesDataRequestPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.PhysicsGogglesHeightPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.PhysicsGantryBeltWheelSelectionPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.PhysicsGantryBeltWheelShearPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.PortableContraptionControllerKeyPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.PortableContraptionControllerModePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.PortableContraptionControllerOpenPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ServerboundRopeKnotAttachPacket;
import com.rieno.gadgetsandgizmos.neoforge.network.ServerboundEntityLauncherInputPacket;
import com.rieno.gadgetsandgizmos.neoforge.network.ServerboundEntityLauncherAnchorControlPacket;
import com.rieno.gadgetsandgizmos.neoforge.network.ServerboundEntityLauncherPowerModePacket;
import com.rieno.gadgetsandgizmos.neoforge.network.ServerboundZiplineAttachPacket;
import com.rieno.gadgetsandgizmos.neoforge.network.ServerboundZiplineConfigPacket;
import com.rieno.gadgetsandgizmos.neoforge.network.ServerboundZiplineFollowChainPacket;
import com.rieno.gadgetsandgizmos.neoforge.network.ServerboundZiplineInputPacket;
import com.rieno.gadgetsandgizmos.neoforge.network.ServerboundZiplineMountPacket;
import com.rieno.gadgetsandgizmos.neoforge.network.ShippingManifestOpenPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ShippingManifestRefreshPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ShippingManifestUsesPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ShippingAutoRefuelPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ShippingRouteEditPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ShippingRouteSplinePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ShippingRouteVisibilityPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ShipDockConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ShipDockOpenPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ShipDockApproachPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ThrusterConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ThrusterFuelTankPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ThrusterSlotPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ThrusterBearingRangePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.VectorBearingConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.WorkerPodConfigPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.WorkerSkinChangePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.WorkerSkinChangeResultPayload;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import com.rieno.gadgetsandgizmos.registry.CTEntityTypes;
import com.rieno.gadgetsandgizmos.util.MobHauntingConversions;
import com.rieno.gadgetsandgizmos.util.ThrusterFuelData;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletAppStoreConfig;
import com.rieno.gadgetsandgizmos.lib.worker.WorkerRecipeCatalog;
import net.minecraft.core.Direction;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import com.rieno.gadgetsandgizmos.neoforge.network.ThrusterDyePresetPayload;

// Connect server lifecycle and gameplay events to the addon's stateful systems
public final class CTCommonEvents {
        /*--------------------------------------------------------##---------------------------------------------------------

        =======================================================================================================================
                                                               Constants
        =======================================================================================================================

        ------------------------------------------------------------##-----------------------------------------------------*/

        private static final Logger LOGGER = LogUtils.getLogger();

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the CT common events
    private CTCommonEvents() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Add the reload listeners
    public static void addReloadListeners(AddReloadListenerEvent evt) {
        evt.addListener((PreparableReloadListener) ThrusterFuelData.RELOAD_LISTENER);
        evt.addListener((PreparableReloadListener) MobHauntingConversions.RELOAD_LISTENER);
        evt.addListener((PreparableReloadListener) DiagnosticTabletAppStoreConfig.RELOAD_LISTENER);
    }

    // Warm the recipe index within the shared lookup budget after the server starts
    public static void warmWorkerRecipes(ServerStartedEvent evt){
        WorkerRecipeCatalog.invalidate();
        WorkerRecipeCatalog.prepareRelationships(evt.getServer().overworld());
    }

    // Register the entity attributes
    public static void registerEntityAttributes(EntityAttributeCreationEvent evt) {
        if (CTEntityTypes.PLAYER_MANNEQUIN != null) {
            evt.put(CTEntityTypes.PLAYER_MANNEQUIN.get(), PlayerMannequinEntity.createAttributes().build());
        }
    }

        // Register the payload handlers
        public static void registerPayloadHandlers(RegisterPayloadHandlersEvent event) {
                PayloadRegistrar registrar = event.registrar("4");
                CTPayloadTransfers.CHANNEL.register(registrar);
                CTPayloadTransfers.DISPLAY_DATA.register(registrar);
                AccNetworkPackets.registerPackets(registrar);
                registrar.playToServer(WorldHologramRequestPayload.TYPE, WorldHologramRequestPayload.STREAM_CODEC, WorldHologramRequestPayload::handle);
                registrar.playToServer(WorldHologramConfigPayload.TYPE, WorldHologramConfigPayload.STREAM_CODEC, WorldHologramConfigPayload::handle);
                registrar.playToClient(WorldHologramDataPayload.TYPE, WorldHologramDataPayload.STREAM_CODEC, WorldHologramDataPayload::handle);
                registrar.playToServer(com.rieno.gadgetsandgizmos.neoforge.network.ServerboundPlayerActionInputPacket.TYPE,
                        com.rieno.gadgetsandgizmos.neoforge.network.ServerboundPlayerActionInputPacket.STREAM_CODEC,
                        com.rieno.gadgetsandgizmos.neoforge.network.ServerboundPlayerActionInputPacket::handle);
                // ------------------------------------THRUSTERS / ANALOGUE CONTROLS------------------------------------
                registrar.playToServer(ThrusterBearingRangePayload.TYPE, ThrusterBearingRangePayload.STREAM_CODEC,
                                ThrusterBearingRangePayload::handle);
                registrar.playToServer(ThrusterDyePresetPayload.TYPE,
                        ThrusterDyePresetPayload.STREAM_CODEC,
                        ThrusterDyePresetPayload::handle);
                registrar.playToServer(ThrusterConfigPayload.TYPE, ThrusterConfigPayload.STREAM_CODEC,
                                ThrusterConfigPayload::handle);
                registrar.playToServer(ThrusterFuelTankPayload.TYPE, ThrusterFuelTankPayload.STREAM_CODEC,
                                ThrusterFuelTankPayload::handle);
                registrar.playToServer(ThrusterSlotPayload.TYPE, ThrusterSlotPayload.STREAM_CODEC,
                                ThrusterSlotPayload::handle);
                registrar.playToServer(AnalogueJoystickConfigPayload.TYPE, AnalogueJoystickConfigPayload.STREAM_CODEC,
                                AnalogueJoystickConfigPayload::handle);
                registrar.playToServer(AnalogueJoystickGhostSlotsPayload.TYPE, AnalogueJoystickGhostSlotsPayload.STREAM_CODEC,
                                AnalogueJoystickGhostSlotsPayload::handle);
                registrar.playToServer(AnalogueJoystickDragPayload.TYPE, AnalogueJoystickDragPayload.STREAM_CODEC,
                                AnalogueJoystickDragPayload::handle);

                registrar.playToServer(ClawGhostSlotsPayload.TYPE, ClawGhostSlotsPayload.STREAM_CODEC,
                                ClawGhostSlotsPayload::handle);





                // ------------------------------------ADVANCED GRAPH / HUD------------------------------------











                // ------------------------------------DISPLAYS / PORTABLE CONTROLS------------------------------------









                registrar.playToServer(PortableContraptionControllerKeyPayload.TYPE, PortableContraptionControllerKeyPayload.STREAM_CODEC,
                                PortableContraptionControllerKeyPayload::handle);
                registrar.playToServer(PortableContraptionControllerModePayload.TYPE, PortableContraptionControllerModePayload.STREAM_CODEC,
                                PortableContraptionControllerModePayload::handle);
                registrar.playToServer(PortableContraptionControllerOpenPayload.TYPE, PortableContraptionControllerOpenPayload.STREAM_CODEC,
                                PortableContraptionControllerOpenPayload::handle);
                registrar.playToServer(LecternPortableContraptionControllerKeyPayload.TYPE, LecternPortableContraptionControllerKeyPayload.STREAM_CODEC,
                                LecternPortableContraptionControllerKeyPayload::handle);
                registrar.playToServer(LecternPortableContraptionControllerModePayload.TYPE, LecternPortableContraptionControllerModePayload.STREAM_CODEC,
                                LecternPortableContraptionControllerModePayload::handle);
                // ------------------------------------BLOCK CONFIG / NAVIGATION------------------------------------
                registrar.playToServer(GyroscopeLinkConfigPayload.TYPE, GyroscopeLinkConfigPayload.STREAM_CODEC,
                                GyroscopeLinkConfigPayload::handle);
                registrar.playToServer(DoubleButtonConfigPayload.TYPE, DoubleButtonConfigPayload.STREAM_CODEC,
                                DoubleButtonConfigPayload::handle);
                registrar.playToServer(DoubleButtonAppearancePayload.TYPE, DoubleButtonAppearancePayload.STREAM_CODEC,
                                DoubleButtonAppearancePayload::handle);
                registrar.playToServer(DoubleButtonHoldPayload.TYPE, DoubleButtonHoldPayload.STREAM_CODEC,
                                DoubleButtonHoldPayload::handle);
                registrar.playToServer(BiDirectionalGearshiftConfigPayload.TYPE, BiDirectionalGearshiftConfigPayload.STREAM_CODEC,
                                BiDirectionalGearshiftConfigPayload::handle);
                registrar.playToServer(VectorBearingConfigPayload.TYPE, VectorBearingConfigPayload.STREAM_CODEC,
                                VectorBearingConfigPayload::handle);
                registrar.playToServer(AileronBearingConfigPayload.TYPE, AileronBearingConfigPayload.STREAM_CODEC,
                                AileronBearingConfigPayload::handle);
                registrar.playToServer(NavigationTableActionPayload.TYPE, NavigationTableActionPayload.STREAM_CODEC,
                                NavigationTableActionPayload::handle);
                // ------------------------------------SHIPPING / TOOLS------------------------------------





                registrar.playToServer(ShipDockConfigPayload.TYPE, ShipDockConfigPayload.STREAM_CODEC,
                                ShipDockConfigPayload::handle);
                registrar.playToServer(WorkerPodConfigPayload.TYPE, WorkerPodConfigPayload.STREAM_CODEC,
                                WorkerPodConfigPayload::handle);
                registrar.playToServer(WorkerSkinChangePayload.TYPE, WorkerSkinChangePayload.STREAM_CODEC,
                                WorkerSkinChangePayload::handle);
                registrar.playToServer(DiagnosticTabletActionPayload.TYPE, DiagnosticTabletActionPayload.STREAM_CODEC,
                                DiagnosticTabletActionPayload::handle);
                registrar.playToServer(com.rieno.gadgetsandgizmos.neoforge.network.DigisableSchematicUploadPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.DigisableSchematicUploadPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.DigisableSchematicUploadPayload::handle);

                registrar.playBidirectional(ContraptionNetworkLinkerAreaConfigPayload.TYPE,
                                ContraptionNetworkLinkerAreaConfigPayload.STREAM_CODEC,
                                ContraptionNetworkLinkerAreaConfigPayload::handle);

                registrar.playToServer(ArmorStandPoseSyncPayload.TYPE, ArmorStandPoseSyncPayload.STREAM_CODEC,
                                ArmorStandPoseSyncPayload::handle);
                registrar.playToServer(MannequinSkinChangePayload.TYPE, MannequinSkinChangePayload.STREAM_CODEC,
                                MannequinSkinChangePayload::handle);
                registrar.playToServer(ArmorStandPosePreferencePayload.TYPE, ArmorStandPosePreferencePayload.STREAM_CODEC,
                                ArmorStandPosePreferencePayload::handle);
                registrar.playToServer(PhysicsGantryBeltWheelShearPayload.TYPE,
                                PhysicsGantryBeltWheelShearPayload.STREAM_CODEC,
                                PhysicsGantryBeltWheelShearPayload::handle);
                // ------------------------------------ROPES / LAUNCHERS------------------------------------
                registrar.playToServer(ServerboundZiplineMountPacket.TYPE, ServerboundZiplineMountPacket.STREAM_CODEC,
                                ServerboundZiplineMountPacket::handle);
                registrar.playToServer(ServerboundZiplineInputPacket.TYPE, ServerboundZiplineInputPacket.STREAM_CODEC,
                                ServerboundZiplineInputPacket::handle);
                registrar.playToServer(ServerboundZiplineAttachPacket.TYPE, ServerboundZiplineAttachPacket.STREAM_CODEC,
                                ServerboundZiplineAttachPacket::handle);
                registrar.playToServer(ServerboundZiplineConfigPacket.TYPE, ServerboundZiplineConfigPacket.STREAM_CODEC,
                                ServerboundZiplineConfigPacket::handle);
                registrar.playToServer(ServerboundZiplineFollowChainPacket.TYPE, ServerboundZiplineFollowChainPacket.STREAM_CODEC,
                                ServerboundZiplineFollowChainPacket::handle);
                registrar.playToServer(ServerboundRopeKnotAttachPacket.TYPE, ServerboundRopeKnotAttachPacket.STREAM_CODEC,
                                ServerboundRopeKnotAttachPacket::handle);
                registrar.playToServer(ServerboundEntityLauncherInputPacket.TYPE, ServerboundEntityLauncherInputPacket.STREAM_CODEC,
                                ServerboundEntityLauncherInputPacket::handle);
                registrar.playToServer(ServerboundEntityLauncherAnchorControlPacket.TYPE, ServerboundEntityLauncherAnchorControlPacket.STREAM_CODEC,
                                ServerboundEntityLauncherAnchorControlPacket::handle);
                registrar.playToServer(ServerboundEntityLauncherPowerModePacket.TYPE, ServerboundEntityLauncherPowerModePacket.STREAM_CODEC,
                                ServerboundEntityLauncherPowerModePacket::handle);
                // ------------------------------------CLIENT MENUS / GRAPH SYNC------------------------------------
                registrar.playToClient(TeleportFrameResetPayload.TYPE, TeleportFrameResetPayload.STREAM_CODEC,
                                TeleportFrameResetPayload::handle);

                registrar.playBidirectional(ShipDockApproachPayload.TYPE, ShipDockApproachPayload.STREAM_CODEC, ShipDockApproachPayload::handle);
                registrar.playToClient(ShipDockOpenPayload.TYPE, ShipDockOpenPayload.STREAM_CODEC,
                                ShipDockOpenPayload::handle);
                registrar.playToClient(ArmorStandPoseOpenPayload.TYPE, ArmorStandPoseOpenPayload.STREAM_CODEC,
                                ArmorStandPoseOpenPayload::handle);
                registrar.playToClient(MannequinSkinChangeResultPayload.TYPE,
                                MannequinSkinChangeResultPayload.STREAM_CODEC,
                                MannequinSkinChangeResultPayload::handle);










                registrar.playToClient(WorkerSkinChangeResultPayload.TYPE,
                                WorkerSkinChangeResultPayload.STREAM_CODEC,
                                WorkerSkinChangeResultPayload::handle);

                registrar.optional().playToClient(com.rieno.gadgetsandgizmos.neoforge.network.ScmConfigurationDeltaPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.ScmConfigurationDeltaPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.ScmConfigurationDeltaPayload::handle);




                registrar.optional().playToServer(
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeResyncPayload.TYPE,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeResyncPayload.STREAM_CODEC,
                                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeResyncPayload::handle);




                registrar.playToClient(GizmosLinkHighlightPayload.TYPE, GizmosLinkHighlightPayload.STREAM_CODEC,
                                GizmosLinkHighlightPayload::handle);
                registrar.playToClient(PathfinderDebugRendererPayload.TYPE,
                                PathfinderDebugRendererPayload.STREAM_CODEC,
                                PathfinderDebugRendererPayload::handle);

                // ------------------------------------CLIENT RUNTIME / CONFIG------------------------------------


                CTPayloadTransfers.CHANNEL.playToClient(registrar, DiagnosticTabletAppSnapshotPayload.TYPE,
                                DiagnosticTabletAppSnapshotPayload.STREAM_CODEC,
                                DiagnosticTabletAppSnapshotPayload::handle);
                registrar.playToClient(DiagnosticTabletAppIconsPayload.TYPE,
                                DiagnosticTabletAppIconsPayload.STREAM_CODEC,
                                DiagnosticTabletAppIconsPayload::handle);
                registrar.playToClient(DiagnosticTabletRemoteOpenPayload.TYPE,
                                DiagnosticTabletRemoteOpenPayload.STREAM_CODEC,
                                DiagnosticTabletRemoteOpenPayload::handle);
                registrar.playToClient(DiagnosticTabletReopenPayload.TYPE,
                                DiagnosticTabletReopenPayload.STREAM_CODEC,
                                DiagnosticTabletReopenPayload::handle);



                registrar.playToClient(PhysicsGantryBeltWheelSelectionPayload.TYPE,
                                PhysicsGantryBeltWheelSelectionPayload.STREAM_CODEC,
                                PhysicsGantryBeltWheelSelectionPayload::handle);
        }

        // Sync the feature toggles to player
        public static void syncFeatureTogglesToPlayer(ServerPlayer player) {
            AccSettingsSync.syncFeatureTogglesToPlayer(player);
        }

        // Sync the feature toggles to all players
        public static void syncFeatureTogglesToAllPlayers() {
            AccSettingsSync.syncFeatureTogglesToAllPlayers();
        }

        // Sync the graph V2 theme to player
        public static void syncGraphV2ThemeToPlayer(ServerPlayer player) {
            AccSettingsSync.syncGraphV2ThemeToPlayer(player);
        }

        // Sync the graph V2 theme to all players
        public static void syncGraphV2ThemeToAllPlayers() {
            AccSettingsSync.syncGraphV2ThemeToAllPlayers();
        }

    // Register the capabilities
    public static void registerCapabilities(RegisterCapabilitiesEvent evt) {
        if(net.neoforged.fml.ModList.get().isLoaded("numismatics"))
            com.rieno.gadgetsandgizmos.compat.numismatics.NumismaticsCompat.registerCapabilities(evt);
        // ------------------------------------STORAGE CAPABILITIES------------------------------------
        if (CTBlockEntities.SHIPPING_MANIFEST != null) {
            evt.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CTBlockEntities.SHIPPING_MANIFEST.get(),
                    (com.rieno.gadgetsandgizmos.content.ShippingManifestBlockEntity be, Direction side) ->
                            be.getContainerItemHandler(side));
        }
        if (CTBlockEntities.SHIP_DOCK != null) {
            evt.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CTBlockEntities.SHIP_DOCK.get(),
                    (com.rieno.gadgetsandgizmos.content.ShipDockBlockEntity be, Direction side) ->
                            be.getLevel() != null && be.getLevel().isClientSide ? be.getItemBuffer() : be.networkResources());
            evt.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CTBlockEntities.SHIP_DOCK.get(),
                    (com.rieno.gadgetsandgizmos.content.ShipDockBlockEntity be, Direction side) ->
                            be.getLevel() != null && be.getLevel().isClientSide ? be.getFluidBuffer() : be.networkResources());
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.SHIP_DOCK.get(),
                    (com.rieno.gadgetsandgizmos.content.ShipDockBlockEntity be, Direction side) ->
                            be.getLevel() != null && be.getLevel().isClientSide ? be.getEnergyBuffer() : be.networkResources());
        }
        if (CTBlockEntities.THRUSTER != null) {
            evt.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CTBlockEntities.THRUSTER.get(),
                    (ThrusterBlockEntity be, Direction side) -> be.getFuelTank());
            evt.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CTBlockEntities.THRUSTER.get(),
                    (ThrusterBlockEntity be, Direction side) -> be.getItemInventory());
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.THRUSTER.get(),
                    (ThrusterBlockEntity be, Direction side) -> be.isFocusedMode() ? be.getFocusInput() : null);
        }
        if (CTBlockEntities.FUEL_OXIDIZER != null) {
            evt.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CTBlockEntities.FUEL_OXIDIZER.get(),
                    (FuelOxidizerBlockEntity be, Direction side) -> be.getFluidHandler(side));
        }
        if (CTBlockEntities.ALTERNATOR != null) {
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.ALTERNATOR.get(),
                    (AlternatorBlockEntity be, Direction side) -> be.canExtractEnergyFrom(side) ? be.getEnergyStorage() : null);
        }
        if (CTBlockEntities.THRUSTER_BEARING != null) {
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.THRUSTER_BEARING.get(),
                    (ThrusterBearingBlockEntity be, Direction side) -> be.canAcceptAssemblyEnergyFrom(side)
                            ? be.getAssemblyEnergyHandler()
                            : null);
            evt.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CTBlockEntities.THRUSTER_BEARING.get(),
                    (ThrusterBearingBlockEntity be, Direction side) -> be.canAcceptAssemblyFluidFrom(side)
                            ? be.getAssemblyFluidHandler()
                            : null);
        }
        if (CTBlockEntities.VECTOR_BEARING != null) {
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.VECTOR_BEARING.get(),
                    (VectorBearingBlockEntity be, Direction side) -> be.canAcceptAssemblyEnergyFrom(side)
                            ? be.getAssemblyEnergyHandler()
                            : null);
            evt.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CTBlockEntities.VECTOR_BEARING.get(),
                    (VectorBearingBlockEntity be, Direction side) -> be.canAcceptAssemblyFluidFrom(side)
                            ? be.getAssemblyFluidHandler()
                            : null);
        }
        if(CTBlockEntities.AILERON_BEARING != null){
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.AILERON_BEARING.get(),
                    (be, side) -> be.canAcceptAssemblyEnergyFrom(side) ? be.getAssemblyEnergyHandler() : null);
            evt.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CTBlockEntities.AILERON_BEARING.get(),
                    (be, side) -> be.canAcceptAssemblyFluidFrom(side) ? be.getAssemblyFluidHandler() : null);
        }
        if (CTBlockEntities.ANDESITE_CABLE != null) {
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.ANDESITE_CABLE.get(),
                    (AndesiteCableBlockEntity be, Direction side) -> be.getEnergyView(side));
        }
        if (CTBlockEntities.BLACKSTONE_PIPE != null) {
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.BLACKSTONE_PIPE.get(),
                    (com.rieno.gadgetsandgizmos.content.BlackstonePipeBlockEntity be, Direction side) -> be.getEnergyView(side));
            evt.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CTBlockEntities.BLACKSTONE_PIPE.get(),
                    (com.rieno.gadgetsandgizmos.content.BlackstonePipeBlockEntity be, Direction side) -> be.getFluidView());
        }
        if (CTBlockEntities.ADVANCED_NAVIGATION_TABLE != null) {
            evt.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CTBlockEntities.ADVANCED_NAVIGATION_TABLE.get(),
                    (AdvancedNavigationTableBlockEntity be, Direction side) -> be.getItemHandler());
        }
        if (CTBlockEntities.INDUSTRIAL_MOTOR != null) {
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.INDUSTRIAL_MOTOR.get(),
                    (IndustrialMotorBlockEntity be, Direction side) -> be.getEnergyStorage());
        }
        if (CTBlockEntities.SMART_VAULT != null) {
            evt.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CTBlockEntities.SMART_VAULT.get(),
                    (com.rieno.gadgetsandgizmos.content.SmartVaultBlockEntity be, Direction side) ->
                            be.getLevel() != null && be.getLevel().isClientSide ? be.getItemHandler() : be.networkResources());
        }
        if (CTBlockEntities.SMART_TANK != null) {
            evt.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CTBlockEntities.SMART_TANK.get(),
                    (com.rieno.gadgetsandgizmos.content.SmartTankBlockEntity be, Direction side) ->
                            be.getLevel() != null && be.getLevel().isClientSide ? be.getFluidHandler() : be.networkResources());
        }
        if (CTBlockEntities.SMART_BATTERY != null) {
            evt.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CTBlockEntities.SMART_BATTERY.get(),
                    (com.rieno.gadgetsandgizmos.content.SmartBatteryBlockEntity be, Direction side) ->
                            be.getLevel() != null && be.getLevel().isClientSide ? be.getEnergyHandler() : be.networkResources());
        }
        // ------------------------------------OPTIONAL COMPAT------------------------------------
        if (ModList.get().isLoaded("computercraft")) {

            try {
                Class<?> compatRegistrarClass = Class.forName("com.rieno.gadgetsandgizmos.compat.computercraft.ComputerCraftCompatRegistrar");
                Method registerMethod = compatRegistrarClass.getMethod("registerCapabilities", RegisterCapabilitiesEvent.class);
                registerMethod.invoke(null, evt);
            } catch (ReflectiveOperationException err) {
                LOGGER.error("Failed to register ComputerCraft compatibility capabilities", err);
            }
        }
                if (ModList.get().isLoaded("curios")) {

                        try {
                                Class<?> compatRegistrarClass = Class.forName("com.rieno.gadgetsandgizmos.compat.curios.CuriosCompatRegistrar");
                                Method registerMethod = compatRegistrarClass.getMethod("register", RegisterCapabilitiesEvent.class);
                                registerMethod.invoke(null, evt);
                        } catch (ReflectiveOperationException err) {
                                LOGGER.error("Failed to register Curios compatibility capabilities", err);
                        }
                }
                if (ModList.get().isLoaded("accessories")) {

                        try {
                                Class<?> compatRegistrarClass = Class.forName("com.rieno.gadgetsandgizmos.compat.accessories.AccessoriesCompatRegistrar");
                                Method registerMethod = compatRegistrarClass.getMethod("register");
                                registerMethod.invoke(null);
                        } catch (ReflectiveOperationException err) {
                                LOGGER.error("Failed to register Accessories compatibility", err);
                        }
                }
    }
}
