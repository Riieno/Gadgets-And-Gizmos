package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import com.rieno.gadgetsandgizmos.lib.scm.ScmDockingNavigation;
import com.rieno.gadgetsandgizmos.lib.shipping.ConnectorCapture;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

// Adapt G&G connectors to the library's shared capture protocol
final class ShipDockCapture{
    private final AdvancedContraptionControllerBlockEntity controller;
    private final ShipControlModuleRuntime runtime;
    private String command = "";
    private long refreshed = Long.MIN_VALUE;

    ShipDockCapture(AdvancedContraptionControllerBlockEntity controller, ShipControlModuleRuntime runtime){
        this.controller = controller;
        this.runtime = runtime;
    }

    ConnectorCapture.Observation tick(String id, ShipDockRegistry.Dock dock, int index, UUID owner, double percentage, double speed){
        return ConnectorCapture.tick(new ConnectorCapture.Host(){
            private ShipControlModuleRuntime.MappedDockingConnector connector;
            private BlockEntity onboard;
            private BlockEntity station;

            @Override public boolean ready(){
                connector = controller.getShipDockingConnector(index);
                if(connector == null || dock == null || controller.getLevel() == null) return false;
                onboard = DockingConnectorAutomation.resolve(controller.getLevel(), connector.subLevelId(), connector.blockPosition());
                station = DockingConnectorAutomation.resolve(controller.getLevel(), dock.connectorSubLevelId(), dock.connectorPos());
                if(station == null) WorldSpaces.ensureTargetLoaded(controller.getLevel(), dock.connectorSubLevelId(), dock.connectorPos());
                return onboard != null && station != null;
            }

            @Override public boolean prepare(){ return runtime.prepareDockCapture(dock, index, owner, speed); }

            @Override public boolean issueControl(){
                long now = controller.getLevel().getGameTime();
                if(id.equals(command) && now >= refreshed && now - refreshed < 5 && runtime.hasDockCaptureControl(id)) return true;
                boolean accepted = runtime.execute(id, "ship_dock", ScmDockingNavigation.movementParameters(
                        dock.dockingTarget(), dock.connectorFacing(), dock.connectorUp(), true, true,
                        percentage, speed, ScmDockingNavigation.CAPTURE_TOLERANCE), text(controller, dock, index));
                if(accepted){ command = id; refreshed = now; }
                return accepted;
            }

            @Override public ConnectorCapture.Observation powerAndObserve(){
                controller.activateShipDockingConnector(index);
                boolean powered = DockingConnectorAutomation.engage(onboard, station);
                connector = controller.getShipDockingConnector(index);
                return new ConnectorCapture.Observation(true, runtime.dockingMovementBlocked(id), powered,
                        DockingConnectorAutomation.isMagneticCapturePair(onboard, station),
                        DockingConnectorAutomation.isLockedPair(onboard, station),
                        connector == null ? Double.POSITIVE_INFINITY : connector.worldTipPosition().distanceTo(dock.dockingTarget()),
                        connector == null ? -1 : connector.worldFacing().dot(dock.connectorFacing().scale(-1)));
            }

            @Override public void magnetic(boolean active){ controller.setShipDockingMagneticCapture(index, active); }
        });
    }

    static Map<String, String> text(AdvancedContraptionControllerBlockEntity controller, ShipDockRegistry.Dock dock, int index){
        Map<String, String> values = new LinkedHashMap<>();
        values.put("target_point", "docking_connector:" + index);
        UUID body = dock.connectorSubLevelId() == null ? dock.subLevelId() : dock.connectorSubLevelId();
        if(body != null) values.put("dock_sub_level_id", body.toString());
        if(dock.connectorSubLevelId() != null && SableLevelApi.subLevel(controller.getLevel(), dock.connectorSubLevelId()) != null)
            values.put("dock_reference_sub_level_id", dock.connectorSubLevelId().toString());
        return Map.copyOf(values);
    }
}
