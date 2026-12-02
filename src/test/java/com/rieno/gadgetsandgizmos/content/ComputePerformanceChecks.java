package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.discovery.*;
import com.rieno.gadgetsandgizmos.lib.graph.GraphTargetSelection;
import com.rieno.gadgetsandgizmos.lib.geometry.VoxelShapeCache;
import com.rieno.gadgetsandgizmos.lib.interaction.SlotInteractionLayout;
import com.rieno.gadgetsandgizmos.lib.script.ScriptFunction;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.*;
import java.util.*;

// Compare discovery projections and cached geometry against their original complete representations
final class ComputePerformanceChecks{
    private static int checks;
    static void run() throws Exception{
        snapshots(); shapes(); upgradeFeatures(); storageProjection(); frameDeltas();
        System.out.println("Discovery and geometry checks passed: " + checks + " assertions");
    }
    private static void storageProjection(){
        var source = new CompoundTag(); var retained = new CompoundTag(); retained.putString("name", "controller"); source.put("Settings", retained);
        var omitted = Set.of("AdvancedDraftGraph", "AdvancedActiveGraph", "AdvancedGraphVersions", "PlotPoints",
                ControllerManifestStore.TAG_CONTROLLER_MANIFEST_ID, ControllerManifestStore.TAG_CONTROLLER_MANIFEST_REVISION,
                ControllerManifestStore.TAG_CONTROLLER_MANIFEST_HASH, ControllerManifestStore.TAG_CONTROLLER_MANIFEST_STORAGE_VERSION);
        for(String key : omitted){ var large = new CompoundTag(); large.putByteArray("payload", new byte[65536]); source.put(key, large); }
        var expected = source.copy(); omitted.forEach(expected::remove);
        var actual = ControllerSqliteStore.controllerDataForStorage(source);
        check(actual.equals(expected), "Controller saves preserve the complete retained body while omitting separately stored graphs and history");
        actual.getCompound("Settings").putString("name", "changed");
        check(source.getCompound("Settings").getString("name").equals("controller"), "Saved controller fields remain detached from live data");
        check(ControllerSqliteStore.controllerDataForStorage(null).isEmpty(), "Missing controller data retains its empty representation");
    }
    private static void frameDeltas() throws Exception{
        var graph = new AdvancedGraphDocument(); var variable = new CompoundTag(); variable.putString("Variable", "source");
        graph.nodes().add(node("source", "variable_get", variable)); graph.nodes().add(node("dependent:scope", "split_list", new CompoundTag()));
        graph.nodes().add(node("unrelated", "variable_get", variable.copy()));
        graph.edges().add(new AdvancedGraphDocument.Edge("data", "source", "value", "dependent:scope", "value"));
        var runtime = new GraphRuntime(null); var programFor = GraphRuntime.class.getDeclaredMethod("programFor", AdvancedGraphDocument.class); programFor.setAccessible(true);
        Object program = programFor.invoke(runtime, graph);
        var node = program.getClass().getDeclaredMethod("node", String.class); node.setAccessible(true);
        Object source = node.invoke(program, "source"), dependent = node.invoke(program, "dependent:scope"), unrelated = node.invoke(program, "unrelated");
        var frameType = Class.forName(GraphRuntime.class.getName() + "$Frame");
        var constructor = frameType.getDeclaredConstructor(GraphRuntime.class, program.getClass(), boolean.class); constructor.setAccessible(true);
        Object frame = constructor.newInstance(runtime, program, false);
        var seed = frameType.getDeclaredMethod("seedOutput", source.getClass(), String.class, AdvancedGraphDocument.Value.class); seed.setAccessible(true);
        var update = frameType.getDeclaredMethod("seedStateOutput", source.getClass(), String.class, AdvancedGraphDocument.Value.class); update.setAccessible(true);
        var cached = frameType.getDeclaredMethod("cachedOutput", source.getClass(), String.class); cached.setAccessible(true);
        for(String port : List.of("plain", "port:with:colons")) seed.invoke(frame, dependent, port, AdvancedGraphDocument.Value.number(1));
        seed.invoke(frame, unrelated, "value", AdvancedGraphDocument.Value.number(9));
        update.invoke(frame, source, "value", AdvancedGraphDocument.Value.number(2));
        for(String port : List.of("plain", "port:with:colons")) check(cached.invoke(frame, dependent, port) == null, "Lua state deltas invalidate every dependent cached port, including scoped IDs and literal colons");
        check(cached.invoke(frame, unrelated, "value").equals(AdvancedGraphDocument.Value.number(9)), "Unrelated cached values survive a source delta");
        check(cached.invoke(frame, source, "value").equals(AdvancedGraphDocument.Value.number(2)), "The updated source value is available immediately in the current frame");
    }
    private static void upgradeFeatures() throws Exception{
        var method = com.rieno.gadgetsandgizmos.registry.CTFeatureToggles.class.getDeclaredMethod("computeUpgradeFeature", String.class); method.setAccessible(true);
        for(String key : List.of("cpu_upgrades", "ram_upgrades", "minidisks", "minidisk_small", "minidisk_", "cpu_tier_0", "cpu_tier_4", "cpu_tier_12", "ram_tier_4", "ssd_tier_4", "other",
                "cpu_tier_1", "cpu_tier_2", "cpu_tier_3", "ram_tier_1", "ram_tier_2", "ram_tier_3", "ssd_tier_1", "ssd_tier_2", "ssd_tier_3")){
            String expected = key.equals("cpu_upgrades") || key.matches("cpu_tier_[1-3]") ? "cpu_upgrades"
                    : key.equals("ram_upgrades") || key.matches("ram_tier_[1-3]") ? "ram_upgrades" : key.matches("ssd_tier_[1-3]") ? "compute_module"
                    : key.equals("minidisks") || key.startsWith("minidisk_") ? "minidisks" : null;
            check(Objects.equals(method.invoke(null, key), expected), "Upgrade feature aliases retain existing behavior: " + key);
        }
    }
    private static CompoundTag target(String id, int x){
        return new ControllerDiscoveryNode(id, ControllerDiscoveryKind.MACHINE, "", "minecraft:stone", "Device " + x,
                UUID.fromString("00000000-0000-0000-0000-000000000001"), new BlockPos(x, 6, 2)).toTag();
    }
    private static AdvancedGraphDocument.Node node(String id, String type, CompoundTag data){
        return new AdvancedGraphDocument.Node(id, type, id, 0, 0, data);
    }
    private static Map<String, CompoundTag> selections(AdvancedGraphDocument graph){
        var nodes = new ArrayList<>(graph.nodes()); graph.functions().forEach(function -> nodes.addAll(function.nodes()));
        var selected = new LinkedHashMap<String, CompoundTag>();
        for(var node : nodes) selected.put(node.id() + ":" + node.type(), GraphTargetSelection.discoveryData(node.data()));
        return selected;
    }
    private static void snapshots(){
        var graph = new AdvancedGraphDocument();
        var original = new CompoundTag(); original.put("TargetData", target("primary", 1)); original.put("SourceData", target("source", 2));
        var all = new ListTag(); all.add(target("first/face/east", 3)); all.add(target("second", 4)); original.put("DataTargets", all);
        var faces = new CompoundTag(); faces.putString("first/face/east", "east"); original.put("DataTargetFaces", faces);
        var aliases = new CompoundTag(); aliases.putString("first/face/east", "named device"); original.put(GraphTargetSelection.ALIASES_TAG, aliases);
        original.putString("Target", "primary"); original.putString("Face", "south");
        var defaults = new CompoundTag(); defaults.put("face", AdvancedGraphDocument.Value.direction("west").toTag()); original.put("Defaults", defaults);
        var expensive = new CompoundTag(); for(int idx = 0; idx < 128; idx++) expensive.put("entry" + idx, target("nested" + idx, idx));
        original.put("PersistentPortValues", expensive); original.put("DynamicOutputs", expensive.copy());
        graph.variables().put("unused large value", AdvancedGraphDocument.Value.map(expensive));
        var selected = node("selected", "get_block_data", original); graph.nodes().add(selected);
        graph.nodes().add(node("writer", "set_block_data", original));
        var function = new AdvancedGraphDocument.FunctionGraph("function", "Function"); function.nodes().add(node("inner", "get_block_data", original)); graph.functions().add(function);
        var luaData = new CompoundTag(); luaData.putString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE, "return 1"); luaData.put("Defaults", defaults.copy());
        var lua = new ScriptFunction("00000000-0000-0000-0000-000000000002", "Lua", luaData); graph.luaFunctions().add(lua);
        var instance = original.copy(); instance.getCompound("Defaults").remove("face"); instance.putString(ScriptFunction.REFERENCE, lua.id());
        graph.nodes().add(node("lua", "createthrusters:lua", instance));
        var before = graph.toTag();
        var expected = graph.copy(); var snapshot = AdvancedGraphPeripheralSnapshot.copy(graph);
        check(selections(expected).equals(selections(snapshot)), "Target projection preserves main, function and Lua targets, aliases and face defaults");
        check(before.equals(graph.toTag()), "Discovery never mutates source graph data");
        check(!snapshot.nodes().getFirst().data().contains("PersistentPortValues"), "Unrelated runtime payloads are not cloned for discovery");
        check(!snapshot.nodes().getFirst().data().contains("DynamicOutputs"), "Unrelated output schemas are not cloned for discovery");
        snapshot.nodes().getFirst().data().getCompound("TargetData").putString("private", "snapshot");
        check(!selected.data().getCompound("TargetData").contains("private"), "Moving-target resolution stays isolated from authored node data");
        int revision = graph.revision();
        for(int idx = 0; idx < 12; idx++){
            selected.data().put("TargetData", target("new" + idx, idx));
            selected.data().getCompound("DataTargetFaces").putString("first/face/east", idx % 2 == 0 ? "north" : "south");
            selected.data().getCompound(GraphTargetSelection.ALIASES_TAG).putString("first/face/east", "alias" + idx);
            check(selections(graph.copy()).equals(selections(AdvancedGraphPeripheralSnapshot.copy(graph))),
                    "Discovery observes target, face and alias edits even without a topology revision");
        }
        check(graph.revision() == revision, "Live discovery tests do not depend on revision changes");
        var removed = graph.copy(); AdvancedLuaFunctions.remove(removed, lua.id());
        var projectedRemoved = AdvancedGraphPeripheralSnapshot.copy(graph); AdvancedLuaFunctions.remove(projectedRemoved, lua.id());
        check(selections(removed).equals(selections(projectedRemoved)), "Deleted Lua definitions retain existing draft filtering");
    }
    private static VoxelShape uncached(BlockState state){
        var body = Shapes.or(Block.box(0, 0, 0, 16, 8, 16), Block.box(-2.1, 2, 4.5, 0, 10, 11.5), Block.box(16, 2, 4.5, 18.1, 10, 11.5));
        Direction facing = state.getValue(ComputeModuleBlock.FACING); double offset = state.getValue(ComputeModuleBlock.ON_SCM) ? .5 : 0;
        VoxelShape shape = SlotInteractionLayout.rotate(body, facing).move(0, offset, 0);
        if(offset > 0) shape = Shapes.or(shape, Block.box(0, 0, 0, 16, 8, 16));
        for(int idx = 0; idx < 4; idx++) if(state.getValue(ComputeModuleBlock.SLOT_INSTALLED.get(idx))) shape = Shapes.or(shape, ComputeModuleBlock.SLOTS.shape(idx, facing, offset));
        if(state.getValue(ComputeModuleBlock.SLOT_LIT.get(4))) shape = Shapes.or(shape, ComputeModuleBlock.SLOTS.shape(4, facing, offset));
        return shape;
    }
    private static BlockState state(ComputeModuleBlock block, Direction facing, boolean raised, int mask){
        BlockState state = block.defaultBlockState().setValue(ComputeModuleBlock.FACING, facing).setValue(ComputeModuleBlock.ON_SCM, raised);
        for(int idx = 0; idx < 4; idx++) state = state.setValue(ComputeModuleBlock.SLOT_INSTALLED.get(idx), (mask & 1 << idx) != 0);
        return state.setValue(ComputeModuleBlock.SLOT_LIT.get(4), (mask & 16) != 0);
    }
    private static void shapes() throws Exception{
        var registry = (net.minecraft.core.MappedRegistry<Block>) net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        registry.unfreeze();
        var block = Registry.register(registry, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("createthrusters", "performance_check_module"),
                new ComputeModuleBlock(BlockBehaviour.Properties.of()));
        registry.freeze();
        var method = ComputeModuleBlock.class.getDeclaredMethod("moduleShape", BlockState.class); method.setAccessible(true);
        var getShape = ComputeModuleBlock.class.getDeclaredMethod("getShape", BlockState.class, BlockGetter.class, BlockPos.class, CollisionContext.class); getShape.setAccessible(true);
        var cache = new VoxelShapeCache(64); var world = new Grid(); var pos = new BlockPos(-7, 4, 9);
        for(Direction facing : Direction.Plane.HORIZONTAL) for(boolean raised : List.of(false, true)){
            var base = state(block, facing, false, 0);
            for(int mask = 0; mask < 32; mask++){
                var state = state(block, facing, raised, mask);
                var expected = uncached(state); var actual = (VoxelShape) method.invoke(null, state);
                same(expected, actual, "Cached module shapes preserve every orientation, height and installed slot mask");
                check(actual == method.invoke(null, state), "Unchanged module geometry has a stable shape identity");
                for(int lights = 0; lights < 16; lights++){
                    var lit = state;
                    for(int idx = 0; idx < 4; idx++) lit = lit.setValue(ComputeModuleBlock.SLOT_LIT.get(idx), (lights & 1 << idx) != 0);
                    check(actual == method.invoke(null, lit), "Indicator changes do not rebuild unchanged geometry");
                }
                same(Shapes.or(expected, uncached(base).move(0, .5, 0)),
                        (VoxelShape) getShape.invoke(block, state.setValue(ComputeModuleBlock.STACKED, true), world, pos, CollisionContext.empty()),
                        "Stacked shapes preserve the original absent-upper-entity fallback");
                for(int upperMask = 0; upperMask < 32; upperMask++){
                    var upper = (VoxelShape) method.invoke(null, state(block, facing, false, upperMask));
                    same(Shapes.or(actual, upper.move(0, .5, 0)), cache.union(actual, cache.move(upper, 0, .5, 0)),
                            "Bounded translated unions preserve all upper and lower mask combinations");
                }
            }
        }
        var empty = Shapes.empty(); check(cache.move(empty, 0, 0, 0) == empty, "Zero translations preserve shape identity");
    }
    private static void same(VoxelShape a, VoxelShape b, String message){
        check(!Shapes.joinIsNotEmpty(a, b, BooleanOp.NOT_SAME), message);
    }
    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
    private static final class Grid implements BlockGetter{
        @Override public BlockState getBlockState(BlockPos pos){ return Blocks.AIR.defaultBlockState(); }
        @Override public BlockEntity getBlockEntity(BlockPos pos){ return null; }
        @Override public FluidState getFluidState(BlockPos pos){ return Blocks.AIR.defaultBlockState().getFluidState(); }
        @Override public int getHeight(){ return 384; }
        @Override public int getMinBuildHeight(){ return -64; }
    }
}
