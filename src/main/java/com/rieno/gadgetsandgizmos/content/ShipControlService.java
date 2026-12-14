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

// Separate controller state from the optional ship implementation
interface ShipControlService{
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    com.rieno.gadgetsandgizmos.lib.navigation.NavigationMapData.Route navigationMapRoute(Vec3 position, Vec3 fallbackTarget);
    NavigationProgress navigationProgress();
    void writePrecalculatedRouteCache(CompoundTag parent);
    void readPrecalculatedRouteCache(CompoundTag parent);
    boolean deleteScheduledRoutes();
    boolean queueScheduledRouteDestinations(List<ShipControlModuleRuntime.ScheduledRouteDestination> destinations);
    boolean createEditableScheduledRoutes(List<ShipControlModuleRuntime.ScheduledRouteDestination> destinations);
    void resetScheduledRouteFollowing();
    boolean isPrecalculatingScheduledRoutes();
    double scheduledRoutePrecalculationProgress();
    List<List<Vec3>> scheduledRoutePolylines(
            int scheduleEntry,
            Vec3 target,
            double targetTolerance
    );
    CompoundTag createShutdownSnapshot();
    void restoreShutdownSnapshot(CompoundTag snapshot);
    void prepareForServerShutdown();
    void resumeAfterLoad(boolean waitForScheduleControl);
    void requestPostLoadPoseRelease();
    boolean isWaitingForScheduleAfterLoad();
    void cancelPostLoadPoseHold();
    boolean isRestoringAfterLoad();
    ScmControlTelemetry goggleControlTelemetry();
    void tick();
    default long simulatedLoadNanos(){ return 0; }
    default CompoundTag pidTelemetry(){ return new CompoundTag(); }
    default void refreshPidTuning(){}
    boolean initializeControlModule();
    boolean rebuildConfiguredControlMap();
    void setDisplayProgressPreference(boolean enabled);
    String detectedVehicleType();
    String detectedSteeringType();
    void refreshVehicleType();
    void refreshOrientation();
    boolean scanConfiguration(
            String commandId, Map<String, Double> parameters,
            Map<String, String> textParameters
    );
    boolean execute(String nodeType, Map<String, Double> parameters);
    boolean execute(String commandId, String nodeType, Map<String, Double> parameters);
    boolean execute(
            String commandId,
            String nodeType,
            Map<String, Double> parameters,
            Map<String, String> textParameters
    );
    default boolean execute(String commandId, String nodeType, Map<String, Double> parameters,
            Map<String, String> textParameters, com.rieno.gadgetsandgizmos.lib.graph.CommandSubmission submission){
        return execute(commandId, nodeType, parameters, textParameters);
    }
    List<Vec3> selectApproachRoute(String id, ShipDockRegistry.Dock dock, boolean departing, Vec3 externalTarget);
    default List<Vec3> previewApproachRoute(ShipDockRegistry.Dock dock){ return List.of(); }
    ShipDockScheduler.AccessReport assessDockApproach(ShipDockRegistry.Dock dock);
    default void invalidateDockApproachAssessments(){}
    default boolean releaseDockBerth(){ return true; }
    SplineRouteTraversal refreshApproachMovement(String key, ShipDockRegistry.Dock dock, Vec3 position,
            List<AABB> hull, List<DockTrafficGeometry.Obstacle> obstacles);
    UUID dockRequestOwnerId();
    default com.rieno.gadgetsandgizmos.lib.shipping.ConnectorCapture.Observation tickDockCapture(
            String id, ShipDockRegistry.Dock dock, int index, UUID owner, double percentage, double speed){
        return com.rieno.gadgetsandgizmos.lib.shipping.ConnectorCapture.Observation.rejected();
    }
    boolean prepareDockManeuver(ShipDockRegistry.Dock dock, int connectorIdx);
    boolean prepareDockManeuver(ShipDockRegistry.Dock dock, int connectorIdx, UUID ownerId);
    boolean prepareDockManeuver(ShipDockRegistry.Dock dock, int connectorIdx, UUID ownerId, double speed);
    ShipControlModuleRuntime.DockDepartureTarget dockDepartureTarget(ShipDockRegistry.Dock dock, int preferredIdx);
    boolean prepareDockDeparture(ShipDockRegistry.Dock dock, int connectorIdx);
    boolean beginDockDeparture(String id, ShipDockRegistry.Dock dock, int connectorIdx);
    boolean dockDepartureComplete(String id);
    boolean dockDepartureCleared(String id, ShipDockRegistry.Dock dock, int connectorIdx);
    boolean approachCaptured(String id);
    boolean approachEntryOverlaps(String id, ShipDockRegistry.Dock dock);
    boolean surfaceDockHandoffReached(String id, ShipDockRegistry.Dock dock, int connectorIdx);
    double approachRemainingDistance(String id);
    boolean dockingMovementBlocked(String id);
    boolean executeApproachSpline(String id, Map<String, Double> values, Map<String, String> text, List<Vec3> controls, boolean captureAtEntry, UUID corridorId);
    AdvancedGraphDocument.Value graphValue(String port);
    AdvancedGraphDocument.Value graphValue(
            String port, double collisionDetectionDistance
    );
    AdvancedGraphDocument.Value graphValue(
            String port,
            double collisionDetectionDistance,
            double collisionPollRate
    );
    void writePersistentCouplerState(CompoundTag parent);
    void readPersistentCouplerState(CompoundTag parent);
    boolean isCommandPending(String commandId, String nodeType);
    boolean stopFollowing(String id);
    boolean isCommandComplete(String commandId, String nodeType);
    AdvancedGraphDocument.Value commandGraphValue(String commandId, String nodeType, String port);
    boolean isModuleAttached();
    boolean isInitializing();
    List<ScmConfigurationProfile.UnitReference> configurationCandidates();
    boolean configurationHasThrusters();
    UUID ensureConfigurationMapId();
    boolean isConfigurationTarget(ScmConfigurationProfile.UnitReference reference);
    @Nullable UUID configurationRootSubLevelId();
    default @Nullable UUID trafficRefuelingTarget(){ return null; }
    List<ShipControlModuleRuntime.ConfigurationPreviewBlock> configurationPreviewBlocks(int maximumBlocks);
    List<UUID> configurationViewSubLevelIds();
    boolean isConfigurationScanning();
    boolean canShareStoredMap();
    void setAssemblyAggregator(boolean aggregator);
    boolean displaysInitializationProgress();
    double initializationProgress();
    String initializationStatus();
    void syncInitializationDisplays(
            boolean visible, int percent, String progressStatus
    );
    @Nullable UUID mapId();
    @Nullable ShipControlMap storedMap();
    Set<UUID> mappedSubLevelIds();
    List<ShipControlMap.Seat> mappedSeats();
    SableAssemblyBoundsApi.Envelope shipEnvelope();
    @Nullable ShipControlModuleRuntime.MappedDockingConnector selectDockingConnector(Vec3 desiredWorldFacing);
    @Nullable ShipControlModuleRuntime.MappedDockingConnector selectDockingConnector(
            Vec3 desiredWorldFacing,
            @Nullable Vec3 targetWorldPosition
    );
    @Nullable ShipControlModuleRuntime.MappedDockingConnector mappedDockingConnector(int connectorIndex);
    List<ShipControlModuleRuntime.MappedDockingConnector> mappedDockingConnectors();
    Vec3 shipUpWorld();
    void activateDockingConnector(int connectorIndex);
    List<ScmConfigurationProfile.DockingConnectorReference> configurationDockingConnectors();
    void setMapId(@Nullable UUID mapId);
    void suspendForAssemblyTransfer();
    void invalidateForAssemblyTransfer();
    void close();
    void setDockingMagneticCapture(int connectorIndex, boolean active);
    void suspendForChunkUnload();
    void refreshChunkLoadingPreference();
    void beginNamedDockMovement(String approachId);
    void cancelNamedDockMovement(String approachId, String dockingId, String waitingId);
}
