package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.control.MountedComponentPlacement;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

// Pack a floor-mounted SCM into the free half above a display slab
public class ShipControlModuleBlockItem extends CTTooltipBlockItem{
    public ShipControlModuleBlockItem(Block block, Properties properties){ super(block, properties); }
    @Override public InteractionResult useOn(UseOnContext ctx){
        var component = getBlock().defaultBlockState().setValue(ShipControlModuleBlock.FACING, ctx.getHorizontalDirection().getOpposite())
                .setValue(ShipControlModuleBlock.MOUNT_FACE, Direction.DOWN);
        var mounted = AccDisplaySlabBlockEntity.upperPlacement(ctx, component);
        if(mounted == null) return super.useOn(ctx);
        var result = place(mounted);
        if(result.consumesAction()) AccDisplaySlabBlockEntity.installUpper(mounted);
        return result;
    }
    @Override protected BlockState getPlacementState(BlockPlaceContext ctx){
        if(ctx instanceof MountedComponentPlacement mounted) return canPlace(ctx, mounted.host()) ? mounted.host() : null;
        return super.getPlacementState(ctx);
    }
}
