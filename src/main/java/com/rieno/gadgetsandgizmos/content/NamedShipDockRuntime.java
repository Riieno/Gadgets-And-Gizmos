package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.scm.ScmDockingNavigation;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.lib.shipping.NamedDockingOperation;
import com.rieno.gadgetsandgizmos.lib.shipping.ConnectorCapture;
import com.rieno.gadgetsandgizmos.lib.util.ExpiringExclusions;
import com.rieno.gadgetsandgizmos.lib.shipping.ShipDockScheduler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;

// Adapt graph dock names to the shared berth scheduler and the SCM's existing movement commands
final class NamedShipDockRuntime implements NamedDockingOperation.Host<NamedShipDockRuntime.Target>{
    private final AdvancedContraptionControllerBlockEntity controller;
    private final ShipControlModuleRuntime runtime;
    private final NamedDockingOperation<Target> operation = new NamedDockingOperation<>(this, ConnectorCapture.PROCEDURE_TICKS);
    private String commandId = "";
    private double speed = 0.35D;
    private long lastCommandTick = Long.MIN_VALUE;
    private NamedDockingOperation.Phase lastCommandPhase = NamedDockingOperation.Phase.IDLE;
    private ShipDockScheduler.RequestKey owner;
    private Target selected;
    // The berth this ship stays locked to after its operation ends, such as when ship control resets, until it departs
    private Choice berth;
    private UUID exactDock;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    NamedShipDockRuntime(AdvancedContraptionControllerBlockEntity controller, ShipControlModuleRuntime runtime){
        this.controller = controller;
        this.runtime = runtime;
    }

    boolean start(String id, String name, double requestedSpeed){
        return start(id, name, requestedSpeed, com.rieno.gadgetsandgizmos.lib.graph.CommandSubmission.REFRESH);
    }
    boolean start(String id, String name, double requestedSpeed, com.rieno.gadgetsandgizmos.lib.graph.CommandSubmission submission){
        String requested = name == null ? "" : name.trim();
        double nextSpeed = Double.isFinite(requestedSpeed) ? Math.max(0.0D, Math.min(1.0D, requestedSpeed)) : 0.35D;
        if(submission == com.rieno.gadgetsandgizmos.lib.graph.CommandSubmission.REFRESH
                && handles(id, "ship_dock") && requested.equalsIgnoreCase(operation.name())
                && (operation.pending() || operation.complete())){
            if(speed != nextSpeed){
                speed = nextSpeed;
                lastCommandTick = Long.MIN_VALUE;
            }
            return true;
        }
        // A graph movement request takes over from an installed schedule only after its destination is validated
        if(controller.shippingControlsMovement()){
            if(resolve(requested).isEmpty() || !controller.executeShippingScheduleGraphCommand("shipping_pause")) return false;
        }
        if(!operation.start(requested)) return false;
        commandId = id;
        speed = nextSpeed;
        lastCommandTick = Long.MIN_VALUE;
        lastCommandPhase = NamedDockingOperation.Phase.IDLE;
        runtime.beginNamedDockMovement(movementId("approach"));
        operation.tick(tickTime());
        return operation.pending() || operation.complete();
    }

    String nearestDockName(){
        ServerLevel level = level();
        if(level == null) return "";
        Vec3 origin = position();
        return ShipDockRegistry.get(level.getServer()).allIn(level.dimension().location()).stream()
                .filter(dock -> !dock.name().isBlank() && !choices(dock).isEmpty())
                .min(Comparator.comparingDouble(dock -> origin.distanceToSqr(dock.approach())))
                .map(ShipDockRegistry.Dock::name).orElse("");
    }

    boolean startAt(String id, ShipDockRegistry.Dock dock, double requestedSpeed){
        exactDock = dock.id();
        try{ return start(id, dock.name(), requestedSpeed); }
        finally{ exactDock = null; }
    }

    boolean canRefuelAt(ShipDockRegistry.Dock dock){ return choices(dock).stream().anyMatch(this::fuelChoice); }

    private boolean fuelChoice(Choice choice){
        var connector = controller.getShipDockingConnector(choice.shipIndex);
        if(connector == null) return false;
        var group = controller.getScmDockingConnectorGroup(connector.subLevelId(), connector.blockPosition());
        if(group != ScmConfigurationProfile.DockingConnectorGroup.ANY && group != ScmConfigurationProfile.DockingConnectorGroup.FUEL) return false;
        var dock = choice.dock;
        var station = DockingConnectorAutomation.resolve(level(), dock.connectorSubLevelId(), dock.connectorPos());
        var target = com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper.findLoadedBlockEntityExact(level(), dock.subLevelId(), dock.pos());
        return target instanceof ShipDockBlockEntity shipDock && shipDock.allowsLogistics(station, true);
    }

    // Use the same physical-pair and connector-role checks as schedule refuelling
    void replenishFuel(){
        if(!complete() || selected == null || selected.choice == null) return;
        Choice choice = selected.choice;
        var connector = controller.getShipDockingConnector(choice.shipIndex);
        if(connector == null) return;
        ScmLogisticsSchedule.exchange(controller, choice.dock,
                DockingConnectorAutomation.resolve(level(), connector.subLevelId(), connector.blockPosition()),
                DockingConnectorAutomation.resolve(level(), choice.dock.connectorSubLevelId(), choice.dock.connectorPos()),
                new com.simibubi.create.content.trains.schedule.ScheduleEntry(), new int[0], true);
    }

    // Retain the locked berth's exit before another movement replaces this operation; recover also finds a berth
    // this ship is locked to without a record, such as after a reload or a schedule docked it
    Departure departure(boolean recover){
        Choice choice = berth(recover);
        return choice == null ? null : new Departure(choice.dock, choice.shipIndex);
    }

    void beginDeparture(){
        Choice choice = berth(false);
        if(choice != null) leave(choice);
        cancelForMovement();
        berth = null;
    }

    // Undock from the locked berth without starting another movement, such as when ship control stops
    boolean undock(boolean recover){
        Choice choice = berth(recover);
        if(choice == null) return false;
        leave(choice);
        return true;
    }

    // Find the berth: the completed operation's, the one kept after it ended, or one found from the locked connectors
    private Choice berth(boolean recover){
        if(complete() && selected != null && selected.choice != null) return selected.choice;
        if(berth != null && !locked(berth)) berth = null;
        if(berth == null && recover) berth = lockedBerth();
        return berth;
    }

    private Choice lockedBerth(){
        ServerLevel level = level();
        if(level == null || controller.getShipDockingConnectors().stream().noneMatch(ship -> DockingConnectorAutomation.isLocked(
                DockingConnectorAutomation.resolve(level, ship.subLevelId(), ship.blockPosition())))) return null;
        for(ShipDockRegistry.Dock dock : ShipDockRegistry.get(level.getServer()).allIn(level.dimension().location())){
            for(Choice choice : choices(dock)) if(locked(choice)) return choice;
        }
        return null;
    }

    // Unlock both connectors of a berth and stop powering this ship's connector
    private void leave(Choice choice){
        var ship = controller.getShipDockingConnector(choice.shipIndex);
        if(ship != null) DockingConnectorAutomation.disengage(
                DockingConnectorAutomation.resolve(level(), ship.subLevelId(), ship.blockPosition()),
                DockingConnectorAutomation.resolve(level(), choice.dock.connectorSubLevelId(), choice.dock.connectorPos()));
        controller.setShipDockingMagneticCapture(choice.shipIndex, false);
        controller.activateShipDockingConnector(-1);
        berth = null;
    }

    record Departure(ShipDockRegistry.Dock dock, int connectorIdx){}

    void tick(){
        operation.tick(tickTime());
        com.rieno.gadgetsandgizmos.content.shipmap.ShipMapTracker.trackDock(controller, operation);
    }
    void cancel(){ operation.cancel(); }
    void cancelForMovement(){
        boolean docked = complete();
        operation.cancel();
        if(docked) controller.activateShipDockingConnector(-1);
    }
    boolean handles(String id, String type){ return "ship_dock".equals(type) && !commandId.isBlank() && commandId.equals(id); }
    boolean retains(String id, String name){
        return handles(id, "ship_dock") && name.equalsIgnoreCase(operation.name()) && (operation.pending() || operation.complete());
    }
    boolean pending(){ return operation.pending(); }
    boolean complete(){ return operation.complete(); }
    AdvancedGraphDocument.Value value(String port){
        return switch(port){
            case "success" -> AdvancedGraphDocument.Value.bool(complete());
            case "progress" -> AdvancedGraphDocument.Value.string(operation.phase().name().toLowerCase(java.util.Locale.ROOT));
            case "progress_percent" -> AdvancedGraphDocument.Value.number(switch(operation.phase()){
                case NAVIGATING -> 25; case DOCKING -> 75; case COMPLETE -> 100; default -> 0;
            });
            default -> AdvancedGraphDocument.Value.number(0);
        };
    }

    private ServerLevel level(){ return controller.getLevel() instanceof ServerLevel level ? level : null; }
    private long tickTime(){ return level() == null ? 0 : level().getGameTime(); }
    private String movementId(String suffix){ return "graph_dock:" + commandId + ":" + suffix; }

    @Override public Optional<Target> resolve(String name){
        ServerLevel level = level();
        if(level == null || name == null || name.isBlank()) return Optional.empty();
        List<Choice> choices = new ArrayList<>();
        for(ShipDockRegistry.Dock dock : ShipDockRegistry.get(level.getServer()).allIn(level.dimension().location())){
            if(!name.trim().equalsIgnoreCase(dock.name().trim())) continue;
            if(exactDock != null && !exactDock.equals(dock.id())) continue;
            choices.addAll(choices(dock));
        }
        choices.sort(Comparator.comparingDouble(choice -> position().distanceTo(choice.dock.approach())));
        return choices.isEmpty() ? Optional.empty() : Optional.of(new Target(name.trim(), choices, exactDock));
    }

    Vec3 destination(Target target){ return target.choices.isEmpty() ? position() : target.choices.getFirst().dock.approach(); }

    private List<Choice> choices(ShipDockRegistry.Dock dock){
        List<Choice> choices = new ArrayList<>();
        for(ShipDockRegistry.ConnectorTarget connector : dock.connectorTargets()){
            ShipDockRegistry.Dock target = dock.withConnector(connector);
            if(!target.hasDockingConnector() || target.connectorUp() == null) continue;
            BlockEntity station = DockingConnectorAutomation.resolve(level(), target.connectorSubLevelId(), target.connectorPos());
            var ship = controller.getShipDockingConnectors().stream().filter(candidate ->
                    DockingConnectorAutomation.isMagneticCapturePair(DockingConnectorAutomation.resolve(
                            level(), candidate.subLevelId(), candidate.blockPosition()), station)).findFirst().orElse(null);
            if(ship == null) ship = controller.selectShipDockingConnector(target.connectorFacing().scale(-1), target.dockingTarget());
            if(ship == null || DockingConnectorAutomation.resolve(level(), ship.subLevelId(), ship.blockPosition()) == null) continue;
            if(java.util.Objects.equals(ship.subLevelId(), target.connectorSubLevelId())) continue;
            Choice choice = new Choice(target, ship.index());
            if(exactDock == null || fuelChoice(choice)) choices.add(choice);
        }
        choices.sort(Comparator.comparingDouble(choice -> position().distanceTo(choice.dock.approach())));
        return choices;
    }

    @Override public boolean valid(Target target){
        ServerLevel level = level();
        if(level == null) return false;
        List<Choice> choices = new ArrayList<>();
        for(ShipDockRegistry.Dock current : ShipDockRegistry.get(level.getServer()).allIn(level.dimension().location())){
            if(target.exactDock != null && !target.exactDock.equals(current.id())) continue;
            if(target.name.equalsIgnoreCase(current.name().trim())) choices.addAll(choices(current).stream()
                    .filter(choice -> target.exactDock == null || fuelChoice(choice)).toList());
        }
        choices.sort(Comparator.comparingDouble(choice -> position().distanceTo(choice.dock.approach())));
        if(choices.isEmpty()) return false;
        if(target.choice != null){
            Choice previous = target.choice;
            var ship = controller.getShipDockingConnector(previous.shipIndex);
            Choice updated = ship == null ? null : choices.stream()
                    .filter(choice -> slot(choice.dock).equals(slot(previous.dock)))
                    .map(choice -> new Choice(choice.dock, previous.shipIndex)).findFirst().orElse(null);
            if(updated == null) return false;
            target.choice = updated;
        }
        target.choices = choices;
        return true;
    }

    @Override public NamedDockingOperation.Reservation reserve(Target target, boolean committed){
        committed |= runtime.approachCaptured(movementId("approach"));
        ServerLevel level = level();
        if(level == null) return NamedDockingOperation.Reservation.INVALID;
        if(owner == null){
            owner = new ShipDockScheduler.RequestKey(runtime.dockRequestOwnerId(), "scm_graph_dock");
        }
        selected = target;
        target.failures.expire(level.getServer().getTickCount());
        Set<ShipDockScheduler.DockSlot> occupied = new HashSet<>();
        for(ShipDockRegistry.Dock dock : ShipDockRegistry.get(level.getServer()).allIn(level.dimension().location())){
            for(ShipDockRegistry.ConnectorTarget connector : dock.connectorTargets()){
                ShipDockRegistry.Dock endpoint = dock.withConnector(connector);
                if(DockingConnectorAutomation.hasConnectionState(DockingConnectorAutomation.resolve(
                        level, endpoint.connectorSubLevelId(), endpoint.connectorPos()))) occupied.add(slot(endpoint));
            }
        }
        Choice paired = target.choices.stream().filter(this::paired).findFirst().orElse(null);
        if(target.choice == null && paired != null) target.choice = paired;
        ShipDockScheduler.DockSlot owned = paired == null ? null : slot(paired.dock);
        double distance = position().distanceTo(target.choices.getFirst().dock.approach());
        var envelope = controller.getShipEnvelope();
        var vessel = envelope == null ? new ShipDockScheduler.VesselEnvelope(1, 1, 0.5)
                : new ShipDockScheduler.VesselEnvelope(envelope.horizontalRadius(), envelope.height(), envelope.bottomOffset());
        Map<ShipDockScheduler.DockSlot, ShipDockScheduler.AccessReport> access = new LinkedHashMap<>();
        for(Choice choice : target.choices){
            var report = runtime.assessDockApproach(choice.dock);
            access.put(slot(choice.dock), report);
        }
        var lease = ShipDockScheduler.get(level.getServer()).requestPreferred(level.getServer(), owner,
                committed && target.choice != null ? List.of(slot(target.choice.dock))
                        : target.choices.stream().map(choice -> slot(choice.dock)).filter(slot -> !target.failures.contains(slot)).toList(),
                occupied, owned, new ShipDockScheduler.RequestPriority(distance, -1, committed), vessel, access);
        target.holdingPlacement = lease.holdingPlacement();
        if(!lease.granted()) return NamedDockingOperation.Reservation.WAITING;
        target.holdingSlot = null;
        var granted = new ShipDockScheduler.DockSlot(lease.dockId(), lease.connectorKey());
        Choice chosen = target.choices.stream().filter(choice -> slot(choice.dock).equals(granted)).findFirst().orElse(null);
        if(chosen == null) return NamedDockingOperation.Reservation.INVALID;
        if(target.choice != null && slot(target.choice.dock).equals(granted)){
            chosen = new Choice(chosen.dock, target.choice.shipIndex);
        }else{
            stopMovement();
        }
        target.choice = chosen;
        if(paired(chosen)) target.engaged = true;
        return NamedDockingOperation.Reservation.GRANTED;
    }

    private boolean paired(Choice choice){
        var ship = controller.getShipDockingConnector(choice.shipIndex);
        return ship != null && DockingConnectorAutomation.isMagneticCapturePair(
                DockingConnectorAutomation.resolve(level(), ship.subLevelId(), ship.blockPosition()),
                DockingConnectorAutomation.resolve(level(), choice.dock.connectorSubLevelId(), choice.dock.connectorPos()));
    }

    private static ShipDockScheduler.DockSlot slot(ShipDockRegistry.Dock dock){
        return ShipControlModuleRuntime.dockSlot(dock);
    }

    @Override public boolean navigate(Target target){
        if(!target.departed){
            controller.activateShipDockingConnector(-1);
            target.engaged = false;
            target.departed = true;
        }
        return issueApproach(target);
    }

    // Wait outside berth and approach corridors while retaining the reservation request
    @Override public boolean waitForReservation(Target target){
        if(target.engaged){
            disengage(target);
            controller.activateShipDockingConnector(-1);
        }
        if(lastCommandPhase == NamedDockingOperation.Phase.WAITING && tickTime() - lastCommandTick < 5) return true;
        ShipDockScheduler.DockSlot preferred = target.holdingSlot != null ? target.holdingSlot
                : target.choice == null ? null : slot(target.choice.dock);
        ShipDockRegistry.Dock dock = target.choices.stream().filter(choice -> slot(choice.dock).equals(preferred))
                .findFirst().orElse(target.choices.getFirst()).dock;
        target.holdingSlot = slot(dock);
        var placement = target.holdingPlacement;
        var envelope = controller.getShipEnvelope();
        double bottom = envelope == null ? 0.5D : envelope.bottomOffset();
        double radius = envelope == null ? 1.0D : envelope.horizontalRadius();
        List<List<Vec3>> corridors = new ArrayList<>();
        for(Choice choice : target.choices){
            if(!choice.dock.approachPath().configured()){ corridors.add(List.of(choice.dock.approach(), choice.dock.dockingTarget())); continue; }
            var network = choice.dock.approachPath().worldNetwork(choice.dock.connectorWorldPosition(), choice.dock.connectorFacing(), choice.dock.connectorUp());
            for(var path : network.paths()) corridors.add(network.spline(path.id()).sample(1.0D));
        }
        Vec3 anchor = dock.approach(), outward = dock.connectorFacing();
        if(dock.approachPath().configured()){
            List<Vec3> approach = dock.approachPath().route(dock.connectorWorldPosition(), dock.connectorFacing(), dock.connectorUp(), false);
            if(approach.size() >= 2){ anchor = approach.getFirst(); outward = approach.getFirst().subtract(approach.get(1)).normalize(); }
        }
        Vec3 waiting = ShipDockScheduler.resolveHoldingPosition(anchor, outward, placement,
                placement.vertical() + Math.max(0.0D, bottom - 0.5D), corridors, Math.max(8.0D, radius * 2.0D + 2.0D));
        if(!runtime.execute(movementId("wait"), "ship_follow", Map.of(
                "x", waiting.x, "y", waiting.y, "z", waiting.z, "speed", Math.min(requestedSpeed(), 8.0D),
                "follow_distance", 0.75D, "avoid_collisions", 1.0D), Map.of())) return false;
        lastCommandPhase = NamedDockingOperation.Phase.WAITING;
        lastCommandTick = tickTime();
        return true;
    }

    @Override public boolean approachReached(Target target){
        if(target.choice != null && (!target.choice.dock.approachPath().configured()
                || ShipDockApproachHandoff.applies(controller.getShipControlMode(), target.choice.dock))){
            return runtime.surfaceDockHandoffReached(movementId("approach"), target.choice.dock, target.choice.shipIndex);
        }
        return runtime.isCommandComplete(movementId("approach"), "ship_navigate");
    }

    @Override public boolean dock(Target target){
        target.capture = runtime.tickDockCapture(movementId("capture"), target.choice.dock, target.choice.shipIndex,
                owner == null ? null : owner.ownerId(), speed, requestedSpeed());
        target.engaged |= target.capture.powered();
        return target.capture.accepted();
    }

    @Override public ConnectorCapture.Observation captureObservation(Target target){ return target.capture; }

    @Override public boolean retryDocking(Target target){
        disengage(target);
        controller.activateShipDockingConnector(-1);
        if(++target.retries >= ConnectorCapture.RETRIES_PER_CONNECTOR){
            target.failures.exclude(slot(target.choice.dock), level().getServer().getTickCount(), ConnectorCapture.RETRY_COOLDOWN_TICKS);
            target.retries = 0;
            target.choice = null;
        }
        return true;
    }

    // Scale the authored percentage against the saved ceiling while preserving unrestricted docking speeds
    private double requestedSpeed(){ return controller.getShipSpeedLimit().percentage(speed, 28.0D); }

    private boolean issueApproach(Target target){
        var phase = NamedDockingOperation.Phase.NAVIGATING;
        if(lastCommandPhase == phase && tickTime() - lastCommandTick < 5) return true;
        ShipDockRegistry.Dock dock = target.choice.dock;
        Vec3 destination = dock.approach();
        if(!dock.approachPath().configured() && ShipDockApproachHandoff.applies(controller.getShipControlMode(), dock)){
            var connector = controller.getShipDockingConnector(target.choice.shipIndex);
            if(connector == null) return false;
            destination = ShipDockApproachHandoff.target(dock, connector);
        }
        var connector = controller.getShipDockingConnector(target.choice.shipIndex);
        var envelope = controller.getShipEnvelope();
        boolean align = !dock.approachPath().configured() && connector != null
                && !controller.getShipControlMode().usesSurfaceNavigation()
                && ScmDockingNavigation.alignAtEntry(connector.worldTipPosition(), destination,
                envelope == null ? 4 : Math.max(envelope.horizontalRadius() * 2, envelope.height()));
        double tolerance = dock.approachPath().configured() && ShipDockApproachHandoff.applies(controller.getShipControlMode(), dock)
                ? 0.1D : ScmDockingNavigation.ENTRY_TOLERANCE;
        Map<String, Double> values = ScmDockingNavigation.movementParameters(destination, dock.connectorFacing(),
                dock.connectorUp(), align, false, speed, requestedSpeed(), tolerance);
        Map<String, String> text = ShipDockCapture.text(controller, dock, target.choice.shipIndex);
        boolean accepted;
        if(dock.approachPath().configured()){
            List<Vec3> controls = runtime.selectApproachRoute(movementId("approach"), dock, false, position());
            if(controls.size() < 2) return true;
            accepted = runtime.executeApproachSpline(movementId("approach"), values, text, controls, true, dock.id());
        }else accepted = runtime.execute(movementId("approach"), "ship_navigate", values, text);
        if(!accepted) return false;
        lastCommandPhase = phase;
        lastCommandTick = tickTime();
        return true;
    }

    @Override public boolean locked(Target target){
        return target.choice != null && locked(target.choice);
    }

    private boolean locked(Choice choice){
        var ship = controller.getShipDockingConnector(choice.shipIndex);
        return ship != null && DockingConnectorAutomation.isLockedPair(
                DockingConnectorAutomation.resolve(level(), ship.subLevelId(), ship.blockPosition()),
                DockingConnectorAutomation.resolve(level(), choice.dock.connectorSubLevelId(), choice.dock.connectorPos()));
    }

    @Override public boolean waitingForClearance(Target target){
        return target.capture.waiting() || runtime.dockingMovementBlocked(movementId("capture")) || target.choice != null
                && DockingConnectorAutomation.resolve(level(), target.choice.dock.connectorSubLevelId(), target.choice.dock.connectorPos()) == null;
    }

    @Override public void stopMovement(){
        runtime.cancelNamedDockMovement(movementId("approach"), movementId("capture"), movementId("wait"));
        lastCommandTick = Long.MIN_VALUE;
        lastCommandPhase = NamedDockingOperation.Phase.IDLE;
        if(selected != null && selected.choice != null) controller.setShipDockingMagneticCapture(selected.choice.shipIndex, false);
    }

    @Override public void release(Target target, boolean disconnect){
        if(disconnect) disengage(target);
        else if(target.choice != null && locked(target.choice)) berth = target.choice;
        if(owner != null && level() != null) ShipDockScheduler.get(level().getServer()).release(owner);
        if(disconnect) controller.activateShipDockingConnector(-1);
        selected = null;
    }

    // Withdraw only this ship's unfinished connector attempt
    private void disengage(Target target){
        if(target.engaged && target.choice != null){
            var ship = controller.getShipDockingConnector(target.choice.shipIndex);
            BlockEntity onboard = ship == null ? null : DockingConnectorAutomation.resolve(
                    level(), ship.subLevelId(), ship.blockPosition());
            BlockEntity station = DockingConnectorAutomation.resolve(
                    level(), target.choice.dock.connectorSubLevelId(), target.choice.dock.connectorPos());
            DockingConnectorAutomation.disengage(onboard,
                    !DockingConnectorAutomation.hasConnectionState(station)
                            || DockingConnectorAutomation.isMagneticCapturePair(onboard, station) ? station : null);
            target.engaged = false;
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           HELPERS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Read the SCM's current world position
    private Vec3 position(){
        return new Vec3(controller.getShipControlGraphValue("x").asNumber(),
                controller.getShipControlGraphValue("y").asNumber(), controller.getShipControlGraphValue("z").asNumber());
    }

    static final class Target{
        private final String name;
        private final UUID exactDock;
        private List<Choice> choices;
        private Choice choice;
        private boolean engaged;
        private boolean departed;
        private int retries;
        private final ExpiringExclusions<ShipDockScheduler.DockSlot> failures = new ExpiringExclusions<>(32);
        private ConnectorCapture.Observation capture = ConnectorCapture.Observation.unavailable();
        private ShipDockScheduler.DockSlot holdingSlot;
        private ShipDockScheduler.HoldingPlacement holdingPlacement = new ShipDockScheduler.HoldingPlacement(16, -10, 0);
        private Target(String name, List<Choice> choices, UUID exactDock){ this.name = name; this.choices = choices; this.exactDock = exactDock; }
    }
    private record Choice(ShipDockRegistry.Dock dock, int shipIndex){}
}
