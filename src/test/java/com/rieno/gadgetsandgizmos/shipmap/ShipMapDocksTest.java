package com.rieno.gadgetsandgizmos.shipmap;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.ShipDockRegistry;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.neoforge.network.ShipMapPackets;
import com.rieno.gadgetsandgizmos.content.shipmap.*;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShipMapDocksTest {
    @Test void tooltipsHaveSeparateLogicalLinesWithNoNewlineGlyphs() {
        var marker = new ShipMapMarker(UUID.randomUUID(), Level.OVERWORLD.location(), -98, -51, 67, 270,
                "Air Bus", "Waiting at\ntest1", "test1\tHarbour");
        var lines = ShipMapTooltips.lines(marker).stream().map(Component::getString).toList();
        assertEquals(List.of("Air Bus", "", "Activity: Waiting at test1", "Destination: test1 Harbour",
                "Position: -98, -51, 67", "Heading: 270\u00B0"), lines);
        assertTrue(lines.stream().noneMatch(line -> line.codePoints().anyMatch(Character::isISOControl)));
        assertEquals("Ship Dock", ShipMapTooltips.lines(dock(UUID.randomUUID(), Level.OVERWORLD)).get(2).getString());
    }

    @Test void routesUseDockIdentityAndDimensionAndDisappearWhenNoLongerTargeted() {
        var first = dock(UUID.randomUUID(), Level.OVERWORLD);
        var sameName = dock(UUID.randomUUID(), Level.OVERWORLD);
        var ship = new ShipMapMarker(UUID.randomUUID(), Level.OVERWORLD.location(), 0, 70, 0, 0,
                "Ship", "Navigating", first.name(), first.id());
        var routes = ShipMapRoutes.connect(List.of(ship), List.of(sameName, first));
        assertEquals(1, routes.size());
        assertEquals(first.id(), routes.getFirst().dock().id());
        assertTrue(ShipMapRoutes.connect(List.of(ship), List.of(sameName)).isEmpty());
        assertTrue(ShipMapRoutes.connect(List.of(ship), List.of(dock(first.id(), Level.NETHER))).isEmpty());
        var waiting = new ShipMapMarker(ship.id(), ship.dimension(), ship.x(), ship.y(), ship.z(), ship.yaw(),
                ship.name(), "Docked", ship.destination());
        assertTrue(ShipMapRoutes.connect(List.of(waiting), List.of(first)).isEmpty());
    }

    @Test void packetRoundTripsDockPositionsAndSelectedDestination() {
        var dock = dock(UUID.randomUUID(), Level.OVERWORLD);
        var ship = new ShipMapMarker(UUID.randomUUID(), dock.dimension(), 30, 80, 90, 45,
                "Ship", "Navigating", dock.name(), dock.id());
        var packet = new ShipMapPackets.Update(List.of(ship), List.of(dock));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ShipMapPackets.Update.CODEC.encode(buffer, packet);
            assertEquals(packet, ShipMapPackets.Update.CODEC.decode(buffer));
            buffer.clear().writeVarInt(0).writeVarInt(ShipMapTracker.MAX_DOCKS + 1);
            assertThrows(IllegalArgumentException.class, () -> ShipMapPackets.Update.CODEC.decode(buffer));
        } finally { buffer.release(); }
    }

    @Test void scheduledShipsUseTheSelectedDockOnlyWhileTravelling() {
        var owner = mock(AdvancedContraptionControllerBlockEntity.class);
        var level = mock(ServerLevel.class);
        when(owner.getLevel()).thenReturn(level);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(owner.hasShipControlModule()).thenReturn(true);
        when(owner.hasShippingSchedule()).thenReturn(true);
        when(((ShipMapSettings)owner).xaeroMapVisible()).thenReturn(true);
        when(owner.getShipControlGraphValue(anyString())).thenReturn(AdvancedGraphDocument.Value.number(0));
        when(owner.getShipControlGraphValue("shipping_pilot_present")).thenReturn(AdvancedGraphDocument.Value.bool(true));
        when(owner.getShipControlGraphValue("shipping_phase")).thenReturn(AdvancedGraphDocument.Value.string("navigating"));
        when(owner.getShipControlGraphValue("shipping_target_stop")).thenReturn(AdvancedGraphDocument.Value.string("Factory"));
        var targetId = UUID.randomUUID();
        var target = registryDock(targetId, Level.OVERWORLD);
        var schedule = mock(ShipMapSchedule.class);
        when(schedule.mapController()).thenReturn(owner);
        when(schedule.mapTargetDock()).thenReturn(target);
        ShipMapTracker.trackSchedule(schedule);
        var source = mock(ShipMapSource.class);
        when(source.mapController()).thenReturn(owner);
        doReturn(Map.of()).when(source).mapCommands();
        when(source.mapCompletedCommands()).thenReturn(Set.of());
        try (var spaces = mockStatic(WorldSpaces.class)) {
            spaces.when(() -> WorldSpaces.isBlockEntityLoaded(owner)).thenReturn(true);
            spaces.when(() -> WorldSpaces.containingId(owner)).thenReturn(UUID.randomUUID());
            assertEquals(targetId, ShipMapTracker.snapshot(source).destinationDock());
            when(owner.getShipControlGraphValue("shipping_phase")).thenReturn(AdvancedGraphDocument.Value.string("docked"));
            assertNull(ShipMapTracker.snapshot(source).destinationDock());
            when(owner.getShipControlGraphValue("shipping_phase")).thenReturn(AdvancedGraphDocument.Value.string("waiting"));
            assertNull(ShipMapTracker.snapshot(source).destinationDock());
            when(owner.getShipControlGraphValue("shipping_phase")).thenReturn(AdvancedGraphDocument.Value.string("navigating"));
            when(schedule.mapTargetDock()).thenReturn(registryDock(targetId, Level.NETHER));
            assertNull(ShipMapTracker.snapshot(source).destinationDock());
        }
    }

    @Test void dockMarkersUseTheRegistryWorldPosition() {
        var dock = registryDock(UUID.randomUUID(), Level.OVERWORLD);
        var marker = DockMapMarker.of(dock);
        assertEquals(200, marker.x());
        assertEquals(65, marker.y());
        assertEquals(-300, marker.z());
        assertEquals("Harbour", marker.name());
    }
    private static DockMapMarker dock(UUID id, net.minecraft.resources.ResourceKey<Level> dimension) {
        return new DockMapMarker(id, dimension.location(), 150, 65, 200, "Harbour");
    }
    private static ShipDockRegistry.Dock registryDock(UUID id, net.minecraft.resources.ResourceKey<Level> dimension) {
        return new ShipDockRegistry.Dock(id, dimension.location(), null, new BlockPos(10, 20, 30),
                new Vec3(200, 65, -300), new Vec3(0, 0, -1), "Harbour", false, false, false,
                null, null, null, null, 0);
    }
}
