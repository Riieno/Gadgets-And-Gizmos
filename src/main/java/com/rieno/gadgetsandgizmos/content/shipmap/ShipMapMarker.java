package com.rieno.gadgetsandgizmos.content.shipmap;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;

/** Detached data sent to map viewers, never a client-side reference to an SCM. */
public record ShipMapMarker(UUID id, ResourceLocation dimension, double x, double y, double z,
                            float yaw, String name, String activity, String destination, UUID destinationDock) implements ShipMapPoint {
    public ShipMapMarker(UUID id, ResourceLocation dimension, double x, double y, double z,
                         float yaw, String name, String activity, String destination) {
        this(id, dimension, x, y, z, yaw, name, activity, destination, null);
    }
    public ShipMapMarker {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(yaw)) {
            throw new IllegalArgumentException("Non-finite ship map coordinates");
        }
        name = trim(name, 64);
        activity = trim(activity, 160);
        destination = trim(destination, 160);
    }
    private static String trim(String value, int max) {
        if (value == null) return "";
        return value.substring(0, Math.min(max, value.length()));
    }
    public void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeUUID(id); buffer.writeResourceLocation(dimension);
        buffer.writeDouble(x); buffer.writeDouble(y); buffer.writeDouble(z); buffer.writeFloat(yaw);
        buffer.writeUtf(name, 64); buffer.writeUtf(activity, 160); buffer.writeUtf(destination, 160);
        buffer.writeBoolean(destinationDock != null);
        if (destinationDock != null) buffer.writeUUID(destinationDock);
    }
    public static ShipMapMarker read(RegistryFriendlyByteBuf buffer) {
        return new ShipMapMarker(buffer.readUUID(), buffer.readResourceLocation(), buffer.readDouble(), buffer.readDouble(),
                buffer.readDouble(), buffer.readFloat(), buffer.readUtf(64), buffer.readUtf(160), buffer.readUtf(160),
                buffer.readBoolean() ? buffer.readUUID() : null);
    }
}
