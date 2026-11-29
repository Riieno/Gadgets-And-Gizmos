package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.geometry.VoxelShapeCache;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import com.simibubi.create.content.fluids.FluidPropagator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

// A multi-fluid pipe which also carries FE as an andesite cable; wrenching cycles its joins and window
public class BlackstonePipeBlock extends AndesiteCableBlock{
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
    public static final BooleanProperty WINDOW = BooleanProperty.create("window");

    private static final VoxelShape CORE = box(4, 4, 4, 12, 12, 12);
    private static final java.util.function.IntFunction<VoxelShape> SHAPES = VoxelShapeCache.combinations(CORE,
            box(4, 0, 4, 12, 4, 12), box(4, 12, 4, 12, 16, 12), box(4, 4, 0, 12, 12, 4),
            box(4, 4, 12, 12, 12, 16), box(0, 4, 4, 4, 12, 12), box(12, 4, 4, 16, 12, 12));

    public BlackstonePipeBlock(Properties properties){
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Y).setValue(WINDOW, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder){
        super.createBlockStateDefinition(builder);
        builder.add(AXIS, WINDOW);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx){
        return connections(defaultBlockState().setValue(AXIS, ctx.getClickedFace().getAxis()), ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos){
        return connections(state, level, pos);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving){
        if(level.isClientSide) return;
        var refreshed = connections(state, level, pos);
        if(!refreshed.equals(state)) level.setBlock(pos, refreshed, 3);
    }

    // A face separated with the wrench refuses every join on that side
    @Override
    protected boolean acceptsCableConnection(LevelAccessor level, BlockPos pos, BlockState state, Direction side){
        return !(level.getBlockEntity(pos) instanceof BlackstonePipeBlockEntity pipe) || !pipe.separated(side);
    }

    // Draw every face like Create's pipes instead of culling against touching cables
    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentBlockState, Direction side){
        return false;
    }

    // Join other pipes and cables that accept this side, any fluid or FE storage, and Create's pipes and pumps
    @Override
    protected boolean canConnectTo(LevelAccessor level, BlockPos pos, Direction dir){
        BlockPos neighborPos = pos.relative(dir);
        if(level.getBlockState(neighborPos).getBlock() instanceof AndesiteCableBlock) return super.canConnectTo(level, pos, dir);
        if(super.canConnectTo(level, pos, dir)) return true;
        if(!(level instanceof Level world)) return false;
        return FluidPropagator.getPipe(world, neighborPos) != null
                || world.getCapability(Capabilities.FluidHandler.BLOCK, neighborPos, dir.getOpposite()) != null;
    }

    // Like Create's pipes, a lone pipe or an open end still draws a straight run
    private BlockState connections(BlockState state, LevelAccessor level, BlockPos pos){
        BlockState res = state;
        Direction single = null;
        int count = 0;
        for(Direction dir : Direction.values()){
            boolean joined = acceptsCableConnection(level, pos, state, dir) && canConnectTo(level, pos, dir);
            res = res.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir), joined);
            if(joined){
                count++;
                single = dir;
            }
        }
        if(count == 0){
            Direction.Axis axis = state.getValue(AXIS);
            res = openEnd(res, level, pos, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE));
            res = openEnd(res, level, pos, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE));
        }else if(count == 1){
            res = openEnd(res, level, pos, single.getOpposite());
        }
        return res;
    }

    // Separated faces stay closed even where the pipe would draw an open end
    private BlockState openEnd(BlockState state, LevelAccessor level, BlockPos pos, Direction side){
        return acceptsCableConnection(level, pos, state, side) ? state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true) : state;
    }

    // Cycle the wrenched face through joined solid, joined window, separated solid and separated window
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext ctx){
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        if(!level.isClientSide && level.getBlockEntity(pos) instanceof BlackstonePipeBlockEntity pipe){
            Direction face = wrenchedFace(pos, ctx);
            boolean window = state.getValue(WINDOW);
            boolean joined = window == pipe.separated(face);
            pipe.setSeparated(face, !joined);
            var next = connections(state.setValue(WINDOW, !window), level, pos);
            level.setBlock(pos, next, 3);
            level.updateNeighborsAt(pos, this);
            com.simibubi.create.content.equipment.wrench.IWrenchable.playRotateSound(level, pos);
            if(ctx.getPlayer() != null) ctx.getPlayer().displayClientMessage(Component.translatable(
                    "block.createthrusters.blackstone_pipe.mode." + (joined ? "joined" : "separated") + (!window ? "_window" : ""),
                    Component.translatable("block.createthrusters.blackstone_pipe.face." + face.getSerializedName())), true);
        }
        return InteractionResult.SUCCESS;
    }

    // Clicking a connection arm picks that side, so the face between two touching pipes can be wrenched
    private static Direction wrenchedFace(BlockPos pos, UseOnContext ctx){
        var hit = ctx.getClickLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        double low = 4D / 16, high = 12D / 16;
        if(hit.x < low) return Direction.WEST;
        if(hit.x > high) return Direction.EAST;
        if(hit.y < low) return Direction.DOWN;
        if(hit.y > high) return Direction.UP;
        if(hit.z < low) return Direction.NORTH;
        if(hit.z > high) return Direction.SOUTH;
        return ctx.getClickedFace();
    }

    // Straight runs show their contents through the window model
    public static @Nullable Direction.Axis straightAxis(BlockState state){
        for(Direction.Axis axis : Direction.Axis.values()){
            boolean straight = true;
            for(Direction dir : Direction.values()){
                boolean joined = state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir));
                if(joined != (dir.getAxis() == axis)){
                    straight = false;
                    break;
                }
            }
            if(straight) return axis;
        }
        return null;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx){
        int mask = 0;
        for(Direction dir : Direction.values()){
            if(state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir))) mask |= 1 << dir.get3DDataValue();
        }
        return SHAPES.apply(mask);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state){
        return new BlackstonePipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type){
        return type == CTBlockEntities.BLACKSTONE_PIPE.get()
                ? (BlockEntityTicker<T>)(BlockEntityTicker<BlackstonePipeBlockEntity>)BlackstonePipeBlockEntity::tick : null;
    }

    @Override
    public BlockEntityType<? extends AndesiteCableBlockEntity> getBlockEntityType(){
        return CTBlockEntities.BLACKSTONE_PIPE.get();
    }
}
