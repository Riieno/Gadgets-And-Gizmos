package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.power.EnergyNetwork;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;

// Route Forge Energy across every connected cable and balance it between attached machines
public class AndesiteCableBlockEntity extends BlockEntity {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final EnergyNetwork.Connections CONNECTIONS =
            new EnergyNetwork.Connections(){
                @Override public boolean conductor(BlockState state){ return state.getBlock() instanceof AndesiteCableBlock; }
                @Override public boolean connected(BlockState state, Direction side){ return AndesiteCableBlock.isConnected(state, side); }
            };

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Tracked sided views
    private final EnumMap<Direction, IEnergyStorage> sidedViews = new EnumMap<>(Direction.class);
    // Internal view
    private final IEnergyStorage internalView = new CableEnergyView(null);

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the andesite cable
    public AndesiteCableBlockEntity(BlockPos pos, BlockState blockState) {
        this(CTBlockEntities.ANDESITE_CABLE.get(), pos, blockState);
    }

    // Let cable-like blocks share the FE routing under their own block entity type
    protected AndesiteCableBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
        for (Direction dir : Direction.values()) {
            sidedViews.put(dir, new CableEnergyView(dir));
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the energy view
    public IEnergyStorage getEnergyView(@Nullable Direction side) {
        if (side == null) {
            return internalView;
        }
        return sidedViews.get(side);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Share one passive transfer and topology snapshot across all cables in the network
    public static void tick(Level level, BlockPos pos, BlockState state, AndesiteCableBlockEntity blockEntity){
        if(level == null || level.isClientSide) return;
        if(EnergyNetwork.get(level, pos, CONNECTIONS).tick() > 0) blockEntity.setChanged();
    }

    private int routeReceive(@Nullable Direction sourceSide, int amount, boolean simulate){
        if(level == null || level.isClientSide || amount <= 0) return 0;
        int moved = EnergyNetwork.get(level, worldPosition, CONNECTIONS)
                .receive(worldPosition, sourceSide, amount, simulate);
        if(moved > 0 && !simulate) setChanged();
        return moved;
    }

    @Override public void onLoad(){
        super.onLoad();
        if(level != null && !level.isClientSide) EnergyNetwork.invalidate(level, worldPosition);
    }

    @Override public void setRemoved(){
        if(level != null && !level.isClientSide) EnergyNetwork.invalidate(level, worldPosition);
        super.setRemoved();
    }

    @Override public void setBlockState(BlockState state){
        if(level != null && !level.isClientSide && state != getBlockState())
            EnergyNetwork.invalidate(level, worldPosition);
        super.setBlockState(state);
    }

    // Handle the cable energy view
    private class CableEnergyView implements IEnergyStorage {
        // Source side
        @Nullable
        private final Direction sourceSide;

        // Initialize the cable energy view
        private CableEnergyView(@Nullable Direction sourceSide) {
            this.sourceSide = sourceSide;
        }

        // Receive the energy
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return routeReceive(sourceSide, maxReceive, simulate);
        }

        // Cables only pass FE along, so nothing can be pulled out of them
        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            return 0;
        }

        // Cables hold no FE of their own
        @Override
        public int getEnergyStored() {
            return 0;
        }

        // Cables have no internal buffer
        @Override
        public int getMaxEnergyStored() {
            return 0;
        }

        // Check if this can extract
        @Override
        public boolean canExtract() {
            return false;
        }

        // Check if this can receive
        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
