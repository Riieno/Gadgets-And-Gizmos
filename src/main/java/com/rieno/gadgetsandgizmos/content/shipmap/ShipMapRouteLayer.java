package com.rieno.gadgetsandgizmos.content.shipmap;

import net.minecraft.resources.ResourceLocation;
import java.util.UUID;

/** Client-only render anchor at the map camera, so routes remain visible when both endpoints are off-screen. */
public record ShipMapRouteLayer(ResourceLocation dimension, double x, double y, double z) implements ShipMapPoint {
    @Override public UUID id() { return new UUID(0, 0); }
    @Override public String name() { return ""; }
}
