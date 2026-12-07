package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.registry.CTItems;
import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import java.util.ArrayList;
import java.util.List;

// Real registered block entities, capabilities and ticking in an isolated world.
@EventBusSubscriber(modid = "createthrusters")
public final class ThrusterMultiblockServerChecks{
    private static ThrusterBlockEntity fuel, beam;
    private static ThrusterBlockEntity fuelMember;
    private static net.neoforged.neoforge.fluids.capability.IFluidHandler cachedFluid;
    private static List<ThrusterBlockEntity> beamMembers;
    private static int phase, checks, fuelBefore, energyBefore, feCost;
    private static double expectedFluid;
    private static ThrusterBlockEntity gateA, gateB;
    private static net.neoforged.neoforge.fluids.capability.IFluidHandler gateInput;
    private static long gateChangedAt;

    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!Boolean.getBoolean("gadgetsngizmos.thrusterMultiblockChecks")) return;
        var server = event.getServer();
        try{
            var level = server.overworld();
            level.setChunkForced(0,0,true);
            for(int x=0;x<13;x++) for(int y=100;y<104;y++) for(int z=0;z<13;z++){
                level.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),3);
            }
            check(!CTConfigs.SERVER.thrusterMultiblocksEnabled.get(),"Thruster multiblocks are disabled by default");
            gateA = place(level,new BlockPos(9,100,12),false);
            gateB = place(level,new BlockPos(10,100,12),false);
            check(gateA.getClusterSize() == 1 && gateB.getClusterController() == gateB,"Adjacent thrusters remain independent when disabled");
            gateA.setThrottle(.2F); gateB.setThrottle(.8F);
            check(Math.abs(gateA.getAppliedThrottle()-.2F) < 1E-5 && Math.abs(gateB.getAppliedThrottle()-.8F) < 1E-5,"Disabled neighbours have independent controls");
            gateA.getFuelTank().fill(new FluidStack(Fluids.LAVA,5000),FluidAction.EXECUTE);
            gateB.getFuelTank().fill(new FluidStack(Fluids.LAVA,3000),FluidAction.EXECUTE);
            CTConfigs.SERVER.thrusterMultiblocksEnabled.set(true);
            ThrusterMultiblocks.refresh(gateA);
            check(gateA.getClusterSize() == 2 && gateB.getClusterController() == gateA,"Enabling the config forms the existing adjacent pair");
            gateInput = level.getCapability(Capabilities.FluidHandler.BLOCK,gateB.getBlockPos(),Direction.DOWN);
            check(gateInput != null && gateInput.getTankCapacity(0) == 32000,"Enabled pair shares its capacity");
            CTConfigs.SERVER.thrusterMultiblocksEnabled.set(false);
            ThrusterMultiblocks.refresh(gateB);
            check(gateA.getClusterSize() == 1 && gateB.getClusterSize() == 1 && gateInput.getTankCapacity(0) == 16000,"Disabling splits existing groups and cached resource inputs");
            check(gateA.getFuelTank().getFluidAmount()+gateB.getFuelTank().getFluidAmount() == 8000,"Disabling preserves all physical fuel without duplication");
            CTConfigs.SERVER.thrusterMultiblocksEnabled.set(true);
            ThrusterMultiblocks.refresh(gateA);
            var cube = new ArrayList<ThrusterBlockEntity>();
            var origin = new BlockPos(2,100,2);
            for(int x=0;x<3;x++) for(int y=0;y<3;y++) for(int z=0;z<3;z++) cube.add(place(level,origin.offset(x,y,z),false));
            ThrusterMultiblocks.changed(cube.getFirst());
            var root = cube.getFirst().getClusterController();
            check(cube.stream().allMatch(member -> member.getClusterSize() == 27 && member.getClusterController() == root),"Filled cube shares one controller");
            var outlined = com.rieno.gadgetsandgizmos.lib.multiblock.MultiblockOutlineTargets.positions(level,cube.getLast().getBlockPos());
            check(outlined.size() == 27 && outlined.contains(origin) && outlined.contains(origin.offset(2,2,2)),"The generic linker resolver outlines all members when any thruster is selected");
            var player = FakePlayerFactory.getMinecraft(level);
            check(cube.stream().allMatch(member -> ((ThrusterMenu)member.createMenu(1,player.getInventory(),player)).contentHolder == root),"Every part opens the same configuration menu");
            cube.getLast().setThrottle(.6F);
            check(cube.stream().allMatch(member -> Math.abs(member.getAppliedThrottle()-.6F) < 1E-5),"Computer commands at any member control the cube");
            cube.getLast().setControlMode(ThrusterBlockEntity.ControlMode.REDSTONE);
            level.setBlock(origin.offset(3,1,1),Blocks.REDSTONE_BLOCK.defaultBlockState(),3);
            root.updateSignal();
            check(cube.stream().allMatch(member -> member.getAppliedThrottle() == 1F),"Powering an edge member powers the whole cube");
            root.setEnabled(false);
            check(cube.stream().noneMatch(ThrusterBlockEntity::isEnabled),"The shared enabled setting reaches all members");
            level.setBlock(origin.offset(1,1,1),Blocks.AIR.defaultBlockState(),3);
            ThrusterMultiblocks.changed(root);
            check(cube.stream().filter(member -> !member.isRemoved()).allMatch(member -> member.getClusterSize() < 27),"A hole splits the cube into filled rectangles");
            place(level,origin.offset(1,1,1),false);
            ThrusterMultiblocks.changed(root);
            check(root.getClusterSize() == 27,"Refilling the hole reforms the cube");
            level.setBlock(origin,Blocks.AIR.defaultBlockState(),3);
            check(!cube.getLast().isEnabled(),"Controller promotion retains the shared configuration");

            fuel = place(level,new BlockPos(9,100,2),false);
            fuelMember = place(level,new BlockPos(10,100,2),false);
            ThrusterMultiblocks.changed(fuel);
            cachedFluid = level.getCapability(Capabilities.FluidHandler.BLOCK,fuelMember.getBlockPos(),Direction.DOWN);
            check(cachedFluid != null && cachedFluid.fill(new FluidStack(Fluids.LAVA,5000),FluidAction.EXECUTE) == 5000,"Any member accepts shared fluid input");
            check(fuel.getFuelTank().getCapacity() == 32000,"Fuel storage scales by member count");
            fuel.setThrottle(.5F);
            check(Math.abs(fuel.getClusterThrust()-2*fuel.getThrust()) < 1E-6,"Total thrust is exactly the sum of the member forces");
            var tooltip = new ArrayList<net.minecraft.network.chat.Component>();
            fuelMember.addToGoggleTooltip(tooltip,false);
            var liftText = com.rieno.gadgetsandgizmos.util.CTPropulsionTelemetry.liftComponent(fuel.getLiftCapacity()*2).getString();
            check(tooltip.stream().anyMatch(line -> line.getString().contains(liftText)),"The member tooltip reports total multiblock lift");
            check(Math.abs(fuel.getClusterPlumeScale()-Math.cbrt(2)) < 1E-6,"Plume reach increases with group size");
            var actuatorFactory = ShipControlModuleRuntime.class.getDeclaredMethod("actuatorFor",net.minecraft.world.level.block.entity.BlockEntity.class);
            actuatorFactory.setAccessible(true);
            var actuator = actuatorFactory.invoke(null,fuel);
            check(actuator != null && actuatorFactory.invoke(null,fuelMember) == null,"Ship control binds one actuator per shared throttle group");
            var capacity = actuator.getClass().getDeclaredMethod("theoreticalMaxThrust"); capacity.setAccessible(true);
            check(Math.abs((double)capacity.invoke(actuator)-2*fuel.getAvailableMaximumScaledThrust()) < 1E-6,"Ship control sees the combined force capacity");
            var forcePosition = actuator.getClass().getDeclaredMethod("localForcePosition"); forcePosition.setAccessible(true);
            check(((net.minecraft.world.phys.Vec3)forcePosition.invoke(actuator)).distanceTo(new net.minecraft.world.phys.Vec3(10,100.5,2.5)) < 1E-6,"Ship control allocates group force at its physical centroid");
            fuel.setThrottle(0);

            var a = place(level,new BlockPos(9,100,6),true);
            var b = place(level,new BlockPos(10,100,6),true);
            ThrusterMultiblocks.changed(a);
            beam = a.getClusterController(); beamMembers = List.of(a,b);
            var input = level.getCapability(Capabilities.EnergyStorage.BLOCK,b.getBlockPos(),Direction.DOWN);
            check(input != null && input.receiveEnergy(1_000_000,false) > 0,"Every focused member accepts FE");
            check(beam.getEnergyStorage().getMaxEnergyStored() == 2*com.rieno.gadgetsandgizmos.config.CTConfigs.COMMON.focusedModeFeCapacity.get(),"FE capacity includes every member");
            check(beam.getItemInventory().isItemValid(ThrusterBlockEntity.SLOT_SOLID_FUEL,new ItemStack(AllItems.CREATIVE_BLAZE_CAKE.get())),"Focused inventory accepts Create's creative cake");
            check(!beam.getItemInventory().isItemValid(ThrusterBlockEntity.SLOT_SOLID_FUEL,new ItemStack(AllItems.BLAZE_CAKE.get())),"Finite cakes do not provide infinite FE");
            var stockA = place(level,new BlockPos(9,100,10),false);
            stockA.getItemInventory().insertItem(ThrusterBlockEntity.SLOT_SOLID_FUEL,new ItemStack(AllItems.BLAZE_CAKE.get(),4),false);
            var stockPos = new BlockPos(10,100,10);
            level.setBlock(stockPos,CTBlocks.THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING,Direction.EAST),3);
            var stockB = (ThrusterBlockEntity)level.getBlockEntity(stockPos);
            stockB.getItemInventory().insertItem(ThrusterBlockEntity.SLOT_SOLID_FUEL,new ItemStack(AllItems.BLAZE_CAKE.get(),7),false);
            var oldActuator = actuatorFactory.invoke(null,stockB);
            // Match the facing only after both physical inventories have their own stock.
            level.setBlock(stockPos,stockB.getBlockState().setValue(ThrusterBlock.FACING,Direction.UP),3);
            ThrusterMultiblocks.changed(stockA);
            var available = oldActuator.getClass().getMethod("isAvailable"); available.setAccessible(true);
            check(!(boolean)available.invoke(oldActuator),"Existing per-member ship actuators retire when their throttle joins a group");
            var physicalB = new net.neoforged.neoforge.items.ItemStackHandler(4);
            physicalB.deserializeNBT(level.registryAccess(),stockB.saveWithFullMetadata(level.registryAccess()).getCompound("ThrusterInventory"));
            check(physicalB.getStackInSlot(ThrusterBlockEntity.SLOT_SOLID_FUEL).getCount() == 7,"Second physical inventory retains its own stock before extraction");
            check(stockA.getClusterSize() == 2 && stockB.getClusterController() == stockA,"Both stocked members form one fuel group");
            var sharedMenu = (ThrusterMenu)stockA.createMenu(2,player.getInventory(),player);
            check(sharedMenu.quickMoveStack(player,ThrusterBlockEntity.SLOT_SOLID_FUEL).getCount() == 4,"Shift-click extracts the visible physical fuel stack");
            check(stockA.getItemInventory().getStackInSlot(ThrusterBlockEntity.SLOT_SOLID_FUEL).getCount() == 7,"Shift-click cannot erase the next member's stored fuel; remaining=" + stockA.getItemInventory().getStackInSlot(ThrusterBlockEntity.SLOT_SOLID_FUEL).getCount());
            var saved = beam.saveWithFullMetadata(level.registryAccess());
            check(!saved.getCompound("ThrusterInventory").isEmpty(),"Physical lens and resources are saved");
            phase = 1;
        }catch(Throwable failure){ fail(server,failure); }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        if(phase == 0) return;
        var server = event.getServer();
        try{
            if(phase == 1){
                fuel.setThrottle(.5F); beam.setThrottle(.5F);
                fuelBefore = fuel.getFuelTank().getFluidAmount();
                energyBefore = beam.getEnergyStorage().getEnergyStored();
                expectedFluid = fuel.getEstimatedFuelConsumptionMbPerTick(.5F);
                feCost = 2*(int)Math.max(1,com.rieno.gadgetsandgizmos.config.CTConfigs.COMMON.focusedModeFePerTick.get()*.5);
                phase++;
            }else if(phase == 2){
                check(Math.abs(fuelBefore-fuel.getFuelTank().getFluidAmount()-expectedFluid) < 1,"One tick consumes the exact aggregate fluid budget, with fractional carry");
                check(energyBefore-beam.getEnergyStorage().getEnergyStored() == feCost,"One tick consumes aggregate FE exactly once");
                int after = beam.getEnergyStorage().getEnergyStored();
                for(var member : beamMembers) member.tick();
                check(beam.getEnergyStorage().getEnergyStored() == after,"Repeated member ticks in the same game tick cannot double-charge FE");
                beam.getItemInventory().insertItem(ThrusterBlockEntity.SLOT_SOLID_FUEL,new ItemStack(AllItems.CREATIVE_BLAZE_CAKE.get()),false);
                phase++;
            }else if(phase == 3){
                check(beam.isActive() && beam.hasInfiniteSolidFuel(),"A creative cake powers the focused group indefinitely");
                check(beam.getEnergyStorage().getEnergyStored() == beam.getEnergyStorage().getMaxEnergyStored(),"Creative FE is reported as a full buffer");
                check(beam.getFocusInput().extractEnergy(1000,false) == 0 && !beam.getFocusInput().canExtract(),"Creative FE cannot be exported");
                beam.getItemInventory().extractItem(ThrusterBlockEntity.SLOT_SOLID_FUEL,64,false);
                phase++;
            }else if(phase == 4){
                check(!beam.hasInfiniteSolidFuel() && beam.getEnergyStorage().getEnergyStored() < beam.getEnergyStorage().getMaxEnergyStored(),"Removing the cake restores finite stored FE");
                var member = beamMembers.getLast();
                var cachedInput = member.getFocusInput();
                server.overworld().setBlock(beam.getBlockPos(),Blocks.AIR.defaultBlockState(),3);
                ThrusterMultiblocks.changed(member);
                check(member.getClusterSize() == 1 && cachedInput.getMaxEnergyStored() == member.getEnergyStorage().getMaxEnergyStored(),"Cached FE input follows controller promotion after a split");
                server.overworld().setBlock(fuel.getBlockPos(),Blocks.AIR.defaultBlockState(),3);
                check(cachedFluid.getTankCapacity(0) == 16000 && fuelMember.getClusterSize() == 1,"Cached fluid connections follow controller promotion after a split");
                CTConfigs.SERVER.thrusterMultiblocksEnabled.set(false);
                gateChangedAt = server.overworld().getGameTime(); phase = 5;
            }else if(phase == 5 && server.overworld().getGameTime()-gateChangedAt > 25){
                check(gateA.getClusterSize() == 1 && gateB.getClusterController() == gateB && gateInput.getTankCapacity(0) == 16000,"Normal server ticking applies a disabled config without block edits or reloads");
                com.mojang.logging.LogUtils.getLogger().info("THRUSTER MULTIBLOCK SERVER CHECKS PASSED: {} assertions",checks);
                phase = 0; server.halt(false);
            }
        }catch(Throwable failure){ fail(server,failure); }
    }

    private static ThrusterBlockEntity place(ServerLevel level, BlockPos pos, boolean focused){
        level.setBlock(pos,CTBlocks.THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING,Direction.UP),3);
        var member = (ThrusterBlockEntity)level.getBlockEntity(pos);
        if(focused) member.getItemInventory().insertItem(ThrusterBlockEntity.SLOT_LENS,new ItemStack(CTItems.THRUSTER_LENSE.get()),false);
        return member;
    }

    private static void check(boolean condition, String message){
        checks++;
        if(!condition) throw new AssertionError(message);
    }
    private static void fail(net.minecraft.server.MinecraftServer server, Throwable failure){
        failure.printStackTrace(); phase = 0;
        com.mojang.logging.LogUtils.getLogger().error("THRUSTER MULTIBLOCK SERVER CHECKS FAILED");
        server.halt(false);
    }
}
