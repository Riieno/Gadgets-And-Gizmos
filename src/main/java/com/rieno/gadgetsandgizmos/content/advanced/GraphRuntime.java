package com.rieno.gadgetsandgizmos.content.advanced;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.control.hardware.HardwareControllerBindings;
import com.rieno.gadgetsandgizmos.lib.display.DropdownOptions;
import net.minecraft.core.Direction;
import com.rieno.gadgetsandgizmos.lib.graph.GraphTextInputs;
import com.rieno.gadgetsandgizmos.lib.graph.GraphStringOperations;
import com.rieno.gadgetsandgizmos.lib.graph.GraphLogic;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.rieno.gadgetsandgizmos.compat.create.CreateFantasizingGraphCompat;
import com.rieno.gadgetsandgizmos.compat.create.CreateRotationSpeedControllerGraphCompat;
import com.rieno.gadgetsandgizmos.compat.create.NavigationTableGraphCompat;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.lib.control.math.PidControllerMath;
import com.rieno.gadgetsandgizmos.lib.control.math.AdrcControllerMath;
import com.rieno.gadgetsandgizmos.lib.control.math.AdrcControllerNthOrderMath;
import com.rieno.gadgetsandgizmos.lib.control.math.LqrControllerMath;
import com.rieno.gadgetsandgizmos.lib.graph.GraphEventScheduler;
import com.rieno.gadgetsandgizmos.lib.chat.ChatArguments;
import com.rieno.gadgetsandgizmos.lib.chat.ChatPlayerFilter;
import com.rieno.gadgetsandgizmos.lib.chat.ChatPlayers;
import com.rieno.gadgetsandgizmos.lib.chat.ServerChatApi;
import com.rieno.gadgetsandgizmos.lib.chat.ServerTitleApi;
import com.rieno.gadgetsandgizmos.lib.graph.GraphComparison;
import com.rieno.gadgetsandgizmos.lib.graph.GraphCounters;
import com.rieno.gadgetsandgizmos.lib.graph.GraphTransitions;
import com.rieno.gadgetsandgizmos.lib.graph.CurveGraphNode;
import com.rieno.gadgetsandgizmos.lib.graph.GraphSaveState;
import com.rieno.gadgetsandgizmos.lib.graph.GraphBoundedLoop;
import com.rieno.gadgetsandgizmos.lib.graph.GraphDataDependencies;
import com.rieno.gadgetsandgizmos.lib.graph.GraphInteractionOutputs;
import com.rieno.gadgetsandgizmos.lib.graph.GraphApi;
import com.rieno.gadgetsandgizmos.lib.graph.GraphExecutionContext;
import com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode;
import com.rieno.gadgetsandgizmos.lib.script.ScriptSessions;
import com.rieno.gadgetsandgizmos.lib.script.ScriptValues;
import com.rieno.gadgetsandgizmos.lib.graph.GraphHostServices;
import com.rieno.gadgetsandgizmos.lib.graph.GraphNodeExecutor;
import com.rieno.gadgetsandgizmos.lib.graph.GraphServiceKey;
import com.rieno.gadgetsandgizmos.lib.graph.GraphValue;
import com.rieno.gadgetsandgizmos.lib.graph.PlayerGraphValue;
import com.rieno.gadgetsandgizmos.lib.graph.GraphVariableTypes;
import com.rieno.gadgetsandgizmos.lib.graph.GraphValueMirrors;
import com.rieno.gadgetsandgizmos.lib.graph.GraphEvaluationState;
import com.rieno.gadgetsandgizmos.lib.graph.GraphEvaluationCache;
import com.rieno.gadgetsandgizmos.lib.graph.GraphIncrementalCache;
import com.rieno.gadgetsandgizmos.lib.graph.GraphInputSnapshot;
import com.rieno.gadgetsandgizmos.lib.graph.GraphPreviewPlan;
import com.rieno.gadgetsandgizmos.lib.graph.GraphPortOrder;
import com.rieno.gadgetsandgizmos.lib.graph.ScmChunkLoadingNode;
import com.rieno.gadgetsandgizmos.lib.worker.WorkerFailureReason;
import com.rieno.gadgetsandgizmos.lib.worker.WorkerTaskRequest;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

// Run the live ACC graph and keep delayed work, SCM commands and output state bounded per tick
public final class GraphRuntime {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final int MAX_OPERATIONS = 4096;
    public static final int MAX_EVENTS_PER_TICK = 64;
    public static final int MAX_LOOP_ITERATIONS = 256;
    public static final int MAX_SCHEDULED_EVENTS = 1024;
    private static final double DEFAULT_SMOOTHING_AMOUNT = 0.25D;
    private static final double TICKS_PER_SECOND = 20.0D;
    private static final int PASSIVE_SAMPLE_SPREAD_TICKS = 4;
    private static final int MAX_PASSIVE_NODES_PER_TICK = 12;
    private static final String DROPDOWN_SELECTION_SUFFIX = ":dropdown_selection";

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Graph controller
    private final AdvancedContraptionControllerBlockEntity controller;
    // Tracks whether simulation only is set
    private final boolean simulationOnly;
    private final com.rieno.gadgetsandgizmos.lib.graph.GraphSoundPlayback soundPlayback =
            new com.rieno.gadgetsandgizmos.lib.graph.GraphSoundPlayback();
    private String localGravityCommandNode;
    private final Map<String, com.rieno.gadgetsandgizmos.lib.control.WirelessSignalReceiver> simulationReceivers = new HashMap<>();
    private final Map<String, Double> simulationInputValues = new HashMap<>();
    private final Map<String, Double> simulationBindingValues = new HashMap<>();
    private final Set<String> inactiveDraftStatuses = new HashSet<>();
    // Tracks whether lifecycle managed graph is set
    private final boolean lifecycleManagedGraph;
    // Event scheduler
    private final GraphEventScheduler<RuntimeEvent> eventScheduler =
            new GraphEventScheduler<>(MAX_EVENTS_PER_TICK, MAX_SCHEDULED_EVENTS);
    private ScriptSessions luaScripts;
    // Tracked graph state
    private final Map<String, AdvancedGraphDocument.Value> runtimeState = new LinkedHashMap<>();
    private final GraphEvaluationState<AdvancedGraphDocument.Value> state = new GraphEvaluationState<>(runtimeState);
    private final Map<String, UUID> bindingPlayers = new LinkedHashMap<>();
    private final Map<String, UUID> changedBindingPlayers = new LinkedHashMap<>();
    private final Map<String, Long> bindingChangeTicks = new LinkedHashMap<>();
    private final Map<String, Set<String>> bindingSources = new LinkedHashMap<>();
    private final Map<String, com.rieno.gadgetsandgizmos.lib.interaction.InteractionOrigin> pendingOutputOrigins = new LinkedHashMap<>();
    // Tracked binding states
    private final Map<String, Boolean> bindingStates = new LinkedHashMap<>();
    private final Map<String, Boolean> simulationBindings = new LinkedHashMap<>();
    private final Set<String> publishedVariables = new HashSet<>();
    // Submitted UI outputs available to ordinary graph evaluation
    private final GraphInteractionOutputs<AdvancedGraphDocument.Value> interactionOutputs = new GraphInteractionOutputs<>();
    private final com.rieno.gadgetsandgizmos.lib.graph.HudTextInputReset textInputResets = new com.rieno.gadgetsandgizmos.lib.graph.HudTextInputReset();
    // Tracked live inputs
    private final Map<String, AdvancedGraphDocument.Value> liveInputs = new LinkedHashMap<>();
    // Tracked live outputs
    private final Map<String, AdvancedGraphDocument.Value> liveOutputs = new LinkedHashMap<>();
    // Publish changed ports independently to display and HUD readers
    private final com.rieno.gadgetsandgizmos.lib.util.ValueChangeJournal<String> inputChanges =
            new com.rieno.gadgetsandgizmos.lib.util.ValueChangeJournal<>(8192);
    private final com.rieno.gadgetsandgizmos.lib.util.ValueChangeJournal<String> outputChanges =
            new com.rieno.gadgetsandgizmos.lib.util.ValueChangeJournal<>(8192);
    // Borrow live values on the owning thread without exposing mutable maps
    private final Map<String, AdvancedGraphDocument.Value> liveInputView = Collections.unmodifiableMap(liveInputs);
    private final Map<String, AdvancedGraphDocument.Value> liveOutputView = Collections.unmodifiableMap(liveOutputs);
    // Detach public snapshots only after their own ports change
    private final com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<Map<String, AdvancedGraphDocument.Value>>
            inputSnapshot = new com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<>();
    private final com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<Map<String, AdvancedGraphDocument.Value>>
            outputSnapshot = new com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<>();
    // Share one read-only HUD evaluation between observers of the same tick and state
    private final com.rieno.gadgetsandgizmos.lib.util.TickSnapshotCache<PlayerHudValues> hudSample =
            new com.rieno.gadgetsandgizmos.lib.util.TickSnapshotCache<>();
    // Retain presentation definitions until the compiled program changes
    private final com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<List<AdvancedGraphDocument.Node>>
            presentationNodes = new com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<>();
    private final com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<CompoundTag>
            hudLayout = new com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<>();
    // Tracked execution pulses
    private final Map<String, Long> executionPulses = new LinkedHashMap<>();
    // Keep value changes and repeated execution pulses in their original order
    private final com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal<AdvancedGraphDocument.Value>
            runtimeJournal = new com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal<>(32768, 8L * 1024 * 1024,
                    AdvancedGraphDocument.Value::sizeInBytes);
    // Retain execution history only while a menu actually observes this engine
    private boolean runtimeJournalObserved;
    private int runtimeObservers;
    private final Object directObservationReader = new Object();
    private boolean samplingRuntimePorts;
    private final Map<UUID, RuntimeObservation> runtimeObservations = new LinkedHashMap<>();
    private boolean observationStructureChanged;
    private long observationRefreshes;
    private long explicitObservationTick = Long.MIN_VALUE;
    private int profileObservers;
    private com.rieno.gadgetsandgizmos.lib.graph.GraphProfiler graphProfiler;
    private boolean profilingTick;
    // Tracked diagnostics
    private final List<AdvancedGraphValidator.Diagnostic> diagnostics = new ArrayList<>();
    private final com.rieno.gadgetsandgizmos.lib.graph.GraphInputEvents<AdvancedGraphDocument.Value> externalInputs =
            new com.rieno.gadgetsandgizmos.lib.graph.GraphInputEvents<>(err -> diagnostics.add(
                    new AdvancedGraphValidator.Diagnostic("warning", "draft_input", String.valueOf(err.getMessage()), "")));
    // Active curve sweeps
    private final Set<String> activeCurveSweeps = new LinkedHashSet<>();
    // Pending outputs
    private Map<String, Double> pendingOutputs;
    // Tracks whether reset is pending
    private boolean pendingReset;
    // Tracks whether graph ready is pending
    private boolean graphReadyPending;
    // Current event id
    private String currentEventId = "";
    // Current event player id
    private @Nullable UUID currentEventPlayerId;
    // Retain the original interaction snapshot through queued and delayed execution
    private AdvancedGraphDocument.Value currentEventPlayerValue = fromLibraryValue(PlayerGraphValue.reference(null));
    // Current game time
    private long currentGameTime;
    // Last game time
    private long lastGameTime = Long.MIN_VALUE;
    // Current delta time in seconds
    private double currentDeltaTimeSeconds = 1.0D / TICKS_PER_SECOND;
    // Compiled graph
    private AdvancedGraphDocument compiledGraph;
    // Compiled program
    private CompiledProgram compiledProgram = CompiledProgram.empty(new AdvancedGraphDocument());
    // Compiled revision
    private int compiledRevision = -1;
    // Compiled node count
    private int compiledNodeCount = -1;
    // Compiled edge count
    private int compiledEdgeCount = -1;
    // Compiled topology hash
    private int compiledTopologyHash;
    // Current preview frame
    private Frame previewFrame;
    private GraphDataDependencies dataDependencies = GraphDataDependencies.empty();
    private final GraphIncrementalCache<OutputPort, AdvancedGraphDocument.Value> retainedOutputs =
            new GraphIncrementalCache<>(() -> currentEventPlayerId,
                    value -> value.copy(), false, true);
    private final GraphIncrementalCache<OutputPort, AdvancedGraphDocument.Value> presentationOutputs =
            new GraphIncrementalCache<>(() -> currentEventPlayerId,
                    value -> value.copy(), false, true);
    // Current preview frame program
    private CompiledProgram previewFrameProgram;
    // Compile observer graphs independently of the running graph
    private AdvancedGraphDocument previewCompiledGraph;
    private int previewCompiledFingerprint;
    private CompiledProgram previewCompiledProgram;
    private Map<String, AdvancedGraphDocument.Value> previewVariables = Map.of();
    private Map<String, AdvancedGraphDocument.Value> previewOutputs = Map.of();
    private Map<String, AdvancedGraphDocument.Value> simulationPreviewState;
    private GraphPreviewPlan previewPlan;
    private AdvancedGraphDocument previewSourceGraph;
    private int previewSourceFingerprint;
    private int previewPlanFingerprint;
    private long activePreviewRevision = Long.MIN_VALUE;
    // Current function preview source
    private AdvancedGraphDocument functionPreviewSource;
    // Current function preview id
    private String functionPreviewId = "";
    // Current function preview fingerprint
    private int functionPreviewFingerprint;
    // Current function preview program
    private CompiledProgram functionPreviewProgram;
    // Current function preview frame
    private Frame functionPreviewFrame;
    // Current live value revision
    private long liveValueRevision;
    // Current passive sample cursor
    private int passiveSampleCursor;
    // Tracks whether shutdown is prepared
    private boolean shutdownPrepared;
    private boolean computeHardwareBlocked;
    // Average execution load used for the CPU budget, independent of the opt-in profiler
    private final com.rieno.gadgetsandgizmos.lib.graph.GraphLoadMeter loadMeter = new com.rieno.gadgetsandgizmos.lib.graph.GraphLoadMeter(com.rieno.gadgetsandgizmos.lib.control.SimulatedComputeProfiler.LOAD_WINDOW);
    private com.rieno.gadgetsandgizmos.lib.control.SimulatedComputeProfiler.Workload simulatedWork =
            com.rieno.gadgetsandgizmos.lib.control.SimulatedComputeProfiler.Workload.EMPTY;
    private long lastComputeLoadNanos;
    // Keeps node timing active for the CPU budget without an editor watching or the profiler setting
    private AdvancedGraphDocument loadGraph;
    private int loadRevision;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the graph
    public GraphRuntime(AdvancedContraptionControllerBlockEntity controller) {
        this(controller, false);
    }

    // Initialize the graph
    public GraphRuntime(AdvancedContraptionControllerBlockEntity controller, boolean simulationOnly) {
        this(controller, simulationOnly, false);
    }

    // Draft sessions replace documents through ordered revisions, so their topology needs no tick-time hashing.
    GraphRuntime(AdvancedContraptionControllerBlockEntity controller, boolean simulationOnly, boolean revisionManaged) {
        this.controller = controller;
        this.simulationOnly = simulationOnly;
        this.lifecycleManagedGraph = controller != null && (!simulationOnly || revisionManaged);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Retain and release the applied engine's observation history with its menus
    public void retainRuntimeObservation(){ runtimeObservers++; }

    public void releaseRuntimeObservation(){
        if(runtimeObservers > 0 && --runtimeObservers == 0){
            runtimeJournalObserved = false;
            runtimeJournal.clear();
            runtimeObservations.clear(); observationEncoding.clear();
        }
    }

    private void publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel channel,
            String key, AdvancedGraphDocument.Value val, long tick, int revision, UUID playerId){
        if(runtimeJournalObserved) runtimeJournal.value(channel, key, val, tick, revision, playerId);
    }

    // Read execution changes independently of the legacy presentation maps
    public com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Update<AdvancedGraphDocument.Value>
    runtimeChanges(UUID streamId, long sequence){
        return runtimeChanges(streamId, sequence, Integer.MAX_VALUE);
    }

    public com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Update<AdvancedGraphDocument.Value>
    runtimeChanges(UUID streamId, long sequence, int maxEvents){
        return runtimeChanges(streamId, sequence, maxEvents, event -> true);
    }

    public com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Update<AdvancedGraphDocument.Value>
    runtimeChanges(UUID streamId, long sequence, int maxEvents,
            java.util.function.Predicate<com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Event<AdvancedGraphDocument.Value>> include){
        return runtimeChanges(streamId, sequence, maxEvents, include, false);
    }

    public com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Update<AdvancedGraphDocument.Value>
    runtimePublicationChanges(UUID streamId, long sequence, int maxEvents,
            java.util.function.Predicate<com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Event<AdvancedGraphDocument.Value>> include){
        return runtimeChanges(streamId, sequence, maxEvents, include, true);
    }

    private com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Update<AdvancedGraphDocument.Value>
    runtimeChanges(UUID streamId, long sequence, int maxEvents,
            java.util.function.Predicate<com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Event<AdvancedGraphDocument.Value>> include, boolean coalesced){
        runtimeJournalObserved = true;
        var update = coalesced ? runtimeJournal.readCoalesced(streamId, sequence, maxEvents, include) : runtimeJournal.read(streamId, sequence, maxEvents, include);
        if(update.reset()){
            liveInputs.forEach((key, val) -> publishRuntimeValue(
                    com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.INPUT,
                    key, val, currentGameTime, compiledRevision, currentEventPlayerId));
            liveOutputs.forEach((key, val) -> publishRuntimeValue(
                    com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.OUTPUT,
                    key, val, currentGameTime, compiledRevision, currentEventPlayerId));
            compiledProgram.graph().variables().keySet().forEach(key -> publishRuntimeValue(
                    com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.VARIABLE,
                    key, variableValue(compiledProgram, key), currentGameTime, compiledRevision, currentEventPlayerId));
            publishDraftStatuses();
            return runtimeJournal.read(null, 0, Integer.MAX_VALUE, include);
        }
        return update;
    }

    // Observe the applied runtime directly while the draft has the same execution topology
    public boolean matchesSimulationGraph(AdvancedGraphDocument graph){
        var source = AdvancedGraphFunctions.expandForRuntime(compiledProgram.graph());
        var next = AdvancedGraphFunctions.expandForRuntime(graph);
        if(source.nodes().size() != next.nodes().size() || !source.edges().equals(next.edges())) return false;
        Map<String, AdvancedGraphDocument.Node> nodes = new HashMap<>();
        source.nodes().forEach(node -> nodes.put(node.id(), node));
        for(var node : next.nodes()){
            var prev = nodes.get(node.id());
            if(prev == null || !samePreviewNode(prev, node)) return false;
        }
        return true;
    }

    public Object executionIdentity(){ return compiledProgram; }

    // Retain timings only while an authenticated editor is watching this engine
    public void retainGraphProfiling(){
        if(profileObservers++ == 0) resetGraphProfiler();
    }

    public void releaseGraphProfiling(){
        if(profileObservers > 0 && --profileObservers == 0) graphProfiler = null;
    }

    public com.rieno.gadgetsandgizmos.lib.graph.GraphProfile graphProfile(){
        return graphProfiler == null ? com.rieno.gadgetsandgizmos.lib.graph.GraphProfile.EMPTY : graphProfiler.snapshot();
    }

    private void resetGraphProfiler(){
        if(profileObservers == 0){ graphProfiler = null; return; }
        String[] ids = new String[compiledProgram.nodeCount()];
        for(var node : compiledProgram.nodes().values()){
            String function = node.data().getString(AdvancedGraphFunctions.RUNTIME_FUNCTION_ID);
            ids[node.index()] = function.isBlank() ? node.id() : "function:" + function + "/"
                    + node.data().getString(AdvancedGraphFunctions.RUNTIME_SOURCE_NODE_ID);
        }
        graphProfiler = new com.rieno.gadgetsandgizmos.lib.graph.GraphProfiler(java.util.Arrays.asList(ids));
    }

    // Add read-only diagnostic samples to the same change stream as executed ports
    public void observeRuntimePorts(Map<String, AdvancedGraphDocument.Value> inputs,
                                    Map<String, AdvancedGraphDocument.Value> outputs){
        inputs.forEach(this::putLiveInput);
        outputs.forEach((key, val) -> { if(!isRetainedOutput(key)) putLiveOutput(key, val); });
    }

    public AdvancedGraphDocument.Value runtimeValue(
            com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel channel, String key){
        return switch(channel){
            case INPUT -> liveInputs.get(key);
            case OUTPUT -> liveOutputs.get(key);
            case VARIABLE -> compiledProgram.graph().variables().containsKey(key) ? variableValue(compiledProgram, key) : null;
            case STATUS -> simulationOnly && compiledProgram.node(key) != null && inactiveDraftAction(compiledProgram.node(key))
                    ? AdvancedGraphDocument.Value.string("Inactive until applied") : null;
            case PULSE -> null;
        };
    }

    // Transfer compatible state directly when an editor diverges from the applied graph
    public void inheritSimulationState(GraphRuntime source, AdvancedGraphDocument graph){
        if(!simulationOnly) throw new IllegalStateException("Only a draft can inherit execution state");
        clear();
        programFor(graph);
        source.interactionOutputs.visit((key, submission) -> {
            if(key.endsWith(DROPDOWN_SELECTION_SUFFIX) && isInteractiveOutput(key))
                interactionOutputs.submit(key, submission.value(), submission.playerId());
        });
        Set<String> compatible = new HashSet<>();
        for(var node : compiledProgram.nodes().values()){
            var prev = source.compiledProgram.node(node.id());
            if(prev != null && samePreviewNode(prev.source(), node.source())) compatible.add(node.id());
        }
        source.runtimeState.forEach((key, val) -> {
            if(compatible.stream().anyMatch(id -> key.startsWith(id + ":"))){
                runtimeState.put(key, val.copy());
            }
        });
        bindingStates.putAll(source.bindingStates);
        bindingPlayers.putAll(source.bindingPlayers);
        source.compiledProgram.graph().variables().forEach((key, val) -> {
            if(graph.variables().containsKey(key)) runtimeState.put(variableStateKey(key),
                    val.copy());
        });
        java.util.function.Predicate<RuntimeEvent> retained = evt -> {
            int separator = evt.id().indexOf(':');
            return separator >= 0 && compatible.contains(evt.id().substring(separator + 1));
        };
        source.eventScheduler.visitImmediate(evt -> { if(retained.test(evt)) eventScheduler.enqueue(evt); });
        source.eventScheduler.visitScheduled(evt -> {
            if(retained.test(evt.event())) eventScheduler.schedule(evt.tick(), evt.event());
        });
        activeCurveSweeps.addAll(source.activeCurveSweeps.stream().filter(compatible::contains).toList());
        graphReadyPending = compiledProgram.graphReadyNodes().length > 0
                && java.util.Arrays.stream(compiledProgram.graphReadyNodes()).anyMatch(node -> !compatible.contains(node.id()));
    }

    // Compile an unsaved replacement without resetting compatible counters or timers
    public void replaceSimulationGraph(AdvancedGraphDocument prev, AdvancedGraphDocument next){
        if(!simulationOnly) throw new IllegalStateException("Only draft sessions accept unsaved replacements");
        Set<String> removed = new HashSet<>();
        Map<String, AdvancedGraphDocument.Node> nodes = new HashMap<>();
        AdvancedGraphFunctions.expandForRuntime(next).nodes().forEach(node -> nodes.put(node.id(), node));
        if(prev != null){
            for(var node : AdvancedGraphFunctions.expandForRuntime(prev).nodes()){
                var replacement = nodes.get(node.id());
                if(replacement == null || !samePreviewNode(node, replacement)) removed.add(node.id());
            }
        }
        runtimeState.keySet().removeIf(key -> removed.stream().anyMatch(id -> key.startsWith(id + ":")));
        activeCurveSweeps.removeAll(removed);
        java.util.function.Predicate<RuntimeEvent> cancelled = evt -> {
            for(String prefix : List.of("delayed:", "timer:", "loop:", "curve:", "response:", "reset:")){
                if(evt.id().startsWith(prefix) && removed.contains(evt.id().substring(prefix.length()))) return true;
            }
            return false;
        };
        eventScheduler.removeImmediateIf(cancelled);
        eventScheduler.removeScheduledIf(cancelled);
        programFor(next);
        if(prev != null) graphReadyPending = false;
    }

    // Evaluate every draft port on the server after executing its real event scheduler
    public void tickSimulation(AdvancedGraphDocument graph, UUID playerId){
        tickSimulation(graph, playerId, null);
    }

    public void tickSimulation(AdvancedGraphDocument graph, UUID playerId, @Nullable Set<String> observedNodes){
        tickSimulation(graph, playerId, observedNodes, directObservationReader);
    }

    public void tickSimulation(AdvancedGraphDocument graph, UUID playerId, @Nullable Set<String> observedNodes, Object reader){
        if(!simulationOnly) throw new IllegalStateException("Only draft sessions use simulation ticks");
        withInteractionPlayer(null, () -> {
            CompiledProgram program = programFor(graph);
            sampleSimulationInputs(program);
            for(String binding : polledBindings(graph)){
                boolean overridden = simulationBindings.containsKey(binding);
                double value = overridden ? (simulationBindings.get(binding) ? 1 : 0) : physicalBindingValue(binding);
                boolean active = overridden ? simulationBindings.get(binding)
                        : physicalBindingActive(binding);
                if(!overridden){
                    for(NodeInstruction node : program.inputNodesByBinding.getOrDefault(binding, CompiledProgram.NO_NODES)){
                        Double val = simulationInputValues.get(node.id());
                        if(val != null){ active = val > 1.0E-4D; value = val; }
                    }
                }
                Boolean prev = bindingStates.get(binding);
                if(prev == null ? active : prev != active){
                    setBindingActive(binding, active, overridden ? playerId : bindingInteractionPlayer(binding, !active));
                }
                Double prevValue = simulationBindingValues.put(binding, value);
                if(prevValue != null && Math.abs(prevValue - value) > 1.0E-4D){
                    enqueue("channel:" + binding, overridden ? playerId : bindingInteractionPlayer(binding, !active));
                }
            }
            tick(graph, false);
            return null;
        });
        sampleRuntimePorts(reader, playerId, observedNodes);
    }

    // Sample unconnected ports through an isolated evaluation without stepping the applied scheduler
    public void sampleRuntimePorts(UUID playerId){
        sampleRuntimePorts(playerId, null);
    }

    // Explicit callers retain fresh external reads; menu subscriptions use a shared game tick.
    public void sampleRuntimePorts(UUID playerId, @Nullable Set<String> observedNodes){
        sampleRuntimePorts(directObservationReader, playerId, observedNodes);
    }

    // Share producer-driven previews between subscribers without stepping execution.
    public void sampleRuntimePorts(Object reader, UUID playerId, @Nullable Set<String> observedNodes){
        if(observationStructureChanged){ runtimeObservations.clear(); observationStructureChanged = false; }
        RuntimeObservation observation = runtimeObservations.computeIfAbsent(playerId, RuntimeObservation::new);
        observation.subscribe(reader, observedNodes == null ? observation.nodes.keySet() : observedNodes);
        previewFrame = null; previewFrameProgram = null; functionPreviewFrame = null;
        long tick = reader == directObservationReader ? ++explicitObservationTick : gameTime();
        observation.prepare(tick);
        withInteractionPlayer(playerId, () -> {
            samplingRuntimePorts = true;
            try{ observation.plan.flush(tick); return null; }
            finally{ samplingRuntimePorts = false; }
        });
    }

    public void releaseRuntimePorts(Object reader){
        runtimeObservations.values().removeIf(observation -> {
            observation.selections.remove(reader); observation.plan.unsubscribe(reader);
            return observation.plan.isEmpty();
        });
    }

    private boolean documentLuaDefinitions;
    public void documentLuaDefinitions(boolean enabled){ documentLuaDefinitions = enabled; }
    public void updateLuaDefinition(com.rieno.gadgetsandgizmos.lib.script.ScriptFunction function){
        for(var node : compiledProgram.luaNodes) if(function.id().equals(node.data().getString(com.rieno.gadgetsandgizmos.lib.script.ScriptFunction.REFERENCE))
                && function.applyRuntime(node.data())) refreshLuaPorts(node, compiledProgram);
    }

    public long observationRefreshes(){ return observationRefreshes; }
    private final com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeValueStream.EncodingCache<AdvancedGraphDocument.Value> observationEncoding =
            new com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeValueStream.EncodingCache<>(AdvancedGraphDocument.Value::encodedTag, 2 * 1024 * 1024);
    public CompoundTag encodeObservedValue(AdvancedGraphDocument.Value value){ return observationEncoding.encode(value, gameTime()); }


    // Compile port ownership and data dependencies once for this execution context.
    private final class RuntimeObservation{
        private final Map<String, ObservationNode> nodes = new LinkedHashMap<>();
        private final Map<String, ObservationPort> ports = new LinkedHashMap<>();
        private final Map<String, Set<String>> nodePorts = new HashMap<>();
        private final Map<Object, Set<String>> selections = new HashMap<>();
        private final Set<String> refreshedNodes = new HashSet<>();
        private final com.rieno.gadgetsandgizmos.lib.graph.GraphObservation<String> plan;
        private boolean refreshing;
        private final UUID playerId;

        private RuntimeObservation(UUID playerId){
            this.playerId = playerId;
            for(NodeInstruction node : compiledProgram.nodes().values()) nodes.put(node.id(), new ObservationNode(compiledProgram, node, node.id(), ""));
            for(var function : compiledProgram.graph().functions()){
                CompiledProgram local = null;
                for(var source : function.nodes()){
                    NodeInstruction instruction = compiledProgram.functionNode(function.id(), source.id());
                    String prefix = "function:" + function.id() + "/";
                    if(instruction != null) nodes.put(prefix + source.id(), new ObservationNode(compiledProgram, instruction, prefix + source.id(), ""));
                    else{
                        if(local == null){
                            var scoped = functionPreviewScope(compiledProgram.graph(), function);
                            local = CompiledProgram.compile(compiledProgram.graph(), AdvancedGraphFunctions.expandForRuntime(scoped));
                        }
                        instruction = local.node(source.id());
                        if(instruction != null) nodes.put(prefix + source.id(), new ObservationNode(local, instruction, prefix + source.id(), prefix));
                    }
                }
            }
            Map<String, Set<String>> dependencies = new LinkedHashMap<>(); Set<String> polled = new HashSet<>();
            for(var sample : nodes.values()){
                var node = sample.node(); Set<String> inputs = new HashSet<>();
                for(var port : node.inputTypes().entrySet()){
                    if("exec".equals(port.getValue())) continue;
                    String key = "I" + sample.id() + ":" + port.getKey(); inputs.add(key);
                    ports.put(key, new ObservationPort(sample, port.getKey(), false));
                    Set<String> upstream = new HashSet<>();
                    if(node.input(port.getKey()) instanceof EdgeExpression edge) upstream.add("O" + sample.prefix() + edge.from.id() + ":" + edge.fromPort);
                    dependencies.put(key, upstream);
                }
                boolean external = switch(node.type()){
                    case "controller_channel_input", "gamepad_input", "local_redstone_input", "wireless_frequency_input",
                            "discovered_target_input", "linker_face_input", "variable_get" -> true;
                    default -> false;
                };
                for(var port : node.outputTypes().entrySet()){
                    if("exec".equals(port.getValue())) continue;
                    String key = "O" + sample.id() + ":" + port.getKey();
                    ports.put(key, new ObservationPort(sample, port.getKey(), true));
                    Set<String> upstream = new HashSet<>();
                    if(sample.program() == compiledProgram && !sample.id().equals(node.id())) upstream.add("O" + node.id() + ":" + port.getKey());
                    else if(!snapshotPreviewOutput(node, port.getKey()) && !("createthrusters:gradient".equals(node.type()) && "gradient".equals(port.getKey()))) upstream.addAll(inputs);
                    dependencies.put(key, upstream);
                    if(external || !node.retainsOutputs && !snapshotPreviewOutput(node, port.getKey())) polled.add(key);
                }
                if(sample.id().startsWith("function:") && (AdvancedGraphFunctions.INPUT_TYPE.equals(node.type()) || AdvancedGraphFunctions.OUTPUT_TYPE.equals(node.type()))){
                    var call = compiledProgram.functionCall(sample.id().substring(9, sample.id().indexOf('/')));
                    if(call != null) for(var key : ports.keySet()) if(key.substring(1).startsWith(sample.id() + ":")){
                        for(String port : call.inputTypes().keySet()) if(!"exec".equals(call.inputTypes().get(port))) dependencies.get(key).add("I" + call.id() + ":" + port);
                    }
                }
            }
            for(var entry : ports.entrySet()) nodePorts.computeIfAbsent(entry.getValue().node().id(), ignored -> new HashSet<>()).add(entry.getKey());
            plan = new com.rieno.gadgetsandgizmos.lib.graph.GraphObservation<>(dependencies, polled, this::refresh);
        }

        private void subscribe(Object reader, Set<String> selected){
            var previous = selections.get(reader);
            if(Objects.equals(previous, selected)) return;
            selections.put(reader, Set.copyOf(selected)); Set<String> roots = new HashSet<>();
            for(String node : selected) roots.addAll(nodePorts.getOrDefault(node, Set.of()));
            plan.subscribe(reader, roots);
        }

        private void prepare(long tick){ refreshedNodes.clear(); }

        private void refresh(String key){
            var requested = ports.get(key); if(requested == null) return;
            var sample = requested.node(); var node = sample.node();
            if(!refreshedNodes.add(sample.id())) return;
            observationRefreshes++; refreshing = true;
            try{
                Frame frame = new Frame(sample.program(), false, true);
                int[] operations = frame.resetOperations(); NodeInstruction call = null;
                if(sample.id().startsWith("function:") && (AdvancedGraphFunctions.INPUT_TYPE.equals(node.type()) || AdvancedGraphFunctions.OUTPUT_TYPE.equals(node.type())))
                    call = compiledProgram.functionCall(sample.id().substring(9, sample.id().indexOf('/')));
                Frame callFrame = call == null ? null : new Frame(compiledProgram, false, true);
                // Multi-output executors seed sibling values; retain their established input/output evaluation order.
                for(var port : node.inputTypes().entrySet()){
                    if("exec".equals(port.getValue())) continue;
                    String valueKey = sample.id() + ":" + port.getKey();
                    putLiveInput(valueKey, call != null && AdvancedGraphFunctions.OUTPUT_TYPE.equals(node.type())
                            ? callFrame.value(call, AdvancedGraphFunctions.returnPort(port.getKey()), operations) : frame.value(node, port.getKey(), operations));
                    plan.produced("I" + valueKey, currentGameTime);
                }
                for(var port : node.outputTypes().entrySet()){
                    if("exec".equals(port.getValue())) continue;
                    String valueKey = sample.id() + ":" + port.getKey();
                    putLiveOutput(valueKey, call != null && AdvancedGraphFunctions.INPUT_TYPE.equals(node.type())
                            ? callFrame.output(call, AdvancedGraphFunctions.argumentPort(port.getKey()), operations) : frame.output(node, port.getKey(), operations));
                    plan.produced("O" + valueKey, currentGameTime);
                }
            }catch(RuntimeException err){
                diagnostics.add(new AdvancedGraphValidator.Diagnostic("warning", "draft_sample", String.valueOf(err.getMessage()), sample.id()));
            }finally{ refreshing = false; }
        }

        private void produced(String key){ if(!refreshing && !samplingRuntimePorts && (playerId == null && currentEventPlayerId == null || Objects.equals(playerId, currentEventPlayerId))) plan.produced(key, currentGameTime); }
        private void changed(String key){ plan.changed(key); }
    }

    private record ObservationPort(ObservationNode node, String port, boolean output){}

    private record ObservationNode(CompiledProgram program, NodeInstruction node, String id, String prefix){}

    // Route editor-only inputs without changing the applied controller's bindings
    public void simulationBinding(String id, boolean active){
        if(!simulationOnly) throw new IllegalStateException("Only draft sessions accept editor inputs");
        if(id == null || id.isBlank()) return;
        simulationBindings.put(id, active);
        setBindingActive(id, active);
        enqueue("key:" + id + ":" + (active ? "pressed" : "released"));
    }

    // Draft routes read the same physical sources without installing applied controller bindings
    private void sampleSimulationInputs(CompiledProgram program){
        Set<String> wireless = new HashSet<>();
        simulationInputValues.clear();
        for(NodeInstruction node : program.inputNodes()){
            if(controller == null || controller.getLevel() == null) continue;
            double val;
            switch(node.type()){
                case "discovered_target_input", "linker_face_input" -> val = graphTargetInputValue(node, "value",
                        "linker_face_input".equals(node.type())).asNumber();
                case "wireless_frequency_input" -> {
                    wireless.add(node.id());
                    var receiver = simulationReceivers.computeIfAbsent(node.id(), key ->
                            new com.rieno.gadgetsandgizmos.lib.control.WirelessSignalReceiver(controller::getBlockPos));
                    receiver.bind(com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.serverLevel(controller.getLevel()),
                            controller.graphInputFrequency(node.source(), "FrequencyFirst"),
                            controller.graphInputFrequency(node.source(), "FrequencySecond"));
                    val = receiver.strength() / 15.0D;
                }
                case "local_redstone_input" -> {
                    if(!physicalLocalInput(node)) continue;
                    val = localInputValue(node);
                }
                default -> { continue; }
            }
            simulationInputValues.put(node.id(), val);
        }
        simulationReceivers.entrySet().removeIf(entry -> {
            if(wireless.contains(entry.getKey())) return false;
            entry.getValue().close();
            return true;
        });
    }

    private static boolean physicalLocalInput(NodeInstruction node){
        return "local_redstone_input".equals(node.type());
    }

    // Unsaved physical commands remain inactive while passive telemetry continues to read the live host
    public static boolean inactiveDraftAction(String type){
        return AdvancedGraphCatalog.isShipControlType(type) && !AdvancedGraphCatalog.isShipControlPassiveType(type)
                || AdvancedGraphCatalog.isShippingScheduleControlType(type)
                || "request_worker_task".equals(type) || "cancel_worker_task".equals(type)
                || "createthrusters:command".equals(type);
    }

    private static boolean inactiveDraftAction(NodeInstruction node){
        return inactiveDraftAction(node.type())
                || AdvancedGraphFunctions.CALL_TYPE.equals(node.type())
                && inactiveDraftAction(node.data().getString(AdvancedGraphFunctions.SCM_DISPATCH_ACTION));
    }

    private AdvancedGraphDocument.Value inactiveDraftOutput(NodeInstruction node, String port){
        if("failure_reason".equals(port)) return AdvancedGraphDocument.Value.string("unsaved_graph");
        if("request".equals(port)) return AdvancedGraphDocument.Value.string("");
        if("progress".equals(port)) return AdvancedGraphDocument.Value.string("Inactive until applied");
        return defaultValue(node.outputTypes().getOrDefault(port, "number"));
    }

    private void publishDraftStatuses(){
        if(!simulationOnly) return;
        for(NodeInstruction node : compiledProgram.nodes().values()){
            if(!inactiveDraftAction(node)) continue;
            inactiveDraftStatuses.add(node.id());
            publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.STATUS, node.id(),
                    AdvancedGraphDocument.Value.string("Inactive until applied"), gameTime(), compiledRevision, null);
        }
        inactiveDraftStatuses.removeIf(id -> {
            NodeInstruction node = compiledProgram.node(id);
            if(node != null && inactiveDraftAction(node)) return false;
            publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.STATUS,
                    id, null, gameTime(), compiledRevision, null);
            return true;
        });
    }

    private double localInputValue(NodeInstruction node){
        return localInputValue(node, new Frame(compiledProgram, false), new int[]{0});
    }

    private double localInputValue(NodeInstruction node, Frame frame, int[] operations){
        if(controller == null || controller.getLevel() == null) return 0;
        String selected = com.rieno.gadgetsandgizmos.lib.graph.GraphInputDefaults.text(node.data(), "face", "");
        if(node.hasInput("face")) selected = frame.value(node, "face", operations).asString();
        Direction face = Direction.byName(selected);
        return com.rieno.gadgetsandgizmos.lib.control.BlockRedstoneSignals.readNeighbours(
                controller.getLevel(), controller.getBlockPos(), face) / 15.0D;
    }

    // Use identical local-source sampling for applied execution and independent drafts
    public double physicalBindingValue(String binding){
        for(NodeInstruction node : compiledProgram.inputNodesByBinding.getOrDefault(binding, CompiledProgram.NO_NODES)){
            if(physicalLocalInput(node)) return localInputValue(node);
        }
        return controller == null ? 0 : controller.getGraphBindingValue(binding);
    }

    public boolean physicalBindingActive(String binding){
        for(NodeInstruction node : compiledProgram.inputNodesByBinding.getOrDefault(binding, CompiledProgram.NO_NODES)){
            if(physicalLocalInput(node)) return localInputValue(node) > 1.0E-4D;
        }
        return controller != null && controller.isGraphBindingActive(binding);
    }

    // Queue the graph
    public void enqueue(String eventId) {
        tryEnqueue(eventId, currentEventPlayerId);
    }

    // Queue the graph
    public void enqueue(String eventId, @Nullable UUID triggeringPlayerId) {
        tryEnqueue(eventId, triggeringPlayerId);
    }

    // Try to queue the graph
    public boolean tryEnqueue(String eventId, @Nullable UUID triggeringPlayerId) {
        return !shutdownPrepared && eventId != null
                && eventScheduler.enqueue(event(eventId,
                AdvancedGraphDocument.Value.number(0), triggeringPlayerId));
    }

    public com.rieno.gadgetsandgizmos.lib.graph.GraphInputEvents<AdvancedGraphDocument.Value> externalInputs(){ return externalInputs; }

    // Publish physical input independently of whether the applied graph has a matching node
    public boolean enqueueExternal(String eventId, @Nullable UUID playerId){
        return enqueueExternal(eventId, AdvancedGraphDocument.Value.number(0), playerId);
    }

    public boolean enqueueExternal(String eventId){ return enqueueExternal(eventId, currentEventPlayerId); }

    public boolean enqueueExternal(String eventId, AdvancedGraphDocument.Value data, @Nullable UUID playerId){
        if(shutdownPrepared || eventId == null) return false;
        if(luaScripts != null && eventId.startsWith("named:")) luaScripts.namedEvent(eventId.substring(6), toLibraryValue(data));
        if(!simulationOnly) externalInputs.publish(eventId, data, playerId);
        return eventScheduler.enqueue(event(eventId, data, playerId));
    }
    // Scope an authenticated host interaction while retaining nested graph ownership
    public <T> T withInteractionPlayer(UUID playerId, java.util.function.Supplier<T> action){
        UUID prev = currentEventPlayerId;
        var prevValue = currentEventPlayerValue;
        currentEventPlayerId = playerId;
        currentEventPlayerValue = java.util.Objects.equals(prev, playerId) ? prevValue : playerSnapshot(playerId);
        try{ return action.get(); }
        finally{ currentEventPlayerId = prev; currentEventPlayerValue = prevValue; }
    }

    // Capture an authenticated host player without requiring a player-list lookup
    public <T> T withPlayerInteraction(ServerPlayer player, java.util.function.Supplier<T> action){
        return withInteractionPlayer(player.getUUID(), () -> {
            currentEventPlayerValue = fromLibraryValue(PlayerGraphValue.capture(player));
            return action.get();
        });
    }

    // Capture current watcher inputs before the original chat message is broadcast
    public ChatCapture captureChatMessage(AdvancedGraphDocument graph, ServerChatApi.Message message){
        if(shutdownPrepared || message == null || eventScheduler.immediateSize() >= MAX_EVENTS_PER_TICK){
            return new ChatCapture(false, false);
        }
        CompiledProgram program = programFor(graph);
        if(program.chatNodes().length == 0) return new ChatCapture(false, false);
        return withInteractionPlayer(message.playerId(), () -> {
            Frame frame = new Frame(program, false);
            int[] operations = frame.resetOperations();
            CompoundTag matches = new CompoundTag();
            boolean hidden = false;
            try{
                for(NodeInstruction node : program.chatNodes()){
                    Optional<List<String>> captured = chatArguments(frame, node, message, operations);
                    if(captured.isEmpty()) continue;
                    CompoundTag args = new CompoundTag();
                    for(int idx = 0; idx < captured.get().size(); idx++){
                        args.putString(Integer.toString(idx), captured.get().get(idx));
                    }
                    matches.put(node.id(), AdvancedGraphDocument.Value.list(args).toTag());
                    if(frame.value(node, "hide_message", operations).asBoolean()) hidden = true;
                }
            }catch(RuntimeException err){
                diagnostics.add(new AdvancedGraphValidator.Diagnostic("error", "runtime", err.getMessage(), ""));
                return new ChatCapture(false, false);
            }
            if(matches.isEmpty()) return new ChatCapture(false, false);
            boolean queued = eventScheduler.enqueue(event("chat",
                    AdvancedGraphDocument.Value.map(matches), message.playerId()));
            return new ChatCapture(queued, queued && hidden);
        });
    }

    // Preserve the raw-message entry point for hosts that only need capture notification
    public boolean enqueueChatMessage(AdvancedGraphDocument graph, String message, @Nullable UUID playerId){
        if(message == null) return false;
        return captureChatMessage(graph, chatMessage(message, playerId)).queued();
    }

    private ServerChatApi.Message chatMessage(String message, @Nullable UUID playerId){
        var server = controller == null || controller.getLevel() == null ? null : controller.getLevel().getServer();
        var player = server == null || playerId == null ? null : server.getPlayerList().getPlayer(playerId);
        return new ServerChatApi.Message(message, playerId, player == null ? "" : player.getGameProfile().getName());
    }

    private Optional<List<String>> chatArguments(Frame frame, NodeInstruction node,
                                                ServerChatApi.Message message, int[] operations){
        AdvancedGraphDocument.Value list = frame.value(node, "players", operations);
        List<String> players = ChatPlayers.identifiers(toLibraryValue(list));
        if(!ChatPlayerFilter.matches(players, message.playerId(), message.playerName())) return Optional.empty();
        return ChatArguments.capture(frame.value(node, "start_word", operations).asString(), message.text());
    }

    public record ChatCapture(boolean queued, boolean hidden){}

    // Queue the current controller-session state so interaction nodes never depend on a menu opening
    public void enqueuePhysicalInteraction(ServerPlayer player, boolean active,
                                           boolean remote, String keyPressed) {
        if (shutdownPrepared || player == null) {
            return;
        }
        enqueueExternal("physical_interaction", AdvancedGraphDocument.Value.map(physicalInteractionData(
                        player, active, remote, keyPressed)), player.getUUID());
    }

    // Queue the named controller event
    public void enqueueNamedControllerEvent(String name, AdvancedGraphDocument.Value data) {
        enqueueNamedControllerEvent(name, data, currentEventPlayerId);
    }
    // Preserve interaction ownership across a controller-to-controller event
    public void enqueueNamedControllerEvent(String name, AdvancedGraphDocument.Value data, @Nullable UUID playerId){
        if (shutdownPrepared || name == null || name.isBlank()) {
            return;
        }
        enqueueExternal("named:" + name.trim(), data == null ? AdvancedGraphDocument.Value.number(0) : data, playerId);
    }

    // Retain the transferred payload so queued updates cannot overwrite each other's values
    public boolean enqueueDisplayLink(com.rieno.gadgetsandgizmos.lib.display.DisplayLinkData.Snapshot snapshot){
        return !shutdownPrepared && snapshot != null && enqueueExternal("display_link:" + snapshot.id(),
                AdvancedGraphDocument.Value.map(snapshot.toTag()), null);
    }

    // Queue the HUD interaction
    public boolean enqueueHudInteraction(String nodeId, String interactionId,
                                         AdvancedGraphDocument.Value val) {
        if (shutdownPrepared || nodeId == null || nodeId.isBlank()
                || interactionId == null || interactionId.isBlank()) {
            return false;
        }
        return eventScheduler.enqueue(event("hud:" + nodeId + ":" + interactionId,
                val == null ? AdvancedGraphDocument.Value.number(0) : val, currentEventPlayerId));
    }

    // Queue one momentary HUD button press and its later release
    public boolean enqueueHudButtonInteraction(String nodeId, String interactionId,
                                               long serverGameTime) {
        if (shutdownPrepared || nodeId == null || nodeId.isBlank()
                || interactionId == null || interactionId.isBlank()) {
            return false;
        }
        String eventId = "hud:" + nodeId + ":" + interactionId;
        return eventScheduler.enqueueAndSchedule(
                event(eventId, AdvancedGraphDocument.Value.bool(true), currentEventPlayerId),
                serverGameTime + 2L,
                event(eventId, AdvancedGraphDocument.Value.bool(false), currentEventPlayerId));
    }

    // Keep a click visible to data evaluation for at least one server tick before releasing it
    public boolean enqueueHudButtonRelease(String nodeId, String interactionId, long serverGameTime){
        if(shutdownPrepared || nodeId == null || nodeId.isBlank()
                || interactionId == null || interactionId.isBlank()) return false;
        return eventScheduler.schedule(serverGameTime + 1L, event(
                "hud:" + nodeId + ":" + interactionId,
                AdvancedGraphDocument.Value.bool(false), currentEventPlayerId));
    }

    // Queue an authoritative HUD toggle operation
    public boolean enqueueHudToggleInteraction(String nodeId, String interactionId) {
        if (shutdownPrepared || nodeId == null || nodeId.isBlank()
                || interactionId == null || interactionId.isBlank()) {
            return false;
        }
        return eventScheduler.enqueue(event(
                "hud_toggle:" + nodeId + ":" + interactionId,
                AdvancedGraphDocument.Value.bool(true), currentEventPlayerId));
    }

    // Check if the set binding is active
    public boolean setBindingActive(String bindingId, boolean active) {
        return setBindingActive(bindingId, active, currentEventPlayerId == null
                ? bindingInteractionPlayer(bindingId, !active) : currentEventPlayerId);
    }
    // Retain pulse ownership until an input releases, including automatic button releases
    public boolean setBindingActive(String bindingId, boolean active, @Nullable UUID playerId){
        if (shutdownPrepared || bindingId == null || bindingId.isBlank()) {
            return false;
        }
        if(playerId != null){
            changedBindingPlayers.put(bindingId, playerId);
            bindingChangeTicks.put(bindingId, gameTime());
        }else{
            changedBindingPlayers.remove(bindingId);
            bindingChangeTicks.remove(bindingId);
        }
        if(active && playerId != null) bindingPlayers.put(bindingId, playerId);
        else bindingPlayers.remove(bindingId);
        Boolean prev = bindingStates.put(bindingId, active);
        if (prev != null && prev == active) {
            return false;
        }
        enqueue("input:" + bindingId + ":" + (active ? "active" : "inactive"), playerId);
        return true;
    }
    // Resolve only the input responsible for a new signal, retaining ownership for release
    public @Nullable UUID bindingInteractionPlayer(String bindingId, boolean releasing){
        Set<UUID> players = new HashSet<>();
        if(controller != null && compiledProgram != null){
            for(NodeInstruction node : compiledProgram.nodes().values()){
                if(!bindingId.equals(node.bindingId())) continue;
                UUID id = controller.graphInputPlayer(node.source());
                if(id != null) players.add(id);
            }
        }
        if(players.size() > 1) return null;
        if(!players.isEmpty()) return players.iterator().next();
        return releasing ? bindingPlayers.get(bindingId) : null;
    }

    // Check if this has pending work
    public boolean hasPendingWork() {
        return graphReadyPending || eventScheduler.hasWork() || !activeCurveSweeps.isEmpty() || luaScripts != null
                || textInputResets.hasRunning() || !soundPlayback.isEmpty();
    }

    // Check if this needs regular tick
    public boolean needsRegularTick(AdvancedGraphDocument graph) {
        return needsRegularTick(graph, true);
    }

    // Widget displays consume their wired HUD inputs; graph views explicitly subscribe to passive ports.
    public void observePresentation(Object observer, boolean attached){
        if(attached && compiledProgram.hasGraphPresentation) compiledProgram.telemetryDemand.subscribe(observer, compiledProgram.passivePortKeys);
        else compiledProgram.telemetryDemand.unsubscribe(observer);
    }

    // Check if this needs regular tick
    public boolean needsRegularTick(
            AdvancedGraphDocument graph,
            boolean samplePassiveOutputs
    ) {
        CompiledProgram program = programFor(graph);
        return program.needsRegularTick(samplePassiveOutputs)
                || !soundPlayback.isEmpty()
                || program.luaNodes.length > 0;
    }

    // Check if this needs simulation tick
    public boolean needsSimulationTick(AdvancedGraphDocument graph) {
        return textInputResets.hasRunning() || programFor(graph).hasAutomaticEventNodes();
    }

    // Check if this needs binding polling
    public boolean needsBindingPolling(AdvancedGraphDocument graph) {
        return !programFor(graph).polledBindings().isEmpty();
    }

    // Get the polled bindings
    public Set<String> polledBindings(AdvancedGraphDocument graph) {
        return programFor(graph).polledBindings();
    }

    // Get the graph owned bindings
    public Set<String> graphOwnedBindings(AdvancedGraphDocument graph) {
        return programFor(graph).graphOwnedBindings();
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get deterministic node and Lua load without sorting diagnostic timing samples
    public long computeLoadNanos(){ return Math.max(lastComputeLoadNanos, loadMeter.averageNanos()); }

    // Idle ticks reduce displayed usage without releasing a blocked graph's capacity requirement
    public void idleComputeTick(){
        if(computeHardwareBlocked) return;
        lastComputeLoadNanos = 0; loadMeter.sample(0);
    }

    // Count saved topology and representative payload sizes once when this graph is compiled
    private void cacheSimulatedWork(AdvancedGraphDocument graph){
        int active = 0, passive = 0;
        long bytes = 0, scripts = 0;
        for(var node : compiledProgram.nodes().values()){
            if(AdvancedGraphCatalog.isNodeDisabled(node.type())) continue;
            if(node.inputTypes().isEmpty() && node.outputTypes().isEmpty()) continue;
            if(node.inputTypes().containsValue("exec") || node.outputTypes().containsValue("exec")) active++;
            else passive++;
            bytes += node.data().getCompound("Defaults").sizeInBytes();
            bytes += node.data().getCompound(AdvancedGraphPortState.OUTPUT_DEFAULTS_TAG).sizeInBytes();
            bytes += node.data().getCompound("PersistentPortValues").sizeInBytes();
            if("createthrusters:lua".equals(node.type())) scripts = com.rieno.gadgetsandgizmos.lib.control.SimulatedComputeProfiler.add(
                    scripts,com.rieno.gadgetsandgizmos.lib.control.SimulatedComputeProfiler.luaComplexity(
                            node.data().getString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE)).loadNanos());
        }
        for(var value : graph.variables().values()) bytes += value.sizeInBytes();
        simulatedWork = com.rieno.gadgetsandgizmos.lib.control.SimulatedComputeProfiler.graphWork(
                active,passive,graph.edges().size(),bytes,scripts,graph.programFingerprint());
    }

    // Stop outputs and Lua sessions once when the graph's load exceeds the available CPU budget
    public boolean checkComputeRequirements(AdvancedGraphDocument graph){
        if(controller != null && controller.computeResourcesDetached()) return false;
        if(controller != null && controller.getLevel() != null && !controller.getLevel().isClientSide){
            programFor(graph);
            var budget = controller.getComputeBudget();
            long load = budget.load(computeLoadNanos());
            if(!budget.cpuAllows(load)){
                if(!computeHardwareBlocked){
                    if(!simulationOnly) controller.resetComputeGraphOutputs();
                    clearForGraphSave(graph);
                    computeHardwareBlocked = true;
                }
                diagnostics.clear();
                diagnostics.add(new AdvancedGraphValidator.Diagnostic("error", "compute_upgrade",
                        com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.shutdown(controller.getComputeModules())
                                ? "Compute cluster thermal shutdown" : "Not enough CPU: " + budget.report().cpuPercent(load) + "% load", ""));
                return false;
            }
            if(computeHardwareBlocked){ diagnostics.clear(); computeHardwareBlocked = false; }
        }
        return true;
    }

    // Update the graph
    public void tick(AdvancedGraphDocument graph) {
        tick(graph, true);
    }

    // Update the graph
    public void tick(AdvancedGraphDocument graph, boolean sampleUnconnectedPassiveOutputs) {
        if(shutdownPrepared || !checkComputeRequirements(graph)) return;
        invalidatePreviewFrame();
        CompiledProgram program = programFor(graph);
        long gameTime = gameTime();
        var sample = graphProfiler;
        if(sample != null){ sample.beginTick(); profilingTick = true; }
        try{
            tickProgram(program, gameTime, sampleUnconnectedPassiveOutputs);
        }finally{
            profilingTick = false;
            drainScriptLoad(sample, program);
            if(sample != null) sample.endTick();
            lastComputeLoadNanos = simulatedWork.sample(gameTime,
                    com.rieno.gadgetsandgizmos.config.CTConfigs.Server.simulatedWorkMultiplier());
            loadMeter.sample(lastComputeLoadNanos);
            if(controller != null && controller.getLevel() != null && !controller.getLevel().isClientSide && controller.getLevel().getServer() != null)
                com.rieno.gadgetsandgizmos.lib.control.ComputeExecution.record(controller.getLevel().getServer(), controller, lastComputeLoadNanos);
        }
    }

    // Drain each Lua session's measured time and show it on its node in the profiler
    private long drainScriptLoad(com.rieno.gadgetsandgizmos.lib.graph.GraphProfiler sample, CompiledProgram program){
        if(luaScripts == null) return 0;
        long[] total = {0};
        luaScripts.drainLoadNanos((id, nanos) -> {
            total[0] += nanos;
            NodeInstruction node = sample == null || program != compiledProgram ? null : program.node(id);
            if(node != null) sample.record(node.index(), nanos);
        });
        return total[0];
    }

    // Keep editor preview sampling outside the compiled execution measurement
    private void tickProgram(CompiledProgram program, long gameTime, boolean sampleUnconnectedPassiveOutputs){
        currentGameTime = gameTime;
        currentDeltaTimeSeconds = updateDeltaTimeSeconds(gameTime);
        tickLuaScripts(program);
        eventScheduler.release(gameTime);
        if (graphReadyPending && eventScheduler.enqueue(event("graph_ready",
                AdvancedGraphDocument.Value.bool(true), null))) {
            graphReadyPending = false;
        }
        for (String nodeId : activeCurveSweeps) {
            enqueue("curve:" + nodeId);
        }
        if (program.hasAutomaticEventNodes()) {
            enqueue("tick");
        }
        int processed = 0;
        Frame executionFrame = eventScheduler.hasImmediate() ? new Frame(program) : null;
        while (eventScheduler.hasImmediate() && processed++ < MAX_EVENTS_PER_TICK) {
            execute(program, eventScheduler.poll(), executionFrame);
        }
        if(localGravityCommandNode != null && !simulationOnly && controller != null){
            var command = program.node(localGravityCommandNode);
            if(command == null || !"local_gravity".equals(command.type())){
                com.rieno.gadgetsandgizmos.lib.physics.SubLevelGravityEmitters.releaseControl(controller, controller.getLevel());
                localGravityCommandNode = null;
            }else if(controller.hasLocalGravityModule() && !com.rieno.gadgetsandgizmos.lib.physics.SubLevelGravityEmitters.renewControl(
                    controller, com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.containing(controller))) localGravityCommandNode = null;
        }
        updateTextInputResets(program);
        pollShipControlCommands(program);
        updateSoundPlayback(program);
        Frame samplingFrame = null;
        if(!program.mouseNodes.isEmpty() && !simulationOnly){
            samplingFrame = new Frame(program);
            updateMouseCapture(program, samplingFrame);
        }
        if(program.cameraNodes.length > 0 && !simulationOnly){
            samplingFrame = new Frame(program);
            updateCameraConfigurations(program, samplingFrame);
        }
        if (sampleUnconnectedPassiveOutputs || !program.telemetryDemand.ports().isEmpty()) {
            if(samplingFrame == null) samplingFrame = new Frame(program);
            updatePassiveOutputs(program, sampleUnconnectedPassiveOutputs, samplingFrame);
        }
        if (program.profilerNodes().length > 0) {
            if (samplingFrame == null) samplingFrame = new Frame(program);
            updateProfilerOutputs(program, samplingFrame);
        }
        if (program.needsHudInputSampling()) {
            if (samplingFrame == null) samplingFrame = new Frame(program);
            updateHudInputs(program, samplingFrame);
        }
        if(!runtimeJournalObserved) return;
        for(String key : program.graph().variables().keySet()){
            publishedVariables.add(key);
            publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.VARIABLE,
                    key, variableValue(program, key), currentGameTime, compiledRevision, currentEventPlayerId);
        }
        publishedVariables.removeIf(key -> {
            if(program.graph().variables().containsKey(key)) return false;
            publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.VARIABLE,
                    key, null, currentGameTime, compiledRevision, currentEventPlayerId);
            return true;
        });
    }

    // Sample controls for execution-started sounds even when nobody is observing the graph
    private void updateSoundPlayback(CompiledProgram program){
        if(simulationOnly || soundPlayback.isEmpty()) return;
        var frame = new Frame(program);
        for(String id : soundPlayback.ids()){
            var node = program.node(id);
            if(node == null || !"play_sound".equals(node.type())){ stopGraphSound(id); continue; }
            var changed = soundPlayback.update(id, soundSettings(frame, node, new int[]{0}));
            if(changed != null) sendGraphSound(id, changed, true);
            else if(controller != null && controller.getLevel() != null && controller.getLevel().getServer() != null)
                audioRouting.send(controller.getLevel().getServer(), controller.wirelessIdentity(), id, node.data(), soundPlayback.settings(id), true);
        }
    }

    private com.rieno.gadgetsandgizmos.lib.graph.GraphSoundPlayback.Settings soundSettings(
            Frame frame, NodeInstruction node, int[] operations){
        return new com.rieno.gadgetsandgizmos.lib.graph.GraphSoundPlayback.Settings(
                frame.value(node, "sound", operations).asString(), frame.value(node, "world", operations).asBoolean(),
                frame.value(node, "x", operations).asNumber(), frame.value(node, "y", operations).asNumber(),
                frame.value(node, "z", operations).asNumber(), (float)frame.value(node, "volume", operations).asNumber(),
                (float)frame.value(node, "pitch", operations).asNumber(), frame.value(node, "loop", operations).asBoolean());
    }

    private final com.rieno.gadgetsandgizmos.lib.sound.GraphAudioRouting audioRouting = new com.rieno.gadgetsandgizmos.lib.sound.GraphAudioRouting();

    private void sendGraphSound(String id, com.rieno.gadgetsandgizmos.lib.graph.GraphSoundPlayback.Settings settings, boolean updateOnly){
        if(controller == null) return;
        var node = compiledProgram == null ? null : compiledProgram.node(id);
        if(node == null) return;
        if(controller.getLevel() != null && controller.getLevel().getServer() != null)
            audioRouting.send(controller.getLevel().getServer(), controller.wirelessIdentity(), id, node.data(), settings, updateOnly);
        if(com.rieno.gadgetsandgizmos.lib.sound.GraphAudioRouting.includesHost(node.data()))
            controller.playGraphSound(id, settings.sound(), settings.world(), settings.x(), settings.y(), settings.z(),
                    settings.volume(), settings.pitch(), settings.loop(), false, updateOnly);
    }

    private void stopGraphSound(String id){
        if(controller != null) audioRouting.stop(controller.wirelessIdentity(), id);
        soundPlayback.stop(id);
        if(!simulationOnly && controller != null)
            controller.playGraphSound(id, "", false, 0, 0, 0, 0, 1, false, true);
    }

    private void stopSoundPlayback(){
        for(String id : soundPlayback.ids()) stopGraphSound(id);
    }

    // Compile the graph
    public void compile(AdvancedGraphDocument graph) {
        if(controller != null) controller.applyScmGraphConfiguration(graph);
        activePreviewRevision = Long.MIN_VALUE;
        if (lifecycleManagedGraph) {
            compiledGraph = null;
        }
        programFor(graph);
    }

    // Retain variables, dropdown selections and opted-in counters for an edited graph
    public void clearForGraphSave(AdvancedGraphDocument graph){
        CompiledProgram next = CompiledProgram.compile(graph, AdvancedGraphFunctions.expandForRuntime(graph));
        Map<String, AdvancedGraphDocument.Value> prevVariables = previewVariables;
        Map<String, AdvancedGraphDocument.Value> retained;
        try{
            previewVariables = graph.variables();
            retained = retainedSaveState(next, runtimeState);
        }finally{
            previewVariables = prevVariables;
        }
        clear();
        runtimeState.putAll(retained);
    }

    // Evaluate replacement inputs without changing the running graph's state or live ports
    private Map<String, AdvancedGraphDocument.Value> retainedSaveState(
            CompiledProgram next, Map<String, AdvancedGraphDocument.Value> values){
        return state.evaluate(new LinkedHashMap<>(values), () -> {
            Set<String> keys = new HashSet<>();
            next.graph().variables().keySet().forEach(variable -> keys.add(variableStateKey(variable)));
            Frame frame = new Frame(next, false);
            int[] operations = frame.resetOperations();
            for(NodeInstruction node : next.nodes().values()){
                if("count".equals(node.type()) && frame.value(node, "remember_count", operations).asBoolean()){
                    keys.add(node.id() + ":value");
                }
            }
            Map<String, AdvancedGraphDocument.Value> retained = new LinkedHashMap<>(GraphSaveState.retain(values, keys::contains,
                    val -> val.copy()));
            for(NodeInstruction node : next.nodes().values()){
                for(var raw : node.data().getList("WidgetElements", Tag.TAG_COMPOUND)){
                    var elm = (CompoundTag)raw;
                    if(!AdvancedHudDropdown.TYPE.equals(elm.getString("Type"))) continue;
                    var selected = dropdownSelection(node, elm.getString("ValuePort"));
                    if(selected != null) retained.put(node.id() + ":hud:" + elm.getString("ValuePort") + ":key", selected);
                }
            }
            return retained;
        });
    }

    // Clear the graph
    public void clear() {
        runtimeObservations.clear();
        observationStructureChanged = false;
        presentationOutputs.clear();
        retainedOutputs.clear();
        computeHardwareBlocked = false;
        stopSoundPlayback();
        if(luaScripts != null){ luaScripts.close(); luaScripts = null; }
        if(!simulationOnly && controller != null && compiledProgram != null){
            for(var node : compiledProgram.shipCommandNodes()){
                if("ship_follow".equals(node.type()) && state.getOrDefault(shipCommandPendingKey(node),
                        AdvancedGraphDocument.Value.bool(false)).asBoolean()) controller.stopShipControlFollowing(node.id());
            }
        }
        simulationReceivers.values().forEach(com.rieno.gadgetsandgizmos.lib.control.WirelessSignalReceiver::close);
        simulationReceivers.clear();
        simulationInputValues.clear();
        simulationBindingValues.clear();
        inactiveDraftStatuses.clear();
        runtimeJournal.clear();
        runtimeJournalObserved = runtimeObservers > 0;
        simulationBindings.clear();
        publishedVariables.clear();
        eventScheduler.clear();
        activeCurveSweeps.clear();
        state.clear();
        interactionOutputs.clear();
        textInputResets.clear();
        bindingStates.clear();
        bindingPlayers.clear();
        changedBindingPlayers.clear();
        bindingChangeTicks.clear();
        bindingSources.clear();
        if (!liveInputs.isEmpty() || !liveOutputs.isEmpty() || !executionPulses.isEmpty()) {
            liveValueRevision++;
        }
        liveInputs.clear();
        liveOutputs.clear();
        inputChanges.reset();
        outputChanges.reset();
        hudSample.invalidate();
        executionPulses.clear();
        diagnostics.clear();
        pendingOutputs = null;
        pendingReset = false;
        graphReadyPending = false;
        currentEventId = "";
        currentGameTime = 0L;
        lastGameTime = Long.MIN_VALUE;
        currentDeltaTimeSeconds = 1.0D / TICKS_PER_SECOND;
        compiledGraph = null;
        compiledProgram = CompiledProgram.empty(new AdvancedGraphDocument());
        if(!simulationOnly && controller != null)
            AdvancedGraphOutputDelta.retainNodes(controller, node -> false);
        resetGraphProfiler();
        previewCompiledGraph = null;
        previewCompiledProgram = null;
        previewVariables = Map.of();
        previewOutputs = Map.of();
        previewPlan = null;
        previewSourceGraph = null;
        simulationPreviewState = null;
        dataDependencies = GraphDataDependencies.empty();
        compiledRevision = -1;
        compiledNodeCount = -1;
        compiledEdgeCount = -1;
        compiledTopologyHash = 0;
        passiveSampleCursor = 0;
        shutdownPrepared = false;
        invalidatePreviewFrame();
    }

    // Get the live value revision
    public long liveValueRevision() {
        return liveValueRevision;
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                       LIFECYCLE / CACHE
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Create the shutdown snapshot
    public CompoundTag createShutdownSnapshot() {
        CompoundTag snapshot = new CompoundTag();
        CompoundTag runtimeState = new CompoundTag();
        this.runtimeState.forEach((key, val) -> runtimeState.put(key, val.toTag()));
        snapshot.put("State", runtimeState);
        CompoundTag bindings = new CompoundTag();
        bindingStates.forEach(bindings::putBoolean);
        snapshot.put("Bindings", bindings);
        snapshot.put("LiveInputs", valueMapTag(liveInputs));
        snapshot.put("LiveOutputs", valueMapTag(liveOutputs));
        CompoundTag submittedOutputs = new CompoundTag();
        interactionOutputs.visit((key, submission) -> {
            CompoundTag entry = new CompoundTag();
            entry.put("Value", submission.value().toTag());
            if(submission.playerId() != null) entry.putUUID("Player", submission.playerId());
            submittedOutputs.put(key, entry);
        });
        snapshot.put("InteractionOutputs", submittedOutputs);
        snapshot.put("TextInputResets", textInputResets.save());
        CompoundTag pulses = new CompoundTag();
        executionPulses.forEach(pulses::putLong);
        snapshot.put("ExecutionPulses", pulses);
        CompoundTag curveSweeps = new CompoundTag();
        activeCurveSweeps.forEach(curve -> curveSweeps.putBoolean(curve, true));
        snapshot.put("ActiveCurveSweeps", curveSweeps);
        ListTag queuedEvents = new ListTag();
        eventScheduler.visitImmediate(evt -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", evt.id());
            entry.put("Data", evt.data().toTag());
            if(evt.triggeringPlayerId() != null) entry.putUUID("Player", evt.triggeringPlayerId());
            entry.put("PlayerValue", evt.playerValue().toTag());
            queuedEvents.add(entry);
        });
        snapshot.put("Events", queuedEvents);
        ListTag scheduledEvents = new ListTag();
        eventScheduler.visitScheduled(scheduledEvent -> {
            RuntimeEvent evt = scheduledEvent.event();
            CompoundTag entry = new CompoundTag();
            entry.putLong("Tick", scheduledEvent.tick());
            entry.putString("Id", evt.id());
            entry.put("Data", evt.data().toTag());
            if(evt.triggeringPlayerId() != null) entry.putUUID("Player", evt.triggeringPlayerId());
            entry.put("PlayerValue", evt.playerValue().toTag());
            scheduledEvents.add(entry);
        });
        snapshot.put("Scheduled", scheduledEvents);
        snapshot.putString("CurrentEvent", currentEventId);
        snapshot.putInt("PassiveCursor", passiveSampleCursor);
        return snapshot;
    }

    // Restore the shutdown snapshot
    public void restoreShutdownSnapshot(CompoundTag snapshot) {
        runtimeObservations.clear();
        presentationOutputs.clear();
        retainedOutputs.clear();
        if (snapshot == null || snapshot.isEmpty()) {
            return;
        }
        shutdownPrepared = false;
        state.clear();
        CompoundTag runtimeState = snapshot.getCompound("State");
        for (String key : runtimeState.getAllKeys()) {
            if (runtimeState.contains(key, Tag.TAG_COMPOUND)) {
                state.put(key, AdvancedGraphDocument.Value.fromTag(
                        runtimeState.getCompound(key)));
            }
        }
        List<Map<String, AdvancedGraphDocument.Value>> legacy = new ArrayList<>();
        CompoundTag players = snapshot.getCompound("PlayerState");
        for(String id : players.getAllKeys()){
            Map<String, AdvancedGraphDocument.Value> values = new LinkedHashMap<>();
            restoreValueMap(players.getCompound(id), values);
            legacy.add(values);
        }
        state.putAll(com.rieno.gadgetsandgizmos.lib.graph.GraphSharedState.mergeLegacy(this.runtimeState, legacy));
        restoreSharedVariables();
        bindingStates.clear();
        CompoundTag bindings = snapshot.getCompound("Bindings");
        for (String key : bindings.getAllKeys()) {
            bindingStates.put(key, bindings.getBoolean(key));
        }
        liveInputs.clear();
        restoreValueMap(snapshot.getCompound("LiveInputs"), liveInputs);
        liveOutputs.clear();
        restoreValueMap(snapshot.getCompound("LiveOutputs"), liveOutputs);
        inputChanges.reset();
        outputChanges.reset();
        hudSample.invalidate();
        interactionOutputs.clear();
        textInputResets.clear();
        textInputResets.load(snapshot.getCompound("TextInputResets"));
        CompoundTag submittedOutputs = snapshot.getCompound("InteractionOutputs");
        for(String key : submittedOutputs.getAllKeys()){
            CompoundTag entry = submittedOutputs.getCompound(key);
            if(!entry.contains("Value", Tag.TAG_COMPOUND)) continue;
            interactionOutputs.submit(key, AdvancedGraphDocument.Value.fromTag(entry.getCompound("Value")),
                    entry.hasUUID("Player") ? entry.getUUID("Player") : null);
        }
        executionPulses.clear();
        CompoundTag pulses = snapshot.getCompound("ExecutionPulses");
        for (String key : pulses.getAllKeys()) {
            executionPulses.put(key, pulses.getLong(key));
        }
        activeCurveSweeps.clear();
        activeCurveSweeps.addAll(snapshot.getCompound("ActiveCurveSweeps").getAllKeys());
        liveValueRevision++;
        eventScheduler.clear();
        ListTag queuedEvents = snapshot.getList("Events", Tag.TAG_COMPOUND);
        for (int idx = 0; idx < queuedEvents.size(); idx++) {
            CompoundTag entry = queuedEvents.getCompound(idx);
            eventScheduler.enqueue(restoredEvent(entry));
        }
        ListTag scheduledEvents = snapshot.getList("Scheduled", Tag.TAG_COMPOUND);
        for (int idx = 0; idx < scheduledEvents.size(); idx++) {
            CompoundTag entry = scheduledEvents.getCompound(idx);
            AdvancedGraphDocument.Value data = entry.contains("Data", Tag.TAG_COMPOUND)
                    ? AdvancedGraphDocument.Value.fromTag(entry.getCompound("Data"))
                    : AdvancedGraphDocument.Value.number(0);
            eventScheduler.schedule(entry.getLong("Tick"),
                    restoredEvent(entry));
        }
        currentEventId = snapshot.getString("CurrentEvent");
        passiveSampleCursor = Math.max(0, snapshot.getInt("PassiveCursor"));
        graphReadyPending = compiledProgram != null && compiledProgram.graphReadyNodes().length > 0;
    }

    // Get the value map tag
    private static CompoundTag valueMapTag(
            Map<String, AdvancedGraphDocument.Value> values
    ) {
        CompoundTag res = new CompoundTag();
        values.forEach((key, val) -> res.put(key, val.toTag()));
        return res;
    }

    // Restore the value map
    private static void restoreValueMap(
            CompoundTag src,
            Map<String, AdvancedGraphDocument.Value> destination
    ) {
        for (String key : src.getAllKeys()) {
            if (src.contains(key, Tag.TAG_COMPOUND)) {
                destination.put(key, AdvancedGraphDocument.Value.fromTag(
                        src.getCompound(key)));
            }
        }
    }

    // Prepare the server shutdown
    public void prepareForServerShutdown() {
        stopSoundPlayback();
        if(luaScripts != null){ luaScripts.close(); luaScripts = null; }
        shutdownPrepared = true;
        eventScheduler.clear();
        activeCurveSweeps.clear();
        pendingOutputs = null;
        pendingReset = false;
        invalidatePreviewFrame();
    }

    // Get the diagnostics
    public List<AdvancedGraphValidator.Diagnostic> diagnostics() {
        return List.copyOf(diagnostics);
    }

    // Get the preview input
    public AdvancedGraphDocument.Value previewInput(AdvancedGraphDocument graph, AdvancedGraphDocument.Node node, String port) {
        if (graph == null || node == null || port == null) {
            return AdvancedGraphDocument.Value.number(0);
        }
        CompiledProgram program = programForPreview(graph);
        NodeInstruction instruction = program.node(node.id());
        if (instruction == null) {
            return AdvancedGraphDocument.Value.number(0);
        }
        try {
            return previewFrameFor(program).value(instruction, port, new int[]{0});
        } catch (RuntimeException ignored) {
            return AdvancedGraphDocument.Value.number(0);
        }
    }

    // Get the preview output
    public AdvancedGraphDocument.Value previewOutput(AdvancedGraphDocument graph, AdvancedGraphDocument.Node node, String port) {
        if (graph == null || node == null || port == null) {
            return AdvancedGraphDocument.Value.number(0);
        }
        CompiledProgram program = programForPreview(graph);
        NodeInstruction instruction = program.node(node.id());
        if (instruction == null) {
            return AdvancedGraphDocument.Value.number(0);
        }
        try {
            return previewFrameFor(program).output(instruction, port, new int[]{0});
        } catch (RuntimeException ignored) {
            return AdvancedGraphDocument.Value.number(0);
        }
    }

    // Get the preview function input
    public AdvancedGraphDocument.Value previewFunctionInput(
            AdvancedGraphDocument graph, String functionId,
            AdvancedGraphDocument.Node node, String port) {
        return previewFunctionPort(graph, functionId, node, port, false);
    }

    // Get the preview function output
    public AdvancedGraphDocument.Value previewFunctionOutput(
            AdvancedGraphDocument graph, String functionId,
            AdvancedGraphDocument.Node node, String port) {
        return previewFunctionPort(graph, functionId, node, port, true);
    }

    // Get the preview function port
    private AdvancedGraphDocument.Value previewFunctionPort(
            AdvancedGraphDocument graph, String functionId,
            AdvancedGraphDocument.Node node, String port, boolean output) {
        if (graph == null || functionId == null || functionId.isBlank()
                || node == null || port == null) {
            return AdvancedGraphDocument.Value.number(0);
        }
        CompiledProgram program = programForPreview(graph);
        Frame frame = previewFrameFor(program);
        try {
            NodeInstruction instruction = program.functionNode(functionId, node.id());
            if (instruction != null) {
                return output ? frame.output(instruction, port, new int[]{0})
                        : frame.value(instruction, port, new int[]{0});
            }
            NodeInstruction call = program.functionCall(functionId);
            if (call != null && output && AdvancedGraphFunctions.INPUT_TYPE.equals(node.type())) {
                String type = AdvancedGraphCatalog.outputs(node).get(port);
                String internalPort = "exec".equals(type)
                        ? AdvancedGraphFunctions.entryPort(port)
                        : AdvancedGraphFunctions.argumentPort(port);
                return frame.output(call, internalPort, new int[]{0});
            }
            if (call != null && !output && AdvancedGraphFunctions.OUTPUT_TYPE.equals(node.type())) {
                return frame.value(call, AdvancedGraphFunctions.returnPort(port), new int[]{0});
            }
            CompiledProgram localProgram = functionProgramForPreview(graph, functionId);
            NodeInstruction localInstruction = localProgram.node(node.id());
            if (localInstruction != null) {
                return output
                        ? functionPreviewFrame.output(localInstruction, port, new int[]{0})
                        : functionPreviewFrame.value(localInstruction, port, new int[]{0});
            }
        } catch (RuntimeException ignored) {
            return AdvancedGraphDocument.Value.number(0);
        }
        return AdvancedGraphDocument.Value.number(0);
    }

    // Begin the preview sample
    public void beginPreviewSample(AdvancedGraphDocument graph) {
        if(lifecycleManagedGraph && graph != null && graph == compiledGraph
                && compiledRevision == graph.revision()
                && compiledNodeCount == graph.nodes().size() && compiledEdgeCount == graph.edges().size()){
            if(previewPlan == null || previewSourceGraph != graph || activePreviewRevision != compiledRevision){
                beginPreviewSample(graph, graph, Map.of(), Map.of());
                activePreviewRevision = compiledRevision;
            }else{
                previewVariables = Map.of();
                previewOutputs = Map.of();
                resetPreviewSample(graph);
            }
            return;
        }
        if(compiledGraph != null && graph != null){
            beginPreviewSample(graph, compiledGraph, Map.of(), Map.of());
            return;
        }
        previewVariables = Map.of();
        previewOutputs = Map.of();
        previewPlan = null;
        previewSourceGraph = null;
        resetPreviewSample(graph);
    }

    // Seed editor evaluation with complete server values while invalidating changed data and execution paths
    public void beginPreviewSample(AdvancedGraphDocument graph, AdvancedGraphDocument source,
                                   Map<String, AdvancedGraphDocument.Value> variables,
                                   Map<String, AdvancedGraphDocument.Value> outputs){
        activePreviewRevision = Long.MIN_VALUE;
        int sourceFingerprint = source.programFingerprint();
        int fingerprint = graph.programFingerprint();
        if(previewPlan == null || previewSourceGraph != source
                || previewSourceFingerprint != sourceFingerprint || previewPlanFingerprint != fingerprint){
            previewPlan = GraphPreviewPlan.compile(AdvancedGraphFunctions.expandForRuntime(source),
                    AdvancedGraphFunctions.expandForRuntime(graph), GraphRuntime::samePreviewNode);
            if(simulationPreviewState != null){
                List<String> changed = AdvancedGraphFunctions.expandForRuntime(graph).nodes().stream()
                        .filter(node -> !previewPlan.unchanged(node.id())).map(node -> node.id() + ":").toList();
                simulationPreviewState.keySet().removeIf(key -> changed.stream().anyMatch(key::startsWith));
            }
            previewSourceGraph = source;
            previewSourceFingerprint = sourceFingerprint;
            previewPlanFingerprint = fingerprint;
        }
        previewVariables = Map.copyOf(variables);
        previewOutputs = Map.copyOf(outputs);
        resetPreviewSample(graph);
    }

    private void resetPreviewSample(AdvancedGraphDocument graph){
        functionPreviewFrame = null;
        previewFrameProgram = null;
        CompiledProgram program = programForPreview(graph);
        previewFrame = new Frame(program, false);
        previewFrameProgram = program;
    }

    // Get the live input
    public AdvancedGraphDocument.Value liveInput(String nodeId, String port) {
        return liveInputs.get(nodeId + ":" + port);
    }

    // Get the live output
    public AdvancedGraphDocument.Value liveOutput(String nodeId, String port) {
        return liveOutputs.get(nodeId + ":" + port);
    }

    // Get the execution pulse
    public long executionPulse(String edgeKey) {
        return executionPulses.getOrDefault(edgeKey, Long.MIN_VALUE);
    }

    // Get the live inputs
    public Map<String, AdvancedGraphDocument.Value> liveInputs() {
        return inputSnapshot.get(this, inputChanges.revision(), () -> Map.copyOf(liveInputs));
    }

    // Borrow live inputs while publishing presentation changes on the owning thread
    public Map<String, AdvancedGraphDocument.Value> liveInputsView(){ return liveInputView; }

    // Borrow live outputs while publishing presentation changes on the owning thread
    public Map<String, AdvancedGraphDocument.Value> liveOutputsView(){ return liveOutputView; }

    // Read input changes without consuming another presentation's history
    public com.rieno.gadgetsandgizmos.lib.util.ValueChangeJournal.Changes<String> inputChangesSince(long revision){
        return inputChanges.changesSince(revision);
    }

    // Read output changes without consuming another presentation's history
    public com.rieno.gadgetsandgizmos.lib.util.ValueChangeJournal.Changes<String> outputChangesSince(long revision){
        return outputChanges.changesSince(revision);
    }

    // Identify output ports whose submitted UI values must survive preview sampling
    public boolean isInteractiveOutput(String key){
        if(key == null) return false;
        boolean dropdown = key.endsWith(DROPDOWN_SELECTION_SUFFIX);
        if(dropdown) key = key.substring(0, key.length() - DROPDOWN_SELECTION_SUFFIX.length());
        int separator = key.lastIndexOf(':');
        if(separator < 0) return false;
        NodeInstruction node = compiledProgram.node(key.substring(0, separator));
        if(dropdown){
            if(node == null || !List.of("advanced_hud_element", "acc_display_widget", "acc_hologram_widget").contains(node.type())) return false;
            String port = key.substring(separator + 1);
            return node.outputTypes().containsKey(port) && com.rieno.gadgetsandgizmos.lib.graph.HudInteractionPorts.isValueType(node.data(), port, AdvancedHudDropdown.TYPE);
        }
        if(node != null && com.rieno.gadgetsandgizmos.lib.graph.GraphWidgetValue.isGeneratedOutput(
                node.outputTypes(), key.substring(separator + 1))) return false;
        return node != null && ((AdvancedGraphCatalog.isPlayerInputType(node.type())
                && "player".equals(node.outputTypes().get(key.substring(separator + 1)))) || "advanced_hud_element".equals(node.type())
                || "acc_display_widget".equals(node.type()) || "acc_hologram_widget".equals(node.type())
                || "watch_chat".equals(node.type()))
                && node.outputTypes().containsKey(key.substring(separator + 1))
                && !"exec".equals(node.outputTypes().get(key.substring(separator + 1)));
    }

    // Identify execution-owned outputs that observer snapshots must preserve
    public boolean isRetainedOutput(String key){
        if(key == null) return false;
        int separator = key.lastIndexOf(':');
        if(separator < 0) return false;
        NodeInstruction node = compiledProgram.node(key.substring(0, separator));
        return node != null && retainedPreviewOutput(node, key.substring(separator + 1));
    }

    // Get the live outputs
    public Map<String, AdvancedGraphDocument.Value> liveOutputs() {
        return outputSnapshot.get(this, outputChanges.revision(), () -> Map.copyOf(liveOutputs));
    }

    // Export shared variables without adopting the observer as an interaction actor
    public Map<String, AdvancedGraphDocument.Value> previewVariables(UUID playerId){
        Map<String, AdvancedGraphDocument.Value> values = new LinkedHashMap<>();
        for(String key : compiledProgram.graph().variables().keySet()){
            AdvancedGraphDocument.Value val = variableValue(compiledProgram, key);
            values.put(key, val.copy());
        }
        return Map.copyOf(values);
    }
    // Borrow presentation definitions directly from the compiled runtime
    public List<AdvancedGraphDocument.Node> presentationNodes(){
        return presentationNodes.get(compiledProgram, 0,
                () -> java.util.Arrays.stream(compiledProgram.hudNodes()).map(NodeInstruction::source).toList());
    }

    // Publish HUD definitions as event metadata without draft graphs, functions or wires
    public CompoundTag hudPresentationLayout(){
        return hudLayout.get(compiledProgram, 0, () -> {
            var elements = presentationNodes().stream()
                    .filter(node -> "hud_element".equals(node.type()) || "advanced_hud_element".equals(node.type())
                            || "acc_hologram_widget".equals(node.type()))
                    .map(node -> new com.rieno.gadgetsandgizmos.lib.display.PresentationLayout.Element(
                            node.id(), node.type(), node.label(), node.data())).toList();
            CompoundTag layout = com.rieno.gadgetsandgizmos.lib.display.PresentationLayout.write(elements);
            layout.putUUID("Generation", UUID.randomUUID());
            layout.putBoolean("Profiler", compiledProgram.profilerNodes().length > 0);
            return layout;
        });
    }

    // Observe shared HUD values without changing execution state or interaction ownership
    public PlayerHudValues playerHudValues(UUID playerId){
        return hudSample.get(new HudSampleKey(compiledProgram, liveValueRevision), gameTime(), this::sampleHudValues);
    }

    // Evaluate shared HUD ports without copying unrelated graph values
    private PlayerHudValues sampleHudValues(){
        Map<String, AdvancedGraphDocument.Value> inputs = new LinkedHashMap<>();
        Map<String, AdvancedGraphDocument.Value> outputs = new LinkedHashMap<>();
        Frame frame = new Frame(compiledProgram, false);
        int[] operations = frame.resetOperations();
        for(NodeInstruction node : compiledProgram.hudNodes()){
            if(!"hud_element".equals(node.type()) && !"advanced_hud_element".equals(node.type())
                    && !"acc_hologram_widget".equals(node.type())) continue;
            try{
                for(String port : node.inputPorts()) inputs.put(node.portKey(port), frame.value(node, port, operations));
                for(var entry : node.outputTypes().entrySet()){
                    if(!"exec".equals(entry.getValue())) outputs.put(node.portKey(entry.getKey()), frame.output(node, entry.getKey(), operations));
                }
            }catch(RuntimeException err){
                String msg = "HUD sample failed: " + err.getMessage();
                if(diagnostics.stream().noneMatch(diag -> node.id().equals(diag.nodeId()) && msg.equals(diag.message()))){
                    diagnostics.add(new AdvancedGraphValidator.Diagnostic("warning", "hud_sample", msg, node.id()));
                }
            }
        }
        return new PlayerHudValues(Map.copyOf(inputs), Map.copyOf(outputs));
    }
    // Invalidate shared sampling when topology or authoritative runtime values change
    private record HudSampleKey(CompiledProgram program, long revision){}
    public record PlayerHudValues(Map<String, AdvancedGraphDocument.Value> inputs,
                                  Map<String, AdvancedGraphDocument.Value> outputs){}

    // Get the execution pulses
    public Map<String, Long> executionPulses() {
        return Map.copyOf(executionPulses);
    }

    // Get the execution edge key
    public static String executionEdgeKey(AdvancedGraphDocument.Edge edge) {
        return edge.fromNode() + ":" + edge.fromPort()
                + ">" + edge.toNode() + ":" + edge.toPort();
    }

    // Get the split list outputs
    public static Map<String, String> splitListOutputTypesFor(AdvancedGraphDocument.Value val){
        Map<String, String> types = new LinkedHashMap<>();
        splitListEntries(val).forEach((key, entry) -> types.put(key, entry.type()));
        return com.rieno.gadgetsandgizmos.lib.graph.GraphPortOrder.copy(types);
    }

    public static CompoundTag splitListOutputsFor(AdvancedGraphDocument.Value val) {
        CompoundTag outputs = new CompoundTag();
        splitListOutputTypesFor(val).forEach(outputs::putString);
        return outputs;
    }

    // Put the live input
    private boolean putLiveInput(String key, AdvancedGraphDocument.Value val) {
        AdvancedGraphDocument.Value prev = liveInputs.put(key, val);
        for(var observation : runtimeObservations.values()) observation.produced("I" + key);
        if (Objects.equals(prev, val)) {
            return false;
        }
        inputChanges.record(key);
        for(var observation : runtimeObservations.values()) observation.changed("I" + key);
        publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.INPUT,
                key, val, currentGameTime, compiledRevision, currentEventPlayerId);
        liveValueRevision++;
        return true;
    }

    // Put the live output
    private boolean putLiveOutput(String key, AdvancedGraphDocument.Value val) {
        AdvancedGraphDocument.Value prev = liveOutputs.put(key, val);
        for(var observation : runtimeObservations.values()) observation.produced("O" + key);
        if (Objects.equals(prev, val)) {
            return false;
        }
        outputChanges.record(key);
        for(var observation : runtimeObservations.values()) observation.changed("O" + key);
        publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.OUTPUT,
                key, val, currentGameTime, compiledRevision, currentEventPlayerId);
        liveValueRevision++;
        return true;
    }

    // Put the execution pulse
    private void putExecutionPulse(String key, long tick) {
        if(runtimeJournalObserved) runtimeJournal.pulse(key, tick, compiledRevision, currentEventPlayerId);
        Long prev = executionPulses.put(key, tick);
        if (prev == null || prev != tick) {
            liveValueRevision++;
        }
    }

    // Get the program
    private CompiledProgram programFor(AdvancedGraphDocument graph) {
        if (graph == null) {
            graph = new AdvancedGraphDocument();
        }
        if(!lifecycleManagedGraph || compiledGraph != graph || compiledRevision != graph.revision()) AdvancedLuaFunctions.synchronize(graph);
        int topologyHash = lifecycleManagedGraph ? 0 : graph.programFingerprint();
        if (compiledGraph == graph
                && compiledRevision == graph.revision()
                && compiledNodeCount == graph.nodes().size()
                && compiledEdgeCount == graph.edges().size()
                && (lifecycleManagedGraph || compiledTopologyHash == topologyHash)) {
            return compiledProgram;
        }
        compiledGraph = graph;
        compiledRevision = graph.revision();
        compiledNodeCount = graph.nodes().size();
        compiledEdgeCount = graph.edges().size();
        compiledTopologyHash = topologyHash;
        invalidatePreviewFrame();
        AdvancedGraphDocument expanded = AdvancedGraphFunctions.expandForRuntime(graph);
        compiledProgram = CompiledProgram.compile(graph, expanded);
        if(!simulationOnly && controller != null)
            AdvancedGraphOutputDelta.retainNodes(controller, this::currentTargetOutput);
        runtimeObservations.clear();
        presentationOutputs.clear();
        retainedOutputs.clear();
        for(String id : soundPlayback.ids()){
            var node = compiledProgram.node(id);
            if(node == null || !"play_sound".equals(node.type())) stopGraphSound(id);
        }
        cacheSimulatedWork(expanded);
        resetGraphProfiler();
        // Measure a changed graph again; recompiling the same graph keeps a blocked load until the budget grows
        if(loadGraph != graph || loadRevision != graph.revision()){
            loadGraph = graph;
            loadRevision = graph.revision();
            loadMeter.reset();
            lastComputeLoadNanos = 0;
            computeHardwareBlocked = false;
        }
        restoreSharedVariables();
        reconcileBindingSources();
        bindingPlayers.keySet().retainAll(compiledProgram.polledBindings());
        changedBindingPlayers.keySet().retainAll(compiledProgram.polledBindings());
        bindingChangeTicks.keySet().retainAll(compiledProgram.polledBindings());
        graphReadyPending = compiledProgram.graphReadyNodes().length > 0;
        passiveSampleCursor = 0;
        reconcileLivePorts(compiledProgram);
        dataDependencies = GraphDataDependencies.compile(expanded, edge -> {
            NodeInstruction source = compiledProgram.node(edge.fromNode());
            return source != null && !"exec".equals(source.outputTypes().get(edge.fromPort()));
        });
        seedPersistentPortState(compiledProgram);
        reconcileInteractionOutputs();
        publishDraftStatuses();
        return compiledProgram;
    }

    // Retain release ownership across role changes, clearing it when the physical input changes
    private void reconcileBindingSources(){
        Map<String, Set<String>> next = new LinkedHashMap<>();
        for(NodeInstruction node : compiledProgram.nodes().values()){
            String binding = node.bindingId();
            if(binding == null || binding.isBlank()) continue;
            CompoundTag data = node.source().data();
            String face = data.getCompound("Defaults").getCompound("face").getCompound("Payload").getString("Value");
            if(face.isBlank()) face = data.getString("Face");
            var target = com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryNode.fromTag(data.getCompound("TargetData"));
            String source = target == null ? node.type() + ":" + face
                    : target.subLevelId() + ":" + target.blockPos() + ":" + face;
            next.computeIfAbsent(binding, ignored -> new HashSet<>()).add(source);
        }
        next.forEach((binding, sources) -> {
            Set<String> prev = bindingSources.get(binding);
            if(prev == null || prev.equals(sources)) return;
            bindingPlayers.remove(binding);
            changedBindingPlayers.remove(binding);
            bindingChangeTicks.remove(binding);
        });
        bindingSources.clear();
        bindingSources.putAll(next);
    }

    // Stop publishing values from nodes and ports removed from the compiled graph
    private void reconcileLivePorts(CompiledProgram program){
        Set<String> inputs = new HashSet<>();
        Set<String> outputs = new HashSet<>();
        for(NodeInstruction node : program.nodes().values()){
            node.inputTypes().keySet().forEach(port -> inputs.add(node.id() + ":" + port));
            node.outputTypes().keySet().forEach(port -> outputs.add(node.id() + ":" + port));
        }
        boolean changed = liveInputs.keySet().removeIf(key -> {
            if(inputs.contains(key)) return false;
            inputChanges.record(key);
            publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.INPUT,
                    key, null, currentGameTime, compiledRevision, currentEventPlayerId);
            return true;
        });
        changed |= liveOutputs.keySet().removeIf(key -> {
            if(outputs.contains(key)) return false;
            outputChanges.record(key);
            publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.OUTPUT,
                    key, null, currentGameTime, compiledRevision, currentEventPlayerId);
            return true;
        });
        if(changed) liveValueRevision++;
    }

    // Restore older retained outputs and discard submissions from removed ports
    private void reconcileInteractionOutputs(){
        interactionOutputs.retainKeys(this::isInteractiveOutput);
        liveOutputs.forEach((key, val) -> {
            if(isInteractiveOutput(key) && interactionOutputs.submission(key) == null){
                interactionOutputs.submit(key, val, null);
            }
        });
    }

    // Seed the persistent port state
    private void seedPersistentPortState(CompiledProgram program) {
        for (NodeInstruction node : program.nodes().values()) {
            if("createthrusters:lua".equals(node.type())) continue;
            for (String port : node.inputTypes().keySet()) {
                AdvancedGraphDocument.Value val =
                        AdvancedGraphPortState.persistentValue(node.source(), port, false);
                String key = node.id() + ":" + port;
                if (val != null && !liveInputs.containsKey(key)) {
                    putLiveInput(key, val);
                }
            }
            for (String port : node.outputTypes().keySet()) {
                AdvancedGraphDocument.Value val =
                        AdvancedGraphPortState.persistentValue(node.source(), port, true);
                if (val != null) {
                    String stateKey = isInteractiveOutput(node.portKey(port)) && !"watch_chat".equals(node.type())
                            ? node.id() + ":hud:" + port : node.id() + ":" + port;
                    state.putIfAbsent(stateKey, val);
                    String key = node.id() + ":" + port;
                    if (!liveOutputs.containsKey(key)) {
                        putLiveOutput(key, val);
                    }
                }
            }
        }
    }

    // Discard compiled editor values after an authored value changes
    public void invalidatePreview(){
        invalidatePreviewFrame();
        functionPreviewFrame = null;
    }

    // Get the preview frame
    private Frame previewFrameFor(CompiledProgram program) {
        if (previewFrame == null || previewFrameProgram != program) {
            previewFrame = new Frame(program, false);
            previewFrameProgram = program;
        }
        return previewFrame;
    }

    // Get the program for preview
    private CompiledProgram programForPreview(AdvancedGraphDocument graph) {
        if(graph == null) return CompiledProgram.empty(new AdvancedGraphDocument());
        if(previewFrameProgram != null && previewFrameProgram.graph() == graph) return previewFrameProgram;
        if(graph == compiledGraph) return compiledProgram;
        int fingerprint = graph.programFingerprint();
        if(previewCompiledProgram == null || previewCompiledGraph != graph
                || previewCompiledFingerprint != fingerprint){
            previewCompiledGraph = graph;
            previewCompiledFingerprint = fingerprint;
            previewCompiledProgram = CompiledProgram.compile(graph, AdvancedGraphFunctions.expandForRuntime(graph));
        }
        return previewCompiledProgram;
    }

    // Get the function program for preview
    private CompiledProgram functionProgramForPreview(
            AdvancedGraphDocument graph, String functionId) {
        int fingerprint = graph.programFingerprint();
        if (functionPreviewProgram != null && functionPreviewSource == graph
                && functionPreviewId.equals(functionId)
                && functionPreviewFingerprint == fingerprint) {
            if(functionPreviewFrame == null) functionPreviewFrame = new Frame(functionPreviewProgram, false);
            return functionPreviewProgram;
        }
        AdvancedGraphDocument scoped = functionPreviewScope(graph, graph.function(functionId));
        functionPreviewSource = graph;
        functionPreviewId = functionId;
        functionPreviewFingerprint = fingerprint;
        functionPreviewProgram = CompiledProgram.compile(
                graph, AdvancedGraphFunctions.expandForRuntime(scoped));
        functionPreviewFrame = new Frame(functionPreviewProgram, false);
        return functionPreviewProgram;
    }

    private static AdvancedGraphDocument functionPreviewScope(AdvancedGraphDocument graph, AdvancedGraphDocument.FunctionGraph function){
        var scoped = new AdvancedGraphDocument();
        scoped.setRevision(graph.revision());
        scoped.variables().putAll(graph.variables());
        scoped.functions().addAll(graph.functions());
        scoped.luaFunctions().addAll(graph.luaFunctions());
        scoped.scmActionFunctions().putAll(graph.scmActionFunctions());
        if(function != null){ scoped.nodes().addAll(function.nodes()); scoped.edges().addAll(function.edges()); }
        return scoped;
    }

    // Invalidate the preview frame
    private void invalidatePreviewFrame() {
        previewFrame = null;
        previewFrameProgram = null;
        functionPreviewSource = null;
        functionPreviewId = "";
        functionPreviewFingerprint = 0;
        functionPreviewProgram = null;
        functionPreviewFrame = null;
    }

    // Clear timed text submissions as data changes without following their execution ports
    private void updateTextInputResets(CompiledProgram program){
        if(textInputResets.isEmpty()) return;
        if(program.hudNodes().length == 0){ textInputResets.clear(); return; }
        Frame frame = new Frame(program);
        int[] operations = frame.resetOperations();
        for(NodeInstruction node : program.hudNodes()){
            for(Tag raw : node.data().getList("WidgetElements", Tag.TAG_COMPOUND)){
                CompoundTag elm = (CompoundTag)raw;
                if(!"text_input".equals(elm.getString("Type"))) continue;
                String port = elm.getString("ValuePort");
                if(port.isBlank()) continue;
                boolean reset = AdvancedHudElementBinding.bool(elm, "Reset", elm.getBoolean("Reset"),
                        key -> frame.value(node, key, operations));
                double seconds = AdvancedHudElementBinding.number(elm, "ResetTime",
                        elm.contains("ResetTime") ? elm.getDouble("ResetTime") : 1,
                        key -> frame.value(node, key, operations));
                if(!textInputResets.update(node.portKey(port), reset, seconds, gameTime())) continue;
                AdvancedGraphDocument.Value unset = new AdvancedGraphDocument.Value("any", new CompoundTag());
                state.put(node.id() + ":hud:" + port, unset);
                interactionOutputs.submit(node.portKey(port), unset, null);
                frame.seedStateOutput(node, port, unset);
            }
        }
        textInputResets.retainKeys(this::isInteractiveOutput);
    }

    // Update the HUD inputs
    private void updateHudInputs(CompiledProgram program, Frame frame) {
        int[] operations = frame.resetOperations();
        boolean sampleStaticInputs = program.beginHudInputSample();
        for (NodeInstruction node : program.hudNodes()) {
            try {
                String[] ports = sampleStaticInputs
                        ? node.inputPorts() : node.connectedInputPorts();
                for (String port : ports) {
                    frame.value(node, port, operations);
                }
            } catch (RuntimeException err) {
                diagnostics.add(new AdvancedGraphValidator.Diagnostic("warning", node.id(),
                        "Could not update HUD element inputs: " + err.getMessage(), ""));
            }
        }
    }

    // Update the profiler outputs
    private void updateProfilerOutputs(CompiledProgram program, Frame frame) {
        int[] operations = frame.resetOperations();
        for (NodeInstruction node : program.profilerNodes()) {
            try {
                frame.output(node, "value", operations);
            } catch (RuntimeException err) {
                diagnostics.add(new AdvancedGraphValidator.Diagnostic("warning", "profiler_output",
                        "Could not update profiler output: " + err.getMessage(), node.id()));
            }
        }
    }

    // Apply camera controls independently of output sampling and graph observers
    private void updateCameraConfigurations(CompiledProgram program, Frame frame){
        int[] operations = frame.resetOperations();
        for(NodeInstruction node : program.cameraNodes){
            try{
                CameraGraphNodes.configure(controller, node.source(),
                        port -> frame.value(node, port, operations), simulationOnly);
            }catch(RuntimeException err){
                diagnostics.add(new AdvancedGraphValidator.Diagnostic("warning", "camera_configuration",
                        "Could not update camera controls: " + err.getMessage(), node.id()));
            }
        }
    }

    // Update the passive outputs
    private void updatePassiveOutputs(
            CompiledProgram program, boolean sampleUnconnectedOutputs, Frame frame
    ) {
        int[] operations = frame.resetOperations();
        NodeInstruction[] passiveNodes = program.passiveNodes();
        if (passiveNodes.length == 0) {
            passiveSampleCursor = 0;
            return;
        }
        int sampleCount = Math.min(MAX_PASSIVE_NODES_PER_TICK,
                Math.max(1, (passiveNodes.length + PASSIVE_SAMPLE_SPREAD_TICKS - 1)
                        / PASSIVE_SAMPLE_SPREAD_TICKS));
        int start = Math.floorMod(passiveSampleCursor, passiveNodes.length);
        passiveSampleCursor = (start + sampleCount) % passiveNodes.length;
        for (int offset = 0; offset < sampleCount; offset++) {
            int idx = (start + offset) % passiveNodes.length;
            NodeInstruction node = passiveNodes[idx];
            if ("variable_get".equals(node.type())) {
                if (sampleUnconnectedOutputs || program.telemetryDemand.requested(node.portKey("value"))) {
                    putLiveOutput(node.id() + ":value",
                            variableValue(program, node.variable()));
                }
                continue;
            }
            for (Map.Entry<String, String> output : node.outputTypes().entrySet()) {
                if ("exec".equals(output.getValue())) {
                    continue;
                }
                if (!sampleUnconnectedOutputs && !program.telemetryDemand.requested(node.portKey(output.getKey()))) {
                    continue;
                }
                try {
                    frame.output(node, output.getKey(), operations);
                } catch (RuntimeException err) {
                    diagnostics.add(new AdvancedGraphValidator.Diagnostic("warning", "tracker_output",
                            "Could not update tracking output: " + err.getMessage(), node.id()));
                }
            }
        }
    }

    // Poll the ship control commands
    private void pollShipControlCommands(CompiledProgram program) {
        if (simulationOnly || controller == null || program.shipCommandNodes().length == 0) {
            return;
        }
        Frame frame = new Frame(program);
        int[] operations = frame.resetOperations();
        pendingOutputs = null;
        pendingReset = false;
        try {
            for (NodeInstruction node : program.shipCommandNodes()) {

                if ("ship_initialize".equals(node.type())) {
                    for (String port : List.of("progress", "progress_percent")) {
                        AdvancedGraphDocument.Value val =
                                controller.getShipControlGraphCommandValue(node.id(), node.type(), port);
                        frame.seedOutput(node, port, val);
                    }
                }

                String pendingKey = shipCommandPendingKey(node);
                String successKey = shipCommandSuccessKey(node);
                boolean pending = state.getOrDefault(
                        pendingKey, AdvancedGraphDocument.Value.bool(false)).asBoolean();
                boolean succeeded = state.getOrDefault(
                        successKey, AdvancedGraphDocument.Value.bool(false)).asBoolean();
                if(pending && "ship_follow".equals(node.type())
                        && controller.isShipControlGraphCommandPending(node.id(), node.type())){
                    boolean refreshed = executeShipControlCommand(frame, node, operations,
                            com.rieno.gadgetsandgizmos.lib.graph.CommandSubmission.REFRESH);
                    state.put(successKey, AdvancedGraphDocument.Value.bool(refreshed));
                    frame.seedOutput(node, "success", AdvancedGraphDocument.Value.bool(refreshed));
                    continue;
                }
                if (pending && controller.isShipControlGraphCommandComplete(node.id(), node.type())) {
                    state.put(pendingKey, AdvancedGraphDocument.Value.bool(false));
                    state.put(successKey, AdvancedGraphDocument.Value.bool(true));
                    frame.seedOutput(node, "success", AdvancedGraphDocument.Value.bool(true));
                    if (!succeeded && node.hasExecOutput("complete")) {
                        followExec(frame, node, "complete", operations);
                    }
                } else if (pending
                        && !controller.isShipControlGraphCommandPending(node.id(), node.type())) {
                    state.put(pendingKey, AdvancedGraphDocument.Value.bool(false));
                    state.put(successKey, AdvancedGraphDocument.Value.bool(false));
                    frame.seedOutput(node, "success", AdvancedGraphDocument.Value.bool(false));
                } else {
                    frame.seedOutput(node, "success", AdvancedGraphDocument.Value.bool(succeeded));
                }
            }
            if (pendingReset || hasPendingOutputs()) {
                commitBindingOutputs();
                AdvancedGraphOutputDelta.invalidateSamples(controller);
            }
        } catch (RuntimeException err) {
            diagnostics.add(new AdvancedGraphValidator.Diagnostic(
                    "error", "ship_control_poll", err.getMessage(), ""));
        } finally {
            pendingOutputs = null;
            pendingReset = false;
        }
    }

    // Queue the binding output
    private void queueBindingOutput(String binding, double val) {
        if (pendingOutputs == null) {
            pendingOutputs = new LinkedHashMap<>();
            pendingOutputOrigins.clear();
        }
        pendingOutputs.put(binding, val);
        pendingOutputOrigins.put(binding, interactionOrigin());
    }

    // Queue the binding output if absent
    private void queueBindingOutputIfAbsent(String binding, double val) {
        if (pendingOutputs == null) {
            pendingOutputs = new LinkedHashMap<>();
            pendingOutputOrigins.clear();
        }
        if(!pendingOutputs.containsKey(binding)) pendingOutputOrigins.put(binding, interactionOrigin());
        pendingOutputs.putIfAbsent(binding, val);
    }

    // Check if this has pending outputs
    private boolean hasPendingOutputs() {
        return pendingOutputs != null && !pendingOutputs.isEmpty();
    }

    // Get the pending outputs or an empty map
    private Map<String, Double> pendingOutputsOrEmpty() {
        return pendingOutputs == null ? Map.of() : pendingOutputs;
    }
    // Preserve per-binding players even when scalar pulses restore their temporary execution context
    private void commitBindingOutputs(){
        if(simulationOnly) return;
        com.rieno.gadgetsandgizmos.lib.interaction.InteractionContext.runOutputs(pendingOutputOrigins,
                () -> com.rieno.gadgetsandgizmos.lib.interaction.InteractionContext.run(interactionOrigin(),
                        () -> controller.setGraphBindingValues(pendingOutputsOrEmpty(), pendingReset)));
        pendingOutputOrigins.clear();
    }

    public void replayTargetOutputs(){
        if(!simulationOnly && controller != null)
            AdvancedGraphOutputDelta.replay(controller, this::currentTargetOutput);
    }

    private boolean currentTargetOutput(AdvancedGraphDocument.Node node){
        NodeInstruction active = compiledProgram.node(node.id());
        return active != null && active.source() == node;
    }

    // Run the ship control command
    private boolean executeShipControlCommand(
            Frame frame,
            NodeInstruction node,
            int[] operations,
            com.rieno.gadgetsandgizmos.lib.graph.CommandSubmission submission
    ) {
        Map<String, Double> parameters = new LinkedHashMap<>();
        Map<String, String> textParameters = new LinkedHashMap<>();
        AdvancedGraphCatalog.inputs(node.source()).forEach((port, type) -> {
            if ("number".equals(type)) {
                double val = frame.value(node, port, operations).asNumber();
                parameters.put(port, AdvancedGraphCatalog.normalizeShipSpeedInput(
                        node.source(), port, val, node.hasInput(port)));
            } else if ("boolean".equals(type)) {
                parameters.put(port, frame.value(node, port, operations).asBoolean() ? 1.0D : 0.0D);
            } else if ("string".equals(type)) {
                textParameters.put(port, frame.value(node, port, operations).asString());
            }
        });
        if(AdvancedGraphCatalog.isShipSpeedNode(node.type())){
            parameters.put("speed_fraction", 1.0D);
        }
        return !simulationOnly && controller != null
                && controller.executeShipControlGraphCommand(
                        currentEventPlayerId, node.id(), node.type(), parameters, textParameters, submission);
    }

    // Run the shipping schedule command
    private boolean executeShippingScheduleCommand(NodeInstruction node) {
        return !simulationOnly && controller != null
                && controller.executeShippingScheduleGraphCommand(node.type());
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           EXECUTION
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Run the graph
    private void execute(CompiledProgram program, RuntimeEvent evt, Frame frame) {
        // -----------------------------------------------------EVENT SETUP-----------------------------------------------------
        String eventId = evt.id();
        currentEventId = eventId;
        currentEventPlayerId = evt.triggeringPlayerId();
        currentEventPlayerValue = evt.playerValue();
        if(currentEventPlayerId != null) liveValueRevision++;
        diagnostics.clear();
        pendingOutputs = null;
        pendingReset = false;
        frame.reset();
        int[] operations = frame.resetOperations();
        try {
            // ------------------------------------TICK EVENTS------------------------------------
            if ("tick".equals(eventId)) {
                for (NodeInstruction node : program.tickNodes()) {
                    if("pulse_if".equals(node.type())){
                        boolean met = compare(frame.value(node, "a", operations), frame.value(node, "b", operations),
                                AdvancedGraphCatalog.pulseIfOperator(node.source()));
                        AdvancedGraphDocument.Value prev = state.put(node.id() + ":condition", AdvancedGraphDocument.Value.bool(met));
                        if(!GraphTransitions.risingEdge(prev != null && prev.asBoolean(), met)) continue;
                    }
                    UUID prevPlayer = currentEventPlayerId;
                    if("pulse_if".equals(node.type())) currentEventPlayerId = frame.inputPlayer(node, "a");
                    followExec(frame, node, "exec", operations);
                    currentEventPlayerId = prevPlayer;
                }
                for (NodeInstruction node : program.periodicNodes()) {
                    if (com.rieno.gadgetsandgizmos.lib.graph.GraphIntervals.due(currentGameTime, frame.value(node, "period", operations).asNumber())) {
                        followExec(frame, node, "exec", operations);
                    }
                }
                for (NodeInstruction node : program.pulseOnChangeNodes()) {
                    AdvancedGraphDocument.Value val = frame.value(node, "value", operations);
                    if ("event_value_change".equals(node.type())) {
                        frame.seedOutput(node, "value", val);
                    }
                    String key = node.id() + ":observed";
                    AdvancedGraphDocument.Value prev = state.put(key, val);
                    if (prev != null && !sameValue(prev, val)) {
                        UUID prevPlayer = currentEventPlayerId;
                        currentEventPlayerId = frame.inputPlayer(node, "value");
                        if(currentEventPlayerId != null) liveValueRevision++;
                        followExec(frame, node, "exec", operations);
                        currentEventPlayerId = prevPlayer;
                    }
                }
            }

            // Publish captured arguments before each matching watcher's execution pulse
            if("chat".equals(eventId)){
                for(NodeInstruction node : program.chatNodes()){
                    AdvancedGraphDocument.Value val;
                    if("map".equals(evt.data().type())){
                        if(!evt.data().readPayload().contains(node.id(), Tag.TAG_COMPOUND)) continue;
                        val = AdvancedGraphDocument.Value.fromTag(evt.data().readPayload().getCompound(node.id()));
                    }else{
                        Optional<List<String>> captured = chatArguments(frame, node,
                                chatMessage(evt.data().asString(), currentEventPlayerId), operations);
                        if(captured.isEmpty()) continue;
                        CompoundTag args = new CompoundTag();
                        for(int idx = 0; idx < captured.get().size(); idx++){
                            args.putString(Integer.toString(idx), captured.get().get(idx));
                        }
                        val = AdvancedGraphDocument.Value.list(args);
                    }
                    state.put(node.id() + ":value", val);
                    interactionOutputs.submit(node.portKey("value"), val, currentEventPlayerId);
                    frame.seedStateOutput(node, "value", val);
                    followExec(frame, node, "exec", operations);
                }
            }

            // ------------------------------------INPUT EVENTS------------------------------------
            for (NodeInstruction node : program.triggerNodes(eventId)) {
                if ("event_named_controller".equals(node.type())) {
                    state.put(namedCtrlEventStateKey(node), evt.data());
                    frame.seedOutput(node, "data", evt.data());
                }
                followExec(frame, node, "exec", operations);
            }

            for (NodeInstruction node : program.keyNodesForEvent(eventId)) {
                frame.seedOutput(node, "pressed", AdvancedGraphDocument.Value.bool(eventId.endsWith(":pressed")));
                followExec(frame, node, "exec", operations);
            }

            for (NodeInstruction node : program.mouseNodesForEvent(eventId)) {
                if(!capturesMouse(frame, node, operations) && !eventId.endsWith(":reset")) continue;
                String input = mouseInput(node.source());
                double val = controller == null ? 0.0D : controller.getMouseInputValue(input);
                boolean active = controller != null && controller.isMouseInputActive(input);
                frame.seedOutput(node, "value", AdvancedGraphDocument.Value.number(val));
                frame.seedOutput(node, "active", AdvancedGraphDocument.Value.bool(active));
                followExec(frame, node, "exec", operations);
            }

            for (NodeInstruction node : program.inputNodesForEvent(eventId)) {
                if (inputPulseMatches(node.source(), eventId)) {
                    followExec(frame, node, "exec", operations);
                }
            }

            for (NodeInstruction node : program.wirelessInputNodesForChannelEvent(eventId)) {
                followExec(frame, node, "exec", operations);
            }

            for (NodeInstruction node : program.channelChangeNodesForEvent(eventId)) {
                double val = controller.getGraphBindingValue(node.bindingId());
                frame.seedOutput(node, "value", AdvancedGraphDocument.Value.number(val));
                followExec(frame, node, "exec", operations);
            }

            for (NodeInstruction node : program.redstoneChangeNodesForEvent(eventId)) {
                double val = Math.round(controller.getGraphBindingValue(node.bindingId()) * 15.0);
                frame.seedOutput(node, "value", AdvancedGraphDocument.Value.number(val));
                followExec(frame, node, "exec", operations);
            }

            // ------------------------------------STATE EVENTS------------------------------------
            if (eventId.startsWith("variable:")) {
                String variable = eventId.substring("variable:".length());
                for (NodeInstruction node : program.variableChangeNodes(variable)) {
                    frame.seedOutput(node, "value",
                            variableValue(program, node.variable()));
                    followExec(frame, node, "exec", operations);
                }
            } else if ("physical_interaction".equals(eventId)) {
                for (NodeInstruction node : program.physicalInteractionNodes()) {
                    seedPhysicalInteractionOutputs(frame, node, evt.data());
                    followExec(frame, node, "exec", operations);
                }
            } else if ("graph_ready".equals(eventId)) {
                for (NodeInstruction node : program.graphReadyNodes()) {
                    frame.seedOutput(node, "ready", AdvancedGraphDocument.Value.bool(true));
                    followExec(frame, node, "exec", operations);
                }
            } else if(eventId.startsWith("lua_exec:")){
                NodeInstruction node = program.node(eventId.substring("lua_exec:".length()));
                if(node != null && "createthrusters:lua".equals(node.type())){
                    String port = evt.data().readPayload().getString("Port");
                    if("exec".equals(node.outputTypes().get(port))){
                        var outputs = evt.data().readPayload().getCompound("Outputs");
                        outputs.getAllKeys().forEach(name -> {
                            var val = AdvancedGraphDocument.Value.fromTag(outputs.getCompound(name));
                            state.put(node.id() + ":lua:" + name, val); frame.seedStateOutput(node, name, val);
                        });
                        followExec(frame, node, port, operations);
                    }
                }
            } else if(eventId.startsWith("lua:")){
                NodeInstruction node = program.node(eventId.substring("lua:".length()));
                if(node != null && "createthrusters:lua".equals(node.type())){
                    node.outputTypes().forEach((port, type) -> {
                        if(!"exec".equals(type)) frame.seedOutput(node, port, luaOutput(node, port));
                    });
                    followExec(frame, node, "exec", operations);
                }
            } else if (eventId.startsWith("delayed:")) {
                NodeInstruction node = program.node(eventId.substring("delayed:".length()));
                if (node != null) {
                    followExec(frame, node, "exec", operations);
                }
            } else if(eventId.startsWith("loop:")){
                NodeInstruction node = program.node(eventId.substring("loop:".length()));
                if(node != null && "bounded_loop".equals(node.type())) executeNode(frame, node, "loop_continue", operations);
            } else if (eventId.startsWith("timer:")) {
                NodeInstruction node = program.node(eventId.substring("timer:".length()));
                if (node != null) {
                    state.put(node.id() + ":running", AdvancedGraphDocument.Value.bool(false));
                    state.put(node.id() + ":elapsed",
                            state.getOrDefault(node.id() + ":duration", AdvancedGraphDocument.Value.number(0)));
                    followExec(frame, node, "complete", operations);
                }
            } else if (eventId.startsWith("curve:")) {
                String nodeId = eventId.substring("curve:".length());
                NodeInstruction node = program.node(nodeId);
                if (node != null && "curve".equals(node.type())) {
                    executeNode(frame, node, "exec", operations);
                } else {
                    activeCurveSweeps.remove(nodeId);
                }
            } else if(eventId.startsWith("response:")){
                NodeInstruction node = program.node(eventId.substring("response:".length()));
                if(node != null && "ramp".equals(node.type())) executeNode(frame, node, "exec", operations);
            } else if (eventId.startsWith("reset:")) {
                NodeInstruction node = program.node(eventId.substring("reset:".length()));
                if (node != null && "smoothing".equals(node.type())) {
                    executeNode(frame, node, "reset", operations);
                }
            }else if(eventId.startsWith("display_link:")){
                var snapshot = com.rieno.gadgetsandgizmos.lib.display.DisplayLinkData.Snapshot.fromTag(evt.data().readPayload());
                if(snapshot != null){
                    var inbox = new com.rieno.gadgetsandgizmos.lib.display.DisplayLinkInbox(); inbox.accept(snapshot);
                    for(NodeInstruction node : program.nodes.values()){
                        if(!AdvancedControllerDisplayLinks.TYPE.equals(node.type())) continue;
                        CompoundTag bindings = node.data().getCompound(AdvancedControllerDisplayLinks.BINDINGS);
                        String exec = "";
                        for(String port : bindings.getAllKeys()){
                            CompoundTag binding = bindings.getCompound(port);
                            if(!snapshot.id().toString().equals(binding.getString("Link"))) continue;
                            if("exec".equals(binding.getString("Field"))) exec = port;
                            else frame.seedOutput(node, port, AdvancedControllerDisplayLinks.read(node.source(), inbox, port));
                        }
                        if(!exec.isEmpty()) followExec(frame, node, exec, operations);
                    }
                }
            } else if (eventId.startsWith("hud:")
                    || eventId.startsWith("hud_toggle:")) {
                executeHudInteraction(program, frame, evt, operations);
            }

            // ------------------------------------OUTPUT COMMIT------------------------------------
            if (!simulationOnly && (pendingReset || hasPendingOutputs())) {
                commitBindingOutputs();
                AdvancedGraphOutputDelta.invalidateSamples(controller);
            }
        } catch (RuntimeException err) {
            diagnostics.add(new AdvancedGraphValidator.Diagnostic("error", "runtime", err.getMessage(), ""));
        } finally {
            pendingOutputs = null;
            pendingReset = false;
            currentEventId = "";
            currentEventPlayerId = null;
            currentEventPlayerValue = fromLibraryValue(PlayerGraphValue.reference(null));
        }
    }

    // Seed the physical interaction outputs
    private void seedPhysicalInteractionOutputs(Frame frame, NodeInstruction node,
                                                AdvancedGraphDocument.Value eventData) {
        Map<String, String> outputs = AdvancedGraphCatalog.outputs(node.source());
        for (Map.Entry<String, String> output : outputs.entrySet()) {
            if ("exec".equals(output.getKey())) {
                continue;
            }
            AdvancedGraphDocument.Value val = physicalInteractionValue(
                    eventData, output.getKey(), output.getValue());
            state.put(physicalInteractionStateKey(node, output.getKey()), val);
            frame.seedOutput(node, output.getKey(), val);
        }
    }

    // Get the physical interaction value
    private static AdvancedGraphDocument.Value physicalInteractionValue(
            AdvancedGraphDocument.Value eventData, String port, String type
    ) {
        if (eventData == null || !"map".equals(eventData.type())) {
            return defaultValue(type);
        }
        CompoundTag encoded = eventData.readPayload().getCompound(port);
        return encoded.isEmpty() ? defaultValue(type) : convertValue(AdvancedGraphDocument.Value.fromTag(encoded), type);
    }

    // Get the physical interaction state key
    private static String physicalInteractionStateKey(NodeInstruction node, String port) {
        return node.id() + ":physical_interaction:" + port;
    }

    // Get the physical interaction data
    private static CompoundTag physicalInteractionData(ServerPlayer player, boolean active,
                                                       boolean remote, String keyPressed) {
        CompoundTag values = new CompoundTag();
        String evt = active ? "enter" : "exit";
        Vec3 look = player.getLookAngle();
        CompoundTag lookDirection = new CompoundTag();
        putValue(lookDirection, "x", AdvancedGraphDocument.Value.number(look.x));
        putValue(lookDirection, "y", AdvancedGraphDocument.Value.number(look.y));
        putValue(lookDirection, "z", AdvancedGraphDocument.Value.number(look.z));
        putValue(lookDirection, "yaw", AdvancedGraphDocument.Value.number(player.getYRot()));
        putValue(lookDirection, "pitch", AdvancedGraphDocument.Value.number(player.getXRot()));

        putValue(values, "event", AdvancedGraphDocument.Value.string(evt));
        putValue(values, "entered", AdvancedGraphDocument.Value.bool(active));
        putValue(values, "exited", AdvancedGraphDocument.Value.bool(!active));
        putValue(values, "player", fromLibraryValue(PlayerGraphValue.capture(player, remote)));
        putValue(values, "player_name", AdvancedGraphDocument.Value.string(player.getGameProfile().getName()));
        putValue(values, "player_uuid", AdvancedGraphDocument.Value.string(player.getUUID().toString()));
        putValue(values, "key_pressed", AdvancedGraphDocument.Value.string(
                keyPressed == null ? "" : keyPressed));
        putValue(values, "hand", AdvancedGraphDocument.Value.string("main_hand"));
        putValue(values, "look_direction", AdvancedGraphDocument.Value.map(lookDirection));
        putValue(values, "look_x", AdvancedGraphDocument.Value.number(look.x));
        putValue(values, "look_y", AdvancedGraphDocument.Value.number(look.y));
        putValue(values, "look_z", AdvancedGraphDocument.Value.number(look.z));
        putValue(values, "health", AdvancedGraphDocument.Value.number(player.getHealth()));
        putValue(values, "is_interacting", AdvancedGraphDocument.Value.bool(active));
        putValue(values, "remote", AdvancedGraphDocument.Value.bool(remote));
        putValue(values, "sneaking", AdvancedGraphDocument.Value.bool(player.isShiftKeyDown()));
        putValue(values, "creative", AdvancedGraphDocument.Value.bool(player.isCreative()));
        putValue(values, "x", AdvancedGraphDocument.Value.number(player.getX()));
        putValue(values, "y", AdvancedGraphDocument.Value.number(player.getY()));
        putValue(values, "z", AdvancedGraphDocument.Value.number(player.getZ()));
        return values;
    }

    // Put the value
    private static void putValue(CompoundTag values, String key, AdvancedGraphDocument.Value val) {
        values.put(key, val.toTag());
    }

    // Run the HUD interaction
    private void executeHudInteraction(CompiledProgram program, Frame frame,
                                       RuntimeEvent evt, int[] operations) {
        String[] parts = evt.id().split(":", 3);
        if (parts.length != 3) {
            return;
        }
        NodeInstruction node = program.node(parts[1]);
        if (node == null) {
            return;
        }
        if (!("advanced_hud_element".equals(node.type())
                || "acc_display_widget".equals(node.type())
                || "acc_hologram_widget".equals(node.type()))) {
            return;
        }
        ListTag elements = node.data().getList("WidgetElements", Tag.TAG_COMPOUND);
        for (int idx = 0; idx < elements.size(); idx++) {
            CompoundTag elm = elements.getCompound(idx);
            if (!parts[2].equals(elm.getString("InteractionId"))) {
                continue;
            }
            String valuePort = elm.getString("ValuePort");
            seedPlayerOutput(frame, node, "player");
            String playerPort = elm.getString("PlayerPort");
            if(!playerPort.isBlank()) seedPlayerOutput(frame, node, playerPort);
            String execPort = elm.getString("ExecPort");
            boolean toggleEvent = evt.id().startsWith("hud_toggle:");
            if (toggleEvent && !"toggle".equals(elm.getString("Type"))) {
                return;
            }
            AdvancedGraphDocument.Value interactionValue = evt.data();
            String selectionState = node.id() + ":hud:" + valuePort + ":key";
            String selectedKey = null;
            if(AdvancedHudDropdown.TYPE.equals(elm.getString("Type"))){
                if(!"string".equals(interactionValue.type())) return;
                selectedKey = interactionValue.asString();
                var option = DropdownOptions.find(
                        AdvancedHudDropdown.options(elm, key -> frame.value(node, key, operations)), selectedKey);
                if(option == null) return;
                interactionValue = fromLibraryValue(option.value());
            }
            if (toggleEvent && !valuePort.isBlank()) {
                String stateKey = node.id() + ":hud:" + valuePort;
                AdvancedGraphDocument.Value previous = state.get(stateKey);
                if (previous == null) {
                    previous = liveOutputs.getOrDefault(
                            node.portKey(valuePort),
                            AdvancedGraphDocument.Value.bool(false));
                }
                interactionValue = AdvancedGraphDocument.Value.bool(
                        !previous.asBoolean());
            }
            String outputType = AdvancedGraphCatalog.outputs(node.source()).get(valuePort);
            AdvancedGraphDocument.Value previousValue = state.getOrDefault(node.id() + ":hud:" + valuePort,
                    "boolean".equals(outputType) ? AdvancedGraphDocument.Value.bool(false)
                    : "string".equals(outputType) ? AdvancedGraphDocument.Value.string("")
                    : AdvancedGraphDocument.Value.number(0));
            boolean changed = com.rieno.gadgetsandgizmos.lib.graph.HudInteractionPorts.changed(
                    previousValue.toTag(), interactionValue.toTag());
            if(selectedKey != null){
                var previousKey = dropdownSelection(node, valuePort);
                changed = previousKey == null || !selectedKey.equals(previousKey.asString());
                state.put(selectionState, AdvancedGraphDocument.Value.string(selectedKey));
                interactionOutputs.submit(node.portKey(valuePort) + DROPDOWN_SELECTION_SUFFIX,
                        AdvancedGraphDocument.Value.string(selectedKey), currentEventPlayerId);
                if(changed) liveValueRevision++;
            }
            if (!valuePort.isBlank()) {
                state.put(node.id() + ":hud:" + valuePort, interactionValue);
                interactionOutputs.submit(node.portKey(valuePort), interactionValue, currentEventPlayerId);
                frame.seedOutput(node, valuePort, interactionValue);
                if("text_input".equals(elm.getString("Type"))) textInputResets.submitted(node.portKey(valuePort), gameTime());
            }
            if (changed && !execPort.isBlank()) {
                followExec(frame, node, execPort, operations);
            }
            return;
        }
    }

    // Keep loop ownership until its final body and Complete callbacks have returned
    private void executeBoundedLoop(Frame frame, NodeInstruction node, String incomingPort, int[] operations){
        GraphBoundedLoop.State run = new GraphBoundedLoop.State(
                GraphCounters.wholeCount(state.getOrDefault(node.id() + ":loop_total", AdvancedGraphDocument.Value.number(0)).asNumber()),
                GraphCounters.wholeCount(state.getOrDefault(node.id() + ":loop_completed", AdvancedGraphDocument.Value.number(0)).asNumber()),
                state.getOrDefault(node.id() + ":loop_running", AdvancedGraphDocument.Value.bool(false)).asBoolean());
        if(!"loop_continue".equals(incomingPort)){
            if(run.running()) return;
            run = GraphBoundedLoop.start(run, frame.value(node, "iterations", operations).asNumber(), MAX_LOOP_ITERATIONS);
            storeBoundedLoop(node, run);
            state.put(node.id() + ":index", AdvancedGraphDocument.Value.number(0));
            frame.seedStateOutput(node, "index", AdvancedGraphDocument.Value.number(0));
            followExec(frame, node, "exec", operations);
        }
        GraphBoundedLoop.Step step = GraphBoundedLoop.advance(run);
        if(step.iteration()){
            AdvancedGraphDocument.Value index = AdvancedGraphDocument.Value.number(step.index());
            state.put(node.id() + ":index", index);
            frame.seedStateOutput(node, "index", index);
            followExec(frame, node, "body", operations);
        }
        if(step.complete()) followExec(frame, node, "complete", operations);
        storeBoundedLoop(node, step.state());
        if(step.state().running()){
            try{
                schedule(node.id(), 1, "loop:");
            }catch(RuntimeException err){
                storeBoundedLoop(node, new GraphBoundedLoop.State(run.iterations(), step.state().completed(), false));
                throw err;
            }
        }
    }

    private void storeBoundedLoop(NodeInstruction node, GraphBoundedLoop.State run){
        state.put(node.id() + ":loop_total", AdvancedGraphDocument.Value.number(run.iterations()));
        state.put(node.id() + ":loop_completed", AdvancedGraphDocument.Value.number(run.completed()));
        state.put(node.id() + ":loop_running", AdvancedGraphDocument.Value.bool(run.running()));
    }

    // Retain the event snapshot before any downstream branch can read the player's output
    private void seedPlayerOutput(Frame frame, NodeInstruction node, String port){
        var val = interactionPlayerValue();
        state.put(node.id() + ":player:" + port, val);
        interactionOutputs.submit(node.portKey(port), val, currentEventPlayerId);
        frame.seedOutput(node, port, val);
    }

    // Follow the exec flow
    private void followExec(Frame frame, NodeInstruction fromNode, String fromPort, int[] operations) {
        var sample = profilingTick && frame.recordLiveValues && frame.program == compiledProgram
                && graphProfiler.currentNode() != fromNode.index() ? graphProfiler : null;
        if(sample != null) sample.beginNode(fromNode.index());
        try{
            if("player".equals(fromNode.outputTypes().get("player"))) seedPlayerOutput(frame, fromNode, "player");
            for (ExecEdge edge : fromNode.execTargets(fromPort)) {
                putExecutionPulse(edge.edgeKey(), currentGameTime);
                executeExecTarget(frame, edge, operations);
            }
        }finally{
            if(sample != null) sample.endNode();
        }
    }

    // Run each fan-out branch independently. A bad target must be reported
    // without suppressing the remaining outputs from the same event.
    private void executeExecTarget(Frame frame, ExecEdge edge, int[] operations) {
        try {
            executeNode(frame, edge.target(), edge.incomingPort(), operations);
        } catch (RuntimeException err) {
            NodeInstruction target = edge.target();
            diagnostics.add(new AdvancedGraphValidator.Diagnostic(
                    "error", "execution", err.getMessage(), target == null ? "" : target.id()));
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                         NODE EXECUTION
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Run the node
    private void executeNode(Frame frame, NodeInstruction node, String incomingPort, int[] operations) {
        var sample = profilingTick && frame.recordLiveValues && frame.program == compiledProgram && node != null ? graphProfiler : null;
        if(sample != null) sample.beginNode(node.index());
        try{
            com.rieno.gadgetsandgizmos.lib.interaction.InteractionContext.run(interactionOrigin(),
                    () -> executeNodeWithOrigin(frame, node, incomingPort, operations));
        }finally{
            if(sample != null) sample.endNode();
        }
    }
    // Resolve an online actor without inventing a nearby or observing player
    private com.rieno.gadgetsandgizmos.lib.interaction.InteractionOrigin interactionOrigin(){
        if(currentEventPlayerId == null || controller == null || controller.getLevel() == null
                || controller.getLevel().getServer() == null) return null;
        ServerPlayer player = controller.getLevel().getServer().getPlayerList().getPlayer(currentEventPlayerId);
        return player == null ? null : com.rieno.gadgetsandgizmos.lib.interaction.InteractionOrigin.of(player);
    }
    // Apply node logic inside the reusable backend ownership scope
    private void executeNodeWithOrigin(Frame frame, NodeInstruction node, String incomingPort, int[] operations){
        if (node == null) {
            return;
        }
        if(AdvancedGraphCatalog.isNodeDisabled(node.type())){
            frame.seedOutput(node, "output", AdvancedGraphDocument.Value.string(""));
            frame.seedOutput(node, "success", AdvancedGraphDocument.Value.bool(false));
            state.put(node.id() + ":library:output", AdvancedGraphDocument.Value.string(""));
            state.put(node.id() + ":library:success", AdvancedGraphDocument.Value.bool(false));
            return;
        }
        if("bounded_loop".equals(node.type()) && !"loop_continue".equals(incomingPort)
                && state.getOrDefault(node.id() + ":loop_running", AdvancedGraphDocument.Value.bool(false)).asBoolean()) return;
        requireOperation(operations);
        if(simulationOnly && inactiveDraftAction(node)){
            for(String port : node.outputTypes().keySet()){
                if(!"exec".equals(node.outputTypes().get(port))) frame.seedOutput(node, port, inactiveDraftOutput(node, port));
            }
            return;
        }
        // A function return continues its caller; it is not a recursive invocation
        if(AdvancedGraphFunctions.CALL_TYPE.equals(node.type()) && AdvancedGraphFunctions.isReturnPort(incomingPort)){
            followExec(frame, node, AdvancedGraphFunctions.externalPort(incomingPort), operations);
            return;
        }
        if (!frame.beginExecution(node)) {
            diagnostics.add(new AdvancedGraphValidator.Diagnostic(
                    "error", "recursive_execution_path",
                    "Recursive execution path stopped at " + node.type(), node.id()));
            return;
        }
        try {
            frame.bindTarget(node, operations);
            // ------------------------------------COMMANDS------------------------------------
            boolean chunkLoading = ScmChunkLoadingNode.TYPE.equals(node.type());
            if(chunkLoading || AdvancedGraphCatalog.isShippingScheduleControlType(node.type())){
                boolean success = chunkLoading
                        ? !simulationOnly && controller != null && ScmChunkLoadingNode.execute(controller, incomingPort,
                                () -> frame.value(node, "enabled", operations).asBoolean())
                        : executeShippingScheduleCommand(node);
                AdvancedGraphDocument.Value val = AdvancedGraphDocument.Value.bool(success);
                state.put(shipCommandSuccessKey(node), val);
                frame.seedOutput(node, "success", val);
                followExec(frame, node, "exec", operations);
                return;
            }
            if (AdvancedGraphCatalog.isShipControlType(node.type())
                    && !AdvancedGraphCatalog.isShipControlPassiveType(node.type())) {
                boolean retained = "ship_follow".equals(node.type());
                boolean stoppingFollow = retained && "stop_following".equals(incomingPort);
                boolean success = stoppingFollow ? !simulationOnly && controller != null && controller.stopShipControlFollowing(node.id())
                        : executeShipControlCommand(frame, node, operations,
                                com.rieno.gadgetsandgizmos.lib.graph.CommandSubmission.PULSE);
                boolean complete = success && !simulationOnly && controller != null
                        && controller.isShipControlGraphCommandComplete(node.id(), node.type());
                state.put(shipCommandPendingKey(node),
                        AdvancedGraphDocument.Value.bool(!stoppingFollow && success && !complete));
                state.put(shipCommandSuccessKey(node),
                        AdvancedGraphDocument.Value.bool(retained ? success : complete));
                frame.seedOutput(node, "success",
                        AdvancedGraphDocument.Value.bool(retained ? success : complete));
                if (shipControlInitActive()) {
                    return;
                }
                followExec(frame, node, "exec", operations);
                if (complete && node.hasExecOutput("complete")) {
                    followExec(frame, node, "complete", operations);
                }
                return;
            }
            if (AdvancedGraphFunctions.CALL_TYPE.equals(node.type())) {
                followExec(frame, node, AdvancedGraphFunctions.entryPort(incomingPort), operations);
                return;
            }
            // ------------------------------------NODE LOGIC------------------------------------
            switch (node.type()) {
            case "control_camera" -> {
                if(!simulationOnly && controller != null){
                    controller.controlGraphCamera(node.source(), frame.value(node, "target", operations), currentEventPlayerId);
                }
                followExec(frame, node, "exec", operations);
            }
            case "reroute" -> followExec(frame, node, "value", operations);
            case "desmos_plot_point" -> {
                String name = frame.value(node, "name", operations).asString();
                double x = frame.value(node, "x", operations).asNumber();
                double y = frame.value(node, "y", operations).asNumber();
                AdvancedGraphDocument.Value colorValue = frame.value(node, "color", operations);
                int color = "number".equals(colorValue.type())
                        ? (int) colorValue.asNumber()
                        : com.rieno.gadgetsandgizmos.lib.plot.PlotPointTimeline.parseColor(colorValue.asString());
                String xFunctionality = frame.value(node, "x_functionality", operations).asString();
                com.rieno.gadgetsandgizmos.lib.plot.PlotPointTimeline.XMode mode =
                        com.rieno.gadgetsandgizmos.lib.plot.PlotPointTimeline.XMode.fromId(xFunctionality);
                if (!simulationOnly && controller != null) {
                    controller.recordPlotPoint(name, x, y, color, mode);
                }
                followExec(frame, node, "exec", operations);
            }
            case "desmos_reset_plotter" -> {
                if (!simulationOnly && controller != null) {
                    controller.resetPlotPoints(frame.value(node, "name", operations).asString());
                }
                followExec(frame, node, "exec", operations);
            }
            case "createthrusters:announce" -> {
                if(!simulationOnly && controller != null){
                    ServerTitleApi.Action action = ServerTitleApi.Action.parse(frame.value(node, "action", operations).asString());
                    ServerTitleApi.Text text = new ServerTitleApi.Text(frame.value(node, "message", operations).asString(),
                            "json".equalsIgnoreCase(frame.value(node, "text_format", operations).asString()),
                            (int)frame.value(node, "color", operations).asNumber(),
                            !"message".equalsIgnoreCase(frame.value(node, "color_mode", operations).asString()),
                            frame.value(node, "bold", operations).asString(), frame.value(node, "italic", operations).asString(),
                            frame.value(node, "underlined", operations).asString(), frame.value(node, "strikethrough", operations).asString(),
                            frame.value(node, "obfuscated", operations).asString());
                    ServerTitleApi.Animation animation = ServerTitleApi.Animation.of(
                            frame.value(node, "fade_in", operations).asNumber(), frame.value(node, "stay", operations).asNumber(),
                            frame.value(node, "fade_out", operations).asNumber(),
                            ServerTitleApi.TimeUnit.parse(frame.value(node, "time_unit", operations).asString()));
                    controller.announceGraphTitle(ChatPlayers.identifiers(toLibraryValue(frame.value(node, "players", operations))),
                            currentEventPlayerId, action, text, animation);
                }
                followExec(frame, node, "exec", operations);
            }
            case "send_chat_message" -> {
                String message = frame.value(node, "message", operations).asString();
                if(!simulationOnly && controller != null){
                    controller.sendGraphChatMessage(message, AdvancedGraphCatalog.chatBroadcastNearby(node.source()),
                            currentEventPlayerId == null ? frame.inputPlayer(node, "message") : currentEventPlayerId,
                            ChatPlayers.identifiers(toLibraryValue(frame.value(node, "players", operations))));
                }
                followExec(frame, node, "exec", operations);
            }
            case "send_named_controller_event" -> {
                AdvancedGraphDocument.Value data = frame.value(node, "data", operations);
                int distance = (int) Math.round(frame.value(node, "distance", operations).asNumber());
                if (!simulationOnly && controller != null) {
                    controller.publishNamedControllerEvent(node.triggerEvent().trim(), data, distance);
                }else if(luaScripts != null && controller != null){
                    String name = node.triggerEvent().trim();
                    if(!name.isEmpty()){
                        int sender = -1 - Math.floorMod(controller.getScmPersistenceId().hashCode(), Integer.MAX_VALUE - 1);
                        luaScripts.rednetMessage(sender, name, toLibraryValue(data));
                        enqueueNamedControllerEvent(name, data, currentEventPlayerId);
                    }
                }
                followExec(frame, node, "exec", operations);
            }
            case "controller_channel_output" -> {
                double val = frame.value(node, "value", operations).asNumber();
                double clampedValue = GraphSignalRange.toDirectControl(node.source(), val);
                queueBindingOutput(node.bindingId(), clampedValue);
                triggerConfiguredKeyOutput(node.bindingId(), clampedValue);
                followExec(frame, node, "exec", operations);
            }
            case "direct_target_output" -> {
                double val = frame.value(node, "value", operations).asNumber();
                double clampedValue = GraphSignalRange.toDirectControl(node.source(), val);
                if (!node.bindingId().isBlank()) {
                    queueBindingOutput(node.bindingId(), clampedValue);
                }
                Map<String, AdvancedGraphDocument.Value> desiredValues = new LinkedHashMap<>();
                for (String port : node.targetWritePorts()) {
                    desiredValues.put(port, "direct_signal".equals(port)
                            ? AdvancedGraphDocument.Value.number(clampedValue)
                            : frame.value(node, port, operations));
                }
                desiredValues.put(AdvancedContraptionControllerBlockEntity.GRAPH_RAW_DIRECT_SIGNAL_PORT,
                        AdvancedGraphDocument.Value.number(Double.isFinite(val) ? val : GraphSignalRange.outputStrength(node.source(), val)));
                if (!simulationOnly) {
                    Set<String> changedPorts = AdvancedGraphOutputDelta.changedPorts(
                            controller, node.source(), desiredValues);
                    if (!changedPorts.isEmpty()
                            && controller.setGraphTargetData(node.source(), changedPorts, desiredValues::get)) {
                        AdvancedGraphOutputDelta.recordApplied(
                                controller, node.source(), changedPorts, desiredValues);
                    }
                }
                followExec(frame, node, "exec", operations);
            }
            case "linker_face_output" -> {
                double val = frame.value(node, "value", operations).asNumber();
                double normalizedValue = GraphSignalRange.toNormalizedRedstone(node.source(), val);
                if (!node.bindingId().isBlank()) {
                    queueBindingOutput(node.bindingId(), normalizedValue);
                }
                Map<String, AdvancedGraphDocument.Value> desiredValues = new LinkedHashMap<>();
                for (String port : node.targetWritePorts()) {
                    desiredValues.put(port, "direct_signal".equals(port)
                            ? AdvancedGraphDocument.Value.number(normalizedValue)
                            : frame.value(node, port, operations));
                }
                desiredValues.put(AdvancedContraptionControllerBlockEntity.GRAPH_RAW_DIRECT_SIGNAL_PORT,
                        AdvancedGraphDocument.Value.number(Double.isFinite(val) ? val : GraphSignalRange.outputStrength(node.source(), val)));
                if (!simulationOnly) {
                    Set<String> changedPorts = AdvancedGraphOutputDelta.changedPorts(
                            controller, node.source(), desiredValues);
                    if (!changedPorts.isEmpty()
                            && controller.setGraphTargetData(node.source(), changedPorts, desiredValues::get)) {
                        AdvancedGraphOutputDelta.recordApplied(
                                controller, node.source(), changedPorts, desiredValues);
                    }
                }
                followExec(frame, node, "exec", operations);
            }
            case "local_gravity" -> {
                if(!simulationOnly && controller != null){
                    var down = net.minecraft.core.Direction.byName(frame.value(node, "down", operations).asString());
                    controller.configureLocalGravity(frame.value(node, "active", operations).asBoolean(),
                            down == null ? net.minecraft.core.Direction.DOWN : down);
                    localGravityCommandNode = node.id();
                }
                followExec(frame, node, "exec", operations);
            }
            case "local_redstone_output", "wireless_frequency_output" -> {
                double val = frame.value(node, "value", operations).asNumber();
                queueBindingOutput(node.bindingId(), GraphSignalRange.toNormalizedRedstone(node.source(), val));
                followExec(frame, node, "exec", operations);
            }
            case "display_link_output" -> {
                var lines = frame.value(node, "lines", operations);
                boolean success = !simulationOnly && controller != null
                        && controller.writeDisplayLinkOutput(node.source(), lines);
                var result = AdvancedGraphDocument.Value.bool(success);
                state.put(node.id() + ":display_link_success", result);
                frame.seedOutput(node, "success", result);
                followExec(frame, node, "exec", operations);
            }
            case "set_block_data" -> {
                Map<String, AdvancedGraphDocument.Value> desiredValues = new LinkedHashMap<>();
                Set<String> changedPorts = new LinkedHashSet<>();
                for (String port : node.targetWritePorts()) {
                    AdvancedGraphDocument.Value desired = frame.value(node, port, operations);
                    desiredValues.put(port, desired);
                }
                if(!simulationOnly) changedPorts.addAll(AdvancedGraphOutputDelta.changedPorts(
                        controller, node.source(), desiredValues));
                changedPorts.addAll(setDataForceWritePorts(node.source()));
                changedPorts.addAll(CreateRotationSpeedControllerGraphCompat.portsRequiringWrite(
                        node.source(), node.targetWritePorts()));
                boolean success = simulationOnly || changedPorts.isEmpty()
                        || controller.setGraphTargetData(node.source(), changedPorts, desiredValues::get);
                if (!simulationOnly && success && !changedPorts.isEmpty()) {
                    AdvancedGraphOutputDelta.recordApplied(
                            controller, node.source(), changedPorts, desiredValues);
                }
                frame.seedOutput(node, "success", AdvancedGraphDocument.Value.bool(success));
                followExec(frame, node, "exec", operations);
            }
            case "play_sound" -> {
                if ("stop".equals(incomingPort)) {
                    stopGraphSound(node.id());
                    followExec(frame, node, "exec", operations);
                    return;
                }
                if (!simulationOnly) {
                    var settings = soundSettings(frame, node, operations);
                    soundPlayback.start(node.id(), settings);
                    sendGraphSound(node.id(), settings, false);
                }
                followExec(frame, node, "exec", operations);
            }
            // ------------------------------------WORKER BRIDGE------------------------------------
            case "request_worker_task" -> {
                WorkerTaskRequest request = workerTaskRequest(frame, node, operations);
                WorkerFailureReason failure = simulationOnly || controller == null
                        ? new WorkerFailureReason("unsaved_graph", "Worker actions are inactive until applied")
                        : controller.requestWorkerTask(request);
                state.put(workerRequestKey(node), AdvancedGraphDocument.Value.string(request.id().toString()));
                state.put(workerFailureKey(node), AdvancedGraphDocument.Value.string(failure.code()));
                frame.seedOutput(node, "request", AdvancedGraphDocument.Value.string(request.id().toString()));
                frame.seedOutput(node, "failure_reason", AdvancedGraphDocument.Value.string(failure.code()));
                if (failure.failed()) {
                    followExec(frame, node, "rejected", operations);
                    followExec(frame, node, "failed", operations);
                } else {
                    followExec(frame, node, "accepted", operations);
                    followExec(frame, node, "complete", operations);
                }
            }
            case "cancel_worker_task" -> {
                UUID requestId = workerRequestId(frame.value(node, "request", operations).asString());
                boolean cancelled = !simulationOnly && controller != null && controller.cancelWorkerTask(requestId);
                followExec(frame, node, cancelled ? "cancelled" : "not_found", operations);
            }
            // ------------------------------------STATE / FLOW------------------------------------
            case "variable_set" -> {
                String input = com.rieno.gadgetsandgizmos.lib.graph.GraphInputDefaults.selectPort(
                        node.data(), "value", "default", node.hasInput("value"));
                AdvancedGraphDocument.Value val = frame.value(node, input, operations);
                AdvancedGraphDocument.Value prev = variableValue(frame.program(), node.variable());
                boolean changed = !Objects.equals(prev, val);
                if (simulationOnly) {
                    if (changed) {
                        state.put(variableStateKey(node.variable()), val);
                    }
                } else {
                    if (changed) {
                        frame.program().graph().variables().put(node.variable(), val);
                    }
                }
                frame.seedOutput(node, "value", val);
                putLiveOutput(node.id() + ":value", val);
                publishRuntimeValue(com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.VARIABLE,
                        node.variable(), val, currentGameTime, compiledRevision, currentEventPlayerId);
                if (changed) {
                    if (simulationOnly) {
                        enqueue("variable:" + node.variable());
                    } else {
                        controller.markGraphRuntimeChanged(node.variable());
                    }
                }
                followExec(frame, node, "exec", operations);
            }
            case "acc_display_mode" -> {
                String requestedMode = frame.value(node, "mode", operations).asString();
                boolean success = simulationOnly || controller != null
                        && controller.setGraphDisplayMode(node.source(), requestedMode);
                String actualMode = simulationOnly || controller == null
                        ? com.rieno.gadgetsandgizmos.lib.display.ShipInformationDisplayModes.normalize(requestedMode)
                        : controller.getGraphTargetData(node.source(), "display_mode").asString();
                frame.seedOutput(node, "mode", AdvancedGraphDocument.Value.string(actualMode));
                frame.seedOutput(node, "success", AdvancedGraphDocument.Value.bool(success));
                followExec(frame, node, "exec", operations);
            }
            case "flip_flop" -> {
                String key = node.id() + ":value";
                GraphCounters.FlipPulse pulse = GraphCounters.flipPulse(
                        state.getOrDefault(key, AdvancedGraphDocument.Value.bool(false)).asBoolean(),
                        GraphCounters.wholeCount(state.getOrDefault(node.id() + ":skipped", AdvancedGraphDocument.Value.number(0)).asNumber()),
                        GraphCounters.FlipMode.fromId(frame.value(node, "flip_on", operations).asString()),
                        frame.value(node, "skip_pulses", operations).asNumber());
                AdvancedGraphDocument.Value val = AdvancedGraphDocument.Value.bool(pulse.value());
                state.put(node.id() + ":skipped", AdvancedGraphDocument.Value.number(pulse.skipped()));
                state.put(key, val);
                frame.seedStateOutput(node, "value", val);
                followExec(frame, node, "exec", operations);
            }
            case "sr_latch" -> {
                if(!"set".equals(incomingPort) && !"reset".equals(incomingPort)) return;
                boolean current = state.getOrDefault(node.id() + ":state",
                        persistentOutputOr(node, "state", AdvancedGraphDocument.Value.bool(false))).asBoolean();
                var val = AdvancedGraphDocument.Value.bool(GraphLogic.srLatch(current,
                        "set".equals(incomingPort), "reset".equals(incomingPort)));
                state.put(node.id() + ":state", val);
                frame.seedStateOutput(node, "state", val);
                followExec(frame, node, "exec", operations);
            }
            case "latch" -> {
                AdvancedGraphDocument.Value val = frame.value(node, "value", operations);
                state.put(node.id() + ":value", val);
                frame.seedOutput(node, "value", val);
                followExec(frame, node, "exec", operations);
            }
            case "gate" -> {
                if (frame.value(node, "open", operations).asBoolean()) {
                    followExec(frame, node, "exec", operations);
                }
            }
            case "switch" -> {
                if (!AdvancedGraphCatalog.switchDataMode(node.source())) {
                    int selector = (int) Math.floor(frame.value(node, "selector", operations).asNumber());
                    String output = node.hasExecOutput("case_" + selector) ? "case_" + selector : "default";
                    followExec(frame, node, output, operations);
                }
            }
            case "do_once" -> {
                String key = node.id() + ":done";
                boolean legacyResetPulse = "reset".equals(incomingPort);
                boolean reset = legacyResetPulse || frame.value(node, "reset", operations).asBoolean();
                if (reset) {
                    state.put(key, AdvancedGraphDocument.Value.bool(false));
                }
                if (!legacyResetPulse
                        && !state.getOrDefault(key, AdvancedGraphDocument.Value.bool(false)).asBoolean()) {
                    state.put(key, AdvancedGraphDocument.Value.bool(true));
                    followExec(frame, node, "exec", operations);
                }
            }
            case "do_n" -> {
                String key = node.id() + ":count";
                boolean resetOnly = "reset".equals(incomingPort);
                boolean reset = resetOnly || frame.value(node, "reset", operations).asBoolean();
                int count = GraphCounters.wholeCount(state.getOrDefault(key,
                        AdvancedGraphDocument.Value.number(0)).asNumber());
                int limit = GraphCounters.wholeCount(frame.value(node, "count", operations).asNumber());
                GraphCounters.LimitedPulse pulse = resetOnly
                        ? new GraphCounters.LimitedPulse(0, false)
                        : GraphCounters.limitedPulse(count, limit, reset);
                AdvancedGraphDocument.Value val = AdvancedGraphDocument.Value.number(pulse.count());
                state.put(key, val);
                state.put(node.id() + ":index", val);
                frame.seedStateOutput(node, "index", val);
                if(pulse.passed()) followExec(frame, node, "exec", operations);
            }
            case "count" -> {
                String key = node.id() + ":value";
                double previous = state.getOrDefault(key,
                        persistentOutputOr(node, "value", AdvancedGraphDocument.Value.number(0))).asNumber();
                double next = GraphCounters.step(previous, frame.value(node, "step", operations).asNumber(),
                        frame.value(node, "decrement", operations).asBoolean(), frame.value(node, "reset", operations).asBoolean());
                AdvancedGraphDocument.Value val = AdvancedGraphDocument.Value.number(next);
                state.put(key, val);
                frame.seedStateOutput(node, "value", val);
                followExec(frame, node, "exec", operations);
            }
            // ------------------------------------TIMING------------------------------------
            case "timer" -> {
                eventScheduler.removeScheduledIf(evt -> evt.id().equals("timer:" + node.id()) && sameScheduledPlayer(evt, node.id()));
                if ("stop".equals(incomingPort)) {
                    state.put(node.id() + ":elapsed", AdvancedGraphDocument.Value.number(timerElapsed(node)));
                    state.put(node.id() + ":running", AdvancedGraphDocument.Value.bool(false));
                } else {
                    int duration = Math.max(1, (int) frame.value(node, "duration", operations).asNumber());
                    state.put(node.id() + ":running", AdvancedGraphDocument.Value.bool(true));
                    state.put(node.id() + ":start", AdvancedGraphDocument.Value.number(gameTime()));
                    state.put(node.id() + ":duration", AdvancedGraphDocument.Value.number(duration));
                    schedule(node.id(), duration, "timer:");
                }
            }
            case "parallel_execution", "sequenced_execution" -> {
                for (String output : node.execOutputPorts()) {
                    followExec(frame, node, output, operations);
                }
            }
            case "exec_combine" -> followExec(frame, node, "exec", operations);
            case "curve" -> executeCurvePulse(frame, node, operations);
            case "lerp" -> executeLerpPulse(frame, node, operations);
            case "ramp" -> executeRampPulse(frame, node, operations);
            case "smoothing" -> {
                boolean activePulse = !currentEventId.endsWith(":inactive")
                        && !currentEventId.endsWith(":released") && !currentEventId.startsWith("reset:");
                if (activePulse) {
                    state.put(node.id() + ":last_pulse", AdvancedGraphDocument.Value.number(gameTime()));
                } else if (currentEventId.startsWith("reset:")) {
                    state.put(node.id() + ":last_pulse", AdvancedGraphDocument.Value.number(Long.MIN_VALUE));
                    if ("smoothing".equals(node.type())) {
                        state.put(node.id() + ":smooth", AdvancedGraphDocument.Value.number(0));
                    }
                } else {
                    scheduleReset(node);
                }
                followExec(frame, node, "exec", operations);
            }
            case "branch" -> {
                String selectedPort = frame.value(node, "condition", operations).asBoolean() ? "true" : "false";
                node.inactiveBranchOutputBindings(selectedPort)
                        .forEach(binding -> queueBindingOutputIfAbsent(binding, 0.0D));
                followExec(frame, node, selectedPort, operations);
            }
            case "bounded_loop" -> {
                executeBoundedLoop(frame, node, incomingPort, operations);
            }
            case "createthrusters:lua" -> {
                submitLuaScript(frame, node, false);
                if(luaScripts != null) luaScripts.pulse(node.id(), incomingPort);
            }
            case "delay", "debounce" -> {
                int ticks = Math.max(1, (int) frame.value(node, "ticks", operations).asNumber());
                if (eventScheduler.scheduledSize() >= MAX_SCHEDULED_EVENTS) {
                    throw new IllegalStateException("Graph exceeded the 1024 scheduled event limit");
                }
                if ("debounce".equals(node.type())) {
                    eventScheduler.removeScheduledIf(evt -> evt.id().equals("delayed:" + node.id()) && sameScheduledPlayer(evt, node.id()));
                }
                eventScheduler.schedule(gameTime() + ticks,
                        event("delayed:" + node.id(),
                                AdvancedGraphDocument.Value.number(0), currentEventPlayerId));
            }
            case "reset_outputs" -> {
                pendingReset = true;
                if (pendingOutputs != null) {
                    pendingOutputs.clear();
                }
                if (!simulationOnly && controller != null) {
                    controller.resetGraphTargetOutputs();
                    AdvancedGraphOutputDelta.invalidateSamples(controller);
                }
                followExec(frame, node, "exec", operations);
            }
                default -> {
                    executeLibraryNode(frame, node, null, operations);
                    followExec(frame, node, "exec", operations);
                }
            }
        } finally {
            frame.endExecution(node);
        }
    }

    // Build one reusable task request from a Main Graph bridge node.
    private WorkerTaskRequest workerTaskRequest(Frame frame, NodeInstruction node, int[] operations) {
        Set<UUID> workers = new LinkedHashSet<>();
        ListTag selected = node.source().data().getList("WorkerIds", Tag.TAG_STRING);
        for (int index = 0; index < selected.size(); index++) {
            UUID workerId = workerRequestId(selected.getString(index));
            if (workerId != null) workers.add(workerId);
        }
        String task = frame.value(node, "task", operations).asString().strip();
        if (task.isBlank()) task = "Worker Task";
        int priority = (int) Math.round(frame.value(node, "priority", operations).asNumber());
        String interrupt = frame.value(node, "interrupt", operations).asString();
        WorkerTaskRequest.InterruptPolicy policy = switch (interrupt) {
            case "force_interrupt" -> WorkerTaskRequest.InterruptPolicy.INTERRUPT_CURRENT;
            case "only_if_idle" -> WorkerTaskRequest.InterruptPolicy.ONLY_WHEN_IDLE;
            default -> WorkerTaskRequest.InterruptPolicy.fromId(interrupt);
        };
        CompoundTag parameters = new CompoundTag();
        if (currentEventPlayerId != null) parameters.putUUID("Requester", currentEventPlayerId);
        if ("request_worker_task".equals(node.type())) {
            String requestType = frame.value(node, "request_type", operations).asString().strip();
            String destinationType = frame.value(node, "destination_type", operations).asString().strip();
            parameters.putString("RequestType", requestType.isBlank() ? "items" : requestType);
            parameters.putString("DestinationType", destinationType.isBlank() ? "container" : destinationType);
            parameters.putString("Items", frame.value(node, "items", operations).asString().strip());
            parameters.putLong("ItemAmount", Math.max(1L,
                    Math.round(frame.value(node, "item_amount", operations).asNumber())));
            parameters.putString("Fluids", frame.value(node, "fluids", operations).asString().strip());
            parameters.putLong("FluidAmount", Math.max(1L,
                    Math.round(frame.value(node, "fluid_amount", operations).asNumber())));
            parameters.putLong("FeAmount", Math.max(1L,
                    Math.round(frame.value(node, "fe_amount", operations).asNumber())));
            parameters.putString("DestinationPlayer", frame.value(node, "destination_player", operations).asString().strip());
            parameters.putBoolean("CanCraft", frame.value(node, "can_craft", operations).asBoolean());
            CompoundTag targets = node.source().data().getCompound("WorkerTargets");
            copyWorkerRequestTarget(parameters, "ItemDestination", targets.getCompound("item_destination"));
            copyWorkerRequestTarget(parameters, "FluidDestination", targets.getCompound("fluid_destination"));
            copyWorkerRequestTarget(parameters, "FeDestination", targets.getCompound("fe_destination"));
        }
        return new WorkerTaskRequest(null, task, workers, priority, policy, true, parameters);
    }

    // Copy one optional direct SCM destination without exposing an addon endpoint through the library request API.
    private static void copyWorkerRequestTarget(CompoundTag parameters, String key, CompoundTag target) {
        if (parameters == null || key == null || key.isBlank() || target == null || target.isEmpty()) return;
        parameters.put(key, target.copy());
    }

    // Get the persistent state key for one task request bridge node.
    private static String workerRequestKey(NodeInstruction node) {
        return node.id() + ":worker_request";
    }

    // Get the persistent state key for one task request failure.
    private static String workerFailureKey(NodeInstruction node) {
        return node.id() + ":worker_failure";
    }

    // Parse one serialized task request id.
    private static @Nullable UUID workerRequestId(String value) {
        try {
            return value == null || value.isBlank() ? null : UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    // Check if the ship control init is active
    private boolean shipControlInitActive() {
        return !simulationOnly && controller != null && controller.isShipControlInitializing();
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                       OUTPUT EVALUATION
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the output
    private AdvancedGraphDocument.Value outputFor(Frame frame, NodeInstruction node, String port, int[] operations) {
        if (node == null) {
            return AdvancedGraphDocument.Value.number(0);
        }
        if(AdvancedGraphCatalog.isNodeDisabled(node.type())) return defaultValue(node.outputTypes().get(port));
        if("createthrusters:lua".equals(node.type())){
            AdvancedGraphDocument.Value val = luaOutput(node, port);
            frame.seedOutput(node, port, val);
            return val;
        }
        if(AdvancedGraphCatalog.isPlayerInputType(node.type()) && "player".equals(node.outputTypes().get(port))){
            var val = frame.cachedOutput(node, port);
            if(val != null) return val;
            var retained = state.getOrDefault(node.id() + ":player:" + port,
                    persistentOutputOr(node, port, defaultValue("player")));
            var player = currentEventPlayerId == null ? interactionOutputs.valueOrDefault(node.portKey(port), retained) : retained;
            return convertValue(player, "player");
        }
        if(simulationOnly && inactiveDraftAction(node)){
            return inactiveDraftOutput(node, port);
        }
        if(node.data().getCompound(AdvancedGraphPortState.OUTPUT_DEFAULTS_TAG).contains(port, Tag.TAG_COMPOUND)){
            AdvancedGraphDocument.Value value = AdvancedGraphPortState.outputDefault(
                    node.source(), port, node.outputTypes().getOrDefault(port, "any"));
            frame.seedOutput(node, port, value);
            return value;
        }
        AdvancedGraphDocument.Value cached = frame.cachedOutput(node, port);
        if (cached != null) {
            return cached;
        }
        requireOperation(operations);
        if (!frame.beginOutput(node, port)) {
            diagnostics.add(new AdvancedGraphValidator.Diagnostic(
                    "error", "recursive_data_path",
                    "Recursive data path stopped at " + node.type() + "." + port, node.id()));
            return defaultValue(AdvancedGraphCatalog.outputs(node.source()).get(port));
        }
        var sample = profilingTick && frame.recordLiveValues && frame.program == compiledProgram ? graphProfiler : null;
        if(sample != null) sample.beginNode(node.index());
        try {
            if (AdvancedGraphCatalog.COLLAPSED_OUTPUT_MAP_PORT.equals(port)
                    && node.data().getBoolean(AdvancedGraphCatalog.COLLAPSE_OUTPUTS_TO_MAP_TAG)) {
                CompoundTag values = new CompoundTag();
                for (Map.Entry<String, String> output : node.outputTypes().entrySet()) {
                    if (!"exec".equals(output.getValue())
                            && !AdvancedGraphCatalog.COLLAPSED_OUTPUT_MAP_PORT.equals(output.getKey())) {
                        values.put(output.getKey(), frame.output(node, output.getKey(), operations).toTag());
                    }
                }
                AdvancedGraphDocument.Value value = AdvancedGraphDocument.Value.map(values);
                frame.seedOutput(node, port, value);
                return value;
            }
            AdvancedGraphDocument.Value inlineMapValue = inlineMapOutput(frame, node, port, operations);
            if (inlineMapValue != null) {
                frame.seedOutput(node, port, inlineMapValue);
                return inlineMapValue;
            }
            if (AdvancedGraphCatalog.isShipControlPassiveType(node.type())) {
                double collisionDetectionDistance = collisionDetectionDistance(
                        frame, node, operations);
                double collisionPollRate = collisionPollRate(frame, node, operations);
                AdvancedGraphDocument.Value val = controller == null
                        ? defaultShipControlValue(port, collisionDetectionDistance)
                        : controller.getShipControlGraphValue(
                                port, collisionDetectionDistance, collisionPollRate);
                frame.seedOutput(node, port, val);
                return val;
            }
            if (AdvancedGraphCatalog.isShipControlType(node.type()) || AdvancedGraphCatalog.isShippingScheduleControlType(node.type())) {
                AdvancedGraphDocument.Value val;
                if ("success".equals(port)) {
                    val = state.getOrDefault(shipCommandSuccessKey(node),
                            AdvancedGraphDocument.Value.bool(false));
                } else if (controller != null && ("progress".equals(port)
                        || "progress_percent".equals(port))) {
                    val = controller.getShipControlGraphCommandValue(node.id(), node.type(), port);
                } else if ("progress".equals(port)) {
                    val = AdvancedGraphDocument.Value.string("");
                } else {
                    val = AdvancedGraphDocument.Value.number(0.0D);
                }
                frame.seedOutput(node, port, val);
                return val;
            }
            // ------------------------------------NODE VALUES------------------------------------
            AdvancedGraphDocument.Value res = switch (node.type()) {
            case "createthrusters:lua" -> luaOutput(node, port);
            case "constant_number" -> AdvancedGraphDocument.Value.number(node.data().getDouble("Value"));
            case "constant_boolean" -> AdvancedGraphDocument.Value.bool(node.data().getBoolean("Value"));
            case "constant_string" -> AdvancedGraphDocument.Value.string(node.data().getString("Value"));
            case "constant_color" -> {
                var color = convertValue(frame.value(node, "value", operations), "color");
                yield "value".equals(port) ? color : fromLibraryValue(com.rieno.gadgetsandgizmos.lib.graph.ColorGraphNode.execute(
                        (int)Math.round(color.asNumber())).get(port));
            }
            case "image_reference" -> AdvancedGraphImageAssets.imageValue(node.data());
            case "createthrusters:gradient" -> {
                double position = frame.value(node, "value", operations).asNumber();
                yield "gradient".equals(port) ? node.gradientValue : "color".equals(port)
                        ? AdvancedGraphDocument.Value.number(node.gradient.color(position)) : fromLibraryValue(null);
            }
            case "variable_get", "variable_set" -> variableValue(frame.program(), node.variable());
            case "controller_channel_input", "gamepad_input" -> graphBindingValue(node.bindingId(), port, false);
            case "discovered_target_input" -> {
                if (!"value".equals(port) && !"active".equals(port)) {
                    yield controller.getGraphTargetData(node.source(), port);
                }
                yield graphTargetInputValue(node, port, false);
            }
            case "linker_face_input" -> {
                if (!"value".equals(port) && !"active".equals(port)) {
                    yield controller.getGraphTargetData(node.source(), port);
                }
                yield graphTargetInputValue(node, port, true);
            }
            case "local_redstone_input", "wireless_frequency_input" -> {
                Double val = simulationOnly ? simulationInputValues.get(node.id())
                        : physicalLocalInput(node) ? localInputValue(node, frame, operations) : null;
                yield val == null ? graphBindingValue(node.bindingId(), port, true)
                        : "active".equals(port) ? AdvancedGraphDocument.Value.bool(val > 1.0E-4D)
                        : AdvancedGraphDocument.Value.number(GraphSignalRange.fromNormalizedRedstone(val));
            }
            case "mouse_input" -> {
                if(!capturesMouse(frame, node, operations)){
                    yield retainedMouseOutput(node, port);
                }
                AdvancedGraphDocument.Value val = frame.cachedOutput(node, port);
                if (val != null) yield val;
                String input = mouseInput(node.source());
                if ("active".equals(port)) {
                    yield AdvancedGraphDocument.Value.bool(
                            controller != null && controller.isMouseInputActive(input));
                }
                yield AdvancedGraphDocument.Value.number(
                        controller == null ? 0.0D : controller.getMouseInputValue(input));
            }
            case "event_key" -> frame.cachedOutput(node, "pressed") == null
                    ? AdvancedGraphDocument.Value.bool(false) : frame.cachedOutput(node, "pressed");
            case "event_graph_ready" -> frame.cachedOutput(node, "ready") == null
                    ? AdvancedGraphDocument.Value.bool(false) : frame.cachedOutput(node, "ready");
            case "event_channel_change", "event_redstone_change", "event_variable_change" -> {
                AdvancedGraphDocument.Value val = frame.cachedOutput(node, "value");
                yield val == null ? AdvancedGraphDocument.Value.number(0) : val;
            }
            case "event_physical_interaction" -> state.getOrDefault(
                    physicalInteractionStateKey(node, port),
                    defaultValue(AdvancedGraphCatalog.outputs(node.source()).get(port)));
            case "watch_chat" -> {
                AdvancedGraphDocument.Value fallback = state.getOrDefault(node.id() + ":value",
                        persistentOutputOr(node, "value", AdvancedGraphDocument.Value.list(new CompoundTag())));
                yield currentEventPlayerId == null ? interactionOutputs.valueOrDefault(node.portKey("value"), fallback) : fallback;
            }
            case "event_named_controller" -> {
                AdvancedGraphDocument.Value val = frame.cachedOutput(node, "data");
                yield val == null
                        ? state.getOrDefault(namedCtrlEventStateKey(node),
                        AdvancedGraphDocument.Value.number(0))
                        : val;
            }
            case "function_call" -> {
                if (AdvancedGraphFunctions.isArgumentPort(port)) {
                    yield frame.value(node, AdvancedGraphFunctions.externalPort(port), operations);
                }
                String returnPort = AdvancedGraphFunctions.returnPort(port);
                if (node.inputTypes().containsKey(returnPort)) {
                    yield frame.value(node, returnPort, operations);
                }
                yield AdvancedGraphDocument.Value.number(0);
            }
            case "acc_display_compute_module_stats" -> new AdvancedGraphDocument.Value("target", node.data().getCompound("TargetData").copy());
            case "advanced_hud_element", "acc_display_widget", "acc_hologram_widget" -> {
                if("widget".equals(port) && "widget".equals(node.outputTypes().get(port))){
                    yield widgetValue(frame, node, operations);
                }
                for(var raw : node.data().getList("WidgetElements", Tag.TAG_COMPOUND)){
                    var elm = (CompoundTag)raw;
                    if(!AdvancedHudDropdown.TYPE.equals(elm.getString("Type")) || !port.equals(elm.getString("ValuePort"))) continue;
                    var key = dropdownSelection(node, port);
                    var option = key == null ? null : DropdownOptions.find(
                            AdvancedHudDropdown.options(elm, input -> frame.value(node, input, operations)), key.asString());
                    yield option == null ? new AdvancedGraphDocument.Value("any", new CompoundTag()) : fromLibraryValue(option.value());
                }
                if(com.rieno.gadgetsandgizmos.lib.graph.HudInteractionPorts.isValueType(node.data(), port, "text_input")){
                    AdvancedGraphDocument.Value unset = new AdvancedGraphDocument.Value("any", new CompoundTag());
                    yield interactionOutputs.valueOrDefault(node.portKey(port), state.getOrDefault(node.id() + ":hud:" + port, unset));
                }
                String type = AdvancedGraphCatalog.outputs(node.source()).get(port);
                AdvancedGraphDocument.Value fallback = "boolean".equals(type)
                        ? AdvancedGraphDocument.Value.bool(false)
                        : "string".equals(type) ? AdvancedGraphDocument.Value.string("")
                        : AdvancedGraphDocument.Value.number(0);
                AdvancedGraphDocument.Value val = state.getOrDefault(node.id() + ":hud:" + port, fallback);
                yield currentEventPlayerId == null
                        ? interactionOutputs.valueOrDefault(node.portKey(port), val) : val;
            }
            case "ship_tracker" -> controller == null
                    ? defaultShipTrackingValue(port)
                    : controller.getShipTrackingValue(node.id(),
                            frame.value(node, "filter", operations).asString(),
                            frame.value(node, "tracking_distance", operations).asNumber(), port);
            case "control_camera" -> AdvancedGraphDocument.Value.target(
                    com.rieno.gadgetsandgizmos.content.BoundGlassesCamera.selection(node.source(),
                            frame.value(node, "target", operations)).copy());
            case "camera" -> CameraGraphNodes.value(controller, node.source(), port,
                    key -> frame.value(node, key, operations), simulationOnly);
            case "portable_tracker" -> controller == null
                    ? defaultPortableTrackingValue(port)
                    : controller.getGogglesTrackingValue(node.data().getString("GogglesPair"), port);
            case "controller_tracker" -> controller == null
                    ? defaultPortableTrackingValue(port)
                    : controller.getPortableTrackingValue(port);
            case "profiler_fps", "profiler_mspt", "profiler_tps", "profiler_frametime" ->
                    AdvancedGraphDocument.Value.number(
                            controller == null ? 0.0D : controller.getGraphProfilerValue(node.type()));
            case "event_delta_time" -> AdvancedGraphDocument.Value.number(currentDeltaTimeSeconds);
            case "display_link_input" -> controller == null ? defaultValue(node.outputTypes().get(port))
                    : controller.readDisplayLinkInput(node.source(), port);
            case "display_link_output" -> state.getOrDefault(node.id() + ":display_link_success", AdvancedGraphDocument.Value.bool(false));
            case "get_block_data" -> controller.getGraphTargetData(node.source(), port);
            case "set_block_data" -> {
                if ("success".equals(port)) {
                    AdvancedGraphDocument.Value val = frame.cachedOutput(node, "success");
                    yield val == null ? AdvancedGraphDocument.Value.bool(false) : val;
                }
                yield AdvancedGraphDocument.Value.number(0);
            }
            case "acc_display_mode" -> {
                AdvancedGraphDocument.Value modeValue = frame.cachedOutput(node, port);
                if (modeValue != null) {
                    yield modeValue;
                }
                if ("mode".equals(port) && controller != null) {
                    yield controller.getGraphTargetData(node.source(), "display_mode");
                }
                yield "success".equals(port)
                        ? AdvancedGraphDocument.Value.bool(false)
                        : AdvancedGraphDocument.Value.string("");
            }
            case "request_worker_task" -> {
                if ("request".equals(port)) {
                    yield state.getOrDefault(workerRequestKey(node), AdvancedGraphDocument.Value.string(""));
                }
                if ("failure_reason".equals(port)) {
                    yield state.getOrDefault(workerFailureKey(node), AdvancedGraphDocument.Value.string("none"));
                }
                yield AdvancedGraphDocument.Value.number(0);
            }
            // ------------------------------------LOGIC / MATH------------------------------------
            case "not" -> AdvancedGraphDocument.Value.bool(!frame.value(node, "value", operations).asBoolean());
            case "and" -> AdvancedGraphDocument.Value.bool(frame.value(node, "a", operations).asBoolean()
                    && frame.value(node, "b", operations).asBoolean());
            case "or" -> AdvancedGraphDocument.Value.bool(frame.value(node, "a", operations).asBoolean()
                    || frame.value(node, "b", operations).asBoolean());
            case "xor" -> AdvancedGraphDocument.Value.bool(GraphLogic.xor(
                    frame.value(node, "a", operations).asBoolean(), frame.value(node, "b", operations).asBoolean()));
            case "nor" -> AdvancedGraphDocument.Value.bool(GraphLogic.nor(
                    frame.value(node, "a", operations).asBoolean(), frame.value(node, "b", operations).asBoolean()));
            case "nand" -> AdvancedGraphDocument.Value.bool(GraphLogic.nand(
                    frame.value(node, "a", operations).asBoolean(), frame.value(node, "b", operations).asBoolean()));
            case "xnor" -> AdvancedGraphDocument.Value.bool(GraphLogic.xnor(
                    frame.value(node, "a", operations).asBoolean(), frame.value(node, "b", operations).asBoolean()));
            case "compare" -> AdvancedGraphDocument.Value.bool(compare(
                    frame.value(node, "a", operations),
                    frame.value(node, "b", operations),
                    frame.value(node, "operator", operations).asString()));
            case "add" -> numberBinary(frame, node, operations, (a, b) -> a + b);
            case "subtract" -> numberBinary(frame, node, operations, (a, b) -> a - b);
            case "multiply" -> numberBinary(frame, node, operations, (a, b) -> a * b);
            case "divide" -> numberBinary(frame, node, operations, (a, b) -> b == 0 ? 0 : a / b);
            case "modulo" -> numberBinary(frame, node, operations, (a, b) -> b == 0 ? 0 : a % b);
            case "min" -> numberBinary(frame, node, operations, Math::min);
            case "max" -> numberBinary(frame, node, operations, Math::max);
            case "average" -> AdvancedGraphDocument.Value.number(
                    (frame.value(node, "a", operations).asNumber()
                            + frame.value(node, "b", operations).asNumber()) / 2.0D);
            case "absolute" -> AdvancedGraphDocument.Value.number(Math.abs(frame.value(node, "value", operations).asNumber()));
            case "sin" -> AdvancedGraphDocument.Value.number(AdvancedGraphCatalog.angleUnit(node.source()).sin(frame.value(node, "value", operations).asNumber()));
            case "cos" -> AdvancedGraphDocument.Value.number(AdvancedGraphCatalog.angleUnit(node.source()).cos(frame.value(node, "value", operations).asNumber()));
            case "math_sqrt" -> AdvancedGraphDocument.Value.number(
                    Math.sqrt(frame.value(node, "In", operations).asNumber()));
            case "math_tan" -> AdvancedGraphDocument.Value.number(
                    AdvancedGraphCatalog.angleUnit(node.source()).tan(frame.value(node, "In", operations).asNumber()));
            case "math_acos" -> AdvancedGraphDocument.Value.number(
                    AdvancedGraphCatalog.angleUnit(node.source()).acos(frame.value(node, "In", operations).asNumber()));
            case "math_asin" -> AdvancedGraphDocument.Value.number(
                    AdvancedGraphCatalog.angleUnit(node.source()).asin(frame.value(node, "In", operations).asNumber()));
            case "math_atan" -> AdvancedGraphDocument.Value.number(
                    AdvancedGraphCatalog.angleUnit(node.source()).atan(frame.value(node, "In", operations).asNumber()));
            case "math_atan2" -> AdvancedGraphDocument.Value.number(AdvancedGraphCatalog.angleUnit(node.source()).atan2(
                    frame.value(node, "Y", operations).asNumber(),
                    frame.value(node, "X", operations).asNumber()));
            case "math_power" -> AdvancedGraphDocument.Value.number(Math.pow(
                    frame.value(node, "Base", operations).asNumber(),
                    frame.value(node, "Exp", operations).asNumber()));
            case "math_exp" -> AdvancedGraphDocument.Value.number(
                    Math.exp(frame.value(node, "In", operations).asNumber()));
            case "math_ln" -> AdvancedGraphDocument.Value.number(
                    Math.log(frame.value(node, "In", operations).asNumber()));
            case "math_log" -> AdvancedGraphDocument.Value.number(
                    Math.log(frame.value(node, "In", operations).asNumber())
                            / Math.log(frame.value(node, "Base", operations).asNumber()));
            case "math_average" -> AdvancedGraphNodeOperations.movingAverage(
                    state, node.id(), frame.value(node, "In", operations).asNumber(),
                    frame.value(node, "Samples", operations).asNumber());
            case "math_delta" -> AdvancedGraphNodeOperations.valueDelta(
                    state, node.id(), frame.value(node, "In", operations).asNumber());
            case "math_peak_tracker" -> AdvancedGraphNodeOperations.peak(
                    state, node.id(), frame.value(node, "In", operations).asNumber(), port);
            case "round" -> AdvancedGraphDocument.Value.number(Math.round(frame.value(node, "value", operations).asNumber()));
            case "floor" -> AdvancedGraphDocument.Value.number(Math.floor(frame.value(node, "value", operations).asNumber()));
            case "ceil" -> AdvancedGraphDocument.Value.number(Math.ceil(frame.value(node, "value", operations).asNumber()));
            case "-x" -> AdvancedGraphDocument.Value.number(-frame.value(node, "value", operations).asNumber());
            case "lerp" -> {
                AdvancedGraphDocument.Value val = state.get(node.id() + ":lerp");
                yield val != null ? val : AdvancedGraphDocument.Value.number(numberInput(frame, node, "a", 0, operations));
            }
            case "data_branch" -> inferBodyOverride(frame.value(node,
                    frame.value(node, "condition", operations).asBoolean() ? "true" : "false", operations));
            case "switch" -> {
                if (!AdvancedGraphCatalog.switchDataMode(node.source())) {
                    yield AdvancedGraphDocument.Value.number(0);
                }
                int selector = (int) Math.floor(frame.value(node, "selector", operations).asNumber());
                String selected = node.inputTypes().containsKey("case_" + selector)
                        ? "case_" + selector : "default";
                yield "value".equals(port)
                        ? inferBodyOverride(
                                frame.value(node, selected, operations))
                        : AdvancedGraphDocument.Value.number(0);
            }
            case "reroute", "event_value_change" -> frame.value(node, "value", operations);
            case "edge_detector" -> edgeDetector(frame, node, port, operations);
            // ------------------------------------COLLECTIONS------------------------------------
            case "list_create" -> {
                CompoundTag values = new CompoundTag();
                int idx = 0;
                for (Map.Entry<String, String> input : AdvancedGraphCatalog.inputs(node.source()).entrySet()) {
                    if ("exec".equals(input.getValue())) {
                        continue;
                    }
                    values.put(Integer.toString(idx++),
                            frame.value(node, input.getKey(), operations).toTag());
                }
                yield AdvancedGraphDocument.Value.list(values);
            }
            case "list_get" -> {
                AdvancedGraphDocument.Value list = frame.value(node, "list", operations);
                yield listValue(list, frame.value(node, "index", operations).asNumber());
            }
            case "arr_get" -> AdvancedGraphNodeOperations.get(
                    frame.value(node, "Arr", operations),
                    frame.value(node, "Index", operations).asNumber());
            case "arr_shuffle" -> AdvancedGraphNodeOperations.shuffle(frame.value(node, "Arr", operations));
            case "arr_sort" -> AdvancedGraphNodeOperations.sort(frame.value(node, "Arr", operations), false);
            case "arr_slice" -> AdvancedGraphNodeOperations.slice(
                    frame.value(node, "Arr", operations),
                    frame.value(node, "Start", operations).asNumber(),
                    frame.value(node, "End", operations).asNumber());
            case "arr_append_arr" -> AdvancedGraphNodeOperations.append(
                    frame.value(node, "Source", operations),
                    frame.value(node, "Append", operations));
            case "collection_merge" -> AdvancedGraphNodeOperations.merge(
                    frame.value(node, "A", operations), frame.value(node, "B", operations));
            case "arr_add" -> AdvancedGraphNodeOperations.add(
                    frame.value(node, "Arr", operations), frame.value(node, "Item", operations), false);
            case "arr_add_unique" -> AdvancedGraphNodeOperations.add(
                    frame.value(node, "Arr", operations), frame.value(node, "Item", operations), true);
            case "arr_insert" -> AdvancedGraphNodeOperations.insert(
                    frame.value(node, "Arr", operations), frame.value(node, "Item", operations),
                    frame.value(node, "Index", operations).asNumber());
            case "arr_remove" -> AdvancedGraphNodeOperations.remove(
                    frame.value(node, "Arr", operations),
                    frame.value(node, "Index", operations).asNumber());
            case "arr_clear" -> AdvancedGraphNodeOperations.slice(
                    frame.value(node, "Arr", operations), 0.0D, 0.0D);
            case "arr_find" -> AdvancedGraphDocument.Value.number(AdvancedGraphNodeOperations.find(
                    frame.value(node, "Arr", operations), frame.value(node, "Item", operations)));
            case "arr_contains" -> AdvancedGraphDocument.Value.bool(AdvancedGraphNodeOperations.find(
                    frame.value(node, "Arr", operations), frame.value(node, "Item", operations)) >= 0);
            case "arr_length" -> AdvancedGraphDocument.Value.number(
                    AdvancedGraphNodeOperations.length(frame.value(node, "Arr", operations)));
            case "arr_last_index" -> AdvancedGraphDocument.Value.number(
                    AdvancedGraphNodeOperations.length(frame.value(node, "Arr", operations)) - 1);
            case "arr_sort_desc" -> AdvancedGraphNodeOperations.sort(
                    frame.value(node, "Arr", operations), true);
            case "arr_filter" -> AdvancedGraphNodeOperations.filter(
                    frame.value(node, "Array", operations),
                    frame.value(node, "Key", operations).asString(),
                    frame.value(node, "Value", operations),
                    frame.value(node, "Operation", operations).asString());
            case "map_create" -> {
                if (AdvancedGraphCatalog.isDynamicConstructor(node.source())) {
                    CompoundTag values = new CompoundTag();
                    List<String> order = new ArrayList<>();
                    for (Map.Entry<String, String> input : AdvancedGraphCatalog.inputs(node.source()).entrySet()) {
                        if ("exec".equals(input.getValue())) {
                            continue;
                        }
                        String key = AdvancedGraphCatalog.constructorInputLabel(node.source(), input.getKey());
                        values.put(key, frame.value(node, input.getKey(), operations).toTag());
                        order.add(key);
                    }
                    yield AdvancedGraphDocument.Value.map(values, order);
                }
                CompoundTag values = new CompoundTag();
                values.put(frame.value(node, "key", operations).asString(),
                        frame.value(node, "value", operations).toTag());
                yield AdvancedGraphDocument.Value.map(values);
            }
            case "map_get" -> dataValue(
                    frame.value(node, "map", operations).readPayload(),
                    frame.value(node, "key", operations).asString());
            case "split_list", "json_split", "break_out" ->
                    structuredValue(frame.value(node, "value", operations), port);
            // ------------------------------------TEXT------------------------------------
            case "string_concat" -> AdvancedGraphDocument.Value.string(
                    node.textJoin.join(
                            input -> valueText(frame.value(node, input, operations))));
            case "split_string" -> splitString(
                    frame.value(node, "string", operations).asString(),
                    frame.value(node, "delimiter", operations).asString(),
                    frame.value(node, "mode", operations).asString());
            case "str_split" -> AdvancedGraphNodeOperations.split(
                    frame.value(node, "In", operations).asString(),
                    frame.value(node, "Split On", operations).asString());
            case "str_reverse" -> AdvancedGraphDocument.Value.string(
                    new StringBuilder(frame.value(node, "In", operations).asString()).reverse().toString());
            case "str_append" -> AdvancedGraphDocument.Value.string(
                    frame.value(node, "Source", operations).asString()
                            + frame.value(node, "Separator", operations).asString()
                            + frame.value(node, "Text", operations).asString());
            case "str_prepend" -> AdvancedGraphDocument.Value.string(
                    frame.value(node, "Text", operations).asString()
                            + frame.value(node, "Separator", operations).asString()
                            + frame.value(node, "Source", operations).asString());
            case "str_trim" -> AdvancedGraphDocument.Value.string(
                    frame.value(node, "In", operations).asString().strip());
            case "str_replace" -> AdvancedGraphDocument.Value.string(
                    AdvancedGraphNodeOperations.replace(
                            frame.value(node, "In", operations).asString(),
                            frame.value(node, "Find", operations).asString(),
                            frame.value(node, "Replace", operations).asString()));
            case "str_length" -> AdvancedGraphDocument.Value.number(
                    frame.value(node, "In", operations).asString().codePointCount(
                            0, frame.value(node, "In", operations).asString().length()));
            case "str_contains" -> AdvancedGraphDocument.Value.bool(
                    frame.value(node, "In", operations).asString()
                            .contains(frame.value(node, "Search", operations).asString()));
            case "str_starts_with" -> AdvancedGraphDocument.Value.bool(
                    frame.value(node, "In", operations).asString()
                            .startsWith(frame.value(node, "Prefix", operations).asString()));
            case "str_ends_with" -> AdvancedGraphDocument.Value.bool(
                    frame.value(node, "In", operations).asString()
                            .endsWith(frame.value(node, "Suffix", operations).asString()));
            case "str_upper" -> AdvancedGraphDocument.Value.string(
                    frame.value(node, "In", operations).asString().toUpperCase(java.util.Locale.ROOT));
            case "str_lower" -> AdvancedGraphDocument.Value.string(
                    frame.value(node, "In", operations).asString().toLowerCase(java.util.Locale.ROOT));
            case "str_parse_array" -> AdvancedGraphNodeOperations.split(
                    frame.value(node, "In", operations).asString(),
                    frame.value(node, "Delimiter", operations).asString());
            case "str_join_array" -> AdvancedGraphDocument.Value.string(AdvancedGraphNodeOperations.join(
                    frame.value(node, "Array", operations),
                    frame.value(node, "Separator", operations).asString()));
            case "str_regex" -> AdvancedGraphNodeOperations.regex(
                    frame.value(node, "In", operations).asString(),
                    frame.value(node, "Pattern", operations).asString(), port);
            case "substring" -> AdvancedGraphDocument.Value.string(substring(
                    frame.value(node, "string", operations).asString(),
                    frame.value(node, "start_index", operations).asNumber(),
                    frame.value(node, "end_index", operations).asNumber()));
            case "find_in_string" -> AdvancedGraphDocument.Value.number(findInString(
                    frame.value(node, "string", operations).asString(),
                    frame.value(node, "search", operations).asString()));
            case "convert_type" -> convertNodeValue(
                    frame.value(node, "value", operations),
                    node.data().getString("OutputType"));
            case "validate_number" -> {
                double val = frame.value(node, "value", operations).asNumber();
                yield "valid".equals(port) ? AdvancedGraphDocument.Value.bool(Double.isFinite(val))
                        : AdvancedGraphDocument.Value.number(Double.isFinite(val) ? val : 0);
            }
            case "clamp" -> AdvancedGraphDocument.Value.number(Mth.clamp(
                    frame.value(node, "value", operations).asNumber(),
                    frame.value(node, "min", operations).asNumber(),
                    frame.value(node, "max", operations).asNumber()));
            case "map_range" -> {
                double val = frame.value(node, "value", operations).asNumber();
                double inMin = frame.value(node, "in_min", operations).asNumber();
                double inMax = frame.value(node, "in_max", operations).asNumber();
                double outMin = frame.value(node, "out_min", operations).asNumber();
                double outMax = frame.value(node, "out_max", operations).asNumber();
                yield AdvancedGraphDocument.Value.number(
                        mapRange(val, inMin, inMax, outMin, outMax));
            }
            case "deadzone" -> {
                double val = frame.value(node, "value", operations).asNumber();
                double start = frame.value(node, "start", operations).asNumber();
                double resist = Math.abs(frame.value(node, "resist", operations).asNumber());
                yield AdvancedGraphDocument.Value.number(deadzone(val, start, resist));
            }
            // ------------------------------------CONTROL STATE------------------------------------
            case "step_response" -> {
                double target = frame.value(node, "value", operations).asNumber();
                double step = Math.abs(frame.value(node, "step", operations).asNumber());
                String key = node.id() + ":step";
                double prev = state.getOrDefault(key, AdvancedGraphDocument.Value.number(0)).asNumber();
                AdvancedGraphDocument.Value val = AdvancedGraphDocument.Value.number(
                        step <= 0 ? target : Mth.clamp(target, prev - step, prev + step));
                state.put(key, val);
                yield val;
            }
            case "smoothing" -> {
                double val = !frame.recordLiveValues || recentlyPulsed(node) ? frame.value(node, "value", operations).asNumber() : 0;
                double amount = node.hasInput("amount") || node.defaultValue("amount") != null
                        ? frame.value(node, "amount", operations).asNumber() : DEFAULT_SMOOTHING_AMOUNT;
                String stateKey = node.id() + ":smooth";
                double prev = state.getOrDefault(stateKey, AdvancedGraphDocument.Value.number(val)).asNumber();
                AdvancedGraphDocument.Value smoothed = AdvancedGraphDocument.Value.number(
                        smoothValue(prev, val, amount));
                state.put(stateKey, smoothed);
                yield smoothed;
            }
            case "ramp" -> {
                yield state.getOrDefault(node.id() + ":ramp", AdvancedGraphDocument.Value.number(0));
            }
            case "curve" -> curveOutput(frame, node, operations);
            case "sr_latch" -> state.getOrDefault(node.id() + ":state",
                    persistentOutputOr(node, "state", AdvancedGraphDocument.Value.bool(false)));
            case "flip_flop", "latch" -> state.getOrDefault(node.id() + ":value",
                    persistentOutputOr(node, "value", AdvancedGraphDocument.Value.bool(false)));
            case "count" -> state.getOrDefault(node.id() + ":value",
                    persistentOutputOr(node, "value", AdvancedGraphDocument.Value.number(0)));
            case "bounded_loop", "do_n" -> state.getOrDefault(node.id() + ":index", AdvancedGraphDocument.Value.number(0));
            case "timer" -> AdvancedGraphDocument.Value.number(timerElapsed(node));
            case "pid" -> AdvancedGraphDocument.Value.number(pidValue(frame, node, operations));
            case "lqr_controller" -> AdvancedGraphDocument.Value.number(LqrControllerMath.control(
                    frame.value(node, "target", operations).asNumber(),
                    frame.value(node, "actual", operations).asNumber(),
                    frame.value(node, "gain", operations).asNumber(),
                    frame.value(node, "feed_forward", operations).asNumber(),
                    frame.value(node, "min", operations).asNumber(),
                    frame.value(node, "max", operations).asNumber()));
            case "adrc" -> adrcValue(frame, node, port, operations);
            case "adrc_nth_order" -> adrcNthOrderValue(frame, node, port, operations);
            // ------------------------------------VECTORS / ROTATION------------------------------------
            case "vector_multiply" -> AdvancedGraphMathValues.vector(
                    AdvancedGraphMathValues.vector(frame.value(node, "a", operations)).multiply(
                            AdvancedGraphMathValues.vector(frame.value(node, "b", operations))));
            case "vector_subtract" -> AdvancedGraphMathValues.vector(
                    AdvancedGraphMathValues.vector(frame.value(node, "a", operations)).subtract(
                            AdvancedGraphMathValues.vector(frame.value(node, "b", operations))));
            case "vector_add" -> AdvancedGraphMathValues.vector(
                    AdvancedGraphMathValues.vector(frame.value(node, "a", operations)).add(
                            AdvancedGraphMathValues.vector(frame.value(node, "b", operations))));
            case "vector_invert" -> AdvancedGraphMathValues.vector(
                    AdvancedGraphMathValues.vector(frame.value(node, "value", operations)).invert());
            case "vector_magnitude" -> AdvancedGraphDocument.Value.number(
                    AdvancedGraphMathValues.vector(frame.value(node, "value", operations)).magnitude());
            case "vector_difference" -> AdvancedGraphMathValues.vector(
                    AdvancedGraphMathValues.vector(frame.value(node, "a", operations)).difference(
                            AdvancedGraphMathValues.vector(frame.value(node, "b", operations))));
            case "vector_distance" -> AdvancedGraphDocument.Value.number(
                    AdvancedGraphMathValues.vector(frame.value(node, "a", operations)).distance(
                            AdvancedGraphMathValues.vector(frame.value(node, "b", operations))));
            case "quaternion_to_euler", "quaternion_to_tait_bryan", "euler_to_quaternion",
                    "tait_bryan_to_quaternion", "euler_to_tait_bryan", "tait_bryan_to_euler" ->
                    executeLibraryNode(frame, node, port, operations);
            case "random", "random_int", "random_float_in_range", "random_int_in_range" -> {
                long seed = controller.getBlockPos().asLong() ^ node.id().hashCode()
                        ^ (controller.getLevel() == null ? 0 : controller.getLevel().getGameTime());
                double val = switch (node.type()) {
                    case "random_int" -> AdvancedGraphRandom.randomInt(seed,
                            frame.value(node, "max", operations).asNumber());
                    case "random_float_in_range" -> AdvancedGraphRandom.randomFloatInRange(seed,
                            frame.value(node, "min", operations).asNumber(),
                            frame.value(node, "max", operations).asNumber());
                    case "random_int_in_range" -> AdvancedGraphRandom.randomIntInRange(seed,
                            frame.value(node, "min", operations).asNumber(),
                            frame.value(node, "max", operations).asNumber());
                    default -> AdvancedGraphRandom.randomFloat(seed);
                };
                yield AdvancedGraphDocument.Value.number(val);
            }
            default -> executeLibraryNode(frame, node, port, operations);
            };
            frame.seedOutput(node, port, res);
            return res;
        } finally {
            if(sample != null) sample.endNode();
            frame.endOutput(node, port);
        }
    }

    @Nullable String luaNode(UUID source){
        return luaScripts == null ? null : luaScripts.keyFor(source);
    }

    boolean draftTerminalInput(String node, ServerPlayer player, com.rieno.gadgetsandgizmos.lib.script.ScriptInput input){
        if(!simulationOnly || luaScripts == null || luaScripts.terminal(node) == null) return false;
        var reference = luaScripts.reference(node);
        if(reference == null) return false;
        return com.rieno.gadgetsandgizmos.lib.display.VirtualDisplaySources.input(player.serverLevel().getServer(),
                fromLibraryValue(reference).readPayload(), player, input);
    }

    // Close removed computers immediately when the host deletes their graph instances
    public void pruneLuaScripts(AdvancedGraphDocument graph){
        if(luaScripts == null) return;
        var program = CompiledProgram.compile(graph, AdvancedGraphFunctions.expandForRuntime(graph));
        var retained = new HashSet<String>();
        for(var node : program.nodes().values()) if("createthrusters:lua".equals(node.type())) retained.add(node.id());
        luaScripts.retain(retained);
    }

    // Submit immutable port snapshots and return completions through the graph event queue
    private void tickLuaScripts(CompiledProgram program){
        Set<String> retained = program.luaNodeIds;
        Frame frame = null;
        for(NodeInstruction node : program.luaNodes){
            if(frame == null) frame = new Frame(program);
            submitLuaScript(frame, node, false);
        }
        if(luaScripts == null) return;
        luaScripts.retain(retained);
        if(retained.isEmpty()){ luaScripts.close(); luaScripts = null; return; }
        Frame completedFrame = frame;
        luaScripts.tick((id, res) -> {
            NodeInstruction node = program.node(id);
            if(node == null) return;
            if(res.executed()) node.outputTypes().forEach((port, type) -> {
                if("exec".equals(type) || Set.of("valid", "error", "busy", LuaGraphNode.INSTANCE).contains(port)) return;
                GraphValue val = res.outputs().get(port);
                state.put(id + ":lua:" + port, val == null ? luaDefault(type) : fromLibraryValue(val));
            });
            state.put(id + ":lua:busy", AdvancedGraphDocument.Value.bool(luaScripts.busy(id)));
            state.put(id + ":lua:valid", AdvancedGraphDocument.Value.bool(res.valid()));
            state.put(id + ":lua:error", AdvancedGraphDocument.Value.string(res.error()));
            node.outputTypes().forEach((port, type) -> {
                if(!"exec".equals(type)) completedFrame.seedStateOutput(node, port, luaOutput(node, port));
            });
        }, (id, pulse) -> {
            CompoundTag data = new CompoundTag(), outputs = new CompoundTag();
            data.putString("Port", pulse.port());
            pulse.outputs().forEach((name, val) -> outputs.put(name, fromLibraryValue(val).toTag()));
            data.put("Outputs", outputs);
            eventScheduler.enqueue(event("lua_exec:" + id, AdvancedGraphDocument.Value.map(data), null));
        }, (id, change) -> {
            NodeInstruction node = program.node(id);
            if(node == null) return;
            com.rieno.gadgetsandgizmos.lib.script.ScriptPorts.programmatic(node.data(), change.name(), change.output(), change.execution(), change.remove(), change.declaration());
            controller.changeLuaPort(node.data().getString(com.rieno.gadgetsandgizmos.lib.script.ScriptFunction.REFERENCE), change);
            refreshLuaPorts(node, program);
            putLiveOutput(id + ":" + com.rieno.gadgetsandgizmos.lib.script.ScriptPorts.PORT,
                    AdvancedGraphDocument.Value.map(com.rieno.gadgetsandgizmos.lib.script.ScriptPorts.snapshot(node.data())));
        }, (id, change) -> {
            NodeInstruction node = program.node(id);
            if(node == null) return;
            change.changed().forEach((port, value) -> {
                var val = fromLibraryValue(value); state.put(id + ":lua:" + port, val); completedFrame.seedStateOutput(node, port, val);
            });
            change.removed().forEach(port -> {
                var val = luaDefault("any"); state.put(id + ":lua:" + port, val); completedFrame.seedStateOutput(node, port, val);
            });
        });
        if(runtimeJournalObserved) for(String id : retained){
            var reference = luaScripts.reference(id);
            if(reference != null) putLiveOutput(id + ":" + LuaGraphNode.INSTANCE, fromLibraryValue(reference));
            var terminal = luaScripts.terminal(id);
            String key = id + ":" + com.rieno.gadgetsandgizmos.lib.script.ScriptTerminal.PORT;
            if(terminal != null) putLiveOutput(key, fromLibraryValue(terminal.toValue()));
            else if(liveOutputs.containsKey(key)) putLiveOutput(key, fromLibraryValue(com.rieno.gadgetsandgizmos.lib.graph.GraphValue.map(Map.of())));
        }
    }

    // Keep optional CC classes outside the graph runtime's class-loading path until requested
    private void refreshLuaPorts(NodeInstruction node, CompiledProgram program){
        var inputs = LuaGraphNode.ports(node.data(), false); var outputs = LuaGraphNode.ports(node.data(), true);
        if(inputs.equals(node.inputTypes) && outputs.equals(node.outputTypes)) return;
        node.inputTypes = inputs; node.outputTypes = outputs;
        node.scriptSchema = com.rieno.gadgetsandgizmos.lib.script.ScriptPorts.runtimeSchema(inputs, outputs);
        node.scriptInputPorts = inputs.entrySet().stream().filter(entry -> !"exec".equals(entry.getValue())).map(Map.Entry::getKey).toList();
        for(var script : program.luaNodes){ script.scriptInputs.clear(); script.scriptColorInputs.clear(); }
        node.inputPorts = inputs.keySet().toArray(String[]::new);
        node.inputs.clear(); node.defaults.clear(); node.connectedPorts.clear();
        CompiledProgram.compileInputs(node, program.nodes, node.scriptEdges.stream().filter(edge -> node.id().equals(edge.toNode())).toList());
        node.compileConnectedInputPorts(); node.execOutputPorts.clear(); node.execTargets.clear();
        Map<PortKey, List<AdvancedGraphDocument.Edge>> outgoing = new HashMap<>();
        for(var edge : node.scriptEdges) if(node.id().equals(edge.fromNode())) outgoing.computeIfAbsent(new PortKey(node.id(), edge.fromPort()), ignored -> new ArrayList<>()).add(edge);
        CompiledProgram.compileExecOutputs(node, program.nodes, outgoing);
        observationStructureChanged = true;
        presentationOutputs.clear(); retainedOutputs.clear();
        reconcileLivePorts(program);
    }

    // Keep color semantics when a generic script input is wired through reroutes
    private static boolean luaColorInput(NodeInstruction node, String port, Set<String> seen){
        if(!seen.add(node.id() + ":" + port)) return false;
        if("color".equals(node.inputTypes.get(port))) return true;
        if(node.inputs.get(port) instanceof EdgeExpression edge){
            if("color".equals(edge.from.outputTypes.get(edge.fromPort))) return true;
            if("reroute".equals(edge.from.type()) || edge.from.type().endsWith(":reroute")) return luaColorInput(edge.from, "value", seen);
        }
        return false;
    }

    // Keep optional CC classes outside the graph runtime's class-loading path until requested
    private void submitLuaScript(Frame frame, NodeInstruction node, boolean force){
        if(controller == null || controller.getLevel() == null || controller.getLevel().isClientSide) return;
        if(luaScripts == null) luaScripts = new ScriptSessions(controller.getLevel().getServer(), id ->
                com.rieno.gadgetsandgizmos.lib.config.LuaRuntimeConfig.useComputerCraft()
                        ? new com.rieno.gadgetsandgizmos.compat.computercraft.ComputerCraftLuaComputer(controller, id)
                        : AccLuaHost.create(controller, id));
        if(!documentLuaDefinitions && controller.isLuaFunctionDeleted(node.data().getString(com.rieno.gadgetsandgizmos.lib.script.ScriptFunction.REFERENCE))){ luaScripts.remove(node.id()); return; }
        try{
            if(!documentLuaDefinitions && controller.synchronizeLuaFunction(node.data().getString(com.rieno.gadgetsandgizmos.lib.script.ScriptFunction.REFERENCE), node.data())){
                refreshLuaPorts(node, frame.program);
            }
            String error = node.scriptValidation.validate(node.data());
            if(!error.isEmpty()) throw new IllegalArgumentException(error);
            int[] operations = new int[]{0};
            Map<String, GraphValue> inputs = node.scriptInputs.refresh(node.scriptInputPorts,
                    port -> frame.value(node, port, operations), (port, val) ->
                    node.scriptColorInputs.computeIfAbsent(port, key -> luaColorInput(node, key, new HashSet<>()))
                            ? new GraphValue("color", val.asNumber()) : "frequency".equals(val.type())
                            ? new GraphValue("frequency", com.rieno.gadgetsandgizmos.lib.graph.GraphDataNbt.fromCompound(val.readPayload()))
                            : toLibraryValue(val));
            String source = node.data().getString(LuaGraphNode.SOURCE);
            var prev = luaScripts.request(node.id());
            boolean changed = prev == null || !prev.source().equals(source);
            luaScripts.register(node.id(), source, inputs, node.scriptSchema.outputs(), !node.data().getBoolean(AdvancedLuaFunctions.LIBRARY_ONLY),
                    node.scriptSchema.execInputs(), node.scriptSchema.execOutputs());
            if(changed){
                state.put(node.id() + ":lua:valid", AdvancedGraphDocument.Value.bool(false));
                state.put(node.id() + ":lua:error", AdvancedGraphDocument.Value.string(""));
                node.outputTypes().forEach((port, type) -> {
                    if(!"exec".equals(type) && !Set.of("valid", "error", "busy", LuaGraphNode.INSTANCE).contains(port))
                        frame.seedStateOutput(node, port, luaOutput(node, port));
                });
            }
            state.put(node.id() + ":lua:busy", AdvancedGraphDocument.Value.bool(luaScripts.busy(node.id())));
        }catch(RuntimeException ex){
            luaScripts.remove(node.id());
            state.put(node.id() + ":lua:busy", AdvancedGraphDocument.Value.bool(false));
            state.put(node.id() + ":lua:valid", AdvancedGraphDocument.Value.bool(false));
            state.put(node.id() + ":lua:error", AdvancedGraphDocument.Value.string(ex.getMessage() == null ? "Cannot run script" : ex.getMessage()));
        }
    }

    private AdvancedGraphDocument.Value luaOutput(NodeInstruction node, String port){
        if(LuaGraphNode.INSTANCE.equals(port)){
            var reference = luaScripts == null ? null : luaScripts.reference(node.id());
            return reference == null ? AdvancedGraphDocument.Value.target(new CompoundTag()) : fromLibraryValue(reference);
        }
        if(!Set.of("valid", "error", "busy").contains(port)){
            var value = luaScripts == null ? null : luaScripts.output(node.id(), port);
            return value == null ? luaDefault(node.outputTypes().getOrDefault(port, "any")) : fromLibraryValue(value);
        }
        return state.getOrDefault(node.id() + ":lua:" + port, luaDefault(node.outputTypes().getOrDefault(port, "any")));
    }

    private static AdvancedGraphDocument.Value luaDefault(String type){
        return fromLibraryValue(new GraphValue("color".equals(type) ? "number" : type, ScriptValues.defaultValue(type)));
    }

    // Run the library node
    private AdvancedGraphDocument.Value executeLibraryNode(
            Frame frame, NodeInstruction node, String requestedPort, int[] operations
    ) {
        GraphNodeExecutor executor = GraphApi.runtimes("createthrusters").get(node.type());
        AdvancedGraphDocument.Value fallback = requestedPort == null
                ? AdvancedGraphDocument.Value.number(0)
                : state.getOrDefault(node.id() + ":" + requestedPort,
                persistentOutputOr(node, requestedPort, AdvancedGraphDocument.Value.number(0)));
        if (executor == null) return fallback;
        Map<String, GraphValue> inputs = node.libraryInputs.refresh(node.libraryInputPorts,
                name -> frame.value(node, name, operations), (name, value) -> toLibraryValue(value));
        String statePrefix = node.id() + ":library:";
        GraphExecutionContext ctx = new GraphExecutionContext() {
            // Update the graph
            @Override public long tick() { return gameTime(); }
            @Override public boolean executionTriggered(){ return requestedPort == null; }
            @Override public String nodeId(){ return node.id(); }
            @Override public GraphValue configuration(String key){
                Tag val = node.source().data().get(key);
                if("TargetData".equals(key) && val instanceof CompoundTag target){
                    return com.rieno.gadgetsandgizmos.lib.graph.TargetGraphNodes.reference(target);
                }
                return val == null ? new GraphValue("any", null) : GraphValue.of(toLibraryRaw(val));
            }
            // Get the state
            @Override public GraphValue state(String key) {
                return toLibraryValue(state.get(statePrefix + key));
            }
            // Set the graph runtime state
            @Override public void state(String key, GraphValue val) {
                state.put(statePrefix + key, fromLibraryValue(val));
            }
            // Get the service
            @Override public <T> Optional<T> service(GraphServiceKey<T> key) {
                if(controller != null && com.rieno.gadgetsandgizmos.lib.control.ComputeClusterStats.SERVICE.equals(key))
                    return Optional.of(key.type().cast(controller));
                if(controller != null && com.rieno.gadgetsandgizmos.lib.graph.ComputeThermalNodes.SERVICE.equals(key)){
                    com.rieno.gadgetsandgizmos.lib.graph.ComputeThermalNodes.Source source = () ->
                            com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.telemetry(controller.getComputeModules());
                    return Optional.of(key.type().cast(source));
                }
                if(GraphHostServices.LEVEL.equals(key) && controller != null && controller.getLevel() != null){
                    return Optional.of(key.type().cast(controller.getLevel()));
                }
                if(controller != null && GraphHostServices.TARGETS.equals(key)){
                    com.rieno.gadgetsandgizmos.lib.graph.GraphTargetSource source = () -> controller.getAssignableTargets()
                            .stream().map(target -> com.rieno.gadgetsandgizmos.lib.graph.TargetGraphNodes.reference(target.toTag())).toList();
                    return Optional.of(key.type().cast(source));
                }
                if(GraphHostServices.COMMAND_EXECUTION.equals(key)){
                    com.rieno.gadgetsandgizmos.lib.graph.CommandExecutionPolicy policy =
                            com.rieno.gadgetsandgizmos.config.CTConfigs::commandNodesEnabled;
                    return Optional.of(key.type().cast(policy));
                }
                if(GraphHostServices.TIME.equals(key) && controller != null && controller.getLevel() != null){
                    var source = new com.rieno.gadgetsandgizmos.lib.time.TimeSource(
                            controller.getLevel()::getDayTime, java.time.Clock.systemDefaultZone());
                    return Optional.of(key.type().cast(source));
                }
                if(controller != null && GraphHostServices.NODE_OUTPUTS.equals(key)){
                    com.rieno.gadgetsandgizmos.lib.graph.GraphNodeOutputs outputs = id ->
                            com.rieno.gadgetsandgizmos.compat.flightcontrol.FlightControlCompatibility.outputs(controller, id);
                    return Optional.of(key.type().cast(outputs));
                }
                if (simulationOnly || !frame.recordLiveValues || controller == null || !GraphHostServices.BLOCK_ENTITY.equals(key)) {
                    return Optional.empty();
                }
                return Optional.of(key.type().cast(controller));
            }
        };
        Map<String, GraphValue> outputs = executor.execute(ctx, Map.copyOf(inputs));
        if (outputs != null) outputs.forEach((name, val) -> frame.seedOutput(node, name, fromLibraryValue(val)));
        AdvancedGraphDocument.Value res = requestedPort == null ? null : frame.cachedOutput(node, requestedPort);
        return res == null ? fallback : res;
    }

    // Capture the same bound elements and interaction values used by the display and HUD painters
    private AdvancedGraphDocument.Value widgetValue(Frame frame, NodeInstruction node, int[] operations){
        CompoundTag values = new CompoundTag();
        for(var entry : node.inputTypes().entrySet()){
            if(!"exec".equals(entry.getValue()) && !"target".equals(entry.getKey()))
                values.put(entry.getKey(), frame.value(node, entry.getKey(), operations).toTag());
        }
        for(var entry : node.outputTypes().entrySet()){
            if(!"exec".equals(entry.getValue()) && !"widget".equals(entry.getKey()))
                values.put(entry.getKey(), frame.output(node, entry.getKey(), operations).toTag());
        }
        java.util.function.Function<String, AdvancedGraphDocument.Value> ports = key -> values.contains(key, Tag.TAG_COMPOUND)
                ? AdvancedGraphDocument.Value.fromTag(values.getCompound(key)) : null;
        CompoundTag canvas = node.data().copy();
        if(controller != null && "acc_hologram_widget".equals(node.type())) controller.hologramPlane(node.id()).updateCanvas(canvas);
        canvas.put(com.rieno.gadgetsandgizmos.lib.graph.GraphWidgetValue.APPEARANCE,
                AdvancedDisplayWidgets.canvasAppearance(node.source(), controller == null ? null : controller.getLevel(),
                        "acc_display_widget".equals(node.type()) ? frame.value(node, "target", operations) : null));
        return fromLibraryValue(com.rieno.gadgetsandgizmos.lib.graph.GraphWidgetValue.capture(canvas, values,
                "acc_display_widget".equals(node.type()), elm -> {
                    CompoundTag resolved = AdvancedHudElementBinding.resolvedCopy(elm, ports);
                    if(AdvancedHudDropdown.TYPE.equals(elm.getString("Type"))){
                        var selected = dropdownSelection(node, elm.getString("ValuePort"));
                        if(selected != null) resolved.putString("SelectedKey", selected.asString());
                    }
                    if(AdvancedHudCameraSource.TYPE.equals(elm.getString("Type"))){
                        var ref = AdvancedHudCameraSource.reference(controller, node.source(), elm, ports);
                        if(ref != null) resolved.put("ViewReference", ref.toTag());
                    }
                    return resolved;
                }));
    }

    // Retain control identities alongside submitted values through preview regeneration
    private AdvancedGraphDocument.Value dropdownSelection(NodeInstruction node, String port){
        return interactionOutputs.valueOrDefault(node.portKey(port) + DROPDOWN_SELECTION_SUFFIX,
                state.get(node.id() + ":hud:" + port + ":key"));
    }

    // Convert the graph to library value
    public static GraphValue toLibraryValue(AdvancedGraphDocument.Value val) {
        if (val == null) return new GraphValue("any", null);
        var cached = val.libraryValue();
        if(cached != null) return cached;
        GraphValue converted = switch (val.type()) {
            case "number" -> GraphValue.number(val.asNumber());
            case "color" -> new GraphValue("color", val.asNumber());
            case "boolean" -> GraphValue.bool(val.asBoolean());
            case "string", "direction" -> GraphValue.string(val.asString());
            case "list" -> GraphValue.list(toLibraryList(val.readPayload()));
            case "map", "player" -> new GraphValue(val.type(), toLibraryMap(val));
            case "target" -> com.rieno.gadgetsandgizmos.lib.graph.TargetGraphNodes.reference(val.readPayload());
            case "frequency" -> new GraphValue(val.type(), toLibraryRawMap(val.readPayload()));
            case "image" -> com.rieno.gadgetsandgizmos.lib.graph.GraphImageValue.of(val.asString(), toLibraryRawMap(val.readPayload()));
            case "widget" -> com.rieno.gadgetsandgizmos.lib.graph.GraphWidgetValue.of(val.readPayload());
            default -> new GraphValue(val.type(), val.readPayload().toString());
        };
        val.libraryValue(converted);
        return converted;
    }

    // Create the graph from library value
    public static AdvancedGraphDocument.Value fromLibraryValue(GraphValue val) {
        if (val == null) return AdvancedGraphDocument.Value.number(0);
        return switch (val.type()) {
            case "number" -> AdvancedGraphDocument.Value.number(val.asNumber());
            case "color" -> AdvancedGraphDocument.Value.number(val.asNumber());
            case "boolean" -> AdvancedGraphDocument.Value.bool(val.asBoolean());
            case "direction" -> AdvancedGraphDocument.Value.direction(val.asString());
            case "string" -> AdvancedGraphDocument.Value.string(val.asString());
            case "list" -> AdvancedGraphDocument.Value.list(fromLibraryList(val.value()));
            case "map", "player" -> new AdvancedGraphDocument.Value(val.type(), fromLibraryMap(val.value()),
                    val.value() instanceof Map<?, ?> map ? map.keySet().stream().map(String::valueOf).toList() : List.of());
            case "target" -> AdvancedGraphDocument.Value.target(
                    val.value() instanceof com.rieno.gadgetsandgizmos.lib.graph.edit.GraphDataValue.CompoundValue
                            ? com.rieno.gadgetsandgizmos.lib.graph.TargetGraphNodes.payload(val)
                            : fromLibraryRawMap(val.value()));
            case "frequency" -> AdvancedGraphDocument.Value.frequency(val.value() instanceof com.rieno.gadgetsandgizmos.lib.graph.edit.GraphDataValue.CompoundValue data
                    ? com.rieno.gadgetsandgizmos.lib.graph.GraphDataNbt.toCompound(data) : fromLibraryRawMap(val.value()));
            case "image" -> new AdvancedGraphDocument.Value("image", fromLibraryRawMap(val.value()));
            case "widget" -> new AdvancedGraphDocument.Value("widget",
                    com.rieno.gadgetsandgizmos.lib.graph.GraphWidgetValue.payload(val));
            default -> AdvancedGraphDocument.Value.string(val.asString());
        };
    }

    // Convert the graph to library list
    private static List<Object> toLibraryList(CompoundTag payload) {
        List<String> keys = new ArrayList<>(payload.getAllKeys());
        keys.removeIf(key -> !key.chars().allMatch(Character::isDigit));
        keys.sort((first, second) -> Integer.compare(Integer.parseInt(first), Integer.parseInt(second)));
        List<Object> res = new ArrayList<>(keys.size());
        for (String key : keys) res.add(toLibraryEntry(payload.get(key)));
        return List.copyOf(res);
    }

    // Convert the graph to library map
    private static Map<String, Object> toLibraryMap(AdvancedGraphDocument.Value val){
        Map<String, Object> res = new LinkedHashMap<>();
        for(String key : val.entryOrder()) res.put(key, toLibraryEntry(val.readPayload().get(key)));
        return com.rieno.gadgetsandgizmos.lib.graph.GraphPortOrder.copy(res);
    }

    // Convert the graph to library entry
    private static Object toLibraryEntry(Tag tag) {
        if (isGraphValueTag(tag)) {
            CompoundTag compound = (CompoundTag) tag;
            return toLibraryValue(AdvancedGraphDocument.Value.fromTag(compound));
        }
        return toLibraryRaw(tag);
    }

    // Convert the graph to library raw map
    private static Map<String, Object> toLibraryRawMap(CompoundTag payload) {
        Map<String, Object> res = new LinkedHashMap<>();
        for (String key : payload.getAllKeys()) res.put(key, toLibraryRaw(payload.get(key)));
        return Map.copyOf(res);
    }

    // Convert the graph to library raw
    private static Object toLibraryRaw(Tag tag) {
        if (tag instanceof CompoundTag compound) return toLibraryRawMap(compound);
        if (tag instanceof ListTag list) {
            List<Object> res = new ArrayList<>(list.size());
            for (Tag entry : list) res.add(toLibraryRaw(entry));
            return List.copyOf(res);
        }
        if (tag instanceof net.minecraft.nbt.NumericTag num) return num.getAsDouble();
        return tag == null ? "" : tag.getAsString();
    }

    // Create the graph from library map
    private static CompoundTag fromLibraryMap(Object raw) {
        CompoundTag payload = new CompoundTag();
        if (raw instanceof Map<?, ?> values) values.forEach((key, entry) ->
                payload.put(String.valueOf(key), fromLibraryObject(entry).toTag()));
        return payload;
    }

    // Create the graph from library list
    private static CompoundTag fromLibraryList(Object raw) {
        CompoundTag payload = new CompoundTag();
        if (raw instanceof Iterable<?> values) {
            int idx = 0;
            for (Object entry : values) payload.put(Integer.toString(idx++), fromLibraryObject(entry).toTag());
        }
        return payload;
    }

    // Create the graph from library object
    private static AdvancedGraphDocument.Value fromLibraryObject(Object val) {
        if (val instanceof GraphValue graphValue) return fromLibraryValue(graphValue);
        if (val instanceof Boolean bool) return AdvancedGraphDocument.Value.bool(bool);
        if (val instanceof Number num) return AdvancedGraphDocument.Value.number(num.doubleValue());
        if (val instanceof Map<?, ?> map) return fromLibraryValue(GraphValue.map(map));
        if (val instanceof Iterable<?>) return AdvancedGraphDocument.Value.list(fromLibraryList(val));
        return AdvancedGraphDocument.Value.string(val == null ? "" : String.valueOf(val));
    }

    // Create the graph from library raw map
    private static CompoundTag fromLibraryRawMap(Object raw) {
        CompoundTag res = new CompoundTag();
        if (raw instanceof Map<?, ?> values) values.forEach((key, val) ->
                res.put(String.valueOf(key), fromLibraryRaw(val)));
        return res;
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                         LIBRARY NODES
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Create the graph from library raw
    private static Tag fromLibraryRaw(Object val) {
        if (val instanceof Map<?, ?>) return fromLibraryRawMap(val);
        if (val instanceof Iterable<?> values) {
            ListTag list = new ListTag();
            for (Object entry : values) list.add(fromLibraryRaw(entry));
            return list;
        }
        if (val instanceof Boolean bool) return ByteTag.valueOf(bool);
        if (val instanceof Number num) return DoubleTag.valueOf(num.doubleValue());
        return StringTag.valueOf(val == null ? "" : String.valueOf(val));
    }

    // Create the default value
    static AdvancedGraphDocument.Value defaultValue(String type) {
        return switch (type == null ? "" : type) {
            case "boolean" -> AdvancedGraphDocument.Value.bool(false);
            case "string" -> AdvancedGraphDocument.Value.string("");
            case "color" -> AdvancedGraphDocument.Value.number(0xFF25C6D8);
            case "direction" -> AdvancedGraphDocument.Value.direction("");
            case "frequency" -> AdvancedGraphDocument.Value.frequency(new CompoundTag());
            case "target" -> AdvancedGraphDocument.Value.target(new CompoundTag());
            case "player" -> new AdvancedGraphDocument.Value("player", new CompoundTag());
            case "widget" -> new AdvancedGraphDocument.Value("widget", new CompoundTag());
            case "list" -> AdvancedGraphDocument.Value.list(new CompoundTag());
            case "map" -> AdvancedGraphDocument.Value.map(new CompoundTag());
            default -> AdvancedGraphDocument.Value.number(0.0D);
        };
    }

    // Get the persistent output
    private static AdvancedGraphDocument.Value persistentOutputOr(
            NodeInstruction node, String port, AdvancedGraphDocument.Value fallback
    ) {
        AdvancedGraphDocument.Value persistent =
                AdvancedGraphPortState.persistentValue(node.source(), port, true);
        return persistent == null ? fallback : persistent;
    }

    // Map the range
    static double mapRange(double val, double inputMinimum, double inputMaximum,
                           double outputMinimum, double outputMaximum) {
        if (inputMaximum == inputMinimum) {
            return outputMinimum;
        }
        double clamped = Mth.clamp(val,
                Math.min(inputMinimum, inputMaximum),
                Math.max(inputMinimum, inputMaximum));
        double amount = (clamped - inputMinimum) / (inputMaximum - inputMinimum);
        return Mth.lerp(amount, outputMinimum, outputMaximum);
    }

    // Get the deadzone
    static double deadzone(double val, double start, double resist) {
        return Math.abs(val - start) < Math.abs(resist) ? start : val;
    }

    // Migrate retained variable values once, before normal shared execution resumes
    private void restoreSharedVariables(){
        if(simulationOnly || compiledGraph == null) return;
        runtimeState.entrySet().removeIf(entry -> {
            if(!entry.getKey().startsWith("variable:")) return false;
            String name = entry.getKey().substring("variable:".length());
            if(!compiledProgram.graph().variables().containsKey(name)) return false;
            compiledProgram.graph().variables().put(name, entry.getValue());
            return true;
        });
    }

    // Get the variable value
    private AdvancedGraphDocument.Value variableValue(CompiledProgram program, String variable) {
        AdvancedGraphDocument.Value initial = GraphValueMirrors.sample(
                compiledProgram.graph().variables(), variable, key -> program != compiledProgram,
                () -> program.graph().variables().getOrDefault(variable, AdvancedGraphDocument.Value.number(0)));
        if(state.evaluating()) initial = previewVariables.getOrDefault(variable, initial);
        return simulationOnly
                ? state.getOrDefault(variableStateKey(variable), initial) : initial;
    }

    // Keep execution-owned outputs available when a preview follows their data wires
    private boolean retainedPreviewOutput(NodeInstruction node, String port){
        if(AdvancedGraphCatalog.isPlayerInputType(node.type()) && "player".equals(node.outputTypes().get(port))) return true;
        if(simulationOnly && inactiveDraftAction(node)) return false;
        if(switch(node.type()){
            case "controller_channel_input", "gamepad_input", "local_redstone_input", "wireless_frequency_input",
                    "discovered_target_input", "linker_face_input" -> true;
            default -> simulationOnly && "get_block_data".equals(node.type());
        }) return false;
        NodeInstruction live = compiledProgram.node(node.id());
        if(live == null || !live.type().equals(node.type()) || !live.variable().equals(node.variable())
                || "exec".equals(node.outputTypes().get(port)) || "variable_get".equals(node.type())) return false;
        return (live == node || samePreviewNode(live.source(), node.source()))
                && (previewPlan == null || previewPlan.unchanged(node.id())) && snapshotPreviewOutput(node, port);
    }

    private static boolean snapshotPreviewOutput(NodeInstruction node, String port){
        if("compute_thermal_stats".equals(node.type()) || "compute_cluster_stats".equals(node.type()) || AdvancedGraphFunctions.CALL_TYPE.equals(node.type())) return false;
        if(com.rieno.gadgetsandgizmos.lib.graph.GraphWidgetValue.isGeneratedOutput(node.outputTypes(), port)) return false;
        if(com.rieno.gadgetsandgizmos.lib.graph.HudInteractionPorts.isValueType(node.data(), port, AdvancedHudDropdown.TYPE)) return false;
        AdvancedGraphCatalog.Definition definition = AdvancedGraphCatalog.get(node.type());
        if(definition != null && definition.stateful()) return true;
        if(definition != null && "flight_control".equals(definition.category())) return true;
        if(AdvancedGraphCatalog.isShipControlPassiveType(node.type())) return true;
        return node.type().startsWith("event_") && !"event_value_change".equals(node.type())
                || node.type().endsWith("_input") || node.type().endsWith("_tracker")
                || node.type().startsWith("profiler_")
                || switch(node.type()){
                    case "get_block_data", "camera", "scm_brain_debug", "math_average", "math_delta",
                         "math_peak_tracker", "pid", "adrc", "adrc_nth_order", "lqr", "edge_detector" -> true;
                    default -> false;
                };
    }

    private static boolean samePreviewNode(AdvancedGraphDocument.Node prev, AdvancedGraphDocument.Node node){
        return prev.type().equals(node.type()) && previewNodeData(prev).equals(previewNodeData(node));
    }

    private static CompoundTag previewNodeData(AdvancedGraphDocument.Node node){
        CompoundTag data = node.data().copy();
        for(String key : List.of(com.rieno.gadgetsandgizmos.lib.graph.GraphNumberDisplay.PRECISE_VALUES_TAG, "EditorCollapsed", "PersistentPortValues", "InputLabels", "OutputLabels",
                "FunctionPortLabels", "FunctionInputLabels", "FunctionOutputLabels")) data.remove(key);
        // Output presentation does not change the physical Get Data target
        if("get_block_data".equals(node.type())){
            for(String key : List.of(AdvancedGraphCatalog.INLINE_MAP_OUTPUTS_TAG, "DynamicOutputs",
                    AdvancedGraphCatalog.COLLAPSE_OUTPUTS_TO_MAP_TAG, AdvancedGraphCatalog.COLLAPSED_PORT_SECTIONS_TAG,
                    com.rieno.gadgetsandgizmos.lib.graph.GraphPortOrder.OUTPUT_ORDER)) data.remove(key);
        }
        return data;
    }

    // Get the variable state key
    private static String variableStateKey(String variable) {
        return "variable:" + variable;
    }

    // Get the ship command pending key
    private static String shipCommandPendingKey(NodeInstruction node) {
        return node.id() + ":ship_command_pending";
    }

    // Get the ship command success key
    private static String shipCommandSuccessKey(NodeInstruction node) {
        return node.id() + ":ship_command_success";
    }

    // Get the named ctrl event state key
    private static String namedCtrlEventStateKey(NodeInstruction node) {
        return node.id() + ":named_controller_event:" + node.triggerEvent();
    }

    // Sample the selected physical target before a draft has any runtime binding
    private AdvancedGraphDocument.Value graphTargetInputValue(NodeInstruction node, String port, boolean redstone){
        if(controller == null){
            return "active".equals(port) ? AdvancedGraphDocument.Value.bool(false) : AdvancedGraphDocument.Value.number(0);
        }
        AdvancedGraphDocument.Value val = controller.getGraphTargetData(node.source(),
                redstone ? GraphSignalRange.REDSTONE_SIGNAL_PORT : "value");
        if(val == null) val = AdvancedGraphDocument.Value.number(0);
        return "active".equals(port) ? AdvancedGraphDocument.Value.bool(val.asNumber() > 1.0E-4D) : val;
    }



    // Get the graph binding value
    private AdvancedGraphDocument.Value graphBindingValue(String bindingId, String port, boolean redstone) {
        if ("active".equals(port)) {
            return AdvancedGraphDocument.Value.bool(isBindingActive(bindingId));
        }
        double val = simulationOnly && simulationBindings.containsKey(bindingId)
                ? (simulationBindings.get(bindingId) ? 1.0D : 0.0D) : controller.getGraphBindingValue(bindingId);
        return AdvancedGraphDocument.Value.number(redstone ? GraphSignalRange.fromNormalizedRedstone(val) : val);
    }

    // Check if the input pulse matches the event
    private static boolean inputPulseMatches(
            AdvancedGraphDocument.Node node, String eventId
    ) {
        String behavior = node.data().getString("PulseBehavior")
                .trim().toLowerCase(java.util.Locale.ROOT);
        return switch (behavior) {
            case "rising", "rising_edge" -> eventId.endsWith(":active");
            case "falling", "falling_edge" -> eventId.endsWith(":inactive");
            default -> true;
        };
    }

    // Trigger the configured key output
    private void triggerConfiguredKeyOutput(String bindingId, double val) {
        if (bindingId == null || bindingId.isBlank()) {
            return;
        }
        boolean active = val > 1.0E-4D;
        if (currentEventId.startsWith("input:" + bindingId + ":")
                || currentEventId.startsWith("key:" + bindingId + ":")) {
            bindingStates.put(bindingId, active);
            return;
        }
        if (!setBindingActive(bindingId, active)) {
            enqueue("input:" + bindingId + ":" + (active ? "active" : "inactive"));
        }
        enqueue("key:" + bindingId + ":" + (active ? "pressed" : "released"));
    }

    // Apply the numeric binary operation
    private AdvancedGraphDocument.Value numberBinary(Frame frame, NodeInstruction node, int[] operations,
                                                     java.util.function.DoubleBinaryOperator operator) {
        return AdvancedGraphDocument.Value.number(operator.applyAsDouble(
                frame.value(node, "a", operations).asNumber(),
                frame.value(node, "b", operations).asNumber()));
    }

    // Get the edge detector
    private AdvancedGraphDocument.Value edgeDetector(Frame frame, NodeInstruction node, String port, int[] operations) {
        boolean current = frame.value(node, "value", operations).asBoolean();
        String key = node.id() + ":edge";
        boolean prev = state.getOrDefault(key, AdvancedGraphDocument.Value.bool(current)).asBoolean();
        state.put(key, AdvancedGraphDocument.Value.bool(current));
        frame.seedOutput(node, "rising", AdvancedGraphDocument.Value.bool(!prev && current));
        frame.seedOutput(node, "falling", AdvancedGraphDocument.Value.bool(prev && !current));
        AdvancedGraphDocument.Value val = frame.cachedOutput(node, port);
        return val == null ? AdvancedGraphDocument.Value.bool(false) : val;
    }

    // Get the PID value
    private double pidValue(Frame frame, NodeInstruction node, int[] operations) {
        if (frame.value(node, AdvancedGraphCatalog.CONTROLLER_RESET_PORT, operations).asBoolean()) {
            state.remove(node.id() + ":integral");
            state.remove(node.id() + ":previous_error");
            return 0.0D;
        }
        double error = frame.value(node, "target", operations).asNumber()
                - frame.value(node, "actual", operations).asNumber();
        String integralKey = node.id() + ":integral";
        String errorKey = node.id() + ":previous_error";
        boolean preventWindup = node.data().getBoolean(
                AdvancedGraphCatalog.PID_PREVENT_INTEGRAL_WINDUP_TAG);
        double integral = PidControllerMath.nextIntegral(
                state.getOrDefault(integralKey, AdvancedGraphDocument.Value.number(0)).asNumber(),
                error,
                preventWindup,
                preventWindup
                        ? frame.value(node, AdvancedGraphCatalog.PID_INTEGRAL_MIN_PORT, operations).asNumber()
                        : -MAX_OPERATIONS,
                preventWindup
                        ? frame.value(node, AdvancedGraphCatalog.PID_INTEGRAL_MAX_PORT, operations).asNumber()
                        : MAX_OPERATIONS,
                MAX_OPERATIONS);
        double derivative = error - state.getOrDefault(errorKey, AdvancedGraphDocument.Value.number(error)).asNumber();
        state.put(integralKey, AdvancedGraphDocument.Value.number(integral));
        state.put(errorKey, AdvancedGraphDocument.Value.number(error));
        return error * frame.value(node, "p", operations).asNumber()
                + integral * frame.value(node, "i", operations).asNumber()
                + derivative * frame.value(node, "d", operations).asNumber();
    }

    // Get the ADRC value
    private AdvancedGraphDocument.Value adrcValue(Frame frame, NodeInstruction node, String port, int[] operations) {
        String prefix = node.id() + ":adrc:";
        if (frame.value(node, AdvancedGraphCatalog.CONTROLLER_RESET_PORT, operations).asBoolean()) {
            state.remove(prefix + "estimate");
            state.remove(prefix + "disturbance");
            state.remove(prefix + "control");
            frame.seedOutput(node, "value", AdvancedGraphDocument.Value.number(0.0D));
            frame.seedOutput(node, "disturbance", AdvancedGraphDocument.Value.number(0.0D));
            return frame.cachedOutput(node, port);
        }
        AdrcControllerMath.State prev = new AdrcControllerMath.State(
                state.getOrDefault(prefix + "estimate", AdvancedGraphDocument.Value.number(
                        frame.value(node, "actual", operations).asNumber())).asNumber(),
                state.getOrDefault(prefix + "disturbance", AdvancedGraphDocument.Value.number(0)).asNumber(),
                state.getOrDefault(prefix + "control", AdvancedGraphDocument.Value.number(0)).asNumber());
        AdrcControllerMath.Result res = AdrcControllerMath.step(prev,
                frame.value(node, "target", operations).asNumber(),
                frame.value(node, "actual", operations).asNumber(),
                frame.value(node, "delta_time", operations).asNumber(),
                frame.value(node, "controller_bandwidth", operations).asNumber(),
                frame.value(node, "observer_bandwidth", operations).asNumber(),
                frame.value(node, "plant_gain", operations).asNumber(),
                frame.value(node, "output_limit", operations).asNumber());
        state.put(prefix + "estimate", AdvancedGraphDocument.Value.number(res.state().estimatedState()));
        state.put(prefix + "disturbance", AdvancedGraphDocument.Value.number(res.estimatedDisturbance()));
        state.put(prefix + "control", AdvancedGraphDocument.Value.number(res.control()));
        frame.seedOutput(node, "value", AdvancedGraphDocument.Value.number(res.control()));
        frame.seedOutput(node, "disturbance", AdvancedGraphDocument.Value.number(res.estimatedDisturbance()));
        return frame.cachedOutput(node, port);
    }

    // Get the nth-order ADRC value
    private AdvancedGraphDocument.Value adrcNthOrderValue(
            Frame frame, NodeInstruction node, String port, int[] operations
    ) {
        String prefix = node.id() + ":adrc_nth_order:";
        if (frame.value(node, AdvancedGraphCatalog.CONTROLLER_RESET_PORT, operations).asBoolean()) {
            state.remove(prefix + "state");
            state.remove(prefix + "disturbance");
            state.remove(prefix + "control");
            frame.seedOutput(node, "value", AdvancedGraphDocument.Value.number(0.0D));
            frame.seedOutput(node, "disturbance", AdvancedGraphDocument.Value.number(0.0D));
            return frame.cachedOutput(node, port);
        }
        double actual = frame.value(node, "actual", operations).asNumber();
        int order = normalizedNthOrder(frame.value(node, "order", operations).asNumber());
        AdrcControllerNthOrderMath.State prev = nthOrderState(state.get(prefix + "state"), order);
        if (prev == null) {
            prev = AdrcControllerNthOrderMath.State.initial(order, actual);
        }
        AdrcControllerNthOrderMath.Result res = AdrcControllerNthOrderMath.step(prev, order,
                frame.value(node, "target", operations).asNumber(),
                actual,
                frame.value(node, "delta_time", operations).asNumber(),
                frame.value(node, "controller_bandwidth", operations).asNumber(),
                frame.value(node, "observer_bandwidth", operations).asNumber(),
                frame.value(node, "plant_gain", operations).asNumber(),
                frame.value(node, "output_limit", operations).asNumber());
        state.put(prefix + "state", nthOrderStateValue(res.state()));
        state.put(prefix + "disturbance", AdvancedGraphDocument.Value.number(res.estimatedDisturbance()));
        state.put(prefix + "control", AdvancedGraphDocument.Value.number(res.control()));
        frame.seedOutput(node, "value", AdvancedGraphDocument.Value.number(res.control()));
        frame.seedOutput(node, "disturbance", AdvancedGraphDocument.Value.number(res.estimatedDisturbance()));
        return frame.cachedOutput(node, port);
    }

    // Get the normalized nth order
    private static int normalizedNthOrder(double requestedOrder) {
        if (!Double.isFinite(requestedOrder)) {
            return 1;
        }
        long rounded = Math.round(requestedOrder);
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, rounded));
    }

    // Get the nth order state
    private static AdrcControllerNthOrderMath.State nthOrderState(
            AdvancedGraphDocument.Value stored, int order
    ) {
        if (stored == null || !"map".equals(stored.type())) {
            return null;
        }
        CompoundTag payload = stored.readPayload();
        if (!payload.contains("z", Tag.TAG_COMPOUND)) {
            return null;
        }
        AdvancedGraphDocument.Value zValue = AdvancedGraphDocument.Value.fromTag(payload.getCompound("z"));
        if (!"list".equals(zValue.type())) {
            return null;
        }
        CompoundTag zPayload = zValue.readPayload();
        int expectedLength = order + 1;
        if (zPayload.getAllKeys().size() != expectedLength) {
            return null;
        }
        double[] z = new double[expectedLength];
        for (int idx = 0; idx < expectedLength; idx++) {
            String key = Integer.toString(idx);
            if (!zPayload.contains(key, Tag.TAG_COMPOUND)) {
                return null;
            }
            z[idx] = AdvancedGraphDocument.Value.fromTag(zPayload.getCompound(key)).asNumber();
        }
        return new AdrcControllerNthOrderMath.State(z, payload.getDouble("previous_control"));
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                          MATH / STATE
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the nth order state value
    private static AdvancedGraphDocument.Value nthOrderStateValue(AdrcControllerNthOrderMath.State state) {
        CompoundTag payload = new CompoundTag();
        CompoundTag z = new CompoundTag();
        double[] values = state.z();
        for (int idx = 0; idx < values.length; idx++) {
            z.put(Integer.toString(idx), AdvancedGraphDocument.Value.number(values[idx]).toTag());
        }
        payload.put("z", AdvancedGraphDocument.Value.list(z).toTag());
        payload.putDouble("previous_control", state.previousControl());
        return AdvancedGraphDocument.Value.map(payload);
    }

    // Get the timer elapsed
    private double timerElapsed(NodeInstruction node) {
        if (!state.getOrDefault(node.id() + ":running", AdvancedGraphDocument.Value.bool(false)).asBoolean()) {
            return state.getOrDefault(node.id() + ":elapsed", AdvancedGraphDocument.Value.number(0)).asNumber();
        }
        double start = state.getOrDefault(node.id() + ":start", AdvancedGraphDocument.Value.number(gameTime())).asNumber();
        double duration = state.getOrDefault(node.id() + ":duration", AdvancedGraphDocument.Value.number(0)).asNumber();
        return Mth.clamp(gameTime() - start, 0, duration);
    }

    // Advance interpolation once per pulse and retain its result between executions
    private void executeLerpPulse(Frame frame, NodeInstruction node, int[] operations){
        double a = numberInput(frame, node, "a", 0, operations);
        double b = numberInput(frame, node, "b", 1, operations);
        if(!Double.isFinite(a)) a = 0;
        if(!Double.isFinite(b)) b = a;
        boolean sameEndpoints = state.containsKey(node.id() + ":lerp_a")
                && state.get(node.id() + ":lerp_a").asNumber() == a
                && state.get(node.id() + ":lerp_b").asNumber() == b;
        double progress = sameEndpoints ? state.getOrDefault(node.id() + ":lerp_progress",
                AdvancedGraphDocument.Value.number(0)).asNumber() : 0;
        double amount = Math.max(0, numberInput(frame, node, "amount", .1, operations));
        progress = GraphTransitions.approach(progress, 1, amount);
        AdvancedGraphDocument.Value val = AdvancedGraphDocument.Value.number(GraphTransitions.interpolate(a, b, progress));
        state.put(node.id() + ":lerp_a", AdvancedGraphDocument.Value.number(a));
        state.put(node.id() + ":lerp_b", AdvancedGraphDocument.Value.number(b));
        state.put(node.id() + ":lerp_progress", AdvancedGraphDocument.Value.number(progress));
        state.put(node.id() + ":lerp", val);
        frame.seedStateOutput(node, "value", val);
        followExec(frame, node, "exec", operations);
    }

    // Toggle the ramp direction on incoming pulses and advance its value once per game tick
    private void executeRampPulse(Frame frame, NodeInstruction node, int[] operations){
        long now = gameTime();
        String continuation = "response:" + node.id();
        boolean active = state.getOrDefault(node.id() + ":ramp_active", AdvancedGraphDocument.Value.bool(false)).asBoolean();
        if(!continuation.equals(currentEventId)){
            active = !active;
            state.put(node.id() + ":ramp_active", AdvancedGraphDocument.Value.bool(active));
            int delay = active ? 0 : GraphCounters.wholeCount(numberInput(frame, node, "reset_delay",
                    node.data().getInt("ResetDelay"), operations));
            state.put(node.id() + ":ramp_fall_start", AdvancedGraphDocument.Value.number(now + delay));
            eventScheduler.removeImmediateIf(evt -> continuation.equals(evt.id()));
            eventScheduler.removeScheduledIf(evt -> continuation.equals(evt.id()));
        }
        double prev = state.getOrDefault(node.id() + ":ramp", AdvancedGraphDocument.Value.number(0)).asNumber();
        double target = active ? numberInput(frame, node, "value", 1, operations) : 0;
        if(!Double.isFinite(target)) target = prev;
        double rate = Math.abs(numberInput(frame, node, active ? "rise" : "fall", .1, operations));
        if(!Double.isFinite(rate)) rate = 0;
        long fallStart = (long)state.getOrDefault(node.id() + ":ramp_fall_start", AdvancedGraphDocument.Value.number(now)).asNumber();
        boolean waiting = !active && now < fallStart;
        long prevTick = (long)state.getOrDefault(node.id() + ":ramp_tick", AdvancedGraphDocument.Value.number(Long.MIN_VALUE)).asNumber();
        double next = prev;
        if(!waiting && prevTick != now){
            next = GraphTransitions.approach(prev, target, rate);
            state.put(node.id() + ":ramp_tick", AdvancedGraphDocument.Value.number(now));
        }
        AdvancedGraphDocument.Value val = AdvancedGraphDocument.Value.number(next);
        state.put(node.id() + ":ramp", val);
        frame.seedStateOutput(node, "value", val);
        followExec(frame, node, "exec", operations);
        if(next == target || rate <= 0) return;
        schedule(node.id(), waiting ? (int)Math.min(Integer.MAX_VALUE, fallStart - now) : 1, "response:");
    }

    // Latch a new target on real pulses and continue playback once per tick
    private void executeCurvePulse(Frame frame, NodeInstruction node, int[] operations) {
        String continuationEvent = "curve:" + node.id();
        boolean continuation = continuationEvent.equals(currentEventId);
        if(continuation && !activeCurveSweeps.contains(node.id())) return;
        boolean continuing = continuation && state.containsKey(node.id() + ":curve_target");
        boolean restarting = false;
        var playback = new CurveGraphNode.Playback(
                state.getOrDefault(node.id() + ":curve_progress", AdvancedGraphDocument.Value.number(0)).asNumber(),
                state.getOrDefault(node.id() + ":curve_target", AdvancedGraphDocument.Value.number(0)).asNumber(),
                state.getOrDefault(node.id() + ":curve_reverse_mode", AdvancedGraphDocument.Value.bool(false)).asBoolean(),
                state.getOrDefault(node.id() + ":curve_direction", AdvancedGraphDocument.Value.number(-1)).asNumber() > 0);
        if(!continuing){
            boolean reverse = frame.value(node, CurveGraphNode.REVERSE, operations).asBoolean();
            boolean reset = !reverse && frame.value(node, CurveGraphNode.RESET_ON_PULSE, operations).asBoolean();
            restarting = reset;
            playback = CurveGraphNode.pulse(playback, numberInput(frame, node, "value", 1, operations), reset, reverse);
            eventScheduler.removeImmediateIf(evt -> continuationEvent.equals(evt.id()));
            state.put(node.id() + ":curve_min", AdvancedGraphDocument.Value.number(
                    numberInput(frame, node, "min",
                            AdvancedGraphCurve.DEFAULT_MINIMUM, operations)));
            state.put(node.id() + ":curve_max", AdvancedGraphDocument.Value.number(
                    numberInput(frame, node, "max",
                            AdvancedGraphCurve.DEFAULT_MAXIMUM, operations)));
        }

        double speed = numberInput(frame, node, "speed", AdvancedGraphCurve.DEFAULT_SPEED, operations);
        long previousTick = (long)state.getOrDefault(node.id() + ":curve_tick",
                AdvancedGraphDocument.Value.number(Long.MIN_VALUE)).asNumber();
        if(restarting || previousTick != currentGameTime){
            if(!restarting) playback = CurveGraphNode.advance(playback, speed);
            state.put(node.id() + ":curve_tick", AdvancedGraphDocument.Value.number(currentGameTime));
        }
        state.put(node.id() + ":curve_progress", AdvancedGraphDocument.Value.number(playback.progress()));
        state.put(node.id() + ":curve_target", AdvancedGraphDocument.Value.number(playback.target()));
        state.put(node.id() + ":curve_reverse_mode", AdvancedGraphDocument.Value.bool(playback.reverse()));
        state.put(node.id() + ":curve_direction", AdvancedGraphDocument.Value.number(playback.forward() ? 1 : -1));
        frame.seedStateOutput(node, "value", curveOutput(frame, node, operations));
        if(playback.moving() && Double.isFinite(speed) && speed != 0){
            activeCurveSweeps.add(node.id());
        }else{
            activeCurveSweeps.remove(node.id());
        }
        followExec(frame, node, "exec", operations);
    }

    // Keep the output range independent of the requested progress percentage
    private AdvancedGraphDocument.Value curveOutput(Frame frame, NodeInstruction node, int[] operations){
        double minimum = state.containsKey(node.id() + ":curve_min") ? state.get(node.id() + ":curve_min").asNumber()
                : numberInput(frame, node, "min", AdvancedGraphCurve.DEFAULT_MINIMUM, operations);
        double maximum = state.containsKey(node.id() + ":curve_max") ? state.get(node.id() + ":curve_max").asNumber()
                : numberInput(frame, node, "max", AdvancedGraphCurve.DEFAULT_MAXIMUM, operations);
        return AdvancedGraphDocument.Value.number(CurveGraphNode.sample(node.data(),
                state.getOrDefault(node.id() + ":curve_progress", AdvancedGraphDocument.Value.number(0)).asNumber(),
                minimum, maximum));
    }

    // Read a numeric input or use its fallback when no default is stored
    private double numberInput(Frame frame, NodeInstruction node, String port,
                              double fallback, int[] operations) {
        return node.hasInput(port) || node.defaultValue(port) != null
                ? frame.value(node, port, operations).asNumber() : fallback;
    }

    // Get the smooth value
    static double smoothValue(double prev, double val, double smoothing) {
        return Mth.lerp(1.0D - Mth.clamp(smoothing, 0.0D, 1.0D), prev, val);
    }

    // Check if the binding is active
    private boolean isBindingActive(String bindingId) {
        return bindingStates.getOrDefault(bindingId, controller.isGraphBindingActive(bindingId));
    }

    // Get the game time
    private long gameTime() {
        return controller == null || controller.getLevel() == null ? 0 : controller.getLevel().getGameTime();
    }

    // Update the delta time seconds
    private double updateDeltaTimeSeconds(long gameTime) {
        double deltaTicks = lastGameTime == Long.MIN_VALUE ? 1.0D : Math.max(0.0D, gameTime - lastGameTime);
        lastGameTime = gameTime;
        return deltaTicks / TICKS_PER_SECOND;
    }

    // Check if the graph node pulsed recently
    private boolean recentlyPulsed(NodeInstruction node) {
        long delay = Math.max(2, node.data().getInt("ResetDelay"));
        long lastPulse = (long) state.getOrDefault(node.id() + ":last_pulse",
                AdvancedGraphDocument.Value.number(Long.MIN_VALUE)).asNumber();
        return gameTime() - lastPulse <= delay;
    }

    // Schedule the reset
    private void scheduleReset(NodeInstruction node) {
        int delay = Math.max(2, node.data().getInt("ResetDelay"));
        schedule(node.id(), delay, "reset:");
    }

    // Schedule the graph
    private void schedule(String nodeId, int ticks, String prefix) {
        if (eventScheduler.scheduledSize() >= MAX_SCHEDULED_EVENTS) {
            throw new IllegalStateException("Graph exceeded the 1024 scheduled event limit");
        }
        eventScheduler.removeScheduledIf(evt -> evt.id().equals(prefix + nodeId) && sameScheduledPlayer(evt, nodeId));
        eventScheduler.schedule(gameTime() + Math.max(1, ticks),
                event(prefix + nodeId, AdvancedGraphDocument.Value.number(0), currentEventPlayerId));
    }
    // Retain the actor on delayed interactions without partitioning graph state
    private boolean sameScheduledPlayer(RuntimeEvent evt, String nodeId){
        return Objects.equals(evt.triggeringPlayerId(), currentEventPlayerId);
    }

    // Require the operation
    private static void requireOperation(int[] operations) {
        if (++operations[0] > MAX_OPERATIONS) {
            throw new IllegalStateException("Graph exceeded the 4096 operation event limit");
        }
    }

    // Check if the data port is writable
    private static boolean writableDataPort(Set<String> writablePorts, String port) {
        return writablePorts.contains(port)
                && !"exec".equals(port)
                && !"target".equals(port)
                && !"merge_like_ports".equals(port)
                && !"face".equals(port)
                && !"state_waterlogged".equals(port);
    }

    // Get the Set Data write ports
    private static Set<String> setDataWritePorts(
            AdvancedGraphDocument.Node node,
            Iterable<AdvancedGraphDocument.Edge> incoming
    ) {
        Set<String> activePorts = new LinkedHashSet<>();
        if (node == null) {
            return activePorts;
        }

        Set<String> writablePorts = AdvancedGraphCatalog.inputs(node).keySet();
        if (incoming != null) {
            for (AdvancedGraphDocument.Edge edge : incoming) {
                if (edge != null && writableDataPort(writablePorts, edge.toPort())) {
                    activePorts.add(edge.toPort());
                }
            }
        }

        CompoundTag prefilledInputs = node.data().getCompound("PrefilledInputs");
        for (String port : node.data().getCompound("Defaults").getAllKeys()) {
            if (!prefilledInputs.contains(port) && writableDataPort(writablePorts, port)) {
                activePorts.add(port);
            }
        }

        activePorts.addAll(setDataForceWritePorts(node));
        return retainGroupedDataPorts(node, activePorts);
    }

    // Retain generated MAP writes until their present keys can be expanded safely
    private static Set<String> retainGroupedDataPorts(AdvancedGraphDocument.Node node,
                                                      Set<String> requestedPorts) {
        Set<String> retained = new LinkedHashSet<>();
        if (requestedPorts == null || requestedPorts.isEmpty()) {
            return retained;
        }
        for (String requestedPort : requestedPorts) {
            retained.add(inlineMapInputSource(node, requestedPort));
        }
        return retained;
    }

    // Get the parent MAP input for one exposed inline field
    private static String inlineMapInputSource(AdvancedGraphDocument.Node node, String port) {
        if (node == null || port == null || port.isBlank()) return port;
        String source = node.data().getCompound(AdvancedGraphCatalog.INLINE_MAP_INPUTS_TAG)
                .getCompound(port).getString(AdvancedGraphCatalog.INLINE_MAP_SOURCE_TAG);
        return source.isBlank() ? port : source;
    }

    // Get the Set Data force-write ports
    private static Set<String> setDataForceWritePorts(AdvancedGraphDocument.Node node) {
        Set<String> forcedPorts = new LinkedHashSet<>();
        if (node == null) {
            return forcedPorts;
        }

        Set<String> writablePorts = AdvancedGraphCatalog.inputs(node).keySet();
        CompoundTag forceWriteInputs = node.data().getCompound("ForceWriteInputs");
        for (String port : forceWriteInputs.getAllKeys()) {
            if (forceWriteInputs.getBoolean(port)
                    && writableDataPort(writablePorts, port)) {
                forcedPorts.add(port);
            }
        }

        forcedPorts.addAll(CreateFantasizingGraphCompat.portsRequiringWrite(
                node, writablePorts));
        forcedPorts.addAll(NavigationTableGraphCompat.portsRequiringWrite(
                node, writablePorts));
        return forcedPorts;
    }

    // Check if the port is a direct data target
    private static boolean directTargetDataPort(Map<String, String> inputTypes, String port) {
        String type = inputTypes.get(port);
        return type != null && !"exec".equals(type) && !Set.of("target", "direction").contains(type)
                && !"value".equals(port);
    }

    // Check if this uses the same value
    private static boolean sameValue(AdvancedGraphDocument.Value a, AdvancedGraphDocument.Value b) {
        return a.type().equals(b.type()) && a.readPayload().equals(b.readPayload());
    }

    // Compare numeric inputs independently of the NBT tag used to store them
    private static boolean compare(AdvancedGraphDocument.Value a, AdvancedGraphDocument.Value b, String operator) {
        if(numericComparisonValue(a) && numericComparisonValue(b)){
            return GraphComparison.numbers(a.asNumber(), b.asNumber(), operator);
        }
        boolean equal = sameValue(a, b);
        int ordering;
        if ("string".equals(a.type()) && "string".equals(b.type())) ordering = a.asString().compareTo(b.asString());
        else if ("boolean".equals(a.type()) && "boolean".equals(b.type())) ordering = Boolean.compare(a.asBoolean(), b.asBoolean());
        else {
            ordering = a.type().compareTo(b.type());
            if (ordering == 0) ordering = a.readPayload().toString().compareTo(b.readPayload().toString());
        }
        return GraphComparison.matches(operator, equal, ordering);
    }

    // Recognize integral and floating-point scalars without coercing text or booleans
    private static boolean numericComparisonValue(AdvancedGraphDocument.Value val){
        return List.of("number", "integer", "int", "float", "double").contains(val.type())
                || "any".equals(val.type()) && val.readPayload().contains("Value", Tag.TAG_ANY_NUMERIC)
                && !val.readPayload().contains("Value", Tag.TAG_BYTE);
    }

    // Get the data value
    private static AdvancedGraphDocument.Value dataValue(CompoundTag values, String key) {
        if (!values.contains(key)) return AdvancedGraphDocument.Value.number(0);
        return nbtValue(values.get(key));
    }

    // Get the list size
    public static int listSize(AdvancedGraphDocument.Value list) {
        return orderedListKeys(list).size();
    }

    // Get the list value
    public static AdvancedGraphDocument.Value listValue(AdvancedGraphDocument.Value list, double requestedIndex) {
        List<String> keys = orderedListKeys(list);
        if (keys.isEmpty()) return AdvancedGraphDocument.Value.number(0);
        int idx = Double.isFinite(requestedIndex) ? (int) Math.floor(requestedIndex) : 0;
        idx = Mth.clamp(idx, 0, keys.size() - 1);
        return dataValue(list.readPayload(), keys.get(idx));
    }

    // Retain literal splitting for callers without a saved mode
    static AdvancedGraphDocument.Value splitString(String input, String delimiter) {
        return splitString(input, delimiter, "");
    }

    // Convert the selected library split operation into addon list values
    static AdvancedGraphDocument.Value splitString(String input, String separator, String mode){
        return fromLibraryValue(GraphValue.list(GraphStringOperations.split(
                input, separator, GraphStringOperations.SplitMode.fromId(mode))));
    }

    // Get the substring
    static String substring(String input, double requestedStart, double requestedEnd) {
        String val = input == null ? "" : input;
        int start = stringIndex(requestedStart, val.length());
        int end = stringIndex(requestedEnd, val.length());
        return end < start ? "" : val.substring(start, end);
    }

    // Find text within a string
    static int findInString(String input, String search) {
        String val = input == null ? "" : input;
        String needle = search == null ? "" : search;
        return needle.isEmpty() ? -1 : val.indexOf(needle);
    }

    // Get the string index
    private static int stringIndex(double requestedIndex, int maximum) {
        int idx = Double.isFinite(requestedIndex) ? (int) Math.floor(requestedIndex) : 0;
        return Mth.clamp(idx, 0, Math.max(0, maximum));
    }

    // Get the ordered list keys
    private static List<String> orderedListKeys(AdvancedGraphDocument.Value list) {
        List<String> keys = new ArrayList<>();
        if (list == null) return keys;
        for (String key : list.readPayload().getAllKeys()) {
            try {
                if (Integer.parseInt(key) >= 0) keys.add(key);
            } catch (NumberFormatException ignored) {
            }
        }
        keys.sort((first, second) -> Integer.compare(Integer.parseInt(first), Integer.parseInt(second)));
        return keys;
    }

    // Get the structured value
    // Resolve a dynamically exposed field from an inline MAP output.
    private static AdvancedGraphDocument.Value inlineMapOutput(
            Frame frame, NodeInstruction node, String port, int[] operations
    ) {
        InlineField field = node.inlineFields.get(port);
        return field == null ? null : structuredValue(frame.output(node, field.source(), operations), field.key());
    }

    public static AdvancedGraphDocument.Value structuredValue(AdvancedGraphDocument.Value val, String key){
        if(val != null){
            val = inferBodyOverride(val);
            if(PlayerGraphValue.isMapType(val.type()) || "list".equals(val.type()))
                return com.rieno.gadgetsandgizmos.lib.graph.GraphStructuredFields.select(
                        val.readPayload(), val.entryOrder(), key, GraphRuntime::nbtValue, () -> AdvancedGraphDocument.Value.number(0));
            if("string".equals(val.type()))
                return com.rieno.gadgetsandgizmos.lib.graph.GraphStructuredFields.selectJson(
                        val.asString(), key, GraphRuntime::jsonValue, () -> AdvancedGraphDocument.Value.number(0));
        }
        return AdvancedGraphDocument.Value.number(0);
    }

    // Get the split list entries
    private static Map<String, AdvancedGraphDocument.Value> splitListEntries(AdvancedGraphDocument.Value val) {
        Map<String, AdvancedGraphDocument.Value> entries = new LinkedHashMap<>();
        if (val == null) return entries;
        val = inferBodyOverride(val);
        if (PlayerGraphValue.isMapType(val.type()) || "list".equals(val.type())) {
            CompoundTag payload = val.readPayload();
            for (String key : val.entryOrder()) entries.put(key, dataValue(payload, key));
            return entries;
        }
        if ("string".equals(val.type())) {
            String text = val.asString();
            if (!text.isBlank()) {
                try {
                    return jsonEntries(JsonParser.parseString(text));
                } catch (RuntimeException ignored) {
                    return entries;
                }
            }
        }
        return entries;
    }

    // Get the NBT value
    private static AdvancedGraphDocument.Value nbtValue(net.minecraft.nbt.Tag val) {
        if (val == null) return AdvancedGraphDocument.Value.string("");
        if (val instanceof CompoundTag compound) {
            if (isGraphValueTag(compound)) return AdvancedGraphDocument.Value.fromTag(compound);
            CompoundTag payload = new CompoundTag();
            for (String nestedKey : compound.getAllKeys()) {
                payload.put(nestedKey, nbtValue(compound.get(nestedKey)).toTag());
            }
            return AdvancedGraphDocument.Value.map(payload);
        }
        if (val instanceof ListTag list) {
            CompoundTag payload = new CompoundTag();
            for (int idx = 0; idx < list.size(); idx++) {
                payload.put(Integer.toString(idx), nbtValue(list.get(idx)).toTag());
            }
            return AdvancedGraphDocument.Value.list(payload);
        }
        return switch (val.getId()) {
            case Tag.TAG_BYTE -> AdvancedGraphDocument.Value.bool(((net.minecraft.nbt.NumericTag) val).getAsByte() != 0);
            case Tag.TAG_SHORT, Tag.TAG_INT, Tag.TAG_LONG,
                 Tag.TAG_FLOAT, Tag.TAG_DOUBLE -> AdvancedGraphDocument.Value.number(((net.minecraft.nbt.NumericTag) val).getAsDouble());
            case Tag.TAG_STRING -> AdvancedGraphDocument.Value.string(val.getAsString());
            default -> AdvancedGraphDocument.Value.string(val.getAsString());
        };
    }

    // Check whether an NBT compound encodes one graph value
    private static boolean isGraphValueTag(Tag tag) {
        return tag instanceof CompoundTag compound
                && compound.contains("Type", Tag.TAG_STRING)
                && compound.contains("Payload", Tag.TAG_COMPOUND);
    }

    // Get the JSON entries
    private static Map<String, AdvancedGraphDocument.Value> jsonEntries(JsonElement elm) {
        Map<String, AdvancedGraphDocument.Value> entries = new LinkedHashMap<>();
        if (elm == null || elm.isJsonNull()) return entries;
        if (elm.isJsonObject()) {
            for (var entry : elm.getAsJsonObject().entrySet()) {
                entries.put(entry.getKey(), jsonValue(entry.getValue()));
            }
        } else if (elm.isJsonArray()) {
            int idx = 0;
            for (JsonElement child : elm.getAsJsonArray()) {
                entries.put(Integer.toString(idx++), jsonValue(child));
            }
        }
        return entries;
    }

    // Get the JSON value
    private static AdvancedGraphDocument.Value jsonValue(JsonElement elm) {
        if (elm == null || elm.isJsonNull()) return AdvancedGraphDocument.Value.string("");
        if(elm.isJsonObject()){
            Map<String, AdvancedGraphDocument.Value> entries = jsonEntries(elm);
            return AdvancedGraphDocument.Value.map(jsonPayload(entries), List.copyOf(entries.keySet()));
        }
        if (elm.isJsonArray()) return AdvancedGraphDocument.Value.list(jsonPayload(jsonEntries(elm)));
        if (elm.isJsonPrimitive()) {
            var primitive = elm.getAsJsonPrimitive();
            if (primitive.isBoolean()) return AdvancedGraphDocument.Value.bool(primitive.getAsBoolean());
            if (primitive.isNumber()) return AdvancedGraphDocument.Value.number(primitive.getAsDouble());
            return AdvancedGraphDocument.Value.string(primitive.getAsString());
        }
        return AdvancedGraphDocument.Value.string(elm.toString());
    }

    // Get the JSON payload
    private static CompoundTag jsonPayload(Map<String, AdvancedGraphDocument.Value> entries) {
        CompoundTag tag = new CompoundTag();
        entries.forEach((key, entry) -> tag.put(key, entry.toTag()));
        return tag;
    }

    // Get the value text
    private static String valueText(AdvancedGraphDocument.Value val) {
        return switch (val.type()) {
            case "boolean" -> Boolean.toString(val.asBoolean());
            case "number" -> {
                double num = val.asNumber();
                yield Double.isFinite(num) && num == Math.rint(num)
                        ? Long.toString(Math.round(num)) : Double.toString(num);
            }
            case "string", "direction", "image" -> val.asString();
            default -> val.readPayload().toString();
        };
    }

    // Infer the concrete value stored inside an Any value
    private static AdvancedGraphDocument.Value inferBodyOverride(
            AdvancedGraphDocument.Value val
    ) {
        if (val == null || !"any".equals(val.type())) {
            return val;
        }

        CompoundTag payload = val.readPayload();
        if (payload.contains("Value", Tag.TAG_BYTE)) {
            return AdvancedGraphDocument.Value.bool(payload.getBoolean("Value"));
        }
        if (payload.contains("Value", Tag.TAG_ANY_NUMERIC)) {
            double number = payload.getDouble("Value");
            return Double.isFinite(number)
                    ? AdvancedGraphDocument.Value.number(number)
                    : val;
        }
        if (!payload.contains("Value", Tag.TAG_STRING)) {
            return val;
        }

        String raw = payload.getString("Value");
        String text = raw.trim();
        if ("true".equalsIgnoreCase(text)) {
            return AdvancedGraphDocument.Value.bool(true);
        }
        if ("false".equalsIgnoreCase(text)) {
            return AdvancedGraphDocument.Value.bool(false);
        }

        try {
            double number = Double.parseDouble(text);
            if (Double.isFinite(number)) {
                return AdvancedGraphDocument.Value.number(number);
            }
        } catch (NumberFormatException ignored) {
        }

        boolean mayBeJson = text.startsWith("{")
                || text.startsWith("[")
                || text.startsWith("\"");
        if (mayBeJson) {
            try {
                return jsonValue(JsonParser.parseString(text));
            } catch (RuntimeException ignored) {
            }
        }
        return AdvancedGraphDocument.Value.string(raw);
    }

    // Named target lookup belongs to the node and its host, not implicit wire conversions
    private AdvancedGraphDocument.Value convertNodeValue(AdvancedGraphDocument.Value val, String targetType){
        if(controller != null && "target".equals(targetType) && val != null
                && ("string".equals(val.type()) || "any".equals(val.type()) && val.readPayload().contains("Value", Tag.TAG_STRING))){
            return controller.findNamedGraphTarget(val.asString());
        }
        return convertValue(val, targetType);
    }

    // Convert a graph value to the requested port type
    static AdvancedGraphDocument.Value convertValue(
            AdvancedGraphDocument.Value val,
            String targetType
    ) {
        if (val == null) {
            val = AdvancedGraphDocument.Value.string("");
        }
        if (targetType == null || targetType.isBlank()) {
            targetType = "string";
        }
        if ("any".equals(targetType) || targetType.equals(val.type())) {
            return val;
        }

        return switch (targetType) {
            case "image" -> new AdvancedGraphDocument.Value("image", AdvancedGraphDocument.Value.string(valueText(val)).readPayload());
            case "string" -> AdvancedGraphDocument.Value.string(valueText(val));
            case "number" -> AdvancedGraphDocument.Value.number(numberValue(val));
            case "color" -> AdvancedGraphDocument.Value.number("string".equals(val.type())
                    ? com.rieno.gadgetsandgizmos.lib.plot.PlotPointTimeline.parseColor(val.asString())
                    : numberValue(val));
            case "boolean" -> AdvancedGraphDocument.Value.bool(booleanValue(val));
            case "direction" -> AdvancedGraphDocument.Value.direction(directionValue(val));
            case "frequency" -> AdvancedGraphDocument.Value.frequency(new CompoundTag());
            case "target" -> AdvancedGraphDocument.Value.target(
                    com.rieno.gadgetsandgizmos.lib.discovery.ControllerTargetMap.first(val.readPayload()));
            case "list", "map" -> structuredConversion(val, targetType);
            default -> GraphVariableTypes.options(AdvancedGraphCatalog.registry()).contains(targetType)
                    ? new AdvancedGraphDocument.Value(targetType, val.readPayload(), val.entryOrder())
                    : AdvancedGraphDocument.Value.string("");
        };
    }

    // Convert a String/Any value into a List or Map when it contains JSON
    private static AdvancedGraphDocument.Value structuredConversion(
            AdvancedGraphDocument.Value val,
            String targetType
    ) {
        if("player".equals(val.type())){
            if("map".equals(targetType)) return AdvancedGraphDocument.Value.map(val.readPayload(), val.entryOrder());
            CompoundTag list = new CompoundTag(); list.put("0", val.toTag());
            return AdvancedGraphDocument.Value.list(list);
        }
        AdvancedGraphDocument.Value inferred = inferBodyOverride(val);
        if (targetType.equals(inferred.type())) {
            return inferred;
        }
        if ("string".equals(inferred.type())) {
            try {
                AdvancedGraphDocument.Value parsed = jsonValue(
                        JsonParser.parseString(inferred.asString().trim()));
                if (targetType.equals(parsed.type())) {
                    return parsed;
                }
            } catch (RuntimeException ignored) {
            }
        }
        return "list".equals(targetType)
                ? AdvancedGraphDocument.Value.list(new CompoundTag())
                : AdvancedGraphDocument.Value.map(new CompoundTag());
    }

    // Read a graph value as a finite Number
    private static double numberValue(AdvancedGraphDocument.Value val) {
        if ("number".equals(val.type())) {
            return Double.isFinite(val.asNumber()) ? val.asNumber() : 0.0D;
        }
        if ("boolean".equals(val.type())) {
            return val.asBoolean() ? 1.0D : 0.0D;
        }
        if (!"string".equals(val.type())) {
            return 0.0D;
        }
        try {
            double parsed = Double.parseDouble(val.asString().trim());
            return Double.isFinite(parsed) ? parsed : 0.0D;
        } catch (NumberFormatException ignored) {
            return 0.0D;
        }
    }

    // Read a graph value as a Boolean
    private static boolean booleanValue(AdvancedGraphDocument.Value val) {
        if ("boolean".equals(val.type())) {
            return val.asBoolean();
        }
        if ("number".equals(val.type())) {
            return Double.isFinite(val.asNumber()) && val.asNumber() != 0.0D;
        }
        if (!"string".equals(val.type())) {
            return false;
        }

        String text = val.asString().trim();
        if ("true".equalsIgnoreCase(text)) {
            return true;
        }
        if ("false".equalsIgnoreCase(text) || text.isEmpty()) {
            return false;
        }
        try {
            double parsed = Double.parseDouble(text);
            return Double.isFinite(parsed) && parsed != 0.0D;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    // Read a graph value as a valid Direction ID
    private static String directionValue(AdvancedGraphDocument.Value val) {
        if (!"string".equals(val.type()) && !"direction".equals(val.type())) {
            return "";
        }
        String direction = val.asString().trim().toLowerCase(java.util.Locale.ROOT);
        return List.of("north", "east", "south", "west", "up", "down")
                .contains(direction) ? direction : "";
    }

    // Expose the value expression
    private interface ValueExpression {
        // Evaluate the value expression
        AdvancedGraphDocument.Value evaluate(Frame frame, int[] operations);
    }

    // Hold one graph evaluation frame
    private final class Frame {
        // Program
        private final CompiledProgram program;
        // Tracked outputs
        private final Map<String, AdvancedGraphDocument.Value> outputs =
                new GraphEvaluationCache<>(() -> currentEventPlayerId);
        // Tracked evaluating outputs
        private final Set<String> evaluatingOutputs = new HashSet<>();
        // Executing nodes
        private final boolean[] executingNodes;
        // Operations
        private final int[] operations = {0};
        // Tracks whether live values are being recorded
        private final boolean recordLiveValues;
        private final Map<String, AdvancedGraphDocument.Value> previewState;
        private final boolean presentationSample;
        private Object cacheFrame = new Object();

        // Initialize the frame
        private Frame(CompiledProgram program) {
            this(program, true);
        }

        // Initialize the frame
        private Frame(CompiledProgram program, boolean recordLiveValues) {
            this(program, recordLiveValues, false);
        }

        private Frame(CompiledProgram program, boolean recordLiveValues, boolean presentationSample) {
            this.program = program;
            this.presentationSample = presentationSample;
            this.executingNodes = new boolean[program.nodeCount()];
            this.recordLiveValues = recordLiveValues;
            if(recordLiveValues){
                this.previewState = null;
            }else if(simulationOnly && compiledGraph == null){
                if(simulationPreviewState == null) simulationPreviewState = state.fork(
                        val -> val.copy());
                this.previewState = simulationPreviewState;
            }else{
                this.previewState = state.fork(val -> val.copy());
            }
        }

        // Get the program
        private CompiledProgram program() {
            return program;
        }

        // Reset the frame
        private void reset() {
            cacheFrame = new Object();
            outputs.clear();
            evaluatingOutputs.clear();
            java.util.Arrays.fill(executingNodes, false);
        }

        // Reset the operations
        private int[] resetOperations() {
            operations[0] = 0;
            return operations;
        }

        // Get the value
        private AdvancedGraphDocument.Value value(NodeInstruction node, String port, int[] operations) {
            if(!"target".equals(port)) bindTarget(node, operations);
            String key = node.portKey(port);
            AdvancedGraphDocument.Value val = node.input(port).evaluate(this, operations);
            if (!node.hasInput(port)
                    && node.data().getBoolean(AdvancedGraphCatalog.COLLAPSE_INPUTS_TO_MAP_TAG)
                    && !AdvancedGraphCatalog.COLLAPSED_INPUT_MAP_PORT.equals(port)
                    && node.hasInput(AdvancedGraphCatalog.COLLAPSED_INPUT_MAP_PORT)) {
                AdvancedGraphDocument.Value map = node.input(AdvancedGraphCatalog.COLLAPSED_INPUT_MAP_PORT)
                        .evaluate(this, operations);
                if ("map".equals(map.type()) && map.readPayload().contains(port, Tag.TAG_COMPOUND)) {
                    val = convertValue(AdvancedGraphDocument.Value.fromTag(map.readPayload().getCompound(port)),
                            node.inputTypes().get(port));
                }
            }
            if (!node.hasInput(port)
                    && ("ship_navigate".equals(node.type()) || node.defaultValue(port) == null
                    || node.data().getCompound("PrefilledInputs").contains(port))) {
                String group = AdvancedContraptionControllerBlockEntity.dataPortGroupFor(
                        node.source(), port);
                if (!group.isBlank()
                        && (node.hasInput(group) || node.defaultValue(group) != null)) {
                    AdvancedGraphDocument.Value map = value(node, group, operations);
                    if ("map".equals(map.type()) && map.readPayload().contains(port, Tag.TAG_COMPOUND)) {
                        val = convertValue(AdvancedGraphDocument.Value.fromTag(
                                map.readPayload().getCompound(port)), node.inputTypes().get(port));
                    }
                }
            }
            val = inlineMapInput(this, node, port, val, operations);
            if("strength".equals(port) && AdvancedGraphCatalog.isShipControlType(node.type())){
                val = AdvancedGraphDocument.Value.number(com.rieno.gadgetsandgizmos.lib.scm.ScmControlInputs.strength(val.asNumber()));
            }
            recordLiveInput(node, key, port, val);
            return val;
        }

        // Resolve wired targets before evaluating data ports or executing side effects
        private void bindTarget(NodeInstruction node, int[] operations){
            if(controller == null || node.resolvingTarget || !node.hasInput("target")
                    || !"target".equals(node.inputTypes().get("target"))) return;
            node.resolvingTarget = true;
            try{
                AdvancedGraphDocument.Value value = value(node, "target", operations);
                if(Objects.equals(value, node.boundTargetValue) && !node.data().getBoolean("WiredTargetSchemaPending")) return;
                node.boundTargetValue = value;
                List<AdvancedGraphDocument.Edge> edges = node.targetEdges;
                if(!AdvancedGraphTargets.apply(controller, node.source(), value, edges)) return;
                var inputTypes = GraphPortOrder.copy(AdvancedGraphCatalog.inputs(node.source()));
                var outputTypes = GraphPortOrder.copy(AdvancedGraphCatalog.outputs(node.source()));
                // Keep active port iterators valid while a wired target changes its schema
                node.inputTypes = inputTypes;
                node.outputTypes = outputTypes;
                node.compileInlineFields();
                node.compileLibraryInputs();
                node.inputPorts = node.inputTypes.keySet().toArray(String[]::new);
                node.inputs.clear();node.defaults.clear();node.connectedPorts.clear();
                List<AdvancedGraphDocument.Edge> incoming = edges.stream().filter(edge -> node.id().equals(edge.toNode())).toList();
                CompiledProgram.compileInputs(node, program.nodes, incoming);
                node.compileConnectedInputPorts();node.targetWritePorts.clear();
                CompiledProgram.compileTargetWrites(node, incoming);
                retainedOutputs.clear();
                presentationOutputs.clear();
                observationStructureChanged = true;
                for(var script : program.luaNodes){ script.scriptInputs.clear(); script.scriptColorInputs.clear(); }
                outputs.keySet().removeIf(key -> key.startsWith(node.id() + ":"));
            }finally{
                node.resolvingTarget = false;
            }
        }

        // Trace interaction ownership through scalar and map expressions without adding visible ports
        private @Nullable UUID inputPlayer(NodeInstruction node, String port){
            Set<UUID> players = new HashSet<>();
            ValueExpression input = node.input(port);
            if(input instanceof EdgeExpression edge) collectPlayers(edge.from, edge.fromPort, players, new HashSet<>());
            return players.size() == 1 ? players.iterator().next() : null;
        }
        private void collectPlayers(NodeInstruction node, String port, Set<UUID> players, Set<String> visited){
            if(!visited.add(node.portKey(port))) return;
            if(isInteractiveOutput(node.portKey(port))){
                var submission = interactionOutputs.submission(node.portKey(port));
                if(submission != null && submission.playerId() != null) players.add(submission.playerId());
                return;
            }
            UUID id = controller == null ? null : controller.graphInputPlayer(node.source());
            if(id == null && currentGameTime - bindingChangeTicks.getOrDefault(node.bindingId(), Long.MIN_VALUE / 2) <= 4){
                id = changedBindingPlayers.get(node.bindingId());
            }
            if(id != null) players.add(id);
            for(String inputPort : node.connectedInputPorts()){
                ValueExpression input = node.input(inputPort);
                if(input instanceof EdgeExpression edge) collectPlayers(edge.from, edge.fromPort, players, visited);
            }
        }

        // Combine explicitly supplied inline fields into their parent MAP input.
        private AdvancedGraphDocument.Value inlineMapInput(
                Frame frame, NodeInstruction node, String port,
                AdvancedGraphDocument.Value current, int[] operations
        ) {
            CompoundTag mappings = node.data().getCompound(AdvancedGraphCatalog.INLINE_MAP_INPUTS_TAG);
            if (mappings.isEmpty()) {
                return current;
            }
            AdvancedGraphDocument.Value normalized = inferBodyOverride(current);
            CompoundTag values = PlayerGraphValue.isMapType(normalized.type())
                    ? normalized.readPayload().copy() : new CompoundTag();
            boolean matched = false;
            boolean changed = false;
            for (String inlinePort : mappings.getAllKeys()) {
                CompoundTag mapping = mappings.getCompound(inlinePort);
                if (!port.equals(mapping.getString(AdvancedGraphCatalog.INLINE_MAP_SOURCE_TAG))) {
                    continue;
                }
                matched = true;
                if (!node.hasInput(inlinePort) && node.defaultValue(inlinePort) == null) {
                    continue;
                }
                String key = mapping.getString(AdvancedGraphCatalog.INLINE_MAP_KEY_TAG);
                if (key.isBlank()) {
                    continue;
                }
                values.put(key, frame.value(node, inlinePort, operations).toTag());
                changed = true;
            }
            if (!matched || !changed) {
                return current;
            }
            return AdvancedGraphDocument.Value.map(values);
        }

        // Get the output
        private AdvancedGraphDocument.Value output(NodeInstruction node, String port, int[] operations) {
            if(!AdvancedGraphCatalog.isNodeDisabled(node.type())) bindTarget(node, operations);
            if(!recordLiveValues){
                if(presentationSample && program == compiledProgram){
                    var result = presentationOutputs.read(node.outputPort(port), cacheFrame,
                            output -> output.node.retainsOutputs || output.node.inlineFields.containsKey(output.port),
                            output -> previewOutput(output.node, output.port, operations));
                    outputs.put(node.portKey(port), result);
                    return result;
                }
                return previewOutput(node, port, operations);
            }
            if(simulationOnly || program != compiledProgram) return outputFor(this, node, port, operations);
            var value = retainedOutputs.read(node.outputPort(port), cacheFrame,
                    output -> output.node.retainsOutputs || output.node.inlineFields.containsKey(output.port),
                    output -> outputFor(this, output.node, output.port, operations),
                    (output, result) -> publishOutput(output.node, output.port, result));
            outputs.put(node.portKey(port), value);
            return value;
        }

        private AdvancedGraphDocument.Value previewOutput(NodeInstruction node, String port, int[] operations){
            return state.evaluate(previewState, () -> {
                    java.util.function.Supplier<AdvancedGraphDocument.Value> evaluate = () ->
                            GraphValueMirrors.sample(liveOutputs, node.portKey(port),
                                    key -> retainedPreviewOutput(node, port),
                                    () -> outputFor(this, node, port, operations));
                    return GraphValueMirrors.sample(previewOutputs, node.portKey(port),
                            key -> previewPlan != null && previewPlan.unchanged(node.id()) && snapshotPreviewOutput(node, port), evaluate);
            });
        }

        // Record the live input
        private void recordLiveInput(NodeInstruction node, String key, String port,
                                     AdvancedGraphDocument.Value val) {
            if (recordLiveValues) {
                boolean changed = putLiveInput(key, val);
                if (changed && !simulationOnly && controller != null) {
                    controller.persistGraphPortValue(
                            node.id(), node.data(), port, false, val);
                }
            }
        }

        // Refresh derived values between state changes in the same execution frame
        private void seedStateOutput(NodeInstruction node, String port, AdvancedGraphDocument.Value val){
            if(recordLiveValues && !simulationOnly) retainedOutputs.invalidate(node.outputPort(port));
            Set<String> affected = dataDependencies.affectedNodes(node.id(), port);
            for(String id : affected){
                var dependent = program.node(id);
                if(dependent != null) for(String key : dependent.portKeys.values()) outputs.remove(key);
            }
            seedOutput(node, port, val);
        }

        // Seed the output
        private void seedOutput(NodeInstruction node, String port, AdvancedGraphDocument.Value val) {
            String key = node.portKey(port);
            outputs.put(key, val);
            if(recordLiveValues && !simulationOnly && program == compiledProgram){
                retainedOutputs.seed(node.outputPort(port), cacheFrame, val,
                        (output, result) -> publishOutput(output.node, output.port, result));
                return;
            }
            publishOutput(node, port, val);
        }

        private void publishOutput(NodeInstruction node, String port, AdvancedGraphDocument.Value val){
            String key = node.portKey(port);
            outputs.put(key, val);
            if (recordLiveValues) {
                boolean changed = putLiveOutput(key, val);
                if (changed && !simulationOnly && controller != null) {
                    controller.persistGraphPortValue(
                            node.id(), node.data(), port, true, val);
                }
            }
        }

        // Get the cached output
        private AdvancedGraphDocument.Value cachedOutput(NodeInstruction node, String port) {
            return outputs.get(node.portKey(port));
        }

        // Begin the output
        private boolean beginOutput(NodeInstruction node, String port) {
            return evaluatingOutputs.add(node.portKey(port));
        }

        // End the output
        private void endOutput(NodeInstruction node, String port) {
            evaluatingOutputs.remove(node.portKey(port));
        }

        // Begin the execution
        private boolean beginExecution(NodeInstruction node) {
            int idx = node.index();
            if (executingNodes[idx]) {
                return false;
            }
            executingNodes[idx] = true;
            return true;
        }

        // End the execution
        private void endExecution(NodeInstruction node) {
            executingNodes[node.index()] = false;
        }
    }

    // Store the constant expression
    private record ConstantExpression(AdvancedGraphDocument.Value value) implements ValueExpression {
        // Evaluate the constant expression
        @Override
        public AdvancedGraphDocument.Value evaluate(Frame frame, int[] operations) {
            return value;
        }
    }

    // Handle the edge expression
    private static final class EdgeExpression implements ValueExpression {
        // Source object
        private final NodeInstruction from;
        // From port
        private final String fromPort;
        // Expected type
        private final String expectedType;

        // Initialize the edge expression
        private EdgeExpression(NodeInstruction from, String fromPort, String expectedType) {
            this.from = from;
            this.fromPort = fromPort;
            this.expectedType = expectedType;
        }

        // Evaluate the edge expression
        @Override
        public AdvancedGraphDocument.Value evaluate(Frame frame, int[] operations) {
            AdvancedGraphDocument.Value val = frame.output(from, fromPort, operations);
            return expectedType == null || "any".equals(expectedType)
                    ? val : convertValue(val, expectedType);
        }
    }

    // Store the exec edge
    private record ExecEdge(String edgeKey, NodeInstruction target, String incomingPort) {
    }

    // Handle the node instruction
    private record OutputPort(NodeInstruction node, String port){}
    private record InlineField(String source, String key){}

    // Retain only deterministic transforms; stateful, world and extension sources keep frame sampling.
    private static boolean retainsOutputs(String type){
        if("createthrusters:local_to_world".equals(type)) return false;
        if(AdvancedGraphCatalog.collectionNode(type) != null) return true;
        var math = AdvancedGraphCatalog.mathNode(type);
        if(math != null) return !math.definition().stateful();
        return switch(type){
            case "constant_number", "constant_boolean", "constant_string", "constant_color", "image_reference", "createthrusters:gradient",
                    "not", "and", "or", "xor", "nor", "nand", "xnor", "compare",
                    "add", "subtract", "multiply", "divide", "modulo", "min", "max", "average",
                    "absolute", "sin", "cos", "math_sqrt", "math_tan", "math_acos", "math_asin",
                    "math_atan", "math_atan2", "math_power", "math_exp", "math_ln", "math_log",
                    "round", "floor", "ceil", "-x", "data_branch", "switch", "reroute",
                    "list_create", "list_get", "arr_get", "arr_sort", "arr_slice", "arr_append_arr",
                    "collection_merge", "arr_add", "arr_add_unique", "arr_insert", "arr_remove", "arr_clear",
                    "arr_find", "arr_contains", "arr_length", "arr_last_index", "arr_sort_desc", "arr_filter",
                    "map_create", "map_get", "split_list", "json_split", "break_out", "string_concat",
                    "split_string", "str_split", "str_reverse", "str_append", "str_prepend", "str_trim", "str_replace",
                    "str_length", "str_contains", "str_starts_with", "str_ends_with", "str_upper", "str_lower",
                    "str_parse_array", "str_join_array", "str_regex", "substring", "find_in_string", "convert_type",
                    "validate_number", "clamp", "map_range", "deadzone", "lqr_controller",
                    "vector_multiply", "vector_subtract", "vector_add", "vector_invert", "vector_magnitude",
                    "vector_difference", "vector_distance", "quaternion_to_euler", "quaternion_to_tait_bryan",
                    "euler_to_quaternion", "tait_bryan_to_quaternion", "euler_to_tait_bryan", "tait_bryan_to_euler" -> true;
            default -> false;
        };
    }

    private static final class NodeInstruction {
        private static final ValueExpression ZERO = new ConstantExpression(AdvancedGraphDocument.Value.number(0));
        private static final ExecEdge[] NO_EXEC_EDGES = new ExecEdge[0];
        private static final String[] NO_PORTS = new String[0];
        // Index
        private final int index;
        // Node instruction source
        private final AdvancedGraphDocument.Node source;
        // Binding id
        private final String bindingId;
        // Variable
        private final String variable;
        // Trigger event
        private final String triggerEvent;
        // Current immutable input schema
        private Map<String, String> inputTypes;
        // Current immutable output schema
        private Map<String, String> outputTypes;
        private AdvancedGraphDocument.Value boundTargetValue;
        private boolean resolvingTarget;
        private List<AdvancedGraphDocument.Edge> targetEdges = List.of();
        // Tracked inputs
        private final Map<String, ValueExpression> inputs = new HashMap<>();
        // Tracked defaults
        private final Map<String, AdvancedGraphDocument.Value> defaults = new HashMap<>();
        // Tracked exec targets
        private final Map<String, ExecEdge[]> execTargets = new HashMap<>();
        // Tracked connected ports
        private final Set<String> connectedPorts = new HashSet<>();
        // Tracked connected output ports
        private final Set<String> connectedOutputPorts = new HashSet<>();
        // Tracked exec output ports
        private final Set<String> execOutputPorts = new LinkedHashSet<>();
        // Target write ports
        private final Set<String> targetWritePorts = new LinkedHashSet<>();
        // Tracked inactive branch outputs
        private final Map<String, Set<String>> inactiveBranchOutputs = new HashMap<>();
        // Tracked port keys
        private final Map<String, String> portKeys = new HashMap<>();
        private final Map<String, OutputPort> outputPorts = new HashMap<>();
        private final Map<String, InlineField> inlineFields = new HashMap<>();
        private final GraphInputSnapshot<String, AdvancedGraphDocument.Value, GraphValue> libraryInputs = new GraphInputSnapshot<>(
                value -> value.copy());
        private List<String> libraryInputPorts;
        private final boolean retainsOutputs;
        private final GraphInputSnapshot<String, AdvancedGraphDocument.Value, GraphValue> scriptInputs = new GraphInputSnapshot<>(
                value -> value.copy());
        private final Map<String, Boolean> scriptColorInputs = new HashMap<>();
        // Input ports
        private String[] inputPorts;
        // Prepared text input order
        private final GraphTextInputs.CompiledJoin textJoin;
        private final com.rieno.gadgetsandgizmos.lib.graph.GradientGraphNode.Compiled gradient;
        private final AdvancedGraphDocument.Value gradientValue;
        private final CompoundTag scriptData;
        private final LuaGraphNode.ValidationCache scriptValidation;
        private com.rieno.gadgetsandgizmos.lib.script.ScriptPorts.RuntimeSchema scriptSchema;
        private List<String> scriptInputPorts;
        private List<AdvancedGraphDocument.Edge> scriptEdges = List.of();
        // Current connected input ports
        private String[] connectedInputPorts = NO_PORTS;

        // Initialize the node instruction
        private NodeInstruction(int idx, AdvancedGraphDocument.Node src, String bindingId,
                                String variable, String triggerEvent, Map<String, String> inputTypes,
                                Map<String, String> outputTypes) {
            this.index = idx;
            this.source = src;
            this.retainsOutputs = retainsOutputs(src.type());
            this.gradient = "createthrusters:gradient".equals(src.type()) ? com.rieno.gadgetsandgizmos.lib.graph.GradientGraphNode.compile(src.data()) : null;
            this.gradientValue = gradient == null ? null : fromLibraryValue(gradient.gradient());
            this.scriptData = "createthrusters:lua".equals(src.type()) ? src.data().copy() : null;
            this.scriptValidation = scriptData == null ? null : new LuaGraphNode.ValidationCache();
            this.scriptSchema = scriptData == null ? null : com.rieno.gadgetsandgizmos.lib.script.ScriptPorts.runtimeSchema(inputTypes, outputTypes);
            this.scriptInputPorts = scriptData == null ? List.of() : inputTypes.entrySet().stream()
                    .filter(entry -> !"exec".equals(entry.getValue())).map(Map.Entry::getKey).toList();
            this.bindingId = bindingId;
            this.variable = variable;
            this.triggerEvent = triggerEvent;
            this.inputTypes = GraphPortOrder.copy(inputTypes);
            this.outputTypes = GraphPortOrder.copy(outputTypes);
            this.inputPorts = this.inputTypes.keySet().toArray(String[]::new);
            compileLibraryInputs();
            this.textJoin = "string_concat".equals(src.type()) ? GraphTextInputs.compileJoin(src.data()) : null;
            compileInlineFields();
            for (String port : this.inputTypes.keySet()) {
                portKeys.put(port, src.id() + ":" + port);
            }
            for (String port : this.outputTypes.keySet()) {
                portKeys.putIfAbsent(port, src.id() + ":" + port);
            }
        }

        // Get the index
        private int index() {
            return index;
        }

        // Get the source
        private AdvancedGraphDocument.Node source() {
            return source;
        }

        // Get the id
        private String id() {
            return source.id();
        }

        // Get the type
        private String type() {
            return source.type();
        }

        // Get the data
        private CompoundTag data() {
            return scriptData == null ? source.data() : scriptData;
        }

        // Get the binding id
        private String bindingId() {
            return bindingId;
        }

        // Get the variable
        private String variable() {
            return variable;
        }

        // Trigger the event
        private String triggerEvent() {
            return triggerEvent;
        }

        // Get the input types
        private Map<String, String> inputTypes() {
            return inputTypes;
        }

        // Get the output types
        private Map<String, String> outputTypes() {
            return outputTypes;
        }

        // Get the input ports
        private String[] inputPorts() {
            return inputPorts;
        }

        // Get the connected input ports
        private String[] connectedInputPorts() {
            return connectedInputPorts;
        }

        // Compile the connected input ports
        private void compileConnectedInputPorts() {
            if (connectedPorts.isEmpty()) {
                connectedInputPorts = NO_PORTS;
                return;
            }
            List<String> ports = new ArrayList<>();
            for (String port : inputPorts) {
                if (connectedPorts.contains(port)) {
                    ports.add(port);
                }
            }
            connectedInputPorts = ports.toArray(String[]::new);
        }

        // Get the port key
        private String portKey(String port) {
            return portKeys.computeIfAbsent(port, key -> id() + ":" + key);
        }

        private OutputPort outputPort(String port){
            return outputPorts.computeIfAbsent(port, key -> new OutputPort(this, key));
        }

        private void compileInlineFields(){
            inlineFields.clear();
            var mappings = data().getCompound(AdvancedGraphCatalog.INLINE_MAP_OUTPUTS_TAG);
            for(String port : mappings.getAllKeys()){
                var mapping = mappings.getCompound(port);
                String source = mapping.getString(AdvancedGraphCatalog.INLINE_MAP_SOURCE_TAG);
                String key = mapping.getString(AdvancedGraphCatalog.INLINE_MAP_KEY_TAG);
                if(!source.isBlank() && !key.isBlank() && !source.equals(port)) inlineFields.put(port, new InlineField(source, key));
            }
        }

        private void compileLibraryInputs(){
            libraryInputs.clear();
            libraryInputPorts = inputTypes.entrySet().stream().filter(entry -> !"exec".equals(entry.getValue())).map(Map.Entry::getKey).toList();
        }

        // Get the input
        private ValueExpression input(String port) {
            return inputs.getOrDefault(port, ZERO);
        }

        // Check if this has input
        private boolean hasInput(String port) {
            return connectedPorts.contains(port);
        }

        // Check if this has connected output
        private boolean hasConnectedOutput(String port) {
            return connectedOutputPorts.contains(port);
        }

        // Create the default value
        private AdvancedGraphDocument.Value defaultValue(String port) {
            return defaults.get(port);
        }

        // Get the exec targets
        private ExecEdge[] execTargets(String port) {
            return execTargets.getOrDefault(port, NO_EXEC_EDGES);
        }

        // Check if this has exec output
        private boolean hasExecOutput(String port) {
            return execOutputPorts.contains(port);
        }

        // Get the exec output ports
        private Set<String> execOutputPorts() {
            return execOutputPorts;
        }

        // Get the target write ports
        private Set<String> targetWritePorts() {
            return targetWritePorts;
        }

        // Get the inactive branch output bindings
        private Set<String> inactiveBranchOutputBindings(String selectedPort) {
            return inactiveBranchOutputs.getOrDefault(selectedPort, Set.of());
        }
    }

    // Get the output bindings which must be cleared for an inactive branch
    private static Set<String> inactiveBranchOutputBindings(
            AdvancedGraphDocument graph,
            String branchId,
            String selectedPort
    ) {
        if (graph == null) {
            return Set.of();
        }
        return AdvancedGraphProgram.compile(graph)
                .inactiveBranchOutputBindings(branchId, selectedPort);
    }

    // Handle the compiled program
    private static final class CompiledProgram {
        private static final NodeInstruction[] NO_NODES = new NodeInstruction[0];
        // Graph
        private final AdvancedGraphDocument graph;
        // Tracked nodes
        private final Map<String, NodeInstruction> nodes;
        private final Map<String, NodeInstruction> functionNodeIndex = new HashMap<>();
        private final Map<String, NodeInstruction> functionCallIndex = new HashMap<>();
        private final NodeInstruction[] luaNodes;
        private final Set<String> luaNodeIds;
        private final com.rieno.gadgetsandgizmos.lib.graph.GraphTelemetryDemand<String> telemetryDemand =
                new com.rieno.gadgetsandgizmos.lib.graph.GraphTelemetryDemand<>();
        private final Set<String> passivePortKeys;
        private final boolean hasGraphPresentation;
        // Tick nodes
        private final NodeInstruction[] tickNodes;
        private final NodeInstruction[] chatNodes;
        // Periodic nodes
        private final NodeInstruction[] periodicNodes;
        // Graph ready nodes
        private final NodeInstruction[] graphReadyNodes;
        // Input nodes
        private final NodeInstruction[] inputNodes;
        // Pulse on change nodes
        private final NodeInstruction[] pulseOnChangeNodes;
        // Physical interaction nodes
        private final NodeInstruction[] physicalInteractionNodes;
        // Profiler nodes
        private final NodeInstruction[] profilerNodes;
        // HUD nodes
        private final NodeInstruction[] hudNodes;
        // Passive nodes
        private final NodeInstruction[] passiveNodes;
        // Camera controls run even when their output values are not sampled
        private final NodeInstruction[] cameraNodes;
        // Ship command nodes
        private final NodeInstruction[] shipCommandNodes;
        // Tracked trigger nodes
        private final Map<String, NodeInstruction[]> triggerNodes;
        // Tracked key nodes
        private final Map<String, NodeInstruction[]> keyNodes;
        // Tracked mouse nodes
        private final Map<String, NodeInstruction[]> mouseNodes;
        // Input nodes by binding
        private final Map<String, NodeInstruction[]> inputNodesByBinding;
        // Wireless input nodes indexed by binding
        private final Map<String, NodeInstruction[]> wirelessInputNodesByBinding;
        // Tracked channel change nodes
        private final Map<String, NodeInstruction[]> channelChangeNodes;
        // Tracked redstone change nodes
        private final Map<String, NodeInstruction[]> redstoneChangeNodes;
        // Tracked variable change nodes
        private final Map<String, NodeInstruction[]> variableChangeNodes;
        // Tracked polled bindings
        private final Set<String> polledBindings;
        // Tracked graph owned bindings
        private final Set<String> graphOwnedBindings;
        // Tracks whether connected HUD inputs are available
        private final boolean hasConnectedHudInputs;
        // Tracks whether HUD inputs sampled is set
        private boolean hudInputsSampled;

        // Initialize the compiled program
        private CompiledProgram(AdvancedGraphDocument graph,
                                Map<String, NodeInstruction> nodes,
                                NodeInstruction[] tickNodes,
                                NodeInstruction[] periodicNodes,
                                NodeInstruction[] graphReadyNodes,
                                NodeInstruction[] inputNodes,
                                NodeInstruction[] pulseOnChangeNodes,
                                 NodeInstruction[] physicalInteractionNodes,
                                 NodeInstruction[] profilerNodes,
                                 NodeInstruction[] hudNodes,
                                 NodeInstruction[] passiveNodes,
                                 NodeInstruction[] shipCommandNodes,
                                 Map<String, NodeInstruction[]> triggerNodes,
                                 Map<String, NodeInstruction[]> keyNodes,
                                 Map<String, NodeInstruction[]> mouseNodes,
                                 Map<String, NodeInstruction[]> inputNodesByBinding,
                                Map<String, NodeInstruction[]> wirelessInputNodesByBinding,
                                Map<String, NodeInstruction[]> channelChangeNodes,
                                Map<String, NodeInstruction[]> redstoneChangeNodes,
                                Map<String, NodeInstruction[]> variableChangeNodes,
                                Set<String> polledBindings,
                                Set<String> graphOwnedBindings) {
            this.graph = graph;
            this.nodes = Map.copyOf(nodes);
            for(NodeInstruction node : this.nodes.values()){
                String function = node.data().getString(AdvancedGraphFunctions.RUNTIME_FUNCTION_ID);
                if(!function.isBlank()) functionNodeIndex.putIfAbsent(function + "/" + node.data().getString(AdvancedGraphFunctions.RUNTIME_SOURCE_NODE_ID), node);
                if(AdvancedGraphFunctions.CALL_TYPE.equals(node.type())) functionCallIndex.putIfAbsent(node.data().getString(AdvancedGraphFunctions.FUNCTION_ID), node);
            }
            this.luaNodes = nodes.values().stream().filter(node -> "createthrusters:lua".equals(node.type())).toArray(NodeInstruction[]::new);
            this.luaNodeIds = java.util.Arrays.stream(luaNodes).map(NodeInstruction::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
            this.chatNodes = nodes.values().stream().filter(node -> "watch_chat".equals(node.type()))
                    .toArray(NodeInstruction[]::new);
            this.tickNodes = tickNodes;
            this.periodicNodes = periodicNodes;
            this.graphReadyNodes = graphReadyNodes;
            this.inputNodes = inputNodes;
            this.pulseOnChangeNodes = pulseOnChangeNodes;
            this.physicalInteractionNodes = physicalInteractionNodes;
            this.profilerNodes = profilerNodes;
            this.hudNodes = hudNodes;
            this.passiveNodes = passiveNodes;
            Set<String> passivePorts = new HashSet<>();
            for(var node : passiveNodes) node.outputTypes().forEach((port, type) -> { if(!"exec".equals(type)) passivePorts.add(node.portKey(port)); });
            this.passivePortKeys = Set.copyOf(passivePorts);
            this.hasGraphPresentation = java.util.Arrays.stream(hudNodes).anyMatch(node -> "acc_display_graph".equals(node.type()));
            this.cameraNodes = java.util.Arrays.stream(passiveNodes)
                    .filter(node -> "camera".equals(node.type())).toArray(NodeInstruction[]::new);
            this.shipCommandNodes = shipCommandNodes;
            this.triggerNodes = Map.copyOf(triggerNodes);
            this.keyNodes = Map.copyOf(keyNodes);
            this.mouseNodes = Map.copyOf(mouseNodes);
            this.inputNodesByBinding = Map.copyOf(inputNodesByBinding);
            this.wirelessInputNodesByBinding = Map.copyOf(wirelessInputNodesByBinding);
            this.channelChangeNodes = Map.copyOf(channelChangeNodes);
            this.redstoneChangeNodes = Map.copyOf(redstoneChangeNodes);
            this.variableChangeNodes = Map.copyOf(variableChangeNodes);
            this.polledBindings = Set.copyOf(polledBindings);
            this.graphOwnedBindings = Set.copyOf(graphOwnedBindings);
            boolean connectedHudInputs = false;
            for (NodeInstruction node : hudNodes) {
                if (node.connectedInputPorts().length > 0) {
                    connectedHudInputs = true;
                    break;
                }
            }
            this.hasConnectedHudInputs = connectedHudInputs;
        }

        // Create an empty compiled program
        private static CompiledProgram empty(AdvancedGraphDocument graph) {
            return compile(graph, graph);
        }

        // Compile the compiled program
        private static CompiledProgram compile(AdvancedGraphDocument sourceGraph,
                                               AdvancedGraphDocument executionGraph) {
            if (sourceGraph == null) {
                sourceGraph = new AdvancedGraphDocument();
            }
            if (executionGraph == null) {
                executionGraph = sourceGraph;
            }
            // ------------------------------------PROGRAM STATE------------------------------------
            Map<String, Integer> indexes = new LinkedHashMap<>();
            Map<String, NodeInstruction> nodes = new LinkedHashMap<>();
            Map<String, List<AdvancedGraphDocument.Edge>> incoming = new HashMap<>();
            Map<PortKey, List<AdvancedGraphDocument.Edge>> outgoing = new HashMap<>();
            List<NodeInstruction> tickNodes = new ArrayList<>();
            List<NodeInstruction> periodicNodes = new ArrayList<>();
            List<NodeInstruction> graphReadyNodes = new ArrayList<>();
            List<NodeInstruction> inputNodes = new ArrayList<>();
            List<NodeInstruction> pulseOnChangeNodes = new ArrayList<>();
            List<NodeInstruction> physicalInteractionNodes = new ArrayList<>();
            List<NodeInstruction> profilerNodes = new ArrayList<>();
            List<NodeInstruction> hudNodes = new ArrayList<>();
            List<NodeInstruction> passiveNodes = new ArrayList<>();
            List<NodeInstruction> shipCommandNodes = new ArrayList<>();
            Map<String, List<NodeInstruction>> triggerNodes = new HashMap<>();
            Map<String, List<NodeInstruction>> keyNodes = new HashMap<>();
            Map<String, List<NodeInstruction>> mouseNodes = new HashMap<>();
            Map<String, List<NodeInstruction>> inputNodesByBinding = new HashMap<>();
            Map<String, List<NodeInstruction>> wirelessInputNodesByBinding = new HashMap<>();
            Map<String, List<NodeInstruction>> channelChangeNodes = new HashMap<>();
            Map<String, List<NodeInstruction>> redstoneChangeNodes = new HashMap<>();
            Map<String, List<NodeInstruction>> variableChangeNodes = new HashMap<>();
            Set<String> polledBindings = new LinkedHashSet<>();
            Set<String> graphOwnedBindings = new LinkedHashSet<>();

            // ------------------------------------NODE INSTRUCTIONS------------------------------------
            int idx = 0;
            for (AdvancedGraphDocument.Node src : executionGraph.nodes()) {
                if (src == null) {
                    continue;
                }
                indexes.put(src.id(), idx);
                String binding = bindingId(src);
                NodeInstruction node = new NodeInstruction(idx++, src, binding,
                        src.data().getString("Variable"),
                        src.data().getString("Event"),
                        AdvancedGraphCatalog.inputs(src),
                        AdvancedGraphCatalog.outputs(src));
                nodes.put(src.id(), node);
                if ("variable_get".equals(src.type())
                        || "display_link_input".equals(src.type())
                        || "compute_cluster_stats".equals(src.type())
                        || AdvancedGraphFunctions.CALL_TYPE.equals(src.type())
                        || "camera".equals(src.type())
                        || "ship_tracker".equals(src.type())
                        || "portable_tracker".equals(src.type())
                        || "controller_tracker".equals(src.type())
                        || AdvancedGraphCatalog.isShipControlPassiveType(src.type())) {
                    passiveNodes.add(node);
                } else if (AdvancedGraphCatalog.isShipControlType(src.type())) {
                    shipCommandNodes.add(node);
                }
                if (isGraphOwnedBinding(src, binding)) {
                    graphOwnedBindings.add(binding);
                }
                switch (src.type()) {
                    case "event_tick", "pulse_if" -> tickNodes.add(node);
                    case "event_graph_ready" -> graphReadyNodes.add(node);
                    case "event_periodic" -> periodicNodes.add(node);
                    case "createthrusters:generate_pulse" -> add(triggerNodes, com.rieno.gadgetsandgizmos.lib.graph.ManualPulseNode.event(node.id()), node);
                    case "event_trigger" -> add(triggerNodes, node.triggerEvent(), node);
                    case "event_named_controller" -> add(triggerNodes, "named:" + node.triggerEvent().trim(), node);
                    case "event_key" -> add(keyNodes, binding, node);
                    case "mouse_input" -> add(mouseNodes, mouseInput(src), node);
                    case "controller_channel_input", "gamepad_input", "local_redstone_input",
                         "discovered_target_input", "linker_face_input" -> {
                        inputNodes.add(node);
                        add(inputNodesByBinding, binding, node);
                        if (!binding.isBlank()) {
                            polledBindings.add(binding);
                        }
                    }
                    case "wireless_frequency_input" -> {
                        inputNodes.add(node);
                        add(inputNodesByBinding, binding, node);
                        if (!binding.isBlank()) {
                            polledBindings.add(binding);
                        }
                    }
                    case "event_channel_change" -> {
                        add(channelChangeNodes, binding, node);
                        if (!binding.isBlank()) {
                            polledBindings.add(binding);
                        }
                    }
                    case "event_redstone_change" -> {
                        add(redstoneChangeNodes, binding, node);
                        if (!binding.isBlank()) {
                            polledBindings.add(binding);
                        }
                    }
                    case "event_variable_change" -> add(variableChangeNodes, node.variable(), node);
                    case "event_physical_interaction" -> physicalInteractionNodes.add(node);
                    case "pulse_on_change", "event_value_change" -> pulseOnChangeNodes.add(node);
                    case "profiler_fps", "profiler_mspt", "profiler_tps", "profiler_frametime" ->
                            profilerNodes.add(node);
                    case "hud_element", "advanced_hud_element", "acc_display_widget", "acc_hologram_widget",
                            "acc_display_graph", "acc_display_plotter", "acc_display_external",
                            "acc_display_camera_source",
                            "acc_display_crn", "acc_display_shipping_information",
                            "acc_display_scm_information", "acc_display_compute_module_stats" ->
                            hudNodes.add(node);
                    default -> {
                    }
                }
            }

            // ------------------------------------EDGE INDEX------------------------------------
            var scriptEdges = List.copyOf(executionGraph.edges());
            for(var node : nodes.values()) if("createthrusters:lua".equals(node.type())) node.scriptEdges = scriptEdges;
            for (AdvancedGraphDocument.Edge edge : executionGraph.edges()) {
                if (edge == null || !nodes.containsKey(edge.fromNode()) || !nodes.containsKey(edge.toNode())) {
                    continue;
                }
                incoming.computeIfAbsent(edge.toNode(), ignored -> new ArrayList<>()).add(edge);
                outgoing.computeIfAbsent(new PortKey(edge.fromNode(), edge.fromPort()), ignored -> new ArrayList<>()).add(edge);
                NodeInstruction src = nodes.get(edge.fromNode());
                if (src != null && !"exec".equals(src.outputTypes().get(edge.fromPort()))) {
                    src.connectedOutputPorts.add(edge.fromPort());
                }
            }

            // ------------------------------------PASSIVE NODES------------------------------------
            for (NodeInstruction node : nodes.values()) {
                node.targetEdges = executionGraph.edges();
                compileInputs(node, nodes, incoming.getOrDefault(node.id(), List.of()));
                node.compileConnectedInputPorts();
                compileExecOutputs(node, nodes, outgoing);
                compileTargetWrites(node, incoming.getOrDefault(node.id(), List.of()));
                if ("branch".equals(node.type())) {
                    node.inactiveBranchOutputs.put("true",
                            inactiveBranchOutputBindings(executionGraph, node.id(), "true"));
                    node.inactiveBranchOutputs.put("false",
                            inactiveBranchOutputBindings(executionGraph, node.id(), "false"));
                }
            }

            // ------------------------------------COMPILED PROGRAM------------------------------------
            return new CompiledProgram(sourceGraph, nodes,
                    array(tickNodes), array(periodicNodes), array(graphReadyNodes), array(inputNodes), array(pulseOnChangeNodes),
                    array(physicalInteractionNodes), array(profilerNodes), array(hudNodes),
                    array(passiveNodes), array(shipCommandNodes),
                    freeze(triggerNodes), freeze(keyNodes), freeze(mouseNodes), freeze(inputNodesByBinding),
                    freeze(wirelessInputNodesByBinding),
                    freeze(channelChangeNodes), freeze(redstoneChangeNodes), freeze(variableChangeNodes),
                    polledBindings, graphOwnedBindings);
        }

        // Compile the inputs
        private static void compileInputs(NodeInstruction node, Map<String, NodeInstruction> nodes,
                                          List<AdvancedGraphDocument.Edge> incoming) {
            Map<String, AdvancedGraphDocument.Edge> dataInputs = new HashMap<>();
            for (AdvancedGraphDocument.Edge edge : incoming) {
                String expectedType = node.inputTypes.get(edge.toPort());
                if ("exec".equals(expectedType)) {
                    continue;
                }
                dataInputs.putIfAbsent(edge.toPort(), edge);
                node.connectedPorts.add(edge.toPort());
            }
            Set<String> ports = new LinkedHashSet<>(node.inputTypes.keySet());
            ports.addAll(dataInputs.keySet());
            CompoundTag defaults = node.data().getCompound("Defaults");
            ports.addAll(defaults.getAllKeys());
            for (String port : ports) {
                node.inputs.put(port, compileInput(node, nodes, dataInputs.get(port), port));
                AdvancedGraphDocument.Value defaultValue = defaultValue(node.source(), port);
                if (defaultValue != null) {
                    node.defaults.put(port, defaultValue);
                }
            }
        }

        // Compile the input
        private static ValueExpression compileInput(NodeInstruction node, Map<String, NodeInstruction> nodes,
                                                    AdvancedGraphDocument.Edge edge, String port) {
            if (edge != null) {
                NodeInstruction from = nodes.get(edge.fromNode());
                if (from != null) {
                    return new EdgeExpression(from, edge.fromPort(),
                            "target".equals(port) && AdvancedGraphTargets.multiple(node.source()) ? "any" : node.inputTypes.get(port));
                }
            }
            AdvancedGraphDocument.Value defaultValue = defaultValue(node.source(), port);
            return new ConstantExpression(defaultValue == null ? AdvancedGraphDocument.Value.number(0) : defaultValue);
        }

        // Compile the exec outputs
        private static void compileExecOutputs(NodeInstruction node,
                                               Map<String, NodeInstruction> nodes,
                                               Map<PortKey, List<AdvancedGraphDocument.Edge>> outgoing) {
            Map<String, String> outputTypes = node.outputTypes();
            for (Map.Entry<String, String> entry : outputTypes.entrySet()) {
                if ("exec".equals(entry.getValue())) {
                    node.execOutputPorts.add(entry.getKey());
                }
            }
            for (String port : node.execOutputPorts) {
                List<ExecEdge> edges = new ArrayList<>();
                for (AdvancedGraphDocument.Edge edge : outgoing.getOrDefault(new PortKey(node.id(), port), List.of())) {
                    NodeInstruction target = nodes.get(edge.toNode());
                    if (target != null) {
                        edges.add(new ExecEdge(executionEdgeKey(edge), target, edge.toPort()));
                    }
                }
                node.execTargets.put(port, edges.toArray(ExecEdge[]::new));
            }
        }

        // Compile the target writes
        private static void compileTargetWrites(NodeInstruction node, List<AdvancedGraphDocument.Edge> incoming) {
            if ("set_block_data".equals(node.type())) {
                node.targetWritePorts.addAll(
                        setDataWritePorts(node.source(), incoming));
                return;
            }
            if ("direct_target_output".equals(node.type()) || "linker_face_output".equals(node.type())) {
                boolean hasValueInput = false;
                for (AdvancedGraphDocument.Edge edge : incoming) {
                    if ("value".equals(edge.toPort())) {
                        hasValueInput = true;
                        continue;
                    }
                    if (directTargetDataPort(node.inputTypes, edge.toPort())) {
                        node.targetWritePorts.add(edge.toPort());
                    }
                }
                CompoundTag prefilledInputs = node.data().getCompound("PrefilledInputs");
                for (String port : node.data().getCompound("Defaults").getAllKeys()) {
                    if (!prefilledInputs.contains(port) && directTargetDataPort(node.inputTypes, port)) {
                        node.targetWritePorts.add(port);
                    }
                }
                if (hasValueInput || node.targetWritePorts.isEmpty()) {
                    node.targetWritePorts.add("direct_signal");
                }
            }
        }

        // Create the default value
        private static AdvancedGraphDocument.Value defaultValue(AdvancedGraphDocument.Node node, String port) {
            CompoundTag defaults = node.data().getCompound("Defaults");
            if(("target".equals(port) || "source".equals(port))
                    && "target".equals(AdvancedGraphCatalog.inputs(node).get(port))){
                AdvancedGraphDocument.Value literal = defaults.contains(port)
                        ? AdvancedGraphDocument.Value.fromTag(defaults.getCompound(port)) : null;
                CompoundTag selected = com.rieno.gadgetsandgizmos.lib.graph.GraphTargetSelection.resolveDefaultBinding(
                        node.data().getCompound("source".equals(port) ? "SourceData" : "TargetData"),
                        literal == null ? null : literal.type(), literal == null ? null : literal.readPayload());
                if(!selected.isEmpty()) return AdvancedGraphDocument.Value.target(selected);
            }
            if (defaults.contains(port)) {
                return AdvancedGraphDocument.Value.fromTag(defaults.getCompound(port));
            }
            if("count".equals(node.type()) && "step".equals(port)
                    || "do_n".equals(node.type()) && "count".equals(port)){
                return AdvancedGraphDocument.Value.number(1);
            }
            if (AdvancedGraphCatalog.isShipCouplerCommandType(node.type())
                    && "endpoint".equals(port)) {
                return AdvancedGraphDocument.Value.number(-1.0D);
            }
            if (port == null || port.isEmpty()) {
                return null;
            }
            CompoundTag encoded = com.rieno.gadgetsandgizmos.lib.graph.GraphInputDefaults.configuredValue(node.data(), port);
            return encoded.isEmpty() ? null : AdvancedGraphDocument.Value.fromTag(encoded);
        }

        // Get the graph
        private AdvancedGraphDocument graph() {
            return graph;
        }

        // Get the node count
        private int nodeCount() {
            return nodes.size();
        }

        // Get the nodes
        private Map<String, NodeInstruction> nodes() {
            return nodes;
        }

        // Get the node
        private NodeInstruction node(String id) {
            return nodes.get(id);
        }

        // Get the function node
        private NodeInstruction functionNode(String functionId, String sourceNodeId) {
            return functionNodeIndex.get(functionId + "/" + sourceNodeId);
        }

        // Get the function call
        private NodeInstruction functionCall(String functionId) {
            return functionCallIndex.get(functionId);
        }

        // Update the nodes
        private NodeInstruction[] chatNodes(){ return chatNodes; }

        private NodeInstruction[] tickNodes() {
            return tickNodes;
        }

        // Get the periodic nodes
        private NodeInstruction[] periodicNodes() {
            return periodicNodes;
        }

        // Get the graph ready nodes
        private NodeInstruction[] graphReadyNodes() {
            return graphReadyNodes;
        }

        // Get the input nodes
        private NodeInstruction[] inputNodes() {
            return inputNodes;
        }

        // Get the pulse on change nodes
        private NodeInstruction[] pulseOnChangeNodes() {
            return pulseOnChangeNodes;
        }

        // Get the physical interaction nodes
        private NodeInstruction[] physicalInteractionNodes() {
            return physicalInteractionNodes;
        }

        // Get the profiler nodes
        private NodeInstruction[] profilerNodes() {
            return profilerNodes;
        }

        // Get the HUD nodes
        private NodeInstruction[] hudNodes() {
            return hudNodes;
        }

        // Get the passive nodes
        private NodeInstruction[] passiveNodes() {
            return passiveNodes;
        }

        // Get the ship command nodes
        private NodeInstruction[] shipCommandNodes() {
            return shipCommandNodes;
        }

        // Get the polled bindings
        private Set<String> polledBindings() {
            return polledBindings;
        }

        // Get the graph owned bindings
        private Set<String> graphOwnedBindings() {
            return graphOwnedBindings;
        }

        // Check if this has automatic event nodes
        private boolean hasAutomaticEventNodes() {
            return tickNodes.length > 0 || periodicNodes.length > 0 || pulseOnChangeNodes.length > 0;
        }

        // Check if this needs regular tick
        private boolean needsRegularTick(boolean samplePassiveOutputs) {
            return hasAutomaticEventNodes() || profilerNodes.length > 0
                    || !mouseNodes.isEmpty()
                    || needsHudInputSampling()
                    || samplePassiveOutputs && passiveNodes.length > 0
                    || !telemetryDemand.ports().isEmpty()
                    || cameraNodes.length > 0
                    || shipCommandNodes.length > 0;
        }

        // Check if this needs HUD input sampling
        private boolean needsHudInputSampling() {
            return hudNodes.length > 0 && (!hudInputsSampled || hasConnectedHudInputs);
        }

        // Begin the HUD input sample
        private boolean beginHudInputSample() {
            boolean sampleStaticInputs = !hudInputsSampled;
            hudInputsSampled = true;
            return sampleStaticInputs;
        }

        // Trigger the nodes
        private NodeInstruction[] triggerNodes(String eventId) {
            return triggerNodes.getOrDefault(eventId, NO_NODES);
        }

        // Handle key nodes for event
        private NodeInstruction[] keyNodesForEvent(String eventId) {
            return nodesMatchingEvent(keyNodes, eventId, "key:");
        }

        // Handle mouse nodes for event
        private NodeInstruction[] mouseNodesForEvent(String eventId) {
            return nodesMatchingEvent(mouseNodes, eventId, "mouse:");
        }

        // Get the input nodes for event
        private NodeInstruction[] inputNodesForEvent(String eventId) {
            return nodesMatchingEvent(inputNodesByBinding, eventId, "input:");
        }

        // Get the wireless input nodes for channel event
        private NodeInstruction[] wirelessInputNodesForChannelEvent(String eventId) {
            return nodesMatchingEvent(wirelessInputNodesByBinding, eventId, "channel:");
        }

        // Get the channel change nodes for event
        private NodeInstruction[] channelChangeNodesForEvent(String eventId) {
            return nodesMatchingEvent(channelChangeNodes, eventId, "channel:");
        }

        // Get the redstone change nodes for event
        private NodeInstruction[] redstoneChangeNodesForEvent(String eventId) {
            return nodesMatchingEvent(redstoneChangeNodes, eventId, "channel:");
        }

        // Get the variable change nodes
        private NodeInstruction[] variableChangeNodes(String variable) {
            return variableChangeNodes.getOrDefault(variable, NO_NODES);
        }

        // Get the nodes matching event
        private static NodeInstruction[] nodesMatchingEvent(
                Map<String, NodeInstruction[]> src,
                String eventId,
                String prefix) {
            if (src == null || src.isEmpty() || eventId == null || prefix == null || !eventId.startsWith(prefix)) {
                return NO_NODES;
            }
            List<NodeInstruction> matches = new ArrayList<>();
            src.forEach((binding, nodes) -> {
                if (eventMatchesBinding(eventId, prefix, binding)) {
                    matches.addAll(List.of(nodes));
                }
            });
            return matches.toArray(NodeInstruction[]::new);
        }

        // Check if the event matches the binding
        private static boolean eventMatchesBinding(String eventId, String prefix, String binding) {
            return binding != null && !binding.isBlank() && eventId.startsWith(prefix + binding)
                    && (eventId.length() == prefix.length() + binding.length()
                    || eventId.charAt(prefix.length() + binding.length()) == ':');
        }

        // Add the compiled program
        private static void add(Map<String, List<NodeInstruction>> target, String key, NodeInstruction node) {
            if (target == null || node == null || key == null || key.isBlank()) {
                return;
            }
            target.computeIfAbsent(key, ignored -> new ArrayList<>()).add(node);
        }

        // Get the array
        private static NodeInstruction[] array(List<NodeInstruction> nodes) {
            return nodes.toArray(NodeInstruction[]::new);
        }

        // Get the freeze
        private static Map<String, NodeInstruction[]> freeze(Map<String, List<NodeInstruction>> src) {
            Map<String, NodeInstruction[]> frozen = new HashMap<>();
            src.forEach((key, val) -> frozen.put(key, array(val)));
            return frozen;
        }
    }

    // Get the binding id
    private static String bindingId(AdvancedGraphDocument.Node node) {
        String binding = node.data().getString("BindingId");
        if (binding.isBlank()) {
            binding = node.data().getString("RouteBindingId");
        }
        if(binding.isBlank()) binding = node.data().getString("Channel");
        if(binding.isBlank() && switch(node.type()){
            case "discovered_target_input", "linker_face_input", "local_redstone_input", "wireless_frequency_input" -> true;
            default -> false;
        }) binding = "graph_" + node.id().replaceAll("[^A-Za-z0-9_]", "_");
        return "gamepad_input".equals(node.type())
                ? HardwareControllerBindings.forDevice(binding, node.data().getString(HardwareControllerBindings.DEVICE_SELECTOR)) : binding;
    }

    // Sample capture even when no mouse events arrive, so a graph can release or reacquire the mouse
    private void updateMouseCapture(CompiledProgram program, Frame frame){
        if(controller == null) return;
        Map<String, String> requests = new LinkedHashMap<>();
        Map<String, Integer> timeouts = new LinkedHashMap<>();
        int[] operations = frame.resetOperations();
        for(var nodes : program.mouseNodes.values()){
            for(var node : nodes){
                String input = mouseInput(node.source());
                boolean capture = capturesMouse(frame, node, operations);
                if(capture) requests.put(node.id(), input);
                if(("mouse_x".equals(input) || "mouse_y".equals(input))
                        && frame.value(node, "reset_axis", operations).asBoolean()){
                    int timeout = (int)Math.clamp(Math.round(frame.value(node, "timeout", operations).asNumber()), 1, 1200);
                    timeouts.merge(input, timeout, Math::min);
                }
                frame.seedOutput(node, "value", capture ? AdvancedGraphDocument.Value.number(controller.getMouseInputValue(input))
                        : retainedMouseOutput(node, "value"));
                frame.seedOutput(node, "active", capture ? AdvancedGraphDocument.Value.bool(controller.isMouseInputActive(input))
                        : retainedMouseOutput(node, "active"));
            }
        }
        if(!simulationOnly) controller.updateMouseCaptureRequests(requests, timeouts);
    }

    // Pausing capture retains each node's last reading until input resumes or a reset event arrives
    private AdvancedGraphDocument.Value retainedMouseOutput(NodeInstruction node, String port){
        return liveOutputs.getOrDefault(node.portKey(port), persistentOutputOr(node, port,
                "active".equals(port) ? AdvancedGraphDocument.Value.bool(false) : AdvancedGraphDocument.Value.number(0)));
    }

    // Saved nodes without the new input retain their previous capture behavior
    private static boolean capturesMouse(Frame frame, NodeInstruction node, int[] operations){
        return !node.hasInput("capture_input") && node.defaultValue("capture_input") == null
                || frame.value(node, "capture_input", operations).asBoolean();
    }

    // Handle mouse input
    private static String mouseInput(AdvancedGraphDocument.Node node) {
        String input = AdvancedContraptionControllerBlockEntity.normalizeMouseInput(
                node.data().getString("MouseInput"));
        return input.isBlank() ? "left_click" : input;
    }

    // Check if this is a graph owned binding
    private static boolean isGraphOwnedBinding(AdvancedGraphDocument.Node node, String binding) {
        return node.data().getBoolean("GraphOwnedBinding")
                || (binding != null && binding.startsWith("graph_"))
                || node.data().getString("RouteBindingId").startsWith("graph_");
    }

    // Store the port key
    private record PortKey(String nodeId, String port) {
    }

    // Capture once at input arrival and reuse that snapshot throughout its execution chain
    private RuntimeEvent event(String id, AdvancedGraphDocument.Value data, @Nullable UUID playerId){
        AdvancedGraphDocument.Value player = java.util.Objects.equals(playerId, currentEventPlayerId)
                ? interactionPlayerValue() : playerSnapshot(playerId);
        if("physical_interaction".equals(id) && data.readPayload().contains("player", Tag.TAG_COMPOUND))
            player = convertValue(AdvancedGraphDocument.Value.fromTag(data.readPayload().getCompound("player")), "player");
        return new RuntimeEvent(id, data, playerId, player);
    }

    // Refresh identity only when a flow branch explicitly changes its interaction owner
    private AdvancedGraphDocument.Value interactionPlayerValue(){
        return java.util.Objects.equals(currentEventPlayerId, PlayerGraphValue.id(toLibraryValue(currentEventPlayerValue)))
                ? currentEventPlayerValue : playerSnapshot(currentEventPlayerId);
    }

    // Resolve only the authenticated input owner and retain UUID identity when it is offline
    private AdvancedGraphDocument.Value playerSnapshot(@Nullable UUID id){
        var server = controller == null || controller.getLevel() == null ? null : controller.getLevel().getServer();
        var player = server == null || id == null ? null : server.getPlayerList().getPlayer(id);
        return fromLibraryValue(player == null ? PlayerGraphValue.reference(id) : PlayerGraphValue.capture(player));
    }

    // Restore captured event snapshots while accepting older shutdown data without them
    private RuntimeEvent restoredEvent(CompoundTag tag){
        UUID id = tag.hasUUID("Player") ? tag.getUUID("Player") : null;
        var data = tag.contains("Data", Tag.TAG_COMPOUND) ? AdvancedGraphDocument.Value.fromTag(tag.getCompound("Data"))
                : AdvancedGraphDocument.Value.number(0);
        var player = tag.contains("PlayerValue", Tag.TAG_COMPOUND)
                ? convertValue(AdvancedGraphDocument.Value.fromTag(tag.getCompound("PlayerValue")), "player")
                : "physical_interaction".equals(tag.getString("Id")) && data.readPayload().contains("player", Tag.TAG_COMPOUND)
                ? convertValue(AdvancedGraphDocument.Value.fromTag(data.readPayload().getCompound("player")), "player") : playerSnapshot(id);
        return new RuntimeEvent(tag.getString("Id"), data, id, player);
    }

    // Store payload and player information together so queued inputs cannot overwrite each other
    private record RuntimeEvent(String id, AdvancedGraphDocument.Value data,
                                @Nullable UUID triggeringPlayerId, AdvancedGraphDocument.Value playerValue){}


    // Create the default ship tracking value
    public static AdvancedGraphDocument.Value defaultShipTrackingValue(String port) {
        return switch (port == null ? "" : port) {
            case "available" -> AdvancedGraphDocument.Value.bool(false);
            case "ship_name", "sub_level" -> AdvancedGraphDocument.Value.string("");
            case "coordinates" -> fromLibraryValue(
                    com.rieno.gadgetsandgizmos.lib.physics.EntityTelemetryApi.vector(Vec3.ZERO));
            case "relative_angle" -> fromLibraryValue(
                    com.rieno.gadgetsandgizmos.lib.physics.EntityTelemetryApi.angles(
                            new com.rieno.gadgetsandgizmos.lib.physics.TrackingGeometry.Angles(0, 0)));
            case "ships" -> AdvancedGraphDocument.Value.list(new CompoundTag());
            default -> AdvancedGraphDocument.Value.number(0);
        };
    }

    // Create the default portable tracking value
    private static AdvancedGraphDocument.Value defaultPortableTrackingValue(String port) {
        if(TelemetryGraphNodes.TRACKING_DETAILS.equals(port)){
            Map<String, GraphValue> vals = new LinkedHashMap<>();
            for(String key : AdvancedGraphCatalog.get("portable_tracker").outputs().keySet()){
                if(!key.equals(port)) vals.put(key, toLibraryValue(defaultPortableTrackingValue(key)));
            }
            return fromLibraryValue(GraphValue.map(vals));
        }
        var extra = com.rieno.gadgetsandgizmos.lib.physics.EntityTelemetryApi.unavailable().get(port == null ? "" : port);
        if (extra != null) return fromLibraryValue(extra);
        return switch (port == null ? "" : port) {
            case "available", "holding_player", "on_lectern", "is_player", "is_mannequin",
                 "is_armor_stand" -> AdvancedGraphDocument.Value.bool(false);
            case "dimension", "sub_level", "player_name", "player_uuid", "wearer_type",
                 "wearer_name", "wearer_uuid" ->
                    AdvancedGraphDocument.Value.string("");
            case "player_facing", "looking_at" -> AdvancedGraphDocument.Value.map(new CompoundTag());
            default -> AdvancedGraphDocument.Value.number(0);
        };
    }

    // Get the collision detection distance
    private double collisionDetectionDistance(
            Frame frame, NodeInstruction node, int[] operations
    ) {
        if (!"ship_telemetry".equals(node.type())) {
            return AdvancedGraphCatalog.DEFAULT_COLLISION_DETECTION_DISTANCE;
        }
        String input = "collision_detection_distance";
        double val = node.hasInput(input) || node.defaultValue(input) != null
                ? frame.value(node, input, operations).asNumber()
                : AdvancedGraphCatalog.DEFAULT_COLLISION_DETECTION_DISTANCE;
        return AdvancedGraphCatalog.normalizeCollisionDetectionDistance(val);
    }

    // Get the collision poll rate
    private double collisionPollRate(
            Frame frame, NodeInstruction node, int[] operations
    ) {
        if (!"ship_telemetry".equals(node.type())) {
            return AdvancedGraphCatalog.DEFAULT_COLLISION_POLL_RATE;
        }
        String input = "collision_poll_rate";
        double val = node.hasInput(input) || node.defaultValue(input) != null
                ? frame.value(node, input, operations).asNumber()
                : AdvancedGraphCatalog.DEFAULT_COLLISION_POLL_RATE;
        return AdvancedGraphCatalog.normalizeCollisionPollRate(val);
    }

    // Create the default ship control value
    private static AdvancedGraphDocument.Value defaultShipControlValue(
            String port, double collisionDetectionDistance
    ) {
        return switch (port == null ? "" : port) {
            case "attached", "initialized", "initializing", "ready",
                 "any_coupled", "all_coupled" ->
                    AdvancedGraphDocument.Value.bool(false);
            case "status", "map_id", "coupler_status" ->
                    AdvancedGraphDocument.Value.string("");
            case "scm_brain_available" -> AdvancedGraphDocument.Value.bool(false);
            case "scm_brain_state", "scm_brain_reason", "scm_brain_vehicle_name",
                 "scm_brain_vehicle_id" -> AdvancedGraphDocument.Value.string("");
            case "scm_brain_data" -> AdvancedGraphDocument.Value.map(new CompoundTag());
            case "shipping_active", "shipping_pilot_present", "shipping_docked",
                 "shipping_waiting", "shipping_diverted", "shipping_needs_refuel",
                 "shipping_target_has_connector", "shipping_manifest_is_cyclic" ->
                    AdvancedGraphDocument.Value.bool(false);
            case "shipping_name", "shipping_schedule_title", "shipping_status",
                 "shipping_phase", "shipping_current_stop", "shipping_target_stop",
                 "shipping_next_stop", "shipping_manifest_title",
                 "shipping_manifest_current_stop", "shipping_manifest_target_stop",
                 "shipping_manifest_next_stop" -> AdvancedGraphDocument.Value.string("");
            case "shipping_manifest_stops" ->
                    AdvancedGraphDocument.Value.list(new CompoundTag());
            case "collision_scan_range" ->
                    AdvancedGraphDocument.Value.number(collisionDetectionDistance);
            case "lidar_detected" -> AdvancedGraphDocument.Value.bool(false);
            case "lidar_nearest_type", "lidar_nearest_id", "lidar_nearest_name" ->
                    AdvancedGraphDocument.Value.string("");
            default -> AdvancedGraphDocument.Value.number(0.0D);
        };
    }
}
