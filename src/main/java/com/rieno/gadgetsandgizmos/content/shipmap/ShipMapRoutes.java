package com.rieno.gadgetsandgizmos.content.shipmap;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/** Join only the server-selected dock ID; matching names never imply a destination. */
public final class ShipMapRoutes {
    private ShipMapRoutes() {}
    public record Route(ShipMapMarker ship, DockMapMarker dock) {}
    public static List<Route> connect(List<ShipMapMarker> ships, List<DockMapMarker> docks) {
        var byId = new LinkedHashMap<UUID, DockMapMarker>();
        docks.forEach(dock -> byId.putIfAbsent(dock.id(), dock));
        return ships.stream().filter(ship -> ship.destinationDock() != null)
                .filter(ship -> byId.containsKey(ship.destinationDock()))
                .map(ship -> new Route(ship, byId.get(ship.destinationDock())))
                .filter(route -> route.ship().dimension().equals(route.dock().dimension())).toList();
    }
}
