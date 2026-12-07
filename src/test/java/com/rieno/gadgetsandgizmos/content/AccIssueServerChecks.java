package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.compat.numismatics.NumismaticsDataAdapter;
import com.rieno.gadgetsandgizmos.lib.graph.GraphValue;
import com.rieno.gadgetsandgizmos.lib.inventory.ResourceRouting;
import com.rieno.gadgetsandgizmos.lib.probe.BlockEntityDataAdapterRegistry;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermissionManager;
import com.rieno.gadgetsandgizmos.lib.util.DeferredWorkScheduler;
import com.rieno.gadgetsandgizmos.lib.util.ReflectionMethods;
import com.rieno.gadgetsandgizmos.lib.view.ViewRig;
import com.rieno.gadgetsandgizmos.lib.view.ViewRaycast;
import com.rieno.gadgetsandgizmos.lib.worker.*;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.lang.reflect.*;
import java.util.*;

// Check registered shops, storage capabilities and asynchronous native recipe planning on a real server
@EventBusSubscriber(modid = "createthrusters")
public final class AccIssueServerChecks{
    private static int checks, ticks;
    private static boolean running;
    private static final WorkerRecipeLookup LOOKUP = new WorkerRecipeLookup();
    private static final UUID REQUEST = UUID.randomUUID();

    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!Boolean.getBoolean("gadgetsngizmos.accIssueChecks")) return;
        try{
            var level = event.getServer().overworld();
            boolean numismatics = net.neoforged.fml.ModList.get().isLoaded("numismatics");
            check(numismatics == Boolean.getBoolean("gadgetsngizmos.numismaticsExpected"), "The requested optional-mod scenario is loaded");
            if(numismatics){ vendor(level); resourceSales(level); }
            camera(level); rcs(level); permissions(event.getServer());
            running = true;
        }catch(Throwable error){ fail(event.getServer(), error); }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        if(!running) return;
        try{
            if(++ticks > 1200) throw new AssertionError("Native worker recipe planning did not finish");
            var level = event.getServer().overworld();
            var source = WorkerRecipeCatalog.deferredSource(level);
            Map<WorkerResourceKey, Long> stock = Map.of(item("minecraft:oak_log"), 2L, item("create:andesite_alloy"), 2L,
                    item("minecraft:iron_axe"), 1L);
            LOOKUP.invalidateCompleted();
            var result = LOOKUP.planFromStock(DeferredWorkScheduler.forServer(event.getServer()), source,
                    item("create:andesite_casing"), 2, stock, null,
                    new WorkerRecipeLookup.RequestContext(REQUEST, ticks),
                    (recipe, scheduler) -> recipe.operation() == WorkerRecipePlan.Operation.WORKER_CRAFTING,
                    plan -> plan.operation() == WorkerRecipePlan.Operation.WORKER_CRAFTING, plan -> true, plan -> 0,
                    (recipe, idx) -> WorkerRecipeCatalog.reusableToolCredit(recipe, idx, stock));
            check(result.chain().executable(), "Native Create casing recipes form an executable worker chain: " + result.failure());
            check(result.chain().steps().stream().anyMatch(step -> step.plan().processorType().equals(WorkerRecipeCatalog.WORLD_AXE_STRIP)),
                    "The native worker chain includes axe stripping");
            check(result.chain().steps().stream().anyMatch(step -> step.plan().processorType().equals(WorkerRecipeCatalog.WORLD_ITEM_APPLICATION)),
                    "The native worker chain includes applying andesite alloy");
            running = false; LOOKUP.clear();
            com.mojang.logging.LogUtils.getLogger().info("ACC ISSUE SERVER CHECKS PASSED: {} assertions in {} ticks", checks, ticks);
            event.getServer().halt(false);
        }catch(DeferredWorkScheduler.Pending pending){}
        catch(Throwable error){ fail(event.getServer(), error); }
    }

    private static void vendor(ServerLevel level) throws Exception{
        var vendor = place(level, new BlockPos(0, 80, 0), block("numismatics:vendor"));
        check(BlockEntityDataAdapterRegistry.writableData(vendor).containsKey("price"), "Vendor Set Data exposes price");
        check(BlockEntityDataAdapterRegistry.write(vendor, "price", GraphValue.number(1234)), "Vendor accepts a programmatic sale price");
        check(BlockEntityDataAdapterRegistry.read(vendor, "price").asNumber() == 1234, "Vendor Get Data reports the exact native total");
        check(!BlockEntityDataAdapterRegistry.write(vendor, "price", GraphValue.number(-1)), "Invalid native prices are rejected");
        check(BlockEntityDataAdapterRegistry.write(vendor, "sale_product", GraphValue.string("minecraft:stone")), "A vendor ghost filter can be configured");
        check(BlockEntityDataAdapterRegistry.write(vendor, "sale_amount", GraphValue.number(4)), "Vendor sale quantity can be configured");
        CompoundTag saved = vendor.saveWithoutMetadata(level.registryAccess());
        vendor.loadWithComponents(saved, level.registryAccess());
        check(BlockEntityDataAdapterRegistry.read(vendor, "price").asNumber() == 1234, "The programmatic native price survives NBT reload");
    }

    private static void resourceSales(ServerLevel level) throws Exception{
        var energy = salepoint(level, new BlockPos(4, 80, 0), "ENERGY");
        check(BlockEntityDataAdapterRegistry.write(energy, "sale_amount", GraphValue.number(1000)), "FE sale units are configurable through Set Data");
        var battery = (SmartBatteryBlockEntity)place(level, new BlockPos(8, 80, 0), CTBlocks.SMART_BATTERY.get());
        var input = level.getCapability(Capabilities.EnergyStorage.BLOCK, energy.getBlockPos(), null);
        check(input != null, "A real Numismatics energy salepoint exposes an FE stock input without Create Addition");
        check(battery.getEnergyHandler().receiveEnergy(10000, false) == 10000, "Smart battery accepts source FE");
        int moved = ResourceRouting.moveEnergy(new ResourceRouting.Pool(List.of(), List.of(), List.of(battery.getEnergyHandler())),
                new ResourceRouting.Pool(List.of(), List.of(), List.of(input)), 4000);
        check(moved == 4000 && input.getEnergyStored() == 4000, "Smart storage routes exact FE amounts into the native shop buffer");
        check(input.extractEnergy(1000, false) == 0 && input.getEnergyStored() == 4000, "Shop stock cannot be extracted without the purchase path");
        var state = call(energy, "getSalepointState");
        var units = (List<?>)call(state, "removeBufferEnergyForPurchase");
        check(((Number)call(units.getFirst(), "getAmount")).longValue() == 1000 && input.getEnergyStored() == 3000,
                "The native purchase path transfers exactly the configured FE unit");

        var fluid = salepoint(level, new BlockPos(12, 80, 0), "FLUID");
        check(BlockEntityDataAdapterRegistry.write(fluid, "sale_fluid", GraphValue.string("minecraft:water")), "A native fluid sale filter can be configured");
        check(BlockEntityDataAdapterRegistry.write(fluid, "sale_amount", GraphValue.number(250)), "Fluid sale units use millibuckets");
        var tank = (SmartTankBlockEntity)place(level, new BlockPos(16, 80, 0), CTBlocks.SMART_TANK.get());
        var fluidInput = level.getCapability(Capabilities.FluidHandler.BLOCK, fluid.getBlockPos(), null);
        check(fluidInput != null, "A real Numismatics fluid salepoint exposes its stock input");
        check(tank.getFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE) == 1000,
                "Smart tank accepts source fluid");
        moved = ResourceRouting.moveFluids(new ResourceRouting.Pool(List.of(), List.of(tank.getFluidHandler()), List.of()),
                new ResourceRouting.Pool(List.of(), List.of(fluidInput), List.of()), stack -> true, 750);
        check(moved == 750 && fluidInput.getFluidInTank(0).getAmount() == 750, "Smart storage routes exact fluid amounts into native sale stock");
        check(fluidInput.drain(250, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "Fluid stock cannot be drained without a purchase");
        state = call(fluid, "getSalepointState");
        units = (List<?>)call(state, "removeBufferFluidForPurchase");
        check(((Number)call(units.getFirst(), "getAmount")).longValue() == 250 && fluidInput.getFluidInTank(0).getAmount() == 500,
                "The native purchase path transfers the configured fluid quantity");
        check(!BlockEntityDataAdapterRegistry.write(fluid, "sale_fluid", GraphValue.string("minecraft:lava"))
                && fluidInput.getFluidInTank(0).getAmount() == 500, "Changing a stocked fluid type cannot delete or replace paid inventory");

        var items = salepoint(level, new BlockPos(20, 80, 0), "ITEM");
        check(BlockEntityDataAdapterRegistry.write(items, "sale_product", GraphValue.string("minecraft:stone")), "Native item salepoints expose their product filter");
        var itemInput = level.getCapability(Capabilities.ItemHandler.BLOCK, items.getBlockPos(), null);
        check(itemInput != null && itemInput.insertItem(0, new ItemStack(Blocks.STONE, 6), false).isEmpty(), "Item salepoint buffers accept normal storage transfers");
        check(itemInput.extractItem(0, 6, false).isEmpty(), "Item sale stock also remains reserved for paid purchases");
    }

    private static BlockEntity salepoint(ServerLevel level, BlockPos pos, String kind) throws Exception{
        var shop = place(level, pos, block("numismatics:salepoint"));
        Class<?> types = Class.forName("dev.ithundxr.createnumismatics.content.salepoint.states.SalepointTypes");
        Object type = types.getField(kind).get(null);
        Object state = call(type, "create"); call(state, "init");
        Class<?> wrapper = Class.forName("dev.ithundxr.createnumismatics.content.salepoint.SalepointBlockEntity$SalepointStateWrapper");
        var constructor = wrapper.getDeclaredConstructors()[0]; constructor.setAccessible(true);
        Object wrapped = constructor.newInstance(state, new BlockPos(0, 0, 1));
        Method serialize = ReflectionMethods.find(wrapper, "serialize", 1);
        CompoundTag tag = shop.saveWithoutMetadata(level.registryAccess());
        tag.put("SalepointState", (CompoundTag)serialize.invoke(wrapped, level.registryAccess()));
        shop.loadWithComponents(tag, level.registryAccess());
        level.invalidateCapabilities(pos);
        check(new NumismaticsDataAdapter().read(shop, "sale_type").asString().equals(kind.toLowerCase(Locale.ROOT)), "Native salepoint state loads as " + kind);
        return shop;
    }

    private static void camera(ServerLevel level){
        var camera = (CameraBlockEntity)place(level, new BlockPos(24, 80, 0), CTBlocks.CAMERA.get());
        var filter = new ViewRaycast.Filter(Set.of(), false);
        camera.configure(64, 20, filter, ViewRig.Mode.LOCKED, ViewRig.Orientation.LOCAL, 0, 0);
        camera.setViewControlled(true); camera.controlView(30, -20, 0);
        var aim = camera.viewAim(); camera.setViewControlled(false);
        camera.configure(64, 20, filter, ViewRig.Mode.LOCKED, ViewRig.Orientation.LOCAL, 0, 0);
        check(camera.viewAim().equals(aim), "Unchanged graph defaults preserve the camera's last player aim");
    }

    private static void rcs(ServerLevel level){
        var rcs = (RcsThrusterBlockEntity)place(level, new BlockPos(28, 80, 0), CTBlocks.RCS_THRUSTER.get());
        rcs.setSpeed(256);
        for(Direction nozzle : Direction.Plane.HORIZONTAL) rcs.setControllerThrottle(nozzle, "checks", 1);
        check(Math.abs(rcs.calculateStressApplied() * 256 - 128) < 1E-6, "Registered RCS blocks demand 128 SU with four full nozzles at 256 RPM");
        rcs.setControllerThrottle(Direction.NORTH, "checks", .5F); rcs.setSpeed(128);
        check(Math.abs(rcs.calculateStressApplied() * 128 - 56) < 1E-6, "Registered RCS stress follows individual throttle and shaft speed");
    }

    private static void permissions(net.minecraft.server.MinecraftServer server){
        UUID ship = UUID.randomUUID(), owner = UUID.randomUUID(), visitor = UUID.randomUUID();
        var manager = ShipPermissionManager.get(server);
        check(manager.claim(ship, owner) && manager.setOpen(ship, owner, false), "A test ship can be claimed and locked");
        check(manager.setPublic(ship, owner, ShipPermission.NUMISMATICS_SHOP, true), "The owner can enable public shop access");
        check(manager.allows(ship, visitor, ShipPermission.NUMISMATICS_SHOP)
                && !manager.allows(ship, visitor, ShipPermission.INTERACT) && !manager.allows(ship, visitor, ShipPermission.DESTROY),
                "Visitors can shop while interaction and destruction remain locked");
        check(!manager.setPublic(ship, visitor, ShipPermission.INTERACT, true), "Visitors cannot escalate public permissions");
    }

    private static Block block(String id){ var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); check(block != Blocks.AIR, "Block is registered: " + id); return block; }
    private static BlockEntity place(ServerLevel level, BlockPos pos, Block block){
        level.getChunkAt(pos); level.setBlock(pos, block.defaultBlockState(), 3);
        var entity = level.getBlockEntity(pos); check(entity != null, "Block entity exists: " + pos);
        if(entity instanceof SmartBlockEntity smart) smart.initialize();
        return entity;
    }
    private static WorkerResourceKey item(String id){ return new WorkerResourceKey(WorkerResourceType.ITEM, ResourceLocation.parse(id)); }
    private static Object call(Object target, String name, Object... args) throws Exception{
        Method method = ReflectionMethods.find(target.getClass(), name, args.length);
        if(method == null) throw new NoSuchMethodException(target.getClass().getName() + "." + name);
        return method.invoke(target, args);
    }
    private static void check(boolean passed, String message){ if(!passed) throw new AssertionError(message); checks++; }
    private static void fail(net.minecraft.server.MinecraftServer server, Throwable error){
        running = false; LOOKUP.clear();
        com.mojang.logging.LogUtils.getLogger().error("ACC ISSUE SERVER CHECKS FAILED", error);
        server.halt(false);
    }
}
