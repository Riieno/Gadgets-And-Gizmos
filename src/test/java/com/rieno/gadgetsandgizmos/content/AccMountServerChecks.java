package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Exercise actual item placement and chunk updates with registered block entities on a server
@EventBusSubscriber(modid = "createthrusters")
public final class AccMountServerChecks{
    private static AdvancedContraptionControllerBlockEntity mounted;
    private static LifecycleChild lifecycleChild;
    private static int ticks;
    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!Boolean.getBoolean("gadgetsngizmos.accMountChecks")) return;
        var server = event.getServer();
        try{
            var level = server.overworld();
            controllerCollision(level);
            soundControls();
            computeAmbience(server.overworld());
            var host = new LifecycleHost();
            host.setLevel(level);
            lifecycleChild = new LifecycleChild();
            lifecycleChild.setLevel(level);
            host.child = lifecycleChild;
            com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.register(host, lifecycleChild);
            check(lifecycleChild.loads == 0, "Preview lookup defers lifecycle callbacks until placement returns");
            var player = FakePlayerFactory.getMinecraft(level);
            var pos = new BlockPos(0, 80, 0);
            level.getChunkAt(pos);
            var slab = CTBlocks.ACC_DISPLAY_SLAB.get().defaultBlockState()
                    .setValue(AccDisplayBlock.Y_ALIGNMENT, AccDisplayBlock.Alignment.NEGATIVE);
            level.setBlock(pos, slab, 3);
            com.mojang.logging.LogUtils.getLogger().info("ACC MOUNT CHECK: display placed");
            var stack = new ItemStack(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.setPos(.5, 81, 2);
            var hit = new BlockHitResult(new Vec3(.5, 80.5, .5), Direction.UP, pos, false);
            var result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            check(result.consumesAction(), "ACC item placement succeeds");
            com.mojang.logging.LogUtils.getLogger().info("ACC MOUNT CHECK: controller placed");
            var controller = (AdvancedContraptionControllerBlockEntity)level.getBlockEntity(pos);
            check(controller != null && controller.getEmbeddedBlockState() == slab, "Controller retains the original display");
            var display = controller.getEmbeddedBlockEntityPreview();
            check(display instanceof AccDisplaySlabBlockEntity, "Display remains a live embedded component");
            level.getBlockState(pos).getCollisionShape(level, pos);
            controller.saveWithFullMetadata(level.registryAccess());
            controller.getUpdateTag(level.registryAccess());
            mounted = controller;
        }catch(Throwable failure){
            failure.printStackTrace();
            com.mojang.logging.LogUtils.getLogger().info("ACC MOUNT SERVER CHECKS FAILED");
            server.halt(false);
        }
    }

    private static void controllerCollision(net.minecraft.server.level.ServerLevel level){
        var pos = new BlockPos(4, 80, 4);
        var block = CTBlocks.ANALOGUE_CONTRAPTION_CONTROLLER.get();
        var state = block.defaultBlockState().setValue(AnalogueContraptionControllerBlock.FACING, Direction.UP)
                .setValue(AnalogueContraptionControllerBlock.HORIZONTAL_FACING, Direction.SOUTH);
        level.setBlock(pos, state, 2);
        var shape = state.getShape(level, pos);
        var hit = shape.clip(new Vec3(4.5, 82, 4.5), new Vec3(4.5, 79, 4.5), pos);
        check(hit != null && Math.abs(hit.getLocation().y - (80 + 14 / 16.0)) < 1E-9,
                "The placed Sable controller can be targeted at the top of its taller new body");
        check(shape.clip(new Vec3(4 + 15 / 16.0, 82, 4 + 2 / 16.0), new Vec3(4 + 15 / 16.0, 79, 4 + 2 / 16.0), pos) == null,
                "The old controller's empty front corner no longer has a phantom hitbox");
        for(var collision : java.util.List.of(state.getCollisionShape(level, pos), state.getInteractionShape(level, pos), block.getSubLevelCollisionShape(level, state)))
            check(!net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(shape, collision, net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),
                    "Selection, interaction, entity collision and Sable collision share the new controller geometry");
        level.removeBlock(pos, false);
        com.mojang.logging.LogUtils.getLogger().info("SABLE CONTROLLER MODEL COLLISION CHECKS PASSED");
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        if(mounted == null || ++ticks < 40) return;
        var server = event.getServer();
        try{
            var level = server.overworld();
            var pos = mounted.getBlockPos();
            var slab = mounted.getEmbeddedBlockState();
            check(lifecycleChild.loads == 1, "Embedded lifecycle initializes once on a later owning-thread task");
            check(level.getBlockEntity(pos) == mounted, "Controller remains installed after normal ticks");
            level.setBlock(pos.east(), Blocks.STONE.defaultBlockState(), 3);
            check(level.destroyBlock(pos.east(), false), "Chunk accepts block changes after ticking the mounted display");
            check(mounted.restoreEmbeddedBlock(), "Removing the ACC restores its display");
            check(level.getBlockState(pos) == slab && level.getBlockEntity(pos) instanceof AccDisplaySlabBlockEntity,
                    "Restored display retains its registered block entity");
            level.setBlock(pos.west(), slab, 3);
            level.removeBlockEntity(pos);
            AccDisplayBlockEntity.displayTopologyChanged(level, pos);
            check(!level.getChunkAt(pos).getBlockEntities().containsKey(pos),
                    "Removal notifications cannot create a replacement block entity inside the chunk transition");
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(pos.west(), Blocks.AIR.defaultBlockState(), 3);
            com.mojang.logging.LogUtils.getLogger().info("ACC MOUNT SERVER CHECKS PASSED");
        }catch(Throwable failure){
            failure.printStackTrace();
            com.mojang.logging.LogUtils.getLogger().info("ACC MOUNT SERVER CHECKS FAILED");
        }finally{ mounted = null; server.halt(false); }
    }

    private static void computeAmbience(net.minecraft.server.level.ServerLevel level){
        var pos = new BlockPos(8,100,8);
        level.getChunkAt(pos);
        for(int x=0;x<4;x++) for(int y=0;y<2;y++) for(int z=0;z<2;z++){
            level.setBlock(pos.offset(x,y,z),Blocks.AIR.defaultBlockState(),3);
        }
        level.setBlock(pos,CTBlocks.COMPUTE_MODULE.get().defaultBlockState(),3);
        var first = (ComputeModuleBlockEntity)level.getBlockEntity(pos);
        check(first.ambientSoundSnapshot().volume() == 0,"A single compute module has no cluster ambience");
        level.setBlock(pos.east(),CTBlocks.COMPUTE_MODULE.get().defaultBlockState(),3);
        var second = (ComputeModuleBlockEntity)level.getBlockEntity(pos.east());
        check(first.ambientSoundSnapshot().volume() > 0 && second.ambientSoundSnapshot().members().size() == 2,
                "A connected compute multiblock supplies one ambient region");
        check(first.ambientSoundSnapshot().sound().getLocation().toString().equals("createthrusters:block.compute_module.cluster"),
                "Compute ambience uses the registered cluster audio event");
        var far = pos.east(3);
        level.setBlock(far,CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState(),3);
        check(first.ambientSoundSnapshot().volume() > 0,"An ACC farther than direct adjacency does not suppress the cluster");
        level.setBlock(far,Blocks.AIR.defaultBlockState(),3);
        level.setBlock(pos.east(2),CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState(),3);
        check(first.ambientSoundSnapshot().volume() == 0 && second.ambientSoundSnapshot().volume() == 0,
                "An ACC touching any member suppresses the entire cluster");
        level.setBlock(pos.east(2),Blocks.AIR.defaultBlockState(),3);
        check(first.ambientSoundSnapshot().volume() > 0,"Removing the adjacent ACC restores cluster ambience");
        var diagonal = pos.east(2).south();
        level.setBlock(diagonal,CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState(),3);
        check(first.ambientSoundSnapshot().volume() > 0,"Diagonal ACC placement is not direct adjacency");
        level.setBlock(diagonal,Blocks.AIR.defaultBlockState(),3);
        level.setBlock(pos.east().above(),CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState(),3);
        check(first.ambientSoundSnapshot().volume() == 0,"Vertical ACC adjacency also suppresses the cluster");
        level.setBlock(pos.east().above(),Blocks.AIR.defaultBlockState(),3);
        level.setBlock(pos.east(),Blocks.AIR.defaultBlockState(),3);
        level.setBlock(pos,first.getBlockState().setValue(ComputeModuleBlock.STACKED,true),3);
        check(first.ambientSoundSnapshot().volume() > 0,"Two stacked compute modules form an eligible cluster");
        level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
        com.mojang.logging.LogUtils.getLogger().info("COMPUTE AMBIENCE SERVER CHECKS PASSED");
    }

    private static void soundControls(){
        var graph = new com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument();
        var data = com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphNodeFactory.createDefaultData("play_sound", null);
        graph.nodes().add(new com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Node("sound", "play_sound", "", 0, 0, data));
        for(String port : java.util.List.of("volume", "pitch", "loop", "world", "x", "y", "z")){
            var reader = new net.minecraft.nbt.CompoundTag(); reader.putString("Variable", port);
            graph.nodes().add(new com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Node(port, "variable_get", "", 0, 0, reader));
            graph.edges().add(new com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Edge(port, port, "value", "sound", port));
            graph.variables().put(port, port.equals("loop") || port.equals("world")
                    ? com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Value.bool(false)
                    : com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Value.number(1));
        }
        for(String event : java.util.List.of("start", "stop")){
            var trigger = new net.minecraft.nbt.CompoundTag(); trigger.putString("Event", event);
            graph.nodes().add(new com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Node(event, "event_trigger", "", 0, 0, trigger));
            graph.edges().add(new com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Edge(event, event, "exec", "sound", event.equals("start") ? "exec" : "stop"));
        }
        var probe = new SoundProbe();
        var runtime = new com.rieno.gadgetsandgizmos.content.advanced.GraphRuntime(probe);
        runtime.tick(graph, false);
        check(probe.sounds.isEmpty(), "Passive controls cannot start a graph sound");
        runtime.enqueue("start"); runtime.tick(graph, false);
        check(probe.sounds.size() == 1 && !probe.updates.getFirst(), "Execution starts exactly one playback");
        check(runtime.needsRegularTick(graph, false), "Live sound controls keep sampling with no graph observer");
        graph.variables().replaceAll((port, value) -> port.equals("loop") || port.equals("world")
                ? com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Value.bool(true)
                : com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Value.number(.5));
        runtime.tick(graph, false);
        var settings = probe.sounds.getLast();
        check(probe.sounds.size() == 2 && probe.updates.getLast() && settings.volume() == .5F && settings.pitch() == .5F
                && settings.loop() && settings.world() && settings.x() == .5 && settings.y() == .5 && settings.z() == .5,
                "Playing sounds receive all changed controls without another execution pulse");
        runtime.tick(graph, false);
        check(probe.sounds.size() == 2, "Unchanged controls send no repeated packets");
        runtime.enqueue("stop"); runtime.tick(graph, false);
        check(probe.stops == 1, "Stop execution ends playback");
        graph.variables().put("volume", com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Value.number(.75));
        runtime.tick(graph, false);
        check(probe.sounds.size() == 2, "Control changes after Stop cannot restart playback");
        runtime.enqueue("start"); runtime.tick(graph, false);
        runtime.clear();
        check(probe.stops == 2, "Clearing the graph releases its audio");
        com.mojang.logging.LogUtils.getLogger().info("GRAPH SOUND RUNTIME CHECKS PASSED");
    }

    private static final class SoundProbe extends AdvancedContraptionControllerBlockEntity{
        private final java.util.List<com.rieno.gadgetsandgizmos.lib.graph.GraphSoundPlayback.Settings> sounds = new java.util.ArrayList<>();
        private final java.util.List<Boolean> updates = new java.util.ArrayList<>();
        private int stops;
        private SoundProbe(){ super(BlockPos.ZERO, CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState()); }
        @Override public void playGraphSound(String nodeId, String soundId, boolean world, double x, double y, double z,
                double volume, double pitch, boolean loop, boolean stop, boolean updateOnly){
            if(stop){ stops++; return; }
            sounds.add(new com.rieno.gadgetsandgizmos.lib.graph.GraphSoundPlayback.Settings(soundId, world, x, y, z, (float)volume, (float)pitch, loop));
            updates.add(updateOnly);
        }
    }

    private static final class LifecycleHost extends net.minecraft.world.level.block.entity.ChestBlockEntity
            implements com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntityProvider{
        private net.minecraft.world.level.block.entity.BlockEntity child;
        private LifecycleHost(){ super(BlockPos.ZERO, Blocks.CHEST.defaultBlockState()); }
        @Override public net.minecraft.world.level.block.entity.BlockEntity getEmbeddedBlockEntityPreview(){ return child; }
        @Override public void setEmbeddedBlockState(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.world.level.block.state.BlockState material, net.minecraft.nbt.CompoundTag data){}
    }

    private static final class LifecycleChild extends net.minecraft.world.level.block.entity.LecternBlockEntity
            implements com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.Tickable{
        private int loads;
        private LifecycleChild(){ super(BlockPos.ZERO, Blocks.LECTERN.defaultBlockState()); }
        @Override public void onLoad(){ loads++; }
        @Override public void tickEmbedded(){}
    }

    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); }
}
