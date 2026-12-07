package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerDraftRuntimePayload;
import com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers;
import com.rieno.gadgetsandgizmos.lib.network.PayloadTransferBuffer;
import com.rieno.gadgetsandgizmos.lib.network.PayloadTransferChannel;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;

// Reproduce telemetry recording with a real editor menu and deliberately blocked outbound transport.
public final class GraphStructuredServerChecks{
    private static int checks;
    private static Method programFor, tickProgram;

    public static void run(ServerLevel level) throws Exception{
        programFor = GraphRuntime.class.getDeclaredMethod("programFor", AdvancedGraphDocument.class); programFor.setAccessible(true);
        tickProgram = GraphRuntime.class.getDeclaredMethod("tickProgram", programFor.getReturnType(), long.class, boolean.class); tickProgram.setAccessible(true);
        transport(level.registryAccess()); recording(level);
        com.mojang.logging.LogUtils.getLogger().info("STRUCTURED ACC SERVER CHECKS PASSED: {} assertions", checks);
    }

    private static Object field(Object owner, Class<?> type, String name) throws Exception{
        Field field = type.getDeclaredField(name); field.setAccessible(true); return field.get(owner);
    }
    private static void set(Object owner, Class<?> type, String name, Object value) throws Exception{
        Field field = type.getDeclaredField(name); field.setAccessible(true); field.set(owner, value);
    }

    private static void transport(RegistryAccess registries) throws Exception{
        var channel = CTPayloadTransfers.CHANNEL; var connection = new Connection(PacketFlow.CLIENTBOUND);
        Method send = PayloadTransferChannel.class.getDeclaredMethod("send", Connection.class, RegistryAccess.class, CustomPacketPayload.class,
                PacketFlow.class, Consumer.class, Object.class, boolean.class); send.setAccessible(true);
        byte[] data = new byte[2 * 1024 * 1024]; new Random(113).nextBytes(data);
        var changes = new CompoundTag(); changes.putByteArray("Entropy", data);
        var payload = new AdvancedControllerDraftRuntimePayload(1, UUID.randomUUID(), 1, true, changes);
        var assembler = new PayloadTransferBuffer(); int[] completed = {0};
        Consumer<CustomPacketPayload> receive = message -> {
            try{
                Class<?> type = message.getClass();
                Object[] values = new Object[4]; String[] names = {"id", "total", "offset", "data"};
                for(int index = 0; index < names.length; index++){ Method read = type.getDeclaredMethod(names[index]); read.setAccessible(true); values[index] = read.invoke(message); }
                byte[] bytes = assembler.receive((UUID)values[0], (int)values[1], (int)values[2], (byte[])values[3], System.nanoTime());
                if(bytes != null){
                    var buffer = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(bytes), registries);
                    try{
                        var decoded = AdvancedControllerDraftRuntimePayload.STREAM_CODEC.decode(buffer);
                        check(Arrays.equals(decoded.changes().getByteArray("Entropy"), data), "A paced transfer reconstructs exact encoded payload bytes"); completed[0]++;
                    }finally{ buffer.release(); }
                }
            }catch(Exception error){ throw new RuntimeException(error); }
        };
        int admitted = 0;
        for(int attempt = 0; attempt < 18; attempt++) if((boolean)send.invoke(channel, connection, registries, payload, PacketFlow.CLIENTBOUND, receive, "transfer" + attempt, true)) admitted++;
        check(admitted > 1 && admitted < 18, "A saturated real transfer channel defers admission without queue-full exceptions");
        try{
            send.invoke(channel, connection, registries, payload, PacketFlow.CLIENTBOUND, receive, "strict-overflow", false);
            throw new AssertionError("Expected the original strict transport failure");
        }catch(InvocationTargetException failure){
            check(failure.getCause() instanceof IllegalArgumentException && failure.getCause().getMessage().equals("Payload transfer queue is full"),
                    "The regression reproduces the reported strict queue overflow before verifying paced menu admission");
        }
        var queues = (Map<?, ?>)field(channel, PayloadTransferChannel.class, "outgoing"); Object queue = queues.get(connection);
        check((int)field(queue, queue.getClass(), "bytes") <= 32 * 1024 * 1024, "Real queued bytes stay inside the connection limit");
        for(int tick = 0; tick < 1000 && completed[0] < admitted; tick++) PayloadTransferChannel.flush(connection);
        check(completed[0] == admitted && (int)field(queue, queue.getClass(), "bytes") == 0, "Every accepted transfer arrives once and releases its reserved bytes");
        PayloadTransferChannel.clear(connection);
    }

    private static final class Host extends AdvancedContraptionControllerBlockEntity{
        AdvancedGraphDocument graph;
        GraphRuntime engine;
        Host(ServerLevel level, AdvancedGraphDocument graph){
            super(new BlockPos(0, 100, 0), CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState()); setLevel(level);
            this.graph = graph; this.engine = new GraphRuntime(this);
        }
        @Override public AdvancedGraphDocument getActiveGraph(){ return graph == null ? super.getActiveGraph() : graph; }
        @Override public AdvancedGraphDocument getDraftGraph(){ return graph == null ? super.getDraftGraph() : graph; }
        @Override public GraphRuntime graphRuntimeForDraftSession(){ return engine == null ? super.graphRuntimeForDraftSession() : engine; }
        @Override public void markGraphRuntimeChanged(String variable){ engine.enqueue("variable:" + variable); }
        @Override public boolean canEditGraph(AdvancedGraphDocument previous, AdvancedGraphDocument next){ return true; }
    }

    private static AdvancedGraphDocument.Node node(String id, String type){ return new AdvancedGraphDocument.Node(id, type, "", 0, 0, AdvancedGraphNodeFactory.createDefaultData(type, null)); }
    private static void wire(AdvancedGraphDocument graph, String from, String output, String to, String input){ graph.edges().add(new AdvancedGraphDocument.Edge("edge" + graph.edges().size(), from, output, to, input)); }
    private static void value(AdvancedGraphDocument.Node node, String port, AdvancedGraphDocument.Value value){ var defaults = node.data().getCompound("Defaults"); defaults.put(port, value.toTag()); node.data().put("Defaults", defaults); }

    private static void recording(ServerLevel level) throws Exception{
        var graph = new AdvancedGraphDocument(); var update = node("update", "event_tick"); var limit = node("limit", "do_n");
        value(limit, "count", AdvancedGraphDocument.Value.number(240)); graph.nodes().addAll(List.of(update, limit)); wire(graph, "update", "exec", "limit", "exec");
        for(int channel = 0; channel < 4; channel++){
            String suffix = Integer.toString(channel); var read = node("read" + suffix, "variable_get"); read.data().putString("Variable", "record" + suffix);
            var sample = node("sample" + suffix, "variable_get"); sample.data().putString("Variable", "sample" + suffix);
            var row = node("row" + suffix, "map_create"); value(row, "key", AdvancedGraphDocument.Value.string("sample"));
            var append = node("append" + suffix, "arr_add"); var store = node("store" + suffix, "variable_set"); store.data().putString("Variable", "record" + suffix);
            store.data().putString("VariableType", "list");
            store.data().getCompound("DynamicInputs").putString("value", "list");
            store.data().getCompound("DynamicInputs").putString("default", "list");
            store.data().getCompound("DynamicOutputs").putString("value", "list");
            value(store, "type", AdvancedGraphDocument.Value.string("list"));
            value(store, "default", AdvancedGraphDocument.Value.list(new CompoundTag()));
            graph.variables().put("record" + suffix, AdvancedGraphDocument.Value.list(new CompoundTag())); graph.variables().put("sample" + suffix, AdvancedGraphDocument.Value.number(0));
            graph.nodes().addAll(List.of(read, sample, row, append, store));
            wire(graph, read.id(), "value", append.id(), "Arr"); wire(graph, sample.id(), "value", row.id(), "value"); wire(graph, row.id(), "map", append.id(), "Item");
            wire(graph, append.id(), "Out Arr", store.id(), "value"); wire(graph, "limit", "exec", store.id(), "exec");
        }
        var host = new Host(level, graph); Object program = programFor.invoke(host.engine, graph);
        var player = FakePlayerFactory.getMinecraft(level); player.setPos(.5, 100.5, .5);
        var session = new AdvancedGraphDraftSession(host, player.getUUID());
        check(session.edit(-1, 0, true, graph.toTag()), "The editor accepts the saved legacy On Update recording graph");
        check((boolean)field(session, AdvancedGraphDraftSession.class, "followingApplied"), "An unchanged editor follows the applied runtime instead of executing the recording twice");
        var menu = new AdvancedContraptionControllerMenu(43, player.getInventory(), host){ @Override public boolean stillValid(Player viewer){ return true; } };
        set(menu, AdvancedContraptionControllerMenu.class, "draftSession", session); set(menu, AdvancedContraptionControllerMenu.class, "draftSessionId", UUID.randomUUID());
        set(menu, AdvancedContraptionControllerMenu.class, "draftHeartbeat", level.getGameTime());
        var connection = player.connection.getConnection();
        byte[] entropy = new byte[2 * 1024 * 1024]; new Random(16).nextBytes(entropy); var blocker = new CompoundTag(); blocker.putByteArray("Entropy", entropy);
        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerDraftRuntimePayload(0, UUID.randomUUID(), 0, true, blocker));
        for(int tick = 1; tick <= 270; tick++){
            for(int channel = 0; channel < 4; channel++) graph.variables().put("sample" + channel, AdvancedGraphDocument.Value.number(tick + channel * .1));
            tickProgram.invoke(host.engine, program, (long)tick, false); session.tick(tick); menu.broadcastChanges();
        }
        for(int channel = 0; channel < 4; channel++) check(graph.variables().get("record" + channel).payload().size() == 240,
                "Each persistent MAP list stops at exactly 240 samples with the editor open: " + graph.variables().get("record" + channel).type()
                        + " size " + graph.variables().get("record" + channel).payload().size() + " diagnostics " + host.engine.diagnostics());
        var beforeIdle = host.engine.runtimeChanges(null, 0);
        for(int tick = 271; tick <= 771; tick++){ tickProgram.invoke(host.engine, program, (long)tick, false); session.tick(tick); menu.broadcastChanges(); }
        var afterIdle = host.engine.runtimeChanges(beforeIdle.streamId(), beforeIdle.sequence());
        check(!afterIdle.reset() && afterIdle.events().stream().allMatch(event -> event.channel() == com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.PULSE),
                "An idle editor does not create new value changes after recording ends, while legacy pulses continue");
        var queues = (Map<?, ?>)field(CTPayloadTransfers.CHANNEL, PayloadTransferChannel.class, "outgoing"); var queue = queues.get(connection);
        check(queue != null && ((Collection<?>)field(queue, queue.getClass(), "pending")).size() <= 2, "A blocked editor retains at most its accepted transfer and an unrelated baseline");
        check(field(menu, AdvancedContraptionControllerMenu.class, "draftSession") == session, "The recording test keeps the authenticated editor session open");
        for(int tick = 0; tick < 100; tick++){ PayloadTransferChannel.flush(connection); menu.broadcastChanges(); }
        var saved = AdvancedGraphDocument.fromTag(graph.toTag());
        for(int channel = 0; channel < 4; channel++) check(saved.variables().get("record" + channel).payload().equals(graph.variables().get("record" + channel).payload()), "Save/export preserves the full recorded collection");
        menu.removed(player); PayloadTransferChannel.clear(connection);
        var reopened = new AdvancedGraphDraftSession(host, player.getUUID());
        check(reopened.edit(-1, 0, true, graph.toTag()), "An editor opened after recording accepts the completed graph");
        reopened.observeNodes(Set.of("read0"));
        var selected = reopened.peekChanges();
        check(selected.reset() && selected.events().stream().filter(event -> event.channel() != com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeJournal.Channel.PULSE)
                        .allMatch(event -> event.key().startsWith("read0:")), "Editor baselines contain only requested node ports and omit unused variable copies");
        var reopenedMenu = new AdvancedContraptionControllerMenu(44, player.getInventory(), host){ @Override public boolean stillValid(Player viewer){ return true; } };
        set(reopenedMenu, AdvancedContraptionControllerMenu.class, "draftSession", reopened); set(reopenedMenu, AdvancedContraptionControllerMenu.class, "draftSessionId", UUID.randomUUID());
        set(reopenedMenu, AdvancedContraptionControllerMenu.class, "draftHeartbeat", level.getGameTime());
        CTPayloadTransfers.CHANNEL.sendToPlayer(player, new AdvancedControllerDraftRuntimePayload(0, UUID.randomUUID(), 0, true, blocker));
        for(int tick = 800; tick < 1300; tick++){ reopened.tick(tick); reopenedMenu.broadcastChanges(); }
        queue = queues.get(connection);
        check(queue != null && ((Collection<?>)field(queue, queue.getClass(), "pending")).size() <= 2,
                "Opening and leaving the editor after recording completes cannot accumulate full baselines");
        reopened.observeNodes(Set.of("read1"));
        var switched = reopened.peekChanges();
        check(switched.reset() && switched.events().stream().anyMatch(event -> event.key().equals("read1:value") && event.value().payload().size() == 240),
                "Switching editor scope establishes the complete current value for newly observed ports");
        for(int channel = 0; channel < 4; channel++) check(graph.variables().get("record" + channel).payload().size() == 240, "Post-recording observation cannot append into persistent variables");
        reopenedMenu.removed(player); PayloadTransferChannel.clear(connection); host.engine.clear();
    }

    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); checks++; }
}
