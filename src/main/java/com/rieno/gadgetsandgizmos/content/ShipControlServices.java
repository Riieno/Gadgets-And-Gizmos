package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.navigation.NavigationProgress;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyBoundsApi;
import com.rieno.gadgetsandgizmos.lib.navigation.SplineRouteTraversal;
import com.rieno.gadgetsandgizmos.lib.navigation.DockTrafficGeometry;
import com.rieno.gadgetsandgizmos.lib.shipping.ShipDockScheduler;
import com.rieno.gadgetsandgizmos.lib.scm.ScmControlTelemetry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// Keep unavailable ship operations inert while retaining the controller's graph and stored data
final class ShipControlServices{
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private ShipControlServices(){}
    static ShipControlService create(AdvancedContraptionControllerBlockEntity controller){
        return net.neoforged.fml.ModList.get().isLoaded("create") && net.neoforged.fml.ModList.get().isLoaded("sable")
                && net.neoforged.fml.ModList.get().isLoaded("simulated") && net.neoforged.fml.ModList.get().isLoaded("aeronautics")
                ? new ShipControlModuleRuntime(controller) : new Unavailable();
    }
    private static final class Unavailable implements ShipControlService{
        private static final List<String> COUPLER_KEYS = List.of("ShipControlAssemblyAggregator", "ShipControlForeignMapSuppression", "ShipControlCouplerRequests");
        private final CompoundTag retained = new CompoundTag();
        private CompoundTag shutdown = new CompoundTag();
        private @Nullable UUID mapId;

        // Preserve unavailable integration state when a world is saved without its optional mods
        private void readKeys(CompoundTag parent, List<String> keys){
            for(String key : keys){
                if(parent.contains(key)) retained.put(key, parent.get(key).copy());
                else retained.remove(key);
            }
        }
        private void writeKeys(CompoundTag parent, List<String> keys){
            for(String key : keys) if(retained.contains(key)) parent.put(key, retained.get(key).copy());
        }

        @Override public com.rieno.gadgetsandgizmos.lib.navigation.NavigationMapData.Route navigationMapRoute(Vec3 position, Vec3 fallbackTarget){ return null; }
        @Override public NavigationProgress navigationProgress(){ return null; }
        @Override public void writePrecalculatedRouteCache(CompoundTag parent){ writeKeys(parent, List.of("ScmPrecalculatedRoutes")); }
        @Override public void readPrecalculatedRouteCache(CompoundTag parent){ readKeys(parent, List.of("ScmPrecalculatedRoutes")); }
        @Override public boolean deleteScheduledRoutes(){ return false; }
        @Override public boolean queueScheduledRouteDestinations(List<ShipControlModuleRuntime.ScheduledRouteDestination> destinations){ return false; }
        @Override public boolean createEditableScheduledRoutes(List<ShipControlModuleRuntime.ScheduledRouteDestination> destinations){ return false; }
        @Override public void resetScheduledRouteFollowing(){  }
        @Override public boolean isPrecalculatingScheduledRoutes(){ return false; }
        @Override public double scheduledRoutePrecalculationProgress(){ return 0; }
        @Override public List<List<Vec3>> scheduledRoutePolylines(
            int scheduleEntry,
            Vec3 target,
            double targetTolerance
    ){ return List.of(); }
        @Override public CompoundTag createShutdownSnapshot(){ return shutdown.copy(); }
        @Override public void restoreShutdownSnapshot(CompoundTag snapshot){ shutdown = snapshot == null ? new CompoundTag() : snapshot.copy(); }
        @Override public void prepareForServerShutdown(){  }
        @Override public void resumeAfterLoad(boolean waitForScheduleControl){  }
        @Override public void requestPostLoadPoseRelease(){  }
        @Override public boolean isWaitingForScheduleAfterLoad(){ return false; }
        @Override public void cancelPostLoadPoseHold(){  }
        @Override public boolean isRestoringAfterLoad(){ return false; }
        @Override public ScmControlTelemetry goggleControlTelemetry(){ return ScmControlTelemetry.IDLE; }
        @Override public void tick(){  }
        @Override public boolean initializeControlModule(){ return false; }
        @Override public boolean rebuildConfiguredControlMap(){ return false; }
        @Override public void setDisplayProgressPreference(boolean enabled){  }
        @Override public String detectedVehicleType(){ return ""; }
        @Override public String detectedSteeringType(){ return ""; }
        @Override public void refreshVehicleType(){  }
        @Override public void refreshOrientation(){  }
        @Override public boolean scanConfiguration(
            String commandId, Map<String, Double> parameters,
            Map<String, String> textParameters
    ){ return false; }
        @Override public boolean execute(String nodeType, Map<String, Double> parameters){ return false; }
        @Override public boolean execute(String commandId, String nodeType, Map<String, Double> parameters){ return false; }
        @Override public boolean execute(
            String commandId,
            String nodeType,
            Map<String, Double> parameters,
            Map<String, String> textParameters
    ){ return false; }
        @Override public List<Vec3> selectApproachRoute(String id, ShipDockRegistry.Dock dock, boolean departing, Vec3 externalTarget){ return List.of(); }
        @Override public ShipDockScheduler.AccessReport assessDockApproach(ShipDockRegistry.Dock dock){ return null; }
        @Override public SplineRouteTraversal refreshApproachMovement(String key, ShipDockRegistry.Dock dock, Vec3 position,
            List<AABB> hull, List<DockTrafficGeometry.Obstacle> obstacles){ return null; }
        @Override public UUID dockRequestOwnerId(){ return null; }
        @Override public boolean prepareDockManeuver(ShipDockRegistry.Dock dock, int connectorIdx){ return false; }
        @Override public boolean prepareDockManeuver(ShipDockRegistry.Dock dock, int connectorIdx, UUID ownerId){ return false; }
        @Override public boolean prepareDockManeuver(ShipDockRegistry.Dock dock, int connectorIdx, UUID ownerId, double speed){ return false; }
        @Override public ShipControlModuleRuntime.DockDepartureTarget dockDepartureTarget(ShipDockRegistry.Dock dock, int preferredIdx){ return null; }
        @Override public boolean prepareDockDeparture(ShipDockRegistry.Dock dock, int connectorIdx){ return false; }
        @Override public boolean beginDockDeparture(String id, ShipDockRegistry.Dock dock, int connectorIdx){ return false; }
        @Override public boolean dockDepartureComplete(String id){ return false; }
        @Override public boolean dockDepartureCleared(String id, ShipDockRegistry.Dock dock, int connectorIdx){ return false; }
        @Override public boolean approachCaptured(String id){ return false; }
        @Override public boolean approachEntryOverlaps(String id, ShipDockRegistry.Dock dock){ return false; }
        @Override public boolean surfaceDockHandoffReached(String id, ShipDockRegistry.Dock dock, int connectorIdx){ return false; }
        @Override public double approachRemainingDistance(String id){ return 0; }
        @Override public boolean dockingMovementBlocked(String id){ return false; }
        @Override public boolean executeApproachSpline(String id, Map<String, Double> values, Map<String, String> text, List<Vec3> controls, boolean captureAtEntry, UUID corridorId){ return false; }
        @Override public AdvancedGraphDocument.Value graphValue(String port){ return AdvancedGraphDocument.Value.number(0); }
        @Override public AdvancedGraphDocument.Value graphValue(
            String port, double collisionDetectionDistance
    ){ return AdvancedGraphDocument.Value.number(0); }
        @Override public AdvancedGraphDocument.Value graphValue(
            String port,
            double collisionDetectionDistance,
            double collisionPollRate
    ){ return AdvancedGraphDocument.Value.number(0); }
        @Override public void writePersistentCouplerState(CompoundTag parent){ writeKeys(parent, COUPLER_KEYS); }
        @Override public void readPersistentCouplerState(CompoundTag parent){ readKeys(parent, COUPLER_KEYS); }
        @Override public boolean isCommandPending(String commandId, String nodeType){ return false; }
        @Override public boolean stopFollowing(String id){ return false; }
        @Override public boolean isCommandComplete(String commandId, String nodeType){ return false; }
        @Override public AdvancedGraphDocument.Value commandGraphValue(String commandId, String nodeType, String port){ return AdvancedGraphDocument.Value.number(0); }
        @Override public boolean isModuleAttached(){ return false; }
        @Override public boolean isInitializing(){ return false; }
        @Override public List<ScmConfigurationProfile.UnitReference> configurationCandidates(){ return List.of(); }
        @Override public boolean configurationHasThrusters(){ return false; }
        @Override public UUID ensureConfigurationMapId(){ return null; }
        @Override public boolean isConfigurationTarget(ScmConfigurationProfile.UnitReference reference){ return false; }
        @Override public @Nullable UUID configurationRootSubLevelId(){ return null; }
        @Override public List<ShipControlModuleRuntime.ConfigurationPreviewBlock> configurationPreviewBlocks(int maximumBlocks){ return List.of(); }
        @Override public List<UUID> configurationViewSubLevelIds(){ return List.of(); }
        @Override public boolean isConfigurationScanning(){ return false; }
        @Override public boolean canShareStoredMap(){ return false; }
        @Override public void setAssemblyAggregator(boolean aggregator){  }
        @Override public boolean displaysInitializationProgress(){ return false; }
        @Override public double initializationProgress(){ return 0; }
        @Override public String initializationStatus(){ return "Ship integration unavailable"; }
        @Override public void syncInitializationDisplays(
            boolean visible, int percent, String progressStatus
    ){  }
        @Override public @Nullable UUID mapId(){ return mapId; }
        @Override public @Nullable ShipControlMap storedMap(){ return null; }
        @Override public Set<UUID> mappedSubLevelIds(){ return Set.of(); }
        @Override public List<ShipControlMap.Seat> mappedSeats(){ return List.of(); }
        @Override public SableAssemblyBoundsApi.Envelope shipEnvelope(){ return null; }
        @Override public @Nullable ShipControlModuleRuntime.MappedDockingConnector selectDockingConnector(Vec3 desiredWorldFacing){ return null; }
        @Override public @Nullable ShipControlModuleRuntime.MappedDockingConnector selectDockingConnector(
            Vec3 desiredWorldFacing,
            @Nullable Vec3 targetWorldPosition
    ){ return null; }
        @Override public @Nullable ShipControlModuleRuntime.MappedDockingConnector mappedDockingConnector(int connectorIndex){ return null; }
        @Override public List<ShipControlModuleRuntime.MappedDockingConnector> mappedDockingConnectors(){ return List.of(); }
        @Override public Vec3 shipUpWorld(){ return new Vec3(0, 1, 0); }
        @Override public void activateDockingConnector(int connectorIndex){  }
        @Override public List<ScmConfigurationProfile.DockingConnectorReference> configurationDockingConnectors(){ return List.of(); }
        @Override public void setMapId(@Nullable UUID mapId){ this.mapId = mapId; }
        @Override public void suspendForAssemblyTransfer(){  }
        @Override public void invalidateForAssemblyTransfer(){  }
        @Override public void close(){  }
        @Override public void setDockingMagneticCapture(int connectorIndex, boolean active){  }
        @Override public void suspendForChunkUnload(){  }
        @Override public void refreshChunkLoadingPreference(){  }
        @Override public void beginNamedDockMovement(String approachId){  }
        @Override public void cancelNamedDockMovement(String approachId, String dockingId, String waitingId){  }
    }
}
