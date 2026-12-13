package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.control.ControlDisplay;
import com.rieno.gadgetsandgizmos.lib.client.render.ControlScreenProjection;
import com.rieno.gadgetsandgizmos.lib.client.render.ControlScreenProjections;
import com.rieno.gadgetsandgizmos.lib.client.render.HologramRenderScope;
import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity;
import com.rieno.gadgetsandgizmos.content.AccDisplaySurfaceLayout;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerMenu;
import com.rieno.gadgetsandgizmos.content.ControllerManifestStore;
import com.rieno.gadgetsandgizmos.content.NotationDraftStore;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphValidator;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphVersionHistory;
import com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryNode;
import com.rieno.gadgetsandgizmos.lib.display.DisplayRasterSize;
import com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceProjection;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import com.rieno.gadgetsandgizmos.neoforge.network.AccDisplayComputerInputPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

// Map input and rendering between scaled screen space and a live ACC display surface
public final class AccDisplayGuiProjection {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final AtomicInteger TEXTURE_IDS = new AtomicInteger();
    private static final Map<ControlDisplay, Session> SESSIONS = new IdentityHashMap<>();
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Active interaction
    private static ControlScreenProjection activeInteraction;
    // Active mouse x
    private static double activeMouseX;
    // Active mouse y
    private static double activeMouseY;
    // Active mouse button
    private static int activeMouseButton = GLFW.GLFW_MOUSE_BUTTON_LEFT;
    // Shared computer interaction
    private static ComputerInteraction computerInteraction;
    // Last computer interaction hint
    private static long lastComputerInteractionHint;
    // Last purge
    private static long lastPurge;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the ACC display gui projection
    private AccDisplayGuiProjection() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Draw the ACC display gui projection
    public static boolean render(AccDisplayBlockEntity display, String mode,
                                 int width, int height, float partialTick,
                                 PoseStack poseStack, MultiBufferSource buffers){
        if(HologramRenderScope.isActive()) return false;
        var panel = session(display);
        if(panel == null) return false;
        boolean rendered = panel.render(mode, width, height, partialTick, poseStack, buffers);
        purge(Util.getMillis());
        return rendered;
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Handle the ACC display GUI projection
    public static boolean isDragging(){ return activeInteraction != null || computerInteraction != null || CameraWidgetClient.isDragging(); }

    public static boolean interact(AccDisplayBlockEntity clicked, BlockHitResult hit,
                                   int mouseButton) {
        AccDisplayBlockEntity root = clicked == null ? null : clicked.networkRoot();
        if (root == null || hit == null) {
            return false;
        }
        if(root.displayedCamera() != null){
            ScreenPoint point = contentPoint(root, screenPoint(root, clicked, hit));
            return point != null && AccDisplayCameraProjection.interact(root, point.x, point.y, mouseButton);
        }
        if("graph".equals(root.displayFrame().getString("State")) && "widgets".equals(root.displayFrame().getString("Mode"))){
            ScreenPoint point = contentPoint(root, screenPoint(root, clicked, hit));
            if(point != null && CameraWidgetClient.interactWorld(root, root.widgetAt(point.x, point.y), mouseButton)) return true;
        }
// Consumer integration: display_AccDisplayGuiProjection_1
        if ("diagnostic_tablet".equals(root.displayFrame().getString("ActiveSource"))) {
            ScreenPoint point = contentPoint(root, screenPoint(root, clicked, hit));
            return point != null && DiagnosticTabletGuiProjection.interactAccDisplay(
                    root.diagnosticTabletSource(), point.x, point.y);
        }
// End consumer integration: display_AccDisplayGuiProjection_1
        if (root.isComputerCraftDisplaySource()) {
            if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.isShiftKeyDown()) {
                toggleComputerInteraction(root);
                return true;
            }
            ScreenPoint point = computerPoint(root, screenPoint(root, clicked, hit));
            if (point == null) return false;
            computerInteraction = new ComputerInteraction(root, mouseButton, point.x, point.y, false);
            sendComputerInput(root, "click", point.x, point.y, mouseButton);
            return true;
        }
        if (!"graph".equals(root.displayFrame().getString("State"))) {
            return false;
        }
        String mode = root.displayFrame().getString("Mode");
        if (!"graph".equals(mode) && !"plotter".equals(mode)) {
            return false;
        }
        ControlScreenProjection session = session(root);
        if (session == null || !session.prepare(mode)) {
            return false;
        }
        ScreenPoint point = screenPoint(root, clicked, hit);
        point = contentPoint(root, point);
        if (point == null) return false;
        double mouseX = point.x * session.width();
        double mouseY = point.y * session.height();
        if (activeInteraction != null) {
            releaseActiveInteraction(activeInteraction);
        }
        boolean handled = session.mouseClicked(mode, mouseX, mouseY, mouseButton);
        if (handled && session.openFocusedTextInput(mode)) {
            return true;
        }
        if (handled) {
            ControlScreenProjections.capture(session, mouseX, mouseY, mouseButton);
            activeInteraction = session;
            activeMouseX = mouseX;
            activeMouseY = mouseY;
            activeMouseButton = mouseButton;
        }
        return handled;
    }

    // Handle the client tick event
    public static void onClientTick(ClientTickEvent.Pre evt) {
        DisplayHit cameraHit = currentDisplayHit();
        ScreenPoint cameraPoint = cameraHit == null ? null
                : contentPoint(cameraHit.root, screenPoint(cameraHit.root, cameraHit.clicked, cameraHit.hit));
        if(cameraPoint == null) AccDisplayCameraProjection.release();
        else AccDisplayCameraProjection.updatePointer(cameraHit.root, cameraPoint.x, cameraPoint.y);
        CameraWidgetClient.updateWorld(cameraHit == null ? null : cameraHit.root,
                cameraPoint == null ? null : cameraHit.root.widgetAt(cameraPoint.x, cameraPoint.y), false);
        long now = Util.getMillis();
        for (Session visible : new ArrayList<>(SESSIONS.values())) {
            if(visible.recent(now) && com.rieno.gadgetsandgizmos.lib.client.render.ClientRenderDistance.within(visible.display().displayBlockEntity(), 192D)){
                visible.tick();
            }
        }
        purge(now);
        ControlScreenProjection session = activeInteraction;
        if(session != null && !ControlScreenProjections.isCaptured(session)){ activeInteraction = null; session = null; }
        if (session == null) {
            tickComputerInteraction();
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        boolean held = activeMouseButton == GLFW.GLFW_MOUSE_BUTTON_LEFT
                ? minecraft.options.keyAttack.isDown()
                : minecraft.options.keyUse.isDown();
        if (!held) {
            releaseActiveInteraction(session);
            return;
        }
        DisplayHit displayHit = currentDisplayHit();
        if (displayHit == null || displayHit.root != session.display()) {
            releaseActiveInteraction(session);
            return;
        }
        ScreenPoint point = screenPoint(displayHit.root, displayHit.clicked, displayHit.hit);
        point = contentPoint(displayHit.root, point);
        if (point == null) {
            releaseActiveInteraction(session);
            return;
        }
        double mouseX = point.x * session.width();
        double mouseY = point.y * session.height();
        session.mouseDragged(mouseX, mouseY, activeMouseButton,
                mouseX - activeMouseX, mouseY - activeMouseY);
        activeMouseX = mouseX;
        activeMouseY = mouseY;
        session.pointer(mouseX, mouseY, activeMouseButton);
        tickComputerInteraction();
    }

    // Update the computer interaction
    private static void tickComputerInteraction() {
        ComputerInteraction interaction = computerInteraction;
        if (interaction == null) return;
        if (interaction.keyboardMode) {
            long now = Util.getMillis();
            if (now - lastComputerInteractionHint >= 1_000L
                    && Minecraft.getInstance().player != null) {
                lastComputerInteractionHint = now;
                Minecraft.getInstance().player.displayClientMessage(
                        Component.translatable("createthrusters.text.acc_display_interaction_mode_esc_or_shift_use_to_exit"), true);
            }
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        boolean held = com.rieno.gadgetsandgizmos.lib.client.view.ViewInteractionClient.held() || GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),
                interaction.mouseButton) == GLFW.GLFW_PRESS;
        DisplayHit hit = currentDisplayHit();
        if (!held || hit == null || hit.root != interaction.display) {
            sendComputerInput(interaction.display, "release", interaction.x, interaction.y,
                    interaction.mouseButton);
            computerInteraction = null;
            return;
        }
        ScreenPoint point = computerPoint(hit.root, screenPoint(hit.root, hit.clicked, hit.hit));
        if (point == null) return;
        if (Math.abs(point.x - interaction.x) > 0.001D || Math.abs(point.y - interaction.y) > 0.001D) {
            sendComputerInput(interaction.display, "drag", point.x, point.y, interaction.mouseButton);
            computerInteraction = new ComputerInteraction(interaction.display, interaction.mouseButton,
                    point.x, point.y, false);
        }
    }

    // Handle the raw key input
    public static boolean onRawKeyInput(int keyCode, int scanCode, int action, int modifiers) {
        ComputerInteraction interaction = computerInteraction;
        Minecraft minecraft = Minecraft.getInstance();
        if (interaction == null || !interaction.keyboardMode || minecraft.screen != null) return false;
        if (keyCode == GLFW.GLFW_KEY_LEFT_SHIFT || keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (action == GLFW.GLFW_PRESS) {
                computerInteraction = null;
                if (minecraft.player != null) {
                    minecraft.player.displayClientMessage(
                            Component.translatable("createthrusters.text.acc_display_interaction_mode_off"), true);
                }
            }
            return true;
        }
        int key = computerKey(keyCode, scanCode);
        if (key < 0) return true;
        if (action == GLFW.GLFW_RELEASE) {
            sendComputerInput(interaction.display, "key_up", 0.0D, 0.0D, key);
        } else if (action == GLFW.GLFW_PRESS || action == GLFW.GLFW_REPEAT) {
            sendComputerInput(interaction.display, "key", 0.0D, 0.0D, key);
            int character = computerCharacter(keyCode, modifiers);
            if (character >= 0) {
                sendComputerInput(interaction.display, "char", 0.0D, 0.0D, character);
            }
        }
        return true;
    }

    // Toggle computer interaction mode
    private static void toggleComputerInteraction(AccDisplayBlockEntity display) {
        if (computerInteraction != null && computerInteraction.display == display) {
            computerInteraction = null;
            Minecraft.getInstance().player.displayClientMessage(
                    Component.translatable("createthrusters.text.acc_display_interaction_mode_off"), true);
            return;
        }
        computerInteraction = new ComputerInteraction(display, GLFW.GLFW_MOUSE_BUTTON_LEFT,
                0.0D, 0.0D, true);
        for (net.minecraft.client.KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            mapping.consumeClick();
            mapping.setDown(false);
        }
        lastComputerInteractionHint = 0L;
        Minecraft.getInstance().player.displayClientMessage(
                Component.translatable("createthrusters.text.acc_display_interaction_mode_esc_or_shift_use_to_exit"), true);
    }

    // Send the computer input
    private static void sendComputerInput(AccDisplayBlockEntity display, String action,
                                          double x, double y, int val) {
        PacketDistributor.sendToServer(new AccDisplayComputerInputPayload(
                MenuConfigTarget.of(display.getBlockPos(), SimulatedHelper.getContainingSubLevelId(display)),
                action, x, y, val));
    }

    // Get the computer key
    private static int computerKey(int key, int scanCode) {
        if (key < 0) return -1;
        String name = GLFW.glfwGetKeyName(key, scanCode);
        if (name != null && name.length() == 1) {
            char character = name.charAt(0);
            if (character >= 'a' && character <= 'z') return Character.toUpperCase(character);
            if (character >= 'A' && character <= 'Z'
                    || character >= '0' && character <= '9') return character;
        }
        return key;
    }

    // Get the computer character
    private static int computerCharacter(int key, int modifiers) {
        boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
        if (key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) {
            return (shift ? 'A' : 'a') + key - GLFW.GLFW_KEY_A;
        }
        if (key == GLFW.GLFW_KEY_SPACE) return ' ';
        String plain = "`1234567890-=[]\\;',./";
        String shifted = "~!@#$%^&*()_+{}|:\"<>?";
        int[] keys = {
                GLFW.GLFW_KEY_GRAVE_ACCENT,
                GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3,
                GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_5, GLFW.GLFW_KEY_6,
                GLFW.GLFW_KEY_7, GLFW.GLFW_KEY_8, GLFW.GLFW_KEY_9,
                GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_EQUAL,
                GLFW.GLFW_KEY_LEFT_BRACKET, GLFW.GLFW_KEY_RIGHT_BRACKET,
                GLFW.GLFW_KEY_BACKSLASH, GLFW.GLFW_KEY_SEMICOLON,
                GLFW.GLFW_KEY_APOSTROPHE, GLFW.GLFW_KEY_COMMA,
                GLFW.GLFW_KEY_PERIOD, GLFW.GLFW_KEY_SLASH
        };
        for (int idx = 0; idx < keys.length; idx++) {
            if (key == keys[idx]) return (shift ? shifted : plain).charAt(idx);
        }
        return -1;
    }

    // Release the active interaction
    private static void releaseActiveInteraction(ControlScreenProjection session) {
        session.mouseReleased(activeMouseX, activeMouseY, activeMouseButton);
        ControlScreenProjections.release(session);
        activeInteraction = null;
        activeMouseButton = GLFW.GLFW_MOUSE_BUTTON_LEFT;
    }

    // Handle the mouse scrolling event
    public static void onMouseScrolling(InputEvent.MouseScrollingEvent evt) {
        DisplayHit displayHit = currentDisplayHit();
        if(displayHit != null && displayHit.root.isComputerCraftDisplaySource()){
            ScreenPoint point = computerPoint(displayHit.root, screenPoint(displayHit.root, displayHit.clicked, displayHit.hit));
            if(point != null){ sendComputerInput(displayHit.root, "scroll", point.x, point.y, evt.getScrollDeltaY() > 0 ? -1 : 1); evt.setCanceled(true); }
            return;
        }
        if (displayHit == null || !"graph".equals(displayHit.root.displayFrame().getString("State"))) {
            return;
        }
        String mode = displayHit.root.displayFrame().getString("Mode");
        if (!"graph".equals(mode) && !"plotter".equals(mode)) {
            return;
        }
        ControlScreenProjection session = session(displayHit.root);
        if (session == null || !session.prepare(mode)) {
            return;
        }
        ScreenPoint point = screenPoint(displayHit.root, displayHit.clicked, displayHit.hit);
        point = contentPoint(displayHit.root, point);
        if (point == null) return;
        if (session.mouseScrolled(mode, point.x * session.width(),
                point.y * session.height(), evt.getScrollDeltaX(), evt.getScrollDeltaY())) {
            evt.setCanceled(true);
        }
    }

    // Apply the function plotter data
    static void applyFunctionPlotterData(BlockPos pos, UUID subLevelId, String action,
                                         boolean success, String msg,
                                         List<NotationDraftStore.Summary> drafts,
                                         CompoundTag draft, CompoundTag scmModel) {
        for (Session session : new ArrayList<>(SESSIONS.values())) {
            if (session.plotter != null && session.controllerTarget != null
                    && session.controllerTarget.pos().equals(pos)
                    && Objects.equals(session.controllerTarget.subLevelId(), subLevelId)) {
                session.plotter.applyServerData(action, success, msg, drafts, draft, scmModel);
                session.invalidate();
            }
        }
    }

    // Apply the discovery results
    static void applyDiscoveryResults(BlockPos pos, UUID subLevelId,
                                      List<ControllerDiscoveryNode> nodes, List<com.rieno.gadgetsandgizmos.lib.discovery.ControllerTargetDescription> descriptions) {
        for (Session session : matchingSessions(pos, subLevelId)) {
            session.graph.applyProjectionDiscoveryResults(nodes, descriptions);
        }
    }

    // Apply the graph action result
    static void applyLuaSourceResult(com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerLuaSourceResultPayload payload){
        for(Session session : matchingSessions(payload.target().pos(), payload.target().subLevelId()))
            session.graph.acknowledgeLuaSource(payload.requestId(), payload.success(), payload.source(), payload.message());
    }

    static void applyLuaPeripherals(com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerLuaPeripheralsPayload payload){
        for(Session session : matchingSessions(payload.target().pos(), payload.target().subLevelId())) session.graph.acceptLuaPeripherals(payload.catalog());
    }

    static void applyTargetPreviews(com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerTargetPreviewPayload payload){
        for(Session session : matchingSessions(payload.target().pos(), payload.target().subLevelId())) session.graph.acceptTargetPreviews(payload.previews());
    }

    static void applyGraphActionResult(BlockPos pos, UUID subLevelId, long requestId,
                                       boolean success, String msg, int serverRevision,
                                       boolean saveAttempted, boolean graphSaved,
                                       List<AdvancedGraphValidator.Diagnostic> diagnostics) {
        for (Session session : matchingSessions(pos, subLevelId)) {
            session.graph.applyProjectionGraphActionResult(requestId, success, msg,
                    serverRevision, saveAttempted, graphSaved, diagnostics);
        }
    }

    // Apply the graph history
    static void applyGraphHistory(BlockPos pos, UUID subLevelId,
                                  List<AdvancedGraphVersionHistory.Entry> entries,
                                  String msg, CompoundTag restoredGraph) {
        for (Session session : matchingSessions(pos, subLevelId)) {
            session.graph.applyProjectionGraphHistory(entries, msg, restoredGraph);
        }
    }

    // Apply the shared graph manifests
    static void applySharedGraphManifests(BlockPos pos, UUID subLevelId,
                                          List<ControllerManifestStore.SharedGraphEntry> entries,
                                          String msg, String conflictingName,
                                          CompoundTag graphTag) {
        for (Session session : matchingSessions(pos, subLevelId)) {
            session.graph.applyProjectionSharedGraphManifests(
                    entries, msg, conflictingName, graphTag);
        }
    }

    // Apply the public graph share
    static void applyPublicGraphShare(BlockPos pos, UUID subLevelId,
                                      boolean available, boolean completed,
                                      boolean success, String msg, String url) {
        for (Session session : matchingSessions(pos, subLevelId)) {
            session.graph.applyProjectionPublicGraphShare(
                    available, completed, success, msg, url);
        }
    }

    // Apply the HUD image catalog
    static void applyHudImageCatalog(String uploadedName, String msg,
                                     boolean uploadResult) {
        for (Session session : new ArrayList<>(SESSIONS.values())) {
            if (session.graph != null) {
                session.graph.applyProjectionHudImageCatalog(
                        uploadedName, msg, uploadResult);
            }
        }
    }

    // Get the matching sessions
    private static List<Session> matchingSessions(BlockPos pos, UUID subLevelId) {
        return SESSIONS.values().stream()
                .filter(session -> session.graph != null && session.controllerTarget != null
                        && session.controllerTarget.pos().equals(pos)
                        && Objects.equals(session.controllerTarget.subLevelId(), subLevelId))
                .toList();
    }

    // Clear the ACC display gui projection
    public static void clear() {
        if (activeInteraction != null) {
            releaseActiveInteraction(activeInteraction);
        }
        for (Session session : new ArrayList<>(SESSIONS.values())) {
            session.close();
        }
        SESSIONS.clear();
        computerInteraction = null;
    }

    // Get the session
    private static ControlScreenProjection session(AccDisplayBlockEntity display){
        return ControlScreenProjections.get(display);
    }

    // Keep packet responses with the mod which owns the controller and its screens
    static ControlScreenProjection ownedSession(ControlDisplay display){
        return SESSIONS.computeIfAbsent(display, Session::new);
    }

    // Keep a distant display's existing texture without ticking or rasterizing its editor
    static void retain(AccDisplayBlockEntity display){
        ControlScreenProjection session = ControlScreenProjections.get(display);
        if(session != null) session.touch();
    }

    // Purge the ACC display gui projection
    private static void purge(long now) {
        if (now - lastPurge < 5_000L) {
            return;
        }
        lastPurge = now;
        List<ControlDisplay> stale = SESSIONS.entrySet().stream()
                .filter(entry -> entry.getValue().expired(now))
                .map(Map.Entry::getKey).toList();
        for (ControlDisplay display : stale) {
            Session removed = SESSIONS.remove(display);
            if (removed != null) {
                removed.close();
            }
        }
    }

    // Get the current display hit
    private static DisplayHit currentDisplayHit() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.level == null
                || !(minecraft.hitResult instanceof BlockHitResult hit)) {
            return null;
        }
        BlockEntity blockEntity = SimulatedHelper.findBlockEntityIncludingSubLevels(
                minecraft.level, hit.getBlockPos());
        var clicked = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.find(blockEntity, AccDisplayBlockEntity.class);
        if (clicked == null
                || hit.getDirection() != clicked.getBlockState().getValue(com.rieno.gadgetsandgizmos.content.AccDisplayBlock.FACING)) {
            return null;
        }
        AccDisplayBlockEntity root = clicked.networkRoot();
        return root == null ? null : new DisplayHit(root, clicked, hit);
    }

    // Get the screen point
    private static ScreenPoint screenPoint(AccDisplayBlockEntity root,
                                           AccDisplayBlockEntity clicked,
                                           BlockHitResult hit) {
        DisplaySurfaceProjection.VisiblePoint point =
                DisplaySurfaceProjection.normalizedVisiblePoint(
                        root.getBlockPos(), clicked.getBlockPos(), root.screenRight(),
                        SimulatedHelper.toBlockLocalHitPosition(clicked, hit).subtract(0, com.rieno.gadgetsandgizmos.content.AccDisplaySlabBlock.offset(clicked.getBlockState()), 0),
                        root.networkWidth(), root.networkHeight(),
                        com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.PIXELS_PER_BLOCK,
                        com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.BORDER_PIXELS,
                        AccDisplaySurfaceLayout.visiblePixelsPerRow(
                                root.getBlockState()),
                        AccDisplaySurfaceLayout.srcTopPixels(
                                root.getBlockState()));
        if (!point.inside()) return null;
        return new ScreenPoint(point.x(), point.y());
    }

    // Keep captured releases at the last valid terminal point when dragging into letterboxing
    private static ScreenPoint computerPoint(AccDisplayBlockEntity root, ScreenPoint point){
        var local = contentPoint(root, point);
        if(local == null) return null;
        var terminal = root.displayFrame().getCompound("External");
        if(!terminal.getBoolean("PreserveAspect")) return local;
        int columns = terminal.getInt("Width"), rows = terminal.getInt("Height");
        if(columns <= 0 || rows <= 0) return null;
        var layout = root.contentLayout();
        var fit = com.rieno.gadgetsandgizmos.lib.display.SurfaceFit.fit(columns * 6, rows * 9, layout.width(), layout.height(), true);
        return fit.point(local.x * layout.width(), local.y * layout.height()) == null ? null : local;
    }

    // Get the content point
    private static ScreenPoint contentPoint(AccDisplayBlockEntity root, ScreenPoint point) {
        if (point == null) return null;
        CompoundTag frame = root.displayFrame();
        if (frame.getList("Sources", Tag.TAG_COMPOUND).size() > 1) {
            double contentHeight = root.contentHeightFraction();
            if (point.y >= contentHeight) return null;
            point = new ScreenPoint(point.x, point.y / contentHeight);
        }
        var local = root.contentLayout().point(point.x * root.surfacePixelWidth(), point.y * root.contentPixelHeight());
        return local == null ? null : new ScreenPoint(local[0], local[1]);
    }

    // Track the active session
    private static final class Session extends ControlScreenProjection {
        // Current graph
        private AdvancedContraptionControllerScreen graph;
        private com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument lastGraphSource;
        // Current plotter
        private FunctionPlotterScreen plotter;
        // Current controller target
        private MenuConfigTarget controllerTarget;
        // Initialize the session
        private Session(ControlDisplay display) {
            super(display, CreateThrusters.MOD_ID);
        }

        // Prepare the session
        @Override public boolean prepare(String mode) {
            Minecraft minecraft = Minecraft.getInstance();
            CompoundTag frame = display.displayFrame();
            if (minecraft.level == null || minecraft.player == null
                    || !frame.contains("ControllerPos")) {
                return false;
            }
            BlockPos pos = BlockPos.of(frame.getLong("ControllerPos"));
            UUID subLevelId = frame.hasUUID("ControllerSubLevel")
                    ? frame.getUUID("ControllerSubLevel") : null;
            MenuConfigTarget nextTarget = MenuConfigTarget.of(pos, subLevelId);
            if (graph == null || !nextTarget.equals(controllerTarget)) {
                BlockEntity blockEntity = SimulatedHelper.findBlockEntity(
                        minecraft.level, subLevelId, pos);
                if (!(blockEntity instanceof AdvancedContraptionControllerBlockEntity controller)) {
                    return false;
                }
                closeScreens();
                lastGraphSource = null;
                controllerTarget = nextTarget;
                AdvancedContraptionControllerMenu menu = new AdvancedContraptionControllerMenu(
                        -TEXTURE_IDS.incrementAndGet(), minecraft.player.getInventory(), controller);
                graph = new AdvancedContraptionControllerScreen(menu,
                        minecraft.player.getInventory(), Component.translatable("createthrusters.display_target.advanced_contraption_controller"));
                graph.configureForProjection();
                DisplayRasterSize guiSize = guiSize();
                guiWidth = guiSize.width();
                guiHeight = guiSize.height();
                graph.init(minecraft, guiWidth, guiHeight);
            }
            DisplayRasterSize nextSize = guiSize();
            int nextWidth = nextSize.width();
            int nextHeight = nextSize.height();
            if (nextWidth != guiWidth || nextHeight != guiHeight) {
                guiWidth = nextWidth;
                guiHeight = nextHeight;
                graph.resize(minecraft, guiWidth, guiHeight);
                if (plotter != null) {
                    plotter.resize(minecraft, guiWidth, guiHeight);
                }
                lastFrame = 0L;
            }
            var displayGraph = projectedGraph();
            if (displayGraph != lastGraphSource) {
                graph.updateProjectionGraph(displayGraph);
                lastGraphSource = displayGraph;
                lastFrame = 0L;
            }
            if ("plotter".equals(mode) && plotter == null) {
                plotter = new FunctionPlotterScreen(graph, controllerTarget);
                plotter.init(minecraft, guiWidth, guiHeight);
            }
            return true;
        }

        // Cache the controller owner's decoded graph for a foreign display
        private net.minecraft.nbt.CompoundTag parsedGraphTag;
        private com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument parsedGraph;

        // Decode a foreign display frame using the controller owner's graph types
        private com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument projectedGraph(){
            if(display instanceof AccDisplayBlockEntity local) return local.graph();
            var tag = display.displayFrame().getCompound("Graph");
            if(parsedGraph == null || parsedGraphTag != tag){
                parsedGraphTag = tag;
                parsedGraph = com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.fromTag(tag);
            }
            return parsedGraph;
        }

        // Draw the projected screen with private buffers and framebuffer-relative clipping
        @Override protected void renderGui(net.minecraft.client.gui.GuiGraphics graphics, String mode,
                int mouseX, int mouseY, float partialTick, int width, int height){
            if("plotter".equals(mode) && plotter != null) plotter.renderProjection(graphics, mouseX, mouseY, partialTick, width, height);
            else graph.renderProjection(graphics, mouseX, mouseY, partialTick);
        }
        @Override protected boolean live(String mode){
            return !"plotter".equals(mode) || plotter != null && plotter.projectionNeedsLiveFrames();
        }
        @Override protected long signature(String mode){
            return "plotter".equals(mode) && plotter != null ? plotter.projectionFrameSignature() : 0L;
        }

        // Handle mouse clicked
        @Override public boolean mouseClicked(String mode, double mouseX, double mouseY,
                                     int mouseButton) {
            boolean handled = "plotter".equals(mode) && plotter != null
                    ? plotter.mouseClicked(mouseX, mouseY, mouseButton)
                    : graph != null && graph.projectionMouseClicked(
                            mouseX, mouseY, mouseButton);
            if (handled) lastFrame = 0L;
            return handled;
        }

        // Check if this is open focused text input
        @Override public boolean openFocusedTextInput(String mode) {
            Screen projected = "plotter".equals(mode) && plotter != null ? plotter : graph;
            if (!(projected.getFocused() instanceof EditBox editBox)) {
                return false;
            }
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.setScreen(new ControllerTextInputScreen(
                    null,
                    Component.translatable("createthrusters.text.acc_display_text_input"),
                    Component.translatable("createthrusters.text.enter_text_for_the_projected_field"),
                    editBox.getValue(),
                    val -> {
                        editBox.setValue(val);
                        projected.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
                        lastFrame = 0L;
                    },
                    512));
            return true;
        }

        // Update the session
        @Override public void tick() {
            String mode = display.displayFrame().getString("Mode");
            if ("plotter".equals(mode) && plotter != null) {
                plotter.tick();
            } else if (graph != null) {
                graph.tick();
            }
        }

        // Handle mouse dragged
        @Override public void mouseDragged(double mouseX, double mouseY, int mouseButton,
                                  double deltaX, double deltaY) {
            String mode = display.displayFrame().getString("Mode");
            if ("plotter".equals(mode) && plotter != null) {
                plotter.mouseDragged(mouseX, mouseY, mouseButton, deltaX, deltaY);
            } else if (graph != null) {
                graph.projectionMouseDragged(mouseX, mouseY, mouseButton, deltaX, deltaY);
            }
            lastFrame = 0L;
        }

        // Handle mouse released
        @Override public void mouseReleased(double mouseX, double mouseY, int mouseButton) {
            String mode = display.displayFrame().getString("Mode");
            if ("plotter".equals(mode) && plotter != null) {
                plotter.mouseReleased(mouseX, mouseY, mouseButton);
            } else if (graph != null) {
                graph.projectionMouseReleased(mouseX, mouseY, mouseButton);
            }
            lastFrame = 0L;
        }

        // Handle mouse scrolled
        @Override public boolean mouseScrolled(String mode, double mouseX, double mouseY,
                                      double scrollX, double scrollY) {
            boolean handled = "plotter".equals(mode) && plotter != null
                    ? plotter.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
                    : graph != null && graph.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
            if (handled) {
                lastFrame = 0L;
            }
            return handled;
        }

        // Close the screens
        @Override protected void closeScreens() {
            if (plotter != null) {
                plotter.removed();
                plotter = null;
            }
            if (graph != null) {
                graph.removed();
                graph = null;
            }
        }

    }

    // Store the screen point
    private record ScreenPoint(double x, double y) {
    }

    // Store the computer interaction
    private record ComputerInteraction(AccDisplayBlockEntity display, int mouseButton,
                                       double x, double y, boolean keyboardMode) {
    }

    // Store the display hit
    private record DisplayHit(AccDisplayBlockEntity root,
                              AccDisplayBlockEntity clicked,
                              BlockHitResult hit) {
    }
}
