package com.rieno.gadgetsandgizmos.content.advanced;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;

import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

// Track graph outputs that changed so only new values are synchronized
final class AdvancedGraphOutputDelta {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final double NUMBER_EPSILON = 1.0E-6D;
    private static final Map<AdvancedContraptionControllerBlockEntity,
            ControllerOutputState> OUTPUT_STATES = new WeakHashMap<>();

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the advanced graph output delta
    private AdvancedGraphOutputDelta() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the changed ports
    static synchronized Set<String> changedPorts(
            AdvancedContraptionControllerBlockEntity controller,
            AdvancedGraphDocument.Node node,
            Map<String, AdvancedGraphDocument.Value> desiredValues
    ) {
        Set<String> changed = new LinkedHashSet<>();
        if (controller == null || node == null) {
            changed.addAll(desiredValues.keySet());
            return changed;
        }
        NodeOutputState outputState = outputState(controllerState(controller), node);
        long gameTime = controller.getLevel() == null
                ? Long.MIN_VALUE : controller.getLevel().getGameTime();
        if (outputState.sampledGameTime != gameTime) {
            outputState.sampledGameTime = gameTime;
            outputState.currentValues.clear();
        }
        desiredValues.forEach((port, desired) -> {
            outputState.desiredValues.put(port, desired);
            if (AdvancedContraptionControllerBlockEntity.GRAPH_RAW_DIRECT_SIGNAL_PORT.equals(port)) {
                return;
            }
            AdvancedGraphDocument.Value current = outputState.currentValues.get(port);
            if (current == null || gameTime == Long.MIN_VALUE) {
                current = controller.getGraphTargetData(node, port);
                if (gameTime != Long.MIN_VALUE && current != null) {
                    outputState.currentValues.put(port, current);
                }
            }
            AdvancedGraphDocument.Value lastApplied = outputState.lastAppliedValues.get(port);
            boolean matchesCurrent = sameValue(current, GraphSignalRange.targetValue(node, port, desired));
            if (GraphSignalRange.isRedstonePort(node, port) && lastApplied == null
                    || !matchesCurrent
                    || lastApplied != null && !sameValue(lastApplied, desired)) {
                changed.add(port);
            }
        });
        AdvancedGraphDocument.Value raw = desiredValues.get(
                AdvancedContraptionControllerBlockEntity.GRAPH_RAW_DIRECT_SIGNAL_PORT);
        if (("direct_target_output".equals(node.type()) || "linker_face_output".equals(node.type()))
                && raw != null
                && desiredValues.containsKey("direct_signal")
                && (outputState.lastAppliedRaw == null
                ? Math.abs(raw.asNumber()) > NUMBER_EPSILON
                : !sameValue(outputState.lastAppliedRaw, raw))) {
            changed.add("direct_signal");
        }
        return changed;
    }

    // Drop removed or recompiled output nodes at graph lifecycle boundaries.
    static synchronized void retainNodes(AdvancedContraptionControllerBlockEntity controller,
            java.util.function.Predicate<AdvancedGraphDocument.Node> active){
        ControllerOutputState state = OUTPUT_STATES.get(controller);
        if(state != null) state.nodes.values().removeIf(node -> !active.test(node.node)
                || node.targetSignature != writeTargetSignature(node.node));
    }

    // Restore the latest requested endpoint values, including writes attempted while unavailable.
    // The applied runtime supplies node membership; draft and removed outputs cannot be replayed.
    static synchronized void replay(AdvancedContraptionControllerBlockEntity controller,
            java.util.function.Predicate<AdvancedGraphDocument.Node> active){
        retainNodes(controller, active);
        ControllerOutputState state = OUTPUT_STATES.get(controller);
        if(state == null) return;
        for(NodeOutputState output : state.nodes.values()){
            if(output.desiredValues.isEmpty()) continue;
            Set<String> ports = new LinkedHashSet<>(output.desiredValues.keySet());
            ports.remove(AdvancedContraptionControllerBlockEntity.GRAPH_RAW_DIRECT_SIGNAL_PORT);
            if(ports.isEmpty()) continue;
            output.currentValues.clear(); output.sampledGameTime = Long.MIN_VALUE;
            if(controller.setGraphTargetData(output.node, ports, output.desiredValues::get))
                recordApplied(controller, output.node, ports, output.desiredValues);
        }
    }

    // Record the applied
    static synchronized void recordApplied(AdvancedContraptionControllerBlockEntity controller,
                                           AdvancedGraphDocument.Node node,
                                           Set<String> ports,
                                           Map<String, AdvancedGraphDocument.Value> desiredValues) {
        if (controller == null || node == null || ports == null || desiredValues == null) {
            return;
        }
        ControllerOutputState controllerState = controllerState(controller);
        for (NodeOutputState state : controllerState.nodes.values()) {
            state.currentValues.clear();
        }
        NodeOutputState outputState = outputState(controllerState, node);
        outputState.desiredValues.putAll(desiredValues);
        if (ports.contains("direct_signal")) {
            outputState.lastAppliedRaw = desiredValues.get(
                    AdvancedContraptionControllerBlockEntity.GRAPH_RAW_DIRECT_SIGNAL_PORT);
        }
        for (String port : ports) {
            AdvancedGraphDocument.Value val = desiredValues.get(port);
            if (val != null) {
                outputState.lastAppliedValues.put(port, val);
                outputState.currentValues.put(port, GraphSignalRange.targetValue(node, port, val));
            }
        }
    }

    // Invalidate the samples
    static synchronized void invalidateSamples(
            AdvancedContraptionControllerBlockEntity controller
    ) {
        ControllerOutputState controllerState = OUTPUT_STATES.get(controller);
        if (controllerState == null) {
            return;
        }
        for (NodeOutputState state : controllerState.nodes.values()) {
            state.sampledGameTime = Long.MIN_VALUE;
            state.currentValues.clear();
        }
    }

    // Get the controller state
    private static ControllerOutputState controllerState(
            AdvancedContraptionControllerBlockEntity controller
    ) {
        return OUTPUT_STATES.computeIfAbsent(controller, ignored -> new ControllerOutputState());
    }

    // Get the output state
    private static NodeOutputState outputState(
            ControllerOutputState controllerState, AdvancedGraphDocument.Node node
    ) {
        NodeOutputState outputState = controllerState.nodes.computeIfAbsent(
                node.id(), ignored -> new NodeOutputState(node));
        int targetSignature = writeTargetSignature(node);
        // Graph target data is edited in place when a linker target is moved
        // between the world and a Sable sub-level.  Comparing only the node
        // instance left the previous target's sampled state attached to the
        // same node, which could suppress the first write to its new target.
        if (outputState.node != node || outputState.targetSignature != targetSignature) {
            outputState.node = node;
            outputState.targetSignature = targetSignature;
            outputState.desiredValues.clear();
            outputState.lastAppliedValues.clear();
            outputState.lastAppliedRaw = null;
            outputState.sampledGameTime = Long.MIN_VALUE;
            outputState.currentValues.clear();
        }
        return outputState;
    }

    // Write the target signature
    private static int writeTargetSignature(AdvancedGraphDocument.Node node) {
        return Objects.hash(node.data().getCompound("TargetData"),
                node.data().get(AdvancedGraphCatalog.DATA_TARGETS_TAG),
                node.data().get(AdvancedGraphCatalog.DATA_TARGET_BINDINGS_TAG),
                node.data().getCompound("Defaults").getCompound("face"),
                GraphSignalRange.valueType(node));
    }

    // Store controller output state
    private static final class ControllerOutputState {
        // Tracked nodes
        private final Map<String, NodeOutputState> nodes = new HashMap<>();
    }

    // Store node output state
    private static final class NodeOutputState {
        // Current node
        private AdvancedGraphDocument.Node node;
        // Target signature
        private int targetSignature;
        // Current sampled game time
        private long sampledGameTime = Long.MIN_VALUE;
        // Current values
        private final Map<String, AdvancedGraphDocument.Value> currentValues = new HashMap<>();
        // Latest requested values survive an unavailable target without copying the graph.
        private final Map<String, AdvancedGraphDocument.Value> desiredValues = new java.util.LinkedHashMap<>();
        // Last applied values
        private final Map<String, AdvancedGraphDocument.Value> lastAppliedValues = new HashMap<>();
        private AdvancedGraphDocument.Value lastAppliedRaw;

        // Initialize the node output state
        private NodeOutputState(AdvancedGraphDocument.Node node) {
            this.node = node;
            this.targetSignature = writeTargetSignature(node);
        }
    }

    // Check if this uses the same value
    static boolean sameValue(AdvancedGraphDocument.Value current, AdvancedGraphDocument.Value desired) {
        if (current == desired) {
            return true;
        }
        if (current == null || desired == null || !current.type().equals(desired.type())) {
            return false;
        }
        if ("number".equals(current.type())) {
            return Math.abs(current.asNumber() - desired.asNumber()) <= NUMBER_EPSILON;
        }
        return current.readPayload().equals(desired.readPayload());
    }
}
