package com.rieno.gadgetsandgizmos.neoforge.network;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerMenu;
import com.rieno.gadgetsandgizmos.content.ShipPermissions;
import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.neoforge.client.ClientShipMap;
import com.rieno.gadgetsandgizmos.content.shipmap.*;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.ArrayList;
import java.util.List;

public final class ShipMapPackets {
    private ShipMapPackets() {}
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("4");
        registrar.playToServer(Subscribe.TYPE, Subscribe.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) ShipMapTracker.subscribe(player.getUUID(), player.server, packet.open());
        }));
        registrar.playToClient(Update.TYPE, Update.CODEC, (packet, context) -> context.enqueueWork(() -> ClientShipMap.update(packet.markers(), packet.docks())));
        registrar.playToServer(VisibilityRequest.TYPE, VisibilityRequest.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)
                    || !(player.containerMenu instanceof AdvancedContraptionControllerMenu menu)
                    || menu.containerId != packet.containerId() || !menu.stillValid(player)) return;
            var owner = menu.getMenuConfigTargetBlockEntity();
            if (owner == null || owner.isRemoved()) return;
            var settings = (ShipMapSettings)owner;
            boolean editable = owner.hasShipControlModule() && ShipPermissions.allows(player, owner, ShipPermission.ACC_GRAPH);
            if (packet.change() && editable) {
                settings.xaeroMapVisible(packet.visible());
                owner.setChanged();
                owner.sendData();
            }
            PacketDistributor.sendToPlayer(player, new VisibilityState(menu.containerId, settings.xaeroMapVisible(), editable));
        }));
        registrar.playToClient(VisibilityState.TYPE, VisibilityState.CODEC, (packet, context) -> context.enqueueWork(() ->
                ClientShipMap.visibility(packet.containerId(), packet.visible(), packet.editable())));
    }

    public record Subscribe(boolean open) implements CustomPacketPayload {
        public static final Type<Subscribe> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "ship_map_subscribe"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Subscribe> CODEC = StreamCodec.of(
                (buffer, value) -> buffer.writeBoolean(value.open()), buffer -> new Subscribe(buffer.readBoolean()));
        @Override public Type<Subscribe> type() { return TYPE; }
    }
    public record Update(List<ShipMapMarker> markers, List<DockMapMarker> docks) implements CustomPacketPayload {
        public Update(List<ShipMapMarker> markers) { this(markers, List.of()); }
        public static final Type<Update> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "ship_map_update"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Update> CODEC = StreamCodec.of((buffer, value) -> {
            buffer.writeVarInt(value.markers().size());
            value.markers().forEach(marker -> marker.write(buffer));
            buffer.writeVarInt(value.docks().size());
            value.docks().forEach(dock -> dock.write(buffer));
        }, buffer -> {
            int size = buffer.readVarInt();
            if (size < 0 || size > ShipMapTracker.MAX_MARKERS) throw new IllegalArgumentException("Too many ship map markers");
            var markers = new ArrayList<ShipMapMarker>(size);
            for (int i = 0; i < size; i++) markers.add(ShipMapMarker.read(buffer));
            int dockSize = buffer.readVarInt();
            if (dockSize < 0 || dockSize > ShipMapTracker.MAX_DOCKS) throw new IllegalArgumentException("Too many dock map markers");
            var docks = new ArrayList<DockMapMarker>(dockSize);
            for (int i = 0; i < dockSize; i++) docks.add(DockMapMarker.read(buffer));
            return new Update(markers, docks);
        });
        public Update {
            markers = List.copyOf(markers);
            docks = List.copyOf(docks);
            if (markers.size() > ShipMapTracker.MAX_MARKERS) throw new IllegalArgumentException("Too many ship map markers");
            if (docks.size() > ShipMapTracker.MAX_DOCKS) throw new IllegalArgumentException("Too many dock map markers");
        }
        @Override public Type<Update> type() { return TYPE; }
    }
    public record VisibilityRequest(int containerId, boolean change, boolean visible) implements CustomPacketPayload {
        public static final Type<VisibilityRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "ship_map_visibility_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, VisibilityRequest> CODEC = StreamCodec.of((buffer, value) -> {
            buffer.writeVarInt(value.containerId()); buffer.writeBoolean(value.change()); buffer.writeBoolean(value.visible());
        }, buffer -> new VisibilityRequest(buffer.readVarInt(), buffer.readBoolean(), buffer.readBoolean()));
        @Override public Type<VisibilityRequest> type() { return TYPE; }
    }
    public record VisibilityState(int containerId, boolean visible, boolean editable) implements CustomPacketPayload {
        public static final Type<VisibilityState> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "ship_map_visibility_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, VisibilityState> CODEC = StreamCodec.of((buffer, value) -> {
            buffer.writeVarInt(value.containerId()); buffer.writeBoolean(value.visible()); buffer.writeBoolean(value.editable());
        }, buffer -> new VisibilityState(buffer.readVarInt(), buffer.readBoolean(), buffer.readBoolean()));
        @Override public Type<VisibilityState> type() { return TYPE; }
    }
}
