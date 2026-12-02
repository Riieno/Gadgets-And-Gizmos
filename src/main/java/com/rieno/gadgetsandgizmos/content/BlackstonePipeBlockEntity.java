package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.inventory.SharedCapacityFluidTank;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pipes.SmartFluidPipeBlockEntity;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

// Pool several fluids across a run of joined Blackstone Pipes and pass FE along it as an andesite cable
public class BlackstonePipeBlockEntity extends AndesiteCableBlockEntity implements IHaveGoggleInformation{
    public static final int CAPACITY = 1000;
    private static final int OUTPUT_RATE = 1000;
    private static final int MAX_PIPES = 1024;
    private static final int MAX_LINE = 256;
    private static final Map<Level, Frame> FRAMES = new WeakHashMap<>();

    private final SharedCapacityFluidTank tank = new SharedCapacityFluidTank(CAPACITY, stack -> contentsChanged());
    private final IFluidHandler networkView = new NetworkView();
    private final com.rieno.gadgetsandgizmos.lib.inventory.CombinedFluidTank combined =
            new com.rieno.gadgetsandgizmos.lib.inventory.CombinedFluidTank(this::networkTanks);
    private boolean syncPending;
    // Faces separated with the wrench
    private byte separated;

    // Networks are found once per tick and shared by every member and capability call in that tick
    private static final class Frame{
        private long tick = Long.MIN_VALUE;
        private final Set<BlockPos> processed = new HashSet<>();
        private final Map<BlockPos, List<BlackstonePipeBlockEntity>> networks = new HashMap<>();
        private final Map<List<BlackstonePipeBlockEntity>, List<SharedCapacityFluidTank>> tanks = new HashMap<>();
    }

    public BlackstonePipeBlockEntity(BlockPos pos, BlockState state){
        super(CTBlockEntities.BLACKSTONE_PIPE.get(), pos, state);
    }

    public IFluidHandler getFluidView(){ return networkView; }
    public boolean separated(Direction side){ return (separated & 1 << side.get3DDataValue()) != 0; }

    public void setSeparated(Direction side, boolean value){
        separated = (byte)(value ? separated | 1 << side.get3DDataValue() : separated & ~(1 << side.get3DDataValue()));
        setChanged();
        if(level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }
    public SharedCapacityFluidTank tank(){ return tank; }

    public static void tick(Level level, BlockPos pos, BlockState state, BlackstonePipeBlockEntity pipe){
        AndesiteCableBlockEntity.tick(level, pos, state, pipe);
        if(level == null || level.isClientSide) return;
        if(pipe.syncPending && level.getGameTime() % 5 == 0){
            pipe.syncPending = false;
            level.sendBlockUpdated(pos, state, state, 3);
        }
        var frame = frame(level);
        if(!frame.processed.add(pos)) return;
        var network = pipe.network();
        for(var member : network) frame.processed.add(member.worldPosition);
        pushOutputs(level, network);
        if(network.size() > 1 && Math.floorMod(level.getGameTime() + pos.asLong(), 20) == 0) balance(network);
    }

    private static Frame frame(Level level){
        synchronized(FRAMES){
            var frame = FRAMES.computeIfAbsent(level, key -> new Frame());
            long tick = level.getGameTime();
            if(frame.tick != tick){
                frame.tick = tick;
                frame.processed.clear();
                frame.networks.clear();
                frame.tanks.clear();
            }
            return frame;
        }
    }

    private List<SharedCapacityFluidTank> networkTanks(){
        if(level == null) return List.of(tank);
        var network = network();
        return frame(level).tanks.computeIfAbsent(network, members -> members.stream().map(pipe -> pipe.tank).toList());
    }

    // Collect pipes joined to this one, where both pipes agree on the shared side
    private List<BlackstonePipeBlockEntity> network(){
        if(level == null) return List.of(this);
        var frame = frame(level);
        var cached = frame.networks.get(worldPosition);
        if(cached != null) return cached;
        List<BlackstonePipeBlockEntity> members = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlackstonePipeBlockEntity> queue = new ArrayDeque<>();
        visited.add(worldPosition);
        queue.add(this);
        while(!queue.isEmpty() && members.size() < MAX_PIPES){
            var current = queue.removeFirst();
            members.add(current);
            var state = current.getBlockState();
            for(Direction dir : Direction.values()){
                if(!AndesiteCableBlock.isConnected(state, dir)) continue;
                var next = current.worldPosition.relative(dir);
                if(visited.contains(next) || !level.isLoaded(next)) continue;
                if(!(level.getBlockEntity(next) instanceof BlackstonePipeBlockEntity pipe)
                        || !AndesiteCableBlock.isConnected(pipe.getBlockState(), dir.getOpposite())) continue;
                visited.add(next);
                queue.add(pipe);
            }
        }
        var res = List.copyOf(members);
        for(var member : res) frame.networks.put(member.worldPosition, res);
        return res;
    }

    // An output and the smart pipe filters its fluid passes on the way there
    private record Output(IFluidHandler handler, List<FilteringBehaviour> gates){
        boolean accepts(FluidStack fluid){
            for(var gate : gates) if(!gate.test(fluid)) return false;
            return true;
        }
    }

    // Fill adjacent storage, and flow on through attached Create pipe lines like a pressurised pipe
    private static void pushOutputs(Level level, List<BlackstonePipeBlockEntity> network){
        Set<IFluidHandler> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Output> outputs = new ArrayList<>();
        for(var pipe : network){
            var state = pipe.getBlockState();
            for(Direction dir : Direction.values()){
                if(!AndesiteCableBlock.isConnected(state, dir)) continue;
                var next = pipe.worldPosition.relative(dir);
                if(!level.isLoaded(next) || level.getBlockState(next).getBlock() instanceof AndesiteCableBlock) continue;
                if(FluidPropagator.getPipe(level, next) != null){
                    line(level, next, dir.getOpposite(), seen, outputs);
                    continue;
                }
                var target = level.getCapability(Capabilities.FluidHandler.BLOCK, next, dir.getOpposite());
                if(target != null && seen.add(target)) outputs.add(new Output(target, List.of()));
            }
        }
        for(var output : outputs){
            var target = output.handler();
            int budget = OUTPUT_RATE;
            for(var fluid : contents(network)){
                if(budget <= 0) break;
                if(!output.accepts(fluid)) continue;
                int accepted = target.fill(fluid.copyWithAmount(Math.min(budget, fluid.getAmount())), IFluidHandler.FluidAction.SIMULATE);
                if(accepted <= 0) continue;
                var drained = drain(network, fluid.copyWithAmount(accepted), IFluidHandler.FluidAction.EXECUTE);
                if(drained.isEmpty()) continue;
                int filled = target.fill(drained, IFluidHandler.FluidAction.EXECUTE);
                if(filled < drained.getAmount()) fill(network, null, drained.copyWithAmount(drained.getAmount() - filled), IFluidHandler.FluidAction.EXECUTE);
                budget -= filled;
            }
        }
    }

    // Follow a Create pipe line away from the run to the storage at its ends; pumps facing the run feed it instead
    private static void line(Level level, BlockPos start, Direction entry, Set<IFluidHandler> seen, List<Output> outputs){
        record Node(BlockPos pos, Direction from, List<FilteringBehaviour> gates){}
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<Node> queue = new ArrayDeque<>();
        queue.add(new Node(start, entry, List.of()));
        visited.add(start);
        while(!queue.isEmpty() && visited.size() <= MAX_LINE){
            var node = queue.removeFirst();
            var behaviour = FluidPropagator.getPipe(level, node.pos());
            if(behaviour == null) continue;
            var state = level.getBlockState(node.pos());
            Direction pumpFacing = PumpBlock.isPump(state) ? state.getValue(BlockStateProperties.FACING) : null;
            if(pumpFacing != null && pumpFacing == node.from()) continue;
            List<FilteringBehaviour> gates = node.gates();
            if(behaviour.blockEntity instanceof SmartFluidPipeBlockEntity smart){
                var filter = BlockEntityBehaviour.get(smart, FilteringBehaviour.TYPE);
                if(filter != null){
                    gates = new ArrayList<>(gates);
                    gates.add(filter);
                }
            }
            for(Direction dir : FluidPropagator.getPipeConnections(state, behaviour)){
                if(dir == node.from() || pumpFacing != null && dir != pumpFacing) continue;
                var next = node.pos().relative(dir);
                if(!level.isLoaded(next) || level.getBlockState(next).getBlock() instanceof AndesiteCableBlock) continue;
                if(FluidPropagator.getPipe(level, next) != null){
                    if(visited.add(next)) queue.add(new Node(next, dir.getOpposite(), gates));
                    continue;
                }
                var target = level.getCapability(Capabilities.FluidHandler.BLOCK, next, dir.getOpposite());
                if(target != null && seen.add(target)) outputs.add(new Output(target, List.copyOf(gates)));
            }
        }
    }

    // Spread contents evenly so every window shows what the run carries
    private static void balance(List<BlackstonePipeBlockEntity> network){
        var contents = contents(network);
        if(contents.isEmpty()) return;
        for(var pipe : network) pipe.tank.setFluid(FluidStack.EMPTY);
        int count = network.size();
        for(var fluid : contents){
            int share = fluid.getAmount() / count;
            int remainder = fluid.getAmount() - share * count;
            for(int idx = 0; idx < count; idx++){
                int amount = share + (idx < remainder ? 1 : 0);
                if(amount > 0) network.get(idx).tank.restore(fluid.copyWithAmount(amount));
            }
        }
    }

    // Merge the fluids held across the run into one entry per fluid
    private static List<FluidStack> contents(List<BlackstonePipeBlockEntity> network){
        List<FluidStack> res = new ArrayList<>();
        for(var pipe : network){
            for(int idx = 0; idx < pipe.tank.getTanks(); idx++){
                var stack = pipe.tank.getFluidInTank(idx);
                if(stack.isEmpty()) continue;
                FluidStack merged = null;
                for(var candidate : res) if(FluidStack.isSameFluidSameComponents(candidate, stack)){ merged = candidate; break; }
                if(merged == null) res.add(stack.copy());
                else merged.grow(stack.getAmount());
            }
        }
        return res;
    }

    private static int fill(List<BlackstonePipeBlockEntity> network, BlackstonePipeBlockEntity first, FluidStack stack,
                            IFluidHandler.FluidAction action){
        if(stack.isEmpty()) return 0;
        int filled = 0;
        if(first != null) filled += first.tank.fill(stack, action);
        for(var pipe : network){
            if(filled >= stack.getAmount()) break;
            if(pipe == first) continue;
            filled += pipe.tank.fill(stack.copyWithAmount(stack.getAmount() - filled), action);
        }
        return filled;
    }

    private static FluidStack drain(List<BlackstonePipeBlockEntity> network, FluidStack stack, IFluidHandler.FluidAction action){
        if(stack.isEmpty()) return FluidStack.EMPTY;
        int drained = 0;
        for(var pipe : network){
            if(drained >= stack.getAmount()) break;
            drained += pipe.tank.drain(stack.copyWithAmount(stack.getAmount() - drained), action).getAmount();
        }
        return drained <= 0 ? FluidStack.EMPTY : stack.copyWithAmount(drained);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking){
        return containedFluidTooltip(tooltip, isPlayerSneaking, networkView);
    }

    private void contentsChanged(){
        setChanged();
        syncPending = true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries){
        super.saveAdditional(tag, registries);
        tag.put("Tank", tank.writeToNBT(registries, new CompoundTag()));
        tag.putByte("Separated", separated);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries){
        super.loadAdditional(tag, registries);
        tank.readFromNBT(registries, tag.getCompound("Tank"));
        separated = tag.getByte("Separated");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries){
        var tag = super.getUpdateTag(registries);
        tag.put("Tank", tank.writeToNBT(registries, new CompoundTag()));
        tag.putByte("Separated", separated);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket(){
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // Every pipe in a run offers the whole run's fluids, so filtered smart pipes can pick any of them
    private final class NetworkView implements IFluidHandler{
        @Override public int getTanks(){ return combined.getTanks(); }
        @Override public FluidStack getFluidInTank(int tank){
            return combined.getFluidInTank(tank).copy();
        }
        @Override public int getTankCapacity(int tank){
            var network = network();
            long space = 0;
            for(var pipe : network) space += pipe.tank.getSpace();
            return (int)Math.min(Integer.MAX_VALUE, getFluidInTank(tank).getAmount() + space);
        }
        @Override public boolean isFluidValid(int tank, FluidStack stack){ return !stack.isEmpty(); }
        @Override public int fill(FluidStack stack, FluidAction action){
            return BlackstonePipeBlockEntity.fill(network(), BlackstonePipeBlockEntity.this, stack, action);
        }
        @Override public FluidStack drain(FluidStack stack, FluidAction action){
            return BlackstonePipeBlockEntity.drain(network(), stack, action);
        }
        @Override public FluidStack drain(int amount, FluidAction action){
            var contents = contents(network());
            return amount <= 0 || contents.isEmpty() ? FluidStack.EMPTY
                    : BlackstonePipeBlockEntity.drain(network(), contents.getFirst().copyWithAmount(amount), action);
        }
    }
}
