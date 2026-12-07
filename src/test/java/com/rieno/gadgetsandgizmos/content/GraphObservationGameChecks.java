package com.rieno.gadgetsandgizmos.content;

import com.mojang.logging.LogUtils;
import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.core.BlockPos;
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
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.lang.reflect.Field;
import java.util.*;

// Exercise actual server menus and packet-driven clients in disposable integrated and dedicated worlds.
@EventBusSubscriber(modid = "createthrusters")
public final class GraphObservationGameChecks{
    public static final BlockPos POS = new BlockPos(0, 80, 0);
    private static final Map<UUID, Integer> stages = new HashMap<>();
    private static final Map<UUID, Integer> cycles = new HashMap<>();
    private static AdvancedContraptionControllerBlockEntity controller;
    private static AdvancedGraphDocument graph;
    private static int ticks, phase, phaseTick, checks;
    private static double lastCount = -1;
    private static int lastCountTick;
    private static final Set<UUID> privateDrafts = new HashSet<>();
    private static long idleRefreshes;
    private static final List<Long> tickTimes = new ArrayList<>();
    private static long tickStart;
    private static final List<Long> openTimes = new ArrayList<>(), closedTimes = new ArrayList<>();
    private static final Map<String, Double> scriptSteps = new HashMap<>();
    private static int closedTicks;

    public static boolean enabled(){ return Boolean.getBoolean("gadgetsngizmos.graphObservationGameChecks") && !Boolean.getBoolean("gadgetsngizmos.graphCollaborationGameChecks"); }
    private static int clients(){ return Integer.getInteger("gadgetsngizmos.graphObservationClients", 1); }

    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!enabled()) return;
        try{
            com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.requiresCpu.set(false);
            com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.requiresRam.set(false);
            com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.requiresSsd.set(false);
            var level = event.getServer().overworld();
            level.setChunkForced(0, 0, true);
            for(int x = -1; x <= 1; x++) for(int z = 1; z <= 4; z++) level.setBlockAndUpdate(POS.offset(x, 0, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(POS, CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState());
            controller = (AdvancedContraptionControllerBlockEntity)level.getBlockEntity(POS);
            check(controller != null, "The real ACC is placed");
            graph = fixture();
            set(controller, AdvancedContraptionControllerBlockEntity.class, "draftGraph", graph.copy());
            set(controller, AdvancedContraptionControllerBlockEntity.class, "activeGraph", graph);
            controller.graphRuntimeForDraftSession().compile(graph);
            LogUtils.getLogger().info("GRAPH OBSERVATION GAME CHECKS READY");
            if(Boolean.getBoolean("gadgetsngizmos.graphObservationSeed")) event.getServer().halt(false);
        }catch(Throwable failure){ fail(event.getServer(), failure); }
    }

    static AdvancedGraphDocument fixture(){
        var graph = new AdvancedGraphDocument();
        for(int index = 0; index < 388; index++){
            int number = index == 387 ? 479 : index;
            var node = node("constant" + number, "constant_number"); node.data().putDouble("Value", number);
            graph.nodes().add(node);
        }
        var source = node("live", "variable_get"); source.data().putString("Variable", "live");
        var livePorts = new net.minecraft.nbt.CompoundTag(); livePorts.putString("value", "number"); source.data().put("DynamicOutputs", livePorts);
        var motion = node("motion", "variable_get"); motion.data().putString("Variable", "motion"); motion.data().put("DynamicOutputs", livePorts.copy());
        var tick = node("tick", "event_tick"); var count = node("count", "count");
        graph.nodes().addAll(List.of(source, motion, tick, count)); graph.variables().put("live", AdvancedGraphDocument.Value.number(1));
        graph.variables().put("motion", AdvancedGraphDocument.Value.number(25));
        graph.edges().add(new AdvancedGraphDocument.Edge("exec", "tick", "exec", "count", "exec"));
        for(int index = 0; index < 32; index++){
            var gradient = node("gradient" + index, "createthrusters:gradient");
            var stops = new ArrayList<com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Stop>();
            for(int stop = 0; stop < 16; stop++) stops.add(new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Stop(stop / 15f, (stop * 0x123457 + index * 0x10203) & 0xFFFFFF));
            gradient.data().put(com.rieno.gadgetsandgizmos.lib.graph.GradientGraphNode.PRESET,
                    new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset(com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Mode.GRADIENT, 0, stops, false).write());
            graph.nodes().add(gradient);
            if(index < 16) wire(graph, "motion", "value", gradient.id(), "value");
        }
        for(int index = 0; index < 64; index++){
            var math = node("math" + index, "add"); defaultValue(math, "b", AdvancedGraphDocument.Value.number(1));
            graph.nodes().add(math);
            wire(graph, index % 8 == 0 ? "motion" : "math" + (index - 1), "value", math.id(), "a");
        }
        for(int index = 0; index < 16; index++){
            var map = node("map" + index, "map_create"); map.data().getCompound(AdvancedGraphCatalog.INPUT_LABELS_TAG).putString("field_1", "ramp");
            graph.nodes().add(map); wire(graph, "gradient" + index, "gradient", map.id(), "field_1");
        }
        for(int index = 0; index < 8; index++){
            var lua = node("lua" + index, "createthrusters:lua");
            var inputs = new net.minecraft.nbt.CompoundTag();
            for(String port : List.of("value", "offset", "color", "other", "ramp")) inputs.putString(port, "any");
            lua.data().put("DynamicInputs", inputs);
            var outputs = new net.minecraft.nbt.CompoundTag();
            for(String port : List.of("result", "steps", "checksum", "rampSize")) outputs.putString(port, "number");
            outputs.putString("color", "any");
            outputs.putString("samples", "map"); lua.data().put("DynamicOutputs", outputs);
            lua.data().putString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE,
                    "local steps = 0\nwhile true do\n steps = steps + 1\n local total = 0\n local samples = {}\n"
                    + " for i = 1, 256 do total = total + math.sin(i * 0.01 + inputs.value) * math.sqrt(i) end\n"
                    + " for i = 1, 32 do samples['sample' .. i] = total + i + inputs.offset end\n"
                    + " local rampSize = 0\n for _ in pairs(inputs.ramp.ramp) do rampSize = rampSize + 1 end\n"
                    + " outputs.result = inputs.value + inputs.offset\n outputs.steps = steps\n outputs.color = inputs.color\n outputs.rampSize = rampSize\n"
                    + " outputs.checksum = total\n outputs.samples = samples\n sleep(0.05)\nend");
            graph.nodes().add(lua);
            wire(graph, "math" + (index * 8 + 7), "value", lua.id(), "value");
            wire(graph, "constant0", "value", lua.id(), "offset");
            wire(graph, "gradient" + (index * 2), "color", lua.id(), "color");
            wire(graph, "gradient" + (index * 2 + 1), "color", lua.id(), "other");
            wire(graph, "map" + (index * 2), "map", lua.id(), "ramp");
        }
        Map<String, Integer> positions = new LinkedHashMap<>();
        for(int index = 0; index < 32; index++){
            positions.put("gradient" + index, positions.size());
            if(index < 8) positions.put("lua" + index, positions.size());
            if(index < 16) positions.put("map" + index, positions.size());
            positions.put("math" + index * 2, positions.size()); positions.put("math" + (index * 2 + 1), positions.size());
        }
        for(var node : graph.nodes()) positions.computeIfAbsent(node.id(), ignored -> positions.size());
        for(int index = 0; index < graph.nodes().size(); index++){
            var node = graph.nodes().get(index);
            int position = positions.get(node.id());
            graph.nodes().set(index, new AdvancedGraphDocument.Node(node.id(), node.type(), node.label(), position % 4 * 320, position / 4 * 420, node.data()));
        }
        check(graph.nodes().size() == 512, "The mixed workload fills the default graph capacity");
        return graph.copy();
    }

    private static void wire(AdvancedGraphDocument graph, String from, String output, String to, String input){
        graph.edges().add(new AdvancedGraphDocument.Edge("wire" + graph.edges().size(), from, output, to, input));
    }

    private static void defaultValue(AdvancedGraphDocument.Node node, String port, AdvancedGraphDocument.Value value){
        var defaults = node.data().getCompound("Defaults"); defaults.put(port, value.toTag()); node.data().put("Defaults", defaults);
    }

    private static AdvancedGraphDocument.Node node(String id, String type){
        return new AdvancedGraphDocument.Node(id, type, "", 0, 0, AdvancedGraphNodeFactory.createDefaultData(type, null));
    }

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGHEST) public static void preTick(ServerTickEvent.Pre event){
        if(!enabled()) return;
        tickStart = System.nanoTime();
        if(graph != null && phase >= 5) graph.variables().put("motion", AdvancedGraphDocument.Value.number(ticks % 101));
    }

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST) public static void tick(ServerTickEvent.Post event){
        if(!enabled() || controller == null) return;
        try{
            ticks++; tickTimes.add(System.nanoTime() - tickStart);
            if(phase == 5) openTimes.add(System.nanoTime() - tickStart);
            if(phase == 7) closedTimes.add(System.nanoTime() - tickStart);
            if(ticks % 200 == 0){
                var engine = controller.graphRuntimeForDraftSession();
                LogUtils.getLogger().info("GRAPH OBSERVATION progress phase={} ticks={} stages={} cycles={} live={} variable={} refreshes={}", phase, ticks, stages, cycles, engine.liveOutput("live", "value"), graph.variables().get("live"), engine.observationRefreshes());
                if(phase == 0) LogUtils.getLogger().info("GRAPH OBSERVATION mixed baseline math={} Lua result={} valid={} error={} ramp={} samples={}", engine.liveOutput("math63", "value"), engine.liveOutput("lua0", "result"), engine.liveOutput("lua0", "valid"), engine.liveOutput("lua0", "error"), engine.liveOutput("lua0", "rampSize"), engine.liveOutput("lua0", "samples") == null ? -1 : engine.liveOutput("lua0", "samples").payload().size());
                for(var viewer : event.getServer().getPlayerList().getPlayers()) if(viewer.containerMenu instanceof AdvancedContraptionControllerMenu menu){
                    var session = (AdvancedGraphDraftSession)get(menu, AdvancedContraptionControllerMenu.class, "draftSession");
                    if(session != null) LogUtils.getLogger().info("GRAPH OBSERVATION session following={} visible={} revision={} scope={}", get(session, AdvancedGraphDraftSession.class, "followingApplied"), ((com.rieno.gadgetsandgizmos.lib.graph.GraphDraftSession<?>)get(session, AdvancedGraphDraftSession.class, "session")).visible(), session.revision(), ((java.util.Set<?>)get(session, AdvancedGraphDraftSession.class, "observedNodes")).size());
                    if(ticks == 200 && session != null) compareSession(engine, session);
                }
            }
            if(ticks > Integer.getInteger("gadgetsngizmos.graphObservationSoakTicks", 200) + 12000) throw new AssertionError("Game checks timed out at phase " + phase);
            var players = event.getServer().getPlayerList().getPlayers();
            if(phase == 0){
                for(var player : players) if(ticks > 120 && player.tickCount > 40 && (!stages.containsKey(player.getUUID()) || stages.get(player.getUUID()) < 0 && ticks % 100 == 0)){
                    stages.put(player.getUUID(), -1); cycles.put(player.getUUID(), 0);
                    player.setGameMode(GameType.CREATIVE); player.connection.teleport(.5, 81, 3, 0, 0); open(player);
                }
                if(stages.size() < clients() || stages.values().stream().anyMatch(stage -> stage < 0)) return;
                check(stages.size() == clients(), "Every expected real client acknowledges its initial values");
                graph.variables().put("live", AdvancedGraphDocument.Value.number(2));
                phase = 1; phaseTick = ticks;
            }else if(phase == 1){
                if(stages.values().stream().anyMatch(stage -> stage < 1)) return;
                phase = 2; phaseTick = ticks;
            }else if(phase == 2){
                if(stages.values().stream().anyMatch(stage -> stage < 2)) return;
                check(graph.nodes().getFirst().data().getDouble("Value") == 0, "Independent draft edits cannot change the applied graph");
                check(privateDrafts.size() == clients(), "Every real client has an isolated draft simulation");
                phase = 3; phaseTick = ticks;
            }else if(phase == 3){
                for(var player : players){
                    int completed = cycles.getOrDefault(player.getUUID(), 0);
                    if(player.containerMenu instanceof AdvancedContraptionControllerMenu) continue;
                    if(completed < Integer.getInteger("gadgetsngizmos.graphObservationCycles", 100)) open(player);
                }
                if(cycles.values().stream().anyMatch(count -> count < Integer.getInteger("gadgetsngizmos.graphObservationCycles", 100))) return;
                for(var player : players) if(!(player.containerMenu instanceof AdvancedContraptionControllerMenu)) open(player);
                phase = 4; phaseTick = ticks;
            }else if(phase == 4){
                if(stages.values().stream().anyMatch(stage -> stage < 4)) return;
                for(var player : players) assertFollowing(player);
                idleRefreshes = controller.graphRuntimeForDraftSession().observationRefreshes();
                for(int index = 0; index < 8; index++) scriptSteps.put("lua" + index, controller.graphRuntimeForDraftSession().liveOutput("lua" + index, "steps").asNumber());
                phase = 5; phaseTick = ticks;
            }else if(phase == 5){
                for(var player : players) assertFollowing(player);
                if(ticks - phaseTick < Integer.getInteger("gadgetsngizmos.graphObservationSoakTicks", 200) || stages.values().stream().anyMatch(stage -> stage < 5)) return;
                long refreshes = controller.graphRuntimeForDraftSession().observationRefreshes() - idleRefreshes;
                check(refreshes < (ticks - phaseTick) * 120L, "Only the changing portion of the mixed graph refreshes across all viewers: " + refreshes);
                assertScriptsAdvanced();
                for(var player : players) player.closeContainer();
                phase = 6; phaseTick = ticks;
            }else if(phase == 6 && ticks - phaseTick > 10){
                check(((Map<?, ?>)get(controller.graphRuntimeForDraftSession(), GraphRuntime.class, "runtimeObservations")).isEmpty(), "Closing every real GUI releases observation subscriptions");
                phase = 7; phaseTick = ticks;
            }else if(phase == 7 && ticks - phaseTick >= 200){
                check(closedTicks > 150, "The same changing graph continues executing with every GUI closed");
                assertScriptsAdvanced();
                var sorted = tickTimes.stream().mapToLong(Long::longValue).sorted().toArray();
                LogUtils.getLogger().info("GRAPH OBSERVATION GAME CHECKS PASSED: {} assertions, {} clients, {} ticks, server tick p50={}ms p95={}ms p99={}ms",
                        checks, stages.size(), ticks, sorted[sorted.length / 2] / 1e6, sorted[sorted.length * 95 / 100] / 1e6, sorted[sorted.length * 99 / 100] / 1e6);
                LogUtils.getLogger().info("GRAPH OBSERVATION mixed workload: 512 nodes, 32 gradients (16 stops/100 samples), 8 running Lua loops, 64 arithmetic nodes, 16 nested maps; GUI-open p50={}ms p95={}ms; GUI-closed p50={}ms p95={}ms", percentile(openTimes, 50), percentile(openTimes, 95), percentile(closedTimes, 50), percentile(closedTimes, 95));
                event.getServer().halt(false); controller = null;
                return;
            }
            var count = controller.graphRuntimeForDraftSession().liveOutput("count", "value");
            if(phase == 7) closedTicks++;
            if(count != null){
                if(lastCount >= 0) check(count.asNumber() == lastCount + ticks - lastCountTick, "The applied scheduler executes exactly once per server tick regardless of GUIs");
                lastCount = count.asNumber(); lastCountTick = ticks;
            }
        }catch(Throwable failure){ fail(event.getServer(), failure); controller = null; }
    }

    private static void assertScriptsAdvanced(){
        for(var entry : scriptSteps.entrySet()){
            var engine = controller.graphRuntimeForDraftSession();
            check(engine.liveOutput(entry.getKey(), "steps").asNumber() > entry.getValue(), "Real Lua coroutines keep running across GUI lifecycle changes");
            check(engine.liveOutput(entry.getKey(), "valid").asBoolean(), "The mixed Lua workload remains valid");
            check(engine.liveOutput(entry.getKey(), "samples").payload().size() >= 32, "Lua publishes structured output through the actual runtime");
        }
    }

    private static double percentile(List<Long> samples, int percentile){
        var sorted = samples.stream().mapToLong(Long::longValue).sorted().toArray();
        return sorted[Math.min(sorted.length - 1, sorted.length * percentile / 100)] / 1e6;
    }

    private static void compareSession(GraphRuntime engine, AdvancedGraphDraftSession session) throws Exception{
        var applied = (AdvancedGraphDocument)get(engine, GraphRuntime.class, "compiledGraph");
        var draft = ((com.rieno.gadgetsandgizmos.lib.graph.GraphDraftSession<AdvancedGraphDocument>)get(session, AdvancedGraphDraftSession.class, "session")).graph();
        LogUtils.getLogger().info("GRAPH OBSERVATION compiled source nodes={} draft nodes={}", applied == null ? -1 : applied.nodes().size(), draft.nodes().size());
        if(applied == null) return;
        var before = AdvancedGraphFunctions.expandForRuntime(applied); var next = AdvancedGraphFunctions.expandForRuntime(draft);
        var method = GraphRuntime.class.getDeclaredMethod("previewNodeData", AdvancedGraphDocument.Node.class); method.setAccessible(true);
        Map<String, AdvancedGraphDocument.Node> nodes = new HashMap<>(); before.nodes().forEach(node -> nodes.put(node.id(), node));
        int logged = 0;
        for(var node : next.nodes()){
            var previous = nodes.get(node.id());
            if(previous == null || !Objects.equals(method.invoke(null, previous), method.invoke(null, node))){
                LogUtils.getLogger().info("GRAPH OBSERVATION node mismatch {} source={} draft={}", node.id(), previous == null ? "missing" : method.invoke(null, previous), method.invoke(null, node));
                if(++logged >= 4) break;
            }
        }
    }

    private static void assertFollowing(ServerPlayer player) throws Exception{
        check(player.containerMenu instanceof AdvancedContraptionControllerMenu, "The real graph menu remains open throughout the soak");
        var session = (AdvancedGraphDraftSession)get(player.containerMenu, AdvancedContraptionControllerMenu.class, "draftSession");
        check(session != null && (boolean)get(session, AdvancedGraphDraftSession.class, "followingApplied"), "The unchanged editor follows actual execution");
        var state = (com.rieno.gadgetsandgizmos.lib.graph.GraphDraftSession<?>)get(session, AdvancedGraphDraftSession.class, "session");
        check(state.visible(), "A visible, heartbeat-maintained subscription is active during the test");
        if(phase == 5 && ticks - phaseTick > 20){
            var engine = controller.graphRuntimeForDraftSession();
            var next = engine.runtimeChanges((UUID)get(session, AdvancedGraphDraftSession.class, "streamId"), (long)get(session, AdvancedGraphDraftSession.class, "sequence"), 1);
            check(!next.reset(), "A continuously subscribed mixed graph never falls behind journal retention");
            if(!next.events().isEmpty()){
                long age = player.level().getGameTime() - next.events().getFirst().tick();
                check(age <= 4, "Mixed graph publication remains within four server ticks of actual execution: age=" + age + ", sequence=" + get(session, AdvancedGraphDraftSession.class, "sequence") + ", player=" + player.getGameProfile().getName());
            }
        }
    }

    private static void open(ServerPlayer player){ player.openMenu(controller, controller::sendToMenu); }
    private static void fail(net.minecraft.server.MinecraftServer server, Throwable failure){ LogUtils.getLogger().error("GRAPH OBSERVATION GAME CHECKS FAILED", failure); server.halt(false); }
    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
    static Object get(Object target, Class<?> owner, String name) throws Exception{ Field field = owner.getDeclaredField(name); field.setAccessible(true); return field.get(target); }
    static void set(Object target, Class<?> owner, String name, Object value) throws Exception{ Field field = owner.getDeclaredField(name); field.setAccessible(true); field.set(target, value); }

    public record Ack(int stage, int cycles) implements CustomPacketPayload{
        static final Type<Ack> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("createthrusters", "graph_observation_test_ack"));
        static final StreamCodec<RegistryFriendlyByteBuf, Ack> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeVarInt(value.stage()); buf.writeVarInt(value.cycles());
        }, buf -> new Ack(buf.readVarInt(), buf.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type(){ return TYPE; }
    }

    @EventBusSubscriber(modid = "createthrusters", bus = EventBusSubscriber.Bus.MOD)
    public static final class Packets{
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event){
            if(!enabled()) return;
            event.registrar("1").playToServer(Ack.TYPE, Ack.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
                if(!(ctx.player() instanceof ServerPlayer player)) return;
                if(payload.stage() == 2){
                    try{
                        check(player.containerMenu instanceof AdvancedContraptionControllerMenu, "Private edits are acknowledged from a real graph menu");
                        var session = (AdvancedGraphDraftSession)get(player.containerMenu, AdvancedContraptionControllerMenu.class, "draftSession");
                        check(session != null && !(boolean)get(session, AdvancedGraphDraftSession.class, "followingApplied"), "Edited drafts execute independently");
                        privateDrafts.add(player.getUUID());
                    }catch(Throwable failure){ fail(player.getServer(), failure); return; }
                }
                stages.merge(player.getUUID(), payload.stage(), Math::max);
                cycles.merge(player.getUUID(), payload.cycles(), Math::max);
            }));
        }
    }
}
