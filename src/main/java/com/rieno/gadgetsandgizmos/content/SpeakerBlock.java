package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.sound.WirelessSpeakerBlockEntity;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.*;
import java.util.List;

public final class SpeakerBlock extends CTDirectionalBlock implements EntityBlock{
    public SpeakerBlock(Properties properties){
        super(properties);
        registerDefaultState(defaultBlockState().setValue(DiagnosticTabletBlock.VIEW, DiagnosticTabletView.FLAT)
                .setValue(DiagnosticTabletBlock.HORIZONTAL_FACING, net.minecraft.core.Direction.NORTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder){
        super.createBlockStateDefinition(builder);
        builder.add(DiagnosticTabletBlock.VIEW, DiagnosticTabletBlock.HORIZONTAL_FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        var facing = ctx.getClickedFace();
        var horizontal = facing.getAxis().isVertical() ? ctx.getHorizontalDirection().getOpposite() : facing;
        return defaultBlockState().setValue(FACING, facing).setValue(DiagnosticTabletBlock.HORIZONTAL_FACING, horizontal);
    }
    @Override public BlockState getRotatedBlockState(BlockState state, net.minecraft.core.Direction targetedFace){
        return state.setValue(DiagnosticTabletBlock.VIEW, state.getValue(DiagnosticTabletBlock.VIEW).next());
    }
    @Override public BlockState rotate(BlockState state, Rotation rotation){
        return super.rotate(state, rotation).setValue(DiagnosticTabletBlock.HORIZONTAL_FACING, rotation.rotate(state.getValue(DiagnosticTabletBlock.HORIZONTAL_FACING)));
    }
    @Override public BlockState mirror(BlockState state, Mirror mirror){
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
                .setValue(DiagnosticTabletBlock.HORIZONTAL_FACING, mirror.mirror(state.getValue(DiagnosticTabletBlock.HORIZONTAL_FACING)));
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx){ return DiagnosticTabletSurface.shape(state); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state){ return new SpeakerBlockEntity(pos, state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type){
        return type == CTBlockEntities.SPEAKER.get() ? (world, pos, block, entity) -> ((SpeakerBlockEntity)entity).tick() : null;
    }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack){
        super.setPlacedBy(level, pos, state, placer, stack);
        if(level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker){
            speaker.restore(stack);
            if(!level.isClientSide && placer instanceof Player player && player.getOffhandItem().getItem() instanceof DiagnosticTabletItem)
                SpeakerItem.bind(player, speaker.deviceId(), DiagnosticTabletData.ensureTabletId(player.getOffhandItem()));
        }
    }
    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder){
        var drops = super.getDrops(state, builder);
        if(builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof SpeakerBlockEntity speaker)
            for(var stack : drops) if(stack.getItem() instanceof SpeakerItem) WirelessSpeakerBlockEntity.writeItem(stack, speaker.deviceId());
        return drops;
    }
    @Override public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player){
        var stack = super.getCloneItemStack(state, target, level, pos, player);
        if(level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker) WirelessSpeakerBlockEntity.writeItem(stack, speaker.deviceId());
        return stack;
    }
}
