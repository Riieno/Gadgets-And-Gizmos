package com.rieno.gadgetsandgizmos.content.shipmap;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.ShipPermissions;
import com.rieno.gadgetsandgizmos.content.ShipDockRegistry;
import com.rieno.gadgetsandgizmos.neoforge.network.ShipMapPackets;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import com.rieno.gadgetsandgizmos.lib.shipping.NamedDockingOperation;
import java.lang.ref.WeakReference;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

/** Publish only while a client is viewing a map; reuse SCM state without planning routes or loading chunks. */
public final class ShipMapTracker {
    private static final Map<ShipMapSource, Integer> SOURCES = new WeakHashMap<>();
    private static final Map<UUID, Integer> VIEWERS = new HashMap<>();
    private static final Map<AdvancedContraptionControllerBlockEntity, WeakReference<NamedDockingOperation<?>>> DOCKING = new WeakHashMap<>();
    private static final Map<AdvancedContraptionControllerBlockEntity, WeakReference<ShipMapSchedule>> SCHEDULES = new WeakHashMap<>();
    public static final int MAX_MARKERS = 256;
    public static final int MAX_DOCKS = 1024;
    private ShipMapTracker() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ShipMapTracker::tick);
        NeoForge.EVENT_BUS.addListener(ShipMapTracker::stopped);
    }
    public static void track(ShipMapSource source) {
        var owner = source.mapController();
        if (owner.getLevel() != null && !owner.getLevel().isClientSide && owner.getLevel().getServer() != null) {
            SOURCES.put(source, owner.getLevel().getServer().getTickCount());
        }
    }
    public static void subscribe(UUID player, MinecraftServer server, boolean visible) {
        if (visible) VIEWERS.put(player, server.getTickCount() + 60);
        else VIEWERS.remove(player);
    }
    private static void stopped(ServerStoppedEvent event) { SOURCES.clear(); VIEWERS.clear(); DOCKING.clear(); SCHEDULES.clear(); }
    public static void trackSchedule(ShipMapSchedule schedule) {
        SCHEDULES.put(schedule.mapController(), new WeakReference<>(schedule));
    }
    public static void trackDock(AdvancedContraptionControllerBlockEntity owner, NamedDockingOperation<?> operation) {
        DOCKING.put(owner, new WeakReference<>(operation));
    }

    private static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        int tick = server.getTickCount();
        if (tick % 10 != 0) return;
        VIEWERS.entrySet().removeIf(entry -> entry.getValue() < tick || server.getPlayerList().getPlayer(entry.getKey()) == null);
        SOURCES.entrySet().removeIf(entry -> entry.getKey().mapController().isRemoved() || tick - entry.getValue() > 20);
        if (VIEWERS.isEmpty()) return;
        var candidates = new LinkedHashMap<UUID, Candidate>();
        for (var source : List.copyOf(SOURCES.keySet())) {
            var owner = source.mapController();
            if (owner.getLevel() == null || owner.getLevel().getServer() != server) continue;
            var marker = snapshot(source);
            if (marker != null) candidates.putIfAbsent(marker.id(), new Candidate(owner, marker));
        }
        var dockRegistry = ShipDockRegistry.get(server);
        var docks = new ArrayList<ShipDockRegistry.Dock>();
        for (var level : server.getAllLevels()) docks.addAll(dockRegistry.allIn(level.dimension().location()));
        for (var viewerId : List.copyOf(VIEWERS.keySet())) {
            var player = server.getPlayerList().getPlayer(viewerId);
            if (player == null) continue;
            var markers = candidates.values().stream()
                    .filter(candidate -> ShipPermissions.allows(player, candidate.owner(), ShipPermission.INTERACT))
                    .limit(MAX_MARKERS).map(Candidate::marker).toList();
            var visibleDocks = docks.stream().filter(dock -> {
                var level = server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, dock.dimension()));
                return level != null && com.rieno.gadgetsandgizmos.lib.scm.ShipPermissionManager.get(server)
                        .allows(dock.subLevelId(), player.getUUID(), ShipPermission.INTERACT);
            }).limit(MAX_DOCKS).map(DockMapMarker::of).toList();
            PacketDistributor.sendToPlayer(player, new ShipMapPackets.Update(markers, visibleDocks));
        }
    }

    public static ShipMapMarker snapshot(ShipMapSource source) {
        var owner = source.mapController();
        if (owner == null || owner.getLevel() == null || owner.isRemoved() || !owner.hasShipControlModule()
                || !((ShipMapSettings)owner).xaeroMapVisible() || !WorldSpaces.isBlockEntityLoaded(owner)
                || source.mapManualControl()) return null;
        UUID shipId = WorldSpaces.containingId(owner);
        if (shipId == null) return null;
        var commands = source.mapCommands();
        var completed = source.mapCompletedCommands();
        ShipMapCommand navigation = null;
        for (var entry : commands.entrySet()) {
            if (!(entry.getValue() instanceof ShipMapCommand command)) continue;
            boolean done = completed.contains(entry.getKey());
            if (!done && !command.mapCommandDisabled() && isNavigation(command.mapCommandType())) navigation = command;
        }
        var dockingReference = DOCKING.get(owner);
        var docking = dockingReference == null ? null : dockingReference.get();
        boolean namedDock = docking != null && docking.pending();
        String schedulePhase = owner.hasShippingSchedule() ? owner.getShipControlGraphValue("shipping_phase").asString() : "";
        boolean scheduled = owner.hasShippingSchedule() && owner.getShipControlGraphValue("shipping_pilot_present").asBoolean()
                && scheduleRunning(schedulePhase);
        if (!scheduled && !namedDock && navigation == null) return null;
        String activity = namedDock ? "Docking: " + docking.phase().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                : scheduled ? owner.getShipControlGraphValue("shipping_status").asString() : activity(navigation.mapCommandType());
        String destination = namedDock ? docking.name() : scheduled ? owner.getShipControlGraphValue("shipping_target_stop").asString() : "";
        if (destination.isBlank() && navigation != null) destination = coordinates(navigation.mapCommandTarget());
        if (destination.isBlank() && scheduled) destination = coordinates(new Vec3(
                owner.getShipControlGraphValue("shipping_target_x").asNumber(), owner.getShipControlGraphValue("shipping_target_y").asNumber(),
                owner.getShipControlGraphValue("shipping_target_z").asNumber()));
        double x = owner.getShipControlGraphValue("x").asNumber();
        double y = owner.getShipControlGraphValue("y").asNumber();
        double z = owner.getShipControlGraphValue("z").asNumber();
        float yaw = compassHeading(owner.getShipControlGraphValue("yaw").asNumber());
        UUID destinationDock = null;
        if (scheduled && !namedDock && scheduleTravellingToDock(schedulePhase)) {
            var reference = SCHEDULES.get(owner);
            var schedule = reference == null ? null : reference.get();
            var dock = schedule == null ? null : schedule.mapTargetDock();
            if (dock != null && dock.dimension().equals(owner.getLevel().dimension().location())) destinationDock = dock.id();
        }
        return new ShipMapMarker(shipId, owner.getLevel().dimension().location(), x, y, z, yaw,
                owner.getShipName(), activity, destination, destinationDock);
    }
    public static boolean isNavigation(String type) {
        return "ship_navigate".equals(type) || "ship_dock".equals(type) || "ship_follow".equals(type);
    }
    public static String activity(String type) {
        return switch (type) {
            case "ship_dock" -> "Docking";
            case "ship_follow" -> "Following";
            default -> "Navigating";
        };
    }
    // SCM uses quaternion yaw with north at zero and positive yaw turning west.
    public static float compassHeading(double scmYaw) { return (float)((360 - scmYaw % 360) % 360); }
    public static boolean scheduleRunning(String phase) {
        return phase != null && !phase.isBlank() && !Set.of("idle", "paused", "done", "initializing").contains(phase);
    }
    public static boolean scheduleTravellingToDock(String phase) {
        return phase != null && Set.of("transiting", "navigating", "docking", "waiting_for_dock", "parking", "waiting_for_park").contains(phase);
    }
    private static String coordinates(Vec3 target) {
        return String.format(Locale.ROOT, "%.0f, %.0f, %.0f", target.x, target.y, target.z);
    }
    private record Candidate(AdvancedContraptionControllerBlockEntity owner, ShipMapMarker marker) {}
}
