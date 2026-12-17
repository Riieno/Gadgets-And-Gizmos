package com.rieno.gadgetsandgizmos.neoforge.network;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerMenu;
import com.rieno.gadgetsandgizmos.content.ControllerManifestStore;
import com.rieno.gadgetsandgizmos.content.NotationDraftStore;
import com.rieno.gadgetsandgizmos.content.ScmConfigurationProfile;
import com.rieno.gadgetsandgizmos.content.ShipPermissions;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy;
import com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi;
import com.rieno.gadgetsandgizmos.lib.scm.ScmOrientation;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphValidator;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuBackedBlockEntityResolver;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import com.rieno.gadgetsandgizmos.neoforge.PublicGraphShareService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

// Apply one validated ACC graph edit against the revision the player actually opened
public record AdvancedContraptionControllerGraphPayload(MenuConfigTarget target, String action, int expectedRevision,
                                                        CompoundTag graph, String argument, long requestId)
        implements CustomPacketPayload {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final Type<AdvancedContraptionControllerGraphPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "advanced_contraption_controller_graph"));
    public static final net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf, AdvancedContraptionControllerGraphPayload> STREAM_CODEC =
            net.minecraft.network.codec.StreamCodec.of(AdvancedContraptionControllerGraphPayload::encode,
                    AdvancedContraptionControllerGraphPayload::decode);

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the type
    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Handle the advanced contraption controller graph
    public static void handle(AdvancedContraptionControllerGraphPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.rieno.gadgetsandgizmos.lib.graph.edit.PrivilegedGraphEdits.run(
                context.player() instanceof ServerPlayer player ? player : null, () -> {
            // ------------------------------------TARGET RESOLUTION------------------------------------
            if("lua_files".equals(payload.action()) && "preview_close".equals(payload.graph().getString("Action"))
                    && context.player() instanceof ServerPlayer player){
                if(net.neoforged.fml.ModList.get().isLoaded("computercraft"))
                    com.rieno.gadgetsandgizmos.compat.computercraft.ComputerCraftControllerFiles.closePreview(player, payload.graph().getString("PreviewId"));
                com.rieno.gadgetsandgizmos.lib.script.ScriptFilePreviews.close(player, payload.graph().getString("PreviewId"));
                return;
            }
            boolean closingSave = "save_apply_close".equals(payload.action());
            AnalogueContraptionControllerBlockEntity resolved = closingSave
                    ? MenuBackedBlockEntityResolver.resolveOpenMenu(
                    context, payload.target(), AdvancedContraptionControllerMenu.class,
                    AnalogueContraptionControllerBlockEntity.class)
                    : MenuBackedBlockEntityResolver.resolve(
                    context, payload.target(), AdvancedContraptionControllerMenu.class,
                    AnalogueContraptionControllerBlockEntity.class);
            if (resolved == null && context.player() instanceof ServerPlayer player
                    && payload.target() != null && payload.target().subLevelId() != null
                    && ("notation_open".equals(payload.action())
                    || "notation_refresh".equals(payload.action()))) {
                var loaded = com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper
                        .findLoadedBlockEntityExact(player.serverLevel(),
                                payload.target().subLevelId(), payload.target().pos());
                if (loaded instanceof AdvancedContraptionControllerBlockEntity controller) {
                    resolved = controller;
                }
            }
            if (!(resolved instanceof AdvancedContraptionControllerBlockEntity controller)) {
                sendGraphActionResult(context, payload.target(), payload.requestId(), false,
                        "Controller is No Longer Available", -1, isSaveAction(payload.action()), false, List.of());
                return;
            }
            if(context.player() instanceof ServerPlayer player
                    && (!ShipPermissions.allows(player, controller, ShipPermission.ACC_GRAPH)
                    || !WorldAccessPolicy.canAccessLocal(player, com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.serverLevel(controller.getLevel()),
                    SableLevelApi.containingId(controller), controller.getBlockPos()))){
                sendGraphActionResult(context, payload.target(), payload.requestId(), false,
                        "Ship graph permission denied", -1, false, false, List.of());
                return;
            }
            boolean persistPortable = false;
            if(!payload.action().startsWith("lua_") && !payload.action().startsWith("target_preview")
                    && !"target_schema".equals(payload.action()) && !payload.action().startsWith("function_disk_") && context.player() instanceof ServerPlayer player){
                com.rieno.gadgetsandgizmos.compat.flightcontrol.FlightControlCompatibility.author(controller, player);
            }
            // ------------------------------------DRAFTS / VALIDATION------------------------------------
            if(payload.action().startsWith("scm_") && payload.graph().getBoolean("ResetScmState")
                    && context.player().containerMenu instanceof AdvancedContraptionControllerMenu menu
                    && menu.getMenuConfigTargetBlockEntity() == controller) menu.resetScmPublication();
            switch (payload.action()) {
                case "storage_networks_open" -> {
                    if(context.player() instanceof ServerPlayer player && controller.storageNetworkEditorAvailable()){
                        CompoundTag snapshot = controller.storageNetworksSnapshot(); snapshot.putBoolean("StorageNetworkEditor", true);
                        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerStoredTargetsPayload(payload.target(), snapshot));
                    }
                }
                case "storage_networks_save" -> {
                    boolean saved = controller.updateStorageNetworks(payload.graph());
                    sendGraphActionResult(context, payload.target(), payload.requestId(), saved,
                            saved ? "Storage networks saved" : "Storage networks changed or Ender Link is unavailable; reopen the editor",
                            -1, false, false, List.of());
                }
                case "function_disk_catalog", "function_disk_save", "function_disk_import" -> {
                    if(context.player() instanceof ServerPlayer player){
                        var result = com.rieno.gadgetsandgizmos.content.advanced.AccDiskFunctions.handle(
                                controller, player, payload.action(), payload.graph(), payload.argument());
                        if(result != null) CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerFilesPayload(payload.target(), result));
                    }
                }
                case "sound_targets" -> {
                    if(context.player() instanceof ServerPlayer player) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                            new AdvancedControllerStoredTargetsPayload(payload.target(), controller.soundTargetsSnapshot(payload.argument())));
                }
                case "generate_pulse" -> {
                    if(context.player() instanceof ServerPlayer player) controller.generateGraphPulse(payload.argument(), player.getUUID());
                }
                case "target_preview" -> {
                    if(context.player() instanceof ServerPlayer player){
                        var sources = com.rieno.gadgetsandgizmos.content.ControllerTargetPreview.sources(controller, player);
                        var result = new CompoundTag();
                        var requests = payload.graph().getList("Targets", net.minecraft.nbt.Tag.TAG_COMPOUND);
                        for(int idx = 0; idx < Math.min(16, requests.size()); idx++){
                            var request = requests.getCompound(idx);
                            var frame = sources.frame(player, request.getCompound("Target"), 340, 190);
                            if(!request.getBoolean("Known") || request.getInt("Hash") != frame.hashCode()) result.put(request.getString("Id"), frame);
                        }
                        if(!result.isEmpty()) CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerTargetPreviewPayload(payload.target(), result));
                    }
                }
                case "target_preview_input" -> {
                    if(context.player() instanceof ServerPlayer player){
                        var data = payload.graph();
                        try{
                            var target = data.getCompound("Target");
                            var input = new com.rieno.gadgetsandgizmos.lib.script.ScriptInput(data.getString("Action"),
                                    data.getDouble("X"), data.getDouble("Y"), data.getInt("Value"), data.getString("Text"));
                            if(input.isKeyboard() && com.rieno.gadgetsandgizmos.lib.display.VirtualDisplaySources.isReference(target)){
                                if(player.containerMenu instanceof AdvancedContraptionControllerMenu menu) menu.draftTerminalInput(player, target, input);
                            }else com.rieno.gadgetsandgizmos.content.ControllerTargetPreview.sources(controller, player).input(player, target, input);
                        }
                        catch(IllegalArgumentException ignored){}
                    }
                }
                case "target_schema" -> {
                    if(context.player() instanceof ServerPlayer player){
                        var result = new CompoundTag();
                        result.put("TargetSchema", com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphTargetSchemas.describe(controller, payload.graph()));
                        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerStoredTargetsPayload(payload.target(), result));
                    }
                }
                case "lua_terminal_input" -> {
                    if(context.player() instanceof ServerPlayer player){
                        var data = payload.graph();
                        try{
                            var source = data.getCompound("Source");
                            var input = new com.rieno.gadgetsandgizmos.lib.script.ScriptInput(data.getString("Action"),
                                    data.getDouble("X"), data.getDouble("Y"), data.getInt("Value"), data.getString("Text"));
                            if(input.isKeyboard()){
                                if(player.containerMenu instanceof AdvancedContraptionControllerMenu menu) menu.draftTerminalInput(player, source, input);
                            }else com.rieno.gadgetsandgizmos.lib.display.VirtualDisplaySources.input(player.serverLevel().getServer(), source, player, input);
                        }
                        catch(IllegalArgumentException ignored){}
                    }
                }
                case "lua_files" -> {
                    if(context.player() instanceof ServerPlayer player){
                        var result = net.neoforged.fml.ModList.get().isLoaded("computercraft")
                                ? com.rieno.gadgetsandgizmos.compat.computercraft.ComputerCraftControllerFiles.handle(controller, player, payload.graph())
                                : com.rieno.gadgetsandgizmos.content.advanced.AccComputeStorage.handle(controller, player, payload.graph());
                        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerFilesPayload(payload.target(), result));
                    }
                }
                case "lua_peripherals" -> {
                    if(context.player() instanceof ServerPlayer player){
                        var data = net.neoforged.fml.ModList.get().isLoaded("computercraft")
                                ? com.rieno.gadgetsandgizmos.compat.computercraft.ComputerCraftLuaComputer.peripheralCatalog(controller)
                                : com.rieno.gadgetsandgizmos.content.advanced.AccLuaHost.catalog(controller);
                        if(!payload.graph().getBoolean("Known") || payload.graph().getInt("Hash") != data.hashCode())
                            CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerLuaPeripheralsPayload(payload.target(), data));
                    }
                }
                case "lua_source" -> {
                    var result = controller.writeLuaSource(payload.argument(), payload.graph().getString("Previous"), payload.graph().getString("Source"));
                    String message = switch(result.status()){
                        case SAVED, UNCHANGED -> "Code saved";
                        case CONFLICT -> "Code changed elsewhere. Edit or save again to retry.";
                        case MISSING -> "Lua function is unavailable. Save the graph or reopen the controller.";
                        case UNAVAILABLE -> "The Lua database is unavailable. Save again to retry.";
                        case INVALID -> "Lua source exceeds 32768 characters.";
                    };
                    if(context.player() instanceof ServerPlayer player) CTPayloadTransfers.CHANNEL.sendToPlayer(player,
                            new AdvancedControllerLuaSourceResultPayload(payload.target(), payload.requestId(), result.saved(), message, result.source()));
                }
                case "lua_function_create" -> {
                    boolean created = false;
                    try{ created = controller.createLuaFunction(com.rieno.gadgetsandgizmos.lib.script.ScriptFunction.fromTag(payload.graph())); }
                    catch(IllegalArgumentException ignored){}
                    sendGraphActionResult(context, payload.target(), payload.requestId(), created,
                            created ? "Lua function created" : "Could not create Lua function", controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "lua_function_rename", "lua_function_delete" -> {
                    boolean deleted = "lua_function_delete".equals(payload.action());
                    boolean changed = deleted ? controller.deleteLuaFunction(payload.argument())
                            : controller.renameLuaFunction(payload.argument(), payload.graph().getString("Name"));
                    persistPortable = changed;
                    sendGraphActionResult(context, payload.target(), payload.requestId(), changed,
                            changed ? deleted ? "Lua function deleted" : "Lua function renamed" : "Could not update Lua function",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "bind_goggles", "unbind_goggles" -> {
                    int action = "bind_goggles".equals(payload.action())
                            ? AdvancedContraptionControllerMenu.BIND_GOGGLES : AdvancedContraptionControllerMenu.UNBIND_GOGGLES;
                    boolean started = context.player().containerMenu instanceof AdvancedContraptionControllerMenu menu
                            && menu.getMenuConfigTargetBlockEntity() == controller
                            && menu.startGogglesAction(context.player(), action, payload.requestId());
                    if(!started) sendGraphActionResult(context, payload.target(), payload.requestId(), false,
                            "Could not start binding: check the input and output slots", -1, false, false, List.of());
                }
                case "bound_goggles_rename", "bound_goggles_unbind" -> {
                    boolean unbind = "bound_goggles_unbind".equals(payload.action());
                    var data = payload.graph();
                    boolean changed = context.player().containerMenu instanceof AdvancedContraptionControllerMenu menu
                            && menu.getMenuConfigTargetBlockEntity() == controller && data.hasUUID("PairId")
                            && (unbind ? controller.unregisterGogglesTrackerPair(data.getUUID("PairId"))
                            : controller.renameGogglesTrackerPair(data.getUUID("PairId"), data.getString("Name")));
                    persistPortable = changed;
                    sendGraphActionResult(context, payload.target(), payload.requestId(), changed,
                            changed ? unbind ? "Unbound headwear" : "Renamed headwear" : "Could not update headwear binding",
                            -1, false, false, List.of());
                }
                case "linker_targets", "linker_pull", "linker_push", "linker_stored" -> {
                    boolean changed = switch(payload.action()){
                        case "linker_pull" -> controller.copyLinkerTargets(true);
                        case "linker_push" -> controller.copyLinkerTargets(false);
                        case "linker_stored" -> controller.editStoredTargets(payload.graph(), payload.expectedRevision());
                        default -> false;
                    };
                    persistPortable = changed;
                    if(context.player() instanceof ServerPlayer player){
                        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerStoredTargetsPayload(
                                payload.target(), controller.getStoredTargetSnapshot()));
                        ContraptionNetworkLinkerSnapshotPayload.sendIfChanged(player, controller.getStoredLinker());
                        player.containerMenu.broadcastChanges();
                    }
                    if(!"linker_targets".equals(payload.action())){
                        sendGraphActionResult(context, payload.target(), payload.requestId(), changed,
                                changed ? switch(payload.action()){
                                    case "linker_pull" -> "Pulled Targets from the Linker";
                                    case "linker_push" -> "Pushed Targets to the Linker";
                                    default -> "Stored Targets updated";
                                } : "Target collection changed or linker unavailable",
                                controller.getDraftGraph().revision(), false, false, List.of());
                    }
                }
                case "controller_alias" -> {
                    boolean renamed = controller.renameGraphAlias(payload.argument());
                    sendGraphActionResult(context, payload.target(), payload.requestId(), renamed,
                            renamed ? "Controller alias updated" : "Could not update controller alias",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "save" -> {
                    boolean saved = saveControllerDraft(controller, payload, payload.expectedRevision());
                    persistPortable = saved;
                    sendGraphActionResult(context, payload.target(), payload.requestId(), saved,
                            saved ? "Graph Saved" : saveFailure(controller, payload, "Failed to Save Graph"),
                            controller.getDraftGraph().revision(), true, saved, List.of());
                }
                case "validate" -> {
                    AdvancedGraphValidator.Result res = AdvancedGraphValidator.validate(
                            AdvancedGraphDocument.fromTag(payload.graph()),
                            controller.isGogglesTrackerAvailable(),
                            controller.isControllerTrackerAvailable());
                    sendGraphActionResult(context, payload.target(), payload.requestId(), res.valid(),
                            res.valid() ? "Graph Valid" : "Graph Validation Failed",
                            controller.getDraftGraph().revision(), false, false, res.diagnostics());
                }
                case "apply" -> {
                    boolean saved = !(com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.accMultiplayerEditing.get()) || controller.existingGraphCollaboration() == null || saveControllerDraft(controller, payload, controller.storedDraftRevision());
                    boolean applied = saved && controller.applyDraft();
// Consumer integration: addon_AdvancedContraptionControllerGraphPayload_1
// End consumer integration: addon_AdvancedContraptionControllerGraphPayload_1

                    persistPortable = applied;
                    sendGraphActionResult(context, payload.target(), payload.requestId(), applied,
                            applied ? "Graph Applied" : "Failed to Apply Graph",
                            controller.getDraftGraph().revision(), false, false,
                            controller.getGraphDiagnostics());
                }
                case "save_apply" -> {
                    boolean saved = saveControllerDraft(controller, payload, payload.expectedRevision());
                    boolean applied = saved && controller.applyDraft();
// Consumer integration: addon_AdvancedContraptionControllerGraphPayload_2
// End consumer integration: addon_AdvancedContraptionControllerGraphPayload_2

                    persistPortable = saved;
                    String msg = !saved ? saveFailure(controller, payload, "Failed to Save Graph")
                            : applied ? "Graph Saved" : "Graph Saved but Failed to Apply";
                    sendGraphActionResult(context, payload.target(), payload.requestId(), saved && applied, msg,
                            controller.getDraftGraph().revision(), true, saved,
                            saved && !applied ? controller.getGraphDiagnostics() : List.of());
                }
                case "save_apply_close" -> {
                    if(com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.accMultiplayerEditing.get() && controller.existingGraphCollaboration() != null) break;
                    int currentRevision = controller.getDraftGraph().revision();
                    boolean saved = saveControllerDraft(controller, payload, currentRevision);
                    boolean applied = saved && controller.applyDraft();
// Consumer integration: addon_AdvancedContraptionControllerGraphPayload_3
// End consumer integration: addon_AdvancedContraptionControllerGraphPayload_3

                    persistPortable = saved;
                    String msg = !saved ? saveFailure(controller, payload, "Failed to Save Graph")
                            : applied ? "Graph Saved" : "Graph Saved but Failed to Apply";
                    sendGraphActionResult(context, payload.target(), payload.requestId(),
                            saved && applied, msg, controller.getDraftGraph().revision(),
                            true, saved,
                            saved && !applied ? controller.getGraphDiagnostics() : List.of());
                }
                case "apply_save" -> {
                    boolean saved = saveControllerDraft(controller, payload, payload.expectedRevision());
                    boolean applied = saved && controller.applyDraft();
// Consumer integration: addon_AdvancedContraptionControllerGraphPayload_4
// End consumer integration: addon_AdvancedContraptionControllerGraphPayload_4

                    persistPortable = saved;
                    String msg = !saved ? saveFailure(controller, payload, "Failed to Save Graph Before Applying")
                            : applied ? "Graph Applied" : "Failed to Apply Graph";
                    sendGraphActionResult(context, payload.target(), payload.requestId(), saved && applied, msg,
                            controller.getDraftGraph().revision(), true, saved,
                            saved && !applied ? controller.getGraphDiagnostics() : List.of());
                }
                // ------------------------------------HIDDEN SCHEDULE SCRATCH GRAPH------------------------------------
                case "schedule_save" -> {
                    boolean saved = controller.saveShippingScheduleGraph(
                            AdvancedGraphDocument.fromTag(payload.graph()), payload.expectedRevision());
                    persistPortable = saved;
                    if (saved && context.player() instanceof ServerPlayer player) {
                        AdvancedControllerGraphSnapshotPayload.send(player, controller.getBlockPos(),
                                com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper
                                        .getContainingSubLevelId(controller),
                                controller.getDraftGraph(), controller.getActiveGraph(),
                                controller.getShippingScheduleDraftGraph(),
                                controller.getShippingScheduleActiveGraph());
                    }
                    sendGraphActionResult(context, payload.target(), payload.requestId(), saved,
                            saved ? "Schedule saved" : "Schedule unavailable or changed",
                            controller.getShippingScheduleDraftGraph().revision(), true, saved, List.of());
                }
                case "schedule_read" -> {
                    boolean read = controller.readShippingScheduleFromPilot();
                    if (context.player() instanceof ServerPlayer player) {
                        AdvancedControllerGraphSnapshotPayload.send(player, controller.getBlockPos(),
                                com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper
                                        .getContainingSubLevelId(controller),
                                controller.getDraftGraph(), controller.getActiveGraph(),
                                controller.getShippingScheduleDraftGraph(),
                                controller.getShippingScheduleActiveGraph());
                    }
                    sendGraphActionResult(context, payload.target(), payload.requestId(), read,
                            read ? "Read held shipping schedule" : "Pilot is not holding a shipping schedule",
                            controller.getShippingScheduleDraftGraph().revision(), false, read, List.of());
                }
                case "schedule_write" -> {
                    boolean written = controller.writeShippingScheduleToPilot();
                    persistPortable = written;
                    if (written && context.player() instanceof ServerPlayer player) {
                        AdvancedControllerGraphSnapshotPayload.send(player, controller.getBlockPos(),
                                com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper
                                        .getContainingSubLevelId(controller),
                                controller.getDraftGraph(), controller.getActiveGraph(),
                                controller.getShippingScheduleDraftGraph(),
                                controller.getShippingScheduleActiveGraph());
                    }
                    sendGraphActionResult(context, payload.target(), payload.requestId(), written,
                            written ? "Wrote schedule to pilot" : "Could not write schedule to pilot",
                            controller.getShippingScheduleDraftGraph().revision(), false, written, List.of());
                }
                case "schedule_start", "schedule_pause", "schedule_resume", "schedule_stop" -> {
                    boolean changed = switch (payload.action()) {
                        case "schedule_start" -> controller.startShippingScheduleGraph();
                        case "schedule_pause" -> controller.controlShippingScheduleGraph("shipping_pause");
                        case "schedule_resume" -> controller.controlShippingScheduleGraph("shipping_resume");
                        case "schedule_stop" -> controller.controlShippingScheduleGraph("shipping_stop");
                        default -> false;
                    };
                    if (context.player() instanceof ServerPlayer player) {
                        AdvancedControllerGraphSnapshotPayload.send(player, controller.getBlockPos(),
                                com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper
                                        .getContainingSubLevelId(controller),
                                controller.getDraftGraph(), controller.getActiveGraph(),
                                controller.getShippingScheduleDraftGraph(),
                                controller.getShippingScheduleActiveGraph());
                    }
                    String verb = switch (payload.action()) {
                        case "schedule_start" -> "started";
                        case "schedule_pause" -> "paused";
                        case "schedule_resume" -> "resumed";
                        default -> "stopped";
                    };
                    sendGraphActionResult(context, payload.target(), payload.requestId(), changed,
                            changed ? "Schedule " + verb : "Could not " + verb + " SCM schedule",
                            controller.getShippingScheduleDraftGraph().revision(), false, changed, List.of());
                }
                case "schedule_precalculate_route" -> {
                    boolean queued = controller.precalculateShippingScheduleRoute();
                    sendGraphActionResult(context, payload.target(), payload.requestId(), queued,
                            queued ? "Schedule route calculation queued" : "Could not queue schedule route calculation",
                            controller.getShippingScheduleDraftGraph().revision(), false, false, List.of());
                }
                case "schedule_delete_route" -> {
                    boolean deleted = controller.deleteShippingScheduleRoute();
                    sendGraphActionResult(context, payload.target(), payload.requestId(), deleted,
                            deleted ? "Schedule route deleted" : "No schedule route to delete",
                            controller.getShippingScheduleDraftGraph().revision(), false, false, List.of());
                }
                case "scm_set_vehicle_name" -> {
                    controller.setShipName(payload.argument());
                    sendGraphActionResult(context, payload.target(), payload.requestId(), true,
                            "Vehicle name updated", controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "scm_set_display_progress" -> {
                    controller.setScmDisplayProgress(payload.graph().getBoolean("DisplayProgress"));
                    sendGraphActionResult(context, payload.target(), payload.requestId(), true,
                            "SCM display progress updated", controller.getDraftGraph().revision(), false, false, List.of());
                }
                // ------------------------------------HISTORY / RUNTIME------------------------------------
                case "history" -> sendGraphHistory(context, payload.target(), controller, "", new CompoundTag());
                case "rollback" -> {
                    int idx;
                    try {
                        idx = Integer.parseInt(payload.argument());
                    } catch (NumberFormatException ignored) {
                        idx = -1;
                    }
                    AdvancedContraptionControllerBlockEntity.RollbackResult res =
                            controller.rollbackGraphVersion(idx, payload.expectedRevision());
                    persistPortable = res.restored();
                    sendGraphHistory(context, payload.target(), controller, res.message(),
                            res.restored() ? res.graph().toTag() : new CompoundTag());
                    sendGraphActionResult(context, payload.target(), payload.requestId(),
                            res.restored() && res.applied(), res.message(),
                            controller.getDraftGraph().revision(), res.restored(), res.restored(),
                            res.restored() && !res.applied()
                                    ? controller.getGraphDiagnostics() : List.of());
                }
                case "template" -> {
                    controller.selectTemplate(payload.argument());
                    persistPortable = true;
                    sendGraphActionResult(context, payload.target(), payload.requestId(), true,
                            "Template Loaded", controller.getDraftGraph().revision(),
                            true, true, List.of());
                }
                case "reset_outputs" -> {
                    controller.resetAllChannels();
                    persistPortable = true;
                }
                case "trigger" -> controller.triggerGraphEvent(payload.argument(),
                        context.player() instanceof ServerPlayer player ? player.getUUID() : null);
                // ------------------------------------SCM CONFIGURATION------------------------------------
                case "scm_configuration_watch" -> {
                    if(context.player().containerMenu instanceof AdvancedContraptionControllerMenu menu
                            && menu.getMenuConfigTargetBlockEntity() == controller){
                        menu.watchScmConfiguration(payload.graph().getBoolean("Configuration"), payload.graph().getBoolean("Permissions"));
                    }
                }
                case "scm_permissions_open" -> sendScmConfiguration(context, payload.target(), controller, false);
                case "scm_permissions_access" -> {
                    boolean changed = context.player() instanceof ServerPlayer player
                            && payload.graph().contains("Open", Tag.TAG_BYTE)
                            && ShipPermissions.setOpen(player, controller, payload.graph().getBoolean("Open"));
                    sendScmConfiguration(context, payload.target(), controller, false);
                    sendGraphActionResult(context, payload.target(), payload.requestId(), changed,
                            changed ? "Ship access updated" : "Ship access could not be updated",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "scm_permissions_public_shops" -> {
                    boolean changed = context.player() instanceof ServerPlayer player
                            && payload.graph().contains("Enabled", Tag.TAG_BYTE)
                            && ShipPermissions.setPublicShops(player, controller, payload.graph().getBoolean("Enabled"));
                    sendScmConfiguration(context, payload.target(), controller, false);
                    sendGraphActionResult(context, payload.target(), payload.requestId(), changed,
                            changed ? "Public shop access updated" : "Public shop access could not be updated",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "scm_permissions_transfer" -> {
                    boolean changed = context.player() instanceof ServerPlayer player
                            && payload.graph().hasUUID("Player")
                            && ShipPermissions.transferOwnership(player, controller, payload.graph().getUUID("Player"));
                    sendScmConfiguration(context, payload.target(), controller, false);
                    sendGraphActionResult(context, payload.target(), payload.requestId(), changed,
                            changed ? "Ship ownership transferred" : "Ship ownership could not be transferred",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "scm_permissions_set" -> {
                    boolean changed = context.player() instanceof ServerPlayer player
                            && payload.graph().hasUUID("Player")
                            && ShipPermissions.set(player, controller, payload.graph().getUUID("Player"),
                            ShipPermission.fromId(payload.graph().getString("Permission")),
                            payload.graph().getBoolean("Enabled"));
                    sendScmConfiguration(context, payload.target(), controller, false);
                    sendGraphActionResult(context, payload.target(), payload.requestId(), changed,
                            changed ? "Ship permission updated" : "Ship permission could not be updated",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "scm_chunk_loading" -> {
                    boolean changed = controller.setScmChunkLoading(payload.graph().getBoolean("Enabled"));
                    sendScmConfiguration(context, payload.target(), controller, false);
                    sendGraphActionResult(context, payload.target(), payload.requestId(), changed,
                            changed ? "Chunk loading: " + controller.isScmChunkLoading() : "Ship Control Module is unavailable",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "scm_configuration_open" -> {
                    // The modal renders the loaded Sable bodies directly. Opening it must
                    // not crawl, probe, or otherwise initialize the craft merely to make
                    // blocks selectable.
                    controller.getScmConfigurationMapId();
                    sendScmConfiguration(context, payload.target(), controller, true);
                    sendGraphActionResult(context, payload.target(), payload.requestId(), true,
                            "SCM configuration loaded", controller.getDraftGraph().revision(),
                            false, false, List.of());
                }
                case "scm_configuration_refresh" ->
                        sendScmConfiguration(context, payload.target(), controller, false);
                case "scm_pid_tuning" -> {
                    controller.getScmConfigurationProfile().setPidTuning(
                            com.rieno.gadgetsandgizmos.lib.scm.ScmPidTuning.fromTag(payload.graph()));
                    controller.refreshScmPidTuning();
                    controller.setChanged();
                    persistPortable = true;
                    sendScmConfiguration(context, payload.target(), controller, false);
                }
                case "scm_configuration_scan" -> {
                    boolean started = controller.scanScmConfiguration();
                    sendScmConfiguration(context, payload.target(), controller, true);
                    sendGraphActionResult(context, payload.target(), payload.requestId(), started,
                            started ? "SCM configuration scan started" :
                                    "Could not start SCM configuration scan",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "scm_configuration_reinitialize" -> {
                    boolean validOrientation = !payload.graph().contains("Orientation")
                            || ScmOrientation.fromTag(payload.graph().getCompound("Orientation")).isPresent();
                    boolean saved = validOrientation && controller.replaceScmConfigurationProfile(
                            ScmConfigurationProfile.fromTag(payload.graph()));
                    boolean started = saved && controller.reinitializeScmConfiguration();
                    persistPortable = saved;
                    sendScmConfiguration(context, payload.target(), controller, true);
                    sendGraphActionResult(context, payload.target(), payload.requestId(), started,
                            started ? "SCM groups are reinitializing" : !validOrientation
                                    ? "Forward and up must be valid perpendicular directions"
                                    : "Could not reinitialize SCM groups",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                case "scm_configuration_save" -> {
                    boolean validOrientation = !payload.graph().contains("Orientation")
                            || ScmOrientation.fromTag(payload.graph().getCompound("Orientation")).isPresent();
                    boolean saved = validOrientation && controller.replaceScmConfigurationProfile(
                            ScmConfigurationProfile.fromTag(payload.graph()));
                    persistPortable = saved;
                    sendScmConfiguration(context, payload.target(), controller, true);
                    sendGraphActionResult(context, payload.target(), payload.requestId(), saved,
                            saved ? "SCM configuration saved" : !validOrientation
                                    ? "Forward and up must be valid perpendicular directions"
                                    : "Could not save SCM configuration",
                            controller.getDraftGraph().revision(), false, false, List.of());
                }
                // ------------------------------------SHARING------------------------------------
                case "shared_graphs" -> sendSharedGraphs(context, payload.target(), "", "",
                        new CompoundTag());
                case "public_share_status" -> {
                    if (context.player() instanceof ServerPlayer player) {
                        PublicGraphShareService.availability().thenAccept(availability ->
                                player.server.execute(() -> sendPublicShare(player, payload.target(),
                                        availability.available(), false, availability.available(),
                                        availability.message(), "")));
                    }
                }
                case "upload_public_share" -> {
                    if (context.player() instanceof ServerPlayer player) {
                        String graphName = payload.argument() == null || payload.argument().isBlank()
                                ? "Contraption Graph" : payload.argument().trim();
                        String manifest = ControllerManifestStore.sharedGraphJson(
                                graphName, AdvancedGraphDocument.fromTag(payload.graph()),
                                ControllerManifestStore.sharingMetadata(player.getGameProfile().getName(), player.getUUID()));
                        PublicGraphShareService.upload(manifest).thenAccept(res ->
                                player.server.execute(() -> sendPublicShare(player, payload.target(),
                                        res.shared(), true, res.shared(),
                                        res.message(), res.url())));
                    }
                }
                case "share_graph" -> {
                    AdvancedContraptionControllerBlockEntity.SharedGraphShareResult res =
                            controller.shareGraphToInsertedLinker(
                                    AdvancedGraphDocument.fromTag(payload.graph()), payload.argument(),
                                    ControllerManifestStore.SharedGraphSaveMode.REJECT,
                                    ControllerManifestStore.sharingMetadata(context.player().getGameProfile().getName(), context.player().getUUID()));
                    sendSharedGraphs(context, payload.target(), res.message(),
                            res.conflict() ? payload.argument() : "", new CompoundTag());
                    persistPortable = res.saved();
                }
                case "share_graph_overwrite" -> {
                    AdvancedContraptionControllerBlockEntity.SharedGraphShareResult res =
                            controller.shareGraphToInsertedLinker(
                                    AdvancedGraphDocument.fromTag(payload.graph()), payload.argument(),
                                    ControllerManifestStore.SharedGraphSaveMode.OVERWRITE,
                                    ControllerManifestStore.sharingMetadata(context.player().getGameProfile().getName(), context.player().getUUID()));
                    sendSharedGraphs(context, payload.target(), res.message(), "", new CompoundTag());
                    persistPortable = res.saved();
                }
                case "share_graph_increment" -> {
                    AdvancedContraptionControllerBlockEntity.SharedGraphShareResult res =
                            controller.shareGraphToInsertedLinker(
                                    AdvancedGraphDocument.fromTag(payload.graph()), payload.argument(),
                                    ControllerManifestStore.SharedGraphSaveMode.INCREMENT,
                                    ControllerManifestStore.sharingMetadata(context.player().getGameProfile().getName(), context.player().getUUID()));
                    sendSharedGraphs(context, payload.target(), res.message(), "", new CompoundTag());
                    persistPortable = res.saved();
                }
                case "rename_shared_graph" -> {
                    boolean renamed = ControllerManifestStore.renameSharedGraph(payload.argument(),
                            payload.graph().getString("SharedGraphName"));
                    sendSharedGraphs(context, payload.target(), renamed ? "Shared graph renamed" : "Failed to rename shared graph",
                            "", new CompoundTag());
                }
                case "delete_shared_graph" -> {
                    boolean deleted = ControllerManifestStore.deleteSharedGraph(payload.argument());
                    sendSharedGraphs(context, payload.target(), deleted ? "Shared graph deleted" : "Failed to delete shared graph",
                            "", new CompoundTag());
                }
                case "load_shared_graph", "load_client_shared_graph" -> {
                    String msg = "load_client_shared_graph".equals(payload.action())
                            ? controller.loadClientSharedGraph(AdvancedGraphDocument.fromTag(payload.graph()), payload.argument())
                            : controller.loadSharedGraphIntoInsertedLinker(payload.argument());
                    CompoundTag loadedGraph = msg.startsWith("Loaded shared graph")
                            ? controller.getDraftGraph().toTag() : new CompoundTag();
                    sendSharedGraphs(context, payload.target(), msg, "", loadedGraph);
                    persistPortable = true;
                }
                // ------------------------------------FUNCTION NOTATION------------------------------------
                case "notation_open" -> sendNotationData(context, payload.target(), controller,
                        "open", true, "", new CompoundTag(), true, payload.graph());
                case "notation_refresh" -> sendNotationData(context, payload.target(), controller,
                        "refresh", true, "", new CompoundTag(), false, payload.graph());
                case "notation_save" -> {
                    NotationDraftStore.SaveResult res = NotationDraftStore.save(
                            controller.getLevel(), controller.notationDraftOwnerId(),
                            payload.argument(), payload.graph());
                    CompoundTag savedDraft = res.saved()
                            ? NotationDraftStore.load(controller.getLevel(),
                            controller.notationDraftOwnerId(), res.id())
                            : new CompoundTag();
                    sendNotationData(context, payload.target(), controller, "save",
                            res.saved(), res.message(), savedDraft, false);
                }
                case "notation_load" -> {
                    CompoundTag loaded = NotationDraftStore.load(controller.getLevel(),
                            controller.notationDraftOwnerId(), payload.argument());
                    boolean found = !loaded.isEmpty();
                    sendNotationData(context, payload.target(), controller, "load", found,
                            found ? "Loaded function draft" : "Function draft was not found",
                            loaded, false);
                }
                case "notation_delete" -> {
                    boolean deleted = NotationDraftStore.delete(controller.getLevel(),
                            controller.notationDraftOwnerId(), payload.argument());
                    sendNotationData(context, payload.target(), controller, "delete", deleted,
                            deleted ? "Deleted function draft" : "Could not delete function draft",
                            new CompoundTag(), false);
                }
                default -> {
                }
            }
            // Refresh the active source used by the open editor's retained-value preview
            if(persistPortable && (isSaveAction(payload.action()) || "apply".equals(payload.action()))
                    && context.player() instanceof ServerPlayer player){
                AdvancedControllerGraphSnapshotPayload.send(player, payload.target().pos(), payload.target().subLevelId(),
                        controller.getDraftGraph(), controller.getActiveGraph(),
                        controller.getShippingScheduleDraftGraph(), controller.getShippingScheduleActiveGraph());
            }
            // ------------------------------------PORTABLE STATE------------------------------------
            if (persistPortable && isSaveAction(payload.action()) && payload.graph().contains("ScmConfiguration")) {
                sendScmConfiguration(context, payload.target(), controller, false);
            }
// Consumer integration: addon_AdvancedContraptionControllerGraphPayload_5
if (persistPortable && context.player().containerMenu instanceof com.rieno.gadgetsandgizmos.content.PortableAdvancedContraptionControllerMenu menu) {
                menu.savePortableState();
            }
// End consumer integration: addon_AdvancedContraptionControllerGraphPayload_5

        }));
    }

    // Name the compute resource that rejected a save before falling back to the generic message
    private static String saveFailure(AdvancedContraptionControllerBlockEntity controller,
                                      AdvancedContraptionControllerGraphPayload payload, String fallback) {
        AdvancedGraphDocument graph = AdvancedGraphDocument.fromTag(payload.graph());
        AdvancedGraphDocument draft = controller.getDraftGraph();
        if (!controller.getComputeBudget().storageAllows(draft, graph)) return "Not enough SSD storage to save the graph";
        if (!controller.getComputeBudget().ramAllows(draft, graph)) return "Not enough RAM for the graph";
        return fallback;
    }

    // Revision validation must succeed before any SCM state is changed by a combined Save.
    private static boolean saveControllerDraft(AdvancedContraptionControllerBlockEntity controller,
                                               AdvancedContraptionControllerGraphPayload payload, int revision) {
        CompoundTag scm = payload.graph().contains("ScmConfiguration")
                ? payload.graph().getCompound("ScmConfiguration") : null;
        if (scm != null && (scm.contains("Orientation")
                && ScmOrientation.fromTag(scm.getCompound("Orientation")).isEmpty()
                || scm.contains("VehicleType")
                && !com.rieno.gadgetsandgizmos.lib.scm.ScmVehicleClassifier.isSelection(scm.getString("VehicleType")))) {
            return false;
        }
        if(scm != null && !controller.canApplyScmConfigurationProfile(ScmConfigurationProfile.fromTag(scm))) return false;
        var room = com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.accMultiplayerEditing.get() ? controller.existingGraphCollaboration() : null;
        var graph = room == null ? AdvancedGraphDocument.fromTag(payload.graph()) : room.snapshotGraph(controller.storedDraftRevision());
        if (!controller.saveDraft(graph, room == null ? revision : controller.storedDraftRevision())) return false;
        return scm == null || controller.replaceScmConfigurationProfile(ScmConfigurationProfile.fromTag(scm));
    }

    // Send the shared graphs
    private static void sendSharedGraphs(IPayloadContext ctx, MenuConfigTarget target, String msg,
                                         String conflictingName, CompoundTag graph) {
        if (!(ctx.player() instanceof ServerPlayer player) || target == null) {
            return;
        }
        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerSharedGraphsPayload(
                target.pos(),
                target.subLevelId(),
                player.getServer().isDedicatedServer() ? ControllerManifestStore.listSharedGraphs() : List.of(),
                msg,
                conflictingName,
                graph));
    }

    // Send the notation data
    private static void sendNotationData(IPayloadContext ctx, MenuConfigTarget target,
                                         AdvancedContraptionControllerBlockEntity controller,
                                         String action, boolean success, String msg,
                                         CompoundTag draft, boolean includeScmModel) {
        sendNotationData(ctx, target, controller, action, success, msg,
                draft, includeScmModel, null);
    }

    private static void sendNotationData(IPayloadContext ctx, MenuConfigTarget target,
                                         AdvancedContraptionControllerBlockEntity controller,
                                         String action, boolean success, String msg,
                                         CompoundTag draft, boolean includeScmModel,
                                         CompoundTag plotRequest) {
        if (!(ctx.player() instanceof ServerPlayer player) || target == null || controller == null) {
            return;
        }
        CompoundTag plotterModel = includeScmModel
                ? controller.getNotationScmModel().toTag() : new CompoundTag();
        plotterModel.put("PlotPoints", plotRequest != null && plotRequest.hasUUID("KnownTimelineId")
                ? controller.plotPointData(plotRequest.getUUID("KnownTimelineId"),
                plotRequest.getLong("KnownRevision"))
                : controller.plotPointData(null, -1L));
        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new FunctionPlotterDataPayload(
                target.pos(), target.subLevelId(), action, success, msg,
                "refresh".equals(action) ? List.of()
                        : NotationDraftStore.list(controller.getLevel(), controller.notationDraftOwnerId()),
                draft, plotterModel));
    }

    // Send the isolated, server-selected block list for the calibration modal.
    private static void sendScmConfiguration(IPayloadContext ctx, MenuConfigTarget target,
                                             AdvancedContraptionControllerBlockEntity controller,
                                             boolean includePreview) {
        if (!(ctx.player() instanceof ServerPlayer player) || target == null || controller == null) {
            return;
        }
        sendScmConfiguration(player, target, controller, includePreview, true);
    }

    // Publish only changed fields for a currently authorized configuration observer
    public static void sendScmConfiguration(ServerPlayer player, MenuConfigTarget target,
            AdvancedContraptionControllerBlockEntity controller, boolean includePreview){
        sendScmConfiguration(player, target, controller, includePreview, false);
    }

    private static void sendScmConfiguration(ServerPlayer player, MenuConfigTarget target,
            AdvancedContraptionControllerBlockEntity controller, boolean includePreview, boolean acknowledge){
        List<ScmConfigurationProfile.DockingConnectorReference> liveDockingConnectors =
                controller.getScmConfigurationDockingConnectors();
        CompoundTag profile = controller.getScmConfigurationProfile().toTag();
        if (controller.getScmConfigurationMapId() != null) {
            profile.putUUID("MapId", controller.getScmConfigurationMapId());
        }
        CompoundTag candidates = new CompoundTag();
        candidates.put("PidTelemetry", controller.getScmPidTelemetry());
        candidates.putBoolean("ChunkLoading", controller.isScmChunkLoading());
        candidates.put("DefaultOrientation", controller.getScmDefaultOrientation().toTag());
        candidates.putString("DetectedVehicleType", controller.getScmDetectedVehicleType());
        candidates.putBoolean("WalkerAvailable", com.rieno.gadgetsandgizmos.compat.letitwalk.LetItWalkSupport.isWalker(controller));
        candidates.putString("DetectedSteeringType", controller.getScmDetectedSteeringType());
        candidates.putBoolean("HasThrusters", controller.hasScmConfigurationThrusters());
        ListTag entries = new ListTag();
        controller.getScmConfigurationCandidates().stream().limit(com.rieno.gadgetsandgizmos.lib.scm.ScmCapacity.MAX_CONTROL_UNITS).forEach(unit -> {
            entries.add(unit.toTag());
        });
        candidates.put("Units", entries);
        ListTag dockingConnectors = new ListTag();
        liveDockingConnectors.forEach(reference ->
                dockingConnectors.add(reference.toTag(
                        ScmConfigurationProfile.DockingConnectorGroup.ANY)));
        candidates.put("DockingConnectors", dockingConnectors);
        ListTag viewSubLevels = new ListTag();
        controller.getScmConfigurationViewSubLevelIds().forEach(id -> {
            CompoundTag body = new CompoundTag();
            body.putUUID("Id", id);
            viewSubLevels.add(body);
        });
        candidates.put("ViewSubLevels", viewSubLevels);
        if (includePreview) {
            // Keep SCM usable when a controller menu remains open outside the
            // craft's normal client tracking range. This detached block scene
            // is only a renderer/picker fallback; all selected targets are
            // still checked against the server's current assembled bodies.
            ListTag previewBlocks = new ListTag();
            controller.getScmConfigurationPreviewBlocks(com.rieno.gadgetsandgizmos.lib.scm.ScmCapacity.MAX_PREVIEW_BLOCKS).forEach(block -> {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("SubLevelId", block.subLevelId());
                entry.putLong("Position", block.position().asLong());
                entry.put("State", NbtUtils.writeBlockState(block.state()));
                entry.putDouble("RootX", block.rootPosition().x);
                entry.putDouble("RootY", block.rootPosition().y);
                entry.putDouble("RootZ", block.rootPosition().z);
                var turn = block.orientation();
                entry.putFloat("Qx", turn.x); entry.putFloat("Qy", turn.y);
                entry.putFloat("Qz", turn.z); entry.putFloat("Qw", turn.w);
                previewBlocks.add(entry);
            });
            candidates.put("PreviewBlocks", previewBlocks);
        }
        candidates.put("Telemetry", scmTelemetrySnapshot(controller));
        candidates.put("ShipPermissions", ShipPermissions.snapshot(player, controller));
        var rootId = controller.getScmConfigurationRootSubLevelId();
        boolean scanning = controller.isScmConfigurationScanning();
        String status = controller.getScmConfigurationStatus();
        if(player.containerMenu instanceof AdvancedContraptionControllerMenu menu
                && menu.getMenuConfigTargetBlockEntity() == controller
                && net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(player.connection, ScmConfigurationDeltaPayload.TYPE.id())){
            if(includePreview) menu.markScmPreview(rootId);
            CompoundTag document = new CompoundTag();
            if(rootId != null) document.putUUID("Root", rootId);
            document.putBoolean("Scanning", scanning);
            document.putString("Status", status);
            document.put("Profile", profile);
            document.put("Candidates", candidates);
            menu.publishScmConfiguration(player, target, document, acknowledge);
        }else CTPayloadTransfers.CHANNEL.sendToPlayer(player, new ScmConfigurationSnapshotPayload(
                target.pos(), target.subLevelId(), rootId, scanning, status, profile, candidates));
    }

    // Send the live SCM telemetry which backs the SCM workspace's simulation
    // sidebar. Keeping it in the existing configuration snapshot avoids a
    // second client-only authority path and means the rendered values are the
    // same values graph nodes receive from the server runtime.
    private static CompoundTag scmTelemetrySnapshot(AdvancedContraptionControllerBlockEntity controller) {
        CompoundTag telemetry = new CompoundTag();
        for (String port : List.of(
                "status", "ready", "attached", "initialized", "initializing", "progress", "map_id",
                "unit_count", "bearing_count", "vector_thruster_count", "docking_connector_count",
                "controllable_count", "mass", "weight", "facing", "inertia_tensor",
                "center_of_mass_x", "center_of_mass_y", "center_of_mass_z",
                "center_of_lift_x", "center_of_lift_y", "center_of_lift_z",
                "x", "y", "z", "velocity_x", "velocity_y", "velocity_z", "speed",
                "angular_velocity_x", "angular_velocity_y", "angular_velocity_z", "yaw", "pitch", "roll",
                "nearest_collision_distance", "collision_distance_forward",
                "collision_distance_backward", "collision_distance_left",
                "collision_distance_right", "collision_distance_up", "collision_distance_down",
                "collision_scan_range", "navigation_target_distance")) {
            AdvancedGraphDocument.Value value = controller.getShipControlGraphValue(port);
            CompoundTag encoded = new CompoundTag();
            encoded.putString("Type", value.type());
            encoded.put("Payload", value.payload().copy());
            telemetry.put(port, encoded);
        }
        return telemetry;
    }

    // Send the public share
    private static void sendPublicShare(ServerPlayer player, MenuConfigTarget target,
                                        boolean available, boolean completed, boolean success,
                                        String msg, String url) {
        if (player == null || target == null) return;
        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerPublicSharePayload(
                target.pos(), target.subLevelId(), available, completed, success, msg, url));
    }

    // Send the graph action result
    private static void sendGraphActionResult(IPayloadContext ctx, MenuConfigTarget target, long requestId,
                                              boolean success, String msg, int serverRevision,
                                              boolean saveAttempted, boolean graphSaved,
                                              List<AdvancedGraphValidator.Diagnostic> diagnostics) {
        if (requestId <= 0L || !(ctx.player() instanceof ServerPlayer player) || target == null) {
            return;
        }
        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerGraphActionResultPayload(
                target.pos(), target.subLevelId(), requestId, success, msg,
                serverRevision, saveAttempted, graphSaved, diagnostics));
    }

    // Send the graph history
    private static void sendGraphHistory(IPayloadContext ctx, MenuConfigTarget target,
                                         AdvancedContraptionControllerBlockEntity controller,
                                         String msg, CompoundTag restoredGraph) {
        if (!(ctx.player() instanceof ServerPlayer player) || target == null || controller == null) {
            return;
        }
        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerGraphHistoryPayload(
                target.pos(), target.subLevelId(), controller.getGraphVersions(), msg, restoredGraph));
    }

    // Check if this is a save action
    private static boolean isSaveAction(String action) {
        return "save".equals(action)
                || "save_apply".equals(action)
                || "save_apply_close".equals(action)
                || "apply_save".equals(action);
    }

    // Encode the advanced contraption controller graph
    private static void encode(RegistryFriendlyByteBuf buffer, AdvancedContraptionControllerGraphPayload payload) {
        MenuConfigTarget.STREAM_CODEC.encode(buffer, payload.target());
        buffer.writeUtf(payload.action());
        buffer.writeVarInt(payload.expectedRevision());
        GraphNbtPayloadCodec.write(buffer, payload.graph());
        buffer.writeUtf(payload.argument());
        buffer.writeLong(payload.requestId());
    }

    // Decode the advanced contraption controller graph
    private static AdvancedContraptionControllerGraphPayload decode(RegistryFriendlyByteBuf buffer) {
        MenuConfigTarget target = MenuConfigTarget.STREAM_CODEC.decode(buffer);
        String action = buffer.readUtf();
        int expectedRevision = buffer.readVarInt();
        CompoundTag graph = GraphNbtPayloadCodec.read(buffer);
        return new AdvancedContraptionControllerGraphPayload(
                target,
                action,
                expectedRevision,
                graph == null ? new CompoundTag() : graph,
                buffer.readUtf(),
                buffer.readLong());
    }
}
