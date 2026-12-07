package com.rieno.gadgetsandgizmos.content;

import com.mojang.logging.LogUtils;
import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.*;

// Real network clients edit the same expensive graph; timings cover the server tick only.
@EventBusSubscriber(modid = "createthrusters")
public final class GraphCollaborationGameChecks{
    private static AdvancedContraptionControllerBlockEntity controller;
    private static final Map<UUID,Integer> acknowledgements = new HashMap<>();
    private static final Map<Integer,List<Long>> timings = new HashMap<>();
    private static int ticks, phase, since, checks, endTaskCalls;
    private static long start;
    private static double count = -1;
    private static Object program;
    static boolean enabled(){ return Boolean.getBoolean("gadgetsngizmos.graphCollaborationGameChecks"); }
    static int clients(){ return Integer.getInteger("gadgetsngizmos.graphObservationClients", 1); }
    static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }

    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!enabled()) return;
        try{
            CTConfigs.SERVER.requiresCpu.set(false); CTConfigs.SERVER.requiresRam.set(false); CTConfigs.SERVER.requiresSsd.set(false);
            check(!CTConfigs.SERVER.accMultiplayerEditing.get(), "Multiplayer editing defaults to false");
            CTConfigs.SERVER.accMultiplayerEditing.set(true);
            var queueOwner = new Object(); var cancelledOwner = new Object();
            com.rieno.gadgetsandgizmos.lib.util.ServerTickEndTasks.schedule(event.getServer(), queueOwner, () -> endTaskCalls++);
            com.rieno.gadgetsandgizmos.lib.util.ServerTickEndTasks.schedule(event.getServer(), queueOwner, () -> endTaskCalls += 10);
            com.rieno.gadgetsandgizmos.lib.util.ServerTickEndTasks.schedule(event.getServer(), cancelledOwner, () -> endTaskCalls += 100);
            com.rieno.gadgetsandgizmos.lib.util.ServerTickEndTasks.cancel(event.getServer(), cancelledOwner);
            var level = event.getServer().overworld(); level.setChunkForced(0,0,true);
            for(int x=-1;x<=1;x++) for(int z=1;z<=4;z++) level.setBlockAndUpdate(GraphObservationGameChecks.POS.offset(x,0,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(GraphObservationGameChecks.POS, CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState());
            controller = (AdvancedContraptionControllerBlockEntity)level.getBlockEntity(GraphObservationGameChecks.POS);
            var graph = GraphObservationGameChecks.fixture();
            GraphObservationGameChecks.set(controller, AdvancedContraptionControllerBlockEntity.class, "draftGraph", graph.copy());
            GraphObservationGameChecks.set(controller, AdvancedContraptionControllerBlockEntity.class, "activeGraph", graph);
            controller.graphRuntimeForDraftSession().compile(graph);
            LogUtils.getLogger().info("GRAPH OBSERVATION GAME CHECKS READY (collaboration)");
            if(Boolean.getBoolean("gadgetsngizmos.graphObservationSeed")) event.getServer().halt(false);
        }catch(Throwable failure){ fail(event.getServer(), failure); }
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGHEST) public static void before(ServerTickEvent.Pre event){
        if(!enabled() || controller == null) return;
        start = System.nanoTime();
        controller.activeGraphView().variables().put("motion", AdvancedGraphDocument.Value.number(ticks % 101));
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST) public static void tick(ServerTickEvent.Post event){
        if(!enabled() || controller == null) return;
        try{
            ticks++; since++; check(endTaskCalls == 10, "End-of-tick observations coalesce by owner and cancel before dispatch"); timings.computeIfAbsent(phase, ignored -> new ArrayList<>()).add(System.nanoTime()-start);
            if(ticks > Integer.getInteger("gadgetsngizmos.graphObservationSoakTicks",200)+6000) throw new AssertionError("Collaboration checks timed out in phase "+phase+" acknowledgements="+acknowledgements);
            var players = event.getServer().getPlayerList().getPlayers();
            for(var player : players) if(player.tickCount == 30){ player.setGameMode(GameType.CREATIVE); player.connection.teleport(.5,81,3,0,0); }
            if(ticks % 100 == 0){
                LogUtils.getLogger().info("GRAPH COLLABORATION progress phase={} ticks={} acknowledgements={} members={} revision={}",phase,ticks,acknowledgements,room()==null?0:room().members(),room()==null?-1:room().document().revision());
                LogUtils.getLogger().info("GRAPH COLLABORATION observation refreshes={}",controller.graphRuntimeForDraftSession().observationRefreshes());
                for(var player : players) PacketDistributor.sendToPlayer(player,new Phase(phase));
            }
            var engine = controller.graphRuntimeForDraftSession(); var current = engine.liveOutput("count","value");
            if(current != null){
                if(program == engine.executionIdentity() && count >= 0) check(current.asNumber()==count+1,"GUI subscriptions never advance the applied scheduler");
                count=current.asNumber(); program=engine.executionIdentity();
            }
            if(phase == 0){
                if(players.size()<clients() || !acked(0)) { since=0; timings.get(0).clear(); return; }
                if(since<200) return;
                for(var player:players) player.openMenu(controller,controller::sendToMenu);
                advance(1,players);
            }else if(phase == 1){
                if(since==180){
                    LogUtils.getLogger().info("GRAPH COLLABORATION producer state runtimeTick={} worldTick={} actor={} compiledIdentity={}",
                            GraphObservationGameChecks.get(engine,GraphRuntime.class,"currentGameTime"),controller.getLevel().getGameTime(),GraphObservationGameChecks.get(engine,GraphRuntime.class,"currentEventPlayerId"),engine.executionIdentity());
                    for(var observation:((Map<?,?>)GraphObservationGameChecks.get(engine,GraphRuntime.class,"runtimeObservations")).values())
                        LogUtils.getLogger().info("GRAPH COLLABORATION refreshed nodes={} context={}",GraphObservationGameChecks.get(observation,observation.getClass(),"refreshedNodes"),GraphObservationGameChecks.get(observation,observation.getClass(),"playerId"));
                }
                if(!acked(1) || since<Integer.getInteger("gadgetsngizmos.graphObservationIdleTicks",240)) return;
                check(room().members()==clients(),"Every real client joins the same shared draft");
                GraphRuntime shared=null;
                for(var player:players){ var session=session(player); check(session.followsApplied(),"Unchanged editors share applied execution"); if(shared==null) shared=session.engine(); else check(shared==session.engine(),"Readers share a single runtime"); }
                advance(2,players);
            }else if(phase == 2){
                if(!acked(2) || since<240) return;
                check(room().document().cursors().size()==clients(),"All real collaborators publish bounded cursor presence");
                advance(3,players);
            }else if(phase == 3){
                if(since<Integer.getInteger("gadgetsngizmos.graphObservationSoakTicks",200)) return;
                for(int index=1;index<=clients();index++) check(node(controller.activeGraphView(),"constant"+index).data().getDouble("Value")==index,"Unsaved shared edits never affect the applied graph");
                for(var function:controller.activeGraphView().luaFunctions()) check(!function.data().getString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE).contains("-- live edit"),"Shared Lua source edits remain unapplied");
                var shared=session(players.getFirst()).engine();
                for(var player:players) check(session(player).engine()==shared,"All editing clients share one draft execution");
                for(int index=0;index<8;index++) check(shared.liveOutput("lua"+index,"valid").asBoolean(),"Expensive Lua coroutines remain valid during concurrent edits");
                for(int index=1;index<=clients();index++){
                    var lua=shared.liveOutput("lua"+(index-1),"result");
                    check(lua!=null && lua.asNumber()>=100*index,"The shared preview executes each collaborator's actual changed Lua source");
                    var scripts=(com.rieno.gadgetsandgizmos.lib.script.ScriptSessions)GraphObservationGameChecks.get(shared,GraphRuntime.class,"luaScripts");
                    check(scripts.request("lua"+(index-1)).source().contains("inputs.offset + "+(index*100)),"The running preview registers the authored shared Lua source");
                }
                advance(4,players);
            }else if(phase == 4){
                if(!acked(4)) return;
                for(int index=1;index<=clients();index++) check(node(controller.getDraftGraph(),"constant"+index).data().getDouble("Value")==2000+index,"Concurrent edits to distinct nodes all survive");
                advance(5,players);
            }else if(phase == 5){
                if(!acked(5)) return;
                var graph=controller.getDraftGraph();
                for(int index=1;index<=clients();index++){
                    final int editor=index;
                    check(graph.nodes().stream().anyMatch(node->node.id().equals("collab-added-"+editor)),"Concurrent node additions propagate");
                    check(graph.nodes().stream().noneMatch(node->node.id().equals("constant"+(100+editor))),"Concurrent node deletions remain deleted");
                    check(graph.functions().stream().anyMatch(function->function.id().equals("collab-function-"+editor)),"Function edits propagate through the same document");
                }
                check(graph.edges().stream().filter(edge -> edge.toNode().equals("math0") && edge.toPort().equals("a")).count()==1,"Concurrent data rewires converge to one authoritative connection");
                advance(6,players);
            }else if(phase == 6){
                if(since==60){
                    for(int index=1;index<=clients();index++) check(node(controller.activeGraphView(),"constant"+index).data().getDouble("Value")==index,"Save persists shared data without applying node values");
                    var scripts=(com.rieno.gadgetsandgizmos.lib.script.ScriptSessions)GraphObservationGameChecks.get(engine,GraphRuntime.class,"luaScripts");
                    for(int index=1;index<=clients();index++) check(!scripts.request("lua"+(index-1)).source().contains("-- live edit"),"Save keeps the applied Lua program unchanged until Apply");
                }
                if(!acked(6) || since<160) return;
                for(int index=1;index<=clients();index++) check(node(controller.activeGraphView(),"constant"+index).data().getDouble("Value")==2000+index,"Explicit Apply installs the converged shared document");
                int sourceEdits=0;
                for(var function:controller.activeGraphView().luaFunctions()) if(function.data().getString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE).contains("-- live edit")) sourceEdits++;
                check(sourceEdits==clients(),"Manual Apply preserves every collaborator's Lua source edit");
                advance(7,players);
            }else if(phase == 7){
                if(!acked(7) || since<80) return;
                check(room().members()==clients()-1,"Closing one editor releases only its membership");
                check(node(controller.activeGraphView(),"constant1").data().getDouble("Value")==2001,"Closing never applies subsequent shared edits");
                for(var player:players) if(!(player.containerMenu instanceof AdvancedContraptionControllerMenu)) player.openMenu(controller,controller::sendToMenu);
                advance(8,players);
            }else if(phase == 8){
                if(!acked(8)) return;
                check(room().members()==clients(),"Reopened editor rejoins the retained shared draft");
                CTConfigs.SERVER.accMultiplayerEditing.set(false); advance(9,players);
            }else if(phase == 9){
                if(!acked(9)) return;
                check(room().members()==0,"Disabling collaboration detaches every shared reader");
                for(var player:players) check(!session(player).followsApplied(),"Feature-off editors retain independent draft simulations");
                for(var player:players) player.closeContainer(); advance(10,players);
            }else if(phase == 10 && since>=200){
                check(room().members()==0,"No collaboration membership leaks after every menu closes");
                check(((Map<?,?>)GraphObservationGameChecks.get(engine,GraphRuntime.class,"runtimeObservations")).isEmpty(),"Every observation subscription is released");
                var level=event.getServer().overworld(); var persisted=controller.saveWithFullMetadata(level.registryAccess());
                var restored=new AdvancedContraptionControllerBlockEntity(controller.getBlockPos(),controller.getBlockState()); restored.setLevel(level); restored.loadWithComponents(persisted,level.registryAccess());
                check((boolean)GraphObservationGameChecks.get(restored,AdvancedContraptionControllerBlockEntity.class,"sharedDraftDocument"),"World saves restore the authoritative shared draft marker");
                check(node(restored.getDraftGraph(),"constant1").data().getDouble("Value")==7777,"Reloading preserves the unapplied shared draft");
                check(node(restored.activeGraphView(),"constant1").data().getDouble("Value")==2001,"Reloading preserves the separately applied graph");
                for(int part:List.of(0,1,2,3,10)){
                    var samples=timings.get(part); LogUtils.getLogger().info("GRAPH COLLABORATION MSPT phase={} samples={} p50={} p95={} p99={}",part,samples.size(),percentile(samples,50),percentile(samples,95),percentile(samples,99));
                }
                LogUtils.getLogger().info("GRAPH OBSERVATION GAME CHECKS PASSED: collaboration {} assertions, {} real clients, {} ticks",checks,clients(),ticks);
                event.getServer().halt(false); controller=null;
            }
        }catch(Throwable failure){ fail(event.getServer(),failure); controller=null; }
    }
    static AdvancedGraphDocument.Node node(AdvancedGraphDocument graph,String id){ return graph.nodes().stream().filter(node->node.id().equals(id)).findFirst().orElseThrow(); }
    private static AdvancedGraphCollaboration room(){ return controller.existingGraphCollaboration(); }
    private static AdvancedGraphDraftSession session(ServerPlayer player)throws Exception { return (AdvancedGraphDraftSession)GraphObservationGameChecks.get(player.containerMenu,AdvancedContraptionControllerMenu.class,"draftSession"); }
    private static boolean acked(int stage){ return acknowledgements.size()==clients() && acknowledgements.values().stream().allMatch(value->value>=stage); }
    private static void advance(int next,List<ServerPlayer> players){ phase=next; since=0; for(var player:players) PacketDistributor.sendToPlayer(player,new Phase(next)); }
    private static double percentile(List<Long> samples,int percentile){ var sorted=samples.stream().mapToLong(Long::longValue).sorted().toArray(); return sorted[Math.min(sorted.length-1,sorted.length*percentile/100)]/1e6; }
    private static void fail(net.minecraft.server.MinecraftServer server,Throwable failure){ LogUtils.getLogger().error("GRAPH OBSERVATION GAME CHECKS FAILED (collaboration)",failure); server.halt(false); }

    public record Phase(int phase) implements CustomPacketPayload{
        static final Type<Phase> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("createthrusters","graph_collaboration_test_phase"));
        static final StreamCodec<RegistryFriendlyByteBuf,Phase> CODEC=StreamCodec.of((buf,value)->buf.writeVarInt(value.phase()),buf->new Phase(buf.readVarInt()));
        public Type<? extends CustomPacketPayload> type(){ return TYPE; }
    }
    public record Ack(int phase) implements CustomPacketPayload{
        static final Type<Ack> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("createthrusters","graph_collaboration_test_ack"));
        static final StreamCodec<RegistryFriendlyByteBuf,Ack> CODEC=StreamCodec.of((buf,value)->buf.writeVarInt(value.phase()),buf->new Ack(buf.readVarInt()));
        public Type<? extends CustomPacketPayload> type(){ return TYPE; }
    }
    @EventBusSubscriber(modid="createthrusters",bus=EventBusSubscriber.Bus.MOD)
    public static final class Packets{
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event){
            if(!enabled()) return;
            var registrar=event.registrar("1");
            registrar.playToClient(Phase.TYPE,Phase.CODEC,(payload,ctx)->ctx.enqueueWork(()->GraphCollaborationClientChecks.phase(payload.phase())));
            registrar.playToServer(Ack.TYPE,Ack.CODEC,(payload,ctx)->ctx.enqueueWork(()->acknowledgements.merge(ctx.player().getUUID(),payload.phase(),Math::max)));
        }
    }
}
