package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphCatalog;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.GraphRuntime;
import com.rieno.gadgetsandgizmos.lib.discovery.SableSubLevelResidency;
import com.rieno.gadgetsandgizmos.lib.graph.ScmChunkLoadingNode;
import com.rieno.gadgetsandgizmos.lib.util.ServerTickEndTasks;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ShipChunkLoadingTest{
    @Test void graphPulsesSetOrToggleOnlyOnTheAppliedGraph(){
        var controller = mock(AdvancedContraptionControllerBlockEntity.class);
        when(controller.isScmChunkLoading()).thenReturn(true);
        when(controller.setScmChunkLoading(anyBoolean())).thenReturn(true);
        assertTrue(AdvancedGraphCatalog.isShipControlType(ScmChunkLoadingNode.TYPE));
        assertFalse(AdvancedGraphCatalog.isScmActionDispatchType(ScmChunkLoadingNode.TYPE));
        try(var catalog = mockStatic(AdvancedGraphCatalog.class, CALLS_REAL_METHODS)){
            catalog.when(() -> AdvancedGraphCatalog.isNodeDisabled(ScmChunkLoadingNode.TYPE)).thenReturn(false);
            var graph = graph("toggle");
            new GraphRuntime(controller, true).tick(graph, false);
            verify(controller, never()).setScmChunkLoading(anyBoolean());
            new GraphRuntime(controller).tick(graph, false);
            verify(controller).setScmChunkLoading(false);
            new GraphRuntime(controller).tick(graph("exec"), false);
            verify(controller).setScmChunkLoading(true);
        }
    }

    private static AdvancedGraphDocument graph(String port){
        var graph = new AdvancedGraphDocument();
        graph.nodes().add(new AdvancedGraphDocument.Node("tick", "event_tick", "", 0, 0, new CompoundTag()));
        var data = new CompoundTag();
        data.putBoolean("Value", true);
        graph.nodes().add(new AdvancedGraphDocument.Node("on", "constant_boolean", "", 0, 0, data));
        graph.nodes().add(new AdvancedGraphDocument.Node("load", ScmChunkLoadingNode.TYPE, "", 0, 0, new CompoundTag()));
        graph.edges().add(new AdvancedGraphDocument.Edge("pulse", "tick", "exec", "load", port));
        graph.edges().add(new AdvancedGraphDocument.Edge("value", "on", "value", "load", "enabled"));
        return graph;
    }

    @Test void unmountedControllerRejectsChunkLoading(){
        var controller = mock(AdvancedContraptionControllerBlockEntity.class);
        when(controller.setScmChunkLoading(anyBoolean())).thenCallRealMethod();
        assertFalse(ScmChunkLoadingNode.execute(controller, "toggle", () -> fail("Toggle sampled Enabled")));
        verify(controller, never()).sendData();
    }

    @Test void lookaheadWorksWithoutForceLoadTicketsAndSkipsTerrainAlreadyLoading(){
        var level = mock(ServerLevel.class);
        var server = mock(MinecraftServer.class);
        var chunks = mock(ServerChunkCache.class);
        when(level.getServer()).thenReturn(server);
        when(level.getChunkSource()).thenReturn(chunks);
        when(server.getAverageTickTimeNanos()).thenReturn(200_000_000L);
        when(server.isSameThread()).thenReturn(true);
        when(chunks.hasChunk(anyInt(), eq(0))).thenAnswer(call -> call.getArgument(0, Integer.class) < 3);
        var body = mock(ServerSubLevel.class);
        var bounds = new BoundingBox3d(5, 64, 5, 9, 69, 9);
        when(body.getLevel()).thenReturn(level);
        when(body.getUniqueId()).thenReturn(UUID.randomUUID());
        when(body.boundingBox()).thenReturn(bounds);
        var handle = mock(RigidBodyHandle.class);
        when(handle.isValid()).thenReturn(true);
        when(handle.getLinearVelocity(any(Vector3d.class))).thenReturn(new Vector3d(64, 0, 0));
        try(var handles = mockStatic(RigidBodyHandle.class);
            var lookahead = new SableSubLevelResidency.TerrainLookahead()){
            handles.when(() -> RigidBodyHandle.of(body)).thenReturn(handle);
            lookahead.synchronize(List.of(body));
            verify(chunks, never()).addRegionTicket(any(), any(), anyInt(), any());
            ServerTickEndTasks.tick(new ServerTickEvent.Post(() -> true, server));
            verify(chunks).addRegionTicket(any(), eq(new ChunkPos(3, 0)), eq(0), any(UUID.class));
            verify(chunks, times(1)).addRegionTicket(any(), any(), anyInt(), any());
        }
        verify(chunks).removeRegionTicket(any(), eq(new ChunkPos(3, 0)), eq(0), any(UUID.class));
    }
}
