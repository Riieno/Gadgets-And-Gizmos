package com.rieno.gadgetsandgizmos.content.shipmap;

import com.rieno.gadgetsandgizmos.content.ShipDockRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;

/** Registry coordinates include moving docks and last known positions for unloaded docks. */
public record DockMapMarker(UUID id, ResourceLocation dimension, double x, double y, double z, String name) implements ShipMapPoint {
    public DockMapMarker {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) throw new IllegalArgumentException("Non-finite dock position");
        name = name == null ? "Ship Dock" : name.substring(0, Math.min(name.length(), 160));
    }
    public static DockMapMarker of(ShipDockRegistry.Dock dock) {
        var position = dock.worldPosition();
        return new DockMapMarker(dock.id(), dock.dimension(), position.x, position.y, position.z, dock.name());
    }
    public void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeUUID(id); buffer.writeResourceLocation(dimension);
        buffer.writeDouble(x); buffer.writeDouble(y); buffer.writeDouble(z); buffer.writeUtf(name, 160);
    }
    public static DockMapMarker read(RegistryFriendlyByteBuf buffer) {
        return new DockMapMarker(buffer.readUUID(), buffer.readResourceLocation(), buffer.readDouble(), buffer.readDouble(),
                buffer.readDouble(), buffer.readUtf(160));
    }
}
