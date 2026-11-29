package com.rieno.gadgetsandgizmos.compat.flightcontrol;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import ace.flight.block.NavigationTerminalBlockEntity;
import ace.flight.item.NavigationProfileItem;
import ace.flight.navigation.NavigationProfileDefinition;
import ace.flight.navigation.NavigationTaskAction;
import ace.flight.navigation.NavigationTaskPhase;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi;
import com.rieno.gadgetsandgizmos.lib.scm.ScmNavigationDelegateRegistry;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

// Fly SCM navigation commands with the ACC's hosted Flight Control navigation terminal, or a placed one
public final class FlightControlNavigationDelegate implements ScmNavigationDelegateRegistry.Delegate{
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           CONSTANTS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Ticks between searches for a navigation terminal on a craft without one
    private static final long TERMINAL_SEARCH_TICKS = 100L;
    // Ticks to wait for the ACC to create its implicit navigation terminal
    private static final long HOSTED_TERMINAL_WAIT_TICKS = 40L;
    // Ticks between repeated start requests while the terminal is not running
    private static final long START_RETRY_TICKS = 20L;
    private static final ResourceLocation PROFILE_ITEM = ResourceLocation.fromNamespaceAndPath("create_flight_control", "navigation_profile");

    private final Map<BlockEntity, Flight> flights = new WeakHashMap<>();

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Install a direct fly-to profile for the command target and keep the native task running
    @Override
    public ScmNavigationDelegateRegistry.State navigate(ScmNavigationDelegateRegistry.Request request){
        long tick = request.level().getGameTime();
        Flight flight = flights.computeIfAbsent(request.host(), ignored -> new Flight());
        if(tick < flight.blockedUntil) return ScmNavigationDelegateRegistry.State.UNSUPPORTED;
        // The ACC hosts every Flight Control block itself, so its own navigation terminal needs no placed block
        FlightControlGraphRuntime runtime = request.host() instanceof AdvancedContraptionControllerBlockEntity acc
                ? FlightControlIntegration.runtime(acc) : null;
        boolean hosted = runtime != null;
        NavigationTerminalBlockEntity terminal;
        if(hosted){
            terminal = runtime.scmNavigationTerminal();
            if(terminal == null){
                // The ACC creates its implicit terminal on its next tick
                if(flight.waitingSince == Long.MIN_VALUE) flight.waitingSince = tick;
                if(tick - flight.waitingSince <= HOSTED_TERMINAL_WAIT_TICKS) return ScmNavigationDelegateRegistry.State.STEERING;
                flight.waitingSince = Long.MIN_VALUE;
                flight.blockedUntil = tick + TERMINAL_SEARCH_TICKS;
                runtime.releaseScmNavigation();
                return ScmNavigationDelegateRegistry.State.UNSUPPORTED;
            }
            flight.waitingSince = Long.MIN_VALUE;
        }else{
            terminal = flight.terminal;
            if(terminal == null || terminal.isRemoved()){
                if(tick < flight.nextSearch) return ScmNavigationDelegateRegistry.State.UNSUPPORTED;
                flight.nextSearch = tick + TERMINAL_SEARCH_TICKS;
                terminal = findTerminal(request);
                if(terminal == null) return ScmNavigationDelegateRegistry.State.UNSUPPORTED;
            }
        }
        if(terminal != flight.terminal){
            flight.terminal = terminal;
            flight.target = null;
        }
        Vec3 target = request.target();
        if(flight.target == null || flight.target.distanceToSqr(target) > 0.25D){
            if(!installProfile(flight, terminal, request)) return ScmNavigationDelegateRegistry.State.UNSUPPORTED;
            flight.target = target;
            flight.nextStart = tick;
            flight.started = false;
        }
        NavigationTaskPhase phase = terminal.getTaskSnapshot().phase();
        if(phase == NavigationTaskPhase.RUNNING || phase == NavigationTaskPhase.HOLDING) flight.started = true;
        // Only a completion seen after this target's task ran counts as arrival
        if(phase == NavigationTaskPhase.COMPLETED && flight.started) return ScmNavigationDelegateRegistry.State.ARRIVED;
        // A blocked native task hands the command back to the SCM's own plane control for a while
        if(phase == NavigationTaskPhase.BLOCKED || phase == NavigationTaskPhase.PREEMPTED){
            release(request.host());
            flight.blockedUntil = tick + TERMINAL_SEARCH_TICKS;
            return ScmNavigationDelegateRegistry.State.UNSUPPORTED;
        }
        if(phase != NavigationTaskPhase.RUNNING && phase != NavigationTaskPhase.STARTING
                && phase != NavigationTaskPhase.HOLDING && tick >= flight.nextStart){
            flight.nextStart = tick + START_RETRY_TICKS;
            terminal.requestAction(phase == NavigationTaskPhase.PAUSED ? NavigationTaskAction.RESUME : NavigationTaskAction.START);
        }
        // ACC-hosted Flight Control publishes its wrench to the SCM, which keeps allocating it to the craft's actuators
        return hosted ? ScmNavigationDelegateRegistry.State.STEERING : ScmNavigationDelegateRegistry.State.ACTIVE;
    }

    // Cancel the native task so the SCM regains its actuators
    @Override
    public void release(BlockEntity host){
        Flight flight = flights.get(host);
        if(flight == null) return;
        NavigationTerminalBlockEntity terminal = flight.terminal;
        if(terminal != null && !terminal.isRemoved()){
            NavigationTaskPhase phase = terminal.getTaskSnapshot().phase();
            if(phase != NavigationTaskPhase.COMPLETED && phase != NavigationTaskPhase.READY) terminal.requestAction(NavigationTaskAction.CANCEL);
        }
        if(host instanceof AdvancedContraptionControllerBlockEntity acc){
            FlightControlGraphRuntime runtime = FlightControlIntegration.runtime(acc);
            if(runtime != null) runtime.releaseScmNavigation();
        }
        flight.target = null;
        flight.terminal = null;
        flight.waitingSince = Long.MIN_VALUE;
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            HELPERS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Write the target into a native profile card held by the terminal
    private static boolean installProfile(Flight flight, NavigationTerminalBlockEntity terminal,
                                          ScmNavigationDelegateRegistry.Request request){
        var item = BuiltInRegistries.ITEM.get(PROFILE_ITEM);
        if(item == null) return false;
        Vec3 target = request.target();
        double tolerance = Math.max(2.0D, request.tolerance());
        double speed = Math.max(1.0D, request.maxSpeed());
        var definition = NavigationProfileDefinition.create(flight.documentId, ++flight.revision,
                new NavigationProfileDefinition.Target(request.level().dimension().location(), target.x, target.y, target.z),
                new NavigationProfileDefinition.DirectFlyTo(speed, Math.max(16.0D, speed * 4.0D), tolerance, tolerance,
                        Math.max(1.0D, speed * 0.25D), 0, false));
        ItemStack card = new ItemStack(item);
        NavigationProfileItem.writeDefinition(card, definition);
        terminal.getDepotBehaviour().setHeldItem(new TransportedItemStack(card));
        terminal.notifyExternalProfileSlotMutation();
        return true;
    }

    // Find a placed navigation terminal mounted on any body of the craft for hosts without an ACC runtime
    private static NavigationTerminalBlockEntity findTerminal(ScmNavigationDelegateRegistry.Request request){
        for(UUID id : request.bodyIds()){
            SubLevel body = SableLevelApi.subLevel(request.level(), id);
            if(body == null) continue;
            for(PlotChunkHolder holder : body.getPlot().getLoadedChunks()){
                var chunk = holder.getChunk();
                if(chunk == null) continue;
                for(BlockEntity entity : chunk.getBlockEntities().values()){
                    if(entity instanceof NavigationTerminalBlockEntity terminal && !terminal.isRemoved()) return terminal;
                }
            }
        }
        return null;
    }

    // Delegated flight state retained for one SCM host
    private static final class Flight{
        private final UUID documentId = UUID.randomUUID();
        private long revision;
        private NavigationTerminalBlockEntity terminal;
        private Vec3 target;
        private long nextSearch = Long.MIN_VALUE;
        private long nextStart = Long.MIN_VALUE;
        private long blockedUntil = Long.MIN_VALUE;
        private long waitingSince = Long.MIN_VALUE;
        private boolean started;
    }
}
