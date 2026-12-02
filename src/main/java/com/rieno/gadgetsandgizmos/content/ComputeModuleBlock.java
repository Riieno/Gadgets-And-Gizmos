package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.mojang.serialization.MapCodec;
import com.rieno.gadgetsandgizmos.lib.interaction.SlotInteractionLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

// Mount physical upgrade slots beneath an ACC or in a linked compute cluster
public class ComputeModuleBlock extends HorizontalDirectionalBlock implements com.rieno.gadgetsandgizmos.lib.control.ComputerMountSurface, EntityBlock{
    private static final ThreadLocal<java.util.Set<BlockPos>> MOVING = ThreadLocal.withInitial(java.util.HashSet::new);
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           CONSTANTS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final MapCodec<ComputeModuleBlock> CODEC = simpleCodec(ComputeModuleBlock::new);
    public static final BooleanProperty ON_SCM = BooleanProperty.create("on_scm");
    public static final BooleanProperty STACKED = BooleanProperty.create("stacked");
    public static final List<BooleanProperty> SLOT_LIT = List.of(BooleanProperty.create("slot_1_lit"),
            BooleanProperty.create("slot_2_lit"), BooleanProperty.create("slot_3_lit"),
            BooleanProperty.create("slot_4_lit"), BooleanProperty.create("slot_5_lit"));
    public static final List<BooleanProperty> SLOT_INSTALLED = List.of(BooleanProperty.create("slot_1_installed"),
            BooleanProperty.create("slot_2_installed"), BooleanProperty.create("slot_3_installed"),
            BooleanProperty.create("slot_4_installed"));
    public static final SlotInteractionLayout SLOTS = new SlotInteractionLayout(List.of(
            new AABB(13D / 16, 2D / 16, -1D / 16, 14D / 16, 5D / 16, 1D / 16),
            new AABB(11D / 16, 2D / 16, -1D / 16, 12D / 16, 5D / 16, 1D / 16),
            new AABB(9D / 16, 2D / 16, -1D / 16, 10D / 16, 5D / 16, 1D / 16),
            new AABB(7D / 16, 2D / 16, -1D / 16, 8D / 16, 5D / 16, 1D / 16),
            new AABB(2D / 16, 3D / 16, -1.25D / 16, 7D / 16, 4D / 16, 1D / 16)));
    private static final VoxelShape BODY = Shapes.or(Block.box(0, 0, 0, 16, 8, 16),
            Block.box(-2.1, 2, 4.5, 0, 10, 11.5), Block.box(16, 2, 4.5, 18.1, 10, 11.5));
    private static final java.util.Map<Direction, List<java.util.function.IntFunction<VoxelShape>>> MODULE_SHAPES = moduleShapes();
    private static final com.rieno.gadgetsandgizmos.lib.geometry.VoxelShapeCache STACKED_SHAPES =
            new com.rieno.gadgetsandgizmos.lib.geometry.VoxelShapeCache(1024);

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public ComputeModuleBlock(Properties properties){
        super(properties);
        BlockState state = defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ON_SCM, false).setValue(STACKED, false);
        for(BooleanProperty property : SLOT_LIT) state = state.setValue(property, false);
        for(BooleanProperty property : SLOT_INSTALLED) state = state.setValue(property, false);
        registerDefaultState(state);
    }

    @Override public Direction computerFace(BlockState state){ return Direction.UP; }
    @Override public int computerMountHeight(BlockState state){ return state.getValue(ON_SCM) || state.getValue(STACKED) ? 16 : 8; }
    @Override public boolean preservesControlModule(BlockState state){ return state.getValue(ON_SCM); }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec(){ return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder){
        builder.add(FACING, ON_SCM, STACKED);
        SLOT_LIT.forEach(builder::add);
        SLOT_INSTALLED.forEach(builder::add);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state){ return new ComputeModuleBlockEntity(pos, state); }

    // Keep the packed SCM attached to the support required by its original block
    @Override public boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos){
        if(!state.getValue(ON_SCM)) return true;
        if(com.rieno.gadgetsandgizmos.registry.CTBlocks.SHIP_CONTROL_MODULE == null) return false;
        return com.rieno.gadgetsandgizmos.registry.CTBlocks.SHIP_CONTROL_MODULE.get().defaultBlockState()
                .setValue(FACING, state.getValue(FACING)).canSurvive(level, pos);
    }

    @Override public BlockState updateShape(BlockState state, Direction face, BlockState neighbour,
            net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighbourPos){
        if(face == Direction.DOWN && !state.canSurvive(level, pos)) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        return super.updateShape(state, face, neighbour, level, pos, neighbourPos);
    }


    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx){
        VoxelShape shape = moduleShape(state);
        if(state.getValue(STACKED)){
            BlockState upper = defaultBlockState().setValue(FACING, state.getValue(FACING));
            if(level.getBlockEntity(pos) instanceof ComputeModuleBlockEntity module) upper = module.upperModuleState();
            shape = STACKED_SHAPES.union(shape, STACKED_SHAPES.move(moduleShape(upper), 0, .5D, 0));
        }
        return shape;
    }

    // Geometry depends only on the authored facing, height and occupied slots
    private static VoxelShape moduleShape(BlockState state){
        int mask = state.getValue(SLOT_LIT.get(4)) ? 1 << 4 : 0;
        for(int idx = 0; idx < SLOT_INSTALLED.size(); idx++) if(state.getValue(SLOT_INSTALLED.get(idx))) mask |= 1 << idx;
        return MODULE_SHAPES.get(state.getValue(FACING)).get(state.getValue(ON_SCM) ? 1 : 0).apply(mask);
    }

    private static java.util.Map<Direction, List<java.util.function.IntFunction<VoxelShape>>> moduleShapes(){
        var shapes = new java.util.EnumMap<Direction, List<java.util.function.IntFunction<VoxelShape>>>(Direction.class);
        for(Direction facing : Direction.Plane.HORIZONTAL){
            VoxelShape base = SlotInteractionLayout.rotate(BODY, facing);
            VoxelShape raised = Shapes.or(base.move(0, .5D, 0), Block.box(0, 0, 0, 16, 8, 16));
            shapes.put(facing, List.of(SLOTS.combinations(base, facing, 0), SLOTS.combinations(raised, facing, .5D)));
        }
        return java.util.Map.copyOf(shapes);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit){
        return interact(level, pos, player, hand, hit) ? ItemInteractionResult.SUCCESS
                : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit){
        return interact(level, pos, player, InteractionHand.MAIN_HAND, hit)
                ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    // Preserve normal item placement and linker use when no upgrade action applies
    public static boolean interact(Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit){
        ComputeModuleBlockEntity module = ComputeModuleBlockEntity.find(level, pos);
        if(module == null || player.isSpectator() || !player.mayBuild()) return false;
        ItemStack held = player.getItemInHand(hand);
        if(held.getItem() instanceof ComputeModuleBlockItem || held.getItem() instanceof ContraptionNetworkLinkerItem
                || held.is(net.neoforged.neoforge.common.Tags.Items.TOOLS_WRENCH)) return false;
        BlockState state = module.getBlockState();
        var local = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ())
                .subtract(com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.offset(module));
        int layer = state.getValue(STACKED) && local.y >= .5D ? 1 : 0;
        double offset = layer == 1 || state.getValue(ON_SCM) ? .5D : 0;
        int slot = SLOTS.slotAt(local, state.getValue(FACING), offset);
        var inventory = module.inventory(layer);
        if(slot >= 0 && inventory.extractToPlayer(slot, player, level.isClientSide)) return true;
        return inventory.insertFromHand(player, held, level.isClientSide);
    }

    // Keep the lower component in place when a player mines a packed block
    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
            boolean canHarvest, net.minecraft.world.level.material.FluidState fluid){
        if(com.rieno.gadgetsandgizmos.lib.blockentity.BlockLayerRemoval.mine(state, level, pos, player, canHarvest)
                || state.getValue(STACKED) || state.getValue(ON_SCM)) return false;
        return super.onDestroyedByPlayer(state, level, pos, player, canHarvest, fluid);
    }

    // Pick up a packed layer, or the module with its contents; PASS leaves the wrench's own pickup to run
    public InteractionResult sneakWrench(BlockState state, net.minecraft.world.item.context.UseOnContext ctx, Runnable removeSound){
        InteractionResult result = com.rieno.gadgetsandgizmos.lib.blockentity.BlockLayerRemoval.pickup(ctx, removeSound);
        if(result != InteractionResult.PASS) return result;
        if(state.getValue(STACKED) || state.getValue(ON_SCM)) return InteractionResult.FAIL;
        if(ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof ComputeModuleBlockEntity module)
            return com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityContentsDrops.pickup(ctx, module::takeRemovalDrops, removeSound);
        return InteractionResult.PASS;
    }

    // Ship assembly callbacks, attached by ComputeModuleBlockSableContractsMixin while Sable is installed
    public void beforeMove(net.minecraft.server.level.ServerLevel origin, net.minecraft.server.level.ServerLevel destination,
            BlockState state, BlockPos oldPos, BlockPos newPos){ MOVING.get().add(oldPos); }
    public void afterMove(net.minecraft.server.level.ServerLevel origin, net.minecraft.server.level.ServerLevel destination,
            BlockState state, BlockPos oldPos, BlockPos newPos){ MOVING.get().remove(oldPos); }

    // Check for a Ship Control Module without loading its class when it is not registered
    public static boolean isShipControlModule(BlockState state){
        return com.rieno.gadgetsandgizmos.registry.CTBlocks.SHIP_CONTROL_MODULE != null
                && state.is(com.rieno.gadgetsandgizmos.registry.CTBlocks.SHIP_CONTROL_MODULE.get());
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving){
        if(!level.isClientSide && state.getBlock() != next.getBlock() && !moving && !MOVING.get().contains(pos)
                && level.getBlockEntity(pos) instanceof ComputeModuleBlockEntity module
                && !com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityContentsDrops.isPreserved(module))
            com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityContentsDrops.drop(level, pos, module.takeRemovalDrops());
        if(!level.isClientSide && state.getBlock() != next.getBlock() && state.getValue(ON_SCM)
                && !moving && !MOVING.get().contains(pos) && !isShipControlModule(next)
                && !(next.getBlock() instanceof com.rieno.gadgetsandgizmos.lib.control.ComputerMountSurface surface && surface.preservesControlModule(next)))
            ShipPermissions.unclaim(level, pos);
        super.onRemove(state, level, pos, next, moving);
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation){ return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override public BlockState mirror(BlockState state, Mirror mirror){ return rotate(state, mirror.getRotation(state.getValue(FACING))); }
    // Wrench rotation, attached by ComputeModuleBlockCreateContractsMixin while Create is installed
    public BlockState getRotatedBlockState(BlockState state, Direction face){ return rotate(state, Rotation.CLOCKWISE_90); }
}
