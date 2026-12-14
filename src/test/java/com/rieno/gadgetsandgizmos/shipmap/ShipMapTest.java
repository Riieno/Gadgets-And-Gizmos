package com.rieno.gadgetsandgizmos.shipmap;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.ShipControlModuleRuntime;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.neoforge.network.ShipMapPackets;
import com.rieno.gadgetsandgizmos.content.shipmap.*;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import com.rieno.gadgetsandgizmos.lib.shipping.NamedDockingOperation;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShipMapTest {
    @ParameterizedTest @CsvSource({"ship_navigate,Navigating", "ship_dock,Docking", "ship_follow,Following"})
    void publishesOnlyLiveAutopilotCommandsAndPreservesShipDetails(String type, String activity) {
        var owner = controller();
        var source = source(owner);
        var command = mock(ShipMapCommand.class);
        when(command.mapCommandType()).thenReturn(type);
        when(command.mapCommandTarget()).thenReturn(new Vec3(100, 70, -200));
        doReturn(Map.of("navigation", command)).when(source).mapCommands();
        try (var spaces = mockStatic(WorldSpaces.class)) {
            spaces.when(() -> WorldSpaces.isBlockEntityLoaded(owner)).thenReturn(true);
            spaces.when(() -> WorldSpaces.containingId(owner)).thenReturn(UUID.randomUUID());
            var marker = ShipMapTracker.snapshot(source);
            assertNotNull(marker);
            assertEquals("Airship One", marker.name());
            assertEquals(activity, marker.activity());
            assertEquals("100, 70, -200", marker.destination());
            assertEquals(Level.OVERWORLD.location(), marker.dimension());
            assertEquals(20, marker.x());
            assertEquals(270, marker.yaw());

            when(source.mapCompletedCommands()).thenReturn(Set.of("navigation"));
            assertNull(ShipMapTracker.snapshot(source));
            when(source.mapCompletedCommands()).thenReturn(Set.of());
            when(source.mapManualControl()).thenReturn(true);
            assertNull(ShipMapTracker.snapshot(source));
            when(source.mapManualControl()).thenReturn(false);
        }
    }

    @Test void scheduleWaitsKeepNamesAndDestinationsWhileHiddenOrUnloadedShipsDisappear() {
        var owner = controller();
        var source = source(owner);
        when(owner.hasShippingSchedule()).thenReturn(true);
        when(owner.getShipControlGraphValue("shipping_pilot_present")).thenReturn(AdvancedGraphDocument.Value.bool(true));
        when(owner.getShipControlGraphValue("shipping_phase")).thenReturn(AdvancedGraphDocument.Value.string("waiting"));
        when(owner.getShipControlGraphValue("shipping_status")).thenReturn(AdvancedGraphDocument.Value.string("Waiting for cargo"));
        when(owner.getShipControlGraphValue("shipping_target_stop")).thenReturn(AdvancedGraphDocument.Value.string("Factory Dock"));
        try (var spaces = mockStatic(WorldSpaces.class)) {
            spaces.when(() -> WorldSpaces.isBlockEntityLoaded(owner)).thenReturn(true);
            spaces.when(() -> WorldSpaces.containingId(owner)).thenReturn(UUID.randomUUID());
            var marker = ShipMapTracker.snapshot(source);
            assertNotNull(marker);
            assertEquals("Waiting for cargo", marker.activity());
            assertEquals("Factory Dock", marker.destination());
            when(owner.getShipControlGraphValue("shipping_phase")).thenReturn(AdvancedGraphDocument.Value.string("paused"));
            assertNull(ShipMapTracker.snapshot(source));
            when(owner.getShipControlGraphValue("shipping_phase")).thenReturn(AdvancedGraphDocument.Value.string("waiting"));
            when(((ShipMapSettings)owner).xaeroMapVisible()).thenReturn(false);
            assertNull(ShipMapTracker.snapshot(source));
            when(((ShipMapSettings)owner).xaeroMapVisible()).thenReturn(true);
            spaces.when(() -> WorldSpaces.isBlockEntityLoaded(owner)).thenReturn(false);
            assertNull(ShipMapTracker.snapshot(source));
        }
    }

    @Test void dockAtRemainsVisibleWhileWaitingForABerthWithoutAMovementCommand() {
        var owner = controller();
        var source = source(owner);
        var operation = mock(NamedDockingOperation.class);
        when(operation.pending()).thenReturn(true);
        when(operation.phase()).thenReturn(NamedDockingOperation.Phase.WAITING);
        when(operation.name()).thenReturn("Harbour");
        ShipMapTracker.trackDock(owner, operation);
        try (var spaces = mockStatic(WorldSpaces.class)) {
            spaces.when(() -> WorldSpaces.isBlockEntityLoaded(owner)).thenReturn(true);
            spaces.when(() -> WorldSpaces.containingId(owner)).thenReturn(UUID.randomUUID());
            var marker = ShipMapTracker.snapshot(source);
            assertNotNull(marker);
            assertEquals("Docking: waiting", marker.activity());
            assertEquals("Harbour", marker.destination());
            when(operation.pending()).thenReturn(false);
            assertNull(ShipMapTracker.snapshot(source));
        }
    }

    @Test void markerPacketsRoundTripAndRejectOversizedLists() {
        var marker = new ShipMapMarker(UUID.randomUUID(), Level.NETHER.location(), -100, 75, 800, 270,
                "Ship", "Following", "120, 80, 900");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ShipMapPackets.Update.CODEC.encode(buffer, new ShipMapPackets.Update(List.of(marker)));
            assertEquals(List.of(marker), ShipMapPackets.Update.CODEC.decode(buffer).markers());
            buffer.clear().writeVarInt(ShipMapTracker.MAX_MARKERS + 1);
            assertThrows(IllegalArgumentException.class, () -> ShipMapPackets.Update.CODEC.decode(buffer));
        } finally { buffer.release(); }
    }

    @Test void visibilityIsEnabledByDefaultAndPersistsOnTheController() {
        var state = CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState();
        var controller = new AdvancedContraptionControllerBlockEntity(BlockPos.ZERO, state);
        assertTrue(((ShipMapSettings)controller).xaeroMapVisible());
        ((ShipMapSettings)controller).xaeroMapVisible(false);
        var data = controller.saveWithoutMetadata(RegistryAccess.EMPTY);
        assertFalse(data.getBoolean("XaeroVisible"));
        var restored = new AdvancedContraptionControllerBlockEntity(BlockPos.ZERO, state);
        restored.loadWithComponents(data, RegistryAccess.EMPTY);
        assertFalse(((ShipMapSettings)restored).xaeroMapVisible());
    }

    @Test void previousAddonVisibilityLoadsWithoutTheAddonAndMainModValueTakesPrecedence() {
        var state = CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState();
        var controller = new AdvancedContraptionControllerBlockEntity(BlockPos.ZERO, state);
        var tag = controller.saveWithoutMetadata(RegistryAccess.EMPTY);
        tag.remove("XaeroVisible"); tag.putBoolean("ExtraUtilitiesXaeroVisible", false);
        controller.loadWithComponents(tag, RegistryAccess.EMPTY);
        assertFalse(controller.xaeroMapVisible());
        tag.putBoolean("XaeroVisible", true);
        controller.loadWithComponents(tag, RegistryAccess.EMPTY);
        assertTrue(controller.xaeroMapVisible());
    }

    @Test void compassHeadingsMatchTheScmFrame() {
        assertEquals(0, ShipMapTracker.compassHeading(0));
        assertEquals(270, ShipMapTracker.compassHeading(90));
        assertEquals(90, ShipMapTracker.compassHeading(-90));
        assertEquals(180, ShipMapTracker.compassHeading(180));
        assertFalse(ShipMapTracker.isNavigation("ship_forward"));
        assertFalse(ShipMapTracker.isNavigation("ship_hover"));
        assertFalse(ShipMapTracker.scheduleRunning("done"));
        assertFalse(ShipMapTracker.scheduleRunning("paused"));
        assertTrue(ShipMapTracker.scheduleRunning("docked"));
    }

    @Test void runtimeAdapterAndManualControlInvokerAreApplied() {
        var owner = controller();
        var runtime = new ShipControlModuleRuntime(owner);
        assertInstanceOf(ShipMapSource.class, runtime);
        assertFalse(((ShipMapSource)(Object)runtime).mapManualControl());
    }

    @Test void retainedCommandsExposeReadOnlyMapData() throws Exception {
        var type = Class.forName("com.rieno.gadgetsandgizmos.content.ShipControlModuleRuntime$ActiveShipCommand");
        var idle = type.getDeclaredMethod("idle", String.class, String.class);
        idle.setAccessible(true);
        var command = assertInstanceOf(ShipMapCommand.class, idle.invoke(null, "test", "ship_navigate"));
        assertEquals("ship_navigate", command.mapCommandType());
        assertEquals(Vec3.ZERO, command.mapCommandTarget());
        assertFalse(command.mapCommandDisabled());
    }

    private static AdvancedContraptionControllerBlockEntity controller() {
        var owner = mock(AdvancedContraptionControllerBlockEntity.class);
        var level = mock(ServerLevel.class);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(owner.getLevel()).thenReturn(level);
        when(owner.hasShipControlModule()).thenReturn(true);
        when(((ShipMapSettings)owner).xaeroMapVisible()).thenReturn(true);
        when(owner.getShipName()).thenReturn("Airship One");
        when(owner.getShipControlGraphValue(anyString())).thenReturn(AdvancedGraphDocument.Value.number(0));
        when(owner.getShipControlGraphValue("x")).thenReturn(AdvancedGraphDocument.Value.number(20));
        when(owner.getShipControlGraphValue("y")).thenReturn(AdvancedGraphDocument.Value.number(70));
        when(owner.getShipControlGraphValue("z")).thenReturn(AdvancedGraphDocument.Value.number(40));
        when(owner.getShipControlGraphValue("yaw")).thenReturn(AdvancedGraphDocument.Value.number(90));
        return owner;
    }
    private static ShipMapSource source(AdvancedContraptionControllerBlockEntity owner) {
        var source = mock(ShipMapSource.class);
        when(source.mapController()).thenReturn(owner);
        doReturn(Map.of()).when(source).mapCommands();
        when(source.mapCompletedCommands()).thenReturn(Set.of());
        return source;
    }
}
