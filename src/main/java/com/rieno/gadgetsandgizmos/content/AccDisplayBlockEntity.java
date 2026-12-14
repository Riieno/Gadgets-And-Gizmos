package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.control.ControlComputer;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayDropdownOpenPayload;
import com.rieno.gadgetsandgizmos.lib.display.DropdownOptions;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudDropdown;
import com.rieno.gadgetsandgizmos.compat.createrailwaysnavigator.RailwayNavigatorGraphCompat;
import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphCatalog;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudElementBinding;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudCameraSource;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudInteractions;
import com.rieno.gadgetsandgizmos.lib.display.DisplayFrameEnvelope;
import com.rieno.gadgetsandgizmos.lib.display.DisplaySourceSelection;
import com.rieno.gadgetsandgizmos.lib.display.DisplayTextScale;
import com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceProjection;
import com.rieno.gadgetsandgizmos.lib.display.DisplayWidgetProjection;
import com.rieno.gadgetsandgizmos.lib.display.WidgetElementLayout;
import com.rieno.gadgetsandgizmos.lib.display.WidgetCanvasProjection;
import com.rieno.gadgetsandgizmos.lib.display.AccDisplaySource;
import com.rieno.gadgetsandgizmos.lib.display.AccDisplaySourceRegistry;
import com.rieno.gadgetsandgizmos.lib.graph.GraphTargetSelection;
import com.rieno.gadgetsandgizmos.lib.display.ShipInformationDisplayModes;
import com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryNode;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import com.rieno.gadgetsandgizmos.lib.multiblock.MultiblockOutlineTargets;
import com.rieno.gadgetsandgizmos.lib.nbt.CompoundTagCopies;
import com.rieno.gadgetsandgizmos.lib.probe.BlockEntityLookupApi;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayTextInputOpenPayload;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.lib.blockentity.SyncedBlockEntity;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

// Own one connected ACC display surface and the presentation data shared across its panels
public class AccDisplayBlockEntity extends SyncedBlockEntity implements com.rieno.gadgetsandgizmos.lib.control.ControlDisplay, MultiblockOutlineTargets.Source,
        com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.Tickable,
        com.rieno.gadgetsandgizmos.lib.network.BlockEntitySnapshotChannel.Source,
        com.rieno.gadgetsandgizmos.lib.view.ViewSceneStreams.Access {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final int PIXELS_PER_BLOCK = 96;
    public static final int BLOCK_TEXTURE_PIXELS = 16;
    public static final int BORDER_BLOCK_PIXELS = 2;
    public static final int BORDER_PIXELS =
            PIXELS_PER_BLOCK * BORDER_BLOCK_PIXELS / BLOCK_TEXTURE_PIXELS;
    public static final int TASKBAR_PIXELS = 14;
    public static final String DISPLAY_MODE_AUTO = "auto";
    public static final List<String> DISPLAY_MODES = List.of(
            DISPLAY_MODE_AUTO, "acc_widgets", "acc_graph", "acc_plotter",
            "ship_information", "external", "display_link", "advanced_data_link");
    private static final int SOURCE_DISCOVERY_TICKS = 20;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Current display frame
    private CompoundTag displayFrame = new CompoundTag();
    // Bound deferred baseline requests while a large graph is being transferred
    private long lastClientSnapshotRequest = Long.MIN_VALUE;
    // Wait until the client level owns this entity before requesting its large frame
    private boolean clientSnapshotPending;
    // Merge value deltas that arrive before the full display baseline
    private final com.rieno.gadgetsandgizmos.lib.util.VersionedValueOverlay<String, Tag> clientSnapshotValues =
            new com.rieno.gadgetsandgizmos.lib.util.VersionedValueOverlay<>();
    private boolean clientValuesComplete;
    private int expectedClientGraphRevision = Integer.MIN_VALUE;
    // Current controller sources
    private ListTag controllerSources = new ListTag();
    // Current ACC display controller
    private @Nullable ControlComputer controller;
    // Publish explicit presentation requests even when their metadata is unchanged
    private boolean frameRefreshForced;
    // Last network graph revision
    private int lastNetworkGraphRevision = Integer.MIN_VALUE;
    // Retain only the network baseline metadata between incremental packets
    private boolean lastNetworkGraphFrame;
    private long lastNetworkValueRevision = Long.MIN_VALUE;
    // Controls whether to force full graph sync
    private boolean forceFullGraphSync;
    // Rebuild serialized layout when either the graph document or its revision changes
    private final com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<CompoundTag>
            controllerGraphCache = new com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<>();
    // Cached graph tag
    private CompoundTag cachedGraphTag = new CompoundTag();
    // Recompile value interest only when the applied graph changes
    private AdvancedGraphDocument projectedControllerGraph;
    private int projectedControllerRevision = Integer.MIN_VALUE;
    private com.rieno.gadgetsandgizmos.lib.util.ValueProjection<String, AdvancedGraphDocument.Value> controllerInputs;
    private com.rieno.gadgetsandgizmos.lib.util.ValueProjection<String, AdvancedGraphDocument.Value> controllerOutputs;
    // Encode changed presentation values once and retain independent packet change history
    private CompoundTag cachedControllerValues = new CompoundTag();
    private final com.rieno.gadgetsandgizmos.lib.util.ValueChangeJournal<String> controllerValueChanges =
            new com.rieno.gadgetsandgizmos.lib.util.ValueChangeJournal<>(8192);
    // Poll external telemetry sources while ordinary widgets follow port changes
    private boolean controllerSourcesNeedPolling;
    private boolean controllerShowsGraph;
    private ControllerFrameState controllerFrameState;
    // Tracked display link lines
    private final List<String> displayLinkLines = new ArrayList<>();
    // Tracked advanced data link frames
    private final Map<BlockPos, CompoundTag> advancedDataLinkFrames = new LinkedHashMap<>();
    // Active source id
    private String activeSourceId = "";
    // Linked text size relative to the default fitted font
    private double linkedTextScale = DisplayTextScale.DEFAULT;
    // Current configured display mode
    private String configuredDisplayMode = DISPLAY_MODE_AUTO;
    // Current ship information display mode
    private String shipInformationDisplayMode = ShipInformationDisplayModes.DEFAULT;
    // Tracks whether ship information mode is configured
    private boolean shipInformationModeConfigured;
    // Source before SCM initialization
    private String sourceBeforeScmInitialization = "";
    // Current SCM initialization frame
    private CompoundTag scmInitializationFrame = new CompoundTag();
    // Current mapped ship information frame
    private CompoundTag mappedShipInformationFrame = new CompoundTag();
    // Current parsed graph tag
    private @Nullable CompoundTag parsedGraphTag;
    // Current parsed display graph
    private AdvancedGraphDocument parsedDisplayGraph = new AdvancedGraphDocument();
    // Retain only the definitions used to paint and interact with this surface
    private final com.rieno.gadgetsandgizmos.lib.util.TickSnapshotCache<CompoundTag> widgetLayoutCache =
            new com.rieno.gadgetsandgizmos.lib.util.TickSnapshotCache<>();
    private CompoundTag cachedWidgetLayout;
    private final com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<List<AdvancedGraphDocument.Node>> widgetNodesCache =
            new com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<>();
    // Tracks whether network geometry is dirty
    private boolean networkGeometryDirty = true;
    private long cachedNetworkGeometryTick = Long.MIN_VALUE;
    // Cached network width
    private int cachedNetworkWidth = 1;
    // Cached network height
    private int cachedNetworkHeight = 1;
    // Display refresh queued
    private final AtomicBoolean displayRefreshQueued = new AtomicBoolean();
    private final AtomicBoolean topologyRefreshQueued = new AtomicBoolean();
    // Current source discovery tick
    private int sourceDiscoveryTicks;
    // Active widget interaction pulse expiry
    private final Map<String, Long> widgetInteractionPulseExpiry = new LinkedHashMap<>();

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the ACC display
    public AccDisplayBlockEntity(BlockPos pos, BlockState state) {
        super(CTBlockEntities.ACC_DISPLAY.get(), pos, state);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static AccDisplayBlockEntity create(BlockPos pos, BlockState state){
        return state.getBlock() instanceof AccDisplaySlabBlock ? new AccDisplaySlabBlockEntity(pos, state) : new AccDisplayBlockEntity(pos, state);
    }

    @Override public void tickEmbedded(){ tickServer(level, worldPosition, getBlockState(), this); }
    @Override public void setChanged(){
        if(!com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.save(this)) super.setChanged();
    }
    @Override public void sendData(){
        if(!com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.save(this)) super.sendData();
    }

    // Invalidate cached panel dimensions after chunks and assembly transfers load
    @Override
    public void onLoad(){
        super.onLoad();
        com.rieno.gadgetsandgizmos.lib.view.ViewSceneStreams.register(this);
        initialize();
        requestClientSnapshot();
        displayTopologyChanged(level, worldPosition);
        com.rieno.gadgetsandgizmos.lib.view.ViewInteractionTargets.register(this, (entity, pose, range) -> {
            var display = (AccDisplayBlockEntity) entity;
            var hit = AccDisplayWidgetGeometry.pick(display, pose.position(), pose.forward(), range);
            if(hit == null) return null;
            return new com.rieno.gadgetsandgizmos.lib.view.ViewInteractionTargets.Target(
                    com.rieno.gadgetsandgizmos.lib.view.ViewReference.of(display),
                    pose.position().add(pose.forward().scale(hit.distance())),
                    display.getBlockState().getValue(AccDisplayBlock.FACING), hit.distance(), false);
        });
    }

    // Reconnect controllers after a display chunk becomes available
    @Override
    public void initialize(){
        super.initialize();
        if(level == null || level.isClientSide || AccDisplayControllerRegistry.isStopping(level)) return;
        AccDisplayControllerRegistry.markDisplayTargetsDirty(level);
        queueDisplayRefresh();
    }

    private void widgetInteractionPulse(String nodeId, String interactionId){
        if(level == null || level.isClientSide || nodeId == null || nodeId.isBlank() || interactionId == null || interactionId.isBlank()) return;
        AccDisplayBlockEntity root = networkRoot();
        if(root == null) root = this;
        root.widgetInteractionPulseExpiry.put(nodeId + ":" + interactionId, level.getGameTime() + 4L);
        root.rebuildAndPublishFrame();
    }

    private void putWidgetInteractionPulses(CompoundTag frame){
        if (level == null || frame == null) return;
        long now = level.getGameTime();
        widgetInteractionPulseExpiry.entrySet().removeIf(entry -> entry.getValue() < now);
        ListTag pulses = new ListTag();
        for (Map.Entry<String, Long> entry : widgetInteractionPulseExpiry.entrySet()){
            int split = entry.getKey().lastIndexOf(":");
            if (split <= 0 || split == entry.getKey().length() - 1) continue;
            CompoundTag pulse = new CompoundTag();
            pulse.putString("NodeId", entry.getKey().substring(0, split));
            pulse.putString("InteractionId", entry.getKey().substring(split + 1));
            pulse.putLong("ExpiresAt", entry.getValue());
            pulses.add(pulse);
        }
        if (!pulses.isEmpty()) frame.put("WidgetInteractionPulses", pulses);
    }

    // Rebuild and publish the frame
    private void rebuildAndPublishFrame() {
        if (level == null || level.isClientSide
                || AccDisplayControllerRegistry.isStopping(level) || !isNetworkRoot()) {
            return;
        }
        CompoundTag nextFrame = createDisplayFrame();
        putWidgetInteractionPulses(nextFrame);
        boolean graphFrame = "graph".equals(nextFrame.getString("State"));
        boolean graphChanged = graphFrame && (!"graph".equals(displayFrame.getString("State"))
                || nextFrame.getInt("GraphRevision") != displayFrame.getInt("GraphRevision"));
        if (graphChanged) {
            forceFullGraphSync = true;
        }
        boolean cachedValues = graphFrame && nextFrame.contains("ValuesRevision")
                && displayFrame.contains("ValuesRevision")
                && nextFrame.get("Graph") == displayFrame.get("Graph");
        boolean unchanged = cachedValues
                ? CompoundTagCopies.equalsExcept(nextFrame, displayFrame, Set.of("Graph", "Values"))
                : nextFrame.equals(displayFrame);
        if(!frameRefreshForced && unchanged) return;
        frameRefreshForced = false;
        displayFrame = nextFrame;
        sendData();
    }

    public boolean isWidgetInteractionPulsing(String nodeId, String interactionId){
        if(level == null || nodeId == null || interactionId == null) return false;
        ListTag pulses = displayFrame.getList("WidgetInteractionPulses", Tag.TAG_COMPOUND);
        long now = level.getGameTime();
        for (int idx = 0; idx < pulses.size(); idx ++){
            CompoundTag pulse = pulses.getCompound(idx);
            if(nodeId.equals(pulse.getString("NodeId")) && interactionId.equals(pulse.getString("InteractionId")) && now <= pulse.getLong("ExpiresAt")) return true;
        }
        return false;
    }

    public boolean isExecutionPulsing(String edgeKey){
        if(level == null || edgeKey == null || edgeKey.isBlank()) return false;
        CompoundTag pulses = displayFrame.getCompound("ExecutionPulses");
        if(!pulses.contains(edgeKey, Tag.TAG_LONG)) return false;
        return level.getGameTime() - pulses.getLong(edgeKey) <= 4L;
    }

    private String portableNodeId;
    private int portableWidth, portableHeight;

    // Build one selected graph output through the same frame and interaction paths as a placed display.
    private static AccDisplayBlockEntity portable(ControlComputer source, String nodeId, int width, int height){
        if(CTBlocks.ACC_DISPLAY == null || source.getLevel() == null) return null;
        var display = new AccDisplayBlockEntity(source.getBlockPos(), CTBlocks.ACC_DISPLAY.get().defaultBlockState());
        display.setLevel(source.getLevel()); display.controller = source;
        display.portableNodeId = nodeId; display.portableWidth = Math.clamp(width, 1, 1600); display.portableHeight = Math.clamp(height, 1, 1200);
        var runtime = display.endpointRuntime(source);
        var node = runtime.presentationNodes().stream().filter(candidate -> nodeId.equals(candidate.id()) && portableOutput(candidate)).findFirst().orElse(null);
        if(node == null) return null;
        var inputs = runtime.liveInputsView(); var outputs = runtime.liveOutputsView();
        CompoundTag values = new CompoundTag(); outputs.forEach((key, val) -> values.put(key, val.toTag())); inputs.forEach((key, val) -> values.put(key, val.toTag()));
        display.displayFrame = display.createControllerFrame(source, inputs, outputs, "acc_display_widget".equals(node.type()) ? null : node, values);
        display.displayFrame.putString(DisplayFrameEnvelope.PREVIEW_NODE_KEY, nodeId);
        if(!contentNodeVisible(node, inputs, outputs)) display.displayFrame = new CompoundTag();
        return display;
    }
    public static CompoundTag portableControl(ControlComputer source, String nodeId, double x, double y){
        var display = portable(source, nodeId, 320, 180); var result = new CompoundTag();
        if(display == null || !Double.isFinite(x) || !Double.isFinite(y) || x < 0 || x >= 1 || y < 0 || y >= 1) return result;
        var hit = display.surfaceWidgetAt(display.endpointRuntime(source).presentationNodes(), new ScreenPoint(x, y));
        if(hit == null) return result;
        var element = hit.element(); String type = element.getString("Type");
        if(!"text_input".equals(type) && !"dropdown".equals(type)) return result;
        result.putString("Label", element.getString("Text").isBlank() ? "Enter text" : element.getString("Text"));
        result.putString("Value", display.value(hit.node().id(), element.getString("ValuePort")).asString());
        if("dropdown".equals(type)) result.put("Options", AdvancedHudDropdown.popup(element, port -> display.value(hit.node().id(), port)).getList("DropdownEntries", Tag.TAG_COMPOUND));
        return result;
    }
    public static boolean portableText(ControlComputer source, ServerPlayer player, String nodeId, double x, double y, String text){
        var display = portable(source, nodeId, 320, 180);
        if(display == null || text == null || text.length() > 1024 || !Double.isFinite(x) || !Double.isFinite(y) || x < 0 || x >= 1 || y < 0 || y >= 1) return false;
        var hit = display.surfaceWidgetAt(display.endpointRuntime(source).presentationNodes(), new ScreenPoint(x, y));
        if(hit == null) return false;
        var element = hit.element(); String type = element.getString("Type");
        if("dropdown".equals(type)){
            if(DropdownOptions.find(AdvancedHudDropdown.options(element, port -> display.value(hit.node().id(), port)), text) == null) return false;
        }else if(!"text_input".equals(type)) return false;
        else if(text.length() > 64) text = text.substring(0, 64);
        return endpointInteraction(source, player, hit.node().id(), element.getString("InteractionId"), AdvancedGraphDocument.Value.string(text));
    }

    private static boolean portableOutput(AdvancedGraphDocument.Node node){
        return node != null && node.type().startsWith("acc_display_");
    }
    public static ListTag portableOutputs(ControlComputer source){
        var outputs = new ListTag();
        for(var raw : source.controlPresentationNodes()){
            var tag = (CompoundTag)raw;
            if(!tag.getString("Type").startsWith("acc_display_")) continue;
            var row = new CompoundTag(); row.putString("Id", tag.getString("Id"));
            String label = tag.getString("Label"); row.putString("Name", label.isBlank() ? AdvancedGraphCatalog.displayName(tag.getString("Type")) : label); outputs.add(row);
        }
        return outputs;
    }
    public static CompoundTag portableFrame(ControlComputer source, String nodeId, int width, int height){
        var display = portable(source, nodeId, width, height);
        return display == null ? new CompoundTag() : display.previewFrame();
    }
    public static boolean portableInput(ControlComputer source, ServerPlayer player, String nodeId, String action, double x, double y, int value){
        if(!Double.isFinite(x) || !Double.isFinite(y) || x < 0 || x >= 1 || y < 0 || y >= 1) return false;
        var display = portable(source, nodeId, 320, 180);
        if(display == null) return false;
        try{ new com.rieno.gadgetsandgizmos.lib.script.ScriptInput(action, x, y, value); }
        catch(IllegalArgumentException ignored){ return false; }
        return display.submitPreviewInput(player, action, x, y, value);
    }

    // Get the display frame
    public CompoundTag displayFrame() {
        return displayFrame;
    }

    // Let detached client previews reuse the display renderer without changing world block entities
    protected void applyPreviewFrame(CompoundTag frame){
        if(level != null && level.isClientSide) displayFrame = frame;
    }

    // Get the display mode
    public String displayMode() {
        AccDisplayBlockEntity root = networkRoot();
        return root == null ? shipInformationDisplayMode : root.shipInformationDisplayMode;
    }

    // Read the text setting from the same root used by linked sources
    public double linkedTextScale(){
        AccDisplayBlockEntity root = networkRoot();
        return root == null ? linkedTextScale : root.linkedTextScale;
    }

    // Update linked text without changing the selected source or its presentation mode
    public void setLinkedTextScale(ServerPlayer player, double scale){
        if(level == null || level.isClientSide || player == null) return;
        AccDisplayBlockEntity root = networkRoot();
        if(root == null) root = this;
        if(!root.playerIsNear(player)) return;
        root.linkedTextScale = DisplayTextScale.normalize(scale);
        root.copyDisplayModeToNetwork(root.shipInformationDisplayMode,
                root.shipInformationModeConfigured, root.configuredDisplayMode);
        root.rebuildAndPublishFrame();
    }

    // Set the display mode
    public void setDisplayMode(String mode) {
        if (level == null || level.isClientSide) {
            return;
        }
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) {
            root = this;
        }
        String normalized = normalizeDisplayMode(mode);
        root.shipInformationDisplayMode = normalized;
        root.shipInformationModeConfigured = true;
        root.configuredDisplayMode = "ship_information";
        root.activeSourceId = "";
        root.forceFullGraphSync = true;
        root.frameRefreshForced = true;
        root.setChanged();
        root.copyDisplayModeToNetwork(normalized, true, "ship_information");
        root.rebuildAndPublishFrame();
    }

    // Request the display presentation
    public void requestDisplayPresentation(String mode) {
        if (level == null || level.isClientSide) return;
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) root = this;
        String sourceMode = normalizeDisplaySourceMode(mode);
        if (!"ship_information".equals(sourceMode)) return;
        if(sourceMode.equals(root.configuredDisplayMode)) return;
        root.configuredDisplayMode = sourceMode;
        root.activeSourceId = "";
        root.forceFullGraphSync = true;
        root.frameRefreshForced = true;
        root.setChanged();
        root.copyDisplayModeToNetwork(root.shipInformationDisplayMode,
                root.shipInformationModeConfigured, sourceMode);
        root.rebuildAndPublishFrame();
    }

    // Set the display mode
    public void setDisplayMode(ServerPlayer player, String mode) {
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) {
            root = this;
        }
        if (player != null && root.playerIsNear(player)) {
            root.setDisplayMode(mode);
        }
    }

    // Copy the display mode to network
    private void copyDisplayModeToNetwork(String mode, boolean configured,
                                          String sourceMode) {
        refreshNetworkGeometry();
        for (int y = 0; y < cachedNetworkHeight; y++) {
            for (int x = 0; x < cachedNetworkWidth; x++) {
                BlockPos pos = worldPosition.below(y).relative(screenRight(), x);
                LevelChunk chunk = loadedChunk(pos);
                BlockEntity blockEntity = chunk == null ? null : loadedDisplay(pos);
                if (blockEntity instanceof AccDisplayBlockEntity display) {
                    display.shipInformationDisplayMode = mode;
                    display.shipInformationModeConfigured = configured;
                    display.configuredDisplayMode = normalizeDisplaySourceMode(sourceMode);
                    display.linkedTextScale = linkedTextScale;
                    display.activeSourceId = activeSourceId;
                    display.setChanged();
                    display.sendData();
                }
            }
        }
    }

    // Normalize the display mode
    public static String normalizeDisplayMode(String mode) {
        return ShipInformationDisplayModes.normalize(mode);
    }

    // Normalize the display source mode
    public static String normalizeDisplaySourceMode(String mode) {
        String normalized = mode == null ? "" : mode.strip().toLowerCase(java.util.Locale.ROOT);
        return DISPLAY_MODES.contains(normalized) ? normalized : DISPLAY_MODE_AUTO;
    }

    // Request the display refresh
    public void requestDisplayRefresh() {
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) root = this;
        root.rebuildAndPublishFrame();
    }

    // Queue the display refresh
    public void queueDisplayRefresh() {
        if (level == null || level.isClientSide || level.getServer() == null
                || AccDisplayControllerRegistry.isStopping(level)) {
            return;
        }
        displayRefreshQueued.set(true);
    }

    // Update the server
     public static void tickServer(Level level, BlockPos pos, BlockState state,
                                  AccDisplayBlockEntity display) {
        if(AccDisplayControllerRegistry.isStopping(level)) return;
        com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.tick(display);
        if(++display.sourceDiscoveryTicks >= SOURCE_DISCOVERY_TICKS){
            display.sourceDiscoveryTicks = 0;
            if(display.isNetworkRoot()) display.queueDisplayRefresh();

        }
        if(display.displayRefreshQueued.getAndSet(false)) display.requestDisplayRefresh();
        if(display.topologyRefreshQueued.getAndSet(false)) display.notifyAdjacentAdvDataLinks();
    }


    // Decode foreign controller snapshots once while preserving independent change readers
    private final com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<AdvancedGraphDocument> endpointGraphCache =
            new com.rieno.gadgetsandgizmos.lib.util.RevisionSnapshotCache<>();
    private ControlComputer endpointOwner;
    private com.rieno.gadgetsandgizmos.lib.control.ControlRuntimeView<AdvancedGraphDocument.Node, AdvancedGraphDocument.Value> endpointView;

    private AdvancedGraphDocument endpointGraph(ControlComputer sender){
        if(sender instanceof AdvancedContraptionControllerBlockEntity local) return local.activeGraphView();
        CompoundTag tag = sender.controlGraph();
        return endpointGraphCache.get(tag, sender.getActiveGraphRevision(), () -> AdvancedGraphDocument.fromTag(tag));
    }
    private com.rieno.gadgetsandgizmos.lib.control.ControlRuntimeView<AdvancedGraphDocument.Node, AdvancedGraphDocument.Value> endpointRuntime(ControlComputer sender){
        if(endpointOwner != sender){
            endpointOwner = sender;
            endpointView = new com.rieno.gadgetsandgizmos.lib.control.ControlRuntimeView<>(sender, tag ->
                    new AdvancedGraphDocument.Node(tag.getString("Id"), tag.getString("Type"), tag.getString("Label"),
                            tag.getDouble("X"), tag.getDouble("Y"), tag.getCompound("Data")), AdvancedGraphDocument.Value::fromTag);
        }
        return endpointView;
    }
    private static AdvancedGraphDocument.Value endpointShipValue(ControlComputer sender, String port){
        return AdvancedGraphDocument.Value.fromTag(sender.controlShipValue(port));
    }
    private static boolean endpointInteraction(ControlComputer sender, ServerPlayer player, String nodeId,
            String interactionId, AdvancedGraphDocument.Value val){
        return sender.controlInteraction(player, nodeId, interactionId, val.toTag());
    }

    // Preserve callers compiled against the consumer's original display methods
    public void receiveControllerUpdate(AdvancedContraptionControllerBlockEntity sender,
            Map<String, AdvancedGraphDocument.Value> inputs, Map<String, AdvancedGraphDocument.Value> outputs){
        receiveControllerUpdate((ControlComputer)sender, inputs, outputs);
    }
    public void receiveControllerChanges(AdvancedContraptionControllerBlockEntity sender){ receiveControllerChanges((ControlComputer)sender); }
    public void releaseController(AdvancedContraptionControllerBlockEntity sender){ releaseController((ControlComputer)sender); }
    void invalidateControllerGraph(AdvancedContraptionControllerBlockEntity sender){ invalidateControllerGraph((ControlComputer)sender); }

    // Receive the controller update
    public void receiveControllerUpdate(
            ControlComputer sender,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs
    ) {
        if (level == null || level.isClientSide || sender == null || sender.isRemoved()) {
            return;
        }
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) root = this;
        Map<String, AdvancedGraphDocument.Value> safeInputs = inputs == null ? Map.of() : inputs;
        Map<String, AdvancedGraphDocument.Value> safeOutputs = outputs == null ? Map.of() : outputs;
        Set<String> changedKeys = new java.util.HashSet<>(root.cachedControllerValues.getAllKeys());
        changedKeys.addAll(safeInputs.keySet());
        changedKeys.addAll(safeOutputs.keySet());
        root.updateCachedControllerValues(changedKeys, safeInputs, safeOutputs);
        root.controllerShowsGraph = true;
        ListTag next = root.createControllerSources(sender,
                safeInputs, safeOutputs);
        root.projectedControllerGraph = null;
        boolean controllerChanged = root.controller != sender;
        boolean graphChanged = controllerChanged
                || sourceGraphRevision(next) != sourceGraphRevision(root.controllerSources);
        if (!controllerChanged && next.equals(root.controllerSources)) {
            return;
        }
        root.controller = sender;
        root.controllerSources = next;
        root.forceFullGraphSync |= controllerChanged || graphChanged;
        root.rebuildAndPublishFrame();
    }

    // Update cached widget values from the controller's independent change journals
    public void receiveControllerChanges(ControlComputer sender){
        if(level == null || level.isClientSide || sender == null || sender.isRemoved()) return;
        AccDisplayBlockEntity root = networkRoot();
        if(root == null) root = this;
        root.applyControllerChanges(sender);
    }

    // Rebuild sources only when their selected values, topology, or telemetry changes
    private void applyControllerChanges(ControlComputer sender){
        // ------------------------------------COMPILE VALUE INTEREST------------------------------------
        var graph = endpointGraph(sender);
        var runtime = endpointRuntime(sender);
        boolean structureChanged = controller != sender || projectedControllerGraph != graph
                || projectedControllerRevision != graph.revision();
        if(structureChanged){
            Set<String> nodeIds = new java.util.HashSet<>();
            controllerShowsGraph = false;
            controllerSourcesNeedPolling = false;
            for(var node : runtime.presentationNodes()){
                if(node.type().startsWith("acc_display_") || "acc_hologram_widget".equals(node.type())
                        || "advanced_hud_element".equals(node.type())) nodeIds.add(node.id());
                if("acc_display_graph".equals(node.type()) || "acc_display_plotter".equals(node.type())){
                    controllerShowsGraph = true;
                }
                if(node.type().startsWith("acc_display_") && !isDisplayWidgetNode(node)
                        && !"acc_display_graph".equals(node.type()) && !"acc_display_plotter".equals(node.type())){
                    controllerSourcesNeedPolling = true;
                }
            }
            java.util.function.Predicate<String> selection = controllerShowsGraph ? key -> true
                    : new com.rieno.gadgetsandgizmos.lib.graph.GraphValueSelection(nodeIds);
            controllerInputs = new com.rieno.gadgetsandgizmos.lib.util.ValueProjection<>(selection);
            controllerOutputs = new com.rieno.gadgetsandgizmos.lib.util.ValueProjection<>(selection);
            projectedControllerGraph = graph;
            projectedControllerRevision = graph.revision();
            cachedControllerValues = new CompoundTag();
            controllerValueChanges.reset();
        }
        // ------------------------------------ENCODE CHANGED PORTS------------------------------------
        var inputs = controllerInputs.update(sender, runtime.inputChangesSince(controllerInputs.revision()),
                runtime.liveInputsView());
        var outputs = controllerOutputs.update(sender, runtime.outputChangesSince(controllerOutputs.revision()),
                runtime.liveOutputsView());
        Set<String> keys = new java.util.HashSet<>(inputs.values().keySet());
        keys.addAll(inputs.removed());
        keys.addAll(outputs.values().keySet());
        keys.addAll(outputs.removed());
        if(inputs.full() || outputs.full()){
            keys.addAll(cachedControllerValues.getAllKeys());
            keys.addAll(controllerInputs.values().keySet());
            keys.addAll(controllerOutputs.values().keySet());
        }
        long prevRevision = controllerValueChanges.revision();
        updateCachedControllerValues(keys, controllerInputs.values(), controllerOutputs.values());
        // ------------------------------------PUBLISH CHANGED SOURCES------------------------------------
        ControllerFrameState next = new ControllerFrameState(sender.displaysShipInitializationProgress(),
                sender.getShipInitializationProgressPercent(), sender.getShipInitializationProgressStatus(),
                sender.getBlockPos(), SimulatedHelper.getContainingSubLevelId(sender.controlBlockEntity()),
                controllerShowsGraph ? runtime.liveValueRevision() : 0L);
        if(!structureChanged && prevRevision == controllerValueChanges.revision()
                && next.equals(controllerFrameState) && !controllerSourcesNeedPolling) return;
        controllerFrameState = next;
        controller = sender;
        controllerSources = createControllerSources(sender, controllerInputs.values(), controllerOutputs.values());
        forceFullGraphSync |= structureChanged;
        rebuildAndPublishFrame();
    }

    // Encode changed addon values while retaining output precedence and explicit removals
    private void updateCachedControllerValues(Set<String> keys, Map<String, AdvancedGraphDocument.Value> inputs,
                                              Map<String, AdvancedGraphDocument.Value> outputs){
        for(String key : keys){
            var val = outputs.get(key);
            if(val == null) val = inputs.get(key);
            CompoundTag encoded = val == null ? null : val.toTag();
            if(Objects.equals(cachedControllerValues.get(key), encoded)) continue;
            if(encoded == null) cachedControllerValues.remove(key);
            else cachedControllerValues.put(key, encoded);
            controllerValueChanges.record(key);
        }
    }

    // Track metadata that can change without modifying graph ports
    private record ControllerFrameState(boolean initializing, int percent, String status,
                                        BlockPos pos, UUID subLevelId, long pulseRevision){}

    // Keep the next controller update complete even when a document reuses its saved revision
    public void invalidateControllerGraph(ControlComputer sender){
        AccDisplayBlockEntity root = networkRoot();
        if(root == null) root = this;
        if(root.controller != sender) return;
        root.controllerGraphCache.invalidate();
        root.projectedControllerGraph = null;
        root.forceFullGraphSync = true;
    }

    // Release the controller
    public void releaseController(ControlComputer sender) {
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) root = this;
        if (root.controller != sender) {
            return;
        }
        root.controller = null;
        root.endpointOwner = null;
        root.endpointView = null;
        root.endpointGraphCache.invalidate();
        root.projectedControllerGraph = null;
        root.controllerInputs = null;
        root.controllerOutputs = null;
        root.cachedControllerValues = new CompoundTag();
        root.controllerValueChanges.reset();
        root.controllerSources = new ListTag();
        root.forceFullGraphSync = true;
        root.rebuildAndPublishFrame();
    }

    // Accept the ship initialization progress
    public void acceptShipInitializationProgress(
            boolean visible, int percent, String status
    ) {
        if (level == null || level.isClientSide) {
            return;
        }
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) {
            root = this;
        }
        if (visible) {
            if (root.scmInitializationFrame.isEmpty()) {
                root.sourceBeforeScmInitialization = root.activeSourceId;
            }
            CompoundTag frame = new CompoundTag();
            frame.putString("State", "initializing");
            frame.putInt("Percent", Mth.clamp(percent, 0, 100));
            frame.putString("Status", status == null ? "" : status);
            root.scmInitializationFrame = frame;
            root.activeSourceId = "scm_initialization";
        } else {
            root.scmInitializationFrame = new CompoundTag();
            if ("scm_initialization".equals(root.activeSourceId)) {
                root.activeSourceId = root.sourceBeforeScmInitialization;
            }
            root.sourceBeforeScmInitialization = "";
        }
        root.requestDisplayRefresh();
    }

    // Accept the mapped ship information
    public void acceptMappedShipInformation(
            RailwayNavigatorGraphCompat.ShipDisplayData telemetry
    ) {
        if (level == null || level.isClientSide || telemetry == null) {
            return;
        }
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) {
            root = this;
        }
        CompoundTag frame = new CompoundTag();
        frame.putString("State", "crn");
        frame.putString("Mode", "passenger_information/detailed_with_schedule");
        frame.put("CrnData", RailwayNavigatorGraphCompat.shipDisplayFrame(telemetry));
        if (frame.equals(root.mappedShipInformationFrame)) {
            return;
        }
        root.mappedShipInformationFrame = frame;
        root.requestDisplayRefresh();
    }

    // Clear the mapped ship information
    public void clearMappedShipInformation() {
        if (level == null || level.isClientSide) {
            return;
        }
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) {
            root = this;
        }
        if (root.mappedShipInformationFrame.isEmpty()) {
            return;
        }
        root.mappedShipInformationFrame = new CompoundTag();
        root.requestDisplayRefresh();
    }

    // Get the graph
    public AdvancedGraphDocument graph() {
        if(!displayFrame.contains("Graph", Tag.TAG_COMPOUND)){
            if(parsedGraphTag != null){
                parsedGraphTag = null;
                parsedDisplayGraph = new AdvancedGraphDocument();
            }
            return parsedDisplayGraph;
        }
        CompoundTag graphTag = displayFrame.getCompound("Graph");
        if (graphTag != parsedGraphTag) {
            parsedGraphTag = graphTag;
            parsedDisplayGraph = AdvancedGraphDocument.fromTag(graphTag);
        }
        return parsedDisplayGraph;
    }

    // Read widget definitions without constructing an executable graph document
    public List<AdvancedGraphDocument.Node> widgetNodes(){
        if(!displayFrame.contains("Widgets", Tag.TAG_COMPOUND))
            return "widgets".equals(displayFrame.getString("Mode")) ? List.of() : graph().nodes();
        CompoundTag layout = displayFrame.getCompound("Widgets");
        return widgetNodesCache.get(layout, 0, () -> com.rieno.gadgetsandgizmos.lib.display.PresentationLayout.read(layout).stream()
                .map(elm -> new AdvancedGraphDocument.Node(elm.id(), elm.type(), elm.label(), 0, 0, elm.data())).toList());
    }

    // Get the value
    public AdvancedGraphDocument.Value value(String nodeId, String port) {
        CompoundTag values = displayFrame.getCompound("Values");
        CompoundTag val = values.getCompound(nodeId + ":" + port);
        AdvancedGraphDocument.Node node = null;
        if (val.isEmpty()) {
            node = widgetNodes().stream()
                    .filter(candidate -> candidate.id().equals(nodeId)).findFirst().orElse(null);
            if (node != null) {
                val = node.data().getCompound("Defaults").getCompound(port);
            }
        }
        if (val.isEmpty()) {
            if (node != null && "visible".equals(port)
                    && (node.type().startsWith("acc_display_")
                    || "acc_hologram_widget".equals(node.type())
                    || "advanced_hud_element".equals(node.type()))) {
                return AdvancedGraphDocument.Value.bool(true);
            }
            return AdvancedGraphDocument.Value.number(0.0D);
        }
        return new AdvancedGraphDocument.Value(
                val.getString("Type"), val.getCompound("Payload"));
    }

    // Accept the display link text
    public void acceptDisplayLinkText(int line, List<MutableComponent> text) {
        if (level == null || level.isClientSide) {
            return;
        }
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) {
            root = this;
        }
        int firstLine = Math.max(0, line);
        int required = firstLine + (text == null ? 0 : text.size());
        while (root.displayLinkLines.size() < required) {
            root.displayLinkLines.add("");
        }
        if (text != null) {
            for (int idx = 0; idx < text.size(); idx++) {
                root.displayLinkLines.set(firstLine + idx, text.get(idx).getString());
            }
        }
        root.rebuildAndPublishFrame();
    }

    // Accept the advanced data link frame
    public void acceptAdvancedDataLinkFrame(BlockPos linkPos, CompoundTag frame) {
        if (level == null || level.isClientSide || linkPos == null || frame == null) {
            return;
        }
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) root = this;
        CompoundTag next = frame.copy();
        CompoundTag prev = root.advancedDataLinkFrames.get(linkPos);
        if (next.equals(prev)) {
            return;
        }
        root.advancedDataLinkFrames.put(linkPos.immutable(), next);
        root.rebuildAndPublishFrame();
    }

    // Clear the advanced data link frame
    public void clearAdvancedDataLinkFrame(BlockPos linkPos) {
        if (linkPos == null) {
            return;
        }
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) root = this;
        if (root.advancedDataLinkFrames.remove(linkPos) != null) {
            root.rebuildAndPublishFrame();
        }
    }

    // Check if this is a network root
    public boolean isNetworkRoot() {
        if (!(getBlockState().getBlock() instanceof AccDisplayBlock)) {
            return false;
        }
        return !matchesDisplay(worldPosition.above())
                && !matchesDisplay(worldPosition.relative(screenLeft()));
    }

    // Get the network width
    public int networkWidth() {
        AccDisplayBlockEntity root = networkRoot();
        if (root != null && root != this) {
            return root.networkWidth();
        }
        refreshNetworkGeometry();
        return cachedNetworkWidth;
    }

    // Get the network height
    public int networkHeight() {
        AccDisplayBlockEntity root = networkRoot();
        if (root != null && root != this) {
            return root.networkHeight();
        }
        refreshNetworkGeometry();
        return cachedNetworkHeight;
    }

    // Get every panel in this display surface
    @Override
    public List<BlockPos> outlineBlocks() {
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) return List.of(worldPosition);
        if (root.level != null && root.level.isClientSide) root.networkGeometryDirty = true;
        List<BlockPos> blocks = new ArrayList<>();
        for (int y = 0; y < root.networkHeight(); y++) {
            for (int x = 0; x < root.networkWidth(); x++) {
                blocks.add(root.worldPosition.below(y).relative(root.screenRight(), x));
            }
        }
        return blocks;
    }

    // Refresh the network geometry
    private void refreshNetworkGeometry() {
        long tick = level == null ? Long.MIN_VALUE : level.getGameTime();
        // Client block and block-entity packets can arrive after the last topology notification
        if(!networkGeometryDirty && (level == null || !level.isClientSide || cachedNetworkGeometryTick == tick)) return;
        cachedNetworkGeometryTick = tick;
        int width = 1;
        while (width < 32 && matchesDisplay(worldPosition.relative(screenRight(), width))) {
            width++;
        }
        int height = 1;
        while (height < 32) {
            BlockPos row = worldPosition.below(height);
            boolean complete = true;
            for (int x = 0; x < width; x++) {
                if (!matchesDisplay(row.relative(screenRight(), x))) {
                    complete = false;
                    break;
                }
            }
            if (!complete) {
                break;
            }
            height++;
        }
        cachedNetworkWidth = width;
        cachedNetworkHeight = height;
        networkGeometryDirty = false;
    }

    // Handle a display topology change
    public static void displayTopologyChanged(Level level, BlockPos changedPos) {
        if (level == null || changedPos == null) {
            return;
        }
        java.util.Set<AccDisplayBlockEntity> roots =
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Direction dir : Direction.values()) {
            collectAffectedRoot(loadedDisplayHost(level, changedPos.relative(dir)), roots);
        }
        collectAffectedRoot(loadedDisplayHost(level, changedPos), roots);
        for (AccDisplayBlockEntity root : roots) {
            root.networkGeometryDirty = true;
            if(level.isClientSide) continue;
            root.queueDisplayRefresh();
            root.topologyRefreshQueued.set(true);
        }
        if(!level.isClientSide) AccDisplayControllerRegistry.markDisplayTargetsDirty(level);
    }

    // Inspect only installed block entities while placement and removal are changing the host
    private static @Nullable BlockEntity loadedDisplayHost(Level level, BlockPos pos){
        return com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.loadedBlockEntity(level,
                com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.containingId(level, pos), pos);
    }

    private @Nullable AccDisplayBlockEntity loadedDisplay(BlockPos pos){
        return com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.find(
                loadedDisplayHost(level, pos), AccDisplayBlockEntity.class);
    }

    // Collect the affected root
    private static void collectAffectedRoot(
            @Nullable BlockEntity candidate, java.util.Set<AccDisplayBlockEntity> roots) {
        var display = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.find(candidate, AccDisplayBlockEntity.class);
        if (display == null) {
            return;
        }
        display.networkGeometryDirty = true;
        AccDisplayBlockEntity root = display.networkRoot();
        roots.add(root == null ? display : root);
    }

    // Notify the adjacent adv data links
    private void notifyAdjacentAdvDataLinks() {
        if (level == null) {
            return;
        }
        refreshNetworkGeometry();
        for (int y = 0; y < cachedNetworkHeight; y++) {
            for (int x = 0; x < cachedNetworkWidth; x++) {
                BlockPos displayPos = worldPosition.below(y).relative(screenRight(), x);
                for (Direction dir : Direction.values()) {
                    BlockEntity candidate = loadedDisplayHost(level, displayPos.relative(dir));
// Consumer integration: display_AccDisplayBlockEntity_1
                    if (candidate instanceof GyroscopeLinkBlockEntity link) {
                        link.refreshDisplayRelayTarget();
                    }
// End consumer integration: display_AccDisplayBlockEntity_1
                }
            }
        }
    }

    // Get the screen right
    public net.minecraft.core.Direction screenRight() {
        return getBlockState().getValue(AccDisplayBlock.FACING).getCounterClockWise();
    }

    // Get the network root
    public @Nullable AccDisplayBlockEntity networkRoot() {
        if(portableNodeId != null) return this;
        if (level == null || !(getBlockState().getBlock() instanceof AccDisplayBlock)) {
            return null;
        }
        BlockPos root = worldPosition;
        for (int distance = 0; distance < 31 && matchesDisplay(root.above()); distance++) {
            root = root.above();
        }
        for (int distance = 0; distance < 31
                && matchesDisplay(root.relative(screenLeft())); distance++) {
            root = root.relative(screenLeft());
        }
        LevelChunk chunk = loadedChunk(root);
        BlockEntity blockEntity = chunk == null ? null : loadedDisplay(root);
        return blockEntity instanceof AccDisplayBlockEntity display ? display : null;
    }

    // Allow terminal displays to change sources without forwarding a second terminal click
    public boolean selectDisplaySource(Player player, BlockHitResult hit){
        if(!(player instanceof ServerPlayer serverPlayer) || level == null) return false;
        AccDisplayBlockEntity root = networkRoot();
        return root != null && root.playerIsNear(serverPlayer)
                && root.selectSource(root.screenPoint(this, hit));
    }

    // Handle the ACC display
    public boolean interact(Player player, BlockHitResult hit, int mouseButton) {
        return interact(player, hit, mouseButton, false);
    }
    private boolean interact(Player player, BlockHitResult hit, int mouseButton, boolean sliderOnly){
        // ------------------------------------INTERACTION CHECKS------------------------------------
        if (!(player instanceof ServerPlayer serverPlayer) || level == null) {
            return false;
        }
        AccDisplayBlockEntity root = networkRoot();
        if (root == null || !root.playerIsNear(serverPlayer)) {
            return false;
        }
        ScreenPoint point = root.screenPoint(this, hit);
        return root.interactSurface(serverPlayer, point, mouseButton, sliderOnly);
    }

    // Share source selection and widget hit testing with the inspector surface
    private boolean interactSurface(ServerPlayer serverPlayer, ScreenPoint point, int mouseButton, boolean sliderOnly){
        AccDisplayBlockEntity root = this;
        if(sliderOnly && (!"graph".equals(root.displayFrame.getString("State"))
                || !"widgets".equals(root.displayFrame.getString("Mode")))) return false;
        if (!sliderOnly && root.selectSource(point)) {
            return true;
        }
        point = root.contentPoint(point);
        if (point.x() < 0.0D || point.y() < 0.0D) return false;
        // ------------------------------------DISPLAY SOURCES------------------------------------
        String src = root.displayFrame.getString("ActiveSource");
        if ("adapter".equals(src) || "adapter:ship_information".equals(src)) {
            BlockEntity adapter = root.adjacentAdapter();
// Consumer integration: display_AccDisplayBlockEntity_2
            return adapter instanceof UniversalDisplayAdapterBlockEntity displayAdapter
                    && displayAdapter.interact(point.x(), point.y(), mouseButton);
// End consumer integration: display_AccDisplayBlockEntity_2
        }
        if ("external_source".equals(src)) {
            BlockEntity external = root.adjacentExternalSource();
            AccDisplaySource displaySource = AccDisplaySourceRegistry.source(external);
            return displaySource != null && displaySource.interact(external, point.x(), point.y(), mouseButton);
        }
        if (src.startsWith("advanced_data_link:")) {
            BlockPos linkPos;
            try {
                String encodedPosition = src.substring("advanced_data_link:".length());
                int presentationSuffix = encodedPosition.indexOf(":ship_information");
                if (presentationSuffix >= 0) {
                    encodedPosition = encodedPosition.substring(0, presentationSuffix);
                }
                linkPos = BlockPos.of(Long.parseLong(encodedPosition));
            } catch (NumberFormatException ignored) {
                return false;
            }
            BlockEntity link = level.getBlockEntity(linkPos);
// Consumer integration: display_AccDisplayBlockEntity_interaction
            return link instanceof GyroscopeLinkBlockEntity dataLink
                    && dataLink.interactLinkedDisplay(point.x(), point.y(), mouseButton);
// End consumer integration: display_AccDisplayBlockEntity_interaction
        }
        if ("display_link".equals(src)) {
            return false;
        }
        if ("computer_craft".equals(src)) {
            return root.interactComputerCraft(point.x(), point.y());
        }
        // -----------------------------------------------------GRAPH TARGETS-----------------------------------------------------
        ControlComputer activeController = root.boundController();
        if (activeController == null || activeController.displaysShipInitializationProgress()) {
            return false;
        }
        AdvancedGraphDocument graph = endpointGraph(activeController);
        var nodes = portableNodeId == null ? graph.nodes() : endpointRuntime(activeController).presentationNodes();
        String contentNodeId = root.displayFrame.getString("ContentNode");
        AdvancedGraphDocument.Node contentNode = contentNodeId.isBlank() ? null
                : nodes.stream()
                .filter(node -> node.id().equals(contentNodeId))
                .findFirst().orElse(null);
        if (contentNode != null && "acc_display_external".equals(contentNode.type())) {
            return root.interactExternal(contentNode, point, mouseButton);
        }
        if (contentNode != null && ("acc_display_graph".equals(contentNode.type())
                || "acc_display_camera_source".equals(contentNode.type())
                || "acc_display_plotter".equals(contentNode.type())
                || isShippingInformationNode(contentNode)
                || ("acc_display_compute_temperature".equals(contentNode.type()) || "acc_display_scm_information".equals(contentNode.type())))) {
            return false;
        }
        var widget = root.surfaceWidgetAt(nodes, point);
        if(widget == null || sliderOnly && !"slider".equals(widget.element().getString("Type"))) return false;
        return root.runInteraction(activeController, serverPlayer, widget.node(), widget.element(), widget.fraction());
    }

    // Share the exact surface hit test with camera pointer capture
    public boolean isSurfaceSlider(BlockHitResult hit){
        var root = networkRoot();
        if(root == null || !"widgets".equals(root.displayFrame.getString("Mode"))) return false;
        var clicked = AccDisplayBlock.findDisplay(level, hit.getBlockPos());
        if(!(clicked instanceof AccDisplayBlockEntity display) || display.networkRoot() != root) return false;
        var point = root.contentPoint(root.screenPoint(display, hit));
        var widget = root.surfaceWidgetAt(root.widgetNodes(), point);
        return widget != null && "slider".equals(widget.element().getString("Type"));
    }

    // Share the rendered element coordinates with client-side camera controls
    public @Nullable AccDisplayWidgetGeometry.Hit widgetAt(double x, double y){
        return surfaceWidgetAt(widgetNodes(), new ScreenPoint(x, y));
    }

    public @Nullable com.rieno.gadgetsandgizmos.lib.view.ViewReference widgetCamera(String nodeId, String interactionId){
        return com.rieno.gadgetsandgizmos.lib.view.ViewReference.fromTag(
                displayFrame().getCompound("WidgetCameras").getCompound(nodeId + ":" + interactionId));
    }

    private @Nullable AccDisplayWidgetGeometry.Hit surfaceWidgetAt(List<AdvancedGraphDocument.Node> nodes, ScreenPoint point){
        if(point.x() < 0 || point.y() < 0) return null;
        int surfaceWidth = this.surfacePixelWidth();
        int surfaceHeight = this.displayFrame.getList("Sources", Tag.TAG_COMPOUND).size() > 1
                ? Math.max(1, this.surfacePixelHeight() - TASKBAR_PIXELS)
                : this.surfacePixelHeight();
        double pointerX = point.x() * surfaceWidth;
        double pointerY = point.y() * surfaceHeight;
        for (int nodeIndex = nodes.size() - 1; nodeIndex >= 0; nodeIndex--) {
            AdvancedGraphDocument.Node node = nodes.get(nodeIndex);
            if("acc_hologram_widget".equals(node.type())) continue;
            if (!(isDisplayWidgetNode(node)
                    || "advanced_hud_element".equals(node.type()))
                    || !this.value(node.id(), "visible").asBoolean()
                    || !this.targetsThisDisplay(node)) {
                continue;
            }
            int canvasWidth = WidgetCanvasProjection.canvasWidth(node.data());
            int canvasHeight = WidgetCanvasProjection.canvasHeight(node.data());
            double scaleX = surfaceWidth / (double) canvasWidth;
            double scaleY = surfaceHeight / (double) canvasHeight;
            ListTag elements = node.data().getList(AdvancedHudInteractions.ELEMENTS, Tag.TAG_COMPOUND);
            for (int idx = elements.size() - 1; idx >= 0; idx--) {
                CompoundTag elm = AdvancedHudElementBinding.resolvedCopy(
                        elements.getCompound(idx), port -> this.value(node.id(), port));
                var element = WidgetElementLayout.resolve(elm, canvasWidth, canvasHeight, "acc_display_widget".equals(node.type()));
                var bounds = element.bounds();
                DisplayWidgetProjection.Point widgetPoint = element.unproject(pointerX / scaleX, pointerY / scaleY);
                if (!AdvancedHudInteractions.isInteractiveType(elm.getString("Type"))
                        || elm.contains("Visible", Tag.TAG_BYTE) && !elm.getBoolean("Visible")
                        || !widgetPoint.isInside(bounds)) {
                    continue;
                }
                return new AccDisplayWidgetGeometry.Hit(node, elm, 0,
                        widgetPoint.horizontalFraction(bounds), widgetPoint.verticalFraction(bounds));
            }
        }
        return null;
    }

    // Handle ComputerCraft display interaction
    private boolean interactComputerCraft(double x, double y) {
        return invokeDirectComputerCraftInput("click", x, y, 0);
    }

    // Run the direct ComputerCraft input
    private boolean invokeDirectComputerCraftInput(String action, double x, double y, int val) {
        if(!net.neoforged.fml.ModList.get().isLoaded("computercraft")) return com.rieno.gadgetsandgizmos.content.advanced.AccLuaHost.terminalInput(this, action, x, y, val);
        try {
            Class<?> peripheral = Class.forName(
                    "com.rieno.gadgetsandgizmos.compat.computercraft.AccDisplayPeripheral");
            Object handled = peripheral.getMethod("input", AccDisplayBlockEntity.class,
                            String.class, double.class, double.class, int.class)
                    .invoke(null, this, action, x, y, val);
            return handled instanceof Boolean res && res;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    // Check if this is a computer craft display source
    public boolean isComputerCraftDisplaySource() {
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) root = this;
        CompoundTag frame = root.displayFrame;
        if (!"external".equals(frame.getString("State"))) return false;
        CompoundTag external = frame.getCompound("External");
        return "terminal".equals(external.getString("Format"))
                && ("CC:Tweaked".equalsIgnoreCase(external.getString("Source")) || "ACC Lua".equals(external.getString("Source")));
    }

    // Resolve the camera selected by the current display tab
    public @Nullable com.rieno.gadgetsandgizmos.lib.view.ViewReference displayedCamera(){
        CompoundTag frame = displayFrame();
        CompoundTag source = "external".equals(frame.getString("State"))
                ? frame.getCompound("External") : frame.getCompound("ExternalPayload");
        if(!"camera".equals(source.getString("Format"))) return null;
        return com.rieno.gadgetsandgizmos.lib.view.ViewReference.fromTag(source.getCompound("ViewSource"));
    }
    // Authorize camera controls against the display's live source and nearby player
    public boolean submitCameraControls(ServerPlayer player,
            com.rieno.gadgetsandgizmos.lib.view.ViewReference ref,
            com.rieno.gadgetsandgizmos.lib.view.ViewControlInput input){
        return canControlCamera(player, ref)
                && com.rieno.gadgetsandgizmos.lib.view.ViewControlSessions.apply(player, ref, input);
    }
    // Transfer the selected feed to first-person control after the same display and source checks
    public boolean takeCameraControl(ServerPlayer player, com.rieno.gadgetsandgizmos.lib.view.ViewReference ref){
        return canControlCamera(player, ref)
                && com.rieno.gadgetsandgizmos.lib.view.RemoteViewSessions.open(player, ref);
    }
    // Attribute a remote block use to the player operating this selected display feed
    public boolean interactCameraHit(ServerPlayer player, com.rieno.gadgetsandgizmos.lib.view.ViewReference ref){
        return canControlCamera(player, ref)
                && com.rieno.gadgetsandgizmos.lib.view.ViewBlockInteractions.interact(player, ref);
    }
    @Override public boolean canStreamView(ServerPlayer player, com.rieno.gadgetsandgizmos.lib.view.ViewReference ref){
        return !isRemoved() && level != null && !level.isClientSide && canControlCamera(player, ref);
    }
    @Override public boolean hasDimensionalViewAccess(ServerPlayer player, com.rieno.gadgetsandgizmos.lib.view.ViewReference ref){
        var root = networkRoot();
        return root != null && root.boundController() instanceof BlockEntity owner
                && com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.active(owner);
    }
    private boolean canControlCamera(ServerPlayer player, com.rieno.gadgetsandgizmos.lib.view.ViewReference ref){
        AccDisplayBlockEntity root = networkRoot();
        if(root == null || root.level == null || player == null || !root.level.dimension().equals(player.level().dimension())
                || !root.playerIsNear(player)
                || ref == null || !(ref.equals(root.displayedCamera()) || root.displaysWidgetCamera(ref))) return false;
        var owner = root.boundController();
        if(owner instanceof BlockEntity entity && com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.resolve(
                entity, root.level.dimension().location().toString()) == null) return false;
        Level sourceLevel = owner instanceof BlockEntity entity
                ? com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.resolve(entity, ref.dimension().toString())
                : root.level != null && root.level.dimension().location().equals(ref.dimension()) ? root.level : null;
        var source = ref.resolve(sourceLevel);
        if(!(source instanceof com.rieno.gadgetsandgizmos.lib.view.GraphViewSource camera)) return false;
        if(!com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy.canAccessLocal(player, player.serverLevel(),
                SimulatedHelper.getContainingSubLevelId(root), root.getBlockPos())
                || !com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy.canAccessLocal(player, com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.root(sourceLevel),
                ref.subLevelId(), ref.blockPos())) return false;
        return true;
    }

    // Recheck live bindings and visibility before accepting a widget overlay command
    private boolean displaysWidgetCamera(com.rieno.gadgetsandgizmos.lib.view.ViewReference ref){
        if(!"graph".equals(displayFrame.getString("State")) || !"widgets".equals(displayFrame.getString("Mode"))) return false;
        var activeController = boundController();
        if(activeController == null) return false;
        for(var node : widgetNodes()){
            if(!(isDisplayWidgetNode(node) || "advanced_hud_element".equals(node.type()))
                    || !targetsThisDisplay(node) || !value(node.id(), "visible").asBoolean()) continue;
            for(Tag raw : node.data().getList("WidgetElements", Tag.TAG_COMPOUND)){
                CompoundTag elm = (CompoundTag)raw;
                if(!AdvancedHudCameraSource.TYPE.equals(elm.getString("Type"))
                        || !AdvancedHudElementBinding.bool(elm, "Visible",
                        !elm.contains("Visible") || elm.getBoolean("Visible"), port -> value(node.id(), port))) continue;
                if(ref.equals(AdvancedHudCameraSource.reference(activeController, node, elm,
                        port -> value(node.id(), port)))) return true;
            }
        }
        return false;
    }

    // Route inspector input through the complete surface and its active source
    public boolean submitPreviewInput(ServerPlayer player, String action, double x, double y, int val){
        var root = networkRoot(); if(root == null) root = this;
        if(!root.playerIsNear(player)) return false;
        boolean pointer = List.of("click", "drag", "release", "scroll").contains(action);
        var point = new ScreenPoint(x, y);
        if(pointer){
            if(!Double.isFinite(x) || !Double.isFinite(y) || x < 0 || x >= 1 || y < 0 || y >= 1) return false;
            if("click".equals(action) && val == 0 && root.selectSource(point)) return true;
        }
        if(root.isComputerCraftDisplaySource()){
            if(pointer){ point = root.contentPoint(point); if(point.x() < 0 || point.y() < 0) return false; }
            return root.submitComputerCraftInput(player, action, point.x(), point.y(), val);
        }
        return ("click".equals(action) || "drag".equals(action))
                && root.interactSurface(player, point, val, "drag".equals(action));
    }

    // Submit ComputerCraft input
    public boolean submitComputerCraftInput(ServerPlayer player, String action,
                                            double x, double y, int val) {
        AccDisplayBlockEntity root = networkRoot();
        if (root == null) root = this;
        if (!root.playerIsNear(player) || !root.isComputerCraftDisplaySource()) {
            return false;
        }
        String src = root.displayFrame.getString("ActiveSource");
        if ("computer_craft".equals(src)) {
            return root.invokeDirectComputerCraftInput(action, x, y, val);
        }
        if ("adapter".equals(src)) {
            BlockEntity adapter = root.adjacentAdapter();
// Consumer integration: display_AccDisplayBlockEntity_4
            return adapter instanceof UniversalDisplayAdapterBlockEntity displayAdapter
                    && displayAdapter.input(action, x, y, val);
// End consumer integration: display_AccDisplayBlockEntity_4
        }
        if ("external_source".equals(src)) {
            BlockEntity external = root.adjacentExternalSource();
            AccDisplaySource displaySource = AccDisplaySourceRegistry.source(external);
            return displaySource != null && displaySource.input(external, action, x, y, val);
        }
        ControlComputer activeController = root.boundController();
        if (activeController == null) return false;
        String contentNodeId = root.displayFrame.getString("ContentNode");
        AdvancedGraphDocument.Node contentNode = (portableNodeId == null ? endpointGraph(activeController).nodes() : endpointRuntime(activeController).presentationNodes()).stream()
                .filter(node -> node.id().equals(contentNodeId)
                        && "acc_display_external".equals(node.type()))
                .findFirst().orElse(null);
        if (contentNode != null) {
            CompoundTag source = root.displayFrame.getCompound("ExternalSourceData");
            if(com.rieno.gadgetsandgizmos.lib.display.VirtualDisplaySources.isReference(source)){
                if(!ShipPermissions.allows(player, level, root.getBlockPos(), com.rieno.gadgetsandgizmos.lib.scm.ShipPermission.INTERACT)) return false;
                var terminal = root.displayFrame.getCompound("External");
                if(List.of("click", "drag", "release", "scroll").contains(action)){
                    var layout = root.contentLayout();
                    int columns = terminal.getInt("Width"), rows = terminal.getInt("Height");
                    if(columns <= 0 || rows <= 0) return false;
                    var point = com.rieno.gadgetsandgizmos.lib.display.SurfaceFit.fit(columns * 6, rows * 9,
                            layout.width(), layout.height(), terminal.getBoolean("PreserveAspect")).point(x * layout.width(), y * layout.height());
                    if(point == null) return false;
                    x = point[0]; y = point[1];
                }
                try{ return com.rieno.gadgetsandgizmos.lib.display.VirtualDisplaySources.input(level.getServer(), source, player,
                        new com.rieno.gadgetsandgizmos.lib.script.ScriptInput(action, x, y, val)); }
                catch(IllegalArgumentException ignored){ return false; }
            }
// Consumer integration: display_AccDisplayBlockEntity_5
            UniversalDisplayAdapterBlockEntity adapter = root.externalAdapter(contentNode);
            if (adapter != null) return adapter.input(action, x, y, val);
// End consumer integration: display_AccDisplayBlockEntity_5
            BlockEntity external = root.externalSource(contentNode);
            AccDisplaySource displaySource = AccDisplaySourceRegistry.source(external);
            return displaySource != null && displaySource.input(external, action, x, y, val);
        }
        return false;
    }

    // Submit the text input
    public void submitTextInput(ServerPlayer player, String nodeId,
                                String interactionId, String text) {
        if (!playerIsNear(player)) {
            return;
        }
        ControlComputer activeController = boundController();
        if (activeController == null) {
            return;
        }
        AdvancedGraphDocument.Node node = endpointGraph(activeController).nodes().stream()
                .filter(candidate -> candidate.id().equals(nodeId)
                        && (isDisplayWidgetNode(candidate)
                        || "advanced_hud_element".equals(candidate.type())))
                .findFirst().orElse(null);
        if (node == null || !targetsThisDisplay(node) || !value(node.id(), "visible").asBoolean()
                || !ShipPermissions.allows(player, level, worldPosition,
                        com.rieno.gadgetsandgizmos.lib.scm.ShipPermission.INTERACT)) {
            return;
        }
        ListTag elements = node.data().getList(AdvancedHudInteractions.ELEMENTS, Tag.TAG_COMPOUND);
        for (int idx = 0; idx < elements.size(); idx++) {
            CompoundTag elm = elements.getCompound(idx);
            if ("text_input".equals(elm.getString("Type"))
                    && interactionId.equals(elm.getString("InteractionId"))) {
                String val = text == null ? "" : text;
                if (val.length() > 64) {
                    val = val.substring(0, 64);
                }
                endpointInteraction(activeController, player, nodeId, interactionId,
                        AdvancedGraphDocument.Value.string(val));
                return;
            }
        }
    }

    // Run the interaction
    public void submitDropdownInput(ServerPlayer player, String nodeId, String interactionId, String key){
        if(key == null || key.length() > AdvancedHudDropdown.MAX_KEY_LENGTH
                || !playerIsNear(player) || !ShipPermissions.allows(player, level, worldPosition,
                com.rieno.gadgetsandgizmos.lib.scm.ShipPermission.INTERACT)) return;
        var controller = boundController();
        if(controller == null) return;
        var node = endpointGraph(controller).nodes().stream().filter(candidate -> candidate.id().equals(nodeId)
                && (isDisplayWidgetNode(candidate) || "advanced_hud_element".equals(candidate.type()))).findFirst().orElse(null);
        if(node == null || !targetsThisDisplay(node) || !value(node.id(), "visible").asBoolean()) return;
        for(var raw : node.data().getList(AdvancedHudInteractions.ELEMENTS, Tag.TAG_COMPOUND)){
            var elm = (CompoundTag)raw;
            if(!"dropdown".equals(elm.getString("Type")) || !interactionId.equals(elm.getString("InteractionId"))) continue;
            var resolved = AdvancedHudElementBinding.resolvedCopy(elm, port -> AdvancedGraphDocument.Value.fromTag(controller.controlInput(node.id(), port)));
            if(resolved.contains("Visible") && !resolved.getBoolean("Visible")) return;
            var option = DropdownOptions.find(
                    AdvancedHudDropdown.options(elm,
                            port -> AdvancedGraphDocument.Value.fromTag(controller.controlInput(node.id(), port))), key);
            if(option != null && endpointInteraction(controller, player, nodeId, interactionId, AdvancedGraphDocument.Value.string(key)))
                widgetInteractionPulse(nodeId, interactionId);
            return;
        }
    }

    // Open or update the selected display control
    private boolean runInteraction(ControlComputer activeController, ServerPlayer player, AdvancedGraphDocument.Node node,
                                   CompoundTag elm, double horizontalFraction) {
        String interactionId = elm.getString("InteractionId");
        if (interactionId.isBlank()) {
            return false;
        }
        String type = elm.getString("Type");
        String valuePort = elm.getString("ValuePort");
        AdvancedGraphDocument.Value current = valuePort.isBlank()
                ? AdvancedGraphDocument.Value.number(0.0D) : value(node.id(), valuePort);
        switch (type) {
            case "dropdown" -> PacketDistributor.sendToPlayer(player,
                    new AccDisplayDropdownOpenPayload(
                            MenuConfigTarget.of(worldPosition, SimulatedHelper.getContainingSubLevelId(this)), node.id(), interactionId,
                            AdvancedHudDropdown.popup(elm, port -> value(node.id(), port))));
            case "camera_source" -> {
                return true;
            }
            case "button" -> {
                if (activeController.handleHudButtonInteraction(
                        player, node.id(), interactionId)) {
                    widgetInteractionPulse(node.id(), interactionId);
                }
            }
            case "toggle" -> {
                if (activeController.handleHudToggleInteraction(
                        player, node.id(), interactionId)) {
                    widgetInteractionPulse(node.id(), interactionId);
                }
            }
            case "slider" -> {
                double minimum = elm.getDouble("Min");
                double maximum = elm.getDouble("Max");
                if (!(maximum > minimum)) maximum = minimum + 1.0D;
                double fraction = Mth.clamp(horizontalFraction, 0.0D, 1.0D);
                double next = minimum + (maximum - minimum) * fraction;
                double step = elm.getDouble("Step");
                if (step > 0.0D && Double.isFinite(step)) {
                    next = minimum + Math.round((next - minimum) / step) * step;
                }
                if (endpointInteraction(activeController, 
                        player, node.id(), interactionId,
                        AdvancedGraphDocument.Value.number(
                                Mth.clamp(next, minimum, maximum)))) {
                    widgetInteractionPulse(node.id(), interactionId);
                }
            }
            case "text_input" -> PacketDistributor.sendToPlayer(player,
                    new AccDisplayTextInputOpenPayload(
                            MenuConfigTarget.of(worldPosition,
                                    SimulatedHelper.getContainingSubLevelId(this)),
                            node.id(), interactionId,
                            elm.getString("Text"), current.asString()));
            default -> {
                return false;
            }
        }
        return true;
    }

    // Recompute the ray on the server before accepting a floating widget interaction
    public boolean interactHologram(ServerPlayer player, String nodeId, String interactionId, boolean drag){
        AccDisplayBlockEntity root = networkRoot();
        if(root == null || !root.playerIsNear(player)
                || !ShipPermissions.allows(player, root.level,
                        root.worldPosition, com.rieno.gadgetsandgizmos.lib.scm.ShipPermission.INTERACT)) return false;
        if(drag && nodeId.isEmpty() && interactionId.isEmpty()){
            var target = com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.pick(player);
            if(target == null || !target.useBlock()) return false;
            var ref = target.reference();
            var clicked = SimulatedHelper.findBlockEntity(level, ref.subLevelId(), ref.blockPos(), AccDisplayBlockEntity.class);
            return clicked != null && clicked.networkRoot() == root && clicked.interact(player, target.localHit(level), 1, true);
        }
        boolean remote = com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.canUse(player, root);
        if(remote){
            var target = com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.pick(player);
            if(target == null || target.useBlock() || !target.reference().equals(
                    com.rieno.gadgetsandgizmos.lib.view.ViewReference.of(root))) return false;
        }
        var hit = AccDisplayWidgetGeometry.pick(root, remote ? com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.eye(player) : player.getEyePosition(),
                remote ? com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.direction(player) : player.getViewVector(1),
                remote ? com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.range(player) : player.blockInteractionRange());
        if(hit == null || !nodeId.equals(hit.node().id()) || !interactionId.equals(hit.element().getString("InteractionId"))
                || drag && !"slider".equals(hit.element().getString("Type"))) return false;
        var obstruction = player.pick(player.blockInteractionRange(), 1, false);
        if(!remote && obstruction.getType() != net.minecraft.world.phys.HitResult.Type.MISS
                && player.getEyePosition().distanceTo(obstruction.getLocation()) + 0.05 < hit.distance()) return false;
        var controller = root.boundController();
        return controller != null && root.runInteraction(controller, player, hit.node(), hit.element(), hit.fraction());
    }

    // Get the bound controller
    private @Nullable ControlComputer boundController() {
        return controller == null || controller.isRemoved() ? null : controller;
    }

    // Check if the player is near the display
    private boolean playerIsNear(ServerPlayer player) {
        if(portableNodeId != null) return player.getServer() == level.getServer();
        var cursor = com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.cursor(player);
        if(cursor != null){
            var ref = cursor.target().reference();
            var clicked = SimulatedHelper.findBlockEntity(level, ref.subLevelId(), ref.blockPos(), AccDisplayBlockEntity.class);
            if(clicked != null && clicked.networkRoot() == networkRoot()
                    && com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.canUse(player, clicked)) return true;
        }
        Vec3 pos = SimulatedHelper.toGlobalWorldPosition(
                this, Vec3.atCenterOf(worldPosition));
        if (player.position().distanceToSqr(pos) <= 32.0D * 32.0D) {
            return true;
        }
        UUID displaySubLevel = SimulatedHelper.getContainingSubLevelId(this);
        UUID playerSubLevel = SimulatedHelper.getSubLevelId(
                SimulatedHelper.getEntityTrackingSubLevel(player));
        return displaySubLevel != null && displaySubLevel.equals(playerSubLevel)
                && player.position().distanceToSqr(Vec3.atCenterOf(worldPosition))
                <= 32.0D * 32.0D;
    }

    // Get the screen point
    private ScreenPoint screenPoint(AccDisplayBlockEntity clicked, BlockHitResult hit) {
        DisplaySurfaceProjection.VisiblePoint point =
                DisplaySurfaceProjection.normalizedVisiblePoint(
                        worldPosition, clicked.worldPosition, screenRight(),
                        SimulatedHelper.toBlockLocalHitPosition(clicked, hit).subtract(0, AccDisplaySlabBlock.offset(clicked.getBlockState()), 0),
                        networkWidth(), networkHeight(), PIXELS_PER_BLOCK, BORDER_PIXELS,
                        AccDisplaySurfaceLayout.visiblePixelsPerRow(getBlockState()),
                        AccDisplaySurfaceLayout.srcTopPixels(getBlockState()));
        return point.inside()
                ? new ScreenPoint(point.x(), point.y())
                : new ScreenPoint(-1.0D, -1.0D);
    }

    // Select the source
    private boolean selectSource(ScreenPoint point) {
        ListTag sources = displayFrame.getList("Sources", Tag.TAG_COMPOUND);
        if (sources.size() < 2 || point.y() < contentHeightFraction()) {
            return false;
        }
        int idx = Mth.clamp((int) Math.floor(point.x() * sources.size()),
                0, sources.size() - 1);
        String selected = sources.getCompound(idx).getString("Id");
        if (!selected.isBlank() && !selected.equals(activeSourceId)) {
            activeSourceId = selected;
            forceFullGraphSync = true;
            copyDisplayModeToNetwork(shipInformationDisplayMode,
                    shipInformationModeConfigured, configuredDisplayMode);
            requestDisplayRefresh();
        }
        return true;
    }

    // Get the content point
    private ScreenPoint contentPoint(ScreenPoint point) {
        ListTag sources = displayFrame.getList("Sources", Tag.TAG_COMPOUND);
        if (sources.size() > 1) {
            double contentHeight = contentHeightFraction();
            if(point.y() >= contentHeight) return new ScreenPoint(-1, -1);
            point = new ScreenPoint(point.x(), point.y() / contentHeight);
        }
        var local = contentLayout().point(point.x() * surfacePixelWidth(), point.y() * contentPixelHeight());
        return local == null ? new ScreenPoint(-1, -1) : new ScreenPoint(local[0], local[1]);
    }

    // Use the same physical viewport for rendered content and its pointer transforms
    public com.rieno.gadgetsandgizmos.lib.display.DisplayContentLayout contentLayout(){
        int width = surfacePixelWidth(), height = contentPixelHeight();
        if(!displayFrame.contains("ContentNode", Tag.TAG_STRING)) return com.rieno.gadgetsandgizmos.lib.display.DisplayContentLayout.fill(width, height);
        return com.rieno.gadgetsandgizmos.lib.display.DisplayContentLayout.resolve(displayFrame.getDouble("ContentX"), displayFrame.getDouble("ContentY"),
                displayFrame.getDouble("ContentWidth"), displayFrame.getDouble("ContentHeight"), displayFrame.getDouble("ContentScale"), displayFrame.getDouble("ContentRotation"),
                320, 180, width, height);
    }

    public int contentPixelHeight(){
        return displayFrame.getList("Sources", Tag.TAG_COMPOUND).size() > 1 ? Math.max(1, surfacePixelHeight() - TASKBAR_PIXELS) : surfacePixelHeight();
    }

    // Get the content height fraction
    public double contentHeightFraction() {
        return Math.max(1, surfacePixelHeight() - TASKBAR_PIXELS) / (double)surfacePixelHeight();
    }

    // Get the surface pixel width
    public int surfacePixelWidth() {
        if(portableNodeId != null) return portableWidth;
        return Math.max(1, networkWidth() * PIXELS_PER_BLOCK - BORDER_PIXELS * 2);
    }

    // Get the surface pixel height
    public int surfacePixelHeight() {
        if(portableNodeId != null) return portableHeight;
        return AccDisplaySurfaceLayout.visibleSurfaceHeight(getBlockState(), networkHeight());
        //return Math.max(1, networkHeight() * PIXELS_PER_BLOCK - BORDER_PIXELS * 2);
    }

    // Get the screen left
    private net.minecraft.core.Direction screenLeft() {
        return screenRight().getOpposite();
    }

    // Check if this matches display
    private boolean matchesDisplay(BlockPos pos) {
        if (level == null) {
            return false;
        }
        BlockState own = getBlockState();
        LevelChunk chunk = loadedChunk(pos);
        if (chunk == null) {
            return false;
        }
        var display = loadedDisplay(pos);
        if(display == null) return false;
        BlockState other = display.getBlockState();
        return own.getBlock() == other.getBlock()
                && AccDisplaySlabBlock.offset(own) == AccDisplaySlabBlock.offset(other)
                && own.getValue(AccDisplayBlock.FACING) == other.getValue(AccDisplayBlock.FACING)
                && own.getValue(AccDisplayBlock.SIDE) == other.getValue(AccDisplayBlock.SIDE)
                && own.getValue(AccDisplayBlock.Y_ALIGNMENT) == other.getValue(AccDisplayBlock.Y_ALIGNMENT)
                && own.getValue(AccDisplayBlock.Z_ALIGNMENT) == other.getValue(AccDisplayBlock.Z_ALIGNMENT);
    }

    // Get the loaded chunk
    private @Nullable LevelChunk loadedChunk(BlockPos pos) {
        if (level == null) {
            return null;
        }
        return level.getChunkSource().getChunkNow(
                pos.getX() >> 4, pos.getZ() >> 4);
    }

    // Create the display frame
    private CompoundTag createDisplayFrame() {
        // ------------------------------------INITIALIZATION FRAME------------------------------------
        if (!scmInitializationFrame.isEmpty()) {
            CompoundTag frame = scmInitializationFrame.copy();
            ListTag sourceSummary = new ListTag();
            CompoundTag src = new CompoundTag();
            src.putString("Id", "scm_initialization");
            src.putString("Label", "SCM");
            sourceSummary.add(src);
            frame.put("Sources", sourceSummary);
            frame.putString("ActiveSource", "scm_initialization");
            return frame;
        }
        // --------------------------------------------------SOURCE COLLECTION---------------------------------------------------
        ListTag sources = new ListTag();
        ListTag presentations = new ListTag();
        if (controller != null && !controller.isRemoved()) {
            for (int idx = 0; idx < controllerSources.size(); idx++) {
                CompoundTag src = controllerSources.getCompound(idx);
                refreshCtrlExternalSource(src);
                if ("crn".equals(src.getCompound("Frame").getString("State"))) {
                    presentations.add(src);
                } else {
                    sources.add(src);
                }
            }
        }
// Consumer integration: display_AccDisplayBlockEntity_6
        DiagnosticTabletBlockEntity diagnosticTablet = diagnosticTabletSource();
        if (diagnosticTablet != null) {
            CompoundTag external = new CompoundTag();
            external.putString("State", "external");
            CompoundTag tabletFrame = new CompoundTag();
            tabletFrame.putString("Format", "diagnostic_tablet");
            tabletFrame.putString("Source", "Smart Tablet");
            external.put("External", tabletFrame);
            addSource(sources, "diagnostic_tablet", "Smart Tablet", external);
        }
// End consumer integration: display_AccDisplayBlockEntity_6
        CompoundTag adapter = adjacentAdapterFrame();
// Consumer integration: display_AccDisplayBlockEntity_7
        if (!adapter.isEmpty()) {
            addTransportSources(sources, presentations, "adapter", "Adapter", adapter);
        }
// End consumer integration: display_AccDisplayBlockEntity_7
        BlockEntity externalSource = adjacentExternalSource();
        AccDisplaySource sourceProvider = AccDisplaySourceRegistry.source(externalSource);
        if (sourceProvider != null) {
            CompoundTag payload = sourceProvider.frame(externalSource,
                    surfacePixelWidth(), surfacePixelHeight());
            if (payload != null && !payload.isEmpty()) {
                CompoundTag external = new CompoundTag();
                external.putString("State", "external");
                external.put("External", payload.copy());
                addSource(sources, "external_source",
                        externalSource.getBlockState().getBlock().getName().getString(), external);
            }
        }
        CompoundTag computerCraft = computerCraftFrame();
        if (!computerCraft.isEmpty()) {
            CompoundTag external = new CompoundTag();
            external.putString("State", "external");
            external.put("External", computerCraft);
            addSource(sources, "computer_craft", "CC:Tweaked", external);
        }
        if (!displayLinkLines.isEmpty()) {
            addSource(sources, "display_link", "Display Link", displayLinkFrame());
        }
        for (Map.Entry<BlockPos, CompoundTag> entry : advancedDataLinkFrames.entrySet()) {
            CompoundTag external = entry.getValue();
            if (external.isEmpty()) {
                continue;
            }
            String label = external.getString("Source");
            addTransportSources(sources, presentations,
                    "advanced_data_link:" + entry.getKey().asLong(),
                    label.isBlank() ? "Advanced Data Link" : label, external);
        }
        if (!mappedShipInformationFrame.isEmpty()) {
            addSource(presentations, "mapped_ship_information", "Ship Information",
                    mappedShipInformationFrame.copy());
        }
        if (sources.isEmpty() && presentations.isEmpty()) {
            CompoundTag frame = new CompoundTag();
            frame.putString("State", "unbound");
            return frame;
        }
        // ---------------------------------------------------SOURCE SELECTION---------------------------------------------------
        ListTag availableSources = DisplaySourceSelection.available(sources, presentations);
        CompoundTag active = DisplaySourceSelection.selected(availableSources, activeSourceId);
        if (active == null && "ship_information".equals(configuredDisplayMode)) {
            for (int presentationIndex = 0;
                 presentationIndex < presentations.size() && active == null;
                 presentationIndex++) {
                String presentationId = presentations.getCompound(presentationIndex).getString("Id");
                for (int sourceIndex = 0; sourceIndex < sources.size(); sourceIndex++) {
                    CompoundTag src = sources.getCompound(sourceIndex);
                    if (presentationId.equals(src.getString("Id"))) {
                        active = src;
                        break;
                    }
                }
            }
            if (active == null) {
                for (int sourceIndex = 0; sourceIndex < sources.size(); sourceIndex++) {
                    CompoundTag src = sources.getCompound(sourceIndex);
                    if (activeSourceId.equals(src.getString("Id"))) {
                        active = src;
                        break;
                    }
                }
            }
            if (active == null) {
                for (int sourceIndex = 0; sourceIndex < sources.size(); sourceIndex++) {
                    CompoundTag src = sources.getCompound(sourceIndex);
                    String state = src.getCompound("Frame").getString("State");
                    if ("external".equals(state) || "display_link".equals(state)) {
                        active = src;
                        break;
                    }
                }
            }
            if(active == null && !presentations.isEmpty()) active = presentations.getCompound(0);
        }
        if (active == null && !DISPLAY_MODE_AUTO.equals(configuredDisplayMode)
                && !"ship_information".equals(configuredDisplayMode)) {
            for (int idx = 0; idx < sources.size(); idx++) {
                CompoundTag src = sources.getCompound(idx);
                if (sourceMatchesMode(src, configuredDisplayMode)) {
                    active = src;
                    break;
                }
            }
        }
        if (DISPLAY_MODE_AUTO.equals(configuredDisplayMode)) {
            for (int idx = 0; idx < sources.size(); idx++) {
                CompoundTag src = sources.getCompound(idx);
                if (active == null && activeSourceId.equals(src.getString("Id"))) {
                    active = src;
                    break;
                }
            }
            if (active == null) {
                active = sources.isEmpty() ? null : sources.getCompound(0);
            }
        }
        if (active != null) {
            activeSourceId = active.getString("Id");
        }
        // ---------------------------------------------------FRAME COMPOSITION--------------------------------------------------
        CompoundTag frame;
        if ("ship_information".equals(configuredDisplayMode)
                && (active == null && !presentations.isEmpty()
                || active != null && DisplayTextScale.supportsFrame(active.getCompound("Frame")))) {
            CompoundTag presentation = presentations.isEmpty() ? new CompoundTag()
                    : matchingPresentation(presentations,
                    active == null ? "" : active.getString("Id")).getCompound("Frame");
            frame = composeShipInformationFrame(presentation,
                    active == null ? new CompoundTag() : active.getCompound("Frame"),
                    shipInformationDisplayMode);
        } else if (active != null) {
            CompoundTag selected = active.getCompound("Frame");
            if(selected.get("Graph") == cachedGraphTag){
                frame = CompoundTagCopies.copyExcept(selected, Set.of("Graph", "Values"));
                frame.put("Graph", cachedGraphTag);
                frame.put("Values", selected.getCompound("Values"));
            }else if(selected.contains("Widgets", Tag.TAG_COMPOUND)){
                frame = CompoundTagCopies.copyExcept(selected, Set.of("Widgets", "Values"));
                frame.put("Widgets", selected.getCompound("Widgets"));
                frame.put("Values", selected.getCompound("Values"));
            }else frame = selected.copy();
        } else if (DISPLAY_MODE_AUTO.equals(configuredDisplayMode)) {
            CompoundTag presentation = presentations.getCompound(0);
            activeSourceId = presentation.getString("Id");
            frame = presentation.getCompound("Frame").copy();
        } else {
            frame = unavailableModeFrame(configuredDisplayMode);
        }
        // ----------------------------------------------------SOURCE SUMMARY----------------------------------------------------
        ListTag sourceSummary = new ListTag();
        ListTag summarizedSources = availableSources;
        for (int idx = 0; idx < summarizedSources.size(); idx++) {
            CompoundTag src = summarizedSources.getCompound(idx);
            CompoundTag summary = new CompoundTag();
            summary.putString("Id", src.getString("Id"));
            summary.putString("Label", src.getString("Label"));
            sourceSummary.add(summary);
        }
        frame.put("Sources", sourceSummary);
        frame.putString("ActiveSource", activeSourceId);
        frame.putString("ConfiguredMode", shipInformationDisplayMode);
        frame.putString("ConfiguredSourceMode", configuredDisplayMode);
        if(!activeSourceId.startsWith("acc") && !"mapped_ship_information".equals(activeSourceId)
                && DisplayTextScale.supportsFrame(frame)){
            frame.putDouble(DisplayTextScale.KEY, linkedTextScale);
        }else frame.remove(DisplayTextScale.KEY);
        return frame;
    }

    // Get the ComputerCraft frame
    private CompoundTag computerCraftFrame() {
        if(!net.neoforged.fml.ModList.get().isLoaded("computercraft")) return com.rieno.gadgetsandgizmos.content.advanced.AccLuaHost.terminalFrame(this);
        try {
            Class<?> peripheral = Class.forName(
                    "com.rieno.gadgetsandgizmos.compat.computercraft.AccDisplayPeripheral");
            Object frame = peripheral.getMethod("frame", AccDisplayBlockEntity.class).invoke(null, this);
            return frame instanceof CompoundTag res ? res : new CompoundTag();
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return new CompoundTag();
        }
    }

    // Check if the source matches the display mode
    private static boolean sourceMatchesMode(CompoundTag src, String mode) {
        String id = src.getString("Id");
        CompoundTag frame = src.getCompound("Frame");
        String state = frame.getString("State");
        String frameMode = frame.getString("Mode");
        return switch (mode) {
            case "acc_widgets" -> "acc:widgets".equals(id);
            case "acc_graph" -> "graph".equals(state) && "graph".equals(frameMode);
            case "acc_plotter" -> "graph".equals(state) && "plotter".equals(frameMode);
            case "ship_information" -> "crn".equals(state);
            case "external" -> "external".equals(state)
                    && !"adapter".equals(id) && !id.startsWith("advanced_data_link:");
            case "display_link" -> "display_link".equals(id)
                    || "display_link".equals(state)
                    || "text".equals(frame.getCompound("External").getString("Format"))
                    && frame.getCompound("External").getString("Source")
                    .toLowerCase(java.util.Locale.ROOT).contains("display link");
            case "advanced_data_link" -> "adapter".equals(id)
                    || id.startsWith("advanced_data_link:");
            default -> false;
        };
    }

    // Get the unavailable mode frame
    private static CompoundTag unavailableModeFrame(String mode) {
        CompoundTag frame = new CompoundTag();
        frame.putString("State", "unavailable");
        frame.putString("Mode", mode);
        frame.putString("Title", "ACC Display");
        frame.putString("Message", "The selected display source is not available");
        return frame;
    }

    // Add the source
    private static void addSource(
            ListTag sources, String id, String label, CompoundTag frame) {
        CompoundTag src = new CompoundTag();
        src.putString("Id", id);
        src.putString("Label", label);
        src.put("Frame", frame);
        sources.add(src);
    }

    // Add the transport sources
    private static void addTransportSources(
            ListTag sources, ListTag presentations,
            String id, String fallbackLabel, CompoundTag transported
    ) {
        CompoundTag payload = DisplayFrameEnvelope.payload(transported);
        CompoundTag presentation = DisplayFrameEnvelope.presentation(transported);
        String sourceLabel = payload.getString("Source");
        String label = sourceLabel.isBlank() ? fallbackLabel : sourceLabel;
        if (DisplayFrameEnvelope.hasRenderablePayload(payload)) {
            CompoundTag externalFrame = new CompoundTag();
            externalFrame.putString("State", "external");
            externalFrame.put("External", payload.copy());
            addSource(sources, id, label, externalFrame);
        }
        if (!presentation.isEmpty()) {
            presentation.putString("State", "crn");
            addSource(presentations, id,
                    "ACC Display Ship Information", presentation);
        }
    }

    // Get the matching presentation
    private static CompoundTag matchingPresentation(ListTag presentations, String sourceId) {
        if (!sourceId.isBlank()) {
            for (int idx = 0; idx < presentations.size(); idx++) {
                CompoundTag presentation = presentations.getCompound(idx);
                if (sourceId.equals(presentation.getString("Id"))) {
                    return presentation;
                }
            }
        }
        return presentations.getCompound(0);
    }

    // Get the compose ship information frame
    private static CompoundTag composeShipInformationFrame(
            CompoundTag presentationFrame, CompoundTag payloadFrame,
            String displayMode
    ) {
        CompoundTag frame = presentationFrame.copy();
        frame.putString("State", "crn");
        frame.putString("Mode", ShipInformationDisplayModes.normalize(displayMode));
        CompoundTag payload = new CompoundTag();
        String payloadState = payloadFrame.getString("State");
        if ("external".equals(payloadState)) {
            payload = payloadFrame.getCompound("External").copy();
        } else if ("display_link".equals(payloadState)) {
            payload.putString("Format", "text");
            payload.putString("Source", "Display Link");
            payload.put("Lines", payloadFrame.getList("Lines", Tag.TAG_STRING).copy());
        }
        forwardShipInformationSource(frame, payload);
        if (DisplayFrameEnvelope.hasRenderablePayload(payload)
                && frame.getList("DataLines", Tag.TAG_STRING).isEmpty()) {
            frame.put("ExternalPayload", payload);
        }
        if (!payload.isEmpty()) {
            frame.remove("ContentNode");
            frame.remove("ContentX");
            frame.remove("ContentY");
            frame.remove("ContentWidth");
            frame.remove("ContentHeight");
            frame.remove("ContentScale");
            frame.remove("ContentRotation");
        }
        return frame;
    }

    // Get the display link frame
    private CompoundTag displayLinkFrame() {
        CompoundTag frame = new CompoundTag();
        frame.putString("State", "display_link");
        ListTag lines = new ListTag();
        for (String line : displayLinkLines) {
            lines.add(net.minecraft.nbt.StringTag.valueOf(line));
        }
        frame.put("Lines", lines);
        return frame;
    }

    // Create the controller sources
    private ListTag createControllerSources(
            ControlComputer controller,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs
    ) {
        ListTag sources = new ListTag();
        if (controller.displaysShipInitializationProgress()) {
            addSource(sources, "acc", "ACC",
                    createControllerFrame(controller, inputs, outputs, null, new CompoundTag()));
            return sources;
        }
        List<AdvancedGraphDocument.Node> visibleNodes = visibleContentNodes(
                controller, inputs, outputs);
        boolean widgetsVisible = visibleNodes.stream()
                .anyMatch(AccDisplayBlockEntity::isDisplayWidgetNode);
        List<AdvancedGraphDocument.Node> standaloneNodes = visibleNodes.stream()
                .filter(node -> "acc_display_graph".equals(node.type())
                        || "acc_display_plotter".equals(node.type())
                        || "acc_display_external".equals(node.type())
                        || "acc_display_camera_source".equals(node.type())
                        || isShippingInformationNode(node)
                        || ("acc_display_compute_temperature".equals(node.type()) || "acc_display_scm_information".equals(node.type())) || "acc_display_compute_module_stats".equals(node.type()))
                .toList();
        boolean sharedValuesRequired = widgetsVisible || standaloneNodes.isEmpty() || standaloneNodes.stream()
                .anyMatch(node -> "acc_display_graph".equals(node.type())
                        || "acc_display_plotter".equals(node.type()));
        CompoundTag sharedValues = sharedValuesRequired ? cachedControllerValues : new CompoundTag();
        if (widgetsVisible || standaloneNodes.isEmpty()) {
            addSource(sources, "acc:widgets", "ACC",
                    createControllerFrame(controller, inputs, outputs, null, sharedValues));
        }
        Map<String, Integer> typeTotals = new java.util.HashMap<>();
        for (AdvancedGraphDocument.Node node : standaloneNodes) {
            typeTotals.merge(node.type(), 1, Integer::sum);
        }
        Map<String, Integer> typeIndexes = new java.util.HashMap<>();
        for (AdvancedGraphDocument.Node node : standaloneNodes) {
            int typeIndex = typeIndexes.merge(node.type(), 1, Integer::sum);
            addSource(sources, "acc:" + node.id(),
                    controllerSourceLabel(node, typeIndex,
                            typeTotals.getOrDefault(node.type(), 1), inputs, outputs),
                    createControllerFrame(controller, inputs, outputs, node, sharedValues));
        }
        return sources;
    }

    // Create the controller frame
    private CompoundTag createControllerFrame(
            ControlComputer controller,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs,
            @Nullable AdvancedGraphDocument.Node contentNode,
            CompoundTag sharedValues
    ) {
        CompoundTag frame = new CompoundTag();
        frame.putLong("ControllerPos", controller.getBlockPos().asLong());
        java.util.UUID controllerSubLevel = SimulatedHelper.getContainingSubLevelId(controller.controlBlockEntity());
        if (controllerSubLevel != null) {
            frame.putUUID("ControllerSubLevel", controllerSubLevel);
        }
        if (controller.displaysShipInitializationProgress()) {
            frame.putString("State", "initializing");
            frame.putInt("Percent", controller.getShipInitializationProgressPercent());
            frame.putString("Status", controller.getShipInitializationProgressStatus());
            return frame;
        }
        if (contentNode != null && ("acc_display_external".equals(contentNode.type())
                || "acc_display_camera_source".equals(contentNode.type()))) {
            frame.putString("State", "external");
            putContentLayout(frame, contentNode, inputs, outputs);
            CompoundTag source = externalSourceData(contentNode, inputs);
            frame.put("ExternalSourceData", source);
            frame.put("External", externalFrame(contentNode, source,
                    Math.max(1, (int) Math.round(frame.getDouble("ContentWidth"))),
                    Math.max(1, (int) Math.round(frame.getDouble("ContentHeight")))));
            return frame;
        }
        if (isShippingInformationNode(contentNode)) {
            frame.putString("State", "crn");
            populateCrnFrame(frame, controller, contentNode, inputs, outputs);
            putContentLayout(frame, contentNode, inputs, outputs);
            return frame;
        }
        if(contentNode != null && "acc_display_compute_module_stats".equals(contentNode.type())){
            frame.putString("State", "compute");
            frame.putString("ContentNode", contentNode.id());
            var target = inputs.get(contentNode.id() + ":target");
            if(target == null) target = AdvancedGraphDocument.Value.fromTag(contentNode.data().getCompound("Defaults").getCompound("target"));
            var selected = com.rieno.gadgetsandgizmos.lib.control.ComputeClusterStats.selected(controller.computeClusterStatistics(), com.rieno.gadgetsandgizmos.content.advanced.GraphRuntime.toLibraryValue(target));
            frame.put(com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot.TAG,
                    com.rieno.gadgetsandgizmos.lib.control.ComputeClusterStats.monitor(selected).toTag());
            return frame;
        }
        if(contentNode != null && "acc_display_compute_temperature".equals(contentNode.type())){
            frame.putString("State", "compute"); frame.putString("ContentNode", contentNode.id());
            frame.put(com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot.TAG,
                    com.rieno.gadgetsandgizmos.lib.control.ComputeClusterStats.monitor(
                            com.rieno.gadgetsandgizmos.lib.control.ComputeClusterStats.map(controller.computeClusterStatistics().get("total"))).toTag());
            return frame;
        }
        if (contentNode != null && ("acc_display_compute_temperature".equals(contentNode.type()) || "acc_display_scm_information".equals(contentNode.type()))) {
            frame.putString("State", "crn");
            populateScmFrame(frame, controller, contentNode, inputs, outputs);
            putContentLayout(frame, contentNode, inputs, outputs);
            return frame;
        }
        frame.putString("State", "graph");
        frame.putString("Mode", contentNode == null ? "widgets" : switch (contentNode.type()) {
            case "acc_display_graph" -> "graph";
            case "acc_display_plotter" -> "plotter";
            default -> "widgets";
        });
        if (contentNode != null) {
            putContentLayout(frame, contentNode, inputs, outputs);
        }
        int graphRevision = controller.getActiveGraphRevision();
        AdvancedGraphDocument graph = endpointGraph(controller);
        frame.putInt("GraphRevision", graphRevision);
        if("widgets".equals(frame.getString("Mode"))){
            var nodes = endpointRuntime(controller).presentationNodes().stream()
                    .filter(node -> isDisplayWidgetNode(node) || "advanced_hud_element".equals(node.type()))
                    .filter(node -> targetsThisDisplay(node, inputs.getOrDefault(node.id() + ":target", outputs.get(node.id() + ":target"))))
                    .toList();
            CompoundTag layout = widgetLayoutCache.get(List.of(graph, nodes), graphRevision,
                    () -> com.rieno.gadgetsandgizmos.lib.display.PresentationLayout.write(nodes.stream()
                            .map(node -> new com.rieno.gadgetsandgizmos.lib.display.PresentationLayout.Element(
                                    node.id(), node.type(), node.label(), node.data())).toList()));
            if(layout != cachedWidgetLayout){ cachedWidgetLayout = layout; forceFullGraphSync = true; }
            frame.put("Widgets", layout);
        }else{
            CompoundTag graphTag = controllerGraphCache.get(graph, graphRevision, graph::toTag);
            if(graphTag != cachedGraphTag){ cachedGraphTag = graphTag; forceFullGraphSync = true; }
            frame.put("Graph", cachedGraphTag);
        }
        frame.put("Values", sharedValues);
        if(sharedValues == cachedControllerValues){
            frame.putLong("ValuesRevision", controllerValueChanges.revision());
        }
        CompoundTag cameras = new CompoundTag();
        if(contentNode == null){
            for(var node : endpointRuntime(controller).presentationNodes()){
                if(!isDisplayWidgetNode(node) && !"advanced_hud_element".equals(node.type())) continue;
                for(Tag raw : node.data().getList("WidgetElements", Tag.TAG_COMPOUND)){
                    CompoundTag elm = (CompoundTag)raw;
                    if(!AdvancedHudCameraSource.TYPE.equals(elm.getString("Type"))) continue;
                    var ref = AdvancedHudCameraSource.reference(controller, node, elm, port -> {
                        var val = inputs.get(node.id() + ":" + port);
                        return val == null ? AdvancedGraphDocument.Value.fromTag(
                                node.data().getCompound("Defaults").getCompound(port)) : val;
                    });
                    if(ref != null) cameras.put(node.id() + ":" + elm.getString("InteractionId"), ref.toTag());
                }
            }
        }
        frame.put("WidgetCameras", cameras);
        CompoundTag executionPulses = new CompoundTag();
        if(contentNode != null || sharedValues != cachedControllerValues || controllerShowsGraph){
            controller.getAccDisplayExecutionPulsesSnapshot().forEach(executionPulses::putLong);
        }
        frame.put("ExecutionPulses", executionPulses);
        return frame;
    }

    // Get the visible content nodes
    private List<AdvancedGraphDocument.Node> visibleContentNodes(
            ControlComputer activeController,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs
    ) {
        List<AdvancedGraphDocument.Node> res = new ArrayList<>();
        for (AdvancedGraphDocument.Node node : endpointRuntime(activeController).presentationNodes()) {
            if (node != null && (node.type().startsWith("acc_display_")
                    || "acc_hologram_widget".equals(node.type()))
                    && targetsThisDisplay(node, inputs.getOrDefault(node.id() + ":target", outputs.get(node.id() + ":target")))
                    && contentNodeVisible(node, inputs, outputs)) {
                res.add(node);
            }
        }
        return res;
    }

    // Check if the content node is visible
    static boolean contentNodeVisible(
            AdvancedGraphDocument.Node node,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs
    ) {
        AdvancedGraphDocument.Value visible = outputs.get(node.id() + ":visible");
        if (visible == null) {
            visible = inputs.get(node.id() + ":visible");
        }
        if (visible == null) {
            CompoundTag stored = node.data().getCompound("Defaults").getCompound("visible");
            visible = stored.isEmpty()
                    ? AdvancedGraphDocument.Value.bool(true)
                    : new AdvancedGraphDocument.Value(
                    stored.getString("Type"), stored.getCompound("Payload"));
        }
        if(!visible.asBoolean()) return false;
        if(!"acc_display_camera_source".equals(node.type())) return true;
        AdvancedGraphDocument.Value active = outputs.get(node.id() + ":active");
        if(active == null) active = inputs.get(node.id() + ":active");
        return active == null ? com.rieno.gadgetsandgizmos.lib.graph.GraphInputDefaults.booleanValue(
                node.data(), "active", true) : active.asBoolean();
    }

    // Get the controller source label
    private static String controllerSourceLabel(
            AdvancedGraphDocument.Node node, int typeIndex, int typeTotal,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs
    ) {
        if("acc_display_camera_source".equals(node.type()) || "acc_display_external".equals(node.type())){
            String name = runtimeString(node, "name", inputs, outputs, "").strip();
            if(!name.isBlank()) return name;
        }
        String custom = node.label();
        if (!custom.isBlank() && !custom.equals(node.type())) {
            return custom;
        }
        String base = switch (node.type()) {
            case "acc_display_compute_module_stats" -> "Compute Module Stats";
            case "acc_display_graph" -> "Graph";
            case "acc_display_plotter" -> "Plotter";
            case "acc_display_external" -> "External";
            case "acc_display_camera_source" -> "Camera";
            case "acc_display_crn" -> "ACC Display Ship Information";
            case "acc_display_shipping_information" -> "ACC Display Shipping Information";
            case "acc_display_compute_temperature" -> "Compute Temperature";
            case "acc_display_scm_information" -> "ACC Display SCM Information";
            default -> "ACC";
        };
        return typeTotal > 1 ? base + " " + typeIndex : base;
    }

    // Check if this is a display widget node
    private static boolean isDisplayWidgetNode(AdvancedGraphDocument.Node node) {
        return node != null && ("acc_display_widget".equals(node.type())
                || "acc_hologram_widget".equals(node.type()));
    }

    // Get the source graph revision
    private static int sourceGraphRevision(ListTag sources) {
        for (int idx = 0; idx < sources.size(); idx++) {
            CompoundTag frame = sources.getCompound(idx).getCompound("Frame");
            if (frame.contains("GraphRevision", Tag.TAG_INT)) {
                return frame.getInt("GraphRevision");
            }
        }
        return Integer.MIN_VALUE;
    }

    // Put the content layout
    private static void putContentLayout(
            CompoundTag frame,
            AdvancedGraphDocument.Node node,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs
    ) {
        frame.putString("ContentNode", node.id());
        frame.putDouble("ContentX", runtimeValue(node, "x", inputs, outputs, 0.0D));
        frame.putDouble("ContentY", runtimeValue(node, "y", inputs, outputs, 0.0D));
        frame.putDouble("ContentWidth", Math.max(1.0D,
                runtimeValue(node, "width", inputs, outputs, 320.0D)));
        frame.putDouble("ContentHeight", Math.max(1.0D,
                runtimeValue(node, "height", inputs, outputs, 180.0D)));
        frame.putDouble("ContentScale", Math.max(0.01D,
                runtimeValue(node, "scale", inputs, outputs, 1.0D)));
        frame.putDouble("ContentRotation",
                runtimeValue(node, "rotation", inputs, outputs, 0.0D));
    }

    // Get the runtime value
    static double runtimeValue(
            AdvancedGraphDocument.Node node,
            String port,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs,
            double fallback
    ) {
        AdvancedGraphDocument.Value val = outputs.get(node.id() + ":" + port);
        if (val == null) {
            val = inputs.get(node.id() + ":" + port);
        }
        if (val == null) {
            CompoundTag stored = node.data().getCompound("Defaults").getCompound(port);
            if (!stored.isEmpty()) {
                val = new AdvancedGraphDocument.Value(
                        stored.getString("Type"), stored.getCompound("Payload"));
            }
        }
        if (val == null || !Double.isFinite(val.asNumber())) {
            return fallback;
        }
        return val.asNumber();
    }

    // Get the runtime string
    static String runtimeString(
            AdvancedGraphDocument.Node node,
            String port,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs,
            String fallback
    ) {
        AdvancedGraphDocument.Value val = outputs.get(node.id() + ":" + port);
        if (val == null) {
            val = inputs.get(node.id() + ":" + port);
        }
        if (val == null) {
            CompoundTag stored = node.data().getCompound("Defaults").getCompound(port);
            if (!stored.isEmpty()) {
                val = new AdvancedGraphDocument.Value(
                        stored.getString("Type"), stored.getCompound("Payload"));
            }
        }
        return val == null ? fallback : val.asString();
    }

    // Populate the CRN frame
    static void populateCrnFrame(
            CompoundTag frame,
            ControlComputer controller,
            AdvancedGraphDocument.Node node,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs
    ) {
        String displayMode = node.data().getString("DisplayMode");
        String mode = displayMode.isBlank()
                ? ShipInformationDisplayModes.DEFAULT
                : ShipInformationDisplayModes.normalize(displayMode);
        frame.putString("Mode", mode);
        frame.put("CrnData", controller.controlShippingData());
        if (AdvancedGraphCatalog.isCrnStaticTextMode(mode)) {
            frame.putString("Text", runtimeString(node, "text", inputs, outputs, ""));
        }
    }

    // Keep the legacy CRN node and the explicit new shipping node equivalent.
    static boolean isShippingInformationNode(@Nullable AdvancedGraphDocument.Node node) {
        return node != null && ("acc_display_crn".equals(node.type())
                || "acc_display_shipping_information".equals(node.type()));
    }

    // Populate the selected server-authoritative SCM metrics as a CRN rich-text
    // presentation. This deliberately uses the existing ship-information
    // display state so the normal display chooser and network arbitration work.
    static void populateScmFrame(
            CompoundTag frame,
            ControlComputer controller,
            AdvancedGraphDocument.Node node,
            Map<String, AdvancedGraphDocument.Value> inputs,
            Map<String, AdvancedGraphDocument.Value> outputs
    ) {
        frame.putString("Mode", "static_text/rich_text");
        frame.put("CrnData", controller.controlShippingData());
        List<String> lines = new ArrayList<>();
        if (scmMetricEnabled(node, inputs, outputs, "show_status")) {
            lines.add("Status: " + endpointShipValue(controller, "status").asString());
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_ready")) {
            lines.add("Ready: " + endpointShipValue(controller, "ready").asString());
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_initialization")) {
            lines.add("Initialization: " + scmNumber(controller, "progress") + "%");
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_mass")) {
            lines.add("Mass: " + scmNumber(controller, "mass"));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_weight")) {
            lines.add("Weight: " + scmNumber(controller, "weight"));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_facing")) {
            lines.add("Facing: " + endpointShipValue(controller, "facing").asString());
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_center_of_mass")) {
            lines.add("Center mass: " + scmVector(controller, "center_of_mass"));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_center_of_lift")) {
            lines.add("Center lift: " + scmVector(controller, "center_of_lift"));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_position")) {
            lines.add("Position: " + scmVector(controller, ""));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_velocity")) {
            lines.add("Velocity: " + scmVector(controller, "velocity"));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_speed")) {
            lines.add("Speed: " + scmNumber(controller, "speed"));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_angular_velocity")) {
            lines.add("Angular velocity: " + scmVector(controller, "angular_velocity"));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_orientation")) {
            lines.add("Yaw/Pitch/Roll: " + scmNumber(controller, "yaw") + " / "
                    + scmNumber(controller, "pitch") + " / " + scmNumber(controller, "roll"));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_collision")) {
            lines.add("Collision: " + scmNumber(controller, "nearest_collision_distance")
                    + " (scan " + scmNumber(controller, "collision_scan_range") + ")");
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_navigation")) {
            lines.add("Navigation distance: " + scmNumber(controller, "navigation_target_distance"));
        }
        if (scmMetricEnabled(node, inputs, outputs, "show_inertia")) {
            lines.add("Inertia: " + endpointShipValue(controller, "inertia_tensor").asString());
        }
        frame.putString("Text", lines.isEmpty() ? "No SCM metrics selected" : String.join("\n", lines));
    }

    private static boolean scmMetricEnabled(AdvancedGraphDocument.Node node,
                                            Map<String, AdvancedGraphDocument.Value> inputs,
                                            Map<String, AdvancedGraphDocument.Value> outputs,
                                            String port) {
        AdvancedGraphDocument.Value value = outputs.get(node.id() + ":" + port);
        if (value == null) value = inputs.get(node.id() + ":" + port);
        if (value == null) {
            CompoundTag stored = node.data().getCompound("Defaults").getCompound(port);
            if (!stored.isEmpty()) value = new AdvancedGraphDocument.Value(
                    stored.getString("Type"), stored.getCompound("Payload"));
        }
        return value != null && value.asBoolean();
    }

    private static String scmNumber(ControlComputer controller, String port) {
        double value = endpointShipValue(controller, port).asNumber();
        return Double.isFinite(value) ? String.format(java.util.Locale.ROOT, "%.2f", value) : "-";
    }

    private static String scmVector(ControlComputer controller, String prefix) {
        String x = prefix.isBlank() ? "x" : prefix + "_x";
        String y = prefix.isBlank() ? "y" : prefix + "_y";
        String z = prefix.isBlank() ? "z" : prefix + "_z";
        return "(" + scmNumber(controller, x) + ", " + scmNumber(controller, y)
                + ", " + scmNumber(controller, z) + ")";
    }

    // Forward the ship information source
    static void forwardShipInformationSource(CompoundTag frame, CompoundTag sourceFrame) {
        if (frame == null || sourceFrame == null || sourceFrame.isEmpty()) {
            return;
        }
        ListTag sourceLines = sourceFrame.getList("Lines", Tag.TAG_STRING);
        if (sourceLines.isEmpty()) {
            return;
        }
        frame.put("DataLines", sourceLines.copy());
        String src = sourceFrame.getString("Source");
        if (!src.isBlank()) {
            frame.putString("DataSource", src);
        }
        if (AdvancedGraphCatalog.isCrnStaticTextMode(frame.getString("Mode"))
                && frame.getString("Text").isBlank()) {
            List<String> lines = new ArrayList<>();
            for (int idx = 0; idx < sourceLines.size(); idx++) {
                lines.add(sourceLines.getString(idx));
            }
            frame.putString("Text", String.join("\n", lines));
        }
    }

    // Refresh the ctrl external source
    private void refreshCtrlExternalSource(CompoundTag src) {
        if (controller == null || controller.isRemoved()) {
            return;
        }
        CompoundTag frame = src.getCompound("Frame");
        if (!"external".equals(frame.getString("State"))) {
            return;
        }
        String contentNodeId = frame.getString("ContentNode");
        if (contentNodeId.isBlank()) {
            return;
        }
        AdvancedGraphDocument.Node node = endpointGraph(controller).nodes().stream()
                .filter(candidate -> contentNodeId.equals(candidate.id())
                        && ("acc_display_external".equals(candidate.type())
                        || "acc_display_camera_source".equals(candidate.type())))
                .findFirst().orElse(null);
        if (node == null) {
            return;
        }
        CompoundTag selectedSource = frame.contains("ExternalSourceData")
                ? frame.getCompound("ExternalSourceData") : node.data().getCompound("SourceData");
        var layout = com.rieno.gadgetsandgizmos.lib.display.DisplayContentLayout.resolve(
                frame.getDouble("ContentX"), frame.getDouble("ContentY"), frame.getDouble("ContentWidth"),
                frame.getDouble("ContentHeight"), frame.getDouble("ContentScale"), frame.getDouble("ContentRotation"),
                320, 180, surfacePixelWidth(), contentPixelHeight());
        frame.put("External", externalFrame(node, selectedSource, layout.width(), layout.height()));
        src.put("Frame", frame);
    }

    // Enforce the selected camera source on the server
    private CompoundTag externalFrame(AdvancedGraphDocument.Node node, CompoundTag src, int width, int height){
        if(!"acc_display_camera_source".equals(node.type())) return externalSourceFrame(node, src, width, height);
// Consumer integration: display_AccDisplayBlockEntity_8
        if(BoundGlassesCamera.pairId(src) != null){
            CompoundTag wearable = BoundGlassesCamera.frame(boundController(), src);
            return wearable.isEmpty() ? unavailableExternalFrame("Bound glasses are not being worn") : wearable;
        }
// End consumer integration: display_AccDisplayBlockEntity_8
        if(level == null || !src.contains("BlockPos")) return unavailableExternalFrame("Select a camera source");
        BlockEntity source = linkedExternalSource(node, src);
        return source instanceof com.rieno.gadgetsandgizmos.lib.view.GraphViewSource camera ? camera.displayFrame()
                : unavailableExternalFrame("Camera source is unavailable");
    }

    // Get the external frame
    private CompoundTag externalSourceFrame(AdvancedGraphDocument.Node node, CompoundTag src, int width, int height) {
        if (level == null) {
            return unavailableExternalFrame("Display source is unavailable");
        }
        if(com.rieno.gadgetsandgizmos.lib.display.VirtualDisplaySources.isReference(src)){
            CompoundTag frame = com.rieno.gadgetsandgizmos.lib.display.VirtualDisplaySources.frame(level.getServer(), src, width, height);
            return frame.isEmpty() ? unavailableExternalFrame("Terminal unavailible, use \"terminal.attach()\" to enable it") : frame;
        }
        if (!src.contains("BlockPos")) {
            CompoundTag adjacent = adjacentExternalFrame(width, height);
            return adjacent.isEmpty()
                    ? unavailableExternalFrame("Select an adapter or place a display beside a source")
                    : adjacent;
        }
        BlockEntity blockEntity = linkedExternalSource(node, src);
// Consumer integration: display_AccDisplayBlockEntity_10
        if (blockEntity instanceof UniversalDisplayAdapterBlockEntity adapter) {
            adapter.configureDisplaySize(width, height);
            CompoundTag external = adapter.externalFrame();
            return external.isEmpty()
                    ? unavailableExternalFrame("Waiting for display source") : external;
        }
// End consumer integration: display_AccDisplayBlockEntity_10
        AccDisplaySource displaySource = AccDisplaySourceRegistry.source(blockEntity);
        if (displaySource != null) {
            CompoundTag external = displaySource.frame(blockEntity, width, height);
            return external == null || external.isEmpty()
                    ? unavailableExternalFrame("Waiting for display source") : external.copy();
        }
        return unavailableExternalFrame("Display source is unavailable");
    }

    // Handle external display interaction
    private boolean interactExternal(AdvancedGraphDocument.Node node, ScreenPoint point,
                                     int mouseButton) {
// Consumer integration: display_AccDisplayBlockEntity_11
        UniversalDisplayAdapterBlockEntity adapter = externalAdapter(node);
        if (adapter != null) return adapter.interact(point.x(), point.y(), mouseButton);
// End consumer integration: display_AccDisplayBlockEntity_11
        BlockEntity external = externalSource(node);
        AccDisplaySource displaySource = AccDisplaySourceRegistry.source(external);
        return displaySource != null && displaySource.interact(external, point.x(), point.y(), mouseButton);
// Consumer integration: display_AccDisplayBlockEntity_12
    }

    // Get the external adapter
    private @Nullable UniversalDisplayAdapterBlockEntity externalAdapter(
            AdvancedGraphDocument.Node node) {
        CompoundTag src = selectedExternalSourceData(node);
        if (level != null && src.contains("BlockPos")) {
            BlockEntity blockEntity = linkedExternalSource(node, src);
            return blockEntity instanceof UniversalDisplayAdapterBlockEntity adapter ? adapter : null;
        }
        BlockEntity adjacent = adjacentExternalSource();
        return adjacent instanceof UniversalDisplayAdapterBlockEntity adapter ? adapter : null;
// End consumer integration: display_AccDisplayBlockEntity_12
    }

    // Get the external source
    private @Nullable BlockEntity externalSource(AdvancedGraphDocument.Node node) {
        CompoundTag src = selectedExternalSourceData(node);
        if (level != null && src.contains("BlockPos")) {
            return linkedExternalSource(node, src);
        }
        return adjacentExternalSource();
    }

    // Resolve the support behind a saved linker plane
    private @Nullable BlockEntity linkedExternalSource(AdvancedGraphDocument.Node node, CompoundTag src) {
        if (level == null || !src.contains("BlockPos")) return null;
        var owner = boundController();
        if(owner instanceof BlockEntity entity && com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.resolve(
                entity, this.level.dimension().location().toString()) == null) return null;
        Level level = owner instanceof BlockEntity entity
                ? com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.resolve(entity, src.getString("Dimension"))
                : com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.resolve(this.level, src.getString("Dimension"));
        if(level == null) return null;
        java.util.UUID subLevelId = src.hasUUID("SubLevelId") ? src.getUUID("SubLevelId") : null;
        BlockPos pos = BlockPos.of(src.getLong("BlockPos"));
        BlockEntity direct = BlockEntityLookupApi.findLoadedExact(level, subLevelId, pos);
        if(direct != null && direct.isRemoved()) direct = null;
// Consumer integration: display_AccDisplayBlockEntity_13
        if (direct instanceof UniversalDisplayAdapterBlockEntity
                || AccDisplaySourceRegistry.source(direct) != null) return direct;
// End consumer integration: display_AccDisplayBlockEntity_13
        if (!com.rieno.gadgetsandgizmos.lib.control.ControllerLinkers.isPlane(src.getString("BlockId"))
                && !ContraptionNetworkLinkerData.isFaceProxyId(src.getString("NodeId"))) return direct;
        ControllerDiscoveryNode target = ControllerDiscoveryNode.fromTag(src);
        if (target == null) return direct;
        Direction face = target.nodeId().equals(node.data().getString("Source"))
                ? Direction.byName(node.data().getString("SourceFace")) : null;
        if(face == null) face = Direction.byName(node.data()
                .getCompound(AdvancedGraphCatalog.DATA_TARGET_FACES_TAG).getString(target.nodeId()));
        if(face == null){
            for(var option : ContraptionNetworkLinkerData.faceOptionsForNode(target)){
                BlockEntity support = BlockEntityLookupApi.findLoadedBehindFace(level, subLevelId, pos, option.face());
// Consumer integration: display_AccDisplayBlockEntity_14
                if(support instanceof UniversalDisplayAdapterBlockEntity
                        || AccDisplaySourceRegistry.source(support) != null) return support;
// End consumer integration: display_AccDisplayBlockEntity_14
            }
            return direct;
        }
        boolean faceAvailable = false;
        for(var option : ContraptionNetworkLinkerData.faceOptionsForNode(target)){
            if(option.face() == face){ faceAvailable = true; break; }
        }
        if(!faceAvailable) return null;
        return BlockEntityLookupApi.findLoadedBehindFace(level, subLevelId, pos, face);
    }

    // Share target precedence with controller registration and display source selection
    static CompoundTag targetData(AdvancedGraphDocument.Node node, @Nullable AdvancedGraphDocument.Value target) {
        if("acc_display_compute_module_stats".equals(node.type())) return node.data().getCompound("TargetData").copy();
        return GraphTargetSelection.resolveBinding(node.data().getCompound("TargetData"),
                target == null ? null : target.type(), target == null ? null : target.payload());
    }

    // Use the wired source, then the node's saved source
    static CompoundTag externalSourceData(AdvancedGraphDocument.Node node,
            Map<String, AdvancedGraphDocument.Value> inputs) {
        AdvancedGraphDocument.Value source = inputs.get(node.id() + ":source");
        return GraphTargetSelection.resolveBinding(node.data().getCompound("SourceData"),
                source == null ? null : source.type(), source == null ? null : source.payload());
    }

    // Read the source used by the current presentation
    private CompoundTag selectedExternalSourceData(AdvancedGraphDocument.Node node) {
        if (node.id().equals(displayFrame.getString("ContentNode"))
                && displayFrame.contains("ExternalSourceData", Tag.TAG_COMPOUND)) {
            return displayFrame.getCompound("ExternalSourceData");
        }
        return node.data().getCompound("SourceData");
    }

    // Get the adjacent external frame
    private CompoundTag adjacentExternalFrame(int width, int height) {
        BlockEntity src = adjacentExternalSource();
// Consumer integration: display_AccDisplayBlockEntity_15
        if (src instanceof UniversalDisplayAdapterBlockEntity adapter) {
            adapter.configureDisplaySize(width, height);
            return adapter.externalFrame();
        }
// End consumer integration: display_AccDisplayBlockEntity_15
        AccDisplaySource displaySource = AccDisplaySourceRegistry.source(src);
        if (displaySource != null) {
            CompoundTag frame = displaySource.frame(src, width, height);
            return frame == null ? new CompoundTag() : frame.copy();
        }
        return new CompoundTag();
    }

    // Get the adjacent adapter frame
    private CompoundTag adjacentAdapterFrame() {
// Consumer integration: display_AccDisplayBlockEntity_16
        BlockEntity src = adjacentAdapter();
        if (!(src instanceof UniversalDisplayAdapterBlockEntity adapter)) {
            return new CompoundTag();
        }
        adapter.configureDisplaySize(
                surfacePixelWidth(), surfacePixelHeight());
        return adapter.accDisplayFrame();
// End consumer integration: display_AccDisplayBlockEntity_16
    }

    // Get the adjacent adapter
    private @Nullable BlockEntity adjacentAdapter() {
// Consumer integration: display_AccDisplayBlockEntity_17
        if (level == null) return null;
        for (int y = 0; y < networkHeight(); y++) {
            for (int x = 0; x < networkWidth(); x++) {
                BlockPos displayPos = worldPosition.below(y).relative(screenRight(), x);
                for (Direction dir : Direction.values()) {
                    BlockEntity candidate = level.getBlockEntity(displayPos.relative(dir));
                    if (candidate instanceof UniversalDisplayAdapterBlockEntity) return candidate;
                }
            }
        }
        return null;
    }

    // Get the smart tablet source
    public @Nullable DiagnosticTabletBlockEntity diagnosticTabletSource() {
        if (level == null) return null;
        for (int y = 0; y < networkHeight(); y++) {
            for (int x = 0; x < networkWidth(); x++) {
                BlockPos displayPos = worldPosition.below(y).relative(screenRight(), x);
                for (Direction dir : Direction.values()) {
                    BlockEntity candidate = level.getBlockEntity(displayPos.relative(dir));
                    if (candidate instanceof DiagnosticTabletBlockEntity tablet) {
                        return tablet;
                    }
                }
            }
        }
// End consumer integration: display_AccDisplayBlockEntity_17
        return null;
    }

    // Get the adjacent external source
    private @Nullable BlockEntity adjacentExternalSource() {
        if (level == null) return null;
        for (int y = 0; y < networkHeight(); y++) {
            for (int x = 0; x < networkWidth(); x++) {
                BlockPos displayPos = worldPosition.below(y).relative(screenRight(), x);
                for (Direction dir : Direction.values()) {
                    BlockEntity candidate = level.getBlockEntity(displayPos.relative(dir));
// Consumer integration: display_AccDisplayBlockEntity_18
                    if (candidate instanceof UniversalDisplayAdapterBlockEntity || AccDisplaySourceRegistry.isSource(candidate)) {
// End consumer integration: display_AccDisplayBlockEntity_18
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    // Get the unavailable external frame
    private static CompoundTag unavailableExternalFrame(String msg) {
        CompoundTag frame = new CompoundTag();
        frame.putString("Format", "text");
        ListTag lines = new ListTag();
        lines.add(net.minecraft.nbt.StringTag.valueOf(msg));
        frame.put("Lines", lines);
        frame.putInt("Width", Math.max(1, msg.length()));
        frame.putInt("Height", 1);
        return frame;
    }

    // Check if the graph node targets this display
    public boolean targetsThisDisplay(AdvancedGraphDocument.Node node) {
        return node != null && targetsThisDisplay(node, value(node.id(), "target"));
    }

    private boolean targetsThisDisplay(AdvancedGraphDocument.Node node, @Nullable AdvancedGraphDocument.Value runtimeTarget){
        String previewNode = portableNodeId == null ? displayFrame.getString(DisplayFrameEnvelope.PREVIEW_NODE_KEY) : portableNodeId;
        if(!previewNode.isBlank()) return node != null && previewNode.equals(node.id()) && portableOutput(node);
        if(node != null && "acc_hologram_widget".equals(node.type())) return false;
        if (node == null) {
            return false;
        }
        CompoundTag target = targetData(node, runtimeTarget);
        if (!target.contains("BlockPos")) {
            return false;
        }
        if(!target.getString("Dimension").isBlank()
                && !target.getString("Dimension").equals(level.dimension().location().toString())) return false;
        java.util.UUID ownSubLevel = SimulatedHelper.getContainingSubLevelId(this);
        java.util.UUID targetSubLevel = target.hasUUID("SubLevelId")
                ? target.getUUID("SubLevelId") : null;
        if (!java.util.Objects.equals(ownSubLevel, targetSubLevel)) {
            return false;
        }
        BlockPos targetPos = BlockPos.of(target.getLong("BlockPos"));
        ControllerDiscoveryNode linked = com.rieno.gadgetsandgizmos.lib.control.ControllerLinkers.isPlane(target.getString("BlockId"))
                || ContraptionNetworkLinkerData.isFaceProxyId(target.getString("NodeId")) ? ControllerDiscoveryNode.fromTag(target) : null;
        Direction face = linked == null ? null
                : AdvancedContraptionControllerBlockEntity.selectedDataTargetFace(node, linked);
        BlockPos linkedSupport = face == null ? null : targetPos.relative(face.getOpposite());
        for (int y = 0; y < networkHeight(); y++) {
            for (int x = 0; x < networkWidth(); x++) {
                BlockPos displayPos = worldPosition.below(y).relative(screenRight(), x);
                if (displayPos.equals(targetPos) || displayPos.equals(linkedSupport)) return true;
            }
        }
        return false;
    }

    // Store the screen point
    private record ScreenPoint(double x, double y) {
    }

    // Write the ACC display
    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider provider, boolean clientPacket) {
        super.write(tag, provider, clientPacket);
        writeDisplayMetadata(tag);
        if (clientPacket) {
            tag.put("AccDisplayFrame", displayFrame.copy());
            deferLargeClientFrame(tag);
        }
    }

    // Keep bulk frames outside vanilla block and chunk NBT packets
    private static void deferLargeClientFrame(CompoundTag tag){
        if(tag.sizeInBytes() <= com.rieno.gadgetsandgizmos.lib.network.BlockEntitySnapshotChannel.INLINE_BYTES) return;
        tag.putInt("DeferredGraphRevision", tag.getCompound("AccDisplayFrame").getInt("GraphRevision"));
        tag.remove("AccDisplayFrame");
        com.rieno.gadgetsandgizmos.lib.network.BlockEntitySnapshotChannel.defer(tag);
    }

    // Supply a full baseline only through the bounded snapshot transport
    @Override
    public CompoundTag clientSnapshot(HolderLookup.Provider provider){
        CompoundTag tag = new CompoundTag();
        super.write(tag, provider, true);
        writeDisplayMetadata(tag);
        tag.put("AccDisplayFrame", displayFrame.copy());
        return tag;
    }

    // Preserve later value deltas when an older full frame finishes transferring
    public void applyClientSnapshot(CompoundTag tag, HolderLookup.Provider provider){
        if(level == null || !level.isClientSide) return;
        CompoundTag incoming = tag.getCompound("AccDisplayFrame");
        if(expectedClientGraphRevision != Integer.MIN_VALUE && expectedClientGraphRevision != incoming.getInt("GraphRevision")) return;
        clientSnapshotPending = false;
        if(incoming.getInt("GraphRevision") == displayFrame.getInt("GraphRevision")
                && incoming.getLong("ValuesRevision") < displayFrame.getLong("ValuesRevision")
                && incoming.contains("widgets".equals(incoming.getString("Mode")) ? "Widgets" : "Graph", Tag.TAG_COMPOUND)){
            CompoundTag frame = displayFrame.copy();
            String layout = "widgets".equals(incoming.getString("Mode")) ? "Widgets" : "Graph";
            frame.put(layout, incoming.getCompound(layout));
            if(!clientValuesComplete){
                var vals = tagValues(incoming.getCompound("Values"));
                var merged = clientSnapshotValues.merge(incoming.getInt("GraphRevision"), incoming.getLong("ValuesRevision"), vals);
                CompoundTag values = new CompoundTag(); merged.forEach(values::put);
                frame.put("Values", values);
            }
            displayFrame = frame;
            clientValuesComplete = true;
            clientSnapshotValues.clear();
            return;
        }
        readClient(tag, provider);
    }

    // Borrow detached packet values for the temporary baseline overlay
    private static Map<String, Tag> tagValues(CompoundTag tag){
        Map<String, Tag> res = new java.util.LinkedHashMap<>();
        for(String key : tag.getAllKeys()) res.put(key, tag.get(key));
        return res;
    }

    // Keep full and incremental packets on the same display configuration
    private void writeDisplayMetadata(CompoundTag tag){
        tag.putString("AccDisplayMode", configuredDisplayMode);
        tag.putString("AccDisplayShipInformationMode", shipInformationDisplayMode);
        tag.putBoolean("AccDisplayShipInformationModeConfigured",
                shipInformationModeConfigured);
        tag.putString("AccDisplaySelectedSource", activeSourceId);
        tag.putDouble(DisplayTextScale.KEY, linkedTextScale);
    }

    // Create the display update packet
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this,
                (ignored, registryAccess) -> writeIncrementalUpdate(registryAccess));
    }

    // Write the incremental update
    protected CompoundTag writeIncrementalUpdate(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        super.write(tag, provider, true);
        writeDisplayMetadata(tag);
        int graphRevision = displayFrame.getInt("GraphRevision");
        boolean canSendDelta = "graph".equals(displayFrame.getString("State"))
                && !forceFullGraphSync && graphRevision == lastNetworkGraphRevision
                && lastNetworkGraphFrame && displayFrame.contains("ValuesRevision");
        CompoundTag packetFrame = canSendDelta
                ? CompoundTagCopies.copyExcept(displayFrame, Set.of("Graph", "Widgets", "Values")) : displayFrame.copy();
        tag.put("AccDisplayFrame", packetFrame);
        if ("graph".equals(packetFrame.getString("State"))) {
            int revision = packetFrame.getInt("GraphRevision");
            if (!canSendDelta) {
                forceFullGraphSync = false;
                lastNetworkGraphRevision = revision;
            } else {
                var changes = controllerValueChanges.changesSince(lastNetworkValueRevision);
                CompoundTag currentValues = displayFrame.getCompound("Values");
                CompoundTag changedValues = new CompoundTag();
                ListTag removedValues = new ListTag();
                if(changes.full()){
                    packetFrame.put("Values", currentValues.copy());
                }else{
                    for(String key : changes.keys()){
                        Tag val = currentValues.get(key);
                        if(val == null) removedValues.add(net.minecraft.nbt.StringTag.valueOf(key));
                        else changedValues.put(key, val.copy());
                    }
                    packetFrame.putBoolean("ValueDelta", true);
                    packetFrame.put("Values", changedValues);
                    if(!removedValues.isEmpty()) packetFrame.put("RemovedValues", removedValues);
                }
            }
        }
        lastNetworkGraphFrame = "graph".equals(displayFrame.getString("State"));
        lastNetworkValueRevision = controllerValueChanges.revision();
        deferLargeClientFrame(tag);
        return tag;
    }

    // Read the ACC display
    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider provider, boolean clientPacket) {
        super.read(tag, provider, clientPacket);
        if(clientPacket && com.rieno.gadgetsandgizmos.lib.network.BlockEntitySnapshotChannel.isDeferred(tag)){
            clientSnapshotPending = true;
            expectedClientGraphRevision = tag.getInt("DeferredGraphRevision");
            requestClientSnapshot();
        }
        networkGeometryDirty = true;
        if(clientPacket && !com.rieno.gadgetsandgizmos.lib.nbt.BlockEntitySnapshots.isInitializing(this))
            displayTopologyChanged(level, worldPosition);
        activeSourceId = tag.getString("AccDisplaySelectedSource");
        linkedTextScale = DisplayTextScale.read(tag);
        String legacyMode = tag.getString("AccDisplayMode");
        configuredDisplayMode = normalizeDisplaySourceMode(legacyMode);
        if (tag.contains("AccDisplayShipInformationMode", Tag.TAG_STRING)) {
            shipInformationDisplayMode = normalizeDisplayMode(
                    tag.getString("AccDisplayShipInformationMode"));
            shipInformationModeConfigured = tag.getBoolean(
                    "AccDisplayShipInformationModeConfigured");
        } else if (ShipInformationDisplayModes.contains(legacyMode)) {
            shipInformationDisplayMode = normalizeDisplayMode(legacyMode);
            shipInformationModeConfigured = true;
            configuredDisplayMode = "ship_information";
        } else {
            shipInformationDisplayMode = ShipInformationDisplayModes.DEFAULT;
            shipInformationModeConfigured = "ship_information".equals(legacyMode);
        }
        if (clientPacket && tag.contains("AccDisplayFrame", Tag.TAG_COMPOUND)) {
            CompoundTag incoming = tag.getCompound("AccDisplayFrame").copy();
            if(incoming.getInt("GraphRevision") != displayFrame.getInt("GraphRevision")){
                clientSnapshotValues.clear();
                clientValuesComplete = false;
            }
            expectedClientGraphRevision = incoming.getInt("GraphRevision");
            if (incoming.getBoolean("ValueDelta")) {
                if(!clientValuesComplete){
                    Set<String> removed = new java.util.HashSet<>();
                    incoming.getList("RemovedValues", Tag.TAG_STRING).forEach(val -> removed.add(val.getAsString()));
                    clientSnapshotValues.record(incoming.getInt("GraphRevision"), incoming.getLong("ValuesRevision"),
                            tagValues(incoming.getCompound("Values")), removed);
                }
                CompoundTag mergedValues = displayFrame.getCompound("Values").copy();
                CompoundTag changedValues = incoming.getCompound("Values");
                for (String key : changedValues.getAllKeys()) {
                    mergedValues.put(key, changedValues.get(key).copy());
                }
                ListTag removedValues = incoming.getList("RemovedValues", Tag.TAG_STRING);
                for (int idx = 0; idx < removedValues.size(); idx++) {
                    mergedValues.remove(removedValues.getString(idx));
                }
                incoming.put("Values", mergedValues);
                incoming.remove("ValueDelta");
                incoming.remove("RemovedValues");
            }else{
                clientValuesComplete = true;
                clientSnapshotValues.clear();
            }
            if (!"widgets".equals(incoming.getString("Mode")) && "graph".equals(incoming.getString("State"))
                    && !incoming.contains("Graph", Tag.TAG_COMPOUND)
                    && displayFrame.contains("Graph", Tag.TAG_COMPOUND)) {
                incoming.put("Graph", displayFrame.getCompound("Graph"));
            }
            if("widgets".equals(incoming.getString("Mode")) && !incoming.contains("Widgets", Tag.TAG_COMPOUND)
                    && incoming.getInt("GraphRevision") == displayFrame.getInt("GraphRevision")
                    && displayFrame.contains("Widgets", Tag.TAG_COMPOUND)) incoming.put("Widgets", displayFrame.getCompound("Widgets"));
            displayFrame = incoming;
        }
    }

    // Start a deferred fetch after both initial chunk loading and ordinary update packets
    private void requestClientSnapshot(){
        if(!clientSnapshotPending || level == null || !level.isClientSide) return;
        long now = level.getGameTime();
        if(lastClientSnapshotRequest != Long.MIN_VALUE && now >= lastClientSnapshotRequest && now - lastClientSnapshotRequest < 10) return;
        lastClientSnapshotRequest = now;
        com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.DISPLAY_DATA.request(
                MenuConfigTarget.of(worldPosition, SimulatedHelper.getContainingSubLevelId(this)), level.dimension().location());
    }
}
