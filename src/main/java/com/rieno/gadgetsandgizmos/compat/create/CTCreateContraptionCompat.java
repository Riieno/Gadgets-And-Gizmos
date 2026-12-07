package com.rieno.gadgetsandgizmos.compat.create;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.kinetics.BearingHead;
import com.rieno.gadgetsandgizmos.content.AileronBearingBlockEntity;
import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlock;
import com.rieno.gadgetsandgizmos.content.BiDirectionalGearboxBlock;
import com.rieno.gadgetsandgizmos.content.ClawBlockEntity;
import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerPlaneBlock;
import com.rieno.gadgetsandgizmos.content.DoubleButtonBlock;
import com.rieno.gadgetsandgizmos.content.EntityLauncherAnchorBlockEntity;
import com.rieno.gadgetsandgizmos.content.IndustrialMotorBlock;
import com.rieno.gadgetsandgizmos.content.PhysicsGantryBeltWheelBlockEntity;
import com.rieno.gadgetsandgizmos.content.PhysicsGantryCarriageBlockEntity;
import com.rieno.gadgetsandgizmos.content.PhysicsGantryShaftBlock;
import com.rieno.gadgetsandgizmos.content.PhysicsGantryShaftBlockEntity;
import com.rieno.gadgetsandgizmos.content.PoweredZiplineBlockEntity;
import com.rieno.gadgetsandgizmos.content.ScissorPistonBlock;
import com.rieno.gadgetsandgizmos.content.ScissorPistonBlockEntity;
import com.rieno.gadgetsandgizmos.content.ShippingManifestBlock;
import com.rieno.gadgetsandgizmos.content.ThrusterBearingBlockEntity;
import com.rieno.gadgetsandgizmos.content.ThrusterBearingBlock;
import com.rieno.gadgetsandgizmos.content.ThrusterBlock;
import com.rieno.gadgetsandgizmos.content.VariableTransmissionBlock;
import com.rieno.gadgetsandgizmos.content.VectorBearingBlockEntity;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.contraption.BlockMovementChecks.CheckResult;
import com.simibubi.create.api.contraption.transformable.MovedBlockTransformerRegistries;
import com.simibubi.create.api.schematic.state.SchematicStateFilterRegistry;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlockRotation;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBehavior;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBlockEntity;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlock;
import dev.simulated_team.simulated.index.SimBlockMovementChecks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// Keep Create contraption movement and storage compatible with Sable-mounted addon blocks
public final class CTCreateContraptionCompat {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the CT create contraption compat
    private CTCreateContraptionCompat() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Handle the common setup event
    public static void onCommonSetup(FMLCommonSetupEvent evt) {
        evt.enqueueWork(CTCreateContraptionCompat::register);
    }

    // Register the CT Create contraption compat
    private static void register() {
        BlockMovementChecks.registerMovementNecessaryCheck(CTCreateContraptionCompat::isMovementNecessary);
        BlockMovementChecks.registerMovementAllowedCheck(CTCreateContraptionCompat::isMovementAllowed);
        BlockMovementChecks.registerBrittleCheck(CTCreateContraptionCompat::isBrittle);
        BlockMovementChecks.registerAttachedCheck(CTCreateContraptionCompat::isAttachedTowards);
        if(net.neoforged.fml.ModList.get().isLoaded("simulated"))
            SimulatedMovement.register();

        if(CTBlocks.THRUSTER_BEARING != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.THRUSTER_BEARING.get(),
                (blockEntity, state) -> state
                        .setValue(SwivelBearingBlock.ASSEMBLED, false)
                        .setValue(BlockStateProperties.POWERED, false));
        }
        if(CTBlocks.THRUSTER != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.THRUSTER.get(),
                (blockEntity, state) -> state
                        .setValue(ThrusterBlock.FOCUSED, false)
                        .setValue(ThrusterBlock.POWERED, false));
        }
        if(CTBlocks.CELEBRATION_THRUSTER != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.CELEBRATION_THRUSTER.get(),
                (blockEntity, state) -> state
                        .setValue(ThrusterBlock.FOCUSED, false)
                        .setValue(ThrusterBlock.POWERED, false));
        }
        if(CTBlocks.BIDIRECTIONAL_GEARBOX != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.BIDIRECTIONAL_GEARBOX.get(),
                (blockEntity, state) -> state
                        .setValue(BiDirectionalGearboxBlock.GYRO_MODE, false)
                        .setValue(BiDirectionalGearboxBlock.PASSTHROUGH_SPLIT, false));
        }
        if(CTBlocks.BI_DIRECTIONAL_GEARSHIFT != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.BI_DIRECTIONAL_GEARSHIFT.get(),
                (blockEntity, state) -> state
                        .setValue(BiDirectionalGearboxBlock.GYRO_MODE, false)
                        .setValue(BiDirectionalGearboxBlock.PASSTHROUGH_SPLIT, false));
        }
        if(CTBlocks.SCISSOR_PISTON != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.SCISSOR_PISTON.get(),
                (blockEntity, state) -> state.setValue(ScissorPistonBlock.ASSEMBLED, false));
        }
        if(CTBlocks.DOUBLE_BUTTON != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.DOUBLE_BUTTON.get(),
                (blockEntity, state) -> resetDoubleButtonState(state));
        }
        if(CTBlocks.COPYCAT_DOUBLE_BUTTON != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.COPYCAT_DOUBLE_BUTTON.get(),
                (blockEntity, state) -> resetDoubleButtonState(state));
        }
        if(CTBlocks.SHIPPING_MANIFEST != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.SHIPPING_MANIFEST.get(),
                (blockEntity, state) -> state
                        .setValue(ShippingManifestBlock.SHOW_BLANK, false)
                        .setValue(ShippingManifestBlock.MANIFEST_COLOR, DyeColor.GREEN));
        }
        if(CTBlocks.VARIABLE_TRANSMISSION != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.VARIABLE_TRANSMISSION.get(),
                (blockEntity, state) -> state.setValue(VariableTransmissionBlock.POWER, 0));
        }
        if(CTBlocks.PHYSICS_GANTRY_SHAFT != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.PHYSICS_GANTRY_SHAFT.get(),
                (blockEntity, state) -> state.setValue(PhysicsGantryShaftBlock.POWERED, false));
        }
        if(CTBlocks.INDUSTRIAL_MOTOR != null){
        SchematicStateFilterRegistry.REGISTRY.register(CTBlocks.INDUSTRIAL_MOTOR.get(),
                (blockEntity, state) -> state.setValue(IndustrialMotorBlock.POWERED, true));
        }

        if(CTBlocks.DOUBLE_BUTTON != null){
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.DOUBLE_BUTTON.get(),
                (state, transform) -> resetDoubleButtonState(transformState(state, transform)));
        }
        if(CTBlocks.COPYCAT_DOUBLE_BUTTON != null){
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.COPYCAT_DOUBLE_BUTTON.get(),
                (state, transform) -> resetDoubleButtonState(transformState(state, transform)));
        }
        if(CTBlocks.THRUSTER_BEARING != null){
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.THRUSTER_BEARING.get(),
                CTCreateContraptionCompat::transformThrusterBearingState);
        }
        if(CTBlocks.ANDESITE_CABLE != null){
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.ANDESITE_CABLE.get(),
                FluidPipeBlockRotation::transform);
        }
        if(CTBlocks.BIDIRECTIONAL_GEARBOX != null){
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.BIDIRECTIONAL_GEARBOX.get(),
                CTCreateContraptionCompat::transformAxisFacingState);
        }
        if(CTBlocks.BI_DIRECTIONAL_GEARSHIFT != null){
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.BI_DIRECTIONAL_GEARSHIFT.get(),
                CTCreateContraptionCompat::transformAxisFacingState);
        }
        if(CTBlocks.ANALOGUE_CONTRAPTION_CONTROLLER != null){
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.ANALOGUE_CONTRAPTION_CONTROLLER.get(),
                CTCreateContraptionCompat::transformCtrlState);
        }
        if(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER != null){
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get(),
                CTCreateContraptionCompat::transformCtrlState);
        }
        if(CTBlocks.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER != null){
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER.get(),
                CTCreateContraptionCompat::transformCtrlState);
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Check whether movement is necessary
    private static CheckResult isMovementNecessary(BlockState state, Level level, BlockPos pos) {
        Block block = state.getBlock();
        if (block instanceof AnalogueContraptionControllerBlock) {
            return CheckResult.SUCCESS;
        }
        return (CTBlocks.ROPE_KNOT != null && block == CTBlocks.ROPE_KNOT.get()) || (CTBlocks.LAUNCHER_ENDPOINT != null && block == CTBlocks.LAUNCHER_ENDPOINT.get())
                || (CTBlocks.CONTRAPTION_NETWORK_LINKER_PLANE != null && block == CTBlocks.CONTRAPTION_NETWORK_LINKER_PLANE.get())
                ? CheckResult.SUCCESS
                : CheckResult.PASS;
    }

    // Check whether movement is allowed
    private static CheckResult isMovementAllowed(BlockState state, Level level, BlockPos pos) {
        Block block = state.getBlock();
        if (block instanceof AnalogueContraptionControllerBlock) {
            // Graphs, bindings, inventory and embedded blocks are serialized
            // with the controller. An active controller is still movable.
            return CheckResult.SUCCESS;
        }
        if ((CTBlocks.CONTRAPTION_NETWORK_LINKER_PLANE != null && block == CTBlocks.CONTRAPTION_NETWORK_LINKER_PLANE.get())) {
            return CheckResult.SUCCESS;
        }
        if (isGeneratedAssemblyPart(block)) {
            return CheckResult.FAIL;
        }

        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (CTBlocks.AILERON_BEARING != null && blockEntity instanceof AileronBearingBlockEntity bearing
                && (bearing.isMountedAssemblyPresent(BearingHead.PRIMARY)
                || bearing.isMountedAssemblyPresent(BearingHead.SECONDARY))) {
            return CheckResult.FAIL;
        }
        if (CTBlocks.VECTOR_BEARING != null && blockEntity instanceof VectorBearingBlockEntity bearing && bearing.isMountedAssemblyPresent()) {
            return CheckResult.FAIL;
        }
        if (CTBlocks.SCISSOR_PISTON != null && blockEntity instanceof ScissorPistonBlockEntity piston && piston.isMountedAssemblyPresent()) {
            return CheckResult.FAIL;
        }
        if (CTBlocks.THRUSTER_BEARING != null && blockEntity instanceof ThrusterBearingBlockEntity bearing && bearing.isAssembled()) {
            return CheckResult.FAIL;
        }
        if (CTBlocks.PHYSICS_GANTRY_CARRIAGE != null && blockEntity instanceof PhysicsGantryCarriageBlockEntity carriage
                && (carriage.isSubLevelAssembled()
                || carriage.hasActiveAttachmentAnchor()
                || carriage.getAttachedShaftPos() != null)) {
            return CheckResult.FAIL;
        }
        if (CTBlocks.PHYSICS_GANTRY_SHAFT != null && blockEntity instanceof PhysicsGantryShaftBlockEntity shaft && shaft.hasActiveAttachedCarriage()) {
            return CheckResult.FAIL;
        }
        if (CTBlocks.PHYSICS_GANTRY_BELT_WHEEL != null && blockEntity instanceof PhysicsGantryBeltWheelBlockEntity wheel && wheel.hasLinkedTarget()) {
            return CheckResult.FAIL;
        }
        if (CTBlocks.ENTITY_LAUNCHER_ANCHOR != null && blockEntity instanceof EntityLauncherAnchorBlockEntity anchor
                && (anchor.hasEntityTarget() || anchor.hasAnchorTarget() || anchor.hasMountedClaw())) {
            return CheckResult.FAIL;
        }
        if (CTBlocks.POWERED_ZIPLINE != null && blockEntity instanceof PoweredZiplineBlockEntity zipline
                && zipline.hasCreateMovementSensitiveState()) {
            return CheckResult.FAIL;
        }
        if (CTBlocks.CLAW != null && blockEntity instanceof ClawBlockEntity claw
                && (claw.isHolding() || claw.getPendingConnectorPos() != null)) {
            return CheckResult.FAIL;
        }
        if (net.neoforged.fml.ModList.get().isLoaded("simulated") && blockEntity instanceof RopeStrandHolderBlockEntity ropeHolder) {
            RopeStrandHolderBehavior behavior = ropeHolder.getBehavior();
            if (behavior != null && behavior.isAttached()) {
                return CheckResult.FAIL;
            }
        }
        return CheckResult.PASS;
    }

    // Check if this is a generated assembly part
    private static boolean isGeneratedAssemblyPart(Block block) {
        return (CTBlocks.THRUSTER_BEARING_LINK != null && block == CTBlocks.THRUSTER_BEARING_LINK.get())
                || (CTBlocks.AILERON_BEARING_LINK != null && block == CTBlocks.AILERON_BEARING_LINK.get())
                || (CTBlocks.VECTOR_BEARING_LINK != null && block == CTBlocks.VECTOR_BEARING_LINK.get())
                || (CTBlocks.SCISSOR_PISTON_LINK != null && block == CTBlocks.SCISSOR_PISTON_LINK.get())
                || (CTBlocks.SCISSOR_PISTON_ARM != null && block == CTBlocks.SCISSOR_PISTON_ARM.get())
                || (CTBlocks.ENTITY_LAUNCHER_ANCHOR != null && block == CTBlocks.ENTITY_LAUNCHER_ANCHOR.get())
                || (CTBlocks.LAUNCHER_ENDPOINT != null && block == CTBlocks.LAUNCHER_ENDPOINT.get());
    }

    // Check whether the block is brittle
    private static CheckResult isBrittle(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof AnalogueContraptionControllerBlock) {
            return CheckResult.FAIL;
        }
        if ((CTBlocks.CONTRAPTION_NETWORK_LINKER_PLANE != null && block == CTBlocks.CONTRAPTION_NETWORK_LINKER_PLANE.get())) {
            return CheckResult.FAIL;
        }
        return (CTBlocks.DOUBLE_BUTTON != null && block == CTBlocks.DOUBLE_BUTTON.get()) || (CTBlocks.COPYCAT_DOUBLE_BUTTON != null && block == CTBlocks.COPYCAT_DOUBLE_BUTTON.get())
                || (CTBlocks.PHYSICS_GANTRY_CARRIAGE != null && block == CTBlocks.PHYSICS_GANTRY_CARRIAGE.get())
                ? CheckResult.SUCCESS
                : CheckResult.PASS;
    }

    // Check the attachment on the side
    private static CheckResult isAttachedTowards(BlockState state, Level level, BlockPos pos,
                                                  Direction dir) {
        Block block = state.getBlock();
        if ((CTBlocks.CONTRAPTION_NETWORK_LINKER_PLANE != null && block == CTBlocks.CONTRAPTION_NETWORK_LINKER_PLANE.get())) {
            return CheckResult.of(ContraptionNetworkLinkerPlaneBlock.hasPlane(state, dir.getOpposite()));
        }
        if ((CTBlocks.DOUBLE_BUTTON == null || block != CTBlocks.DOUBLE_BUTTON.get())
                && (CTBlocks.COPYCAT_DOUBLE_BUTTON == null || block != CTBlocks.COPYCAT_DOUBLE_BUTTON.get())
                && (CTBlocks.PHYSICS_GANTRY_CARRIAGE == null || block != CTBlocks.PHYSICS_GANTRY_CARRIAGE.get())) {
            return CheckResult.PASS;
        }
        return CheckResult.of(dir == state.getValue(BlockStateProperties.FACING).getOpposite());
    }

    // Get the additional linker planes
    private static Iterable<BlockPos> additionalLinkerPlanes(BlockState state, Level level, BlockPos pos,
                                                              Set<BlockPos> gatheredBlocks) {
        List<BlockPos> planes = new ArrayList<>();
        if (state.getBlock() == CTBlocks.CONTRAPTION_NETWORK_LINKER_PLANE.get()) {
            for (Direction face : Direction.values()) {
                BlockPos ownerPos = pos.relative(face.getOpposite());
                if (ContraptionNetworkLinkerPlaneBlock.hasPlane(state, face)
                        && !gatheredBlocks.contains(ownerPos)) {
                    planes.add(ownerPos);
                }
            }
            return planes;
        }
        for (Direction face : Direction.values()) {
            BlockPos planePos = pos.relative(face);
            if (gatheredBlocks.contains(planePos)) {
                continue;
            }
            BlockState planeState = level.getBlockState(planePos);
            if (ContraptionNetworkLinkerPlaneBlock.hasPlane(planeState, face)) {
                planes.add(planePos);
            }
        }
        return planes;
    }

    // Keep Simulated callback types outside Create-only registration
    private static final class SimulatedMovement{
        private static void register(){ SimBlockMovementChecks.registerAdditionalBlocks(CTCreateContraptionCompat::additionalLinkerPlanes); }
    }

    // Reset the double button state
    private static BlockState resetDoubleButtonState(BlockState state) {
        return state
                .setValue(DoubleButtonBlock.TOP_POWERED, false)
                .setValue(DoubleButtonBlock.BOTTOM_POWERED, false);
    }

    // Transform the state
    private static BlockState transformState(BlockState state, StructureTransform transform) {
        if (transform.mirror != null) {
            state = state.mirror(transform.mirror);
        }
        if (transform.rotationAxis == Direction.Axis.Y) {
            state = state.rotate(transform.rotation);
        } else if (transform.rotationAxis != null) {
            state = state.setValue(BlockStateProperties.FACING,
                    transform.rotateFacing(state.getValue(BlockStateProperties.FACING)));
        }
        return state;
    }

    // Transform the axis facing state
    private static BlockState transformAxisFacingState(BlockState state, StructureTransform transform) {
        Direction facing = transform.rotateFacing(transform.mirrorFacing(state.getValue(BiDirectionalGearboxBlock.FACING)));
        return state
                .setValue(BlockStateProperties.AXIS, transform.rotateAxis(state.getValue(BlockStateProperties.AXIS)))
                .setValue(BiDirectionalGearboxBlock.FACING, facing);
    }

    // Transform the thruster bearing state
    private static BlockState transformThrusterBearingState(BlockState state, StructureTransform transform) {
        if (transform.mirror != null) {
            state = state.mirror(transform.mirror);
        }
        if (transform.rotationAxis == Direction.Axis.Y) {
            if (transform.rotation.ordinal() % 2 == 1) {
                state = state.cycle(ThrusterBearingBlock.AXIS_ALONG_FIRST_COORDINATE);
            }
            return state.rotate(transform.rotation);
        }

        Direction newFacing = transform.rotateFacing(state.getValue(BlockStateProperties.FACING));
        if (transform.rotationAxis == newFacing.getAxis() && transform.rotation.ordinal() % 2 == 1) {
            state = state.cycle(ThrusterBearingBlock.AXIS_ALONG_FIRST_COORDINATE);
        }
        return state.setValue(BlockStateProperties.FACING, newFacing);
    }

    // Transform the ctrl state
    private static BlockState transformCtrlState(BlockState state, StructureTransform transform) {
        Direction normal = state.getValue(AnalogueContraptionControllerBlock.FACING);
        Direction localZ = normal.getAxis().isVertical()
                ? state.getValue(AnalogueContraptionControllerBlock.HORIZONTAL_FACING)
                : Direction.UP;
        normal = transformDirection(normal, transform);
        localZ = transformDirection(localZ, transform);

        Direction horizontal = normal.getAxis().isVertical() ? localZ : normal;
        if (!horizontal.getAxis().isHorizontal()) {
            horizontal = Direction.NORTH;
        }
        return state
                .setValue(AnalogueContraptionControllerBlock.FACING, normal)
                .setValue(AnalogueContraptionControllerBlock.HORIZONTAL_FACING, horizontal);
    }

    // Transform the direction
    private static Direction transformDirection(Direction dir, StructureTransform transform) {
        return transform.rotateFacing(transform.mirrorFacing(dir));
    }

}
