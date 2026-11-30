package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityContentsDrops;
import com.rieno.gadgetsandgizmos.lib.control.PartialBlockMount;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

// Place a display directly on the clicked partial surface while retaining the original block
public class AccDisplaySlabBlockItem extends CTTooltipBlockItem{
    public AccDisplaySlabBlockItem(Block block, Properties properties){ super(block, properties); }

    @Override public InteractionResult useOn(UseOnContext ctx){
        int offset = PartialBlockMount.topOffset(ctx);
        if(offset <= 0 || offset >= 16 || ctx.getLevel().getBlockState(ctx.getClickedPos()).getBlock() instanceof AnalogueContraptionControllerBlock) return super.useOn(ctx);
        var level = ctx.getLevel();
        var pos = ctx.getClickedPos();
        BlockState support = level.getBlockState(pos);
        var entity = level.getBlockEntity(pos);
        CompoundTag data = entity == null ? null : entity.saveWithFullMetadata(level.registryAccess());
        var captured = entity == null ? null : EmbeddedCopycatBlockSnapshot.capture(level, entity);
        var placement = new PartialBlockMount.PlacementContext(ctx, offset);
        if(getPlacementState(placement) == null) return InteractionResult.FAIL;
        if(entity != null) EmbeddedCopycatBlockSnapshot.clearConsumedItems(entity);
        InteractionResult result = BlockEntityContentsDrops.preserve(entity, () -> place(placement));
        if(result.consumesAction() && level.getBlockEntity(pos) instanceof AccDisplaySlabBlockEntity display){
            display.setEmbeddedBlockState(support, captured == null ? null : captured.material(), data);
        }else if(entity != null && data != null) EmbeddedCopycatBlockSnapshot.reload(entity, data);
        return result;
    }

    @Override protected BlockState getPlacementState(BlockPlaceContext ctx){
        var state = getBlock().getStateForPlacement(ctx);
        if(state != null && ctx instanceof PartialBlockMount.PlacementContext mounted)
            state = state.setValue(AccDisplaySlabBlock.MOUNT_OFFSET, mounted.offset())
                    .setValue(AccDisplayBlock.Y_ALIGNMENT, AccDisplayBlock.Alignment.NEGATIVE);
        return state != null && canPlace(ctx, state) ? state : null;
    }
}
