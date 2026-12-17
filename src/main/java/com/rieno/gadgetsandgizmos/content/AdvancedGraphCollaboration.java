package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.graph.GraphCollaboration;
import com.rieno.gadgetsandgizmos.neoforge.network.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

// Bind one controller's shared draft to authenticated menus; execution is shared while readers keep independent cursors.
public final class AdvancedGraphCollaboration{
    public static final Set<String> LOCAL_FIELDS = Set.of("Revision", "ViewportX", "ViewportY", "ViewportZoom");
    private static final int[] COLORS = {0xFF5CC8FF, 0xFFFFB65C, 0xFF93E27C, 0xFFD69BFF, 0xFFFF7EA7, 0xFF61E2CF};
    private final AdvancedContraptionControllerBlockEntity controller;
    private final GraphCollaboration document;
    private final Map<UUID, Member> members = new LinkedHashMap<>();
    private AdvancedGraphDraftSession execution;
    private AdvancedGraphDocument graph;
    private long tick = Long.MIN_VALUE;
    private long presenceVersion = -1;
    private ListTag presence = new ListTag();

    private static final class Member{
        final ServerPlayer player; final AdvancedContraptionControllerMenu menu; final UUID session;
        final Object transfer = new Object(); final AdvancedGraphDraftSession reader;
        Set<String> observed = Set.of(); boolean visible = true;
        long revision = -1, acknowledged = -1, presence = -1, rejected = -1;
        Member(ServerPlayer player, AdvancedContraptionControllerMenu menu, UUID session, AdvancedGraphDraftSession execution){
            this.player = player; this.menu = menu; this.session = session; reader = new AdvancedGraphDraftSession(menu.getMenuConfigTargetBlockEntity(), player.getUUID(), execution);
        }
    }

    public AdvancedGraphCollaboration(AdvancedContraptionControllerBlockEntity controller){
        this.controller = controller; graph = controller.getDraftGraph(); document = new GraphCollaboration(graph.toTag(), LOCAL_FIELDS);
    }

    public AdvancedGraphDocument snapshotGraph(int savedRevision){ var result = AdvancedGraphDocument.fromTag(document.snapshot()); result.setRevision(savedRevision); return result; }
    public CompoundTag snapshot(int savedRevision){ var tag = document.snapshot(); tag.putInt("Revision", savedRevision); return tag; }
    public int members(){ return members.size(); }
    public GraphCollaboration document(){ return document; }

    public AdvancedGraphDraftSession join(ServerPlayer player, AdvancedContraptionControllerMenu menu, UUID session){
        Member previous = members.get(player.getUUID()); if(previous != null) leave(player.getUUID(), previous.menu);
        if(!document.join(player.getUUID())) return null;
        if(execution == null){ execution = new AdvancedGraphDraftSession(controller, null); execution.replaceValidated(document.revision(), AdvancedGraphDocument.fromTag(document.snapshot())); }
        var member = new Member(player, menu, session, execution); members.put(player.getUUID(), member);
        publish(member); return member.reader;
    }

    public void observe(UUID player, Set<String> selected){
        var member = members.get(player); if(member == null) return;
        member.observed = Set.copyOf(selected); subscriptions(); member.reader.observeNodes(selected);
    }

    public void visible(UUID player, boolean visible){
        var member = members.get(player); if(member == null || member.visible == visible) return;
        if(!visible) member.reader.releaseKeys();
        member.visible = visible; subscriptions();
    }

    private void subscriptions(){
        if(execution == null) return;
        Set<String> selected = new HashSet<>(); boolean visible = false;
        for(var member : members.values()) if(member.visible){ visible = true; selected.addAll(member.observed); }
        execution.visible(visible); execution.observeNodes(selected);
    }

    public void message(ServerPlayer player, CompoundTag request){
        var member = members.get(player.getUUID()); if(member == null) return;
        switch(request.getString("Kind")){
            case "Edit" -> {
                long command = request.getLong("Command");
                GraphCollaboration.Change changed = null;
                try{
                    changed = document.edit(player.getUUID(), command, request.getLong("Base"), request.getCompound("Delta"), candidate -> {
                        int nodes = candidate.getList("Nodes", Tag.TAG_COMPOUND).size(), edges = candidate.getList("Edges", Tag.TAG_COMPOUND).size();
                        for(Tag item : candidate.getList("Functions", Tag.TAG_COMPOUND)){
                            nodes += ((CompoundTag)item).getList("Nodes", Tag.TAG_COMPOUND).size(); edges += ((CompoundTag)item).getList("Edges", Tag.TAG_COMPOUND).size();
                        }
                        if(nodes > AdvancedGraphDocument.maxNodes() || edges > AdvancedGraphDocument.MAX_EDGES || candidate.sizeInBytes() > AdvancedGraphDocument.MAX_SERIALIZED_BYTES) return null;
                        var next = AdvancedGraphDocument.fromTag(candidate); prune(next.nodes(), next.edges());
                        for(var function : next.functions()) prune(function.nodes(), function.edges());
                        if(!controller.canEditGraph(graph, next) || !controller.getComputeBudget().ramAllows(graph, next)) return null;
                        graph = next; return next.toTag();
                    });
                }catch(IllegalArgumentException ignored){}
                if(changed == null){ member.rejected = command; member.revision = -1; }
                else controller.setChanged();
            }
            case "Cursor" -> {
                try{ document.cursor(player.getUUID(), player.getGameProfile().getName(), request.getString("Scope"), request.getDouble("X"), request.getDouble("Y"),
                        COLORS[Math.floorMod(player.getUUID().hashCode(), COLORS.length)], player.level().getGameTime()); }
                catch(IllegalArgumentException ignored){}
            }
            case "Resync" -> { member.revision = -1; publish(member); }
            default -> {}
        }
    }

    private static void prune(List<AdvancedGraphDocument.Node> nodes, List<AdvancedGraphDocument.Edge> edges){
        com.rieno.gadgetsandgizmos.lib.graph.edit.GraphConnections.prune(nodes, edges,
                (target, port) -> "exec".equals(AdvancedGraphCatalog.inputs(target).get(port)));
    }

    public void tick(long now){
        if(tick == now || execution == null) return;
        tick = now; document.expireCursors(now);
        if(execution.revision() != document.revision()) execution.replaceValidated(document.revision(), graph.copy());
        execution.tick(now);
        for(var member : members.values()) publish(member);
    }

    private CompoundTag envelope(){
        var tag = new CompoundTag(); tag.putBoolean("Enabled", true); tag.putLong("Revision", document.revision()); return tag;
    }

    private void publish(Member member){
        long acknowledged = document.acknowledged(member.player.getUUID());
        if(member.rejected < 0 && member.revision == document.revision() && member.acknowledged == acknowledged && member.presence == document.presenceRevision()) return;
        if(!CTPayloadTransfers.CHANNEL.canSendToPlayerAsync(member.player, member.transfer)) return;
        var message = envelope(); var changes = document.changes(member.revision);
        if(changes == null || member.rejected >= 0){ message.putBoolean("Full", true); message.put("Document", document.snapshot()); }
        else{
            var edits = new ListTag();
            for(var change : changes){ var entry = new CompoundTag(); entry.putLong("Base", change.base()); entry.putLong("Revision", change.revision()); entry.put("Delta", change.patch()); edits.add(entry); }
            message.put("Changes", edits);
        }
        message.putLong("Acknowledged", acknowledged);
        if(member.rejected >= 0) message.putLong("Rejected", member.rejected);
        if(member.presence != document.presenceRevision()){
            if(presenceVersion != document.presenceRevision()){
                presenceVersion = document.presenceRevision(); presence = new ListTag();
                for(var cursor : document.cursors()){
                    var tag = new CompoundTag(); tag.putUUID("Player", cursor.player()); tag.putString("Name", cursor.name()); tag.putString("Scope", cursor.scope());
                    tag.putDouble("X", cursor.x()); tag.putDouble("Y", cursor.y()); tag.putInt("Color", cursor.color()); presence.add(tag);
                }
            }
            message.put("Presence", presence);
        }
        send(member, message, true);
    }

    private void send(Member member, CompoundTag message, boolean updateCursor){
        var root = new CompoundTag(); root.put("Collaboration", message);
        long rejected = member.rejected;
        if(CTPayloadTransfers.CHANNEL.trySendToPlayerAsync(member.player, member.transfer,
                () -> new AdvancedControllerDraftRuntimePayload(member.menu.containerId, member.session, document.revision(), true, root),
                () -> { member.revision = -1; member.presence = -1; member.rejected = Math.max(member.rejected, rejected); })){
            if(updateCursor){ member.rejected = -1; member.revision = document.revision(); member.acknowledged = document.acknowledged(member.player.getUUID()); member.presence = document.presenceRevision(); }
        }
    }

    public void luaFunctionChanged(String id, com.rieno.gadgetsandgizmos.lib.script.ScriptFunction function){
        var next = AdvancedGraphDocument.fromTag(document.snapshot());
        if(function == null) AdvancedLuaFunctions.remove(next, id);
        else{
            next.luaFunctions().removeIf(previous -> id.equals(previous.id()));
            next.luaFunctions().add(com.rieno.gadgetsandgizmos.lib.script.ScriptFunction.fromTag(function.toTag()));
            for(var node : AdvancedLuaFunctions.nodes(next)) if(id.equals(node.data().getString(com.rieno.gadgetsandgizmos.lib.script.ScriptFunction.REFERENCE))) function.apply(node.data());
            AdvancedLuaFunctions.synchronize(next);
        }
        saved(next.toTag());
    }

    public void saved(CompoundTag graph){
        document.replace(graph); this.graph = AdvancedGraphDocument.fromTag(graph); controller.setChanged();
    }

    public void leave(UUID player, AdvancedContraptionControllerMenu menu){
        var member = members.get(player); if(member == null || member.menu != menu) return;
        members.remove(player); document.leave(player); member.reader.close(); CTPayloadTransfers.CHANNEL.cancelPending(member.player, member.transfer);
        if(members.isEmpty()){ execution.close(); execution = null; }else subscriptions();
    }

    public void close(){
        for(var member : List.copyOf(members.values())) leave(member.player.getUUID(), member.menu);
    }
}
