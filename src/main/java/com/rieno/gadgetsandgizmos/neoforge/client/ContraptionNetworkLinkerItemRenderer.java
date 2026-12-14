package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.rieno.gadgetsandgizmos.lib.client.render.RenderVisibilityGate;
import com.rieno.gadgetsandgizmos.lib.client.view.ViewSceneRenderer;
import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// Draw the Contraption Network Linker item
public class ContraptionNetworkLinkerItemRenderer extends net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final int COUNT_TEXT_COLOR = 0xFFFFFFFF;
    private static final int INPUT_MODE_TEXT_COLOR = 0xFF3373F2;
    private static final int OUTPUT_MODE_TEXT_COLOR = 0xFFF23D47;
    private static final int WORKER_MODE_TEXT_COLOR = 0xFF33E652;
    private static final int TABLE_BLOCK_ROWS = 5;
    private static final int TABLE_LINE_COUNT = TABLE_BLOCK_ROWS + 3;
    private static final float MODE_TABLE_GAP_LINES = 1.0f;

    private static final ContraptionNetworkLinkerData.LinkMode[] TABLE_MODES = {
            ContraptionNetworkLinkerData.LinkMode.OUTPUT,
            ContraptionNetworkLinkerData.LinkMode.INPUT,
            ContraptionNetworkLinkerData.LinkMode.SCM
    };

    private static final float SCREEN_LEFT = 5.6f / 16.0f - 0.5f;
    private static final float SCREEN_RIGHT = 10.4f / 16.0f - 0.5f;
    private static final float SCREEN_TOP = 3.6f / 16.0f - 0.5f;
    private static final float SCREEN_BOTTOM = 7.4f / 16.0f - 0.5f;
    private static final float SCREEN_TEXT_Y = 7.08f / 16.0f - 0.5f;
    private static final float SCREEN_TEXT_WIDTH_PAD = 0.9f;
    private static final float SCREEN_TEXT_HEIGHT_PAD = 0.86f;
    private static final AABB SCREEN_BOUNDS = new AABB(SCREEN_LEFT, SCREEN_TEXT_Y - .002F, SCREEN_TOP,
            SCREEN_RIGHT, SCREEN_TEXT_Y + .002F, SCREEN_BOTTOM);
    private final RenderVisibilityGate<ItemStack> visibility = new RenderVisibilityGate<>();

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Draw the contraption network linker item
    public ContraptionNetworkLinkerItemRenderer(){
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int light, int overlay){
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        var model = com.rieno.gadgetsandgizmos.lib.client.render.CustomItemModels.original(id);
        com.rieno.gadgetsandgizmos.lib.client.render.ModelParts.renderInventoryFoil(model, stack, ctx, poseStack,
                buffer, light, overlay);
        boolean modern = stack.getItem() instanceof com.rieno.gadgetsandgizmos.content.NetworkLinkerItem;
        var screen = modern ? com.rieno.gadgetsandgizmos.lib.client.model.ModelGeometry.surface(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("createthrusters", "item/linker"),
                "Screen", net.minecraft.core.Direction.UP, .001D) : null;
        if(modern) renderCassette(stack, poseStack, buffer, light, overlay);
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        try{
        if(ctx != ItemDisplayContext.GUI && net.neoforged.fml.ModList.get().isLoaded("sable") && !ViewSceneRenderer.isCapturing()
                && !visibility.shouldRender(stack, ctx, poseStack, buffer,
                        screen == null ? SCREEN_BOUNDS : screen.bounds(.002D).move(-.5D, -.5D, -.5D))) return;
        List<ContraptionNetworkLinkerData.LinkedTarget> targets = ContraptionNetworkLinkerData.readClientTargets(stack);
        int linkedBlocks = linkedBlockCount(targets);

        poseStack.pushPose();
        renderScannerDisplay(targets, linkedBlocks, ContraptionNetworkLinkerData.getClientEditMode(stack),
                poseStack, buffer, screen);
        poseStack.popPose();
        }finally{ poseStack.popPose(); }
    }

    private static void renderCassette(ItemStack carrier, PoseStack poses, MultiBufferSource buffers, int light, int overlay){
        ItemStack cassette = com.rieno.gadgetsandgizmos.lib.item.ItemStorageData.resolve(carrier);
        if(cassette.isEmpty()) return;
        var slot = com.rieno.gadgetsandgizmos.lib.client.model.ModelGeometry.surface(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("createthrusters", "item/linker"),
                "linker_slot", net.minecraft.core.Direction.EAST, 0);
        com.rieno.gadgetsandgizmos.lib.client.render.InsertedItemRenderer.render(cassette,
                com.rieno.gadgetsandgizmos.content.CassetteSlots.MODEL, slot, net.minecraft.core.Direction.SOUTH,
                com.rieno.gadgetsandgizmos.content.CassetteSlots.INSERTION, poses, buffers, light, overlay);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the linked block count
    public static int linkedBlockCount(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }

        return linkedBlockCount(ContraptionNetworkLinkerData.readClientTargets(stack));
    }

    // Draw the scanner target table
    private static void renderScannerDisplay(List<ContraptionNetworkLinkerData.LinkedTarget> targets, int linkedBlocks,
                                             ContraptionNetworkLinkerData.LinkMode activeMode, PoseStack poseStack,
                                             MultiBufferSource buffer, com.rieno.gadgetsandgizmos.lib.geometry.PlanarSurface screen) {
        Font font = Minecraft.getInstance().font;
        List<ContraptionNetworkLinkerData.LinkMode> modes = java.util.Arrays.stream(TABLE_MODES)
                .filter(ContraptionNetworkLinkerData.LinkMode::isAvailable).toList();
        List<List<String>> targetColumns = targetColumns(targets, modes);
        List<String> headers = tableHeaders(modes);
        String activeModeText = Component.translatable("item.createthrusters.contraption_network_linker.mode",
                Component.translatable(activeMode.translationKey())).getString();
        float maxWidth = (screen == null ? SCREEN_RIGHT - SCREEN_LEFT : (float)screen.topLeft().distanceTo(screen.topRight())) * SCREEN_TEXT_WIDTH_PAD;
        float maxHeight = (screen == null ? SCREEN_BOTTOM - SCREEN_TOP : (float)screen.topLeft().distanceTo(screen.bottomLeft())) * SCREEN_TEXT_HEIGHT_PAD;
        float columnWidth = maxWidth / modes.size();
        float scale = Math.min(columnWidth / widestHeaderWidth(font, headers),
                Math.min(maxWidth / Math.max(1, font.width(activeModeText)),
                        maxHeight / (font.lineHeight * (TABLE_LINE_COUNT + MODE_TABLE_GAP_LINES))));
        int maximumColumnWidth = Math.max(1, (int) (columnWidth / scale));
        float topLine = -font.lineHeight * (TABLE_LINE_COUNT + MODE_TABLE_GAP_LINES) * 0.5f;
        float tableTopLine = topLine + font.lineHeight * (MODE_TABLE_GAP_LINES + 1.0f);

        poseStack.pushPose();
        if(screen == null){
            poseStack.translate((SCREEN_LEFT + SCREEN_RIGHT) * 0.5f, SCREEN_TEXT_Y, (SCREEN_TOP + SCREEN_BOTTOM) * 0.5f);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
        }else{
            poseStack.translate(-.5D, -.5D, -.5D);
            poseStack.mulPose(screen.centeredPose());
        }
        poseStack.scale(scale, scale, scale);

        Matrix4f pose = poseStack.last().pose();
        drawCenteredScreenText(font, activeModeText, 0.0f, topLine, modeTextColor(activeMode), pose, buffer);
        for (int columnIndex = 0; columnIndex < modes.size(); columnIndex++) {
            float x = (-maxWidth * 0.5f + columnWidth * (columnIndex + 0.5f)) / scale;
            ContraptionNetworkLinkerData.LinkMode mode = modes.get(columnIndex);
            drawCenteredScreenText(font, headers.get(columnIndex), x, tableTopLine,
                    modeTextColor(mode), pose, buffer);
            List<String> labels = targetColumns.get(columnIndex);
            for (int rowIndex = 0; rowIndex < Math.min(TABLE_BLOCK_ROWS, labels.size()); rowIndex++) {
                String label = truncateScreenText(font, labels.get(rowIndex), maximumColumnWidth);
                drawCenteredScreenText(font, label, x, tableTopLine + font.lineHeight * (rowIndex + 1),
                        COUNT_TEXT_COLOR, pose, buffer);
            }
        }
        drawCenteredScreenText(font, linkedBlocks + " BLOCKS", 0.0f,
                tableTopLine + font.lineHeight * (TABLE_BLOCK_ROWS + 1), COUNT_TEXT_COLOR, pose, buffer);
        poseStack.popPose();
    }

    // Get the target labels for each table column
    private static List<List<String>> targetColumns(List<ContraptionNetworkLinkerData.LinkedTarget> targets,
            List<ContraptionNetworkLinkerData.LinkMode> modes) {
        List<List<String>> columns = new ArrayList<>();
        for (ContraptionNetworkLinkerData.LinkMode mode : modes) {
            Set<String> seenBlocks = new LinkedHashSet<>();
            List<String> labels = new ArrayList<>();
            for (ContraptionNetworkLinkerData.LinkedTarget target : targets) {
                if (target.mode() != mode || !seenBlocks.add(linkedBlockKey(target))) {
                    continue;
                }
                labels.add(targetLabel(target));
            }
            labels.sort(String.CASE_INSENSITIVE_ORDER);
            columns.add(labels);
        }
        return columns;
    }

    // Get the table headers
    private static List<String> tableHeaders(List<ContraptionNetworkLinkerData.LinkMode> modes) {
        List<String> headers = new ArrayList<>();
        for (ContraptionNetworkLinkerData.LinkMode mode : modes) {
            headers.add(Component.translatable(mode.translationKey()).getString());
        }
        return headers;
    }

    // Get the widest table header
    private static int widestHeaderWidth(Font font, List<String> headers) {
        int width = 1;
        for (String header : headers) {
            width = Math.max(width, font.width(header));
        }
        return width;
    }

    // Get the display label for a target
    private static String targetLabel(ContraptionNetworkLinkerData.LinkedTarget target) {
        if (target.label() != null && !target.label().isBlank()) {
            return target.label();
        }
        String blockId = target.blockId();
        int separator = blockId.indexOf(':');
        return separator >= 0 ? blockId.substring(separator + 1) : blockId;
    }

    // Get the block key for a target
    private static String linkedBlockKey(ContraptionNetworkLinkerData.LinkedTarget target) {
        String subLevel = target.subLevelId() == null ? "world" : target.subLevelId().toString();
        return subLevel + ":" + target.blockPos().asLong();
    }

    // Get the full linked block count
    private static int linkedBlockCount(List<ContraptionNetworkLinkerData.LinkedTarget> targets) {
        Set<String> linkedBlocks = new LinkedHashSet<>();
        for (ContraptionNetworkLinkerData.LinkedTarget target : targets) {
            linkedBlocks.add(linkedBlockKey(target));
        }
        return linkedBlocks.size();
    }

    // Get the screen color for the current link mode
    private static int modeTextColor(ContraptionNetworkLinkerData.LinkMode mode) {
        return switch (mode) {
            case INPUT -> INPUT_MODE_TEXT_COLOR;
            case OUTPUT -> OUTPUT_MODE_TEXT_COLOR;
            case SCM -> WORKER_MODE_TEXT_COLOR;
        };
    }

    // Draw screen text with world depth so blocks occlude the item display
    private static void drawCenteredScreenText(Font font, String text, float x, float y, int color, Matrix4f pose,
                                               MultiBufferSource buffer) {
        float left = x - font.width(text) / 2.0f;
        font.drawInBatch(text, left, y, color, false, pose, buffer,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }

    // Truncate text to fit a table column
    private static String truncateScreenText(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        String ellipsis = "…";
        String prefix = font.plainSubstrByWidth(text, Math.max(0, width - font.width(ellipsis)));
        return prefix.isEmpty() ? ellipsis : prefix + ellipsis;
    }
}
