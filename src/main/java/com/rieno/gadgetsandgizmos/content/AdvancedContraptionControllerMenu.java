package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphSnapshotPayload;
import com.rieno.gadgetsandgizmos.registry.CTMenuTypes;
import com.rieno.gadgetsandgizmos.lib.inventory.ItemSlotActions;
import com.rieno.gadgetsandgizmos.lib.inventory.TimedItemSlotAction;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphActionResultPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import com.rieno.gadgetsandgizmos.lib.discovery.SubLevelBlockEntityCollector;
import com.rieno.gadgetsandgizmos.lib.item.ItemBindingData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;

import java.util.UUID;

// Sync Advanced Contraption Controller settings
public class AdvancedContraptionControllerMenu extends AnalogueContraptionControllerMenu {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final int PLAYER_SLOTS_X = 50;
    public static final int PLAYER_SLOTS_Y = 232;
    public static final int GHOST_SLOT_OUTPUT_FIRST_X = 103;
    public static final int GHOST_SLOT_OUTPUT_SECOND_X = 121;
    public static final int GHOST_SLOTS_Y = 186;
    public static final int BIND_GOGGLES = 0;
    public static final int UNBIND_GOGGLES = 1;
    public static final int LINKER_MODAL_BASE_X = 42;
    public static final int LINKER_MODAL_BASE_Y = 95;
    public static final int LINKER_SLOT_X = 96;
    public static final int LINKER_SLOT_Y = 120;
    public static final int GOGGLES_INPUT_SLOT_X = 140;
    public static final int GOGGLES_INPUT_SLOT_Y = 148;
    public static final int GOGGLES_OUTPUT_SLOT_X = 185;
    public static final int GOGGLES_OUTPUT_SLOT_Y = 148;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initial draft
    private AdvancedGraphDocument initialDraft;
    private boolean initialGraphSaved;
    // Initial active
    private AdvancedGraphDocument initialActive;
    private final com.rieno.gadgetsandgizmos.lib.nbt.CompoundTagPublication scmPublication =
            new com.rieno.gadgetsandgizmos.lib.nbt.CompoundTagPublication();
    private boolean scmConfigurationWatching;
    private boolean scmPermissionsWatching;
    private long scmWatchTick = Long.MIN_VALUE;
    private boolean scmPreviewInitialized;
    private java.util.UUID scmPreviewRoot;
    // Initial hidden Schedule Scratch graphs
    private AdvancedGraphDocument initialShippingScheduleDraft;
    private AdvancedGraphDocument initialShippingScheduleActive;
    // Tracks whether tablet remote access is set
    private boolean tabletRemoteAccess;
    // Retain the server's zone independently of the editor client's operating system
    private String serverTimezone;
    private final TimedItemSlotAction gogglesAction = new TimedItemSlotAction();
    // Stored targets of a client-only tutorial sandbox; they never reach the controller
    private final ControllerStoredTargets practiceTargets = new ControllerStoredTargets();
    private long gogglesActionRequestId;
    // Keep unsaved execution private to this authenticated menu
    private com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDraftSession draftSession;
    private UUID draftSessionId;
    private AdvancedGraphCollaboration graphCollaboration;
    private boolean graphProfilerWatching;
    private boolean graphProfilerSimulated;
    private long graphProfilerTick = Long.MIN_VALUE;
    private CompoundTag computeBudgetSent;
    private long computeBudgetTick = Long.MIN_VALUE;
    private com.rieno.gadgetsandgizmos.content.advanced.GraphRuntime profiledRuntime;
    private long draftPublishedRevision = -1;
    private long draftHeartbeat = Long.MIN_VALUE;
    private final Object draftTransferKey = new Object();
    private final Object profileTransferKey = new Object();
    private com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeValueStream.Encoder<CompoundTag> draftValueStream =
            new com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeValueStream.Encoder<>(value -> value);

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the advanced contraption controller menu
    public AdvancedContraptionControllerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        super(CTMenuTypes.ADVANCED_CONTRAPTION_CONTROLLER.get(), id, inventory, data);
    }

    // Initialize the advanced contraption controller menu
    public AdvancedContraptionControllerMenu(MenuType<?> type, int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        super(type, id, inventory, data);
    }

    // Initialize the advanced contraption controller menu
    public AdvancedContraptionControllerMenu(int id, Inventory inventory, AdvancedContraptionControllerBlockEntity blockEntity) {
        super(CTMenuTypes.ADVANCED_CONTRAPTION_CONTROLLER.get(), id, inventory, blockEntity);
        if(inventory.player instanceof ServerPlayer player) blockEntity.releasePlayerKeys(player);
        tabletRemoteAccess = DiagnosticTabletRemoteSessions.consumeMenuAuthorization(
                inventory.player, blockEntity.getBlockPos(),
                SimulatedHelper.getContainingSubLevelId(blockEntity));
        initialDraft = blockEntity.getDraftGraph();
        initialGraphSaved = blockEntity.hasSavedGraph();
        initialActive = blockEntity.getActiveGraph();
        initialShippingScheduleDraft = blockEntity.getShippingScheduleDraftGraph();
        initialShippingScheduleActive = blockEntity.getShippingScheduleActiveGraph();
    }

    // Initialize the advanced contraption controller menu
    public AdvancedContraptionControllerMenu(MenuType<?> type, int id, Inventory inventory,
                                             AdvancedContraptionControllerBlockEntity blockEntity) {
        super(type, id, inventory, blockEntity);
        if(inventory.player instanceof ServerPlayer player) blockEntity.releasePlayerKeys(player);
        tabletRemoteAccess = DiagnosticTabletRemoteSessions.consumeMenuAuthorization(
                inventory.player, blockEntity.getBlockPos(),
                SimulatedHelper.getContainingSubLevelId(blockEntity));
        initialDraft = blockEntity.getDraftGraph();
        initialGraphSaved = blockEntity.hasSavedGraph();
        initialActive = blockEntity.getActiveGraph();
        initialShippingScheduleDraft = blockEntity.getShippingScheduleDraftGraph();
        initialShippingScheduleActive = blockEntity.getShippingScheduleActiveGraph();
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Read the extra open data
    @Override
    public void readExtraOpenData(RegistryFriendlyByteBuf buffer) {
        super.readExtraOpenData(buffer);
        int draftRevision = buffer.readVarInt();
        int activeRevision = buffer.readVarInt();
        serverTimezone = buffer.readUtf(128);
        initialGraphSaved = buffer.readBoolean();
        AdvancedControllerGraphSnapshotPayload.GraphSnapshot snapshot =
                AdvancedControllerGraphSnapshotPayload.clientSnapshot(
                        getContentPos(), getContentSubLevelId(), draftRevision, activeRevision);
        initialDraft = AdvancedGraphDocument.fromTag(snapshot.draft());
        initialActive = AdvancedGraphDocument.fromTag(snapshot.active());
        initialShippingScheduleDraft = AdvancedGraphDocument.fromTag(snapshot.scheduleDraft());
        initialShippingScheduleActive = AdvancedGraphDocument.fromTag(snapshot.scheduleActive());
    }

    // Get the initial draft
    public AdvancedGraphDocument getInitialDraft() {
        return initialDraft == null ? new AdvancedGraphDocument() : initialDraft.copy();
    }

    // Keep first-use prompting independent of graph snapshot arrival and the active tab
    public boolean hasSavedGraph(){ return initialGraphSaved; }

    // Supply the authoritative default when creating a Time node in the editor
    public String getServerTimezone(){
        return serverTimezone == null ? com.rieno.gadgetsandgizmos.lib.time.ClockTime.serverTimezone() : serverTimezone;
    }

    // Get the initial active
    public AdvancedGraphDocument getInitialActive() {
        return initialActive == null ? new AdvancedGraphDocument() : initialActive.copy();
    }

    // Get the initial Schedule Scratch graph draft
    public AdvancedGraphDocument getInitialShippingScheduleDraft() {
        return initialShippingScheduleDraft == null
                ? new AdvancedGraphDocument() : initialShippingScheduleDraft.copy();
    }

    // Get the initial active Schedule Scratch graph
    public AdvancedGraphDocument getInitialShippingScheduleActive() {
        return initialShippingScheduleActive == null
                ? new AdvancedGraphDocument() : initialShippingScheduleActive.copy();
    }

    // Check if the still is valid
    @Override
    public boolean stillValid(Player player) {
        if (!tabletRemoteAccess) return super.stillValid(player);
        return contentHolder != null && contentHolder.getLevel() != null
                && !contentHolder.isRemoved()
                && contentHolder.getLevel().getBlockEntity(contentHolder.getBlockPos()) == contentHolder
                && com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.canReach(player.level(), contentHolder);
    }

    // Keep player slots aligned with the advanced controller inventory panel
    @Override
    protected void addPlayerSlots(int x, int y){
        super.addPlayerSlots(PLAYER_SLOTS_X, PLAYER_SLOTS_Y);
    }

    // Align the frequency items with the painted claw panel while retaining their slot ids
    @Override
    protected SlotItemHandler createGhostSlot(int idx, int x, int y){
        if(idx < 2) return super.createGhostSlot(idx,
                idx == 0 ? GHOST_SLOT_OUTPUT_FIRST_X : GHOST_SLOT_OUTPUT_SECOND_X, GHOST_SLOTS_Y);
        return super.createGhostSlot(idx, x, y);
    }

    // Get the linker slot x
    @Override
    protected int linkerSlotX() {
        return LINKER_SLOT_X;
    }

    // Get the linker slot y
    @Override
    protected int linkerSlotY() {
        return LINKER_SLOT_Y;
    }

    // Get the goggles input slot x
    @Override
    protected int gogglesInputSlotX() {
        return GOGGLES_INPUT_SLOT_X;
    }

    // Get the goggles input slot y
    @Override
    protected int gogglesInputSlotY() {
        return GOGGLES_INPUT_SLOT_Y;
    }

    // Get the goggles output slot x
    @Override
    protected int gogglesOutputSlotX() {
        return GOGGLES_OUTPUT_SLOT_X;
    }

    // Get the goggles output slot y
    @Override
    protected int gogglesOutputSlotY() {
        return GOGGLES_OUTPUT_SLOT_Y;
    }

    // Get the menu config target block entity
    @Override
    public AdvancedContraptionControllerBlockEntity getMenuConfigTargetBlockEntity() {
        if (contentHolder == null && getContentPos() != null && playerInventory != null && playerInventory.player != null) {
            BlockEntity blockEntity = SimulatedHelper.findBlockEntity(
                    playerInventory.player.level(), getContentSubLevelId(), getContentPos());
            if (blockEntity instanceof AdvancedContraptionControllerBlockEntity controller) {
                contentHolder = controller;
            }
        }
        return contentHolder instanceof AdvancedContraptionControllerBlockEntity controller ? controller : null;
    }

    public void draftTerminalInput(ServerPlayer player, CompoundTag source,
                                   com.rieno.gadgetsandgizmos.lib.script.ScriptInput input){
        if(player.containerMenu != this || draftSession == null
                || !com.rieno.gadgetsandgizmos.lib.display.VirtualDisplaySources.isReference(source)) return;
        draftSession.terminalInput(player, source.getUUID(com.rieno.gadgetsandgizmos.lib.display.VirtualDisplaySources.TARGET), input);
    }

    // Accept only ordered edits to the current menu's independent draft
    public void editDraftSession(net.minecraft.server.level.ServerPlayer player,
            com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftPayload payload){
        var controller = getMenuConfigTargetBlockEntity();
        if(payload.patch().getBoolean("RuntimeResync")){
            if(draftSession != null && java.util.Objects.equals(draftSessionId, payload.sessionId())){
                com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL.cancelPending(player, draftTransferKey);
                draftValueStream = new com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeValueStream.Encoder<>(value -> value); draftSession.resetPublication(); draftPublishedRevision = -1;
            }
            return;
        }
        if(com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.accMultiplayerEditing.get()){
            if(graphCollaboration == null || !java.util.Objects.equals(draftSessionId, payload.sessionId())){
                if(!payload.full() || payload.baseRevision() != -1) return;
                closeDraftSession(); draftSessionId = payload.sessionId();
                graphCollaboration = controller.graphCollaboration();
                draftSession = graphCollaboration.join(player, this, payload.sessionId());
                if(draftSession == null){ closeDraftSession(); return; }
                draftHeartbeat = player.level().getGameTime(); updateObservedDraftNodes(payload.patch());
                return;
            }
            if(payload.patch().contains("Collaboration")){
                graphCollaboration.message(player, payload.patch().getCompound("Collaboration")); return;
            }
            if(payload.patch().contains("PreviewVisible")){
                draftHeartbeat = player.level().getGameTime(); graphCollaboration.visible(player.getUUID(), payload.patch().getBoolean("PreviewVisible"));
                updateObservedDraftNodes(payload.patch()); return;
            }
            if(payload.patch().contains("ManualPulse")){ draftSession.pulse(payload.patch().getString("ManualPulse")); return; }
            if(payload.patch().contains("DraftBinding")){ draftSession.binding(payload.patch().getString("DraftBinding"), payload.patch().getBoolean("Active")); return; }
            return;
        }
        if(payload.patch().contains("PreviewVisible")){
            if(draftSession != null && java.util.Objects.equals(draftSessionId, payload.sessionId()) && payload.revision() == draftSession.revision()){
                draftHeartbeat = player.serverLevel().getGameTime(); draftSession.visible(payload.patch().getBoolean("PreviewVisible"));
                updateObservedDraftNodes(payload.patch());
            }
            return;
        }
        if(!java.util.Objects.equals(draftSessionId, payload.sessionId())){
            if(!payload.full() || payload.baseRevision() != -1) return;
            closeDraftSession();
            draftSessionId = payload.sessionId();
            draftSession = new com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDraftSession(
                    getMenuConfigTargetBlockEntity(), player.getUUID());
            draftHeartbeat = player.serverLevel().getGameTime();
        }
        if(payload.patch().contains("ManualPulse")){
            if(payload.revision() == draftSession.revision()) draftSession.pulse(payload.patch().getString("ManualPulse"));
            return;
        }
        if(payload.patch().contains("DraftBinding")){
            if(payload.revision() == draftSession.revision() || !payload.patch().getBoolean("Active")){
                draftSession.binding(payload.patch().getString("DraftBinding"), payload.patch().getBoolean("Active"));
            }
            return;
        }
        boolean accepted;
        try{ accepted = draftSession.edit(payload.baseRevision(), payload.revision(), payload.full(), payload.patch()); }
        catch(RuntimeException err){ accepted = false; }
        if(accepted) updateObservedDraftNodes(payload.patch());
        if(!accepted){
            com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL.sendToPlayer(player,
                    new com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftRuntimePayload(
                            containerId, draftSessionId, draftSession.revision(), false, new CompoundTag()));
        }
    }

    private void updateObservedDraftNodes(CompoundTag patch){
        if(!patch.contains("ObservedNodes", net.minecraft.nbt.Tag.TAG_LIST)) return;
        var nodes = patch.getList("ObservedNodes", net.minecraft.nbt.Tag.TAG_STRING);
        if(nodes.size() > AdvancedGraphDocument.maxNodes()) return;
        java.util.Set<String> selected = new java.util.HashSet<>();
        for(var node : nodes) if(node.getAsString().length() <= 256) selected.add(node.getAsString());
        if(graphCollaboration != null) graphCollaboration.observe(playerInventory.player.getUUID(), selected);
        else draftSession.observeNodes(selected);
    }

    // The draft stream delivers these editor ports; HUD presentation retains its separate applied values.
    public java.util.Set<String> observedDraftRuntimeNodes(){
        if(draftSession == null || draftSession.observedNodes() == null) return java.util.Set.of();
        return draftSession.observedNodes();
    }

    // Execute drafts on the server tick even when no edits or saves arrive
    @Override
    public void broadcastChanges(){
        super.broadcastChanges();
        publishWatchedScmConfiguration();
        if(playerInventory.player instanceof net.minecraft.server.level.ServerPlayer viewer) publishComputeBudget(viewer);
        if(draftSession == null || !(playerInventory.player instanceof net.minecraft.server.level.ServerPlayer player)) return;
        com.rieno.gadgetsandgizmos.lib.util.ServerTickEndTasks.schedule(player.server, this, () -> {
            if(player.containerMenu == this) publishDraftRuntime(player);
        });
    }

    private void publishDraftRuntime(ServerPlayer player){
        if(draftSession == null) return;
        var controller = getMenuConfigTargetBlockEntity();
        if(controller == null || !stillValid(player)
                || !ShipPermissions.allows(player, controller, com.rieno.gadgetsandgizmos.lib.scm.ShipPermission.ACC_GRAPH)){
            if(graphCollaboration != null) player.closeContainer(); else closeDraftSession();
            return;
        }
        if((graphCollaboration != null) != com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.accMultiplayerEditing.get()){
            var disabled = new CompoundTag(); var state = new CompoundTag(); state.putBoolean("Enabled", false); disabled.put("Collaboration", state);
            com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL.sendToPlayer(player,
                    new com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftRuntimePayload(containerId, draftSessionId, draftSession.revision(), true, disabled));
            closeDraftSession(); return;
        }
        if(player.serverLevel().getGameTime() - draftHeartbeat > 20){
            if(graphCollaboration != null) graphCollaboration.visible(player.getUUID(), false); else draftSession.visible(false);
        }
        if(graphCollaboration != null) graphCollaboration.tick(player.level().getGameTime());
        draftSession.tick(player.serverLevel().getGameTime());
        publishGraphProfile(player);
        var channel = com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL;
        if(!channel.canSendToPlayerAsync(player, draftTransferKey)) return;
        var update = draftSession.peekChanges();
        if(!update.reset() && update.events().isEmpty() && draftPublishedRevision == draftSession.revision()){
            draftSession.acknowledgeChanges();
            return;
        }
        var encoder = draftValueStream; var engine = draftSession.engine();
        UUID sessionId = draftSessionId; long revision = draftSession.revision(); int windowId = containerId;
        boolean accepted = channel.trySendToPlayerAsync(player, draftTransferKey,
                () -> com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeValueStream.snapshot(update, engine::encodeObservedValue),
                snapshot -> {
                    var changes = encoder.prepare(snapshot); encoder.commit();
                    return new com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftRuntimePayload(windowId, sessionId, revision, true, changes);
                },
                () -> {
                    draftValueStream = new com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeValueStream.Encoder<>(value -> value);
                    if(draftSession != null) draftSession.resetPublication();
                });
        if(accepted){
            draftSession.acknowledgeChanges();
            draftPublishedRevision = draftSession.revision();
        }
    }

    @Override
    public void removed(Player player){
        closeDraftSession();
        super.removed(player);
    }

    private void closeDraftSession(){
        if(playerInventory.player instanceof ServerPlayer player){
            com.rieno.gadgetsandgizmos.lib.util.ServerTickEndTasks.cancel(player.server, this);
            com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL.cancelPending(player, draftTransferKey);
            com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL.cancelPending(player, profileTransferKey);
        }
        draftValueStream = new com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeValueStream.Encoder<>(value -> value);
        stopGraphProfiling();
        if(graphCollaboration != null){ graphCollaboration.leave(playerInventory.player.getUUID(), this); graphCollaboration = null; }
        else if(draftSession != null) draftSession.close();
        draftSession = null;
        draftSessionId = null;
        draftPublishedRevision = -1;
        draftHeartbeat = Long.MIN_VALUE;
    }

    // Validate the feature gate and the same access rules as draft execution
    public void watchGraphProfiler(ServerPlayer player, UUID sessionId, boolean enabled, boolean simulated){
        if(!java.util.Objects.equals(draftSessionId, sessionId) || draftSession == null) return;
        var controller = getMenuConfigTargetBlockEntity();
        if(!enabled || !com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.nodeGraphProfiler.get()
                || controller == null || !stillValid(player)
                || !ShipPermissions.allows(player, controller, com.rieno.gadgetsandgizmos.lib.scm.ShipPermission.ACC_GRAPH)
                || !com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy.canAccessLocal(player, com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.serverLevel(controller.getLevel()),
                com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.containingId(controller), controller.getBlockPos())){
            stopGraphProfiling();
            return;
        }
        if(graphProfilerWatching && graphProfilerSimulated == simulated) return;
        stopGraphProfiling();
        graphProfilerWatching = true;
        graphProfilerSimulated = simulated;
        if(simulated) draftSession.profiling(true);
        else{
            profiledRuntime = controller.graphRuntimeForDraftSession();
            profiledRuntime.retainGraphProfiling();
        }
    }

    private void stopGraphProfiling(){
        if(profiledRuntime != null) profiledRuntime.releaseGraphProfiling();
        profiledRuntime = null;
        if(draftSession != null) draftSession.profiling(false);
        graphProfilerWatching = false;
        graphProfilerTick = Long.MIN_VALUE;
    }

    // Publish at two samples per second without touching saved graph or HUD transport
    private void publishGraphProfile(ServerPlayer player){
        if(!graphProfilerWatching) return;
        if(!com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.nodeGraphProfiler.get()){
            stopGraphProfiling();
            return;
        }
        long tick = player.serverLevel().getGameTime();
        if(graphProfilerTick != Long.MIN_VALUE && tick >= graphProfilerTick && tick - graphProfilerTick < 10) return;
        graphProfilerTick = tick;
        var controller = getMenuConfigTargetBlockEntity();
        if(controller == null || !com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy.canAccessLocal(player,
                com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.serverLevel(controller.getLevel()), com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.containingId(controller), controller.getBlockPos())){
            stopGraphProfiling();
            return;
        }
        var profile = graphProfilerSimulated ? draftSession.profile() : profiledRuntime.graphProfile();
        com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL.trySendToPlayer(player, profileTransferKey, () ->
                new com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerGraphProfilePayload(containerId,
                        draftSessionId, draftSession.revision(), graphProfilerSimulated,
                        com.rieno.gadgetsandgizmos.lib.graph.GraphProfileNbt.write(profile)));
    }

    // Send the editor's compute budget four times per second whenever it changes
    private void publishComputeBudget(ServerPlayer player){
        long tick = player.serverLevel().getGameTime();
        if(computeBudgetTick != Long.MIN_VALUE && tick >= computeBudgetTick && tick - computeBudgetTick < 5) return;
        computeBudgetTick = tick;
        var controller = getMenuConfigTargetBlockEntity();
        if(controller == null) return;
        CompoundTag budget = controller.getComputeBudget().liveReport().toTag();
        if(budget.equals(computeBudgetSent)) return;
        computeBudgetSent = budget;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new com.rieno.gadgetsandgizmos.acc.AccComputeBudgetPayload(containerId, budget));
    }

    // Recover a recreated SCM document cache with a fresh publication stream
    public void resetScmPublication(){ scmPublication.reset(); }

    public void watchScmConfiguration(boolean configuration, boolean permissions){
        scmConfigurationWatching = configuration;
        scmPermissionsWatching = permissions;
        scmWatchTick = Long.MIN_VALUE;
    }

    public void markScmPreview(java.util.UUID root){ scmPreviewRoot = root; scmPreviewInitialized = true; }

    // Keep watched state current without repeated client polling requests
    private void publishWatchedScmConfiguration(){
        if(!scmConfigurationWatching && !scmPermissionsWatching) return;
        if(!(playerInventory.player instanceof net.minecraft.server.level.ServerPlayer player)) return;
        if(!(contentHolder instanceof AdvancedContraptionControllerBlockEntity controller)){
            watchScmConfiguration(false, false);
            return;
        }
        if(controller.isRemoved() || !stillValid(player) || !ShipPermissions.allows(player, controller,
                com.rieno.gadgetsandgizmos.lib.scm.ShipPermission.ACC_GRAPH)
                || !com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy.canAccessLocal(player, com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.serverLevel(controller.getLevel()),
                com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.containingId(controller), controller.getBlockPos())){
            watchScmConfiguration(false, false);
            return;
        }
        long now = player.serverLevel().getGameTime();
        if(scmWatchTick != Long.MIN_VALUE && now >= scmWatchTick && now - scmWatchTick < 10) return;
        scmWatchTick = now;
        boolean preview = scmConfigurationWatching && (!scmPreviewInitialized
                || !java.util.Objects.equals(scmPreviewRoot, controller.getScmConfigurationRootSubLevelId()));
        com.rieno.gadgetsandgizmos.neoforge.network.AdvancedContraptionControllerGraphPayload.sendScmConfiguration(
                player, com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget.of(getContentPos(), getContentSubLevelId()), controller, preview);
    }

    // Publish changed SCM fields for this menu
    public void publishScmConfiguration(net.minecraft.server.level.ServerPlayer player,
            com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget target, CompoundTag document, boolean acknowledge){
        var update = scmPublication.publish(document, acknowledge);
        if(update == null) return;
        PacketDistributor.sendToPlayer(player, new com.rieno.gadgetsandgizmos.neoforge.network.ScmConfigurationDeltaPayload(
                target, containerId, update.toTag()));
    }

    // ACC bindings change only through the two inventory actions
    @Override
    protected boolean automaticallyLinkGoggles(){ return false; }

    public boolean canBindGoggles(){
        return !gogglesAction.isActive() && getGogglesLinkProgress() == 0
                && com.rieno.gadgetsandgizmos.content.ControllerGoggles.isFunctional(getGogglesInputStack()) && getGogglesOutputStack().isEmpty();
    }

    public boolean canUnbindGoggles(){
        return canBindGoggles() && !ItemBindingData.read(getGogglesInputStack(), GOGGLES_BIND_ROOT).isEmpty();
    }

    // Start a binding in a client-only tutorial sandbox menu; nothing is sent to the server
    public boolean startPracticeGogglesAction(int action){
        if(action != BIND_GOGGLES && action != UNBIND_GOGGLES || !practiceMenu()) return false;
        if(action == BIND_GOGGLES ? !canBindGoggles() : !canUnbindGoggles()) return false;
        return gogglesAction.start(gogglesContainer(), 0, 1, action, getGogglesLinkDuration());
    }

    // Advance a sandbox binding; READY means the sandbox item moved to the output with its new binding
    public TimedItemSlotAction.State tickPracticeGogglesAction(){
        if(!practiceMenu() || !gogglesAction.isActive()) return TimedItemSlotAction.State.IDLE;
        var state = gogglesAction.tick(gogglesContainer());
        setGogglesLinkProgress(gogglesAction.progress());
        if(state != TimedItemSlotAction.State.READY){
            if(state == TimedItemSlotAction.State.CANCELLED) setGogglesLinkProgress(0);
            return state;
        }
        int action = gogglesAction.action();
        gogglesAction.cancel();
        setGogglesLinkProgress(0);
        boolean changed = ItemSlotActions.apply(gogglesContainer(), 0, 1,
                stack -> action == BIND_GOGGLES || !ItemBindingData.read(stack, GOGGLES_BIND_ROOT).isEmpty(),
                stack -> {
                    if(action == UNBIND_GOGGLES){
                        ItemBindingData.clear(stack, GOGGLES_BIND_ROOT, ItemBindingData.read(stack, GOGGLES_BIND_ROOT).getString(GOGGLES_BIND_PAIR_LABEL));
                        return stack;
                    }
                    return bindGogglesToController(stack, getContentPos(), getContentSubLevelId(), UUID.randomUUID(), "Tutorial") ? stack : ItemStack.EMPTY;
                });
        return changed ? TimedItemSlotAction.State.READY : TimedItemSlotAction.State.CANCELLED;
    }

    // Copy targets between the sandbox linker item and the sandbox stored targets
    public boolean practiceLinkerTargets(boolean pull){
        ItemStack linker = linkerContainer().getItem(0);
        if(!practiceMenu() || linker.isEmpty()) return false;
        if(pull) practiceTargets.pull(linker);
        else{
            practiceTargets.push(linker);
            ContraptionNetworkLinkerData.ensureClientSnapshot(linker);
            linkerContainer().setChanged();
        }
        return true;
    }

    public CompoundTag practiceStoredTargets(){ return practiceTargets.snapshot(); }
    public boolean editPracticeStoredTargets(CompoundTag edited, int revision){ return practiceMenu() && practiceTargets.edit(edited, revision); }
    private boolean practiceMenu(){ return playerInventory != null && playerInventory.player != null && playerInventory.player.level().isClientSide; }

    // Apply the action to the real input item on the owning server thread
    @Override
    public boolean clickMenuButton(Player player, int action){
        if(action != BIND_GOGGLES && action != UNBIND_GOGGLES) return super.clickMenuButton(player, action);
        return startGogglesAction(player, action, 0L);
    }

    public boolean startGogglesAction(Player player, int action, long requestId){
        if(action != BIND_GOGGLES && action != UNBIND_GOGGLES) return false;
        if(player == null || player.level().isClientSide || playerInventory.player != player || !stillValid(player)) return false;
        if(action == BIND_GOGGLES ? !canBindGoggles() : !canUnbindGoggles()) return false;
        if(getMenuConfigTargetBlockEntity() == null) return false;
        if(!gogglesAction.start(gogglesContainer(), 0, 1, action, getGogglesLinkDuration())) return false;
        gogglesActionRequestId = requestId;
        return true;
    }


    @Override
    protected void tickGogglesLinking(){
        // Consumer integration: addon_AdvancedContraptionControllerMenu_1
        if(playerInventory == null || playerInventory.player == null || playerInventory.player.level().isClientSide) return;
        Player player = playerInventory.player;
        if(gogglesAction == null || !gogglesAction.isActive()){
            setGogglesLinkProgress(0);
            return;
        }
        if(!stillValid(player)){
            gogglesAction.cancel();
            setGogglesLinkProgress(0);
            sendGogglesActionResult(player, false, "Binding cancelled: controller unavailable");
            return;
        }
        var state = gogglesAction.tick(gogglesContainer());
        setGogglesLinkProgress(gogglesAction.progress());
        if(state == TimedItemSlotAction.State.CANCELLED){
            sendGogglesActionResult(player, false, "Binding cancelled: input or output changed");
        }else if(state == TimedItemSlotAction.State.READY){
            int action = gogglesAction.action();
            String item = getGogglesInputStack().getItem() instanceof com.rieno.gadgetsandgizmos.lib.control.ControllerWearable wearable && wearable.isPilotHat() ? "Pilot Hat" : "Smart Glasses";
            gogglesAction.cancel();
            boolean changed = finishGogglesAction(player, action);
            setGogglesLinkProgress(0);
            sendGogglesActionResult(player, changed, changed
                    ? (action == BIND_GOGGLES ? "Bound " : "Unbound ") + item : "Could not update headwear binding");
        }
        // End consumer integration: addon_AdvancedContraptionControllerMenu_1
    }


    private void sendGogglesActionResult(Player player, boolean success, String message){
        if(gogglesActionRequestId > 0 && player instanceof ServerPlayer serverPlayer){
            PacketDistributor.sendToPlayer(serverPlayer, new AdvancedControllerGraphActionResultPayload(
                    getContentPos(), getContentSubLevelId(), gogglesActionRequestId, success, message,
                    -1, false, false, java.util.List.of()));
        }
        gogglesActionRequestId = 0;
    }

    // Complete the action on the original input after the timer has finished
    private boolean finishGogglesAction(Player player, int action){
        AdvancedContraptionControllerBlockEntity controller = getMenuConfigTargetBlockEntity();
        if(controller == null) return false;
        boolean changed = ItemSlotActions.apply(gogglesContainer(), 0, 1,
                stack -> com.rieno.gadgetsandgizmos.content.ControllerGoggles.isFunctional(stack)
                        && (action == BIND_GOGGLES || !ItemBindingData.read(stack, GOGGLES_BIND_ROOT).isEmpty()),
                stack -> {
                    CompoundTag prev = ItemBindingData.read(stack, GOGGLES_BIND_ROOT);
                    String prevLabel = prev.getString(GOGGLES_BIND_PAIR_LABEL);
                    if(action == UNBIND_GOGGLES){
                        ItemBindingData.clear(stack, GOGGLES_BIND_ROOT, prevLabel);
                    }else{
                        UUID pairId = UUID.randomUUID();
                        String label = controller.nextGogglesTrackerPairLabel(stack);
                        if(!bindGogglesToController(stack, getContentPos(), getContentSubLevelId(), pairId, label)) return ItemStack.EMPTY;
                        controller.registerGogglesTrackerPair(pairId, label, stack);
                        renameLinkedGoggles(stack, prevLabel, label);
                    }
                    unregisterPreviousGoggles(player, controller, prev);
                    return stack;
                });
        if(changed){
            // Consumer integration: addon_AdvancedContraptionControllerMenu_2
            if(this instanceof PortableAdvancedContraptionControllerMenu portable) portable.savePortableState();
            // End consumer integration: addon_AdvancedContraptionControllerMenu_2
        }
        return changed;
    }

    // Clear a loaded previous controller's roster; an unloaded owner cannot prevent item unbinding
    private void unregisterPreviousGoggles(Player player, AdvancedContraptionControllerBlockEntity current, CompoundTag prev){
        if(!prev.hasUUID(GOGGLES_BIND_PAIR_ID)) return;
        BlockPos pos = new BlockPos(prev.getInt(GOGGLES_BIND_X), prev.getInt(GOGGLES_BIND_Y), prev.getInt(GOGGLES_BIND_Z));
        UUID bodyId = prev.hasUUID(GOGGLES_BIND_SUBLEVEL) ? prev.getUUID(GOGGLES_BIND_SUBLEVEL) : null;
        BlockEntity owner;
        if(pos.equals(getContentPos()) && java.util.Objects.equals(bodyId, getContentSubLevelId())) owner = current;
        else owner = com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.loadedBlockEntity(player.level(), bodyId, pos);
        if(owner instanceof com.rieno.gadgetsandgizmos.lib.control.ControlComputer controller) controller.unregisterGogglesTrackerPair(prev.getUUID(GOGGLES_BIND_PAIR_ID));
    }

    // Save the data
    @Override
    protected void saveData(AnalogueContraptionControllerBlockEntity contentHolder) {
        if (contentHolder == null || contentHolder.getLevel() == null || contentHolder.getLevel().isClientSide || slots.isEmpty()) {
            return;
        }
        ItemStack linker = getCurrentLinkerStack();
        linker.setCount(linker.isEmpty() ? 0 : 1);
        if (!sameSingleItem(contentHolder.getStoredLinker(), linker)) {
            contentHolder.getLinkerSlotHandler().setStackInSlot(0, linker);
        }
    }

}
