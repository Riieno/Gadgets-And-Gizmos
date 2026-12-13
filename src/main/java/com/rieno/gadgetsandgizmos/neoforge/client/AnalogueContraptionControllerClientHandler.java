package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerMenu;
import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.lib.control.AnalogueControlChannel;
import com.rieno.gadgetsandgizmos.neoforge.network.AnalogueContraptionControllerKeyPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphSnapshotPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerMouseInputPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerMouseCapturePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerPhysicalInteractionPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.ControllerRuntimeSyncPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.HardwareControllerInputPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

// Own the local controller session and send input only while its target remains valid
public final class AnalogueContraptionControllerClientHandler {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final Map<AdvancedContraptionControllerBlockEntity, Long> RUNTIME_BASELINE_REQUESTS = new WeakHashMap<>();
    private static final Set<AdvancedContraptionControllerBlockEntity> RUNTIME_BASELINE_PENDING =
            java.util.Collections.newSetFromMap(new WeakHashMap<>());

    private static final String STEP_DOWN_KEY_SUFFIX = "#step_down";
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Active controller pos
    private static BlockPos activeControllerPos;
    // Active controller sub-level id
    private static UUID activeControllerSubLevelId;
    // Tracks whether controller remote is active
    private static boolean activeControllerRemote;
    // Tracks whether portable is active
    private static boolean activePortable;
    // Tracks whether portable advanced is active
    private static boolean activePortableAdvanced;
    // Active portable hand
    private static InteractionHand activePortableHand = InteractionHand.MAIN_HAND;
    // Active lectern pos
    private static BlockPos activeLecternPos;
    // Tracks whether lectern advanced is active
    private static boolean activeLecternAdvanced;
    private static final Set<String> pressedChannelIds = new HashSet<>();
    // Active controller
    private static AnalogueContraptionControllerBlockEntity activeController;
    // Retain synchronized controller models outside the client's loaded craft range
    private static final com.rieno.gadgetsandgizmos.lib.client.render.ClientBlockEntitySnapshots<AdvancedContraptionControllerBlockEntity>
            remoteControllers = new com.rieno.gadgetsandgizmos.lib.client.render.ClientBlockEntitySnapshots<>();
    // Active portable controller
    private static AnalogueContraptionControllerBlockEntity activePortableController;
    // Active lectern controller
    private static AnalogueContraptionControllerBlockEntity activeLecternController;
    // Tracked suppressed key codes
    private static Set<Integer> suppressedKeyCodes = Set.of();
    // Tracks whether gate use input until release is set
    private static boolean gateUseInputUntilRelease;
    // Last hardware controller values
    private static Map<String, Double> lastHardwareControllerValues = Map.of();
    private static final Map<AdvancedContraptionControllerBlockEntity,
            AdvancedControllerGraphSnapshotPayload.GraphSnapshot> appliedGraphSnapshots = new WeakHashMap<>();
    // Last hardware controller send tick
    private static long lastHardwareControllerSendTick = Long.MIN_VALUE;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the analogue contraption controller client handler
    private AnalogueContraptionControllerClientHandler() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Apply the runtime signal
    public static void applyRuntimeSignal(ControllerRuntimeSyncPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (payload == null || minecraft.level == null) {
            return;
        }
        AnalogueContraptionControllerBlockEntity controller = SimulatedHelper.findBlockEntity(
                minecraft.level,
                payload.subLevelId(),
                payload.pos(),
                AnalogueContraptionControllerBlockEntity.class);
        if(controller == null) controller = resolveAdvancedController(payload.pos(), payload.subLevelId());
        if (controller != null) {
            controller.applyClientRuntimeSignal(payload.outputSignal());
            if (controller instanceof AdvancedContraptionControllerBlockEntity advanced
                    && payload.scmTelemetry() != null) {
                advanced.applyClientScmControlTelemetry(payload.scmTelemetry());
            }
            if(controller instanceof AdvancedContraptionControllerBlockEntity advanced) advanced.applyClientScmFuelReserve(payload.fuelPermille());
        }
    }

    // Apply the advanced runtime
    public static void applyAdvancedRuntime(AdvancedControllerRuntimePayload payload) {
        AdvancedContraptionControllerBlockEntity controller = runtimeController(payload);
        if(controller == null) return;
        if(payload.containerId() >= 0) applyCachedAdvancedGraphSnapshot(controller, payload.pos(), payload.subLevelId());
        controller.applyClientGraphRuntime(payload.gogglesTrackerPairs(), payload.liveInputs(),
                payload.liveOutputs(), payload.executionPulses(), payload.variables());
        controller.applyClientGogglesTrackerItems(payload.gogglesTrackerItems());
    }

    // Apply ordered HUD changes only to a controller with the matching baseline
    public static void applyAdvancedRuntimeDelta(
            com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeDeltaPayload payload){
        AdvancedContraptionControllerBlockEntity controller = runtimeController(payload.update());
        if(controller == null) return;
        if(payload.update().containerId() >= 0) applyCachedAdvancedGraphSnapshot(controller, payload.update().pos(), payload.update().subLevelId());
        controller.applyClientGraphRuntimeDelta(payload);
    }

    // Resolve the same controller for full updates and incremental HUD updates
    public static void ensureRuntimeBaseline(AdvancedContraptionControllerBlockEntity controller, int containerId){
        if(controller == null || controller.hasClientRuntimeStream() && !RUNTIME_BASELINE_PENDING.contains(controller)) return;
        requestRuntimeBaseline(controller, com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget.of(
                controller.getBlockPos(), SimulatedHelper.getContainingSubLevelId(controller)), containerId);
    }

    private static void requestRuntimeBaseline(AdvancedContraptionControllerBlockEntity controller,
            com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget target, int containerId){
        Minecraft minecraft = Minecraft.getInstance();
        if(minecraft.level == null || minecraft.getConnection() == null
                || !net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(minecraft.getConnection(),
                com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeResyncPayload.TYPE.id())) return;
        RUNTIME_BASELINE_PENDING.add(controller);
        long now = minecraft.level.getGameTime();
        Long prev = RUNTIME_BASELINE_REQUESTS.get(controller);
        if(prev != null && now >= prev && now - prev < 20) return;
        RUNTIME_BASELINE_REQUESTS.put(controller, now);
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeResyncPayload(target, containerId));
    }

    public static void applyAdvancedRuntimeEvents(
            com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerRuntimeEventsPayload payload){
        var pairs = com.rieno.gadgetsandgizmos.lib.nbt.UuidStringTags.read(payload.pairs());
        var address = new AdvancedControllerRuntimePayload(payload.target().pos(), payload.target().subLevelId(),
                payload.containerId(), pairs, Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
        AdvancedContraptionControllerBlockEntity controller = runtimeController(address);
        if(controller == null) return;
        if(payload.containerId() >= 0) applyCachedAdvancedGraphSnapshot(controller, address.pos(), address.subLevelId());
        if(!controller.applyClientGraphRuntimeEvents(payload)){
            requestRuntimeBaseline(controller, payload.target(), payload.containerId());
        }else if(payload.changes().getBoolean("Reset")) RUNTIME_BASELINE_PENDING.remove(controller);
    }

    // Resolve the same controller for full updates and incremental HUD updates
    private static AdvancedContraptionControllerBlockEntity runtimeController(AdvancedControllerRuntimePayload payload){
        Minecraft minecraft = Minecraft.getInstance();
        if (payload == null || minecraft.level == null || minecraft.player == null) {
            return null;
        }
        AdvancedContraptionControllerBlockEntity controller;
        if (payload.containerId() >= 0) {
            if (minecraft.player.containerMenu.containerId != payload.containerId()
                    || !(minecraft.player.containerMenu instanceof AdvancedContraptionControllerMenu menu)) {
                return null;
            }
            controller = menu.getMenuConfigTargetBlockEntity();
        } else {
            controller = resolveAdvancedController(payload.pos(), payload.subLevelId());
            if (controller == null) {
                controller =
// Consumer integration: addon_AnalogueContraptionControllerClientHandler_1
CTPhysicsGogglesClient.resolvePortableBoundController(
                        minecraft, payload.gogglesTrackerPairs().keySet())
// End consumer integration: addon_AnalogueContraptionControllerClientHandler_1
;
            }
        }
        return controller;
    }

    // Apply the advanced graph snapshot
    public static void applyAdvancedGraphSnapshot(
            BlockPos pos,
            UUID subLevelId,
            AdvancedControllerGraphSnapshotPayload.GraphSnapshot snapshot
    ) {
        Minecraft minecraft = Minecraft.getInstance();
        if (snapshot == null || minecraft.level == null || minecraft.player == null) {
            return;
        }
        AdvancedContraptionControllerBlockEntity controller = resolveAdvancedController(pos, subLevelId);
        if (controller == null) {
            controller =
// Consumer integration: addon_AnalogueContraptionControllerClientHandler_2
CTPhysicsGogglesClient.resolvePortableBoundController(
                    minecraft, null)
// End consumer integration: addon_AnalogueContraptionControllerClientHandler_2
;
        }
        if (controller != null) {
            applyAdvancedGraphSnapshot(controller, snapshot);
        }
    }

    // Apply the cached advanced graph snapshot
    public static void applyCachedAdvancedGraphSnapshot(
            AdvancedContraptionControllerBlockEntity controller,
            BlockPos pos,
            UUID subLevelId
    ) {
        AdvancedControllerGraphSnapshotPayload.GraphSnapshot snapshot =
                AdvancedControllerGraphSnapshotPayload.latestClientSnapshot(pos, subLevelId);
        if (snapshot != null) {
            applyAdvancedGraphSnapshot(controller, snapshot);
        }
    }

    // Apply the advanced graph snapshot
    private static void applyAdvancedGraphSnapshot(
            AdvancedContraptionControllerBlockEntity controller,
            AdvancedControllerGraphSnapshotPayload.GraphSnapshot snapshot
    ) {
        if (controller.hasClientGraphSnapshot(snapshot.draftRevision(), snapshot.activeRevision())
                && appliedGraphSnapshots.get(controller) == snapshot) return;
        controller.applyClientGraphSnapshot(
                snapshot.draftRevision(),
                snapshot.activeRevision(),
                AdvancedGraphDocument.fromTag(snapshot.draft()),
                AdvancedGraphDocument.fromTag(snapshot.active()));
        appliedGraphSnapshots.put(controller, snapshot);
        AdvancedContraptionControllerScreen.applyControllerGraphSnapshot(
                controller.getBlockPos(), SimulatedHelper.getContainingSubLevelId(controller), snapshot);
    }

    // Toggle controller interaction mode
    public static void toggleInteractMode(AnalogueContraptionControllerBlockEntity controller) {
        if (controller == null) {
            return;
        }

        BlockPos controllerPos = controller.getBlockPos();
        if (activeControllerPos != null && activeControllerPos.equals(controllerPos)) {
            stopInteractMode(true);
            return;
        }

        startBlockInteractMode(controller, false);
    }

    // Start the block interact mode
    private static void startBlockInteractMode(AnalogueContraptionControllerBlockEntity controller,
                                               boolean remote) {
        startBlockInteractMode(controller, remote, controller.getBlockPos(), SimulatedHelper.getContainingSubLevelId(controller));
    }

    // Retain the server target identity when the client controller is detached
    private static void startBlockInteractMode(AnalogueContraptionControllerBlockEntity controller,
                                               boolean remote, BlockPos controllerPos, UUID subLevelId){
        stopInteractMode(false);
        activeControllerPos = controllerPos.immutable();
        activeControllerSubLevelId = subLevelId;
        activeController = controller;
        activeControllerRemote = remote;
        refreshSuppressedKeyCodes(controller);
        armUseInputGate();
        releaseSuppressedMappings();
        if (controller instanceof AdvancedContraptionControllerBlockEntity) {
            PacketDistributor.sendToServer(new AdvancedControllerPhysicalInteractionPayload(
                    activeControllerPos, activeControllerSubLevelId, true, remote, "use"));
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.translatable("createthrusters.text.controller_interact_mode_enabled"), true);
        }
    }


    // Toggle portable controller interaction mode
    public static void togglePortableInteractMode(boolean advanced, InteractionHand hand) {
        // Consumer integration: addon_AnalogueContraptionControllerClientHandler_3
        if (activePortable && activePortableAdvanced == advanced && activePortableHand == hand) {
            stopInteractMode(true);
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }

        AnalogueContraptionControllerBlockEntity controller = portableController(minecraft, hand, advanced);
        if (controller == null) {
            return;
        }

        stopInteractMode(false);
        activePortable = true;
        activePortableAdvanced = advanced;
        activePortableHand = hand;
        activePortableController = controller;
        PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.PortableContraptionControllerModePayload(hand, advanced, true));
        refreshSuppressedKeyCodes(controller);
        armUseInputGate();
        releaseSuppressedMappings();
        minecraft.player.displayClientMessage(Component.translatable("createthrusters.text.portable_controller_interact_mode_enabled"), true);
        // End consumer integration: addon_AnalogueContraptionControllerClientHandler_3
    }



    // Toggle lectern controller interaction mode
    public static void toggleLecternPortableInteractMode(BlockPos pos, boolean advanced) {
        // Consumer integration: addon_AnalogueContraptionControllerClientHandler_4
        if (pos == null) {
            return;
        }
        if (activeLecternPos != null && activeLecternPos.equals(pos) && activeLecternAdvanced == advanced) {
            stopInteractMode(true);
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }

        AnalogueContraptionControllerBlockEntity controller = lecternController(minecraft, pos, advanced);
        if (controller == null) {
            return;
        }

        stopInteractMode(false);
        activeLecternPos = pos.immutable();
        activeLecternAdvanced = advanced;
        activeLecternController = controller;
        PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.LecternPortableContraptionControllerModePayload(
                activeLecternPos, activeLecternAdvanced, true));
        refreshSuppressedKeyCodes(controller);
        armUseInputGate();
        releaseSuppressedMappings();
        minecraft.player.displayClientMessage(Component.translatable("createthrusters.text.lectern_controller_interact_mode_enabled"), true);
        // End consumer integration: addon_AnalogueContraptionControllerClientHandler_4
    }


    // Clear the lectern portable interact mode
    public static void clearLecternPortableInteractMode(BlockPos pos) {
        if (pos != null && activeLecternPos != null && activeLecternPos.equals(pos)) {
            stopInteractMode(false);
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Update the analogue contraption controller client handler
    public static void tick() {
        // Consumer integration: addon_AnalogueContraptionControllerClientHandler_5
        if(com.rieno.gadgetsandgizmos.registry.CTItems.PORTABLE_CONTRAPTION_CONTROLLER != null
                || com.rieno.gadgetsandgizmos.registry.CTItems.ADVANCED_PORTABLE_CONTRAPTION_CONTROLLER != null)
            PortableContraptionControllerItemRenderer.tick();
        // End consumer integration: addon_AnalogueContraptionControllerClientHandler_5
        if(Minecraft.getInstance().level == null) remoteControllers.clear();
        if (activeControllerPos == null && !activePortable && activeLecternPos == null) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (minecraft.level == null || player == null || minecraft.screen != null) {
            stopInteractMode(false);
            return;
        }

        if (activePortable) {
            ItemStack stack = player.getItemInHand(activePortableHand);
// Consumer integration: addon_AnalogueContraptionControllerClientHandler_6
if (!(stack.getItem() instanceof com.rieno.gadgetsandgizmos.content.PortableContraptionControllerItem portable)
                    || portable.isAdvanced() != activePortableAdvanced
                    || activePortableController == null) {
                stopInteractMode(false);
                return;
            }
// End consumer integration: addon_AnalogueContraptionControllerClientHandler_6

            activePortableController.tickClientAnimation();
            releaseSuppressedMappings();
            // Consumer integration: addon_AnalogueContraptionControllerClientHandler_7
            return;
        }

        if (activeLecternPos != null) {
            ItemStack stack = com.rieno.gadgetsandgizmos.content.LecternPortableContraptionController.getControllerStack(
                    minecraft.level, activeLecternPos);
if (!com.rieno.gadgetsandgizmos.content.LecternPortableContraptionController.isMatchingPortable(stack, activeLecternAdvanced)
                    || activeLecternController == null) {
                stopInteractMode(false);
                return;
            }

            activeLecternController.tickClientAnimation();
            releaseSuppressedMappings();
            double range = player.blockInteractionRange();
            if (player.distanceToSqr(activeLecternPos.getCenter()) > range * range) {
                stopInteractMode(false);
            }
            // End consumer integration: addon_AnalogueContraptionControllerClientHandler_7
            return;
        }

        AnalogueContraptionControllerBlockEntity controller = activeControllerRemote ? activeController : SimulatedHelper.findBlockEntity(
            minecraft.level, activeControllerSubLevelId, activeControllerPos, AnalogueContraptionControllerBlockEntity.class);
        if (controller == null) {
            stopInteractMode(false);
            return;
        }

        if (controller != activeController) {
            activeController = controller;
            refreshSuppressedKeyCodes(controller);
        }
        releaseSuppressedMappings();

        if(activeControllerRemote && minecraft.level.getGameTime() % 20L == 0L
                && controller instanceof AdvancedContraptionControllerBlockEntity)
            PacketDistributor.sendToServer(new AdvancedControllerPhysicalInteractionPayload(
                    activeControllerPos, activeControllerSubLevelId, true, true, ""));
        double range = player.blockInteractionRange();
        if (!activeControllerRemote && SimulatedHelper.distanceSquaredWithSubLevels(
                minecraft.level, player.getEyePosition(), activeControllerPos.getCenter()) > range * range) {
            stopInteractMode(false);
        }
        if(controller instanceof AdvancedContraptionControllerBlockEntity advanced && net.neoforged.fml.ModList.get().isLoaded("create_flight_control")){
            com.rieno.gadgetsandgizmos.compat.flightcontrol.client.FlightControlClient.steer(advanced);
        }
    }

    // Handle the key input
    public static boolean onKeyInput(int key, int scanCode, int action) {
        if(Minecraft.getInstance().screen != null) return false;
        if (activeControllerPos == null && !activePortable && activeLecternPos == null) {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            stopInteractMode(false);
            return false;
        }
        AnalogueContraptionControllerBlockEntity controller;
        if (activePortable) {
            controller = activePortableController;
        } else if (activeLecternPos != null) {
            controller = activeLecternController;
        } else {
            controller = SimulatedHelper.findBlockEntity(
                    minecraft.level, activeControllerSubLevelId, activeControllerPos, AnalogueContraptionControllerBlockEntity.class);
            if(controller == null && activeControllerRemote) controller = activeController;
        }
        if (controller == null) {
            stopInteractMode(false);
            return false;
        }

        if (action != 0 && action != 1 && action != 2) {
            return false;
        }
        if (CTActionKeys.CONTROLLER_EXIT.matchesKeyboard(key, scanCode) && action == 1) {
            stopInteractMode(true);
            return true;
        }
        if (key < 32) {
            return false;
        }

        sendPhysicalInteraction(keyName(key), action != 0);

        if (gateUseInputUntilRelease && minecraft.options.keyUse.matches(key, scanCode)) {
            consumeMatchingKeyMapping(key, scanCode);
            if (action == 0) gateUseInputUntilRelease = false;
            return true;
        }

        Set<String> matchingChannels = new HashSet<>();
        collectMatchingChannels(controller, key, matchingChannels);
        if (matchingChannels.isEmpty()) {
            return false;
        }

        consumeMatchingKeyMapping(key, scanCode);

        if (action == 1) {
            for (String channelId : matchingChannels) {
                if (pressedChannelIds.add(channelId)) {
                    controller.applyClientKeyAnimation(channelId, true);
                    sendKeyPayload(channelId, true);
                }
            }
            return true;
        }

        if (action == 0) {
            for (String channelId : matchingChannels) {
                if (pressedChannelIds.remove(channelId)) {
                    controller.applyClientKeyAnimation(channelId, false);
                    sendKeyPayload(channelId, false);
                }
            }
            return true;
        }

        return true;
    }

    // Start the remote interact mode
    public static void startRemoteInteractMode(BlockPos pos, UUID subLevelId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || pos == null) return;
        AnalogueContraptionControllerBlockEntity controller = null;
        if(minecraft.player.containerMenu instanceof AdvancedContraptionControllerMenu menu
                && pos.equals(menu.getContentPos()) && java.util.Objects.equals(subLevelId, menu.getContentSubLevelId()))
            controller = menu.getMenuConfigTargetBlockEntity();
        if(controller == null) controller = resolveAdvancedController(pos, subLevelId);
        if (controller == null) {
            minecraft.player.displayClientMessage(Component.translatable("createthrusters.text.the_remote_controller_is_no_longer_loaded"), true);
            return;
        }
        minecraft.setScreen(null);
        if (activeControllerPos != null && activeControllerPos.equals(pos)
                && java.util.Objects.equals(activeControllerSubLevelId, subLevelId)) return;
        startBlockInteractMode(controller, true, pos, subLevelId);
    }

    // Resolve a live ACC or a detached model backed by an authorized server graph snapshot
    public static AdvancedContraptionControllerBlockEntity resolveAdvancedController(BlockPos pos, UUID subLevelId){
        Minecraft minecraft = Minecraft.getInstance();
        if(minecraft.level == null || pos == null) return null;
        if(minecraft.player != null && minecraft.player.containerMenu instanceof AdvancedContraptionControllerMenu menu
                && pos.equals(menu.getContentPos()) && java.util.Objects.equals(subLevelId, menu.getContentSubLevelId()))
            return menu.getMenuConfigTargetBlockEntity();
        if(activeControllerRemote && pos.equals(activeControllerPos)
                && java.util.Objects.equals(subLevelId, activeControllerSubLevelId)
                && activeController instanceof AdvancedContraptionControllerBlockEntity advanced) return advanced;
        AdvancedContraptionControllerBlockEntity live = SimulatedHelper.findBlockEntity(
                minecraft.level, subLevelId, pos, AdvancedContraptionControllerBlockEntity.class);
        if(live != null) return live;
        if(AdvancedControllerGraphSnapshotPayload.latestClientSnapshot(pos, subLevelId) == null) return null;
        AdvancedContraptionControllerBlockEntity snapshot = remoteControllers.resolve(minecraft.level, subLevelId, pos, () -> {
            var be = new AdvancedContraptionControllerBlockEntity(pos,
                    com.rieno.gadgetsandgizmos.registry.CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState());
            be.markVirtual();
            return be;
        });
        applyCachedAdvancedGraphSnapshot(snapshot, pos, subLevelId);
        return snapshot;
    }

    // Handle the hardware controller input event
    public static void onHardwareControllerInput(Map<String, Double> values) {
        if (!acceptsHardwareControllerInput()) {
            lastHardwareControllerValues = Map.of();
            lastHardwareControllerSendTick = Long.MIN_VALUE;
            return;
        }
        AnalogueContraptionControllerBlockEntity controller = activePortable ? activePortableController
                : activeLecternPos != null ? activeLecternController
                : activeController != null ? activeController : openAdvMenuCtrl();
        if (controller == null) {
            return;
        }
        Map<String, Double> snapshot = values == null ? Map.of() : new LinkedHashMap<>(values);
        controller.applyHardwareControllerInput(snapshot);
        Minecraft minecraft = Minecraft.getInstance();
        long gameTime = minecraft.level == null ? Long.MIN_VALUE : minecraft.level.getGameTime();
        boolean keepAlive = gameTime != Long.MIN_VALUE
                && (lastHardwareControllerSendTick == Long.MIN_VALUE
                || gameTime - lastHardwareControllerSendTick >= 20L);
        if (!hardwareValuesEqual(lastHardwareControllerValues, snapshot) || keepAlive) {
            sendHardwareCtrlPayload(snapshot);
            lastHardwareControllerValues = Map.copyOf(snapshot);
            lastHardwareControllerSendTick = gameTime;
        }
    }

    // Check if this accepts hardware controller input
    public static boolean acceptsHardwareControllerInput() {
        return activeControllerPos != null || activePortable || activeLecternPos != null
                || openAdvMenuCtrl() != null;
    }

    // Clear the open menu hardware controller input
    public static void clearOpenMenuHardwareControllerInput(AdvancedContraptionControllerMenu menu) {
        if (menu == null || activeControllerPos != null || activePortable || activeLecternPos != null) {
            return;
        }
        if (!lastHardwareControllerValues.isEmpty()) {
            PacketDistributor.sendToServer(HardwareControllerInputPayload.block(
                    menu.getContentPos(), menu.getContentSubLevelId(), Map.of()));
        }
        AdvancedContraptionControllerBlockEntity controller = menu.getMenuConfigTargetBlockEntity();
        if (controller != null) {
            controller.clearHardwareControllerInput();
        }
        lastHardwareControllerValues = Map.of();
        lastHardwareControllerSendTick = Long.MIN_VALUE;
    }

    // Ignore delayed capture updates for a different controller or interaction mode
    public static void applyMouseCapture(AdvancedControllerMouseCapturePayload payload){
        boolean matches = switch(payload.target()){
            case BLOCK -> activeControllerPos != null && activeControllerPos.equals(payload.pos())
                    && java.util.Objects.equals(activeControllerSubLevelId, payload.subLevelId());
            case PORTABLE -> activePortable && activePortableHand == payload.hand();
            case LECTERN -> activeLecternPos != null && activeLecternPos.equals(payload.pos());
        };
        var controller = matches ? activeAdvCtrl() : null;
        if(controller != null) controller.applyClientMouseCaptureRequests(payload.requests(), payload.axisTimeouts());
    }

    // Handle the mouse movement
    public static boolean onMouseMove(double yaw, double pitch) {
        boolean nativeMouse = net.neoforged.fml.ModList.get().isLoaded("create_flight_control")
                && com.rieno.gadgetsandgizmos.compat.flightcontrol.client.FlightControlClient.activeMouse() != null;
        AdvancedContraptionControllerBlockEntity controller = activeAdvCtrl();
        if (controller == null) return false;
        controller.resetStaleMouseAxes();
        Set<String> inputs = controller.getCapturedMouseInputs();
        boolean captureX = inputs.contains("mouse_x");
        boolean captureY = inputs.contains("mouse_y");
        if (!captureX && !captureY) return false;

        if (captureX && Double.isFinite(yaw) && yaw != 0) {
            double val = Mth.clamp(controller.getMouseInputValue("mouse_x") + yaw / 110.0D, -1.0D, 1.0D);
            controller.applyClientMouseInput("mouse_x", val, Math.abs(val) > 0.0001D);
            sendMousePayload("mouse_x", val, Math.abs(val) > 0.0001D);
        }
        if (captureY && Double.isFinite(pitch) && pitch != 0) {
            double val = Mth.clamp(controller.getMouseInputValue("mouse_y") - pitch / 110.0D, -1.0D, 1.0D);
            controller.applyClientMouseInput("mouse_y", val, Math.abs(val) > 0.0001D);
            sendMousePayload("mouse_y", val, Math.abs(val) > 0.0001D);
        }
        return !nativeMouse;
    }

    // Handle the mouse button input
    public static boolean onMouseButton(int btn, int action) {
        if (action != 0 && action != 1 && action != 2) return false;
        if ((activeControllerPos != null || activePortable || activeLecternPos != null)
                && action == 1 && CTActionKeys.CONTROLLER_EXIT.matchesMouse(btn)) {
            stopInteractMode(true);
            return true;
        }
        AdvancedContraptionControllerBlockEntity controller = activeAdvCtrl();
        if (controller == null) return false;
        Minecraft minecraft = Minecraft.getInstance();
        if (gateUseInputUntilRelease && minecraft.options.keyUse.matchesMouse(btn)) {
            minecraft.options.keyUse.consumeClick();
            minecraft.options.keyUse.setDown(false);
            if (action == 0) gateUseInputUntilRelease = false;
            return true;
        }
        String input = switch (btn) {
            case 0 -> "left_click";
            case 1 -> "right_click";
            case 2 -> "middle_click";
            default -> "";
        };
        if (input.isBlank() || !controller.getCapturedMouseInputs().contains(input)) return false;
        boolean active = action != 0;
        controller.applyClientMouseInput(input, active ? 1.0D : 0.0D, active);
        sendMousePayload(input, active ? 1.0D : 0.0D, active);
        return true;
    }

    // Handle the mouse wheel input
    public static boolean onMouseScroll(double horizontal, double vertical) {
        AdvancedContraptionControllerBlockEntity controller = activeAdvCtrl();
        if (controller == null) return false;
        double delta = vertical != 0.0D ? vertical : horizontal;
        if (delta == 0.0D) return false;
        String input = delta > 0.0D ? "scroll_up" : "scroll_down";
        if (!controller.getCapturedMouseInputs().contains(input)) return false;
        double val = Mth.clamp(Math.abs(delta), 0.0D, 1.0D);
        controller.applyClientMouseInput(input, val, true);
        sendMousePayload(input, val, true);
        controller.applyClientMouseInput(input, 0.0D, false);
        return true;
    }

    // Stop the interact mode
    private static void stopInteractMode(boolean notifyPlayer) {
        AnalogueContraptionControllerBlockEntity hardwareController = activePortable ? activePortableController
                : activeLecternPos != null ? activeLecternController : activeController;
        if (!lastHardwareControllerValues.isEmpty()) {
            sendHardwareCtrlPayload(Map.of());
        }
        if (hardwareController != null) {
            hardwareController.clearHardwareControllerInput();
        }
        AdvancedContraptionControllerBlockEntity advancedController = activeAdvCtrl();
        if (advancedController != null) {
            for (String input : advancedController.getConfiguredMouseInputs()) {
                if (advancedController.isMouseInputActive(input)
                        || Math.abs(advancedController.getMouseInputValue(input)) > 0.0001D) {
                    sendMousePayload(input, 0.0D, false);
                }
            }
            advancedController.clearMouseInputs();
        }
        if (activeControllerPos != null) {
            for (String channelId : pressedChannelIds) {
                PacketDistributor.sendToServer(new AnalogueContraptionControllerKeyPayload(activeControllerPos, activeControllerSubLevelId, channelId, false));
            }
            if (hardwareController instanceof AdvancedContraptionControllerBlockEntity) {
                PacketDistributor.sendToServer(new AdvancedControllerPhysicalInteractionPayload(
                        activeControllerPos, activeControllerSubLevelId, false,
                        activeControllerRemote, "use"));
            }
        // Consumer integration: addon_AnalogueContraptionControllerClientHandler_8
        } else
if (activePortable) {
            for (String channelId : pressedChannelIds) {
                PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.PortableContraptionControllerKeyPayload(
                        activePortableHand, activePortableAdvanced, channelId, false));
            }
            PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.PortableContraptionControllerModePayload(
                    activePortableHand, activePortableAdvanced, false));
        }
 else
if (activeLecternPos != null) {
            for (String channelId : pressedChannelIds) {
                PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.LecternPortableContraptionControllerKeyPayload(
                        activeLecternPos, activeLecternAdvanced, channelId, false));
            }
            PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.LecternPortableContraptionControllerModePayload(
                    activeLecternPos, activeLecternAdvanced, false));
        }
        // End consumer integration: addon_AnalogueContraptionControllerClientHandler_8

        pressedChannelIds.clear();
        activeControllerPos = null;
        activeControllerSubLevelId = null;
        activeControllerRemote = false;
        activePortable = false;
        activeLecternPos = null;
        activeController = null;
        activePortableController = null;
        activeLecternController = null;
        suppressedKeyCodes = Set.of();
        gateUseInputUntilRelease = false;
        lastHardwareControllerValues = Map.of();
        lastHardwareControllerSendTick = Long.MIN_VALUE;

        LocalPlayer player = Minecraft.getInstance().player;
        if (notifyPlayer && player != null) {
            player.displayClientMessage(Component.translatable("createthrusters.text.controller_interact_mode_disabled"), true);
        }
    }

    // Send the key payload
    private static void sendKeyPayload(String channelId, boolean pressed) {
// Consumer integration: addon_AnalogueContraptionControllerClientHandler_9
if (activePortable) {
            PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.PortableContraptionControllerKeyPayload(
                    activePortableHand, activePortableAdvanced, channelId, pressed));
            return;
        }

if (activeLecternPos != null) {
            PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.LecternPortableContraptionControllerKeyPayload(
                    activeLecternPos, activeLecternAdvanced, channelId, pressed));
            return;
        }
// End consumer integration: addon_AnalogueContraptionControllerClientHandler_9

        PacketDistributor.sendToServer(new AnalogueContraptionControllerKeyPayload(
                activeControllerPos, activeControllerSubLevelId, channelId, pressed));
    }

    // Send the physical interaction
    private static void sendPhysicalInteraction(String keyPressed, boolean active) {
        if (activeControllerPos == null || !(activeController instanceof AdvancedContraptionControllerBlockEntity)) {
            return;
        }
        PacketDistributor.sendToServer(new AdvancedControllerPhysicalInteractionPayload(
                activeControllerPos, activeControllerSubLevelId, active,
                activeControllerRemote, keyPressed));
    }

    // Handle key name
    private static String keyName(int key) {
        String name = org.lwjgl.glfw.GLFW.glfwGetKeyName(key, 0);
        return name == null || name.isBlank() ? "key_" + key : name;
    }

    // Send the mouse payload
    private static void sendMousePayload(String input, double val, boolean active) {
        if (activePortable) {
            PacketDistributor.sendToServer(AdvancedControllerMouseInputPayload.portable(
                    activePortableHand, input, val, active));
            return;
        }
        if (activeLecternPos != null) {
            PacketDistributor.sendToServer(AdvancedControllerMouseInputPayload.lectern(
                    activeLecternPos, input, val, active));
            return;
        }
        if (activeControllerPos != null) {
            PacketDistributor.sendToServer(AdvancedControllerMouseInputPayload.block(
                    activeControllerPos, activeControllerSubLevelId, input, val, active));
        }
    }

    // Send the hardware ctrl payload
    private static void sendHardwareCtrlPayload(Map<String, Double> values) {
        if (activePortable) {
            PacketDistributor.sendToServer(HardwareControllerInputPayload.portable(
                    activePortableHand, activePortableAdvanced, values));
        } else if (activeLecternPos != null) {
            PacketDistributor.sendToServer(HardwareControllerInputPayload.lectern(
                    activeLecternPos, activeLecternAdvanced, values));
        } else if (activeControllerPos != null) {
            PacketDistributor.sendToServer(HardwareControllerInputPayload.block(
                    activeControllerPos, activeControllerSubLevelId, values));
        } else {
            AdvancedContraptionControllerMenu menu = openAdvancedMenu();
            if (menu != null) {
                PacketDistributor.sendToServer(HardwareControllerInputPayload.block(
                        menu.getContentPos(), menu.getContentSubLevelId(), values));
            }
        }
    }

    // Open the adv menu ctrl
    private static AdvancedContraptionControllerBlockEntity openAdvMenuCtrl() {
        AdvancedContraptionControllerMenu menu = openAdvancedMenu();
        return menu == null ? null : menu.getMenuConfigTargetBlockEntity();
    }

    // Open the advanced menu
    private static AdvancedContraptionControllerMenu openAdvancedMenu() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null
                && minecraft.player.containerMenu instanceof AdvancedContraptionControllerMenu menu
                ? menu : null;
    }

    // Check if the hardware values match
    private static boolean hardwareValuesEqual(Map<String, Double> first, Map<String, Double> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (Map.Entry<String, Double> entry : first.entrySet()) {
            if (Math.abs(entry.getValue() - second.getOrDefault(entry.getKey(), 0.0D)) > 0.002D) {
                return false;
            }
        }
        return true;
    }

    // Get the active adv ctrl
    private static AdvancedContraptionControllerBlockEntity activeAdvCtrl() {
        AnalogueContraptionControllerBlockEntity controller = activePortable ? activePortableController
                : activeLecternPos != null ? activeLecternController : activeController;
        return controller instanceof AdvancedContraptionControllerBlockEntity advanced ? advanced : null;
    }

    // Expose the physical ACC session to optional native controller clients
    public static AdvancedContraptionControllerBlockEntity physicalAdvancedController(){
        return activeControllerPos != null && activeController instanceof AdvancedContraptionControllerBlockEntity controller
                ? controller : null;
    }

    // Arm the use input gate
    private static void armUseInputGate() {
        Minecraft minecraft = Minecraft.getInstance();
        gateUseInputUntilRelease = minecraft.options.keyUse.isDown();
        if (gateUseInputUntilRelease) {
            minecraft.options.keyUse.consumeClick();
            minecraft.options.keyUse.setDown(false);
        }
    }


    // Get the portable controller
    private static AnalogueContraptionControllerBlockEntity portableController(Minecraft minecraft,
                                                                              InteractionHand hand,
                                                                              boolean advanced) {
        // Consumer integration: addon_AnalogueContraptionControllerClientHandler_10
        if (minecraft.level == null || minecraft.player == null) {
            return null;
        }
        ItemStack stack = minecraft.player.getItemInHand(hand);

if (!(stack.getItem() instanceof com.rieno.gadgetsandgizmos.content.PortableContraptionControllerItem portable)
                || portable.isAdvanced() != advanced) {
            return null;
        }


        return com.rieno.gadgetsandgizmos.content.PortableContraptionControllerItem.createControllerFromStack(stack, minecraft.level, advanced);
        // End consumer integration: addon_AnalogueContraptionControllerClientHandler_10
    }



    // Get the lectern controller
    private static AnalogueContraptionControllerBlockEntity lecternController(Minecraft minecraft, BlockPos pos,
                                                                              boolean advanced) {
        // Consumer integration: addon_AnalogueContraptionControllerClientHandler_11
        if (minecraft.level == null || minecraft.player == null || pos == null) {
            return null;
        }
        return com.rieno.gadgetsandgizmos.content.LecternPortableContraptionController.createControllerFromLectern(minecraft.level, pos, advanced);
        // End consumer integration: addon_AnalogueContraptionControllerClientHandler_11
    }


    // Get the active lectern controller
    public static AnalogueContraptionControllerBlockEntity activeLecternController(BlockPos pos, boolean advanced) {
        if (pos == null || activeLecternPos == null || !activeLecternPos.equals(pos)
                || activeLecternAdvanced != advanced) {
            return null;
        }
        return activeLecternController;
    }

    // Check if the portable interact mode is active
    static boolean isPortableInteractModeActive() {
        return activePortable;
    }

    // Get the portable interaction hand
    static InteractionHand portableInteractionHand() {
        return activePortableHand;
    }


    // Check if the request portable menu is open
    public static boolean requestPortableMenuOpen(InteractionHand hand, boolean advanced) {
        // Consumer integration: addon_AnalogueContraptionControllerClientHandler_12
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (minecraft.level == null || player == null || minecraft.screen != null) {
            return false;
        }
        ItemStack stack = player.getItemInHand(hand);

if (!(stack.getItem() instanceof com.rieno.gadgetsandgizmos.content.PortableContraptionControllerItem portable)
                || portable.isAdvanced() != advanced) {
            return false;
        }



        if (activeControllerPos != null || activePortable || activeLecternPos != null) {
            stopInteractMode(false);
        }
        PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.PortableContraptionControllerOpenPayload(hand, portable.isAdvanced()));
        return true;
        // End consumer integration: addon_AnalogueContraptionControllerClientHandler_12
    }


    // Collect the matching channels
    private static void collectMatchingChannels(AnalogueContraptionControllerBlockEntity controller, int key,
                                                Set<String> matchingChannels) {
        if (key < 0) {
            return;
        }
        for (AnalogueControlChannel channel : AnalogueControlChannel.values()) {
            if (controller.getKeyBinding(channel.id()) == key) {
                matchingChannels.add(channel.id());
            }
        }

        for (com.rieno.gadgetsandgizmos.lib.control.CustomKeyEntry entry : controller.getCustomKeyEntries()) {
            if (entry.keyCode == key) {
                matchingChannels.add(entry.id());
            }

            if (entry.stepDownKeyCode == key) {
                matchingChannels.add(entry.id() + STEP_DOWN_KEY_SUFFIX);
            }
        }
        if (controller instanceof AdvancedContraptionControllerBlockEntity advancedController) {
            advancedController.collectGraphOwnedKeyBindings(key, matchingChannels);
        }
    }

    // Consume the matching key mapping
    private static void consumeMatchingKeyMapping(int key, int scanCode) {
        for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            if (!mapping.matches(key, scanCode)) {
                continue;
            }
            mapping.consumeClick();
            mapping.setDown(false);
        }
    }

    // Refresh the suppressed key codes
    private static void refreshSuppressedKeyCodes(AnalogueContraptionControllerBlockEntity controller) {
        Set<Integer> boundKeys = new HashSet<>();
        for (AnalogueControlChannel channel : AnalogueControlChannel.values()) {
            int keyCode = controller.getKeyBinding(channel.id());
            if (keyCode >= 0) {
                boundKeys.add(keyCode);
            }
        }

        for (com.rieno.gadgetsandgizmos.lib.control.CustomKeyEntry entry : controller.getCustomKeyEntries()) {
            if (entry.keyCode >= 0) {
                boundKeys.add(entry.keyCode);
            }
            if (entry.stepDownKeyCode >= 0) {
                boundKeys.add(entry.stepDownKeyCode);
            }
        }
        if (controller instanceof AdvancedContraptionControllerBlockEntity advancedController) {
            advancedController.collectGraphOwnedKeyCodes(boundKeys);
        }

        suppressedKeyCodes = Set.copyOf(boundKeys);
    }

    // Release the suppressed mappings
    private static void releaseSuppressedMappings() {
        if (suppressedKeyCodes.isEmpty()) {
            return;
        }
        for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            if (!suppressedKeyCodes.contains(mapping.getKey().getValue())) {
                continue;
            }
            mapping.consumeClick();
            mapping.setDown(false);
        }
    }
}
