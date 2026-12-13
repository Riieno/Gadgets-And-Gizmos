package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.neoforge.GraphV2ThemeData;
import com.rieno.gadgetsandgizmos.neoforge.ControllerGraphWebServer;
import com.rieno.gadgetsandgizmos.lib.control.BlockSignalOverrides;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import com.rieno.gadgetsandgizmos.neoforge.network.ContraptionNetworkLinkerSnapshotPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Retain controller services and linker lifecycle in every supported runtime
public final class AccServerEvents{
    private AccServerEvents(){}

    public static void register(){
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(AccServerEvents::tick);
        bus.addListener(AccServerEvents::chunkLoaded);
        bus.addListener(AccServerEvents::chunkUnloaded);
        bus.addListener(EventPriority.LOWEST, AccServerEvents::blockBroken);
        bus.addListener(EventPriority.HIGHEST, AccServerEvents::stopping);
        bus.addListener(AccServerEvents::stopped);
        bus.addListener(ControllerGraphWebServer::onServerStarted);
        bus.addListener(ControllerGraphWebServer::onServerStopped);
        bus.addListener((net.neoforged.neoforge.event.AddReloadListenerEvent evt) -> evt.addListener(GraphV2ThemeData.RELOAD_LISTENER));
    }
    private static void tick(ServerTickEvent.Post evt){ ContraptionNetworkLinkerTracker.get(evt.getServer()).tick(evt.getServer()); }
    private static void chunkLoaded(ChunkEvent.Load evt){
        if(evt.getLevel() instanceof ServerLevel level){
            var pos = evt.getChunk().getPos();
            level.getServer().execute(() -> ContraptionNetworkLinkerTracker.get(level.getServer()).targetChunkLoaded(level, pos));
        }
    }
    private static void chunkUnloaded(ChunkEvent.Unload evt){
        if(evt.getLevel() instanceof ServerLevel level) BlockSignalOverrides.forgetChunk(level, evt.getChunk().getPos());
        requestReconciliation(evt);
    }
    private static void requestReconciliation(ChunkEvent evt){
        if(evt.getLevel() instanceof ServerLevel level)
            level.getServer().execute(() -> ContraptionNetworkLinkerTracker.get(level.getServer()).requestReconciliation());
    }
    private static void blockBroken(BlockEvent.BreakEvent evt){
        if(evt.isCanceled() || !(evt.getPlayer().level() instanceof ServerLevel level)) return;
        var pos = evt.getPos().immutable();
        var scope = WorldSpaces.containingId(level, pos);
        String id = BuiltInRegistries.BLOCK.getKey(evt.getState().getBlock()).toString();
        ControllerSqliteStore.removeLinkedBlockAssignments(level, pos, scope, id);
        ContraptionNetworkLinkerTracker.get(level.getServer()).clearLinks(level,
                (target, world) -> ContraptionNetworkLinkerTracker.matchesBrokenTarget(target, pos, scope, id));
    }
    private static void stopping(ServerStoppingEvent evt){
        ControllerRuntimeObserver.clear(evt.getServer());
        ContraptionNetworkLinkerTracker.beginShutdownIfLoaded(evt.getServer());
        BlockSignalOverrides.clearAll();
        ContraptionNetworkLinkerSnapshotPayload.clearServerState();
    }
    private static void stopped(ServerStoppedEvent evt){
        ContraptionNetworkLinkerTracker.finishShutdown(evt.getServer());
        ControllerSqliteStore.closeAll();
    }
}
