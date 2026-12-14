package com.rieno.gadgetsandgizmos.content.shipmap;

import net.minecraft.resources.ResourceLocation;
import java.util.UUID;

/** The two kinds of marker shown by the SCM world-map overlay. */
public sealed interface ShipMapPoint permits ShipMapMarker, DockMapMarker, ShipMapRouteLayer {
    UUID id();
    ResourceLocation dimension();
    double x();
    double y();
    double z();
    String name();
}
