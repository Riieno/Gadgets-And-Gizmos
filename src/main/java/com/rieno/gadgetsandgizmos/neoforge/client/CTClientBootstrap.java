package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.client.render.ProfileHeadItemRenderer;
import com.rieno.gadgetsandgizmos.lib.client.render.AreaHighlightRenderTypes;
import com.rieno.gadgetsandgizmos.lib.client.render.ClientParticleRange;
import com.rieno.gadgetsandgizmos.lib.client.render.ClientParticleScreenCoverage;
import com.rieno.gadgetsandgizmos.lib.client.render.ParticleRenderOrdering;
import com.rieno.gadgetsandgizmos.lib.client.render.SoftParticleRenderTypes;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientRegistry;
import com.rieno.gadgetsandgizmos.lib.client.ui.SoundCatalog;
import com.rieno.gadgetsandgizmos.lib.client.ui.ItemPickerScreen;
import com.rieno.gadgetsandgizmos.lib.client.ui.PaintedSelectionModal;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletData;
import com.rieno.gadgetsandgizmos.content.IonThrusterStacks;
import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.content.ZiplineRidingController;
import com.rieno.gadgetsandgizmos.particle.worldspace.WorldSpaceParticleEmitter;
import com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.AppStore;
import com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.Settings;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.registry.CTItems;
import com.rieno.gadgetsandgizmos.registry.CTSoundEvents;
import com.rieno.gadgetsandgizmos.ponder.CTPonderPlugin;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphSnapshotPayload;
import com.simibubi.create.foundation.block.render.ReducedDestroyEffects;
import com.simibubi.create.foundation.item.render.SimpleCustomRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import com.simibubi.create.content.decoration.copycat.CopycatBlock;
import net.createmod.ponder.foundation.PonderIndex;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

// Register the client screens, renderers, input handlers and overlays
public final class CTClientBootstrap {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final Logger CT_LOGGER = LogUtils.getLogger();
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the CT client bootstrap
    private CTClientBootstrap() {
    }

    // Register the CT client bootstrap
    public static void register(IEventBus modEventBus, ModContainer modContainer) {
        GravitationalAttunementClient.register();
        com.rieno.gadgetsandgizmos.lib.client.input.ClientBlockInteractions.registerAttack(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.rieno.gadgetsandgizmos.CreateThrusters.MOD_ID, "display"),
                AccDisplayClientScreens::attack);
        com.rieno.gadgetsandgizmos.lib.client.render.ControlScreenProjections.register(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.rieno.gadgetsandgizmos.CreateThrusters.MOD_ID, "controller_editor"),
                be -> be instanceof com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity,
                AccDisplayGuiProjection::ownedSession);

        com.rieno.gadgetsandgizmos.lib.client.render.GuiTextShadows.registerScreens(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "screens"),
                "com.rieno.gadgetsandgizmos");
        var snapshots = com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.DISPLAY_DATA;
        snapshots.installClient(payload -> com.rieno.gadgetsandgizmos.lib.client.PayloadTransferClient.send(
                com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL, payload), (target, data) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if(mc.level == null) return;
            var entity = com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper.findLoadedBlockEntityExact(
                    mc.level, target.subLevelId(), target.pos());
            var display = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.find(entity,
                    com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity.class);
            if(display != null) display.applyClientSnapshot(data, mc.level.registryAccess());
        });
        if(ModList.get().isLoaded("createpropulsion")) modEventBus.addListener(
                com.rieno.gadgetsandgizmos.compat.createpropulsion.client.PropulsionPlumeDyeRenderer::registerShaders);
        com.rieno.gadgetsandgizmos.neoforge.network.WorldHologramDataPayload.installClientHandler(WorldHologramClient::accept);
        modEventBus.addListener(WorldHologramClient::registerReloadListeners);
        modEventBus.addListener(AdvancedHudImageClient::registerReloadListeners);
        NeoForge.EVENT_BUS.addListener(WorldHologramClient::onClientTick);
        com.rieno.gadgetsandgizmos.lib.physics.ClientEffectGate.installRange(
                owner -> com.rieno.gadgetsandgizmos.lib.client.render.ClientRenderDistance.within(owner, Double.MAX_VALUE));
        ParticleRenderOrdering.registerAfterClouds(SoftParticleRenderTypes.fastAlphaEmissiveMetaballBillboard());
        ParticleRenderOrdering.registerAfterClouds(SoftParticleRenderTypes.fastAlphaEmissiveStreakBillboard());
        ParticleRenderOrdering.registerAfterClouds(SoftParticleRenderTypes.fastEmissiveMetaballBillboard());
        ParticleRenderOrdering.registerAfterClouds(SoftParticleRenderTypes.fastEmissiveStreakBillboard());
        WorldSpaceParticleEmitter.installViewDistanceSpawner((level, options, position, velocity) -> {
            if (level instanceof ClientLevel clientLevel) {
                ClientParticleRange.addWithinViewDistance(clientLevel, options, position, velocity);
            }
        });
        WorldSpaceParticleEmitter.installViewCoverageProbe((level, start, end, radius) ->
                level instanceof ClientLevel clientLevel
                        ? ClientParticleScreenCoverage.projectedWidth(clientLevel, start, end, radius) : 0.0D);
        AdvancedControllerGraphSnapshotPayload.installClientHandler(
                AnalogueContraptionControllerClientHandler::applyAdvancedGraphSnapshot);
        ZiplineRidingController.install(new ZiplineRidingControllerImpl());
        CTClientConfigScreen.register(modContainer);
        CTPartialModels.init();
        ControllerModelParts.init();
        AccClientInput.register();
        com.rieno.gadgetsandgizmos.lib.client.render.CustomItemModels.register(modEventBus,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "contraption_network_linker"),
                CTItems.CONTRAPTION_NETWORK_LINKER, ContraptionNetworkLinkerItemRenderer::new);
        modEventBus.addListener((FMLClientSetupEvent evt) -> {
            evt.enqueueWork(() -> {
                AccDisplayTargetPreview.register();
                ItemPickerScreen.setDefaultAppearance(PaintedSelectionModal.Appearance.standard("createthrusters"));
                if(CTItems.RATCHET_COGWHEEL != null) SoundCatalog.registerIcon(CTSoundEvents.RATCHET_GEAR_CLICK.getId(),
                        () -> new ItemStack(CTItems.RATCHET_COGWHEEL.get()));
                AccClientServices.start();
                com.rieno.gadgetsandgizmos.lib.client.view.ViewSceneRenderer.setMinimumRefreshRate(
                        () -> com.rieno.gadgetsandgizmos.config.CTConfigs.CLIENT.cameraMinimumRefreshRate.get());
                com.rieno.gadgetsandgizmos.lib.client.view.ViewSceneRenderer.setResolution(
                        () -> com.rieno.gadgetsandgizmos.config.CTConfigs.CLIENT.cameraFeedResolution.get());
                com.rieno.gadgetsandgizmos.lib.client.view.ViewLodCompat.setEnabled(
                        () -> com.rieno.gadgetsandgizmos.config.CTConfigs.CLIENT.cameraFeedLods.get());
                if (ModList.get().isLoaded("veil")) VeilColoredLightBackend.install();
                SoftParticleRenderTypes.setShaderPackActiveSupplier(ShaderPackClientCompat::isActive);
                if (ShaderPackClientCompat.canBindWorldTarget()) {
                    SoftParticleRenderTypes.setShaderPackWorldTargetBinder(ShaderPackClientCompat::bindWorldTarget);
                }
                TabletAppClientRegistry.registerIfAbsent(DiagnosticTabletData.appId("app_store"), new AppStore());
                TabletAppClientRegistry.registerIfAbsent(DiagnosticTabletData.appId("settings"), new Settings());
                TabletAppClientRegistry.registerIfAbsent(DiagnosticTabletData.appId("nfc"),
                        new com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.Nfc());
                TabletAppClientRegistry.registerIfAbsent(DiagnosticTabletData.appId("rdp"),
                        new com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.RemoteDesktop(CTColorPickerAppearance.DEFAULT));
                TabletAppClientRegistry.registerIfAbsent(DiagnosticTabletData.appId("gg_auto"),
                        new com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.GgAuto());
                TabletAppClientRegistry.registerIfAbsent(DiagnosticTabletData.appId("media"),
                        new com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.Media());
                TabletAppClientRegistry.registerIfAbsent(DiagnosticTabletData.appId("redstone_link"),
                        new com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.RedstoneLink(CTColorPickerAppearance.DEFAULT));
                com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.Media.registerIcon();
                DiagnosticTabletMediaClient.register();
                com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.PaidTabletAppClients.register();
                BlackstoneCasingConnectedTextures.register();
                AccDisplayConnectedTextures.register();
                SmartStorageConnectedTextures.register();
                registerAccDisplayRenderLayers();
                registerIonThrusterItemModel();
                if(net.neoforged.fml.ModList.get().isLoaded("curios"))
                    com.rieno.gadgetsandgizmos.compat.curios.client.CuriosHeadwearCompat.register();
                CTClientRenderers.registerVisualizers();
            });
        });
        modEventBus.addListener((FMLLoadCompleteEvent evt) -> evt.enqueueWork(CTClientBootstrap::ct$runLateClientBootstrap));
        modEventBus.addListener(CTPhysicsGogglesClient::registerKeyMappings);
        modEventBus.addListener(CameraRenderer::registerModels);
        modEventBus.addListener(CTActionKeys::registerKeyMappings);
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers evt) -> CTClientRenderers.registerRenderers(evt));
        modEventBus.addListener(PortableContraptionControllerPlayerLayer::register);
        modEventBus.addListener((ModelEvent.ModifyBakingResult evt) -> CTClientRenderers.modifyBakingResult(evt));
        modEventBus.addListener(BlackstonePipeModel::registerParts);
        modEventBus.addListener(BlackstonePipeModel::wrapModels);
        modEventBus.addListener(CTClientBootstrap::registerBlockColors);
        modEventBus.addListener((RegisterMenuScreensEvent evt) -> CTClientScreens.registerMenuScreens(evt));
        modEventBus.addListener((RegisterParticleProvidersEvent evt) -> CTClientParticles.registerParticleProviders(evt));
        modEventBus.addListener(CTClientBootstrap::registerClientExtensions);

        modEventBus.addListener((RegisterShadersEvent evt) -> {
            try {
                AreaHighlightRenderTypes.onRegisterShaders(evt);
            } catch (java.io.IOException err) {
                throw new RuntimeException("Failed to register area highlight shader", err);
            }
        });
    }

    // Register the block colors
    private static void registerBlockColors(RegisterColorHandlersEvent.Block evt) {
        evt.register(CopycatBlock.wrappedColor(), CTBlocks.COPYCAT_DOUBLE_BUTTON.get());
    }

    // Register the ACC display render layers
    private static void registerAccDisplayRenderLayers() {
        if (CTBlocks.ACC_DISPLAY == null) {
            return;
        }
        ItemBlockRenderTypes.setRenderLayer(CTBlocks.ACC_DISPLAY.get(), RenderType.cutoutMipped());
        ItemBlockRenderTypes.setRenderLayer(CTBlocks.ACC_DISPLAY_BLOCK.get(), RenderType.cutoutMipped());
        ItemBlockRenderTypes.setRenderLayer(CTBlocks.ACC_DISPLAY_PANEL.get(), RenderType.cutoutMipped());
        ItemBlockRenderTypes.setRenderLayer(CTBlocks.ACC_DISPLAY_HALF_PANEL.get(), RenderType.cutoutMipped());
        ItemBlockRenderTypes.setRenderLayer(CTBlocks.ACC_DISPLAY_SLAB.get(), RenderType.cutoutMipped());
        ItemBlockRenderTypes.setRenderLayer(CTBlocks.SMART_TANK.get(), RenderType.cutoutMipped());
    }

    // Select the focused-engine model for Thrusters with an installed Lens
    private static void registerIonThrusterItemModel() {
        if (CTItems.THRUSTER == null) {
            return;
        }
        ItemProperties.register(CTItems.THRUSTER.get(),
                ResourceLocation.fromNamespaceAndPath("createthrusters", "ion_thruster"),
                (stack, level, entity, seed) -> IonThrusterStacks.isIonThruster(stack) ? 1.0F : 0.0F);
    }

    // Register the client extensions
    private static void registerClientExtensions(RegisterClientExtensionsEvent evt) {
        evt.registerItem(ProfileHeadItemRenderer.extensions(),
                CTItems.CUSTOM_MANNEQUIN.get());
        evt.registerItem(PhysicsGogglesHeightClient.armorExtensions(), CTItems.PHYSICS_GOGGLES.get());
        evt.registerItem(SimpleCustomRenderer.create(CTItems.THRUSTER_DYE.get(), new ThrusterDyeItemRenderer()),
                CTItems.THRUSTER_DYE.get());
        evt.registerBlock(
                new ReducedDestroyEffects(),
                CTBlocks.ANALOGUE_CONTRAPTION_CONTROLLER.get(),
                CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get());
        evt.registerItem(
                SimpleCustomRenderer.create(
                        CTItems.PORTABLE_CONTRAPTION_CONTROLLER.get(),
                        new PortableContraptionControllerItemRenderer()),
                CTItems.PORTABLE_CONTRAPTION_CONTROLLER.get());
        evt.registerItem(
                SimpleCustomRenderer.create(
                        CTItems.ADVANCED_PORTABLE_CONTRAPTION_CONTROLLER.get(),
                        new PortableContraptionControllerItemRenderer()),
                CTItems.ADVANCED_PORTABLE_CONTRAPTION_CONTROLLER.get());
        evt.registerItem(
                SimpleCustomRenderer.create(
                        CTItems.DIAGNOSTIC_TABLET.get(), new DiagnosticTabletItemRenderer()),
                CTItems.DIAGNOSTIC_TABLET.get());
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Run the late client bootstrap
    private static void ct$runLateClientBootstrap() {

        ct$ensurePonderPluginRegistered();
        FtbLibraryScreenCompat.registerAdvancedControllerScreenBlacklist();

        NeoForge.EVENT_BUS.addListener(CTClientCommands::registerClientCommands);
        if(net.neoforged.fml.ModList.get().isLoaded("create_flight_control")){
            NeoForge.EVENT_BUS.addListener(com.rieno.gadgetsandgizmos.compat.flightcontrol.client.FlightControlClient::onRenderWorld);
        }
        NeoForge.EVENT_BUS.addListener(CTPhysicsStaffOverlayRenderer::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(ConvertedSmartContainerRenderer::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(PortableContraptionControllerItemRenderer::onRenderHand);
        NeoForge.EVENT_BUS.addListener(SupporterHeadClientEvents::onItemTooltip);
        NeoForge.EVENT_BUS.addListener(ThrusterDyeTooltips::onItemTooltip);

        NeoForge.EVENT_BUS.addListener(CTGantryAnchorDebugRenderer::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(CTPathfinderDebugRenderer::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(ShipDockApproachClient::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(ShipDockApproachClient::onRenderGui);
        NeoForge.EVENT_BUS.addListener(ShipDockApproachClient::onMouseScrolling);
        NeoForge.EVENT_BUS.addListener(ShippingRouteSplineClient::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(ShippingManifestRenderer::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(PoweredZiplinePlacementHandler::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(PoweredZiplineHandoffRenderer::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(ContraptionNetworkLinkerFaceRenderer::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(ContraptionNetworkLinkerFaceRenderer::onMouseScrolling);
        NeoForge.EVENT_BUS.addListener(PoweredZiplinePlacementHandler::onInteractionKeyMappingTriggered);
        NeoForge.EVENT_BUS.addListener(PhysicsGantryBeltWheelShearsClient::onInteractionKeyMappingTriggered);
        NeoForge.EVENT_BUS.addListener(ShipDockApproachClient::onInteractionKeyMappingTriggered);
        NeoForge.EVENT_BUS.addListener(ShippingRouteSplineClient::onInteractionKeyMappingTriggered);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletClientInteraction::onInteractionKeyMappingTriggered);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletClientInteraction::onKeyInput);
        NeoForge.EVENT_BUS.addListener(com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.DigisablePlacementClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.DigisablePlacementClient::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.DigisablePlacementClient::onRenderGui);
        NeoForge.EVENT_BUS.addListener(com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.DigisablePlacementClient::onMouseScrolling);
        NeoForge.EVENT_BUS.addListener(EntityLauncherClientInputHandler::onInteractionKeyMappingTriggered);
        NeoForge.EVENT_BUS.addListener(EntityLauncherClientInputHandler::onRenderGui);
        NeoForge.EVENT_BUS.addListener(CTActionKeys::onItemTooltip);
        NeoForge.EVENT_BUS.addListener(PhysicsStaffActionClient::onInteractionKeyMappingTriggered);
        NeoForge.EVENT_BUS.addListener(ShippingManifestClientHandler::onMouseScrolling);
        NeoForge.EVENT_BUS.addListener(AccDisplayGuiProjection::onMouseScrolling);
        NeoForge.EVENT_BUS.addListener(AccDisplayGuiProjection::onClientTick);
        NeoForge.EVENT_BUS.addListener(AccHologramWidgetClient::onInteraction);
        NeoForge.EVENT_BUS.addListener(AccHologramWidgetClient::onClientTick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, AccHologramPlaneClient::onInteraction);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, AccHologramPlaneClient::onScroll);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(AccHologramPlaneClient::onTick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(AccHologramControls::onInteraction);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(AccHologramControls::onTick);
        NeoForge.EVENT_BUS.addListener(ShipDockApproachClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(ShippingRouteSplineClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletGuiProjection::onClientTick);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletMediaClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletGuiProjection::onRenderFrame);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletLandingZoneClient::onRenderWorld);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletLandingZoneClient::onMouseScrolling);
        NeoForge.EVENT_BUS.addListener(CTPhysicsGogglesClient::onRenderGui);
        NeoForge.EVENT_BUS.addListener(PhysicsGogglesHeightClient::onMouseScrolled);
        NeoForge.EVENT_BUS.addListener(AnalogueJoystickHudOverlay::onRenderGui);
        NeoForge.EVENT_BUS.addListener(CTClientEvents::onClientTick);
        NeoForge.EVENT_BUS.addListener(CTClientEvents::onScreenRender);
        NeoForge.EVENT_BUS.addListener(CTClientEvents::onScreenMousePressed);
        NeoForge.EVENT_BUS.addListener(CTClientEvents::onClientLogout);
    }

    // Ensure the ponder plugin registered
    private static void ct$ensurePonderPluginRegistered() {
        try {
            if (CTItems.THRUSTER == null) {
                return;
            }
            long pluginCount = PonderIndex.streamPlugins()
                    .filter(plugin -> "createthrusters".equals(plugin.getModId()))
                    .count();
            boolean hasThrusterScenes = PonderIndex.getSceneAccess().doScenesExistForId(CTItems.THRUSTER.getId());

            if (!hasThrusterScenes) {
                if (pluginCount == 0) {
                    PonderIndex.addPlugin(new CTPonderPlugin());
                    CT_LOGGER.warn("[CT][Ponder] Injected fallback CTPonderPlugin because no CT scenes were discoverable");
                }
                PonderIndex.reload();
                pluginCount = PonderIndex.streamPlugins()
                    .filter(plugin -> "createthrusters".equals(plugin.getModId()))
                    .count();
                hasThrusterScenes = PonderIndex.getSceneAccess().doScenesExistForId(CTItems.THRUSTER.getId());
            }

            CT_LOGGER.info("[CT][Ponder] Registered plugins for mod id createthrusters={}, thruster scenes discoverable={}", pluginCount,
                    hasThrusterScenes);
        } catch (Throwable throwable) {
            CT_LOGGER.error("[CT][Ponder] Failed to ensure ponder registration state", throwable);
        }
    }
}
