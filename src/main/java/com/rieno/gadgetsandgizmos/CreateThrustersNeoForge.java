package com.rieno.gadgetsandgizmos;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.compat.scm.OptionalScmCompatibility;
import com.rieno.gadgetsandgizmos.compat.schematic.SchematicLinkCompatibility;
import com.rieno.gadgetsandgizmos.compat.recipe.PortableToolRecipeAdapter;
import com.rieno.gadgetsandgizmos.lib.worker.WorkerRecipeCatalog;
import com.rieno.gadgetsandgizmos.content.EntityLauncherItem;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletRedstoneLinkRuntime;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletDatabase;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletFriendDatabase;
import com.rieno.gadgetsandgizmos.content.PhotomancyBlueprintCompat;
import com.rieno.gadgetsandgizmos.content.PlayerMannequinCrafting;
import com.rieno.gadgetsandgizmos.content.SupporterHeadWanderingTraderTrades;
import com.rieno.gadgetsandgizmos.content.PortableContraptionControllerRuntime;
import com.rieno.gadgetsandgizmos.content.ShipControlMapStore;
import com.rieno.gadgetsandgizmos.neoforge.CTCommonEvents;
import com.rieno.gadgetsandgizmos.neoforge.ControllerGraphWebServer;
import com.rieno.gadgetsandgizmos.neoforge.CTMobHeadDrops;
import com.rieno.gadgetsandgizmos.neoforge.CTSableTrackingCommands;
import com.rieno.gadgetsandgizmos.neoforge.CTServerFeatureCleanup;
import com.rieno.gadgetsandgizmos.neoforge.PathfinderDebugRenderService;
import com.rieno.gadgetsandgizmos.neoforge.ScmDebugDumpService;
import com.rieno.gadgetsandgizmos.neoforge.ShippingRouteOverlayService;
import com.rieno.gadgetsandgizmos.registry.CTFeatureToggles;
import com.rieno.gadgetsandgizmos.registry.CTItems;
import com.rieno.gadgetsandgizmos.registry.CTMountedSeats;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.resources.ResourceLocation;

// Load the addon on NeoForge and attach its event listeners
@Mod(CreateThrusters.MOD_ID)
public final class CreateThrustersNeoForge {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the create thrusters neo forge
    public CreateThrustersNeoForge(IEventBus modEventBus, ModContainer modContainer) {
        CTConfigs.register(modContainer);
        com.rieno.gadgetsandgizmos.config.ShipMapClientConfig.register(modContainer);
        com.rieno.gadgetsandgizmos.content.shipmap.ShipMapTracker.register();
        modEventBus.addListener(com.rieno.gadgetsandgizmos.neoforge.network.ShipMapPackets::register);
        com.rieno.gadgetsandgizmos.lib.tutorial.TutorialCommands.addRoot("gizmos");
        com.rieno.gadgetsandgizmos.lib.config.ConfigScreenLabels.register(CreateThrusters.MOD_ID);
        if(net.neoforged.fml.ModList.get().isLoaded("simulated")){
            com.rieno.gadgetsandgizmos.lib.compat.simulated.DockingConnectorEvents.registerBeforeUndock(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("createthrusters", "scm"),
                    connector -> com.rieno.gadgetsandgizmos.content.ShipControlModuleRuntime.closeDockDoorsBeforeUndocking(
                            (dev.simulated_team.simulated.content.blocks.docking_connector.DockingConnectorBlockEntity) connector));
            com.rieno.gadgetsandgizmos.lib.compat.simulated.DockingConnectorEvents.registerOccupancy(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("createthrusters", "scm"),
                    com.rieno.gadgetsandgizmos.content.DockingConnectorAutomation::publishOccupancy);
        }
        com.rieno.gadgetsandgizmos.content.AccServerEvents.register();
        com.rieno.gadgetsandgizmos.lib.compat.OptionalModules.registerSubscribers(modEventBus, false, "/META-INF/createthrusters/modules.properties");
        com.rieno.gadgetsandgizmos.compat.createpropulsion.PropulsionDyeCompatibility.register();
        com.rieno.gadgetsandgizmos.compat.aeroclaims.PhysicsStaffAeroClaimsCompat.register();
        CTFeatureToggles.prepareDedicatedServerRegistration();
        CTMountedSeats.register();
        if(net.neoforged.fml.ModList.get().isLoaded("sable"))
            com.rieno.gadgetsandgizmos.content.GravitationalAttunementEnchantment.register();
        com.rieno.gadgetsandgizmos.lib.physics.EntityTelemetryApi.registerDetails(
                ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "mannequin"), entity ->
                        entity instanceof com.rieno.gadgetsandgizmos.content.PlayerMannequinEntity
                                ? java.util.Map.of("is_mannequin", com.rieno.gadgetsandgizmos.lib.graph.GraphValue.bool(true),
                                        "is_armor_stand", com.rieno.gadgetsandgizmos.lib.graph.GraphValue.bool(false),
                                        "wearer_type", com.rieno.gadgetsandgizmos.lib.graph.GraphValue.string("mannequin")) : java.util.Map.of());
        OptionalScmCompatibility.register();
        com.rieno.gadgetsandgizmos.compat.flightcontrol.FlightControlCompatibility.register();
        WorkerRecipeCatalog.register(ResourceLocation.parse("createdieselgenerators:hammering"),
                new PortableToolRecipeAdapter(ResourceLocation.parse("createdieselgenerators:hammer"), 1));
        WorkerRecipeCatalog.registerPortableCraftingTool(
                ResourceLocation.parse("crafting_on_a_stick:crafting_table"));
        WorkerRecipeCatalog.registerPortableCraftingTool(
                ResourceLocation.parse("ae2:wireless_crafting_terminal"));

        NeoForge.EVENT_BUS.addListener(CTCommonEvents::addReloadListeners);
        NeoForge.EVENT_BUS.addListener(CTSableTrackingCommands::registerCommands);
        NeoForge.EVENT_BUS.addListener(CTServerFeatureCleanup::onServerTick);
        NeoForge.EVENT_BUS.addListener(PathfinderDebugRenderService::onServerTick);
        NeoForge.EVENT_BUS.addListener(ScmDebugDumpService::onServerTick);
        NeoForge.EVENT_BUS.addListener(ShippingRouteOverlayService::onServerTick);
        NeoForge.EVENT_BUS.addListener(PortableContraptionControllerRuntime::postServerTick);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletRedstoneLinkRuntime::onServerTick);
        NeoForge.EVENT_BUS.addListener(com.rieno.gadgetsandgizmos.content.tablet.DigisableSchematics::onServerTick);
        NeoForge.EVENT_BUS.addListener(com.rieno.gadgetsandgizmos.content.tablet.DigisableSchematics::onServerStopping);
        NeoForge.EVENT_BUS.addListener(PortableContraptionControllerRuntime::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(PortableContraptionControllerRuntime::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(PortableContraptionControllerRuntime::onServerStopped);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletRedstoneLinkRuntime::onServerStopped);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletDatabase::onServerStarted);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletDatabase::onServerStopped);
        NeoForge.EVENT_BUS.addListener(ShipControlMapStore::onServerStarted);
        NeoForge.EVENT_BUS.addListener(ShipControlMapStore::onServerStopped);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletFriendDatabase::onServerStarted);
        NeoForge.EVENT_BUS.addListener(DiagnosticTabletFriendDatabase::onServerStopped);
        NeoForge.EVENT_BUS.addListener(CTServerFeatureCleanup::onServerStopped);
        NeoForge.EVENT_BUS.addListener(PathfinderDebugRenderService::onServerStopped);
        NeoForge.EVENT_BUS.addListener(ScmDebugDumpService::onServerStopped);
        NeoForge.EVENT_BUS.addListener(ShippingRouteOverlayService::onServerStopped);
        NeoForge.EVENT_BUS.addListener(CTCommonEvents::warmWorkerRecipes);
        NeoForge.EVENT_BUS.addListener(PlayerMannequinCrafting::onAnvilUpdate);
        NeoForge.EVENT_BUS.addListener(SupporterHeadWanderingTraderTrades::addTrades);
        NeoForge.EVENT_BUS.addListener(com.rieno.gadgetsandgizmos.content.GravitationalAttunementEnchantment::addTrades);
        NeoForge.EVENT_BUS.addListener(CTMobHeadDrops::onLivingDrops);
        if (CTItems.ENTITY_LAUNCHER != null) {
            NeoForge.EVENT_BUS.addListener(EntityLauncherItem::postServerTick);
        }
        CreateThrusters.init(modEventBus);
        modEventBus.addListener(PhotomancyBlueprintCompat::onCommonSetup);
        modEventBus.addListener(SchematicLinkCompatibility::onCommonSetup);
        modEventBus.addListener(CTCommonEvents::registerCapabilities);
        modEventBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,
                com.rieno.gadgetsandgizmos.content.SmartContainerConversions::registerCapabilities);
        modEventBus.addListener(CTCommonEvents::registerEntityAttributes);
        modEventBus.addListener(CTCommonEvents::registerPayloadHandlers);
        modEventBus.addListener(CTConfigs::onLoad);
        modEventBus.addListener(CTConfigs::onReload);
    }
}
