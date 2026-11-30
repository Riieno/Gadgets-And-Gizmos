package com.rieno.gadgetsandgizmos.content;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

// Pack a compute half slab above another module or a floor-mounted SCM
public class ComputeModuleBlockItem extends CTTooltipBlockItem{
    public ComputeModuleBlockItem(Block block, Properties properties){ super(block, properties); }

    @Override public InteractionResult useOn(UseOnContext ctx){
        var upper = AccDisplaySlabBlockEntity.upperPlacement(ctx, getBlock().defaultBlockState()
                .setValue(ComputeModuleBlock.FACING, ctx.getHorizontalDirection().getOpposite()));
        if(upper != null){
            var result = place(upper);
            if(result.consumesAction()) AccDisplaySlabBlockEntity.installUpper(upper);
            return result;
        }
        BlockState support = ctx.getLevel().getBlockState(ctx.getClickedPos());
        boolean module = support.getBlock() instanceof ComputeModuleBlock
                && !support.getValue(ComputeModuleBlock.ON_SCM) && !support.getValue(ComputeModuleBlock.STACKED);
        boolean scm = ComputeModuleBlock.isShipControlModule(support) && ShipControlModuleBlock.exposedFace(support) == Direction.UP;
        if((!module && !scm) || ctx.getClickedFace() != Direction.UP) return super.useOn(ctx);
        var entity = ctx.getLevel().getBlockEntity(ctx.getClickedPos());
        CompoundTag data = entity == null ? new CompoundTag() : entity.saveWithFullMetadata(ctx.getLevel().registryAccess());
        InteractionResult res = place(new PackedPlaceContext(ctx, support));
        if(res.consumesAction() && ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof ComputeModuleBlockEntity placed && scm)
            placed.setShipModuleData(data);
        return res;
    }

    @Override protected BlockState getPlacementState(BlockPlaceContext ctx){
        if(ctx instanceof com.rieno.gadgetsandgizmos.lib.control.MountedComponentPlacement mounted)
            return canPlace(ctx, mounted.host()) ? mounted.host() : null;
        BlockState state = getBlock().getStateForPlacement(ctx);
        if(state != null && ctx instanceof PackedPlaceContext packed){
            state = packed.support.getBlock() instanceof ComputeModuleBlock
                    ? packed.support.setValue(ComputeModuleBlock.STACKED, true)
                    : state.setValue(ComputeModuleBlock.ON_SCM, true).setValue(ComputeModuleBlock.FACING,
                            packed.support.getValue(ShipControlModuleBlock.FACING));
        }
        return state != null && canPlace(ctx, state) ? state : null;
    }

    private static final class PackedPlaceContext extends BlockPlaceContext{
        private final BlockState support;
        private PackedPlaceContext(UseOnContext ctx, BlockState support){
            super(ctx);
            this.support = support;
            replaceClicked = true;
        }
    }
}
