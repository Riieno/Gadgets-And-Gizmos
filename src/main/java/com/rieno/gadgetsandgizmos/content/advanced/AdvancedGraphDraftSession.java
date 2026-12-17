package com.rieno.gadgetsandgizmos.content.advanced;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.lib.graph.GraphDraftSession;
import com.rieno.gadgetsandgizmos.lib.graph.GraphHeldBindings;
import com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal;
import com.rieno.gadgetsandgizmos.lib.nbt.CompoundTagDelta;
import com.rieno.gadgetsandgizmos.lib.script.ScriptInput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayDeque;
import java.util.UUID;

// Adapt one menu's unsaved graph to the shared session and execution APIs
public final class AdvancedGraphDraftSession{
/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        DEFAULTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

    // The transfer channel supplies byte backpressure; active graphs need more than 128 events per tick.
    private static final int MAX_EVENTS_PER_UPDATE = 1024;
    private final GraphRuntime runtime;
    private final GraphRuntime applied;
    private final UUID playerId;
    private final AdvancedContraptionControllerBlockEntity controller;
    private boolean followingApplied;
    private Object appliedProgram;
    private boolean resetPublication = true;
    private boolean closed;
    private boolean profiling;
    private boolean profilingFollowedApplied;
    private final GraphDraftSession<AdvancedGraphDocument> session;
    private final com.rieno.gadgetsandgizmos.lib.graph.GraphInputEvents.Subscription inputSubscription;
    private final com.rieno.gadgetsandgizmos.lib.chat.ServerChatApi.Subscription chatSubscription;
    private CompoundTag document = new CompoundTag();
    private UUID streamId;
    private long sequence;
    private java.util.List<GraphRuntimeJournal.Event<AdvancedGraphDocument.Value>> initialValues = java.util.List.of();
    private GraphRuntimeJournal.Update<AdvancedGraphDocument.Value> pendingChanges;
    private java.util.Set<String> observedNodes;
    private final AdvancedGraphDraftSession shared;
    private final GraphHeldBindings<UUID> editorKeys = new GraphHeldBindings<>();
    private record TerminalInput(ServerPlayer player, String node, ScriptInput input, long expires){}
    private final ArrayDeque<TerminalInput> terminalInputs = new ArrayDeque<>();
    private GraphRuntime sharedReaderEngine;
    private long previewTick = Long.MIN_VALUE;
    private final java.util.Set<AdvancedGraphDraftSession> sharedProfilers = new java.util.HashSet<>();

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                       FUNCTIONS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

    public AdvancedGraphDraftSession(AdvancedContraptionControllerBlockEntity controller, UUID playerId){
        this(controller, playerId, null);
    }

    public AdvancedGraphDraftSession(AdvancedContraptionControllerBlockEntity controller, UUID playerId, AdvancedGraphDraftSession shared){
        this.playerId = playerId;
        this.controller = controller;
        this.shared = shared;
        if(shared != null){
            runtime = shared.runtime; applied = shared.applied; session = shared.session;
            inputSubscription = null; chatSubscription = null;
            return;
        }
        runtime = new GraphRuntime(controller, true, true);
        runtime.documentLuaDefinitions(playerId == null);
        applied = controller.graphRuntimeForDraftSession();
        applied.retainRuntimeObservation();
        session = new GraphDraftSession<>(new GraphDraftSession.Host<>(){
            @Override public void reconcile(AdvancedGraphDocument prev, AdvancedGraphDocument next){
                boolean follow = !profiling && editorKeys.isEmpty() && applied.matchesSimulationGraph(next);
                if(follow != followingApplied){ streamId = null; sequence = 0; }
                if(follow && !followingApplied){
                    runtime.clear();
                    var initial = applied.runtimeChanges(null, 0);
                    streamId = initial.streamId();
                    sequence = initial.sequence();
                    initialValues = initial.events();
                    resetPublication = true;
                }
                if(!follow && followingApplied) applied.releaseRuntimePorts(AdvancedGraphDraftSession.this);
                if(!follow && (prev == null || followingApplied)){
                    runtime.inheritSimulationState(applied, next);
                    primeReader();
                }
                else if(!follow) runtime.replaceSimulationGraph(prev, next);
                followingApplied = follow;
                appliedProgram = applied.executionIdentity();
            }
            @Override public void tick(AdvancedGraphDocument graph){
                if(followingApplied && appliedProgram != applied.executionIdentity()){
                    followingApplied = applied.matchesSimulationGraph(graph);
                    appliedProgram = applied.executionIdentity();
                    if(!followingApplied){ applied.releaseRuntimePorts(AdvancedGraphDraftSession.this); runtime.inheritSimulationState(applied, graph); primeReader(); }
                }
                if(followingApplied) applied.sampleRuntimePorts(AdvancedGraphDraftSession.this, null, observedNodes);
                else runtime.tickSimulation(graph, playerId, observedNodes, AdvancedGraphDraftSession.this);
            }
            @Override public void close(){
                editorKeys.clear();
                applied.releaseRuntimePorts(AdvancedGraphDraftSession.this);
                runtime.clear();
            }
        });
        var initial = runtime.runtimeChanges(null, 0);
        streamId = initial.streamId();
        sequence = initial.sequence();
        inputSubscription = applied.externalInputs().subscribe(evt -> {
            if(closed || !session.visible() || followingApplied || session.graph() == null) return;
            if(evt.id().startsWith("channel:")) return;
            var val = evt.value() == null ? AdvancedGraphDocument.Value.number(0)
                    : evt.value().copy();
            runtime.enqueueExternal(evt.id(), val, evt.playerId());
        });
        chatSubscription = com.rieno.gadgetsandgizmos.lib.chat.ServerChatApi.listen(controller.getLevel().getServer(), message -> {
            if(!closed && session.visible() && !followingApplied && session.graph() != null) runtime.captureChatMessage(session.graph(), message);
        });
    }

    // Apply mutations atomically to this session without saving or applying the controller
    public boolean edit(long base, long revision, boolean full, CompoundTag patch){
        if(base != session.revision() || revision <= base) return false;
        CompoundTag next = full ? patch.copy() : document.copy();
        if(!full) CompoundTagDelta.apply(next, patch);
        AdvancedGraphDocument graph = AdvancedGraphDocument.fromTag(next);
        if(!controller.canEditGraph(session.graph() == null ? controller.getDraftGraph() : session.graph(), graph)) return false;
        if(graph.totalNodeCount() > AdvancedGraphDocument.maxNodes()
                || graph.totalEdgeCount() > AdvancedGraphDocument.MAX_EDGES) return false;
        if(!controller.getComputeBudget().ramAllows(session.graph() == null ? controller.getDraftGraph() : session.graph(), graph)) return false;
        graph.setRevision((int)Math.min(Integer.MAX_VALUE, revision));
        if(!session.replace(base, revision, graph)) return false;
        document = next;
        return true;
    }

    public void tick(long tick){
        if(shared != null){
            shared.tick(tick);
            deliverTerminalInputs(tick);
            if(sharedReaderEngine != engine()){ sharedReaderEngine = engine(); primeReader(sharedReaderEngine); }
            return;
        }
        if(previewTick == tick) return;
        previewTick = tick;
        session.tick(tick);
        deliverTerminalInputs(tick);
        var graph = session.graph();
        if(graph != null && session.visible()) controller.getComputeBudget().preview(this, graph.totalNodeCount(), graph.totalEdgeCount(),
                followingApplied ? controller.graphLoadNanos() : controller.getComputeBudget().load(runtime.computeLoadNanos()));
        else controller.getComputeBudget().removePreview(this);
    }
    public void visible(boolean val){
        if(!val) releaseKeys();
        if(shared == null) session.visible(val);
    }
    public java.util.Set<String> observedNodes(){ return observedNodes; }
    public GraphRuntime engine(){ return shared != null ? shared.engine() : followingApplied ? applied : runtime; }
    public boolean followsApplied(){ return shared != null ? shared.followsApplied() : followingApplied; }
    public AdvancedGraphDocument graph(){ return session.graph(); }

    // Install a document already validated under its author's permissions by the collaboration host.
    public boolean replaceValidated(long revision, AdvancedGraphDocument graph){
        if(shared != null || closed) return false;
        graph.setRevision((int)Math.min(Integer.MAX_VALUE, revision));
        if(!session.replace(session.revision(), revision, graph)) return false;
        document = graph.toTag(); return true;
    }

    public void resetPublication(){ streamId = null; sequence = 0; initialValues = java.util.List.of(); resetPublication = false; }
    public void observeNodes(java.util.Set<String> nodes){
        var next = java.util.Set.copyOf(nodes);
        if(next.equals(observedNodes)) return;
        observedNodes = next;
        if(shared != null){ primeReader(engine()); return; }
        if(session.graph() != null){
            GraphRuntime engine = followingApplied ? applied : runtime;
            if(session.visible()) engine.sampleRuntimePorts(this, followingApplied ? null : playerId, observedNodes);
            primeReader(engine);
        }
    }
    public boolean pulse(String nodeId){
        if(closed || session.graph() == null) return false;
        var node = session.graph().nodes().stream().filter(candidate -> candidate.id().equals(nodeId)).findFirst().orElse(null);
        if(node == null || !"createthrusters:generate_pulse".equals(node.type())) return false;
        return engine().tryEnqueue(com.rieno.gadgetsandgizmos.lib.graph.ManualPulseNode.event(nodeId), playerId);
    }
    public long revision(){ return session.revision(); }

    // Run an independent compiled simulation when the profiler requests simulated timings
    public void profiling(boolean enabled){
        if(shared != null){
            if(profiling == enabled) return;
            profiling = enabled;
            if(enabled) shared.sharedProfilers.add(this); else shared.sharedProfilers.remove(this);
            shared.profiling(!shared.sharedProfilers.isEmpty()); return;
        }
        if(profiling == enabled) return;
        profiling = enabled;
        if(enabled){
            profilingFollowedApplied = followingApplied;
            if(followingApplied && session.graph() != null){
                applied.releaseRuntimePorts(this);
                runtime.inheritSimulationState(applied, session.graph());
                primeReader();
                followingApplied = false;
            }
            runtime.retainGraphProfiling();
        }else{
            runtime.releaseGraphProfiling();
            if(profilingFollowedApplied && session.graph() != null && applied.matchesSimulationGraph(session.graph())){
                followingApplied = true;
                appliedProgram = applied.executionIdentity();
                runtime.clear();
                primeReader(applied);
            }
            profilingFollowedApplied = false;
        }
    }

    public com.rieno.gadgetsandgizmos.lib.graph.GraphProfile profile(){ return shared != null ? shared.profile() : runtime.graphProfile(); }

    public GraphRuntimeJournal.Update<AdvancedGraphDocument.Value> changes(){
        var update = peekChanges();
        acknowledgeChanges();
        return update;
    }

    public GraphRuntimeJournal.Update<AdvancedGraphDocument.Value> peekChanges(){
        var update = engine().runtimePublicationChanges(streamId, sequence, MAX_EVENTS_PER_UPDATE, this::observedEvent);
        if(resetPublication){
            var events = new java.util.ArrayList<GraphRuntimeJournal.Event<AdvancedGraphDocument.Value>>();
            if(!update.reset()) events.addAll(initialValues);
            events.addAll(update.events());
            update = new GraphRuntimeJournal.Update<>(update.streamId(), update.sequence(), true, events);
        }
        var selected = update.events().stream().filter(this::observedEvent).toList();
        update = new GraphRuntimeJournal.Update<>(update.streamId(), update.sequence(), update.reset(), selected);
        pendingChanges = update;
        return pendingChanges;
    }

    private boolean observedEvent(GraphRuntimeJournal.Event<AdvancedGraphDocument.Value> event){
        if(event.channel() == GraphRuntimeJournal.Channel.VARIABLE) return false;
        if(observedNodes == null || event.channel() == GraphRuntimeJournal.Channel.PULSE) return true;
        String key = event.key(); int separator = key.lastIndexOf(':');
        return observedNodes.contains(key) || separator >= 0 && observedNodes.contains(key.substring(0, separator));
    }

    public void acknowledgeChanges(){
        if(pendingChanges == null) throw new IllegalStateException("No pending runtime changes");
        streamId = pendingChanges.streamId(); sequence = pendingChanges.sequence();
        pendingChanges = null;
        initialValues = java.util.List.of(); resetPublication = false;
    }

    private void primeReader(){
        primeReader(runtime);
    }

    private void primeReader(GraphRuntime engine){
        var initial = engine.runtimeChanges(null, 0, Integer.MAX_VALUE, this::observedEvent);
        streamId = initial.streamId();
        sequence = initial.sequence();
        initialValues = initial.events();
        resetPublication = true;
    }

    public void binding(String id, boolean active){
        if(closed || !session.visible() || session.graph() == null) return;
        var owner = shared == null ? this : shared;
        if(owner.editorKeys.update(playerId, id, active)) owner.applyBinding(id, active, playerId);
    }

    public void releaseKeys(){
        terminalInputs.clear();
        var owner = shared == null ? this : shared;
        for(String id : owner.editorKeys.release(playerId)) owner.applyBinding(id, false, playerId);
    }

    public void terminalInput(ServerPlayer player, UUID source, ScriptInput input){
        if(closed || !player.getUUID().equals(playerId) || !session.visible()
                || session.graph() == null || terminalInputs.size() >= 128) return;
        String node = runtime.luaNode(source);
        if(node == null) node = applied.luaNode(source);
        if(node == null) return;
        (shared == null ? this : shared).isolateInput();
        terminalInputs.addLast(new TerminalInput(player, node, input, player.serverLevel().getGameTime() + 10));
    }

    private void deliverTerminalInputs(long tick){
        while(!terminalInputs.isEmpty()){
            var next = terminalInputs.getFirst();
            if(tick <= next.expires() && !followsApplied()
                    && !runtime.draftTerminalInput(next.node(), next.player(), next.input())) break;
            terminalInputs.removeFirst();
        }
    }

    private void isolateInput(){
        profilingFollowedApplied = false;
        if(followingApplied){
            applied.releaseRuntimePorts(this);
            runtime.inheritSimulationState(applied, session.graph());
            primeReader();
            followingApplied = false;
        }
    }

    private void applyBinding(String id, boolean active, UUID actor){
        isolateInput();
        runtime.withInteractionPlayer(actor, () -> { runtime.simulationBinding(id, active); return null; });
    }
    public void close(){
        if(closed) return;
        releaseKeys();
        closed = true;
        if(shared != null){ profiling(false); return; }
        controller.getComputeBudget().removePreview(this);
        profiling(false);
        inputSubscription.close();
        chatSubscription.close();
        session.close();
        applied.releaseRuntimeObservation();
    }
}
