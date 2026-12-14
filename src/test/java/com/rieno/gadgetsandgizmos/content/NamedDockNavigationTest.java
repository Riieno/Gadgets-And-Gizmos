package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.lib.scm.ScmControlMode;
import com.rieno.gadgetsandgizmos.lib.scm.ScmSpeedLimit;
import com.rieno.gadgetsandgizmos.lib.navigation.DockingApproachPath;
import com.rieno.gadgetsandgizmos.lib.shipping.ShipDockScheduler;
import com.rieno.gadgetsandgizmos.lib.shipping.ConnectorCapture;
import com.rieno.gadgetsandgizmos.lib.util.ExpiringExclusions;
import dev.simulated_team.simulated.content.blocks.docking_connector.DockingConnectorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NamedDockNavigationTest{
    @Test void aLiveQueueReconsidersItsOnlyBerthWhenCooldownExpires() throws Exception{
        var schedule = new ShippingScheduleRuntime(mock(AdvancedContraptionControllerBlockEntity.class));
        UUID dock = UUID.randomUUID();
        var slot = new ShipDockScheduler.DockSlot(dock, "dock-1");
        field(schedule, "dockQueueChanged").setBoolean(schedule, false);
        field(schedule, "dockQueueRegistryRevision").setLong(schedule, 5);
        field(schedule, "dockQueueLease").set(schedule, new ShipDockScheduler.Lease(null, 1));
        @SuppressWarnings("unchecked") var exclusions = (ExpiringExclusions<ShipDockScheduler.DockSlot>)field(schedule,
                "failedDockingSlots").get(schedule);
        exclusions.exclude(slot, 100, 200);
        assertFalse(schedule.dockQueueNeedsRefresh(299, 5));
        assertTrue(schedule.dockQueueNeedsRefresh(300, 5), "Cooldown expiry must invalidate the unchanged queue request");
        assertFalse(exclusions.contains(slot));
    }

    @Test void alignmentProgressKeepsAHeavyShipInCapture(){
        var progress = new ConnectorCapture.Progress();
        assertFalse(progress.expired(0, aligning(0.25), 1200, 6000));
        assertFalse(progress.expired(1100, aligning(0.28), 1200, 6000));
        assertFalse(progress.expired(2200, aligning(0.31), 1200, 6000));
        assertTrue(progress.expired(3401, aligning(0.31), 1200, 6000));
    }

    private static ConnectorCapture.Observation aligning(double alignment){
        return new ConnectorCapture.Observation(true, false, true, false, false, 2.0D, alignment);
    }

    private static java.lang.reflect.Field field(Object instance, String name) throws Exception{
        var field = instance.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void storedDockPreservesTransitAndHandsOffBeforeConnectorExtension(boolean authoredLane){
        var controller = mock(AdvancedContraptionControllerBlockEntity.class);
        var runtime = mock(ShipControlModuleRuntime.class);
        var level = mock(ServerLevel.class);
        var server = mock(MinecraftServer.class);
        var registry = mock(ShipDockRegistry.class);
        var onboard = mock(DockingConnectorBlockEntity.class);
        var scheduler = mock(ShipDockScheduler.class);
        UUID body = UUID.randomUUID();
        BlockPos shipPos = new BlockPos(20481037, 129, 20481037);
        BlockPos dockPos = new BlockPos(1660, 79, -1129);
        Vec3 facing = new Vec3(0, 0, 1), up = new Vec3(0, 1, 0);
        var path = authoredLane ? new DockingApproachPath(10, List.of(new Vec3(0, 0, 30), new Vec3(0, 0, 10)))
                : DockingApproachPath.DEFAULT;
        var target = new ShipDockRegistry.ConnectorTarget(null, dockPos, new Vec3(1660.5D, 79.5D, -1127), facing, up, path);
        var dock = new ShipDockRegistry.Dock(UUID.randomUUID(), Level.OVERWORLD.location(), null, dockPos,
                dockPos.getCenter(), facing, "Remote dock", false, false, false, null, dockPos,
                target.worldPosition(), facing, up, 0, List.of(target));
        var connector = new ShipControlModuleRuntime.MappedDockingConnector(0, body, shipPos, Vec3.ZERO, facing, up);
        when(controller.getLevel()).thenReturn(level);
        when(level.getServer()).thenReturn(server);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(controller.getShipControlGraphValue(anyString())).thenReturn(AdvancedGraphDocument.Value.number(0));
        when(controller.getShipDockingConnectors()).thenReturn(List.of(connector));
        when(controller.getShipDockingConnector(0)).thenReturn(connector);
        when(controller.selectShipDockingConnector(any(), any())).thenReturn(connector);
        when(controller.getShipControlMode()).thenReturn(mock(ScmControlMode.class));
        when(controller.getShipSpeedLimit()).thenReturn(ScmSpeedLimit.UNLIMITED);
        when(runtime.dockRequestOwnerId()).thenReturn(UUID.randomUUID());
        when(runtime.assessDockApproach(any())).thenReturn(new ShipDockScheduler.AccessReport(true, 0, 0, null));
        when(runtime.execute(anyString(), eq("ship_navigate"), anyMap(), anyMap())).thenReturn(true);
        when(runtime.selectApproachRoute(anyString(), any(), eq(false), any())).thenReturn(List.of(dock.approach(), dock.dockingTarget()));
        when(runtime.executeApproachSpline(anyString(), anyMap(), anyMap(), anyList(), eq(true), eq(dock.id()))).thenReturn(true);
        var slot = ShipControlModuleRuntime.dockSlot(dock);
        when(scheduler.requestPreferred(eq(server), any(), anyList(), anySet(), nullable(ShipDockScheduler.DockSlot.class), any(), any(), anyMap()))
                .thenReturn(new ShipDockScheduler.Lease(dock.id(), slot.connectorKey(), 0));
        when(registry.allIn(Level.OVERWORLD.location())).thenReturn(List.of(dock));
        try(var docks = mockStatic(ShipDockRegistry.class); var automation = mockStatic(DockingConnectorAutomation.class);
            var scheduling = mockStatic(ShipDockScheduler.class)){
            docks.when(() -> ShipDockRegistry.get(server)).thenReturn(registry);
            scheduling.when(() -> ShipDockScheduler.get(server)).thenReturn(scheduler);
            automation.when(() -> DockingConnectorAutomation.resolve(level, body, shipPos)).thenReturn(onboard);
            // The station lookup intentionally returns null, as it does outside loaded chunks
            var navigation = new NamedShipDockRuntime(controller, runtime);
            var resolved = navigation.resolve("Remote dock");
            assertTrue(resolved.isPresent(), "The registry destination must be usable before its connector is loaded");
            assertTrue(navigation.valid(resolved.orElseThrow()), "Unload must not invalidate an existing destination");
            assertTrue(navigation.start("dock-node", "Remote dock", 1), "A named node could not begin transit to an unloaded dock");
            var parameters = ArgumentCaptor.forClass(Map.class);
            if(authoredLane) verify(runtime).executeApproachSpline(anyString(), parameters.capture(), anyMap(), anyList(), eq(true), eq(dock.id()));
            else verify(runtime).execute(anyString(), eq("ship_navigate"), parameters.capture(), anyMap());
            assertEquals(1.0D, parameters.getValue().get("speed"), "Full speed must stay a percentage during transit");
            assertEquals(1.0D, parameters.getValue().get("speed_fraction"), "Dock at lost the live percentage-speed contract");
            var station = mock(DockingConnectorBlockEntity.class);
            var near = new ShipControlModuleRuntime.MappedDockingConnector(0, body, shipPos,
                    dock.dockingTarget().add(facing.scale(2)), facing.scale(-1), up);
            when(controller.getShipDockingConnector(0)).thenReturn(near);
            when(controller.getShipDockingConnectors()).thenReturn(List.of(near));
            when(controller.selectShipDockingConnector(any(), any())).thenReturn(near);
            when(runtime.isCommandComplete(anyString(), eq("ship_navigate"))).thenReturn(true);
            when(runtime.surfaceDockHandoffReached(anyString(), any(), eq(0))).thenReturn(true);
            var capture = new ShipDockCapture(controller, runtime);
            when(runtime.prepareDockCapture(any(), eq(0), any(), anyDouble())).thenReturn(true);
            when(runtime.tickDockCapture(anyString(), any(), eq(0), any(), anyDouble(), anyDouble())).thenAnswer(invocation ->
                    capture.tick(invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
                            invocation.getArgument(3), invocation.getArgument(4), invocation.getArgument(5)));
            when(runtime.execute(anyString(), eq("ship_dock"), anyMap(), anyMap())).thenReturn(true);
            automation.when(() -> DockingConnectorAutomation.resolve(level, null, dockPos)).thenReturn(station);
            automation.when(() -> DockingConnectorAutomation.isMagneticCapturePair(onboard, station)).thenReturn(true);
            automation.when(() -> DockingConnectorAutomation.engage(onboard, station)).thenAnswer(invocation -> {
                verify(runtime).execute(anyString(), eq("ship_dock"), anyMap(), anyMap());
                return true;
            });
            clearInvocations(runtime, controller);
            navigation.tick();
            verify(controller).setShipDockingMagneticCapture(0, true);
            verify(runtime, never()).selectApproachRoute(anyString(), any(), anyBoolean(), any());
            assertSame(path, dock.approachPath(), "Connector capture replaced the authored approach lane");
            when(registry.allIn(Level.OVERWORLD.location())).thenReturn(List.of());
            assertFalse(navigation.valid(resolved.orElseThrow()), "Explicitly removed registry destinations must remain invalid");
        }
    }

    @Test void connectorCaptureDisablesAvoidanceWhileApproachNavigationKeepsIt() throws Exception{
        var runtime = mock(ShipControlModuleRuntime.class);
        for(String name : List.of("activeCommands", "authoredDockRoutes")){
            var field = ShipControlModuleRuntime.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(runtime, new HashMap<>());
        }
        Class<?> commandType = Class.forName(ShipControlModuleRuntime.class.getName() + "$ActiveShipCommand");
        var components = commandType.getRecordComponents();
        var constructor = commandType.getDeclaredConstructor(Arrays.stream(components).map(java.lang.reflect.RecordComponent::getType).toArray(Class<?>[]::new));
        constructor.setAccessible(true);
        var policy = ShipControlModuleRuntime.class.getDeclaredMethod("collisionAvoidanceEnabled", commandType);
        policy.setAccessible(true);
        for(String type : List.of("ship_navigate", "ship_dock")){
            Object[] arguments = Arrays.stream(components).map(component -> switch(component.getName()){
                case "id" -> "connector-alignment";
                case "type" -> type;
                case "targetPoint" -> ShipTargetPoint.DOCKING_CONNECTOR;
                case "targetConnectorIndex" -> 0;
                case "targetDirection" -> new Vec3(-1, 0, 0);
                case "targetUp" -> new Vec3(0, 1, 0);
                case "avoidCollisions" -> true;
                default -> component.getType() == double.class ? 0.0D : component.getType() == int.class ? -1
                        : component.getType() == boolean.class ? false : component.getType() == Vec3.class ? Vec3.ZERO : null;
            }).toArray();
            Object command = constructor.newInstance(arguments);
            when(runtime.ignoreCollisionsDuringDocking()).thenReturn(false);
            assertEquals(!"ship_dock".equals(type), policy.invoke(runtime, command), "Avoidance crossed the capture/approach phase boundary");
            when(runtime.ignoreCollisionsDuringDocking()).thenReturn(true);
            assertEquals(!"ship_dock".equals(type), policy.invoke(runtime, command), "The final-capture setting affected transit");
        }
    }
}
