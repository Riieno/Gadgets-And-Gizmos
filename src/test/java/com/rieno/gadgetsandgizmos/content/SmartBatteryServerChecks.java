package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.lib.power.EnergyNetwork;
import com.rieno.gadgetsandgizmos.lib.power.EnergyOutputRouter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Exercise conservation, formation, live invalidation and real cable routing in a disposable world
@EventBusSubscriber(modid = "createthrusters")
public final class SmartBatteryServerChecks{
    private static final Map<BlockPos, IEnergyStorage> PORTS = new HashMap<>();
    private static final BlockPos BASE = new BlockPos(0, 100, 0);
    private static final BlockPos SINGLE = new BlockPos(20, 100, 0);
    private static boolean running;
    private static int ticks, checks;

    @EventBusSubscriber(modid = "createthrusters", bus = EventBusSubscriber.Bus.MOD)
    public static final class CapabilitiesSetup{
        @SubscribeEvent public static void register(RegisterCapabilitiesEvent event){
            event.registerBlock(Capabilities.EnergyStorage.BLOCK,
                    (level, pos, state, entity, side) -> PORTS.get(pos), Blocks.CHEST);
        }
    }

    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!Boolean.getBoolean("gadgetsngizmos.smartBatteryChecks")) return;
        try{
            ServerLevel level = event.getServer().overworld();
            for(BlockPos pos : BlockPos.betweenClosed(BASE, BASE.offset(2, 2, 8))){
                level.getChunkAt(pos);
                level.setBlock(pos, CTBlocks.SMART_BATTERY.get().defaultBlockState()
                        .setValue(SmartVaultBlock.HORIZONTAL_AXIS, Direction.Axis.Z), 3);
            }
            level.getChunkAt(SINGLE);
            level.setBlock(SINGLE, CTBlocks.SMART_BATTERY.get().defaultBlockState(), 3);
            for(BlockPos pos : BlockPos.betweenClosed(BASE, BASE.offset(2, 2, 8))){
                var battery = (SmartBatteryBlockEntity)level.getBlockEntity(pos);
                battery.loadWithComponents(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
            }
            ((SmartBatteryBlockEntity)level.getBlockEntity(SINGLE)).loadWithComponents(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
            running = true;
        }catch(Throwable failure){ fail(event.getServer(), failure); }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        if(!running || ++ticks < 60) return;
        running = false;
        try{
            ServerLevel level = event.getServer().overworld();
            battery(level);
            outputs(level);
            cable(level, false);
            cable(level, true);
            lifecycle(level);
            if(net.neoforged.fml.ModList.get().isLoaded("powergrid")) powerGrid(level);
            com.mojang.logging.LogUtils.getLogger().info("SMART BATTERY SERVER CHECKS PASSED: {} assertions", checks);
        }catch(Throwable failure){ fail(event.getServer(), failure); }
        event.getServer().halt(false);
    }

    private static void battery(ServerLevel level){
        var member = (SmartBatteryBlockEntity)level.getBlockEntity(BASE);
        var root = (SmartBatteryBlockEntity)member.getControllerBE();
        check(root != null && root.getLongCapacity() == 5_000_000_000L, "3x3x9 formation retains 5 GFE capacity");
        check(root.receiveEnergy(Long.MAX_VALUE, true) == 5_000_000_000L && root.getLongEnergyStored() == 0,
                "Full multiblock simulations do not change energy");
        root.receiveEnergy(4_000_000_000L, false);
        check(root.getLongEnergyStored() == 4_000_000_000L, "Exact FE insertion exceeds integer capability limits");
        long total = 0;
        for(BlockPos pos : BlockPos.betweenClosed(BASE, BASE.offset(2, 2, 8))){
            total += level.getBlockEntity(pos).saveWithoutMetadata(level.registryAccess()).getLong("Energy");
        }
        check(total == root.getLongEnergyStored(), "Controller totals equal all persisted member energy");
        var capability = level.getCapability(Capabilities.EnergyStorage.BLOCK, BASE.offset(2, 2, 8), Direction.UP);
        check(capability != null && capability.getEnergyStored() == Integer.MAX_VALUE,
                "Every member exposes the same storage with bounded native FE totals");
        capability.extractEnergy(1234, false);
        check(root.getLongEnergyStored() == total - 1234, "Member capability updates the exact controller total");
        var single = (SmartBatteryBlockEntity)level.getBlockEntity(SINGLE);
        single.receiveEnergy(123456, false);
        var saved = single.saveWithoutMetadata(level.registryAccess());
        single.extractEnergy(Long.MAX_VALUE, false);
        single.loadWithComponents(saved, level.registryAccess());
        check(single.getLongEnergyStored() == 123456, "Loading member NBT invalidates cached aggregate energy");
        var before = root.getLongEnergyStored();
        long start = System.nanoTime(), sum = 0;
        for(int idx = 0; idx < 100000; idx++) sum += root.extractEnergy(123, true);
        long nanos = System.nanoTime() - start;
        check(sum == 12_300_000 && root.getLongEnergyStored() == before, "Repeated exact simulations stay pure");
        com.mojang.logging.LogUtils.getLogger().info("BATTERY SIMULATION BENCHMARK: {} ns/query", nanos / 100000);
    }

    private static void outputs(ServerLevel level){
        var battery = (SmartBatteryBlockEntity)level.getBlockEntity(SINGLE);
        var sinkPos = SINGLE.east();
        var sink = new EnergyStorage(1000, 70, 0);
        port(level, sinkPos, sink);
        var router = new EnergyOutputRouter();
        List<BlockEntity> members = List.of(battery);
        long before = battery.getLongEnergyStored();
        check(router.tick(level, members, battery.networkResources()) == 70 && sink.getEnergyStored() == 70,
                "Cached external ports retain their real per-call FE limit");
        check(router.tick(level, members, battery.networkResources()) == 0
                && battery.getLongEnergyStored() == before - 70, "Repeated member ticks do not run output twice");
        var replacement = new EnergyStorage(1000, 50, 0);
        PORTS.put(sinkPos, replacement);
        level.invalidateCapabilities(sinkPos);
        level.getServer().getWorldData().overworldData().setGameTime(level.getGameTime() + 1);
        router.tick(level, members, battery.networkResources());
        check(replacement.getEnergyStored() == 50 && sink.getEnergyStored() == 70,
                "Capability invalidation replaces a cached handler");
        level.setBlock(sinkPos, Blocks.AIR.defaultBlockState(), 3);
        level.getServer().getWorldData().overworldData().setGameTime(level.getGameTime() + 1);
        check(router.tick(level, members, battery.networkResources()) == 0,
                "A removed endpoint is unavailable immediately");
        PORTS.remove(sinkPos);
        var root = (SmartBatteryBlockEntity)((SmartBatteryBlockEntity)level.getBlockEntity(BASE)).getControllerBE();
        var sharedSink = new EnergyStorage(1000, 70, 0);
        BlockPos first = BASE.west(), second = BASE.offset(0, 0, 1).west();
        port(level, first, sharedSink);
        port(level, second, sharedSink);
        var multi = new EnergyOutputRouter();
        List<BlockEntity> all = new ArrayList<>();
        for(BlockPos pos : BlockPos.betweenClosed(BASE, BASE.offset(2, 2, 8))) all.add(level.getBlockEntity(pos));
        check(multi.tick(level, List.copyOf(all), root.networkResources()) == 140 && sharedSink.getEnergyStored() == 140,
                "Two member ports retain two transfer opportunities even when they reach the same receiver");
        level.setBlock(first, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(second, Blocks.AIR.defaultBlockState(), 3);
        PORTS.remove(first); PORTS.remove(second);
    }

    private static void lifecycle(ServerLevel level){
        var single = (SmartBatteryBlockEntity)level.getBlockEntity(SINGLE);
        var access = single.networkResources();
        check(access.getEnergyStored() > 0, "A live battery exposes stored energy before removal");
        single.setRemoved();
        check(access.getEnergyStored() == 0 && access.extractEnergy(100, false) == 0,
                "A cached capability cannot access a removed owner within the same tick");
        single.clearRemoved();
        single.onLoad();
        check(access.getEnergyStored() > 0, "Loading a retained battery restores its cached capability");
        var oldRoot = (SmartBatteryBlockEntity)((SmartBatteryBlockEntity)level.getBlockEntity(BASE)).getControllerBE();
        BlockPos removed = BASE.offset(2, 2, 8);
        long lost = level.getBlockEntity(removed).saveWithoutMetadata(level.registryAccess()).getLong("Energy");
        long before = oldRoot.getLongEnergyStored();
        level.setBlock(removed, Blocks.AIR.defaultBlockState(), 3);
        long after = 0;
        var roots = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<SmartBatteryBlockEntity, Boolean>());
        for(BlockPos pos : BlockPos.betweenClosed(BASE, BASE.offset(2, 2, 8))){
            if(level.getBlockEntity(pos) instanceof SmartBatteryBlockEntity battery){
                roots.add((SmartBatteryBlockEntity)battery.getControllerBE());
            }
        }
        for(var root : roots) if(root != null) after += root.getLongEnergyStored();
        check(after == before - lost, "Splitting a battery retains exactly the energy of surviving members");
    }

    private static void powerGrid(ServerLevel level){
        var battery = (SmartBatteryBlockEntity)level.getBlockEntity(SINGLE);
        check(com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridDeviceConnectors.connections(battery).isEmpty(),
                "A battery caches the absence of native connectors");
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("powergrid", "device_connector"));
        check(block != Blocks.AIR, "Native Power Grid device connectors are registered");
        BlockPos connector = SINGLE.north();
        level.setBlock(connector, block.defaultBlockState().setValue(
                org.patryk3211.powergrid.electricity.deviceconnector.DeviceConnectorBlock.FACING, Direction.SOUTH), 3);
        check(com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridDeviceConnectors.connections(battery).size() == 1,
                "Neighbour invalidation discovers a newly placed Power Grid connector immediately");
        long energy = battery.getLongEnergyStored();
        com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridDeviceConnectors.synchronize(battery);
        com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridDeviceConnectors.synchronize(battery);
        check(battery.getLongEnergyStored() == energy, "Repeated settlement creates no energy in an unconnected native circuit");
        level.setBlock(connector, Blocks.AIR.defaultBlockState(), 3);
        check(com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridDeviceConnectors.connections(battery).isEmpty(),
                "Removed Power Grid connectors leave no cached connection");
    }

    private static void cable(ServerLevel level, boolean pipe){
        BlockPos cablePos = new BlockPos(pipe ? 42 : 32, 100, 0);
        level.getChunkAt(cablePos);
        var source = new EnergyStorage(10000);
        var sink = new EnergyStorage(10000, 500, 0);
        source.receiveEnergy(10000, false);
        port(level, cablePos.west(), source);
        port(level, cablePos.east(), sink);
        var block = pipe ? CTBlocks.BLACKSTONE_PIPE.get() : CTBlocks.ANDESITE_CABLE.get();
        level.setBlock(cablePos, block.defaultBlockState()
                .setValue(PipeBlock.WEST, true).setValue(PipeBlock.EAST, true), 3);
        var cable = (AndesiteCableBlockEntity)level.getBlockEntity(cablePos);
        var view = cable.getEnergyView(Direction.WEST);
        check(view.receiveEnergy(100, true) == 100 && sink.getEnergyStored() == 0,
                "Cable simulation changes no external storage");
        check(com.rieno.gadgetsandgizmos.lib.power.EnergyTransfer.transfer(source, view) == 500
                && sink.getEnergyStored() == 500 && source.getEnergyStored() == 9500,
                "Real conductor transfers preserve sided source exclusion and conservation");
        var replacement = new EnergyStorage(10000, 250, 0);
        PORTS.put(cablePos.east(), replacement);
        level.invalidateCapabilities(cablePos.east());
        check(com.rieno.gadgetsandgizmos.lib.power.EnergyTransfer.transfer(source, view) == 250
                && replacement.getEnergyStored() == 250 && sink.getEnergyStored() == 500,
                "Conductor topology keeps capabilities live after invalidation");
        int[] discoveries = {0};
        var rules = new EnergyNetwork.Connections(){
            @Override public boolean conductor(net.minecraft.world.level.block.state.BlockState state){
                discoveries[0]++;
                return state.getBlock() instanceof AndesiteCableBlock;
            }
            @Override public boolean connected(net.minecraft.world.level.block.state.BlockState state, Direction side){
                return AndesiteCableBlock.isConnected(state, side);
            }
        };
        var network = EnergyNetwork.get(level, cablePos, rules);
        int before = discoveries[0];
        for(int idx = 0; idx < 1000; idx++){
            EnergyNetwork.get(level, cablePos, rules).receive(cablePos, Direction.WEST, 10, true);
        }
        check(discoveries[0] == before, "Repeated conductor simulations never rediscover unchanged block topology");
        EnergyNetwork.invalidate(level);
        check(network.receive(cablePos, Direction.WEST, 10, true) == 0,
                "Invalidated conductor snapshots cannot keep routing through retained references");
        level.setBlock(cablePos.east(), Blocks.AIR.defaultBlockState(), 3);
        check(view.receiveEnergy(100, true) == 0, "Removing a cable endpoint invalidates its topology");
        EnergyNetwork.invalidate(level);
        PORTS.remove(cablePos.east()); PORTS.remove(cablePos.west());
    }

    private static void port(ServerLevel level, BlockPos pos, IEnergyStorage storage){
        level.getChunkAt(pos);
        PORTS.put(pos.immutable(), storage);
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
        level.invalidateCapabilities(pos);
    }

    private static void check(boolean value, String message){
        if(!value) throw new AssertionError(message);
        checks++;
    }

    private static void fail(net.minecraft.server.MinecraftServer server, Throwable failure){
        com.mojang.logging.LogUtils.getLogger().error("SMART BATTERY SERVER CHECKS FAILED", failure);
        running = false;
        server.halt(false);
    }
}
