package com.rieno.gadgetsandgizmos.neoforge.client;


/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.client.render.HologramRenderScope;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.rieno.gadgetsandgizmos.lib.client.render.RenderVisibilityGate;
import com.rieno.gadgetsandgizmos.lib.client.render.RenderGeometryCache;
import com.rieno.gadgetsandgizmos.lib.client.render.ClientRenderDistance;
import com.rieno.gadgetsandgizmos.lib.display.DisplayFrameSchedule;
import com.rieno.gadgetsandgizmos.lib.client.view.ViewSceneRequests;
import com.rieno.gadgetsandgizmos.lib.client.view.ViewSceneRenderer;
import com.rieno.gadgetsandgizmos.lib.client.view.ViewFeedRenderer;
import com.rieno.gadgetsandgizmos.content.AccDisplayBlock;
import com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity;
import com.rieno.gadgetsandgizmos.content.AccDisplayWidgetGeometry;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphCatalog;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudElementBinding;
import com.rieno.gadgetsandgizmos.content.advanced.GraphRuntime;
import com.rieno.gadgetsandgizmos.lib.display.WidgetElementLayout;
import com.rieno.gadgetsandgizmos.lib.client.ui.HudWidgetRenderer;
import com.rieno.gadgetsandgizmos.lib.client.render.PlanarQuadClipBuffer;
import com.rieno.gadgetsandgizmos.lib.client.render.GuiTextureRegion;
import com.rieno.gadgetsandgizmos.lib.display.DisplayTextScale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// Draw every ACC display mode from the same synced frame and connected panel layout
public class AccDisplayRenderer implements BlockEntityRenderer<AccDisplayBlockEntity> {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final ResourceLocation WHITE_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final int MAX_PLOT_SAMPLES = 48;
    private static final double DISPLAY_SURFACE_OFFSET = 0.01D;
    private static final float CONTENT_Z = -0.20F;
    private static final float LINE_Z = -0.30F;
    private static final float OVERLAY_Z = -0.40F;
    private static final float FOREGROUND_Z = -0.50F;
    private static final float TEXT_Z = -0.60F;
    private static final float TASKBAR_BASE_Z = -0.70F;
    private static final float TASKBAR_SELECTION_Z = -0.80F;
    private static final float TASKBAR_ACCENT_Z = -0.90F;
    private static final float TASKBAR_TEXT_Z = -1.00F;
    private static final float COMPUTED_BASE_Z = -0.24F;
    private static final float COMPUTED_WIDGET_Z = -0.30F;
    private static final float COMPUTED_OVERLAY_Z = -0.40F;
    private static final float COMPUTED_TEXT_Z = -0.50F;
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Font
    private final Font font;
    private final RenderVisibilityGate<AccDisplayBlockEntity> visibility = new RenderVisibilityGate<>();
    private final Map<AccDisplayBlockEntity, RetainedDisplay> retained = new WeakHashMap<>();
    // Tracked plot samples
    private final Map<AccDisplayBlockEntity, Map<String, ArrayDeque<Double>>> plotSamples =
            Collections.synchronizedMap(new WeakHashMap<>());

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the ACC display
    public AccDisplayRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Draw the ACC display
    @Override
    public void render(AccDisplayBlockEntity blockEntity, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight, int packedOverlay) {
        if(HologramRenderScope.isActive()) return;
        if(blockEntity instanceof com.rieno.gadgetsandgizmos.content.AccDisplaySlabBlockEntity){
            com.rieno.gadgetsandgizmos.lib.client.render.EmbeddedBlockRenderer.render(blockEntity, partialTick, poseStack, buffer, packedLight, packedOverlay);
            poseStack.pushPose();
            poseStack.translate(0, com.rieno.gadgetsandgizmos.content.AccDisplaySlabBlock.offset(blockEntity.getBlockState()), 0);
            if(blockEntity.getBlockState().getRenderShape() == net.minecraft.world.level.block.RenderShape.ENTITYBLOCK_ANIMATED)
                com.rieno.gadgetsandgizmos.lib.client.render.EmbeddedBlockRenderer.model(blockEntity.getBlockState(), blockEntity, poseStack, buffer, packedLight, packedOverlay);
            renderContent(blockEntity, partialTick, poseStack, buffer, packedLight, packedOverlay);
            poseStack.popPose();
        }else renderContent(blockEntity, partialTick, poseStack, buffer, packedLight, packedOverlay);
    }

    private void renderContent(AccDisplayBlockEntity blockEntity, float partialTick, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, int packedOverlay){
        if(HologramRenderScope.isActive()) return;
        // ------------------------------------DISPLAY CHECKS------------------------------------
        if (!blockEntity.isNetworkRoot()) {
            return;
        }
        var pos = blockEntity.getBlockPos();
        if(!ViewSceneRenderer.isCapturing() && !visibility.shouldRender(blockEntity, null, poseStack, buffer,
                getRenderBoundingBox(blockEntity).move(-pos.getX(), -pos.getY(), -pos.getZ()))) return;
        // Secondary views omit recursive feeds and must leave the player's retained content alone
        if(ViewSceneRenderer.isCapturing()){
            renderSecondary(blockEntity, partialTick, poseStack, buffer);
            return;
        }
        RetainedDisplay display = retained.computeIfAbsent(blockEntity, ignored -> new RetainedDisplay());
// Consumer integration: display_AccDisplayRenderer_1
        AccHologramWidgetClient.record(blockEntity);
// End consumer integration: display_AccDisplayRenderer_1
        CompoundTag frame = blockEntity.displayFrame();
        var state = blockEntity.getBlockState();
        long now = net.minecraft.Util.getMillis();
        boolean live = ClientRenderDistance.within(blockEntity, 12D * 16);
        int width = blockEntity.surfacePixelWidth(), height = blockEntity.surfacePixelHeight();
        boolean refresh = DisplayFrameSchedule.shouldRender(display.frame != null,
                display.state != state || display.width != width || display.height != height,
                display.frame != frame, live && hasLiveContent(frame),
                now, display.lastFrame, 50L);
        display.geometry(frame, false).render(poseStack, buffer, refresh, target -> display.feeds.record(
                () -> renderContent(blockEntity, partialTick, new PoseStack(), target)));
        if(refresh){
            display.frame = frame; display.state = state; display.lastFrame = now;
            display.width = width; display.height = height;
        }
        if(live && !ViewSceneRenderer.isCapturing()) display.feeds.refresh();
        display.feeds.retain();
        if(!refresh){
            AccDisplayGuiProjection.retain(blockEntity);
// Consumer integration: display_AccDisplayRenderer_2
            DiagnosticTabletGuiProjection.retainAccDisplay(blockEntity.diagnosticTabletSource());
// End consumer integration: display_AccDisplayRenderer_2
        }
    }

    // Camera passes share their own geometry without replacing the player's feed surface
    private void renderSecondary(AccDisplayBlockEntity blockEntity, float partialTick, PoseStack poses, MultiBufferSource buffers){
        var display = retained.computeIfAbsent(blockEntity, ignored -> new RetainedDisplay());
        var frame = blockEntity.displayFrame();
        var state = blockEntity.getBlockState();
        long now = net.minecraft.Util.getMillis();
        int width = blockEntity.surfacePixelWidth(), height = blockEntity.surfacePixelHeight();
        boolean refresh = DisplayFrameSchedule.shouldRender(display.secondaryFrame != null,
                display.secondaryState != state || display.secondaryWidth != width || display.secondaryHeight != height,
                display.secondaryFrame != frame, hasLiveContent(frame), now, display.lastSecondaryFrame, 50L);
        display.geometry(frame, true).render(poses, buffers, refresh,
                target -> renderContent(blockEntity, partialTick, new PoseStack(), target));
        if(refresh){
            display.secondaryFrame = frame; display.secondaryState = state; display.lastSecondaryFrame = now;
            display.secondaryWidth = width; display.secondaryHeight = height;
        }
// Consumer integration: display_AccDisplayRenderer_3
        AccHologramWidgetClient.record(blockEntity);
// End consumer integration: display_AccDisplayRenderer_3
        if(!refresh){
            AccDisplayGuiProjection.retain(blockEntity);
// Consumer integration: display_AccDisplayRenderer_4
            DiagnosticTabletGuiProjection.retainAccDisplay(blockEntity.diagnosticTabletSource());
// End consumer integration: display_AccDisplayRenderer_4
        }
    }

    // Text-only frames have no client animation; incoming frame changes still update immediately
    private static boolean hasLiveContent(CompoundTag frame){
        String state = frame.getString("State");
        return switch(state){
            case "display_link", "unavailable", "unbound" -> false;
            case "external" -> !"text".equals(frame.getCompound("External").getString("Format"));
            default -> true;
        };
    }

    private static final class RetainedDisplay{
        private final RenderGeometryCache geometry = new RenderGeometryCache();
        private final RenderGeometryCache secondaryGeometry = new RenderGeometryCache();
        private final RenderGeometryCache widgets = new RenderGeometryCache(true);
        private final RenderGeometryCache secondaryWidgets = new RenderGeometryCache(true);
        private final ViewSceneRequests feeds = new ViewSceneRequests();
        private CompoundTag frame;
        private net.minecraft.world.level.block.state.BlockState state;
        private long lastFrame;
        private int width, height;
        private CompoundTag secondaryFrame;
        private net.minecraft.world.level.block.state.BlockState secondaryState;
        private long lastSecondaryFrame;
        private int secondaryWidth, secondaryHeight;
        private AABB bounds;
        private CompoundTag boundsFrame;
        private net.minecraft.world.level.block.state.BlockState boundsState;
        private long boundsTick;
        private int boundsWidth;
        private int boundsHeight;

        // Retain authored widget order without changing batching for other display modes
        private RenderGeometryCache geometry(CompoundTag frame, boolean secondary){
            if("graph".equals(frame.getString("State")) && "widgets".equals(frame.getString("Mode"))){
                return secondary ? secondaryWidgets : widgets;
            }
            return secondary ? secondaryGeometry : geometry;
        }
    }

    // Keep the original layers and layout in the display's local coordinates
    private void renderContent(AccDisplayBlockEntity blockEntity, float partialTick,
                               PoseStack poseStack, MultiBufferSource buffer){
// Consumer integration: display_AccDisplayRenderer_5
        AccHologramWidgetClient.record(blockEntity);
// End consumer integration: display_AccDisplayRenderer_5
        CompoundTag frame = blockEntity.displayFrame();
        String state = frame.getString("State");
        if (state.isBlank() || "unbound".equals(state)) {
            return;
        }
        int blocksWide = blockEntity.networkWidth();
        int blocksHigh = blockEntity.networkHeight();
        int pixelWidth = blockEntity.surfacePixelWidth();
        int pixelHeight = blockEntity.surfacePixelHeight();
        Direction facing = blockEntity.getBlockState().getValue(AccDisplayBlock.FACING);
        Direction right = blockEntity.screenRight();
        AccDisplayBlock displayBlock = (AccDisplayBlock) blockEntity.getBlockState().getBlock();
        double verticalCenter = verticalCenter(displayBlock.displayType(),
                blockEntity.getBlockState().getValue(AccDisplayBlock.Y_ALIGNMENT));

        poseStack.pushPose();
        poseStack.translate(
                0.5D + right.getStepX() * (blocksWide - 1) * 0.5D, verticalCenter - (blocksHigh - 1) * 0.5D, 0.5D + right.getStepZ() * (blocksWide - 1) * 0.5D);
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180.0F - facing.toYRot()));
        poseStack.translate(0.0D, 0.0D, renderPlane(displayBlock.displayType(), blockEntity.getBlockState().getValue(AccDisplayBlock.Z_ALIGNMENT)));
        poseStack.scale(-1.0F / com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.PIXELS_PER_BLOCK, -1.0F / com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.PIXELS_PER_BLOCK, 1.0F / com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.PIXELS_PER_BLOCK);
        poseStack.translate(-pixelWidth * 0.5F, -pixelHeight * 0.5F, 0.0F);

        renderSurface(blockEntity, partialTick, poseStack, buffer);
        poseStack.popPose();
    }

    // Draw the same complete surface in world displays and target inspector previews
    void renderSurface(AccDisplayBlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffer){
        CompoundTag frame = blockEntity.displayFrame();
        String state = frame.getString("State");
        int pixelWidth = blockEntity.surfacePixelWidth();
        if(com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.opaqueBackground(state, frame.getString("Mode")))
            fillAtZ(0, 0, pixelWidth, blockEntity.surfacePixelHeight(), 0.0F, 0xFF101419, poseStack, buffer);

        // ------------------------------------CONTENT LAYOUT------------------------------------
        ListTag sources = frame.getList("Sources", Tag.TAG_COMPOUND);
        int contentAreaHeight = blockEntity.contentPixelHeight();
        var contentLayout = blockEntity.contentLayout();
        boolean transformedContent = frame.contains("ContentNode", Tag.TAG_STRING)
                && ("external".equals(state) || "graph".equals(state)
                || "crn".equals(state));
        int renderWidth = pixelWidth;
        int renderHeight = contentAreaHeight;
        if (transformedContent) {
            renderWidth = contentLayout.width();
            renderHeight = contentLayout.height();
            poseStack.pushPose();
            poseStack.translate(contentLayout.x() + renderWidth * 0.5F,
                    contentLayout.y() + renderHeight * 0.5F, 0.0F);
            poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(contentLayout.rotation()));
            poseStack.scale(contentLayout.scale(), contentLayout.scale(), 1.0F);
            poseStack.translate(-renderWidth * 0.5F, -renderHeight * 0.5F, 0.0F);
        }
        // ------------------------------------DISPLAY CONTENT------------------------------------
        double textScale = DisplayTextScale.supportsFrame(frame)
                ? DisplayTextScale.read(frame) : DisplayTextScale.DEFAULT;
        if("compute".equals(state)){
            var snapshot = com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot.fromTag(
                    frame.getCompound(com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot.TAG));
            int logicalHeight = Math.max(48, renderHeight * 2);
            float monitorScale = renderHeight / (float)logicalHeight;
            int logicalWidth = Math.max(96, Math.round(renderWidth / monitorScale));
            poseStack.pushPose(); poseStack.scale(monitorScale, monitorScale, 1);
            com.rieno.gadgetsandgizmos.lib.client.ui.ComputeMonitorPainter.draw(
                    com.rieno.gadgetsandgizmos.lib.client.ui.HudWidgetRenderer.surface(poseStack, buffer, font,
                            CONTENT_Z, -.004F, TEXT_Z, LightTexture.FULL_BRIGHT), font, snapshot,
                    blockEntity.networkWidth(), logicalWidth, logicalHeight);
            poseStack.popPose();
        }else if ("initializing".equals(state)) {
            renderInit(frame, renderWidth, renderHeight, poseStack, buffer);
        } else if ("unavailable".equals(state)) {
            fillAtZ(0, 0, renderWidth, renderHeight, CONTENT_Z,
                    0xFF101419, poseStack, buffer);
            drawCentered(frame.getString("Message"), renderWidth,
                    renderHeight / 2, 0xFFB7C0C8, poseStack, buffer);
        } else if ("display_link".equals(state)) {
            renderDisplayLink(frame, renderWidth, renderHeight, poseStack, buffer, textScale);
        } else if ("external".equals(state)) {
            CompoundTag external = frame.getCompound("External");
// Consumer integration: display_AccDisplayRenderer_6
            if (!"diagnostic_tablet".equals(external.getString("Format"))
                    || !DiagnosticTabletGuiProjection.renderAccDisplay(
                    blockEntity.diagnosticTabletSource(), renderWidth, renderHeight,
                    partialTick, poseStack, buffer)) {
// End consumer integration: display_AccDisplayRenderer_6
                renderExternal(blockEntity, external, renderWidth, renderHeight, poseStack, buffer, textScale);
            }
        } else if ("crn".equals(state)) {
            renderScaledCrn(blockEntity, frame, renderWidth, renderHeight, poseStack, buffer, textScale);
        } else if ("graph".equals(state)) {
            String mode = frame.getString("Mode");
            if (!("graph".equals(mode) || "plotter".equals(mode))
                    || !AccDisplayGuiProjection.render(blockEntity, mode,
                    renderWidth, renderHeight, partialTick, poseStack, buffer)) {
                renderGraphFrame(blockEntity, renderWidth, renderHeight, poseStack, buffer);
            }
        }
        if (transformedContent) {
            poseStack.popPose();
        }
        // ------------------------------------SOURCE SELECTOR------------------------------------
        if (sources.size() > 1) {
            renderTaskbar(frame, sources, pixelWidth, contentAreaHeight, poseStack, buffer);
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Draw the taskbar
    private void renderTaskbar(CompoundTag frame, ListTag sources, int width, int top,
                               PoseStack poseStack, MultiBufferSource buffer) {
        int bottom = top + com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.TASKBAR_PIXELS;
        fillAtZ(0, top, width, bottom, TASKBAR_BASE_Z,
                0xF20C1319, poseStack, buffer);
        fillAtZ(0, top, width, top + 1, TASKBAR_SELECTION_Z,
                0xFF3B5666, poseStack, buffer);
        String active = frame.getString("ActiveSource");
        for (int idx = 0; idx < sources.size(); idx++) {
            CompoundTag src = sources.getCompound(idx);
            int left = idx * width / sources.size();
            int right = (idx + 1) * width / sources.size();
            boolean selected = active.equals(src.getString("Id"));
            if (selected) {
                fillAtZ(left, top + 1, right, bottom, TASKBAR_SELECTION_Z,
                        0xFF244858, poseStack, buffer);
                fillAtZ(left, top, right, top + 2, TASKBAR_ACCENT_Z,
                        0xFF63C6E8, poseStack, buffer);
            }
            String label = trim(src.getString("Label"),
                    Math.max(1, (right - left - 4) / Math.max(1, font.width("W"))));
            drawTextAtZ(label, left + Math.max(2, (right - left - font.width(label)) / 2),
                    top + 3, TASKBAR_TEXT_Z, selected ? 0xFFFFFFFF : 0xFFB7C0C8,
                    poseStack, buffer);
        }
    }

    // Draw the display link
    private void renderDisplayLink(CompoundTag frame, int width, int height,
                                   PoseStack poseStack, MultiBufferSource buffer, double textScale) {
        renderDisplayText(frame.getList("Lines", Tag.TAG_STRING),
                0, width, height, 0xFFFFFFFF, poseStack, buffer, textScale);
    }

    // Scale linked schedule text and spacing while keeping the source taskbar at its original size
    private void renderScaledCrn(AccDisplayBlockEntity display, CompoundTag frame, int width, int height,
                                  PoseStack poseStack, MultiBufferSource buffer, double textScale){
        double scale = Math.min(DisplayTextScale.normalize(textScale), Math.max(0.25D, height / 14.0D));
        poseStack.pushPose();
        try{
            poseStack.scale((float) scale, (float) scale, 1.0F);
            renderCrn(display, frame, DisplayTextScale.canvasSize(width, scale),
                    DisplayTextScale.canvasSize(height, scale), poseStack, buffer, textScale);
        }finally{
            poseStack.popPose();
        }
    }

    // Draw the CRN
    private void renderCrn(AccDisplayBlockEntity display, CompoundTag frame, int width, int height,
                           PoseStack poseStack, MultiBufferSource buffer, double textScale) {
        // -----------------------------------------------------DISPLAY DATA-----------------------------------------------------
        CompoundTag data = frame.getCompound("CrnData");
        String mode = frame.getString("Mode");
        String ship = usable(data.getString("ShipName"), "Unnamed Ship");
        String current = usable(data.getString("CurrentStop"), "At sea");
        String target = usable(data.getString("TargetStop"), data.getString("Status"));
        String next = usable(data.getString("NextStop"), "End of route");
        String status = usable(data.getString("Status"), "Awaiting shipping schedule");
        String eta = formatEta(data.getLong("EtaSeconds"));
        String staticText = frame.getString("Text");
        // -----------------------------------------------------TEXT LINES-----------------------------------------------------
        ListTag dataLines = frame.getList("DataLines", Tag.TAG_STRING);
        // ------------------------------------EXTERNAL PAYLOAD------------------------------------
        CompoundTag externalPayload = frame.getCompound("ExternalPayload");
        if (!dataLines.isEmpty()) {
            current = displayLine(dataLines, 0, current);
            target = displayLine(dataLines, 1, current);
            next = displayLine(dataLines, 2, target);
            status = displayLine(dataLines, 3, status);
            if (staticText.isBlank()) {
                StringBuilder joined = new StringBuilder();
                for (int idx = 0; idx < dataLines.size(); idx++) {
                    if (idx > 0) joined.append('\n');
                    joined.append(dataLines.getString(idx));
                }
                staticText = joined.toString();
            }
        }
        if(height < 28 && !AdvancedGraphCatalog.isCrnStaticTextMode(mode)){
            crnHeader(ship, crnCategory(mode), width, poseStack, buffer);
            return;
        }
        if (!externalPayload.isEmpty()
                && !AdvancedGraphCatalog.isCrnStaticTextMode(mode)) {
            crnHeader(ship, crnCategory(mode), width, poseStack, buffer);
            poseStack.pushPose();
            poseStack.translate(0.0F, 14.0F, 0.0F);
            renderExternal(display, externalPayload, width, Math.max(1, height - 26),
                    poseStack, buffer, "crn".equals(externalPayload.getString("Format")) ? 1.0D : textScale);
            poseStack.popPose();
            crnFooter(eta + "  \u2022  " + status, width, height, poseStack, buffer);
            return;
        }

        // -----------------------------------------------------DISPLAY MODE-----------------------------------------------------
        switch (mode) {
            case "passenger_information/running_text" -> {
                crnHeader(ship, "PASSENGER INFORMATION", width, poseStack, buffer);
                drawCentered(trim(status + "  \u2022  Next: " + target,
                                Math.max(12, width / 5)),
                        width, Math.max(18, height / 2), 0xFFFFFFFF, poseStack, buffer);
            }
            case "train_destination/simple" -> {
                crnHeader(ship, "DESTINATION", width, poseStack, buffer);
                drawCrnHeadline(target, width, height, 0xFFFFFFFF, poseStack, buffer);
            }
            case "train_destination/extended" -> {
                crnHeader(ship, "DESTINATION", width, poseStack, buffer);
                drawCrnHeadline(target, width, height - 14, 0xFFFFFFFF, poseStack, buffer);
                drawCentered(font.plainSubstrByWidth("Next: " + next, Math.max(0, width - 10)),
                        width, Math.max(18, height - 15),
                        0xFF8FD8F4, poseStack, buffer);
            }
            case "train_destination/detailed" -> {
                crnHeader(ship, "TRAIN DESTINATION", width, poseStack, buffer);
                crnRow("FROM", current, 18, width, height - 16, poseStack, buffer);
                crnRow("TO", target, 31, width, height - 16, poseStack, buffer);
                crnRow("NEXT", next, 44, width, height - 16, poseStack, buffer);
                crnFooter(eta + "  \u2022  " + status, width, height, poseStack, buffer);
            }
            case "platform/running_text" -> {
                crnHeader(ship, "PLATFORM INFORMATION", width, poseStack, buffer);
                drawCentered(trim(target + "  \u2022  " + eta,
                                Math.max(12, width / 5)),
                        width, Math.max(18, height / 2), 0xFFFFFFFF, poseStack, buffer);
            }
            case "platform/table" -> {
                crnHeader(ship, "PLATFORM", width, poseStack, buffer);
                crnTableHeader(width, height, 17, poseStack, buffer);
                crnTableRow(current, "Now", 29, width, height, poseStack, buffer);
                crnTableRow(target, eta, 42, width, height, poseStack, buffer);
                crnTableRow(next, "Next", 55, width, height, poseStack, buffer);
            }
            case "platform/focus" -> {
                crnHeader(ship, "NEXT SERVICE", width, poseStack, buffer);
                drawCrnHeadline(target, width, height - 18, 0xFFFFFFFF, poseStack, buffer);
                crnFooter(eta + "  \u2022  " + status, width, height, poseStack, buffer);
            }
            case "departure_board/table" -> {
                crnHeader(usable(data.getString("ScheduleTitle"), ship),
                        "DEPARTURES", width, poseStack, buffer);
                crnTableHeader(width, height, 17, poseStack, buffer);
                crnTableRow(target, eta, 29, width, height - 16, poseStack, buffer);
                crnTableRow(next, "Following", 42, width, height - 16, poseStack, buffer);
                crnFooter(data.getInt("RemainingStops") + " stops remaining",
                        width, height, poseStack, buffer);
            }
            case "static_text/simple_text" -> drawCrnHeadline(
                    usable(staticText, status), width, height,
                    0xFFFFFFFF, poseStack, buffer);
            case "static_text/rich_text" -> {
                String[] lines = usable(staticText, status).split("\\R", -1);
                int y = Math.max(5, (height - lines.length * (font.lineHeight + 2)) / 2);
                for (String line : lines) {
                    if(y + font.lineHeight > height) break;
                    drawCentered(font.plainSubstrByWidth(line, Math.max(0, width - 10)), width, y,
                            y == Math.max(5, (height - lines.length * (font.lineHeight + 2)) / 2)
                                    ? 0xFF8FD8F4 : 0xFFFFFFFF,
                            poseStack, buffer);
                    y += font.lineHeight + 2;
                    if (y >= height - font.lineHeight) break;
                }
            }
            case "passenger_information/detailed_with_schedule" ->
                    renderCrnPassengerSchedule(data, ship, current, target, next,
                            status, eta, width, height, poseStack, buffer);
            default -> renderCrnPassengerSchedule(data, ship, current, target, next,
                    status, eta, width, height, poseStack, buffer);
        }
    }

    // Get the display line
    private static String displayLine(ListTag lines, int idx, String fallback) {
        if (idx < 0 || idx >= lines.size()) return fallback;
        String val = lines.getString(idx);
        return val == null || val.isBlank() ? fallback : val;
    }

    // Get the CRN category
    private static String crnCategory(String mode) {
        return switch (mode) {
            case "train_destination/simple", "train_destination/extended" -> "DESTINATION";
            case "train_destination/detailed" -> "TRAIN DESTINATION";
            case "platform/running_text" -> "PLATFORM INFORMATION";
            case "platform/table" -> "PLATFORM";
            case "platform/focus" -> "NEXT SERVICE";
            case "departure_board/table" -> "DEPARTURES";
            default -> "PASSENGER INFORMATION";
        };
    }

    // Draw the CRN passenger schedule
    private void renderCrnPassengerSchedule(
            CompoundTag data, String ship, String current, String target,
            String next, String status, String eta, int width, int height,
            PoseStack poseStack, MultiBufferSource buffer
    ) {
        crnHeader(ship, "PASSENGER INFORMATION", width, poseStack, buffer);
        crnRow("CURRENT", current, 18, width, height - 16, poseStack, buffer);
        crnRow("DESTINATION", target, 31, width, height - 16, poseStack, buffer);
        crnRow("NEXT", next, 44, width, height - 16, poseStack, buffer);
        if(height >= 69 && width > 12){
            crnProgress(data.getDouble("ProgressPercent") / 100.0D,
                    6, Math.max(48, height - 22), width - 6, poseStack, buffer);
        }
        crnFooter(eta + "  \u2022  " + status, width, height, poseStack, buffer);
    }

    // Handle the CRN header
    private void crnHeader(String title, String category, int width,
                           PoseStack poseStack, MultiBufferSource buffer) {
        fill(0, 0, width, 14, 0xFF123449, poseStack, buffer);
        int columnWidth = Math.max(0, (width - 15) / 2);
        drawText(font.plainSubstrByWidth(title, columnWidth), 5, 3,
                0xFFFFFFFF, poseStack, buffer);
        String shownCategory = font.plainSubstrByWidth(category, columnWidth);
        drawText(shownCategory, Math.max(5, width - font.width(shownCategory) - 5), 3,
                0xFF8FD8F4, poseStack, buffer);
    }

    // Handle the CRN row
    private void crnRow(String label, String val, int y, int width, int height,
                        PoseStack poseStack, MultiBufferSource buffer) {
        if(y + font.lineHeight > height || width <= 12) return;
        int valueX = Math.min(width / 3, Math.max(6, font.width(label) + 12));
        drawText(font.plainSubstrByWidth(label, Math.max(0, valueX - 12)),
                6, y, 0xFF72BBD7, poseStack, buffer);
        drawText(font.plainSubstrByWidth(val, Math.max(0, width - valueX - 6)),
                valueX, y, 0xFFFFFFFF, poseStack, buffer);
    }

    // Handle the CRN table header
    private void crnTableHeader(int width, int height, int y,
                                PoseStack poseStack, MultiBufferSource buffer) {
        if(y + 10 > height || width <= 14) return;
        fill(4, y - 2, width - 4, y + 10, 0xFF14232D, poseStack, buffer);
        int timeX = Math.max(7, width - 31);
        drawText(font.plainSubstrByWidth("DESTINATION", Math.max(0, timeX - 14)),
                7, y, 0xFF72BBD7, poseStack, buffer);
        drawText(font.plainSubstrByWidth("TIME", Math.max(0, width - timeX - 7)), timeX, y,
                0xFF72BBD7, poseStack, buffer);
    }

    // Handle the CRN table row
    private void crnTableRow(String destination, String time, int y, int width, int height,
                             PoseStack poseStack, MultiBufferSource buffer) {
        if(y + font.lineHeight + 2 > height || width <= 14) return;
        line(5, y + font.lineHeight + 1, width - 5, y + font.lineHeight + 1,
                1.0F, 0xFF233844, poseStack, buffer);
        String shownTime = font.plainSubstrByWidth(time, Math.max(0, (width - 14) / 3));
        int timeX = Math.max(7, width - font.width(shownTime) - 7);
        drawText(font.plainSubstrByWidth(destination, Math.max(0, timeX - 14)), 7, y,
                0xFFFFFFFF, poseStack, buffer);
        drawText(shownTime, timeX, y,
                0xFFF1C75B, poseStack, buffer);
    }

    // Handle the CRN footer
    private void crnFooter(String text, int width, int height,
                           PoseStack poseStack, MultiBufferSource buffer) {
        if(height < 28) return;
        int y = height - 13;
        fill(0, y - 2, width, height, 0xFF101B22, poseStack, buffer);
        drawCentered(font.plainSubstrByWidth(text, Math.max(0, width - 10)), width, y,
                0xFFB8CAD3, poseStack, buffer);
    }

    // Draw the CRN headline
    private void drawCrnHeadline(String text, int width, int height, int col,
                                 PoseStack poseStack, MultiBufferSource buffer) {
        String shown = trim(text, Math.max(8, width / 4));
        float scale = Math.max(0.01F, Math.min(Math.min(2.0F, height / (float) Math.max(1, font.lineHeight)),
                Math.max(1.0F, width - 10.0F) / Math.max(1, font.width(shown))));
        float glyphHeight = font.lineHeight * scale;
        float y = Mth.clamp(Math.max(18.0F, height * 0.52F), glyphHeight * 0.5F, height - glyphHeight * 0.5F);
        drawScaledText(shown, width * 0.5F, y,
                col, scale, true, poseStack, buffer);
    }

    // Handle the CRN progress
    private static void crnProgress(double progress, int left, int y, int right,
                                    PoseStack poseStack, MultiBufferSource buffer) {
        int safeRight = Math.max(left + 1, right);
        roundedFillAtZ(left, y, safeRight, y + 5,
                CONTENT_Z, 0xFF263945, 2, poseStack, buffer);
        int filled = left + (int) Math.round((safeRight - left)
                * Mth.clamp(progress, 0.0D, 1.0D));
        roundedFillAtZ(left, y, filled, y + 5,
                OVERLAY_Z, 0xFF47B9E8, 2, poseStack, buffer);
    }

    // Format the eta
    private static String formatEta(long seconds) {
        if (seconds < 0L) return "ETA --";
        long minutes = seconds / 60L;
        long remaining = seconds % 60L;
        return String.format(java.util.Locale.ROOT, "ETA %d:%02d", minutes, remaining);
    }

    // Get the usable
    private static String usable(String val, String fallback) {
        return val == null || val.isBlank() ? fallback : val;
    }

    // Draw the external
    private void renderExternal(AccDisplayBlockEntity display, CompoundTag frame, int width, int height,
                                PoseStack poseStack, MultiBufferSource buffer, double textScale) {
        if("camera".equals(frame.getString("Format"))){
            if(com.rieno.gadgetsandgizmos.lib.client.view.ViewSceneRenderer.isCapturing()) return;
            var ref = com.rieno.gadgetsandgizmos.lib.view.ViewReference.fromTag(frame.getCompound("ViewSource"));
            if(ref != null && !ref.isInDimension(display.getLevel())){
                ListTag lines = new ListTag();
                for(var line : com.rieno.gadgetsandgizmos.lib.client.render.StyledText.wrap(font,
                        Component.translatable("gadgetsngizmos.camera.cross_dimension").getString(),
                        "regular", Math.max(1, width - 12)))
                    lines.add(net.minecraft.nbt.StringTag.valueOf(line.getString()));
                renderDisplayText(lines, 0, width, height, 0xFFADC3D4, poseStack, buffer, 1);
                return;
            }
            if(ref == null || !com.rieno.gadgetsandgizmos.lib.client.view.ViewSceneRenderer.drawVisible(
                    ref, width, height, CONTENT_Z, poseStack, buffer)){
                drawCentered("Waiting for camera", width, height / 2, 0xFFADC3D4, poseStack, buffer);
            }
            AccDisplayCameraProjection.render(display, ref, width, height, font, poseStack, buffer, CONTENT_Z);
            return;
        }
        if ("crn".equals(frame.getString("Format"))) {
            renderScaledCrn(display, frame, width, height, poseStack, buffer, textScale);
            return;
        }
        if ("computed".equals(frame.getString("Format"))) {
            renderComputed(frame, width, height, poseStack, buffer);
            return;
        }
        if ("text".equals(frame.getString("Format"))) {
            renderDisplayText(frame.getList("Lines", Tag.TAG_STRING),
                    0, width, height, 0xFFFFFFFF, poseStack, buffer, textScale);
            return;
        }
        if("terminal".equals(frame.getString("Format"))){
            var terminal = com.rieno.gadgetsandgizmos.lib.script.ScriptTerminal.fromDisplayFrame(frame);
            if(terminal != null){
                com.rieno.gadgetsandgizmos.lib.client.render.ScriptTerminalRenderer.render(terminal, poseStack, buffer,
                        width, height, CONTENT_Z, frame.getBoolean("PreserveAspect")); return;
            }
        }
        if ("terminal".equals(frame.getString("Format"))
                && renderComputerCraftTerminal(frame, width, height, poseStack, buffer)) {
            return;
        }
        ListTag lines = frame.getList("Lines", Tag.TAG_STRING);
        int columns = Math.max(1, frame.getInt("Width"));
        int rows = Math.max(1, frame.getInt("Height"));
        float cellWidth = width / (float) columns;
        float cellHeight = height / (float) rows;
        ListTag foreground = frame.getList("Foreground", Tag.TAG_STRING);
        ListTag background = frame.getList("Background", Tag.TAG_STRING);
        for (int row = 0; row < Math.min(rows, lines.size()); row++) {
            String line = lines.getString(row);
            String fg = row < foreground.size() ? foreground.getString(row) : "0".repeat(columns);
            String bg = row < background.size() ? background.getString(row) : "f".repeat(columns);
            if (cellWidth < 4.0F) {
                drawText(trim(line, columns), 1, Math.round(row * cellHeight),
                        0xFFFFFFFF, poseStack, buffer);
                continue;
            }
            for (int column = 0; column < Math.min(columns, line.length()); column++) {
                float left = column * cellWidth;
                float top = row * cellHeight;
                fill(left, top, left + cellWidth, top + cellHeight,
                        terminalColor(frame, colorAt(bg, column, 'f')), poseStack, buffer);
                char character = line.charAt(column);
                if (character != ' ') {
                    String glyph = String.valueOf(character);
                    float glyphScale = Math.min(1.0F, Math.min(
                            Math.max(0.1F, cellWidth - 0.5F) / Math.max(1, font.width(glyph)),
                            Math.max(0.1F, cellHeight) / Math.max(1, font.lineHeight)));
                    poseStack.pushPose();
                    poseStack.translate(left, top, 0.0F);
                    poseStack.scale(glyphScale, glyphScale, 1.0F);
                    drawText(glyph, 0, 0,
                            terminalColor(frame, colorAt(fg, column, '0')), poseStack, buffer);
                    poseStack.popPose();
                }
            }
        }
    }

    // Draw the display text
    private void renderDisplayText(ListTag lines, int top, int width, int height,
                                   int col, PoseStack poseStack,
                                   MultiBufferSource buffer, double textScale) {
        if (lines.isEmpty() || width <= 0 || height <= 0) {
            return;
        }
        int longest = 1;
        for (int idx = 0; idx < lines.size(); idx++) {
            longest = Math.max(longest, font.width(lines.getString(idx)));
        }
        DisplayTextScale.Layout layout = DisplayTextScale.layout(width, height, longest,
                lines.size(), font.lineHeight, textScale);
        float scale = (float) layout.scale();
        float lineHeight = (float) layout.lineHeight();
        float y = top + (float) layout.top();
        for (int idx = 0; idx < layout.visibleLines(); idx++) {
            String line = font.plainSubstrByWidth(lines.getString(idx), layout.maximumLineWidth());
            if (!line.isBlank()) {
                drawScaledText(line, width * 0.5F, y + lineHeight * 0.5F,
                        col, scale, true, poseStack, buffer);
            }
            y += lineHeight;
            if (y > top + height) {
                break;
            }
        }
    }

    // Draw the ComputerCraft terminal
    private static boolean renderComputerCraftTerminal(
            CompoundTag frame, int width, int height,
            PoseStack poseStack, MultiBufferSource buffer) {
        try {
            Class<?> renderer = Class.forName(
                    "com.rieno.gadgetsandgizmos.compat.computercraft.client.AccDisplayComputerCraftRenderer");
            Object res = renderer.getMethod("render", CompoundTag.class, int.class, int.class,
                            PoseStack.class, MultiBufferSource.class)
                    .invoke(null, frame, width, height, poseStack, buffer);
            return res instanceof Boolean rendered && rendered;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    // Draw the computed
    private void renderComputed(CompoundTag frame, int width, int height,
                                PoseStack poseStack, MultiBufferSource buffer) {
        int sourceWidth = Math.max(1, frame.getInt("Width"));
        int sourceHeight = Math.max(1, frame.getInt("Height"));
        double scaleX = width / (double) sourceWidth;
        double scaleY = height / (double) sourceHeight;
        ListTag widgets = frame.getList("Widgets", Tag.TAG_COMPOUND);
        for (int idx = 0; idx < widgets.size(); idx++) {
            CompoundTag widget = widgets.getCompound(idx);
            CompoundTag properties = widget.getCompound("Properties");
            int x = (int) Math.round(widget.getInt("X") * scaleX);
            int y = (int) Math.round(widget.getInt("Y") * scaleY);
            int widgetWidth = Math.max(1, (int) Math.round(widget.getInt("W") * scaleX));
            int widgetHeight = Math.max(1, (int) Math.round(widget.getInt("H") * scaleY));
            int col = opaque(widget.getInt("Color"), 0xFF4DA7D1);
            String type = widget.getString("Type");
            switch (type) {
                case "button" -> {
                    drawComputedPanelAt(x, y, widgetWidth, widgetHeight,
                            0xE61B2732, col, 1, 3, poseStack, buffer);
                    drawComputedText(properties.getString("label"), x, y,
                            widgetWidth, widgetHeight, col, properties.getString("alignment"),
                            scaleY, poseStack, buffer);
                }
                case "slider" -> {
                    double amount = rangeAmount(properties, "minimum", "maximum");
                    int trackHeight = Math.max(2, widgetHeight / 4);
                    int trackY = y + (widgetHeight - trackHeight) / 2;
                    roundedFillAtZ(x, trackY, x + widgetWidth, trackY + trackHeight,
                            COMPUTED_BASE_Z, 0xFF263640, trackHeight / 2, poseStack, buffer);
                    roundedFillAtZ(x, trackY, x + (int) Math.round(widgetWidth * amount),
                            trackY + trackHeight, COMPUTED_WIDGET_Z, col,
                            trackHeight / 2, poseStack, buffer);
                }
                case "progress" -> {
                    double maximum = properties.getDouble("maximum");
                    double amount = maximum > 0.0D
                            ? Mth.clamp(properties.getDouble("value") / maximum, 0.0D, 1.0D) : 0.0D;
                    roundedFillAtZ(x, y, x + widgetWidth, y + widgetHeight,
                            COMPUTED_BASE_Z, 0xFF263640, 3, poseStack, buffer);
                    roundedFillAtZ(x, y, x + (int) Math.round(widgetWidth * amount),
                            y + widgetHeight, COMPUTED_WIDGET_Z, col, 3, poseStack, buffer);
                }
                case "clock" -> drawComputedText(
                        java.time.LocalTime.now().withNano(0).toString(), x, y,
                        widgetWidth, widgetHeight, col, properties.getString("alignment"),
                        scaleY, poseStack, buffer);
                default -> drawComputedText(properties.getString("text"), x, y,
                        widgetWidth, widgetHeight, col, properties.getString("alignment"),
                        scaleY, poseStack, buffer);
            }
        }
    }

    // Get the range amount
    private static double rangeAmount(CompoundTag properties, String minimumKey, String maximumKey) {
        double minimum = properties.getDouble(minimumKey);
        double maximum = properties.getDouble(maximumKey);
        if (!(maximum > minimum)) maximum = minimum + 1.0D;
        return Mth.clamp((properties.getDouble("value") - minimum) / (maximum - minimum),
                0.0D, 1.0D);
    }

    // Draw the computed text
    private void drawComputedText(String text, int x, int y, int width, int height,
                                  int col, String alignment, double displayScale,
                                  PoseStack poseStack, MultiBufferSource buffer) {
        if (text == null || text.isBlank()) return;
        float scale = (float) Math.max(0.1D, Math.min(displayScale,
                height / (double) Math.max(1, font.lineHeight)));
        float drawX = switch (alignment == null ? "" : alignment.toLowerCase(java.util.Locale.ROOT)) {
            case "right" -> x + width - font.width(text) * scale;
            case "center" -> x + (width - font.width(text) * scale) * 0.5F;
            default -> x;
        };
        float drawY = y + (height - font.lineHeight * scale) * 0.5F;
        poseStack.pushPose();
        poseStack.translate(drawX, drawY, 0.0F);
        poseStack.scale(scale, scale, 1.0F);
        drawTextAtZ(text, 0, 0, COMPUTED_TEXT_Z, col, poseStack, buffer);
        poseStack.popPose();
    }

    // Draw the computed panel
    private static void drawComputedPanelAt(int x, int y, int width, int height,
                                            int background, int border, int borderWidth, int radius,
                                            PoseStack poseStack, MultiBufferSource buffer) {
        roundedFillAtZ(x, y, x + width, y + height,
                COMPUTED_WIDGET_Z, border, radius, poseStack, buffer);
        if (width > borderWidth * 2 && height > borderWidth * 2) {
            roundedFillAtZ(x + borderWidth, y + borderWidth,
                    x + width - borderWidth, y + height - borderWidth,
                    COMPUTED_OVERLAY_Z, background, Math.max(0, radius - borderWidth),
                    poseStack, buffer);
        }
    }

    // Get the opaque
    private static int opaque(int col, int fallback) {
        if (col == 0) return fallback;
        return (col & 0xFF000000) == 0 ? col | 0xFF000000 : col;
    }

    // Get the color
    private static char colorAt(String colors, int idx, char fallback) {
        return colors != null && idx >= 0 && idx < colors.length()
                ? colors.charAt(idx) : fallback;
    }

    // Get the terminal color
    private static int terminalColor(char col) {
        return switch (Character.toLowerCase(col)) {
            case '0' -> 0xFFF0F0F0;
            case '1' -> 0xFFF2B233;
            case '2' -> 0xFFE57FD8;
            case '3' -> 0xFF99B2F2;
            case '4' -> 0xFFDEDE6C;
            case '5' -> 0xFF7FCC19;
            case '6' -> 0xFFF2B2CC;
            case '7' -> 0xFF4C4C4C;
            case '8' -> 0xFF999999;
            case '9' -> 0xFF4C99B2;
            case 'a' -> 0xFFB266E5;
            case 'b' -> 0xFF3366CC;
            case 'c' -> 0xFF7F664C;
            case 'd' -> 0xFF57A64E;
            case 'e' -> 0xFFCC4C4C;
            default -> 0xFF111111;
        };
    }

    // Get the terminal color
    private static int terminalColor(CompoundTag frame, char col) {
        int[] palette = frame.getIntArray("Palette");
        int digit = Character.digit(col, 16);
        int paletteIndex = digit < 0 ? -1 : 15 - digit;
        if (paletteIndex >= 0 && paletteIndex < palette.length) {
            return palette[paletteIndex] | 0xFF000000;
        }
        return terminalColor(col);
    }

    // Get the vertical center
    private static double verticalCenter(AccDisplayBlock.DisplayType type,
                                         AccDisplayBlock.Alignment alignment) {
        return AccDisplayWidgetGeometry.verticalCenter(type, alignment);
    }

    // Draw the plane
    private static double renderPlane(AccDisplayBlock.DisplayType type,
                                      AccDisplayBlock.Alignment alignment) {
        return AccDisplayWidgetGeometry.renderPlane(type, alignment);
    }

    // Draw the init
    private void renderInit(CompoundTag frame, int width, int height,
                                      PoseStack poseStack, MultiBufferSource buffer) {
        int percent = Mth.clamp(frame.getInt("Percent"), 0, 100);
        String status = frame.getString("Status");
        drawCentered("Initializing ship controls: " + percent + "%", width,
                height / 2 - 18, 0xFFFFAA00, poseStack, buffer);
        int barLeft = Math.max(8, width / 12);
        int barRight = Math.min(width - 8, width - width / 12);
        int barTop = height / 2 - 5;
        fillAtZ(barLeft, barTop, barRight, barTop + 9,
                CONTENT_Z, 0xFF1D2B36, poseStack, buffer);
        fillAtZ(barLeft + 1, barTop + 1,
                barLeft + 1 + (int) Math.round((barRight - barLeft - 2) * percent / 100.0D),
                barTop + 8, OVERLAY_Z, 0xFF43C867, poseStack, buffer);
        if (!status.isBlank()) {
            drawCentered(trim(status, Math.max(24, width / 6)), width,
                    height / 2 + 10, 0xFFFFFFFF, poseStack, buffer);
        }
    }

    // Draw the graph frame
    private void renderGraphFrame(AccDisplayBlockEntity blockEntity, int width, int height,
                                  PoseStack poseStack, MultiBufferSource buffer) {
        String mode = blockEntity.displayFrame().getString("Mode");
        if ("graph".equals(mode)) {
            renderNodeGraph(blockEntity, blockEntity.graph(), width, height, poseStack, buffer);
            return;
        }
        if ("plotter".equals(mode)) {
            renderPlotter(blockEntity, blockEntity.graph(), width, height, poseStack, buffer);
            return;
        }
        renderWidgets(blockEntity, blockEntity.widgetNodes(), width, height, poseStack, buffer);
    }

    // Draw the widgets
    private void renderWidgets(AccDisplayBlockEntity blockEntity, List<AdvancedGraphDocument.Node> nodes,
                               int width, int height, PoseStack poseStack,
                               MultiBufferSource buffer) {
        boolean rendered = false;
        for (AdvancedGraphDocument.Node node : nodes) {
            if ((!"acc_display_widget".equals(node.type())
                    && !"acc_hologram_widget".equals(node.type())
                    && !"advanced_hud_element".equals(node.type()))
                    || !blockEntity.value(node.id(), "visible").asBoolean()
                    || !blockEntity.targetsThisDisplay(node)) {
                continue;
            }
            var canvas = AccDisplayWidgetGeometry.layout(blockEntity, node, width, height);
            poseStack.pushPose();
            poseStack.translate(canvas.x() + canvas.width() / 2, canvas.y() + canvas.height() / 2, canvas.z());
            poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees((float)canvas.rotation()));
            poseStack.translate(-canvas.width() / 2, -canvas.height() / 2, 0);
            poseStack.scale((float)canvas.scaleX(), (float)canvas.scaleY(), 1);
            boolean hologram = "acc_hologram_widget".equals(node.type());
            try(var clip = hologram ? null : new PlanarQuadClipBuffer(buffer, poseStack.last().pose(),
                    canvas.canvasWidth(), canvas.canvasHeight())){
                MultiBufferSource widgetBuffers = clip == null ? buffer : clip;
                ListTag elements = node.data().getList("WidgetElements", Tag.TAG_COMPOUND);
                for (int idx = 0; idx < elements.size(); idx++) {
                    CompoundTag elm = AdvancedHudElementBinding.resolvedCopy(
                            elements.getCompound(idx),
                            port -> blockEntity.value(node.id(), port));
                    if (elm.contains("Visible", Tag.TAG_BYTE) && !elm.getBoolean("Visible")) {
                        continue;
                    }
                    AdvancedHudWidgetRenderer.growTextElement(font, elm, port -> blockEntity.value(node.id(), port));
                    var element = WidgetElementLayout.resolve(elm, canvas.canvasWidth(), canvas.canvasHeight(), "acc_display_widget".equals(node.type()));
                    int elementWidth = element.bounds().width();
                    int elementHeight = element.bounds().height();
                    String type = elm.getString("Type");
                    poseStack.pushPose();
                    HudWidgetRenderer.transform(poseStack, element);
                    if("camera_source".equals(type)){
                        var ref = blockEntity.widgetCamera(node.id(), elm.getString("InteractionId"));
                        var cameraCanvas = HudWidgetRenderer.surface(poseStack, widgetBuffers, font,
                                CONTENT_Z, -0.004F, TEXT_Z, LightTexture.FULL_BRIGHT);
                        ViewFeedRenderer.drawSurface(cameraCanvas, font, ref, elementWidth, elementHeight,
                                CONTENT_Z, poseStack, widgetBuffers);
                        CameraWidgetClient.renderSurface(blockEntity, node.id(), elm.getString("InteractionId"),
                                hologram, ref, font, elementWidth, elementHeight, CONTENT_Z, poseStack, widgetBuffers);
                        poseStack.popPose();
                        rendered = true;
                        continue;
                    }
                    if ("image".equals(type)) {
                        String src = AdvancedHudWidgetRenderer.imageSource(elm, port -> blockEntity.value(node.id(), port));
                        ResourceLocation texture = AdvancedHudImageClient.resolveTexture(src);
                        if (texture == null) {
                            HudWidgetRenderer.placeholder(HudWidgetRenderer.surface(poseStack, widgetBuffers, font,
                                    CONTENT_Z, -0.004F, TEXT_Z, LightTexture.FULL_BRIGHT), font, "IMG", elementWidth, elementHeight);
                        } else {
                            HudWidgetRenderer.surface(poseStack, widgetBuffers, font,
                                    CONTENT_Z, -0.004F, TEXT_Z, LightTexture.FULL_BRIGHT).draw(
                                    new GuiTextureRegion(texture, 1, 1, 0, 0, 1, 1), 0, 0, elementWidth, elementHeight);
                        }
                        poseStack.popPose();
                        rendered = true;
                        continue;
                    }
                    drawProceduralWidget(blockEntity, node, elm,
                            elementWidth, elementHeight, poseStack, widgetBuffers);
                    poseStack.popPose();
                    rendered = true;
                }
            }
            poseStack.popPose();
        }
        if (!rendered) {
            drawCentered("Add an ACC Display Widget node to the active graph",
                    width, height / 2, 0xFFB7C0C8, poseStack, buffer);
        }
    }

    // Bind live graph data to the same painter used by the designer
    private void drawProceduralWidget(AccDisplayBlockEntity display, AdvancedGraphDocument.Node node,
            CompoundTag elm, int width, int height, PoseStack poses, MultiBufferSource buffers){
        AdvancedHudWidgetRenderer.draw(HudWidgetRenderer.surface(poses, buffers, font,
                        CONTENT_Z, -0.004F, TEXT_Z, LightTexture.FULL_BRIGHT), font, elm, width, height,
                port -> display.value(node.id(), port), display.isWidgetInteractionPulsing(node.id(), elm.getString("InteractionId")));
    }

    // Get the readable text color
    private static int readableTextColor(int configuredColor, int surfaceColor) {
        int alpha = configuredColor >>> 24;
        int redDifference = Math.abs((configuredColor >>> 16 & 0xFF)
                - (surfaceColor >>> 16 & 0xFF));
        int greenDifference = Math.abs((configuredColor >>> 8 & 0xFF)
                - (surfaceColor >>> 8 & 0xFF));
        int blueDifference = Math.abs((configuredColor & 0xFF) - (surfaceColor & 0xFF));
        if (redDifference + greenDifference + blueDifference >= 96 && alpha >= 0x80) {
            return configuredColor;
        }
        int luminance = ((surfaceColor >>> 16 & 0xFF) * 299
                + (surfaceColor >>> 8 & 0xFF) * 587
                + (surfaceColor & 0xFF) * 114) / 1000;
        return luminance >= 144 ? 0xFF101820 : 0xFFF4FBFF;
    }

    // Draw the scaled text
    private void drawScaledText(String text, float x, float y, int col, float scale,
                                boolean centered, PoseStack poseStack, MultiBufferSource buffer){
        if(text == null || text.isBlank()) return;
        drawScaledText(Component.literal(text), x, y, col, scale, centered, poseStack, buffer);
    }

    // Retain font styling when positioning and drawing a widget label
    private void drawScaledText(Component text, float x, float y, int col, float scale,
                                boolean centered, PoseStack poseStack, MultiBufferSource buffer){
        if(text == null || text.getString().isBlank()) return;
        poseStack.pushPose();
        float drawX = centered ? x - font.width(text) * scale * 0.5F : x;
        float drawY = centered ? y - font.lineHeight * scale * 0.5F : y;
        poseStack.translate(drawX, drawY, 0.0F);
        poseStack.scale(scale, scale, 1.0F);
        Matrix4f matrix = new Matrix4f(poseStack.last().pose()).translate(0.0F, 0.0F, TEXT_Z);
        font.drawInBatch(text, 0, 0, col, false, matrix, buffer,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    // Handle the rounded fill
    private static void roundedFill(int left, int top, int right, int bottom, int col,
                                    int requestedRadius,
                                    PoseStack poseStack, MultiBufferSource buffer) {
        roundedFillAtZ(left, top, right, bottom, CONTENT_Z, col,
                requestedRadius, poseStack, buffer);
    }

    // Handle the rounded fill at z
    private static void roundedFillAtZ(int left, int top, int right, int bottom, float z,
                                       int col, int requestedRadius,
                                       PoseStack poseStack, MultiBufferSource buffer) {
        if (right <= left || bottom <= top) {
            return;
        }
        int radius = Math.max(0, Math.min(requestedRadius,
                Math.min((right - left) / 2, (bottom - top) / 2)));
        if (radius <= 1) {
            fillAtZ(left, top, right, bottom, z, col, poseStack, buffer);
            return;
        }
        fillAtZ(left + radius, top, right - radius, bottom, z, col, poseStack, buffer);
        fillAtZ(left, top + radius, right, bottom - radius, z, col, poseStack, buffer);
        for (int row = 0; row < radius; row++) {
            double dy = radius - row - 0.5D;
            int inset = (int) Math.ceil(radius - Math.sqrt(Math.max(0.0D,
                    radius * radius - dy * dy)));
            fillAtZ(left + inset, top + row, right - inset, top + row + 1,
                    z, col, poseStack, buffer);
            fillAtZ(left + inset, bottom - row - 1, right - inset, bottom - row,
                    z, col, poseStack, buffer);
        }
    }

    // Draw the node graph
    private void renderNodeGraph(AccDisplayBlockEntity blockEntity, AdvancedGraphDocument graph, int width, int height,
                                 PoseStack poseStack, MultiBufferSource buffer) {
        if (graph.nodes().isEmpty()) {
            drawCentered("Active graph is empty", width, height / 2,
                    0xFFB7C0C8, poseStack, buffer);
            return;
        }
        drawText("ACTIVE NODE GRAPH  " + graph.nodes().size() + " nodes / "
                + graph.edges().size() + " links", 6, 5, 0xFF75D6FF, poseStack, buffer);
        Map<String, PixelPoint> positions = new LinkedHashMap<>();
        double viewportZoom = Mth.clamp(graph.viewportZoom(), 0.05D, 1.75D);
        double displayScale = Math.max(0.05D, Math.min(
                Math.max(1, width - 16) / 320.0D,
                Math.max(1, height - 28) / 180.0D));
        for (AdvancedGraphDocument.Node node : graph.nodes()) {
            int x = Mth.clamp(8 + (int) Math.round(
                            (graph.viewportX() + node.x() * viewportZoom) * displayScale),
                    8, Math.max(8, width - 73));
            int y = Mth.clamp(20 + (int) Math.round(
                            (graph.viewportY() + node.y() * viewportZoom) * displayScale),
                    20, Math.max(20, height - 17));
            positions.put(node.id(), new PixelPoint(x, y));
        }
        for (AdvancedGraphDocument.Edge edge : graph.edges()) {
            PixelPoint from = positions.get(edge.fromNode());
            PixelPoint to = positions.get(edge.toNode());
            if (from != null && to != null) {
                line(from.x() + 34, from.y() + 6, to.x(), to.y() + 6,
                        1.5F, blockEntity.isExecutionPulsing(GraphRuntime.executionEdgeKey(edge)) ? 0xFFFFD35A : 0xFF56B4A0, poseStack, buffer);
            }
        }
        for (AdvancedGraphDocument.Node node : graph.nodes()) {
            PixelPoint pos = positions.get(node.id());
            int x = pos.x();
            int y = pos.y();
            String label = node.label().isBlank() ? node.type() : node.label();
            fillAtZ(x, y, Math.min(width - 5, x + 68), y + 13,
                    OVERLAY_Z, 0xEE243B4B, poseStack, buffer);
            drawText(trim(label, 11), x + 3, y + 2, 0xFFE7EDF3, poseStack, buffer);
        }
    }

    // Draw the plotter
    private void renderPlotter(AccDisplayBlockEntity blockEntity, AdvancedGraphDocument graph,
                               int width, int height, PoseStack poseStack,
                               MultiBufferSource buffer) {
        String contentNodeId = blockEntity.displayFrame().getString("ContentNode");
        AdvancedGraphDocument.Node src = graph.nodes().stream()
                .filter(node -> "acc_display_plotter".equals(node.type())
                        && (contentNodeId.isBlank() || contentNodeId.equals(node.id()))
                        && blockEntity.value(node.id(), "visible").asBoolean()
                        && blockEntity.targetsThisDisplay(node))
                .findFirst().orElse(null);
        double sample = src == null ? 0.0D : blockEntity.value(src.id(), "value").asNumber();
        Map<String, ArrayDeque<Double>> displaySamples = plotSamples.computeIfAbsent(
                blockEntity, ignored -> new LinkedHashMap<>());
        String sampleSeries = src == null ? "" : src.id();
        ArrayDeque<Double> samples = displaySamples.computeIfAbsent(
                sampleSeries, ignored -> new ArrayDeque<>());
        if (samples.isEmpty() || Double.compare(samples.peekLast(), sample) != 0) {
            samples.addLast(Double.isFinite(sample) ? sample : 0.0D);
            while (samples.size() > MAX_PLOT_SAMPLES) samples.removeFirst();
        }
        drawText("FUNCTION PLOTTER", 6, 5, 0xFF75D6FF, poseStack, buffer);
        drawText("value " + String.format(java.util.Locale.ROOT, "%.4f", sample),
                6, 18, 0xFFE7EDF3, poseStack, buffer);
        List<Double> values = new ArrayList<>(samples);
        if (values.isEmpty()) values = List.of(0.0D);
        double minimum = values.stream().mapToDouble(Double::doubleValue).min().orElse(0.0D);
        double maximum = values.stream().mapToDouble(Double::doubleValue).max().orElse(1.0D);
        double span = Math.max(1.0E-9D, maximum - minimum);
        int plotLeft = 7;
        int plotTop = 31;
        int plotRight = width - 7;
        int plotBottom = height - 17;
        fill(plotLeft, plotTop, plotRight, plotBottom, 0xFF111D25, poseStack, buffer);
        line(plotLeft, plotBottom - 1, plotRight, plotBottom - 1,
                1.0F, 0xFF617581, poseStack, buffer);
        line(plotLeft, plotTop, plotLeft, plotBottom,
                1.0F, 0xFF617581, poseStack, buffer);
        for (int idx = 1; idx < values.size(); idx++) {
            float x0 = plotLeft + (idx - 1) * (plotRight - plotLeft)
                    / (float) Math.max(1, values.size() - 1);
            float x1 = plotLeft + idx * (plotRight - plotLeft)
                    / (float) Math.max(1, values.size() - 1);
            float y0 = plotBottom - 2 - (float) ((values.get(idx - 1) - minimum) / span
                    * Math.max(1, plotBottom - plotTop - 4));
            float y1 = plotBottom - 2 - (float) ((values.get(idx) - minimum) / span
                    * Math.max(1, plotBottom - plotTop - 4));
            lineAtZ(x0, y0, x1, y1, 1.5F, OVERLAY_Z,
                    0xFF67E86B, poseStack, buffer);
        }
        drawText(String.format(java.util.Locale.ROOT, "min %.3f   max %.3f", minimum, maximum),
                6, height - 14, 0xFFB7C0C8, poseStack, buffer);
    }

    // Draw the centered
    private void drawCentered(String text, int width, int y, int col,
                              PoseStack poseStack, MultiBufferSource buffer) {
        drawText(text, (width - font.width(text)) / 2, y, col, poseStack, buffer);
    }

    // Draw the text
    private void drawText(String text, int x, int y, int col,
                          PoseStack poseStack, MultiBufferSource buffer) {
        drawTextAtZ(text, x, y, TEXT_Z, col, poseStack, buffer);
    }

    // Draw the text at z
    private void drawTextAtZ(String text, int x, int y, float z, int col,
                             PoseStack poseStack, MultiBufferSource buffer) {
        if (text == null || text.isBlank()) {
            return;
        }
        Matrix4f matrix = new Matrix4f(poseStack.last().pose()).translate(0.0F, 0.0F, z);
        font.drawInBatch(text, x, y, col, false, matrix, buffer,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }

    // Fill the ACC display
    private static void fill(float left, float top, float right, float bottom, int col,
                             PoseStack poseStack, MultiBufferSource buffer) {
        fillAtZ(left, top, right, bottom, CONTENT_Z, col, poseStack, buffer);
    }

    // Fill the z
    private static void fillAtZ(float left, float top, float right, float bottom, float z,
                                int col, PoseStack poseStack, MultiBufferSource buffer) {
        if (right <= left || bottom <= top) {
            return;
        }
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer vertices = buffer.getBuffer(RenderType.text(WHITE_TEXTURE));
        vertices.addVertex(matrix, left, top, z).setColor(col)
                .setUv(0.5F, 0.5F).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, left, bottom, z).setColor(col)
                .setUv(0.5F, 0.5F).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, right, bottom, z).setColor(col)
                .setUv(0.5F, 0.5F).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, right, top, z).setColor(col)
                .setUv(0.5F, 0.5F).setLight(LightTexture.FULL_BRIGHT);
    }

    // Handle the textured quad
    private static void texturedQuad(
            ResourceLocation texture, float left, float top, float right, float bottom,
            float z, PoseStack poseStack, MultiBufferSource buffer
    ) {
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer vertices = buffer.getBuffer(RenderType.text(texture));
        vertices.addVertex(matrix, left, top, z).setColor(0xFFFFFFFF)
                .setUv(0.0F, 0.0F).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, left, bottom, z).setColor(0xFFFFFFFF)
                .setUv(0.0F, 1.0F).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, right, bottom, z).setColor(0xFFFFFFFF)
                .setUv(1.0F, 1.0F).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, right, top, z).setColor(0xFFFFFFFF)
                .setUv(1.0F, 0.0F).setLight(LightTexture.FULL_BRIGHT);
    }

    // Build one display line
    private static void line(float x0, float y0, float x1, float y1, float thickness,
                             int col, PoseStack poseStack, MultiBufferSource buffer) {
        lineAtZ(x0, y0, x1, y1, thickness, LINE_Z, col, poseStack, buffer);
    }

    // Handle the line at z
    private static void lineAtZ(float x0, float y0, float x1, float y1, float thickness,
                                float z, int col,
                                PoseStack poseStack, MultiBufferSource buffer) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.001F) {
            return;
        }
        float ox = -dy / length * thickness * 0.5F;
        float oy = dx / length * thickness * 0.5F;
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer vertices = buffer.getBuffer(RenderType.text(WHITE_TEXTURE));
        vertices.addVertex(matrix, x0 + ox, y0 + oy, z).setColor(col)
                .setUv(0.5F, 0.5F).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, x0 - ox, y0 - oy, z).setColor(col)
                .setUv(0.5F, 0.5F).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, x1 - ox, y1 - oy, z).setColor(col)
                .setUv(0.5F, 0.5F).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, x1 + ox, y1 + oy, z).setColor(col)
                .setUv(0.5F, 0.5F).setLight(LightTexture.FULL_BRIGHT);
    }

    // Get the widget color
    private static int widgetColor(CompoundTag elm) {
        return elm.contains("Color", Tag.TAG_INT) ? elm.getInt("Color") : 0xFFFFFFFF;
    }

    // Trim the ACC display
    private static String trim(String text, int maximum) {
        if (text == null) return "";
        return text.length() <= maximum ? text
                : text.substring(0, Math.max(0, maximum - 3)) + "...";
    }

    // Store the pixel point
    private record PixelPoint(int x, int y) {
    }

    // Dispatch only the controller that draws the connected surface
    @Override
    public boolean shouldRender(AccDisplayBlockEntity blockEntity, net.minecraft.world.phys.Vec3 camera){
        return (blockEntity.isNetworkRoot() || blockEntity.getBlockState().getRenderShape() == net.minecraft.world.level.block.RenderShape.ENTITYBLOCK_ANIMATED)
                && BlockEntityRenderer.super.shouldRender(blockEntity, camera);
    }

    // Check if this should render off screen
    @Override
    public boolean shouldRenderOffScreen(AccDisplayBlockEntity blockEntity) {
        return false;
    }

    // Get the view distance
    @Override
    public int getViewDistance() {
        return 256;
    }

    // Get the render bounding box
    @Override
    public AABB getRenderBoundingBox(AccDisplayBlockEntity blockEntity) {
        if(!blockEntity.isNetworkRoot()) return new AABB(blockEntity.getBlockPos());
        var cached = retained.computeIfAbsent(blockEntity, ignored -> new RetainedDisplay());
        var frame = blockEntity.displayFrame();
        var state = blockEntity.getBlockState();
        long tick = blockEntity.getLevel() == null ? 0 : blockEntity.getLevel().getGameTime();
        int width = blockEntity.networkWidth(), height = blockEntity.networkHeight();
        if(cached.bounds == null || cached.boundsFrame != frame || cached.boundsState != state || cached.boundsTick != tick
                || cached.boundsWidth != width || cached.boundsHeight != height){
            cached.bounds = computeRenderBounds(blockEntity);
            cached.boundsFrame = frame; cached.boundsState = state; cached.boundsTick = tick;
            cached.boundsWidth = width; cached.boundsHeight = height;
        }
        return cached.bounds;
    }

    private AABB computeRenderBounds(AccDisplayBlockEntity blockEntity){
        net.minecraft.core.BlockPos start = blockEntity.getBlockPos();
        net.minecraft.core.BlockPos end = start
                .below(Math.max(0, blockEntity.networkHeight() - 1))
                .relative(blockEntity.screenRight(), Math.max(0, blockEntity.networkWidth() - 1));
        return new AABB(
                Math.min(start.getX(), end.getX()),
                Math.min(start.getY(), end.getY()),
                Math.min(start.getZ(), end.getZ()),
                Math.max(start.getX(), end.getX()) + 1.0D,
                Math.max(start.getY(), end.getY()) + 1.0D,
                Math.max(start.getZ(), end.getZ()) + 1.0D).inflate(hologramRenderMargin(blockEntity));
    }

    // Get the hologram render margin
    private static double hologramRenderMargin(AccDisplayBlockEntity blockEntity) {
        double extent = 0.25D;
        for (AdvancedGraphDocument.Node node : blockEntity.widgetNodes()) {
            if (!"acc_hologram_widget".equals(node.type())
                    || !blockEntity.value(node.id(), "visible").asBoolean()
                    || !blockEntity.targetsThisDisplay(node)) {
                continue;
            }
            var canvas = AccDisplayWidgetGeometry.layout(blockEntity, node,
                    blockEntity.surfacePixelWidth(), blockEntity.surfacePixelHeight());
            extent = Math.max(extent, Math.min(256, (Math.abs(canvas.x()) + Math.abs(canvas.y())
                    + Math.abs(canvas.z()) + Math.hypot(canvas.width(), canvas.height()))
                    / com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.PIXELS_PER_BLOCK + 1));
            ListTag elements = node.data().getList("WidgetElements", Tag.TAG_COMPOUND);
            for (int idx = 0; idx < elements.size(); idx++) {
                CompoundTag elm = AdvancedHudElementBinding.resolvedCopy(
                        elements.getCompound(idx), port -> blockEntity.value(node.id(), port));
                if (elm.contains("Visible", Tag.TAG_BYTE) && !elm.getBoolean("Visible")) {
                    continue;
                }
                var element = WidgetElementLayout.resolve(elm, canvas.canvasWidth(), canvas.canvasHeight(), false);
                for(int x : new int[]{0, element.bounds().width()}) for(int y : new int[]{0, element.bounds().height()}){
                    var authored = element.project(x, y);
                    var projected = canvas.project(authored.x(), authored.y());
                    extent = Math.max(extent, Math.min(256, (Math.hypot(projected.x(), projected.y())
                            + Math.abs(canvas.z())) / com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.PIXELS_PER_BLOCK + 1));
                }
            }
        }
        return extent;
    }
}
