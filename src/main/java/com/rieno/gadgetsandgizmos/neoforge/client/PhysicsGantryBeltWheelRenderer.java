package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.PhysicsGantryBeltWheelBlockEntity;
import com.rieno.gadgetsandgizmos.lib.client.render.LoopBeltMesh;
import com.rieno.gadgetsandgizmos.lib.client.render.BlockLightSampler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.foundation.render.RenderTypes;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.WeakHashMap;

// Draw the Physics Gantry Belt Wheel
public class PhysicsGantryBeltWheelRenderer extends KineticBlockEntityRenderer<PhysicsGantryBeltWheelBlockEntity> {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private final Map<PhysicsGantryBeltWheelBlockEntity, Map<PhysicsGantryBeltWheelBlockEntity, LoopBeltMesh>> meshes = new WeakHashMap<>();
    private final BlockLightSampler lights = new BlockLightSampler();
    private static final float BELT_LOOP_RADIUS = 0.28f;
    private static final float BELT_HALF_WIDTH_NEAR = 0.125f;
    private static final float BELT_HALF_WIDTH_FAR = 0.09375f;
    private static final ResourceLocation BELT_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "create", "textures/block/belt.png");

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the physics gantry belt wheel
    public PhysicsGantryBeltWheelRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the rotated model
    @Override
    protected SuperByteBuffer getRotatedModel(PhysicsGantryBeltWheelBlockEntity be, BlockState state) {
        Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);

        return CachedBuffers.partialFacingVertical((PartialModel) AllPartialModels.SHAFTLESS_COGWHEEL, state,
            Direction.fromAxisAndDirection(axis, AxisDirection.POSITIVE));
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Draw the physics gantry belt wheel
    @Override
    protected void renderSafe(PhysicsGantryBeltWheelBlockEntity be, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer, int light, int overlay) {
        boolean flywheelActive = dev.engine_room.flywheel.api.visualization.VisualizationManager.supportsVisualization(be.getLevel());
        if (!flywheelActive) {

            BlockState renderedState = getRenderedBlockState(be);
            CTFlywheelVisuals.renderRotatingBufferWhite(be, getRotatedModel(be, renderedState), ms,
                    buffer.getBuffer(getRenderType(be, renderedState)), light);
        }

        BlockState state = be.getBlockState();
        Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);

        if (!flywheelActive) {
            float angle = getAngleForBE(be, be.getBlockPos(), axis) / 180.0f * (float) Math.PI;
            for (Direction shaftFacing : net.createmod.catnip.data.Iterate.directionsInAxis(axis)) {
                SuperByteBuffer shaft = CachedBuffers.partialFacing((PartialModel) AllPartialModels.SHAFT_HALF, state, shaftFacing);
                CTFlywheelVisuals.kineticRotationTransformWhite(shaft, be, axis, angle, light)
                    .renderInto(ms, buffer.getBuffer(RenderType.solid()));
            }
        }

        var linkedWheels = be.getRenderableLinkedWheels();
        var cached = meshes.get(be);
        if(cached != null) cached.keySet().removeIf(linked -> !linkedWheels.contains(linked));
        for (PhysicsGantryBeltWheelBlockEntity linkedWheel : linkedWheels) {
            Vec3 startWorld = be.getWorldAnchorPosition();
            Vec3 endWorld = linkedWheel.getWorldAnchorPosition();
            if (startWorld.distanceTo(endWorld) < 0.01D) continue;

            Vec3 origin = Vec3.atLowerCornerOf(be.getBlockPos());
            Vec3 start = be.getAnchorPositionInRenderFrameOf(be).subtract(origin);
            Vec3 end = linkedWheel.getAnchorPositionInRenderFrameOf(be).subtract(origin);
            if (!isRenderableLocalEndpoint(start) || !isRenderableLocalEndpoint(end)
                    || start.distanceToSqr(end) > 96.0D * 96.0D) continue;

            PhysicsGantryBeltWheelShearsClient.record(be, linkedWheel, startWorld, endWorld);
            renderLoopBelt(be, linkedWheel, ms, buffer, start, end,
                    state.getValue(BlockStateProperties.AXIS),
                    linkedWheel.getBlockState().getValue(BlockStateProperties.AXIS),
                    startWorld, endWorld, overlay);
        }
    }

    // Get the render bounding box
    @Override
    public @NotNull AABB getRenderBoundingBox(@NotNull PhysicsGantryBeltWheelBlockEntity be) {
        AABB bounds = super.getRenderBoundingBox(be);
        for (PhysicsGantryBeltWheelBlockEntity linkedWheel : be.getRenderableLinkedWheels()) {
            Vec3 start = be.getWorldAnchorPosition();
            Vec3 end = linkedWheel.getWorldAnchorPosition();
            bounds = bounds.minmax(new AABB(
                    Math.min(start.x, end.x) - 1.0D,
                    Math.min(start.y, end.y) - 1.0D,
                    Math.min(start.z, end.z) - 1.0D,
                    Math.max(start.x, end.x) + 1.0D,
                    Math.max(start.y, end.y) + 1.0D,
                    Math.max(start.z, end.z) + 1.0D));
        }
        return bounds;
    }

    // Check if this should render off screen
    @Override
    public boolean shouldRenderOffScreen(PhysicsGantryBeltWheelBlockEntity blockEntity) {
        return true;
    }

    // Get the rendered angle for a block entity
    private static float getAngleForBE(KineticBlockEntity be, BlockPos pos, Direction.Axis axis) {
        float time = AnimationTickHolder.getRenderTime(be.getLevel());
        float offset = getRotationOffsetForPosition(be, pos, axis);
        return (time * be.getSpeed() * 3.0f / 20.0f + offset) % 360.0f;
    }

    // Check if this is renderable local endpoint
    private static boolean isRenderableLocalEndpoint(Vec3 point) {
        return point != null
                && Double.isFinite(point.x)
                && Double.isFinite(point.y)
                && Double.isFinite(point.z)
                && Math.abs(point.x) < 128.0D
                && Math.abs(point.y) < 128.0D
                && Math.abs(point.z) < 128.0D;
    }

    // Draw the loop belt
    private void renderLoopBelt(PhysicsGantryBeltWheelBlockEntity be, PhysicsGantryBeltWheelBlockEntity linked,
                                PoseStack ms, MultiBufferSource buffer, Vec3 start, Vec3 end,
                                Direction.Axis startAxis, Direction.Axis endAxis,
                                Vec3 startWorld, Vec3 endWorld, int overlay) {
        float animation = 0.0f;
        float speed = be.getSpeed();
        float absSpeed = Math.abs(speed);
        float directionSign = speed >= 0.0f ? 1.0f : -1.0f;
        if (absSpeed > 1.0E-4f) {
            float time = AnimationTickHolder.getRenderTime(be.getLevel()) / (360.0f / absSpeed);
            time %= 1.0f;
            if (time < 0.0f) {
                time += 1.0f;
            }
            animation = (time - 0.5f) * directionSign;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Vec3 mid = startWorld.lerp(endWorld, 0.5D);
        boolean far = minecraft.level == be.getLevel()
                && !minecraft.getBlockEntityRenderDispatcher().camera.getPosition().closerThan(mid, 48.0D);

        var links = meshes.computeIfAbsent(be, ignored -> new WeakHashMap<>());
        var mesh = links.computeIfAbsent(linked, ignored -> new LoopBeltMesh());
        mesh.update(start, end, startAxis, endAxis, BELT_LOOP_RADIUS, far ? BELT_HALF_WIDTH_FAR : BELT_HALF_WIDTH_NEAR);
        try(var sampler = lights.reset(be.getLevel(), be.getBlockPos())){
            mesh.render(ms, buffer.getBuffer(RenderTypes.chain(BELT_TEXTURE)), animation, directionSign, overlay, sampler);
        }
    }
}
