package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlock;
import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.ControllerEmbeddedMount;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.resources.ResourceLocation;
import com.rieno.gadgetsandgizmos.lib.client.render.ModelParts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.RenderTypeHelper;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// Draw embedded controller bodies and live initialization status
public class AnalogueContraptionControllerRenderer implements BlockEntityRenderer<AnalogueContraptionControllerBlockEntity> {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final Quaternionf[][] FACING_ROTATIONS = createFacingRotations();
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Tracked embedded render caches
    private final Map<AnalogueContraptionControllerBlockEntity, EmbeddedRenderCache> embeddedRenderCaches =
            Collections.synchronizedMap(new WeakHashMap<>());

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the analogue contraption controller
    public AnalogueContraptionControllerRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Draw the analogue contraption controller
    @Override
    public void render(AnalogueContraptionControllerBlockEntity be, float partialTicks, PoseStack ms,
                              MultiBufferSource bufferSource, int light, int overlay) {
        if(!be.hasLevel() || be.isRemoved()) return;
        BlockState state = be.getBlockState();
        if(be instanceof AdvancedContraptionControllerBlockEntity advanced) AdvancedControllerHolograms.render(advanced, ms, bufferSource);
        if (be instanceof AdvancedContraptionControllerBlockEntity advanced
                && advanced.displaysShipInitializationProgressFor(Minecraft.getInstance().player)) {
            renderShipInitProgress(advanced, ms, bufferSource);
        }
        renderEmbeddedBlock(be, ms, bufferSource, light, overlay);

        ms.pushPose();
        try{
            applyFacing(ms, state);
            ControllerCassetteRenderer.render(be, ms, bufferSource, light, overlay);
        }finally{ ms.popPose(); }

        if(!state.getValue(AnalogueContraptionControllerBlock.EMBEDDED_SLAB)) return;
        ms.pushPose();
        applyFacing(ms, state);
        try{
            ResourceLocation body = state.getBlock() instanceof com.rieno.gadgetsandgizmos.content.CreativeAdvancedContraptionControllerBlock
                    ? ControllerModelParts.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER_BODY
                    : be instanceof AdvancedContraptionControllerBlockEntity
                    ? ControllerModelParts.ADVANCED_CONTRAPTION_CONTROLLER_BODY
                    : ControllerModelParts.ANALOGUE_CONTRAPTION_CONTROLLER_BODY;
            boolean alternate = be instanceof AdvancedContraptionControllerBlockEntity
                    && !(state.getBlock() instanceof com.rieno.gadgetsandgizmos.content.CreativeAdvancedContraptionControllerBlock)
                    && AdvancedControllerModelClient.enabled();
            ModelParts.render(alternate ? ControllerModelParts.ADVANCED_CONTRAPTION_CONTROLLER_NEW_BODY : body,
                    state, ms, bufferSource.getBuffer(RenderType.cutoutMipped()), light, overlay);
            if(alternate) ModelParts.render(ControllerModelParts.ADVANCED_CONTRAPTION_CONTROLLER_TRANSLUCENT_LID,
                    state, ms, bufferSource.getBuffer(RenderType.translucent()), light, overlay);
        }finally{
            ms.popPose();
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Draw the ship init progress
    private void renderShipInitProgress(
            AdvancedContraptionControllerBlockEntity blockEntity,
            PoseStack poseStack,
            MultiBufferSource buffer
    ) {
        double offsetX = 0.5D;
        double offsetY = 2.5D;
        double offsetZ = 0.5D;
        SubLevel subLevel = Sable.HELPER.getContaining(blockEntity);
        if (subLevel != null && subLevel.getPlot().getBoundingBox() != null) {
            var bounds = subLevel.getPlot().getBoundingBox();
            offsetX = (bounds.minX() + bounds.maxX() + 1.0D) * 0.5D
                    - blockEntity.getBlockPos().getX();
            offsetY = bounds.maxY() + 2.0D - blockEntity.getBlockPos().getY();
            offsetZ = (bounds.minZ() + bounds.maxZ() + 1.0D) * 0.5D
                    - blockEntity.getBlockPos().getZ();
        }

        poseStack.pushPose();
        poseStack.translate(offsetX, offsetY, offsetZ);
        Quaternionf parentRotation = new Matrix3f(poseStack.last().pose())
                .getNormalizedRotation(new Quaternionf());
        poseStack.mulPose(parentRotation.invert());
        poseStack.mulPose(Minecraft.getInstance()
                .getEntityRenderDispatcher().cameraOrientation());
        poseStack.scale(-0.025F, -0.025F, 0.025F);

        Font font = Minecraft.getInstance().font;
        int percent = Mth.clamp(blockEntity.getShipInitializationProgressPercent(), 0, 100);
        int filled = Mth.clamp((percent + 2) / 5, 0, 20);
        String heading = "Initializing ship controls: " + percent + "%";
        String progressBar = "[" + "=".repeat(filled) + "-".repeat(20 - filled) + "]";
        String status = blockEntity.getShipInitializationProgressStatus();
        if (status == null) {
            status = "";
        } else if (status.length() > 64) {
            status = status.substring(0, 64);
        }
        drawCenteredWorldText(font, heading, -12.0F, 0xFFFFAA00, poseStack, buffer);
        drawCenteredWorldText(font, progressBar, 0.0F, 0xFF67E86B, poseStack, buffer);
        if (!status.isBlank()) {
            drawCenteredWorldText(font, status, 12.0F, 0xFFFFFFFF, poseStack, buffer);
        }
        poseStack.popPose();
    }

    // Draw the centered world text
    private static void drawCenteredWorldText(
            Font font,
            String text,
            float y,
            int col,
            PoseStack poseStack,
            MultiBufferSource buffer
    ) {
        float x = -font.width(text) * 0.5F;
        Matrix4f pose = poseStack.last().pose();
        font.drawInBatch(text, x, y, col, false, pose, buffer,
                Font.DisplayMode.SEE_THROUGH, 0x80000000, LightTexture.FULL_BRIGHT);
        font.drawInBatch(text, x, y, col, false, pose, buffer,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }

    // Check if this should render off screen
    @Override
    public boolean shouldRenderOffScreen(AnalogueContraptionControllerBlockEntity blockEntity) {
        return blockEntity instanceof AdvancedContraptionControllerBlockEntity advanced
                && (advanced.displaysShipInitializationProgressFor(Minecraft.getInstance().player)
                || AdvancedControllerHolograms.hasWidgets(advanced));
    }

    // Get the view distance
    @Override
    public int getViewDistance() {
        return 256;
    }

    // Draw the embedded block
    private void renderEmbeddedBlock(AnalogueContraptionControllerBlockEntity be, PoseStack ms,
                                     MultiBufferSource bufferSource, int light, int overlay) {
        BlockState embeddedState = be.getEmbeddedBlockState();
        if (embeddedState == null) {
            embeddedRenderCaches.remove(be);
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        BakedModel model = minecraft.getBlockRenderer().getBlockModel(embeddedState);
        BlockEntity preview = be.getEmbeddedBlockEntityPreview();
        if(preview instanceof com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.Tickable){
            com.rieno.gadgetsandgizmos.lib.client.render.EmbeddedBlockRenderer.render(be, 0, ms, bufferSource, light, overlay);
            return;
        }
        com.rieno.gadgetsandgizmos.lib.client.render.BlockEntityModelLayerRenderer.renderItems(preview, ms, bufferSource, light, overlay);
        if (EmbeddedCopycatsKineticRenderer.render(
                preview, embeddedState, ms, bufferSource, light, overlay)) {
            embeddedRenderCaches.remove(be);
            return;
        }
        int surroundingsHash = surroundingsHash(be);
        EmbeddedRenderCache cache = embeddedRenderCaches.get(be);
        if (cache == null || !cache.matches(embeddedState, preview, model, surroundingsHash)) {
            cache = buildEmbeddedRenderCache(be, embeddedState, preview, model, surroundingsHash);
            if (cache != null) {
                embeddedRenderCaches.put(be, cache);
            }
        }

        if (cache == null) {
            minecraft.getBlockRenderer().renderSingleBlock(
                    embeddedState, ms, bufferSource, light, overlay, embeddedModelData(be, embeddedState), null);
            return;
        }

        PoseStack.Pose pose = ms.last();
        for (EmbeddedRenderLayer layer : cache.layers()) {
            VertexConsumer consumer = bufferSource.getBuffer(layer.renderType());
            for (BakedQuad quad : layer.quads()) {
                float red = quad.isTinted() ? cache.red() : 1.0F;
                float green = quad.isTinted() ? cache.green() : 1.0F;
                float blue = quad.isTinted() ? cache.blue() : 1.0F;
                consumer.putBulkData(pose, quad, red, green, blue, 1.0F, light, overlay);
            }
        }
    }

    // Build the embedded render cache
    private EmbeddedRenderCache buildEmbeddedRenderCache(AnalogueContraptionControllerBlockEntity be,
                                                          BlockState embeddedState, BlockEntity preview,
                                                          BakedModel model, int surroundingsHash) {
        if (embeddedState.getRenderShape() != RenderShape.MODEL) {
            return null;
        }
        try {
            Minecraft minecraft = Minecraft.getInstance();
            ModelData modelData = embeddedModelData(be, embeddedState);
            RandomSource random = RandomSource.create(42L);
            List<EmbeddedRenderLayer> layers = new ArrayList<>();
            for (RenderType blockRenderType : model.getRenderTypes(embeddedState, random, modelData)) {
                List<BakedQuad> quads = new ArrayList<>();
                for (Direction dir : Direction.values()) {
                    random.setSeed(42L);
                    quads.addAll(model.getQuads(embeddedState, dir, random, modelData, blockRenderType));
                }
                random.setSeed(42L);
                quads.addAll(model.getQuads(embeddedState, null, random, modelData, blockRenderType));
                if (!quads.isEmpty()) {
                    layers.add(new EmbeddedRenderLayer(
                            RenderTypeHelper.getEntityRenderType(blockRenderType, false),
                            List.copyOf(quads)));
                }
            }

            int col = minecraft.getBlockColors().getColor(embeddedState, null, null, 0);
            float red = Mth.clamp((col >> 16 & 0xFF) / 255.0F, 0.0F, 1.0F);
            float green = Mth.clamp((col >> 8 & 0xFF) / 255.0F, 0.0F, 1.0F);
            float blue = Mth.clamp((col & 0xFF) / 255.0F, 0.0F, 1.0F);
            return new EmbeddedRenderCache(
                    embeddedState,
                    preview,
                    model,
                    surroundingsHash,
                    red,
                    green,
                    blue,
                    List.copyOf(layers));
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    // Get the surroundings hash
    private static int surroundingsHash(AnalogueContraptionControllerBlockEntity be) {
        Level level = be.getLevel();
        if (level == null) {
            return 0;
        }
        BlockPos pos = be.getBlockPos();
        int hash = 1;
        for (Direction dir : Direction.values()) {
            hash = 31 * hash + level.getBlockState(pos.relative(dir)).hashCode();
        }
        return hash;
    }

    // Get the embedded model data
    private ModelData embeddedModelData(AnalogueContraptionControllerBlockEntity be, BlockState embeddedState) {
        Level level = be.getLevel();
        BlockEntity embeddedBlockEntity = be.getEmbeddedBlockEntityPreview();
        if (level != null && embeddedBlockEntity != null) {
            try {
                BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(embeddedState);
                BlockAndTintGetter renderLevel = new EmbeddedBlockRenderView(
                        level,
                        be.getBlockPos(),
                        embeddedState,
                        embeddedBlockEntity);
                return model.getModelData(
                        renderLevel,
                        be.getBlockPos(),
                        embeddedState,
                        embeddedBlockEntity.getModelData());
            } catch (RuntimeException ignored) {
            }
        }
        BlockState material = be.getEmbeddedSlabMaterial();
        return material == null || !net.neoforged.fml.ModList.get().isLoaded("create")
                ? ModelData.EMPTY
                : com.rieno.gadgetsandgizmos.lib.client.create.CopycatModelData.material(material);
    }

    // Store the embedded block render view
    private record EmbeddedBlockRenderView(Level delegate, BlockPos embeddedPos, BlockState embeddedState,
                                           BlockEntity embeddedBlockEntity) implements BlockAndTintGetter {
        // Get the block entity
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return embeddedPos.equals(pos) ? embeddedBlockEntity : delegate.getBlockEntity(pos);
        }

        // Get the block state
        @Override
        public BlockState getBlockState(BlockPos pos) {
            return embeddedPos.equals(pos) ? embeddedState : delegate.getBlockState(pos);
        }

        // Get the fluid state
        @Override
        public FluidState getFluidState(BlockPos pos) {
            return embeddedPos.equals(pos) ? embeddedState.getFluidState() : delegate.getFluidState(pos);
        }

        // Get the shade
        @Override
        public float getShade(Direction dir, boolean shade) {
            return delegate.getShade(dir, shade);
        }

        // Get the light engine
        @Override
        public LevelLightEngine getLightEngine() {
            return delegate.getLightEngine();
        }

        // Get the block tint
        @Override
        public int getBlockTint(BlockPos pos, ColorResolver colorResolver) {
            return delegate.getBlockTint(pos, colorResolver);
        }

        // Get the height
        @Override
        public int getHeight() {
            return delegate.getHeight();
        }

        // Get the min build height
        @Override
        public int getMinBuildHeight() {
            return delegate.getMinBuildHeight();
        }
    }

    // Store the embedded render layer
    private record EmbeddedRenderLayer(RenderType renderType, List<BakedQuad> quads) {
    }

    // Store the embedded render cache
    private record EmbeddedRenderCache(BlockState state, BlockEntity preview, BakedModel model,
                                       int surroundingsHash, float red, float green, float blue,
                                       List<EmbeddedRenderLayer> layers) {
        // Check if this matches the value
        private boolean matches(BlockState state, BlockEntity preview, BakedModel model, int surroundingsHash) {
            return this.state == state
                    && this.preview == preview
                    && this.model == model
                    && this.surroundingsHash == surroundingsHash;
        }
    }

    // Apply the facing
    private static void applyFacing(PoseStack ms, BlockState state) {
        Direction facing = state.getValue(AnalogueContraptionControllerBlock.FACING);
        Direction zAxis = facing.getAxis().isVertical()
                ? state.getValue(AnalogueContraptionControllerBlock.HORIZONTAL_FACING)
                : Direction.UP;
        ms.translate(0.5D, 0.5D, 0.5D);
        ms.mulPose(FACING_ROTATIONS[facing.ordinal()][zAxis.ordinal()]);
        ms.translate(-0.5D, -0.5D, -0.5D);
        if (state.hasProperty(AnalogueContraptionControllerBlock.EMBEDDED_SLAB)
                && state.getValue(AnalogueContraptionControllerBlock.EMBEDDED_SLAB)) {
            ms.translate(0.0D,
                    state.getValue(AnalogueContraptionControllerBlock.MOUNT_OFFSET)
                            / (double) ControllerEmbeddedMount.PIXELS_PER_BLOCK,
                    0.0D);
        }
    }

    // Create the facing rotations
    private static Quaternionf[][] createFacingRotations() {
        Direction[] directions = Direction.values();
        Quaternionf[][] rotations = new Quaternionf[directions.length][directions.length];
        for (Direction facing : directions) {
            for (Direction zAxis : directions) {
                rotations[facing.ordinal()][zAxis.ordinal()] = facing.getAxis() == zAxis.getAxis()
                        ? new Quaternionf()
                        : rotationFromBasis(cross(facing, zAxis), facing, zAxis);
            }
        }
        return rotations;
    }

    // Get the rotation from basis
    private static Quaternionf rotationFromBasis(Direction xAxis, Direction yAxis, Direction zAxis) {
        return new Matrix3f()
                .m00(xAxis.getStepX()).m01(xAxis.getStepY()).m02(xAxis.getStepZ())
                .m10(yAxis.getStepX()).m11(yAxis.getStepY()).m12(yAxis.getStepZ())
                .m20(zAxis.getStepX()).m21(zAxis.getStepY()).m22(zAxis.getStepZ())
                .getNormalizedRotation(new Quaternionf());
    }

    // Get the cross
    private static Direction cross(Direction first, Direction second) {
        int x = first.getStepY() * second.getStepZ() - first.getStepZ() * second.getStepY();
        int y = first.getStepZ() * second.getStepX() - first.getStepX() * second.getStepZ();
        int z = first.getStepX() * second.getStepY() - first.getStepY() * second.getStepX();
        for (Direction dir : Direction.values()) {
            if (dir.getStepX() == x && dir.getStepY() == y && dir.getStepZ() == z) {
                return dir;
            }
        }
        return Direction.EAST;
    }

}
