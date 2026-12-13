package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.text.LocalizedText;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudElementBinding;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudInteractions;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAction;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletActionContext;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletActionHandler;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletStorageApi;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy;
import com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletAppSnapshotPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletRemoteOpenPayload;
import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.UUID;

// Implement the tablet's remote display page and controller-session actions
final class DiagnosticTabletRdpApp {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the diagnostic tablet rdp app
    private DiagnosticTabletRdpApp() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Run the diagnostic tablet rdp app
    static TabletActionHandler.Result execute(TabletActionContext ctx, TabletAction action,
                                              AdvancedContraptionControllerBlockEntity controller) {
        // -----------------------------------------------------ACTION SETUP-----------------------------------------------------
        UUID tabletId = ctx.sourceTabletId();
        if (tabletId == null) return failure(Component.translatable("createthrusters.text.the_tablet_identity_is_not_available"));
        String val = action.arguments().getOrDefault("value", "").strip();
        if(action.actionId().equals("display_open")){
            if(!DiagnosticTabletAppStorage.selectBinding(ctx.player().server, tabletId, DiagnosticTabletData.appId("rdp"), val)) return failure(Component.literal("Select a bound ACC first"));
            TabletStorageApi.storage().updateApp(tabletId, DiagnosticTabletData.appId("rdp"), data -> { data.putBoolean("PortableMode", true); return data; });
            sendSnapshot(ctx, snapshot(ctx)); return quietSuccess();
        }
        if(action.actionId().equals("display_close")){
            TabletStorageApi.storage().updateApp(tabletId, DiagnosticTabletData.appId("rdp"), data -> { data.putBoolean("PortableMode", false); return data; });
            sendSnapshot(ctx, snapshot(ctx)); return quietSuccess();
        }
        if(action.actionId().equals("select_display") || action.actionId().equals("display_input")){
            var target = selectedTarget(ctx, "");
            if(!(target instanceof com.rieno.gadgetsandgizmos.lib.control.ControlComputer computer) || !portableAccess(ctx, target)) return failure(Component.literal("ACC unavailable or access denied"));
            if(action.actionId().equals("select_display")){
                boolean found = computer.portableDisplayOutputs().stream().anyMatch(raw -> ((CompoundTag)raw).getString("Id").equals(val));
                if(!found) return failure(Component.literal("Display output unavailable"));
                TabletStorageApi.storage().updateApp(tabletId, DiagnosticTabletData.appId("rdp"), data -> { data.putString("DisplayNode", val); return data; });
            }else{
                String[] parts = val.split("\\|", 5);
                try{
                    if(parts.length < 4) return failure(Component.literal("Invalid display input"));
                    String nodeId = selectedDisplay(ctx, computer); double x = Double.parseDouble(parts[1]), y = Double.parseDouble(parts[2]);
                    if(!Double.isFinite(x) || !Double.isFinite(y) || x < 0 || x >= 1 || y < 0 || y >= 1) return quietSuccess();
                    if(parts[0].equals("text")) computer.portableDisplayText(ctx.player(), nodeId, x, y, parts.length > 4 ? parts[4] : "");
                    else{
                        var prompt = computer.portableDisplayControl(nodeId, x, y);
                        if(parts[0].equals("click") && !prompt.isEmpty()){
                            prompt.putString("Token", UUID.randomUUID().toString()); prompt.putDouble("X", x); prompt.putDouble("Y", y);
                            var snapshot = snapshot(ctx); snapshot.put("DisplayPrompt", prompt); sendSnapshot(ctx, snapshot); return quietSuccess();
                        }
                        computer.portableDisplayInput(ctx.player(), nodeId, parts[0], x, y, Integer.parseInt(parts[3]));
                    }
                }catch(IllegalArgumentException ignored){ return failure(Component.literal("Invalid display input")); }
            }
            sendSnapshot(ctx, snapshot(ctx)); return quietSuccess();
        }
        // ------------------------------------CONTROLLER LIST------------------------------------
        if ("remove_controller".equals(action.actionId())) {
            DiagnosticTabletAppStorage.removeBinding(ctx.player().server, tabletId,
                    DiagnosticTabletData.appId("rdp"), val);
            TabletStorageApi.storage().updateApp(tabletId, DiagnosticTabletData.appId("rdp"), data -> {
                var colors = data.getCompound("DeviceColors").copy();
                colors.remove(val);
                data.put("DeviceColors", colors);
                return data;
            });
            sendSnapshot(ctx, snapshot(ctx));
            return quietSuccess();
        }
        if("controller_color".equals(action.actionId())) return color(ctx, val);
        if ("rename_controller".equals(action.actionId())) {
            int separator = val.indexOf('|');
            if (separator <= 0 || !DiagnosticTabletAppStorage.renameBinding(
                    ctx.player().server, tabletId, DiagnosticTabletData.appId("rdp"),
                    val.substring(0, separator), val.substring(separator + 1))) {
                return failure(Component.translatable("createthrusters.text.enter_a_name_for_the_paired_controller"));
            }
            sendSnapshot(ctx, snapshot(ctx));
            return quietSuccess();
        }
        if ("refresh".equals(action.actionId()) || "select".equals(action.actionId())) {
            sendSnapshot(ctx, snapshot(ctx));
            return quietSuccess();
        }
        // -----------------------------------------------------REMOTE TARGET-----------------------------------------------------
        BlockEntity selectedTarget = selectedTarget(ctx, val);
        if ("remote_control".equals(action.actionId()) && supportsRemoteComputer(selectedTarget)) {
            if(!isRemoteComputer(selectedTarget))
                return failure(Component.translatable("createthrusters.text.remote_computer_requires_wireless_modem"));
            if(!ShipPermissions.allows(ctx.player(), selectedTarget.getLevel(), selectedTarget.getBlockPos(), ShipPermission.INTERACT)
                    || !WorldAccessPolicy.canAccessLocal(ctx.player(), SableLevelApi.serverLevel(selectedTarget.getLevel()),
                    SableLevelApi.containingId(selectedTarget), selectedTarget.getBlockPos()))
                return failure(Component.translatable("createthrusters.text.ship_permission_denied"));
            DiagnosticTabletRemoteSessions.authorize(ctx.player(), selectedTarget);
            if (!openRemoteComputer(ctx.player(), selectedTarget)) {
                return failure(Component.translatable("createthrusters.text.that_computercraft_computer_is_no_longer_available"));
            }
            return quietSuccess();
        }
        controller = selectedController(ctx, val);
        if (controller == null) {
            sendSnapshot(ctx, snapshot(ctx));
            return failure(Component.translatable("createthrusters.text.select_a_loaded_advanced_controller_first"));
        }
        ShipPermission permission = "open_graph".equals(action.actionId())
                || "open_plotter".equals(action.actionId())
                ? ShipPermission.ACC_GRAPH : ShipPermission.INTERACT;
        if(!ShipPermissions.allows(ctx.player(), controller, permission)
                || !WorldAccessPolicy.canAccessLocal(ctx.player(), SableLevelApi.serverLevel(controller.getLevel()),
                SableLevelApi.containingId(controller), controller.getBlockPos())){
            return failure(Component.translatable("createthrusters.text.ship_permission_denied"));
        }
        if ("remote_control".equals(action.actionId())) {
            DiagnosticTabletRemoteSessions.authorize(ctx.player(), controller);
            ctx.player().openMenu(controller, controller::sendToMenu);
            PacketDistributor.sendToPlayer(ctx.player(), new DiagnosticTabletRemoteOpenPayload(
                    "interact", controller.getBlockPos(),
                    SimulatedHelper.getContainingSubLevelId(controller)));
            return quietSuccess();
        }
        if ("open_graph".equals(action.actionId()) || "open_plotter".equals(action.actionId())) {
            DiagnosticTabletRemoteSessions.authorize(ctx.player(), controller);
            ctx.player().openMenu(controller, controller::sendToMenu);
            PacketDistributor.sendToPlayer(ctx.player(), new DiagnosticTabletRemoteOpenPayload(
                    "open_plotter".equals(action.actionId()) ? "plotter" : "graph",
                    controller.getBlockPos(), SimulatedHelper.getContainingSubLevelId(controller)));
            return quietSuccess();
        }
        // -----------------------------------------------------WIDGET CHECKS-----------------------------------------------------
        if (!action.actionId().startsWith("widget:")) {
            return failure(Component.translatable("createthrusters.text.unknown_rdp_action"));
        }

        String[] parts = action.actionId().split(":", 3);
        if (parts.length < 2 || parts[1].isBlank()) {
            return failure(Component.translatable("createthrusters.text.invalid_rdp_widget"));
        }
        AdvancedGraphDocument.Node node = controller.activeGraphReadView().nodes().stream()
                .filter(candidate -> parts[1].equals(candidate.id()) && isWidget(candidate))
                .findFirst().orElse(null);
        if (node == null) {
            return failure(Component.translatable("createthrusters.text.the_rdp_widget_is_no_longer_available"));
        }
        CompoundTag elm = interactiveElement(node, parts.length == 3 ? parts[2] : "");
        if (elm == null) {
            return failure(Component.translatable("createthrusters.text.the_rdp_control_is_no_longer_available"));
        }
        String interactionId = elm.getString("InteractionId");
        String type = elm.getString("Type");
        String requested = action.arguments().getOrDefault("value", "");
        Map<String, AdvancedGraphDocument.Value> inputs = controller.getAccDisplayRuntimeInputsSnapshot();
        Map<String, AdvancedGraphDocument.Value> outputs = controller.getAccDisplayRuntimeOutputsSnapshot();
        java.util.function.Function<String, AdvancedGraphDocument.Value> values = port ->
                inputs.getOrDefault(node.id() + ":" + port,
                        outputs.getOrDefault(node.id() + ":" + port,
                                AdvancedGraphDocument.Value.number(0.0D)));
        CompoundTag resolved = AdvancedHudElementBinding.resolvedCopy(elm, values);

        // -----------------------------------------------------WIDGET ACTION-----------------------------------------------------
        boolean accepted;
        switch (type) {
            case "button" -> accepted =
                    controller.handleHudButtonInteraction(
                            node.id(), interactionId);
            case "toggle" -> accepted =
                    controller.handleHudToggleInteraction(
                            node.id(), interactionId);
            case "slider" -> {
                double minimum = resolved.getDouble("Min");
                double maximum = resolved.getDouble("Max");
                if (!(maximum > minimum)) maximum = minimum + 1.0D;
                double next;
                try {
                    next = Double.parseDouble(requested);
                } catch (NumberFormatException ignored) {
                    return failure(Component.translatable("createthrusters.text.enter_a_numeric_slider_value"));
                }
                double step = resolved.getDouble("Step");
                if (step > 0.0D && Double.isFinite(step)) {
                    next = minimum + Math.round((next - minimum) / step) * step;
                }
                accepted = controller.handleHudInteraction(node.id(), interactionId,
                        AdvancedGraphDocument.Value.number(Mth.clamp(next, minimum, maximum)));
            }
            case "text_input" -> {
                String textValue = requested == null ? "" : requested.strip();
                if (textValue.length() > 64) textValue = textValue.substring(0, 64);
                accepted = controller.handleHudInteraction(node.id(), interactionId,
                        AdvancedGraphDocument.Value.string(textValue));
            }
            default -> {
                return failure(Component.translatable("createthrusters.text.this_rdp_element_is_read_only"));
            }
        }
        if (!accepted) {
            return failure(Component.translatable("createthrusters.text.the_acc_graph_runtime_event_queue_is_full"));
        }
        sendSnapshot(ctx, snapshot(ctx));
        return quietSuccess();
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Store colors only for devices already bound to this tablet
    private static TabletActionHandler.Result color(TabletActionContext ctx, String val){
        int separator = val.lastIndexOf('|');
        String key = separator < 0 ? "" : val.substring(0, separator);
        String hex = separator < 0 ? "" : val.substring(separator + 1);
        var bindings = DiagnosticTabletAppStorage.bindings(ctx.player().server, ctx.sourceTabletId(), DiagnosticTabletData.appId("rdp"));
        if(!hex.matches("[0-9a-fA-F]{6}") || bindings.stream().noneMatch(binding -> DiagnosticTabletAppStorage.key(binding).equals(key))){
            var data = snapshot(ctx);
            LocalizedText.put(data, "Error", Component.translatable("createthrusters.text.choose_a_valid_color_for_a_bound_device"));
            sendSnapshot(ctx, data);
            return failure(Component.translatable("createthrusters.text.choose_a_valid_color_for_a_bound_device"));
        }
        int color = Integer.parseInt(hex, 16);
        var keys = bindings.stream().map(DiagnosticTabletAppStorage::key).collect(java.util.stream.Collectors.toSet());
        TabletStorageApi.storage().updateApp(ctx.sourceTabletId(), DiagnosticTabletData.appId("rdp"), data -> {
            var colors = data.getCompound("DeviceColors").copy();
            for(String stored : java.util.Set.copyOf(colors.getAllKeys())) if(!keys.contains(stored)) colors.remove(stored);
            colors.putInt(key, color);
            data.put("DeviceColors", colors);
            return data;
        });
        sendSnapshot(ctx, snapshot(ctx));
        return quietSuccess();
    }

    private static boolean portableAccess(TabletActionContext ctx, BlockEntity target){
        return com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.canReach(ctx.player().level(), target)
                && ShipPermissions.allows(ctx.player(), target.getLevel(), target.getBlockPos(), ShipPermission.INTERACT)
                && WorldAccessPolicy.canAccessLocal(ctx.player(), SableLevelApi.serverLevel(target.getLevel()), SableLevelApi.containingId(target), target.getBlockPos());
    }
    private static String selectedDisplay(TabletActionContext ctx, com.rieno.gadgetsandgizmos.lib.control.ControlComputer computer){
        String selected = DiagnosticTabletAppStorage.data(ctx.player().server, ctx.sourceTabletId(), DiagnosticTabletData.appId("rdp")).getString("DisplayNode");
        var outputs = computer.portableDisplayOutputs();
        for(var raw : outputs) if(((CompoundTag)raw).getString("Id").equals(selected)) return selected;
        return outputs.isEmpty() ? "" : outputs.getCompound(0).getString("Id");
    }
    static void rememberHost(net.minecraft.server.MinecraftServer server, UUID tabletId, DiagnosticTabletData.Binding binding,
                             com.rieno.gadgetsandgizmos.lib.control.ControlComputer computer){
        var data = TabletStorageApi.storage().updateApp(tabletId, DiagnosticTabletData.appId("rdp"), app -> {
            var identities = app.getCompound("DeviceHosts").copy(); identities.putString(DiagnosticTabletAppStorage.key(binding), computer.wirelessIdentity());
            app.put("DeviceHosts", identities); return app;
        });
        var identities = data.getCompound("DeviceHosts"); var hosts = new java.util.HashSet<String>();
        for(String key : identities.getAllKeys()) hosts.add(identities.getString(key));
        com.rieno.gadgetsandgizmos.lib.device.WirelessDevices.get(server).hosts(tabletId, hosts);
    }
    static void updateDeviceHosts(TabletActionContext ctx){
        var app = DiagnosticTabletData.appId("rdp");
        var identities = DiagnosticTabletAppStorage.data(ctx.player().server, ctx.sourceTabletId(), app).getCompound("DeviceHosts").copy();
        var keys = new java.util.HashSet<String>();
        for(var binding : DiagnosticTabletAppStorage.bindings(ctx.player().server, ctx.sourceTabletId(), app)){
            String key = DiagnosticTabletAppStorage.key(binding); keys.add(key);
            var target = resolveBinding(ctx, binding);
            if(target instanceof com.rieno.gadgetsandgizmos.lib.control.ControlComputer computer) identities.putString(key, computer.wirelessIdentity());
        }
        for(String key : java.util.Set.copyOf(identities.getAllKeys())) if(!keys.contains(key)) identities.remove(key);
        var previous = DiagnosticTabletAppStorage.data(ctx.player().server, ctx.sourceTabletId(), app).getCompound("DeviceHosts");
        if(!identities.equals(previous)) TabletStorageApi.storage().updateApp(ctx.sourceTabletId(), app, data -> { data.put("DeviceHosts", identities); return data; });
        var hosts = new java.util.HashSet<String>(); for(String key : identities.getAllKeys()) hosts.add(identities.getString(key));
        com.rieno.gadgetsandgizmos.lib.device.WirelessDevices.get(ctx.player().server).hosts(ctx.sourceTabletId(), hosts);
    }

    // Get the selected controller
    private static AdvancedContraptionControllerBlockEntity selectedController(
            TabletActionContext ctx, String requestedKey) {
        BlockEntity target = selectedTarget(ctx, requestedKey);
        return target instanceof AdvancedContraptionControllerBlockEntity advanced ? advanced : null;
    }

    private static BlockEntity resolveBinding(TabletActionContext ctx, DiagnosticTabletData.Binding binding){
        var bound = binding.reference().resolveLoaded(ctx.player().level(), target ->
                target instanceof com.rieno.gadgetsandgizmos.lib.control.ControlComputer || supportsRemoteComputer(target));
        if(bound != null) return com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.canReach(ctx.player().level(), bound) ? bound : null;
        String identity = DiagnosticTabletAppStorage.data(ctx.player().server, ctx.sourceTabletId(), DiagnosticTabletData.appId("rdp"))
                .getCompound("DeviceHosts").getString(DiagnosticTabletAppStorage.key(binding));
        var known = com.rieno.gadgetsandgizmos.lib.control.ControlComputers.loaded(ctx.player().server, identity);
        return known instanceof BlockEntity target && com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.canReach(ctx.player().level(), target) ? target : null;
    }

    // Get the selected target
    private static BlockEntity selectedTarget(TabletActionContext ctx, String requestedKey) {
        UUID tabletId = ctx.sourceTabletId();
        if (tabletId == null) return null;
        if (requestedKey != null && !requestedKey.isBlank()) {
            for (DiagnosticTabletData.Binding binding : DiagnosticTabletAppStorage.bindings(
                    ctx.player().server, tabletId, DiagnosticTabletData.appId("rdp"))) {
                if (requestedKey.equals(DiagnosticTabletAppStorage.key(binding))) {
                    return resolveBinding(ctx, binding);
                }
            }
            return null;
        }
        DiagnosticTabletData.Binding binding = DiagnosticTabletAppStorage.selectedBinding(
                ctx.player().server, tabletId, DiagnosticTabletData.appId("rdp"));
        if (binding == null) return null;
        return resolveBinding(ctx, binding);
    }

    // Get the snapshot
    static CompoundTag snapshot(TabletActionContext ctx) {
        CompoundTag root = new CompoundTag();
        UUID tabletId = ctx.sourceTabletId();
        if (tabletId == null) return root;
        CompoundTag appData = DiagnosticTabletAppStorage.data(ctx.player().server, tabletId, DiagnosticTabletData.appId("rdp"));
        CompoundTag colors = appData.getCompound("DeviceColors");
        DiagnosticTabletData.Binding selected = DiagnosticTabletAppStorage.selectedBinding(
                ctx.player().server, tabletId, DiagnosticTabletData.appId("rdp"));
        ListTag devices = new ListTag();
        for (DiagnosticTabletData.Binding binding : DiagnosticTabletAppStorage.bindings(
                ctx.player().server, tabletId, DiagnosticTabletData.appId("rdp"))) {
            CompoundTag device = new CompoundTag();
            String key = DiagnosticTabletAppStorage.key(binding);
            device.putString("Key", key);
            device.putString("Name", binding.label());
            device.putInt("Color", colors.contains(key, Tag.TAG_INT) ? colors.getInt(key) & 0xFFFFFF : 0x303030);
            device.putString("Type", binding.type());
            device.putBoolean("Selected", selected != null
                    && DiagnosticTabletAppStorage.key(selected).equals(key));
            BlockEntity target = resolveBinding(ctx, binding);
            device.putBoolean("Online", target instanceof com.rieno.gadgetsandgizmos.lib.control.ControlComputer
                    || isRemoteComputer(target));
            device.putBoolean("DisplayAvailable", target instanceof com.rieno.gadgetsandgizmos.lib.control.ControlComputer);
            device.putBoolean("GraphAvailable", target instanceof AdvancedContraptionControllerBlockEntity);
            device.putBoolean("PlotAvailable", target instanceof AdvancedContraptionControllerBlockEntity);
            devices.add(device);
        }
        root.put("Devices", devices);
        root.put("Settings", appData.getCompound("Settings").copy());
        root.putBoolean("PortableMode", appData.getBoolean("PortableMode"));
        updateDeviceHosts(ctx);
        var portableTarget = selectedTarget(ctx, "");
        if(portableTarget instanceof com.rieno.gadgetsandgizmos.lib.control.ControlComputer computer && portableAccess(ctx, portableTarget)){
            root.put("DisplayOutputs", computer.portableDisplayOutputs());
            String output = selectedDisplay(ctx, computer); root.putString("SelectedOutput", output);
            if(root.getBoolean("PortableMode")) root.put("DisplayFrame", computer.portableDisplayFrame(output, 320, 180));
        }
        AdvancedContraptionControllerBlockEntity controller = selectedController(ctx, "");
        if (controller != null) root.merge(snapshot(controller));
        else{
            root.merge(disconnectedSnapshot());
            var computer = selectedTarget(ctx, "");
            if(isRemoteComputer(computer)){ root.putBoolean("Connected", true); root.putString("Controller", selected == null ? "CC:Tweaked" : selected.label()); }
        }
        return root;
    }

    // Get the snapshot
    static CompoundTag snapshot(AdvancedContraptionControllerBlockEntity controller) {
        CompoundTag root = new CompoundTag();
        root.putBoolean("Connected", true);
        root.putString("Controller", controller.getDisplayName().getString());
        root.putInt("GraphRevision", controller.getActiveGraphRevision());
        Map<String, AdvancedGraphDocument.Value> inputs = controller.getAccDisplayRuntimeInputsSnapshot();
        Map<String, AdvancedGraphDocument.Value> outputs = controller.getAccDisplayRuntimeOutputsSnapshot();
        ListTag widgets = new ListTag();
        for (AdvancedGraphDocument.Node node : controller.activeGraphReadView().nodes()) {
            if (!isWidget(node)) continue;
            if (widgets.size() >= 64) break;
            CompoundTag widget = new CompoundTag();
            widget.putString("Id", node.id());
            String label = node.data().getString("Label");
            widget.putString("Label", label.isBlank() ? "Remote display" : label);
            widget.putInt("Width", Math.max(1, node.data().getInt("WidgetWidth")));
            widget.putInt("Height", Math.max(1, node.data().getInt("WidgetHeight")));
            ListTag resolvedElements = new ListTag();
            ListTag elements = node.data().getList(AdvancedHudInteractions.ELEMENTS, Tag.TAG_COMPOUND);
            for (int idx = 0; idx < Math.min(64, elements.size()); idx++) {
                CompoundTag elm = elements.getCompound(idx);
                CompoundTag resolved = AdvancedHudElementBinding.resolvedCopy(elm, port ->
                        inputs.getOrDefault(node.id() + ":" + port,
                                outputs.getOrDefault(node.id() + ":" + port,
                                        AdvancedGraphDocument.Value.number(0.0D))));
                String valuePort = elm.getString("ValuePort");
                if (!valuePort.isBlank()) {
                    AdvancedGraphDocument.Value val = inputs.getOrDefault(
                            node.id() + ":" + valuePort,
                            outputs.getOrDefault(node.id() + ":" + valuePort,
                                    AdvancedGraphDocument.Value.number(0.0D)));
                    resolved.putString("CurrentValue", val.asString());
                    resolved.putBoolean("CurrentBoolean", val.asBoolean());
                    resolved.putDouble("CurrentNumber", val.asNumber());
                }
                resolvedElements.add(resolved);
            }
            widget.put("Elements", resolvedElements);
            widgets.add(widget);
        }
        root.put("Widgets", widgets);
        return root;
    }

    // Get the disconnected snapshot
    private static CompoundTag disconnectedSnapshot() {
        CompoundTag root = new CompoundTag();
        root.putBoolean("Connected", false);
        root.put("Widgets", new ListTag());
        return root;
    }

    // Check if this is a widget
    private static boolean isWidget(AdvancedGraphDocument.Node node) {
        return node != null && "acc_display_widget".equals(node.type());
    }

    // Check if this is a supported remote computer
    private static boolean supportsRemoteComputer(BlockEntity target){
        return remoteComputerCapability(target, "supports");
    }

    // Check if the computer has a wireless connection
    private static boolean isRemoteComputer(BlockEntity target) {
        return remoteComputerCapability(target, "isAvailable");
    }

    // Keep optional computer classes outside tablet app loading
    private static boolean remoteComputerCapability(BlockEntity target, String method){
        try {
            Class<?> remoteDesktop = Class.forName(
                    "com.rieno.gadgetsandgizmos.compat.computercraft.ComputerCraftRemoteDesktop");
            Object available = remoteDesktop.getMethod(method, BlockEntity.class).invoke(null, target);
            return available instanceof Boolean val && val;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    // Open the native remote computer menu
    private static boolean openRemoteComputer(net.minecraft.server.level.ServerPlayer player,
                                                BlockEntity target) {
        try {
            Class<?> remoteDesktop = Class.forName(
                    "com.rieno.gadgetsandgizmos.compat.computercraft.ComputerCraftRemoteDesktop");
            Object opened = remoteDesktop.getMethod("open", net.minecraft.server.level.ServerPlayer.class,
                    BlockEntity.class).invoke(null, player, target);
            return opened instanceof Boolean val && val;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    // Get the interactive element
    private static CompoundTag interactiveElement(AdvancedGraphDocument.Node node,
                                                  String interactionId) {
        ListTag elements = node.data().getList(AdvancedHudInteractions.ELEMENTS, Tag.TAG_COMPOUND);
        for (int idx = 0; idx < elements.size(); idx++) {
            CompoundTag elm = elements.getCompound(idx);
            if (!AdvancedHudInteractions.isInteractiveType(elm.getString("Type"))) continue;
            if (interactionId.isBlank() || interactionId.equals(elm.getString("InteractionId"))) {
                return elm;
            }
        }
        return null;
    }

    // Send the snapshot
    private static void sendSnapshot(TabletActionContext ctx, CompoundTag data) {
        com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL.sendToPlayer(ctx.player(), new DiagnosticTabletAppSnapshotPayload(
                DiagnosticTabletData.appId("rdp"), ctx, data));
    }

    // Get the quiet success
    private static TabletActionHandler.Result quietSuccess() {
        return TabletActionHandler.Result.success(Component.empty());
    }

    // Create a failed diagnostic tablet rdp app
    private static TabletActionHandler.Result failure(Component msg) {
        return TabletActionHandler.Result.failure(msg);
    }
}
