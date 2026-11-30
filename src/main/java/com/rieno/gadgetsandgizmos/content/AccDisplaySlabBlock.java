package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.blockentity.BlockLayerRemoval;
import com.rieno.gadgetsandgizmos.lib.control.ComputerMountSurface;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// Mount a working display slab over partial blocks and expose its top to a control computer
public class AccDisplaySlabBlock extends AccDisplayBlock implements ComputerMountSurface, com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.Container{
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty TOP_COMPONENT =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("top_component");
    public static final IntegerProperty MOUNT_OFFSET = IntegerProperty.create("mount_offset", 0, 15);

    public AccDisplaySlabBlock(Properties properties){
        super(DisplayType.SLAB, properties.dynamicShape());
        registerDefaultState(defaultBlockState().setValue(MOUNT_OFFSET, 0).setValue(TOP_COMPONENT, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder){
        super.createBlockStateDefinition(builder);
        builder.add(MOUNT_OFFSET, TOP_COMPONENT);
    }

    public static double offset(BlockState state){ return state.hasProperty(MOUNT_OFFSET) ? state.getValue(MOUNT_OFFSET) / 16D : 0; }
    public static boolean screenHit(AccDisplayBlockEntity display, net.minecraft.world.phys.BlockHitResult hit){
        if(!(display.getBlockState().getBlock() instanceof AccDisplaySlabBlock)) return true;
        double min = offset(display.getBlockState()) + switch(display.getBlockState().getValue(Y_ALIGNMENT)){
            case NEGATIVE -> 0;
            case CENTER -> .25D;
            case POSITIVE -> .5D;
        };
        double y = com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper.toBlockLocalHitPosition(display, hit).y;
        return y >= min - .0001 && y <= min + .5001;
    }
    @Override public net.minecraft.world.phys.Vec3 embeddedShapeOffset(BlockState state){
        return state.getValue(TOP_COMPONENT) ? new net.minecraft.world.phys.Vec3(0, .5D, 0) : net.minecraft.world.phys.Vec3.ZERO;
    }
    @Override public Direction computerFace(BlockState state){ return Direction.UP; }
    @Override public int computerMountHeight(BlockState state){
        return state.getValue(MOUNT_OFFSET) + (state.getValue(TOP_COMPONENT) ? 8 : 0) + switch(state.getValue(Y_ALIGNMENT)){
            case NEGATIVE -> 8;
            case CENTER -> 12;
            case POSITIVE -> 16;
        };
    }
    @Override public boolean connectsComputerStack(BlockState state){ return true; }
    @Override public boolean preservesControlModule(BlockState state){ return state.getValue(MOUNT_OFFSET) > 0 || state.getValue(TOP_COMPONENT); }
    @Override protected RenderShape getRenderShape(BlockState state){
        return state.getValue(MOUNT_OFFSET) > 0 || state.getValue(TOP_COMPONENT)
                ? RenderShape.ENTITYBLOCK_ANIMATED : RenderShape.MODEL;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx){
        VoxelShape shape = super.getShape(state, level, pos, ctx).move(0, offset(state), 0);
        var backing = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.backingShape(state, level, pos, ctx);
        if(backing != null) return Shapes.or(shape, backing);
        return state.getValue(TOP_COMPONENT) ? Shapes.or(shape, Block.box(0, 8, 0, 16, 16, 16)) : shape;
    }

    @Override protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,
            BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit){
        if(com.rieno.gadgetsandgizmos.lib.control.UpgradeModuleConnections.interact(level, pos, player, hand, hit))
            return net.minecraft.world.ItemInteractionResult.SUCCESS;
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            net.minecraft.world.phys.BlockHitResult hit){
        if(com.rieno.gadgetsandgizmos.lib.control.UpgradeModuleConnections.interact(level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND, hit)) return InteractionResult.SUCCESS;
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
            boolean canHarvest, net.minecraft.world.level.material.FluidState fluid){
        if(BlockLayerRemoval.mine(state, level, pos, player, canHarvest)) return false;
        return super.onDestroyedByPlayer(state, level, pos, player, canHarvest, fluid);
    }

    public InteractionResult onSneakWrenched(BlockState state, UseOnContext ctx){
        return BlockLayerRemoval.pickup(ctx, () -> {});
    }

    @Override protected java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockState state, LootParams.Builder builder){
        var drops = new java.util.ArrayList<>(super.getDrops(state, builder));
        if(builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof AccDisplaySlabBlockEntity slab)
            drops.addAll(slab.backingDrops());
        return drops;
    }
}
