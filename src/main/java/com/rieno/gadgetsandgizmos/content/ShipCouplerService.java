package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
// Consumer integration: addon_ShipCouplerService_1
// Give redstone, graphs and schedules one stable way to couple or release carriage endpoints
public final class ShipCouplerService {
    /*--------------------------------------------------------##---------------------------------------------------------
// End consumer integration: addon_ShipCouplerService_1

    // Consumer integration: addon_ShipCouplerService_2
    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final long COMMAND_SESSION_GAP_TICKS = 40L;
    private static final long REGISTRY_VALIDATION_TICKS = 20L;
    private static final long TOPOLOGY_CACHE_PRUNE_TICKS = 200L;
    private static final long TOPOLOGY_CACHE_IDLE_TICKS = 1_200L;
    private static final int MAX_TOPOLOGY_ROOTS_PER_LEVEL = 128;
    private static final String LEGACY_REQUEST_KEY = "legacy";
    private static final int EXACT_ENDPOINT_SELECTOR = Integer.MIN_VALUE;
    private static final java.util.WeakHashMap<AdvancedContraptionControllerBlockEntity,
            java.util.Map<String, CommandSession>>
            COMMAND_SESSIONS = new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<net.minecraft.server.level.ServerLevel, LevelState> LOADED_COUPLERS =
            new java.util.WeakHashMap<>();
    // End consumer integration: addon_ShipCouplerService_2

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the ship coupler service
    private ShipCouplerService() {
    }

    // Store the operation result
    public enum Result {
        COMPLETE,
        PENDING,
        NO_TARGET,
        FAILED
    }

    // Store the status
    public record Status(int couplerCount, int coupledCount, int carriageCount,
                         boolean anyCoupled, boolean allCoupled, String description) {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the command
    public static Result command(AdvancedContraptionControllerBlockEntity controller,
                                 boolean attach, int selector) {
        // Consumer integration: addon_ShipCouplerService_3
        return command(controller, LEGACY_REQUEST_KEY, attach, selector);
        // End consumer integration: addon_ShipCouplerService_3
    }

    // Get the command
    public static Result command(AdvancedContraptionControllerBlockEntity controller,
                                 String requestKey, boolean attach, int selector) {
        // Consumer integration: addon_ShipCouplerService_4
        if (controller == null || controller.getLevel() == null) {
            return Result.FAILED;
        }
        String key = normalizeRequestKey(requestKey);
        synchronized (COMMAND_SESSIONS) {
            long gameTime = controller.getLevel().getGameTime();
            java.util.Map<String, CommandSession> sessions = sessions(controller, gameTime);
            CommandSession session = sessions.get(key);
            if (session == null || session.attach() != attach
                    || session.selector() != selector) {
                List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> endpoints =
                        selectEndpoints(controller, selector);
                if (endpoints.isEmpty()) {
                    sessions.remove(key);
                    removeEmptySessions(controller, sessions);
                    return Result.NO_TARGET;
                }
                session = new CommandSession(
                        attach, selector, endpoints, gameTime, false);
            }
            return command(controller, sessions, key, session, gameTime);
        }
        // End consumer integration: addon_ShipCouplerService_4
    }

    // Get the command
    public static Result command(AdvancedContraptionControllerBlockEntity controller,
                                 String requestKey, boolean attach,
                                 List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> endpoints) {
        // Consumer integration: addon_ShipCouplerService_5
        if (controller == null || controller.getLevel() == null) {
            return Result.FAILED;
        }
        List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> selected = normalizedEndpoints(endpoints);
        if (selected.isEmpty()) {
            return Result.NO_TARGET;
        }
        String key = normalizeRequestKey(requestKey);
        synchronized (COMMAND_SESSIONS) {
            long gameTime = controller.getLevel().getGameTime();
            java.util.Map<String, CommandSession> sessions = sessions(controller, gameTime);
            CommandSession session = sessions.get(key);
            if (session == null || session.attach() != attach
                    || !session.endpoints().equals(selected)) {
                session = new CommandSession(
                        attach, EXACT_ENDPOINT_SELECTOR, selected, gameTime, false);
            }
            return command(controller, sessions, key, session, gameTime);
        }
        // End consumer integration: addon_ShipCouplerService_5
    }

    // Select the endpoints
    public static List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> selectEndpoints(
            AdvancedContraptionControllerBlockEntity controller, int selector) {
        // Consumer integration: addon_ShipCouplerService_6
        List<ShipCouplerBlockEntity> available = couplers(controller);
        if (available.isEmpty() || selector < -1 || selector >= available.size()) {
            return List.of();
        }
        List<ShipCouplerBlockEntity> selected = selector == -1
                ? available : List.of(available.get(selector));
        return selected.stream()
                .map(ShipCouplerBlockEntity::endpointKey)
                .filter(Objects::nonNull)
                .toList();
        // End consumer integration: addon_ShipCouplerService_6
    }

    // Write the endpoint keys
    public static ListTag writeEndpointKeys(
            Collection<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> endpoints) {
        ListTag encoded = new ListTag();
        for (com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint endpoint : normalizedEndpoints(endpoints)) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("SubLevel", endpoint.subLevelId());
            entry.put("Position", NbtUtils.writeBlockPos(endpoint.position()));
            encoded.add(entry);
        }
        return encoded;
    }

    // Read the endpoint keys
    public static List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> readEndpointKeys(ListTag encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> endpoints = new LinkedHashSet<>();
        for (int idx = 0; idx < encoded.size(); idx++) {
            CompoundTag entry = encoded.getCompound(idx);
            if (!entry.hasUUID("SubLevel") || !entry.contains("Position")) {
                continue;
            }
            BlockPos pos = NbtUtils.readBlockPos(entry, "Position").orElse(null);
            if (pos != null) {
                endpoints.add(new com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint(
                        entry.getUUID("SubLevel"), pos));
            }
        }
        return List.copyOf(endpoints);
    }

    // Consumer integration: addon_ShipCouplerService_7
    // Get the command
    private static Result command(
            AdvancedContraptionControllerBlockEntity controller,
            java.util.Map<String, CommandSession> sessions, String requestKey,
            CommandSession requested, long gameTime) {
        for (java.util.Map.Entry<String, CommandSession> entry : sessions.entrySet()) {
            CommandSession other = entry.getValue();
            if (!entry.getKey().equals(requestKey)
                    && other.attach() != requested.attach()
                    && overlaps(other.endpoints(), requested.endpoints())) {
                return Result.FAILED;
            }
        }
        if (requested.completed()) {
            return Result.COMPLETE;
        }
        CommandSession session = requested.polledAt(gameTime);
        sessions.put(requestKey, session);

        EndpointResolution resolution = resolveEndpoints(controller, session.endpoints());
        if (resolution.invalidTarget()) {
            sessions.remove(requestKey);
            removeEmptySessions(controller, sessions);
            return Result.FAILED;
        }
        if (!resolution.allLoaded()) {
            return Result.PENDING;
        }
        List<ShipCouplerBlockEntity> selected = resolution.couplers();
        if (selected.isEmpty()) {
            sessions.remove(requestKey);
            removeEmptySessions(controller, sessions);
            return Result.NO_TARGET;
        }
        boolean accepted = true;
        for (ShipCouplerBlockEntity coupler : selected) {
            accepted &= coupler.requestCoupled(session.attach());
        }
        if (!accepted) {
            sessions.remove(requestKey);
            removeEmptySessions(controller, sessions);
            return Result.FAILED;
        }
        boolean complete = session.attach()
                ? selected.stream().allMatch(ShipCouplerBlockEntity::isCoupled)
                : selected.stream().noneMatch(ShipCouplerBlockEntity::isCoupled);
        if (complete) {
            sessions.put(requestKey, session.completedAt(gameTime));
            return Result.COMPLETE;
        }
        return Result.PENDING;
    }

    // Get the sessions
    private static java.util.Map<String, CommandSession> sessions(
            AdvancedContraptionControllerBlockEntity controller, long gameTime) {
        java.util.Map<String, CommandSession> sessions = COMMAND_SESSIONS.computeIfAbsent(
                controller, ignored -> new java.util.LinkedHashMap<>());
        sessions.entrySet().removeIf(entry -> {
            CommandSession session = entry.getValue();
            return gameTime < session.lastPollTick()
                    || session.completed() && gameTime > session.lastPollTick()
                    || !session.completed()
                    && gameTime - session.lastPollTick() > COMMAND_SESSION_GAP_TICKS;
        });
        return sessions;
    }

    // Remove the empty sessions
    private static void removeEmptySessions(
            AdvancedContraptionControllerBlockEntity controller,
            java.util.Map<String, CommandSession> sessions) {
        if (sessions.isEmpty()) {
            COMMAND_SESSIONS.remove(controller);
        }
    }

    // Check if the endpoint sets overlap
    private static boolean overlaps(
            List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> first,
            List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> second) {
        java.util.Set<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> smaller = first.size() <= second.size()
                ? java.util.Set.copyOf(first) : java.util.Set.copyOf(second);
        List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> larger = first.size() <= second.size()
                ? second : first;
        return larger.stream().anyMatch(smaller::contains);
    }

    // Normalize the request key
    private static String normalizeRequestKey(String requestKey) {
        return requestKey == null || requestKey.isBlank()
                ? LEGACY_REQUEST_KEY : requestKey;
    }

    // End consumer integration: addon_ShipCouplerService_7
    // Get the normalized endpoints
    private static List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> normalizedEndpoints(
            Collection<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> endpoints) {
        if (endpoints == null || endpoints.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> normalized = new LinkedHashSet<>();
        endpoints.stream().filter(Objects::nonNull).forEach(normalized::add);
        return List.copyOf(normalized);
    }

    // Get the status
    public static Status status(AdvancedContraptionControllerBlockEntity controller) {
        // Consumer integration: addon_ShipCouplerService_8
        List<ShipCouplerBlockEntity> available = couplers(controller);
        int coupled = (int) available.stream().filter(ShipCouplerBlockEntity::isCoupled).count();
        int carriageCount = attachedCarriageCount(controller);
        boolean any = coupled > 0;
        boolean all = !available.isEmpty() && coupled == available.size();
        String description = available.isEmpty() ? "none"
                : coupled == 0 ? "uncoupled"
                : all ? "coupled" : "partial";
        return new Status(available.size(), coupled, carriageCount, any, all, description);
    }

    // Get the coupler count
    public static int couplerCount(AdvancedContraptionControllerBlockEntity controller) {
        return status(controller).couplerCount();
    }

    // Get the coupled count
    public static int coupledCount(AdvancedContraptionControllerBlockEntity controller) {
        return status(controller).coupledCount();
    }

    // Get the carriage count
    public static int carriageCount(AdvancedContraptionControllerBlockEntity controller) {
        return status(controller).carriageCount();
    }

    // Check if any ship couplers are linked
    public static boolean anyCoupled(AdvancedContraptionControllerBlockEntity controller) {
        return status(controller).anyCoupled();
    }

    // Check if all coupled
    public static boolean allCoupled(AdvancedContraptionControllerBlockEntity controller) {
        return status(controller).allCoupled();
    }

    // Get the status text
    public static String statusText(AdvancedContraptionControllerBlockEntity controller) {
        return status(controller).description();
    }

    // Get the couplers
    public static List<ShipCouplerBlockEntity> couplers(
            @org.jetbrains.annotations.Nullable AdvancedContraptionControllerBlockEntity controller) {
        dev.ryanhcode.sable.sublevel.ServerSubLevel root = controller == null ? null : containingSubLevel(controller);
        if (root == null) {
            return List.of();
        }
        com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyApi.Topology topology = topology(root);
        java.util.Set<java.util.UUID> bodyIds = topology.available()
                ? topology.loadedBodyIds() : java.util.Set.of(root.getUniqueId());
        java.util.Map<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint, ShipCouplerBlockEntity> reachable =
                new java.util.LinkedHashMap<>();
        for (ShipCouplerBlockEntity coupler : loadedCouplers(root.getLevel())) {
            com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint key = coupler.endpointKey();
            if (key != null && bodyIds.contains(key.subLevelId())) {
                reachable.put(key, coupler);
            }
        }
        return reachable.values().stream()
                .filter(coupler -> ownsLogicalEndpoint(coupler, reachable, topology))
                .sorted(java.util.Comparator
                        .comparingInt((ShipCouplerBlockEntity coupler) ->
                                carriageDepth(topology, coupler.endpointKey()))
                        .thenComparingInt(coupler -> bodyDepth(topology, coupler.endpointKey()))
                        .thenComparing(ShipCouplerBlockEntity::endpointKey))
                .toList();
    }

    // Check if this owns logical endpoint
    private static boolean ownsLogicalEndpoint(
            ShipCouplerBlockEntity coupler,
            java.util.Map<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint, ShipCouplerBlockEntity> reachable,
            com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyApi.Topology topology) {
        com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint ownKey = coupler.endpointKey();
        com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint partnerKey = partnerKey(coupler);
        if (ownKey == null || partnerKey == null) {
            return ownKey != null;
        }
        if (!reachable.containsKey(partnerKey)) {
            return true;
        }
        int ownCarriageDepth = carriageDepth(topology, ownKey);
        int partnerCarriageDepth = carriageDepth(topology, partnerKey);
        if (ownCarriageDepth != partnerCarriageDepth) {
            return ownCarriageDepth < partnerCarriageDepth;
        }
        int ownBodyDepth = bodyDepth(topology, ownKey);
        int partnerBodyDepth = bodyDepth(topology, partnerKey);
        return ownBodyDepth != partnerBodyDepth
                ? ownBodyDepth < partnerBodyDepth
                : ownKey.compareTo(partnerKey) < 0;
    }

    // Get the partner key
    private static @org.jetbrains.annotations.Nullable com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint partnerKey(
            ShipCouplerBlockEntity coupler) {
        return coupler.partnerSubLevelId() == null || coupler.partnerPosition() == null
                ? null : new com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint(
                        coupler.partnerSubLevelId(), coupler.partnerPosition());
    }

    // Get the carriage depth
    private static int carriageDepth(
            com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyApi.Topology topology,
            @org.jetbrains.annotations.Nullable com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint endpoint) {
        if (endpoint == null) {
            return Integer.MAX_VALUE;
        }
        return topology.carriage(endpoint.subLevelId())
                .map(com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyApi.CarriagePartition::depth)
                .orElse(0);
    }

    // Get the body depth
    private static int bodyDepth(
            com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyApi.Topology topology,
            @org.jetbrains.annotations.Nullable com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint endpoint) {
        if (endpoint == null) {
            return Integer.MAX_VALUE;
        }
        return topology.depth(endpoint.subLevelId()).orElse(0);
    }

    // Get the attached carriage count
    private static int attachedCarriageCount(
            @org.jetbrains.annotations.Nullable AdvancedContraptionControllerBlockEntity controller) {
        dev.ryanhcode.sable.sublevel.ServerSubLevel root = controller == null ? null : containingSubLevel(controller);
        if (root == null) {
            return 0;
        }
        com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyApi.Topology topology = topology(root);
        return topology.available() ? Math.max(0, topology.carriagePartitions().size() - 1) : 0;
    }

    // Find the mutual candidate
    static @org.jetbrains.annotations.Nullable ShipCouplerBlockEntity findMutualCandidate(ShipCouplerBlockEntity origin) {
        List<ShipCouplerBlockEntity> couplers = loadedCouplers(origin.getLevel());
        ShipCouplerBlockEntity best = bestCandidate(origin, couplers);
        if (best == null || bestCandidate(best, couplers) != origin) {
            return null;
        }
        com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint originKey = origin.endpointKey();
        com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint bestKey = best.endpointKey();
        return originKey != null && bestKey != null && originKey.compareTo(bestKey) < 0 ? best : null;
    }

    // Find the mutual magnetic candidate
    static @org.jetbrains.annotations.Nullable ShipCouplerBlockEntity findMutualMagneticCandidate(ShipCouplerBlockEntity origin) {
        List<ShipCouplerBlockEntity> couplers = loadedCouplers(origin.getLevel());
        ShipCouplerBlockEntity best = bestMagneticCandidate(origin, couplers);
        if (best == null || bestMagneticCandidate(best, couplers) != origin) {
            return null;
        }
        com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint originKey = origin.endpointKey();
        com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint bestKey = best.endpointKey();
        return originKey != null && bestKey != null && originKey.compareTo(bestKey) < 0 ? best : null;
    }

    // Resolve the partner
    static @org.jetbrains.annotations.Nullable ShipCouplerBlockEntity resolvePartner(ShipCouplerBlockEntity origin, boolean requestLoad) {
        if (origin.getLevel() == null || origin.partnerSubLevelId() == null || origin.partnerPosition() == null) {
            return null;
        }
        net.minecraft.world.level.Level level = origin.getLevel();
        if (requestLoad) {
            com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.ensureTargetLoaded(
                    level, origin.partnerSubLevelId(), origin.partnerPosition());
        }
        net.minecraft.world.level.block.entity.BlockEntity target = com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper.findLoadedBlockEntityExact(
                level, origin.partnerSubLevelId(), origin.partnerPosition());
        if (target instanceof ShipCouplerBlockEntity coupler && !coupler.isRemoved()) {
            registerLoaded(coupler);
            return coupler;
        }
        return null;
    }

    // Check if the partner target is loaded
    static boolean partnerTargetIsLoaded(ShipCouplerBlockEntity origin) {
        return origin.getLevel() != null
                && origin.partnerSubLevelId() != null
                && origin.partnerPosition() != null
                && com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.isTargetLoaded(
                        origin.getLevel(), origin.partnerSubLevelId(), origin.partnerPosition());
    }

    // Get the best candidate
    private static @org.jetbrains.annotations.Nullable ShipCouplerBlockEntity bestCandidate(
            ShipCouplerBlockEntity origin, List<ShipCouplerBlockEntity> couplers) {
        return couplers.stream()
                .filter(candidate -> candidate != origin)
                .filter(origin::canPairWith)
                .min(java.util.Comparator
                        .comparingDouble(origin::tipDistanceSquared)
                        .thenComparing(ShipCouplerBlockEntity::endpointKey,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .orElse(null);
    }

    // Get the best magnetic candidate
    private static @org.jetbrains.annotations.Nullable ShipCouplerBlockEntity bestMagneticCandidate(
            ShipCouplerBlockEntity origin, List<ShipCouplerBlockEntity> couplers) {
        return couplers.stream()
                .filter(candidate -> candidate != origin)
                .filter(origin::canMagneticallyCaptureWith)
                .min(java.util.Comparator
                        .comparingDouble(origin::tipDistanceSquared)
                        .thenComparing(ShipCouplerBlockEntity::endpointKey,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .orElse(null);
    }

    // Get the loaded couplers
    private static List<ShipCouplerBlockEntity> loadedCouplers(@org.jetbrains.annotations.Nullable net.minecraft.world.level.Level level) {
        if (level == null || level.isClientSide) {
            return List.of();
        }
        net.minecraft.server.level.ServerLevel root = resolveServerLevel(level);
        if (root == null) {
            return List.of();
        }
        List<ShipCouplerBlockEntity> res = new java.util.ArrayList<>();
        synchronized (LOADED_COUPLERS) {
            LevelState state = LOADED_COUPLERS.get(root);
            if (state == null) {
                return List.of();
            }
            long gameTime = root.getGameTime();
            if (state.snapshotRevision == state.membershipRevision
                    && gameTime >= state.lastSnapshotTick
                    && gameTime < state.nextValidationTick) {
                return state.sortedSnapshot;
            }
            int initialMembership = state.loadedByEndpoint.size();
            state.loadedByEndpoint.entrySet().removeIf(entry -> {
                ShipCouplerBlockEntity coupler = entry.getValue().get();
                if (!isLoadedRegistryEntry(root, entry.getKey(), coupler)) {
                    if (coupler != null) {
                        state.endpointByCoupler.remove(coupler);
                    }
                    return true;
                }
                res.add(coupler);
                return false;
            });
            if (state.loadedByEndpoint.size() != initialMembership) {
                state.membershipChanged();
            }
            res.sort(java.util.Comparator.comparing(ShipCouplerBlockEntity::endpointKey,
                    java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())));
            state.sortedSnapshot = List.copyOf(res);
            state.snapshotRevision = state.membershipRevision;
            state.lastSnapshotTick = gameTime;
            state.nextValidationTick = gameTime + REGISTRY_VALIDATION_TICKS;
            return state.sortedSnapshot;
        }
    }

    // Register the loaded
    static void registerLoaded(@org.jetbrains.annotations.Nullable ShipCouplerBlockEntity coupler) {
        if (coupler == null || coupler.isRemoved() || coupler.getLevel() == null
                || coupler.getLevel().isClientSide) {
            return;
        }
        net.minecraft.server.level.ServerLevel root = resolveServerLevel(coupler.getLevel());
        com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint endpoint = coupler.endpointKey();
        if (root == null || endpoint == null) {
            return;
        }
        synchronized (LOADED_COUPLERS) {
            LevelState state = LOADED_COUPLERS.computeIfAbsent(root,
                    ignored -> new LevelState());
            state.pruneTopologyCaches(root.getGameTime());
            com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint prev = state.endpointByCoupler.get(coupler);
            java.lang.ref.WeakReference<ShipCouplerBlockEntity> current =
                    state.loadedByEndpoint.get(endpoint);
            if (endpoint.equals(prev) && current != null && current.get() == coupler) {
                return;
            }
            state.endpointByCoupler.put(coupler, endpoint);
            if (prev != null && !prev.equals(endpoint)) {
                java.lang.ref.WeakReference<ShipCouplerBlockEntity> old = state.loadedByEndpoint.get(prev);
                if (old != null && old.get() == coupler) {
                    state.loadedByEndpoint.remove(prev);
                }
            }
            ShipCouplerBlockEntity replaced = current == null ? null : current.get();
            if (replaced != null && replaced != coupler) {
                state.endpointByCoupler.remove(replaced);
            }
            state.loadedByEndpoint.put(endpoint, new java.lang.ref.WeakReference<>(coupler));
            state.membershipChanged();
        }
    }

    // Remove the loaded
    static void unregisterLoaded(@org.jetbrains.annotations.Nullable ShipCouplerBlockEntity coupler) {
        if (coupler == null) {
            return;
        }
        synchronized (LOADED_COUPLERS) {
            for (LevelState state : LOADED_COUPLERS.values()) {
                com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint endpoint =
                        state.endpointByCoupler.remove(coupler);
                if (endpoint == null) {
                    continue;
                }
                java.lang.ref.WeakReference<ShipCouplerBlockEntity> current =
                        state.loadedByEndpoint.get(endpoint);
                if (current != null
                        && (current.get() == null || current.get() == coupler)) {
                    state.loadedByEndpoint.remove(endpoint);
                }
                state.membershipChanged();
            }
        }
    }

    // Clear the loaded couplers
    static void clearLoadedCouplers(net.minecraft.server.level.ServerLevel level) {
        synchronized (LOADED_COUPLERS) {
            LevelState removed = LOADED_COUPLERS.remove(level);
            if (removed != null) {
                removed.clear();
            }
        }
    }

    // Clear the loaded couplers
    static void clearLoadedCouplers(net.minecraft.server.MinecraftServer server) {
        synchronized (LOADED_COUPLERS) {
            var iterator = LOADED_COUPLERS.entrySet().iterator();
            while (iterator.hasNext()) {
                java.util.Map.Entry<net.minecraft.server.level.ServerLevel, LevelState> entry = iterator.next();
                if (entry.getKey().getServer() == server) {
                    entry.getValue().clear();
                    iterator.remove();
                }
            }
        }
    }

    // Prune the topology caches
    static void pruneTopologyCaches(net.minecraft.server.MinecraftServer server) {
        if (server == null) {
            return;
        }
        synchronized (LOADED_COUPLERS) {
            for (java.util.Map.Entry<net.minecraft.server.level.ServerLevel, LevelState> entry : LOADED_COUPLERS.entrySet()) {
                if (entry.getKey().getServer() == server) {
                    entry.getValue().pruneTopologyCaches(entry.getKey().getGameTime());
                }
            }
        }
    }

    // Check if the registry entry is loaded
    private static boolean isLoadedRegistryEntry(
            net.minecraft.server.level.ServerLevel root, com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint endpoint,
            @org.jetbrains.annotations.Nullable ShipCouplerBlockEntity coupler) {
        if (coupler == null || coupler.isRemoved() || coupler.getLevel() == null
                || resolveServerLevel(coupler.getLevel()) != root
                || !endpoint.equals(coupler.endpointKey())
                || !coupler.getLevel().hasChunkAt(endpoint.position())) {
            return false;
        }
        return coupler.getLevel().getBlockEntity(endpoint.position()) == coupler;
    }

    // Resolve the server level
    private static @org.jetbrains.annotations.Nullable net.minecraft.server.level.ServerLevel resolveServerLevel(net.minecraft.world.level.Level level) {
        return com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.serverLevel(level);
    }

    // Resolve the endpoints
    private static EndpointResolution resolveEndpoints(
            AdvancedContraptionControllerBlockEntity controller,
            List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> endpoints) {
        if (controller.getLevel() == null) {
            return new EndpointResolution(List.of(), false, true);
        }
        List<ShipCouplerBlockEntity> res = new java.util.ArrayList<>();
        boolean allLoaded = true;
        boolean invalidTarget = false;
        for (com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint endpoint : endpoints) {
            com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.ensureTargetLoaded(
                    controller.getLevel(), endpoint.subLevelId(), endpoint.position());
            net.minecraft.world.level.block.entity.BlockEntity blockEntity = com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper.findLoadedBlockEntityExact(
                    controller.getLevel(), endpoint.subLevelId(), endpoint.position());
            if (blockEntity instanceof ShipCouplerBlockEntity coupler && !coupler.isRemoved()) {
                registerLoaded(coupler);
                res.add(coupler);
            } else if (com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.isTargetLoaded(
                    controller.getLevel(), endpoint.subLevelId(), endpoint.position())) {
                invalidTarget = true;
            } else {
                allLoaded = false;
            }
        }
        return new EndpointResolution(List.copyOf(res), allLoaded, invalidTarget);
    }

    // Get the containing sublevel
    private static @org.jetbrains.annotations.Nullable dev.ryanhcode.sable.sublevel.ServerSubLevel containingSubLevel(net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (blockEntity == null) {
            return null;
        }
        try {
            Object containing = dev.ryanhcode.sable.Sable.HELPER.getContaining(blockEntity);
            return containing instanceof dev.ryanhcode.sable.sublevel.ServerSubLevel body && !body.isRemoved() ? body : null;
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    // Get the ship coupler topology
    static com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyApi.Topology topology(dev.ryanhcode.sable.sublevel.ServerSubLevel root) {
        com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyCache cache;
        synchronized (LOADED_COUPLERS) {
            net.minecraft.server.level.ServerLevel level = root.getLevel();
            LevelState state = LOADED_COUPLERS.computeIfAbsent(level,
                    ignored -> new LevelState());
            cache = state.topologyCache(root, level.getGameTime());
        }
        return cache.get(root);
    }

    // Include the topology actor
    private static boolean includeTopologyActor(dev.ryanhcode.sable.sublevel.ServerSubLevel owner, dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor actor) {
        if (actor instanceof com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyConnectionProvider) {
            return true;
        }
        return !(actor instanceof AnalogueContraptionControllerBlockEntity)
                && !(actor instanceof ContraptionNetworkLinkerPlaneBlockEntity)
                && !(actor instanceof PhysicsGantryBeltWheelBlockEntity)
                && !(actor instanceof GyroscopeLinkBlockEntity)
                && !(actor instanceof ClawBlockEntity)
                && !(actor instanceof EntityLauncherAnchorBlockEntity)
                && !(actor instanceof ShipDockBlockEntity);
    }

    // Get the classify topology actor
    private static com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyConnection.Kind classifyTopologyActor(
            dev.ryanhcode.sable.sublevel.ServerSubLevel owner, dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor actor, dev.ryanhcode.sable.sublevel.ServerSubLevel target) {
        return actor instanceof ShipCouplerBlockEntity
                ? com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyConnection.Kind.CARRIAGE_COUPLER
                : com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyConnection.Kind.STRUCTURAL;
    }

    // Store the command session
    private record CommandSession(boolean attach, int selector,
                                  List<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> endpoints,
                                  long lastPollTick, boolean completed) {
        // Initialize the command session
        private CommandSession {
            endpoints = List.copyOf(endpoints);
        }

        // Mark the command session as polled
        private CommandSession polledAt(long gameTime) {
            return new CommandSession(attach, selector, endpoints, gameTime, completed);
        }

        // Mark the command session as complete
        private CommandSession completedAt(long gameTime) {
            return new CommandSession(attach, selector, endpoints, gameTime, true);
        }
    }

    // Store the endpoint resolution
    private record EndpointResolution(List<ShipCouplerBlockEntity> couplers,
                                      boolean allLoaded, boolean invalidTarget) {
        // Initialize the endpoint resolution
        private EndpointResolution {
            couplers = List.copyOf(couplers);
        }
    }

    // Store level state
    private static final class LevelState {
        // Loaded indexed by endpoint
        private final java.util.Map<com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint,
                java.lang.ref.WeakReference<ShipCouplerBlockEntity>> loadedByEndpoint =
                new java.util.LinkedHashMap<>();
        // Endpoint indexed by coupler
        private final java.util.WeakHashMap<ShipCouplerBlockEntity,
                com.rieno.gadgetsandgizmos.lib.physics.CouplingEndpoint> endpointByCoupler =
                new java.util.WeakHashMap<>();
        // Topology indexed by root
        private final java.util.LinkedHashMap<java.util.UUID, RootTopologyCache> topologyByRoot =
                new java.util.LinkedHashMap<>(16, 0.75F, true);
        // Current membership revision
        private long membershipRevision;
        // Current snapshot revision
        private long snapshotRevision = Long.MIN_VALUE;
        // Last snapshot tick
        private long lastSnapshotTick = Long.MIN_VALUE;
        // Next validation tick
        private long nextValidationTick = Long.MIN_VALUE;
        // Tracked sorted snapshot
        private List<ShipCouplerBlockEntity> sortedSnapshot = List.of();
        // Last topology prune tick
        private long lastTopologyPruneTick = Long.MIN_VALUE;

        // Handle the membership changed
        private void membershipChanged() {
            membershipRevision++;
            snapshotRevision = Long.MIN_VALUE;
            lastSnapshotTick = Long.MIN_VALUE;
            nextValidationTick = Long.MIN_VALUE;
            sortedSnapshot = List.of();
        }

        // Get the level topology cache
        private com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyCache topologyCache(
                dev.ryanhcode.sable.sublevel.ServerSubLevel root, long gameTime) {
            pruneTopologyCaches(gameTime);
            java.util.UUID rootId = root.getUniqueId();
            RootTopologyCache entry = topologyByRoot.get(rootId);
            if (entry == null || entry.root().get() != root) {
                if (entry != null) {
                    entry.cache().invalidate();
                }
                entry = new RootTopologyCache(
                        new java.lang.ref.WeakReference<>(root),
                        new com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyCache(
                                ShipCouplerService::includeTopologyActor,
                                ShipCouplerService::classifyTopologyActor),
                        gameTime);
                topologyByRoot.put(rootId, entry);
            } else {
                entry = entry.accessedAt(gameTime);
                topologyByRoot.put(rootId, entry);
            }
            trimTopologyCaches();
            return entry.cache();
        }

        // Prune the topology caches
        private void pruneTopologyCaches(long gameTime) {
            if (lastTopologyPruneTick != Long.MIN_VALUE
                    && gameTime >= lastTopologyPruneTick
                    && gameTime - lastTopologyPruneTick < TOPOLOGY_CACHE_PRUNE_TICKS) {
                return;
            }
            var iterator = topologyByRoot.entrySet().iterator();
            while (iterator.hasNext()) {
                RootTopologyCache entry = iterator.next().getValue();
                dev.ryanhcode.sable.sublevel.ServerSubLevel root = entry.root().get();
                boolean idle = entry.lastAccessTick() != Long.MIN_VALUE
                        && gameTime >= entry.lastAccessTick()
                        && gameTime - entry.lastAccessTick() >= TOPOLOGY_CACHE_IDLE_TICKS;
                if (root == null || root.isRemoved() || idle) {
                    entry.cache().invalidate();
                    iterator.remove();
                }
            }
            lastTopologyPruneTick = gameTime;
            trimTopologyCaches();
        }

        // Trim the topology caches
        private void trimTopologyCaches() {
            var iterator = topologyByRoot.entrySet().iterator();
            while (topologyByRoot.size() > MAX_TOPOLOGY_ROOTS_PER_LEVEL
                    && iterator.hasNext()) {
                RootTopologyCache entry = iterator.next().getValue();
                entry.cache().invalidate();
                iterator.remove();
            }
        }

        // Clear the level state
        private void clear() {
            topologyByRoot.values().forEach(entry -> entry.cache().invalidate());
            topologyByRoot.clear();
            loadedByEndpoint.clear();
            endpointByCoupler.clear();
            sortedSnapshot = List.of();
        }
    }

    // Store the root topology cache
    private record RootTopologyCache(
            java.lang.ref.WeakReference<dev.ryanhcode.sable.sublevel.ServerSubLevel> root,
            com.rieno.gadgetsandgizmos.lib.physics.SableAssemblyTopologyCache cache,
            long lastAccessTick) {
        // Update the topology cache access time
        private RootTopologyCache accessedAt(long gameTime) {
            return new RootTopologyCache(root, cache, gameTime);
        }
        // End consumer integration: addon_ShipCouplerService_8
    }
}
