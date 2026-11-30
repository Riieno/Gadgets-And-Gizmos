package com.rieno.gadgetsandgizmos.content;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;

import java.util.List;
import java.util.Map;

// Check the registered slab geometry used by partial mounts and each order of the controller stack
public final class AccDisplayStackChecks{
    public static void main(String[] args){
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ((net.minecraft.core.MappedRegistry<net.minecraft.world.level.block.Block>)BuiltInRegistries.BLOCK).unfreeze();
        var slab = new AccDisplaySlabBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
        Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("createthrusters", "display_stack_check"), slab);
        var computer = new AdvancedContraptionControllerBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
        Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("createthrusters", "computer_stack_check"), computer);
        var compute = new ComputeModuleBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
        Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("createthrusters", "compute_monitor_check"), compute);
        var plane = new ContraptionNetworkLinkerPlaneBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
        Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("createthrusters", "plane_monitor_check"), plane);
        BuiltInRegistries.BLOCK.freeze();
        int checks = 0;
        var bottom = slab.defaultBlockState().setValue(AccDisplayBlock.Y_ALIGNMENT, AccDisplayBlock.Alignment.NEGATIVE);
        for(int offset = 0; offset < 16; offset++){
            var state = bottom.setValue(AccDisplaySlabBlock.MOUNT_OFFSET, offset);
            var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            check(Math.abs(shape.min(net.minecraft.core.Direction.Axis.Y) - offset / 16D) < .000001,
                    "Mounted display shape starts at the exact clicked pixel");
            check(slab.computerMountHeight(state) == offset + 8, "ACC placement uses the display's actual top");
            checks += 2;
        }
        var upper = bottom.setValue(AccDisplaySlabBlock.MOUNT_OFFSET, 8);
        check(slab.computerMountHeight(upper) == 16 && slab.preservesControlModule(upper),
                "SCM or compute below the display fills one cell and retains its carrier");
        check(slab.computerMountHeight(bottom) == 8 && slab.connectsComputerStack(bottom),
                "A half display beneath the ACC continues the module stack");
        var packed = bottom.setValue(AccDisplaySlabBlock.TOP_COMPONENT, true);
        check(slab.computerMountHeight(packed) == 16 && slab.preservesControlModule(packed),
                "SCM or compute above the display fills the free upper half");
        check(packed.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).max(net.minecraft.core.Direction.Axis.Y) == 1,
                "A packed display owns the full collision cell");
        check(bottom.getRenderShape() == RenderShape.MODEL && upper.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED,
                "Ordinary slabs retain baked rendering while packed slabs render their live components");
        checks += 5;
        check(slab.hasDynamicShape(), "Slab collisions resolve the live backing instead of an empty cached shape");
        check(computer.hasDynamicShape(), "ACC collisions include the live embedded display");
        check(AnalogueContraptionControllerBlock.isClickedMissingSlabHalf(bottom, net.minecraft.core.Direction.UP)
                && !AnalogueContraptionControllerBlock.isClickedMissingSlabHalf(bottom, net.minecraft.core.Direction.DOWN),
                "ACC placement selects the free half above a display slab");
        check(!AnalogueContraptionControllerBlock.isEmbeddableHalfSlab(upper),
                "A full packed display places the ACC in the next cell");
        checks += 4;
        checks += meshWorkerChecks(bottom, upper, packed);
        checks += computeMonitorClearance(compute, plane);
        System.out.println("ACC display stack checks passed: " + checks + " assertions");
    }
    private static int meshWorkerChecks(net.minecraft.world.level.block.state.BlockState bottom,
            net.minecraft.world.level.block.state.BlockState upper, net.minecraft.world.level.block.state.BlockState packed){
        var backing = new net.minecraft.nbt.CompoundTag();
        backing.put("MountedBacking", net.minecraft.nbt.NbtUtils.writeBlockState(Blocks.OAK_SLAB.defaultBlockState()));
        // Include display-only data so geometry extraction cannot rely on loading a display block entity.
        backing.putString("id", "not_registered:display");
        var host = new PassiveHost();
        var world = new net.minecraft.world.level.BlockGetter(){
            @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos){ return host; }
            @Override public net.minecraft.world.level.block.state.BlockState getBlockState(BlockPos pos){ return Blocks.CHEST.defaultBlockState(); }
            @Override public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos){ return net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState(); }
            @Override public int getHeight(){ return 384; }
            @Override public int getMinBuildHeight(){ return -64; }
        };
        var cpuBelow = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.snapshot(upper, backing, net.minecraft.world.phys.Vec3.ZERO);
        var cpuAbove = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.snapshot(packed, backing, net.minecraft.world.phys.Vec3.ZERO);
        var nestedData = new net.minecraft.nbt.CompoundTag();
        nestedData.put("MountedBacking", net.minecraft.nbt.NbtUtils.writeBlockState(bottom));
        nestedData.put("MountedBackingEntity", backing.copy());
        var nested = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.snapshot(upper, nestedData, net.minecraft.world.phys.Vec3.ZERO);
        var registry = java.util.concurrent.Executors.newSingleThreadExecutor(task -> new Thread(task, "Mesh shape regression worker"));
        try{
            return registry.submit(() -> {
                int assertions = 0;
                for(var snapshot : List.of(cpuBelow, cpuAbove, nested)){
                    var shape = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.shape(snapshot, world, BlockPos.ZERO,
                            net.minecraft.world.phys.shapes.CollisionContext.empty());
                    check(shape.min(net.minecraft.core.Direction.Axis.Y) == 0 && shape.max(net.minecraft.core.Direction.Axis.Y) == 1,
                            "Cold embedded slabs preserve both packing orders and nested backing on a mesh worker");
                    assertions++;
                }
                host.snapshot = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.snapshot(
                        Blocks.OAK_SLAB.defaultBlockState(), null, net.minecraft.world.phys.Vec3.ZERO);
                var direct = upper.getShape(world, BlockPos.ZERO);
                check(direct.min(net.minecraft.core.Direction.Axis.Y) == 0 && direct.max(net.minecraft.core.Direction.Axis.Y) == 1,
                        "Direct packed slabs read their backing without a lazy preview");
                assertions++;
                host.snapshot = null;
                var empty = bottom.getShape(world, BlockPos.ZERO);
                check(empty.max(net.minecraft.core.Direction.Axis.Y) == .5D,
                        "Nested shape scopes do not leak into subsequent block queries");
                assertions++;
                check(host.previews == 0, "Lighting and collision queries create no live embedded display");
                return assertions + 1;
            }).get(10, java.util.concurrent.TimeUnit.SECONDS);
        }catch(Exception failure){ throw new AssertionError("Mesh worker shape regression failed", failure); }
        finally{ registry.shutdownNow(); }
    }

    private static final class PassiveHost extends net.minecraft.world.level.block.entity.ChestBlockEntity
            implements com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntityProvider{
        private int previews;
        private com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.Snapshot snapshot;
        private PassiveHost(){ super(BlockPos.ZERO, Blocks.CHEST.defaultBlockState()); }
        @Override public net.minecraft.world.level.block.entity.BlockEntity getEmbeddedBlockEntityPreview(){
            previews++;
            throw new AssertionError("A mesh worker tried to initialize an embedded display");
        }
        @Override public com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.Snapshot getEmbeddedBlockShapeSnapshot(){ return snapshot; }
        @Override public void setEmbeddedBlockState(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.world.level.block.state.BlockState material, net.minecraft.nbt.CompoundTag data){}
    }
    private static int computeMonitorClearance(ComputeModuleBlock compute, ContraptionNetworkLinkerPlaneBlock plane){
        var owner = new net.minecraft.world.level.block.state.BlockState[]{compute.defaultBlockState()};
        var above = new net.minecraft.world.level.block.state.BlockState[]{Blocks.STONE.defaultBlockState()};
        net.minecraft.world.level.BlockGetter world = new net.minecraft.world.level.BlockGetter(){
            @Override public net.minecraft.world.level.block.state.BlockState getBlockState(BlockPos pos){
                return pos.equals(BlockPos.ZERO) ? owner[0] : pos.equals(BlockPos.ZERO.above()) ? above[0] : Blocks.AIR.defaultBlockState();
            }
            @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos){ return null; }
            @Override public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos){ return getBlockState(pos).getFluidState(); }
            @Override public int getHeight(){ return 384; }
            @Override public int getMinBuildHeight(){ return -64; }
        };
        for(var face : net.minecraft.core.Direction.Plane.HORIZONTAL){
            owner[0] = compute.defaultBlockState().setValue(ComputeModuleBlock.FACING, face);
            above[0] = Blocks.STONE.defaultBlockState();
            check(com.rieno.gadgetsandgizmos.lib.control.ComputeClusterMonitor.exposed(world, BlockPos.ZERO, owner[0], ignored -> true),
                    "Native module side rails and a roof leave its own upper-half display space clear");
            owner[0] = owner[0].setValue(ComputeModuleBlock.STACKED, true);
            check(!com.rieno.gadgetsandgizmos.lib.control.ComputeClusterMonitor.exposed(world, BlockPos.ZERO, owner[0], ignored -> true),
                    "A full block above stacked native modules occupies their display volume");
            above[0] = plane.defaultBlockState();
            check(com.rieno.gadgetsandgizmos.lib.control.ComputeClusterMonitor.exposed(world, BlockPos.ZERO, owner[0], ignored -> true),
                    "Native linker planes never hide the automatic display");
            above[0] = Blocks.STONE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.TOP);
            check(com.rieno.gadgetsandgizmos.lib.control.ComputeClusterMonitor.exposed(world, BlockPos.ZERO, owner[0], ignored -> true),
                    "Top slabs above native stacked modules leave the display's lower half free");
        }
        return 16;
    }

    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); }
}
