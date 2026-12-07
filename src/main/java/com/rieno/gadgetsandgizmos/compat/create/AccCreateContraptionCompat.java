package com.rieno.gadgetsandgizmos.compat.create;

import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlock;
import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerPlaneBlock;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.contraption.transformable.MovedBlockTransformerRegistries;
import com.simibubi.create.content.contraptions.StructureTransform;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

// Register movement for the controller and its linker planes without other addon blocks
public final class AccCreateContraptionCompat{
    private AccCreateContraptionCompat(){}

    public static void onCommonSetup(FMLCommonSetupEvent evt){ evt.enqueueWork(AccCreateContraptionCompat::register); }

    private static void register(){
        BlockMovementChecks.registerMovementNecessaryCheck((state, level, pos) ->
                state.getBlock() instanceof AnalogueContraptionControllerBlock || state.getBlock() instanceof ContraptionNetworkLinkerPlaneBlock
                        ? BlockMovementChecks.CheckResult.SUCCESS : BlockMovementChecks.CheckResult.PASS);
        BlockMovementChecks.registerMovementAllowedCheck((state, level, pos) ->
                state.getBlock() instanceof AnalogueContraptionControllerBlock || state.getBlock() instanceof ContraptionNetworkLinkerPlaneBlock
                        ? BlockMovementChecks.CheckResult.SUCCESS : BlockMovementChecks.CheckResult.PASS);
        BlockMovementChecks.registerBrittleCheck(state -> state.getBlock() instanceof AnalogueContraptionControllerBlock
                || state.getBlock() instanceof ContraptionNetworkLinkerPlaneBlock
                ? BlockMovementChecks.CheckResult.FAIL : BlockMovementChecks.CheckResult.PASS);
        BlockMovementChecks.registerAttachedCheck((state, level, pos, dir) -> state.getBlock() instanceof ContraptionNetworkLinkerPlaneBlock
                ? BlockMovementChecks.CheckResult.of(ContraptionNetworkLinkerPlaneBlock.hasPlane(state, dir.getOpposite()))
                : BlockMovementChecks.CheckResult.PASS);
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get(),
                AccCreateContraptionCompat::transform);
        if(CTBlocks.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER != null) MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.register(
                CTBlocks.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER.get(), AccCreateContraptionCompat::transform);
    }
    public static BlockState transform(BlockState state, StructureTransform transform){
        Direction normal = state.getValue(AnalogueContraptionControllerBlock.FACING);
        Direction localZ = normal.getAxis().isVertical() ? state.getValue(AnalogueContraptionControllerBlock.HORIZONTAL_FACING) : Direction.UP;
        normal = transform.rotateFacing(transform.mirrorFacing(normal));
        localZ = transform.rotateFacing(transform.mirrorFacing(localZ));
        Direction horizontal = normal.getAxis().isVertical() ? localZ : normal;
        if(!horizontal.getAxis().isHorizontal()) horizontal = Direction.NORTH;
        return state.setValue(AnalogueContraptionControllerBlock.FACING, normal)
                .setValue(AnalogueContraptionControllerBlock.HORIZONTAL_FACING, horizontal);
    }
}
