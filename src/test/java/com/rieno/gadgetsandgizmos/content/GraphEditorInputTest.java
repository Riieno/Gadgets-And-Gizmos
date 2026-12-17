package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.acc.AccComputeBudget;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDraftSession;
import com.rieno.gadgetsandgizmos.content.advanced.GraphRuntime;
import com.rieno.gadgetsandgizmos.lib.graph.GraphHeldBindings;
import com.rieno.gadgetsandgizmos.lib.script.ScriptInput;
import com.rieno.gadgetsandgizmos.lib.script.ScriptSessions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GraphEditorInputTest{
    @Test void openingTheEditorReleasesOnlyTheEditorsGameplayKeys() throws Exception{
        var controller = mock(AdvancedContraptionControllerBlockEntity.class);
        var keys = AdvancedContraptionControllerBlockEntity.class.getDeclaredField("playerKeys");
        keys.setAccessible(true);
        keys.set(controller, new GraphHeldBindings<ServerPlayer>());
        doCallRealMethod().when(controller).handleControllerKeyInput(any(ServerPlayer.class), anyString(), anyBoolean());
        doCallRealMethod().when(controller).releasePlayerKeys(any());
        doAnswer(call -> { call.getArgument(1, Runnable.class).run(); return null; })
                .when(controller).runGraphInteraction(any(), any());
        var editor = mock(ServerPlayer.class);
        var pilot = mock(ServerPlayer.class);
        controller.handleControllerKeyInput(editor, "turn", true);
        controller.handleControllerKeyInput(pilot, "thrust", true);
        controller.releasePlayerKeys(editor);
        verify(controller).handleControllerKeyInput("turn", false);
        verify(controller, never()).handleControllerKeyInput("thrust", false);
        editor.containerMenu = mock(AdvancedContraptionControllerMenu.class);
        controller.handleControllerKeyInput(editor, "brake", true);
        controller.handleControllerKeyInput(editor, "thrust", false);
        verify(controller, never()).handleControllerKeyInput("brake", true);
        verify(controller, never()).handleControllerKeyInput("thrust", false);
        controller.handleControllerKeyInput(pilot, "thrust", false);
        verify(controller).handleControllerKeyInput("thrust", false);
        editor.containerMenu = null;
        controller.handleControllerKeyInput(editor, "brake", true);
        verify(controller).handleControllerKeyInput("brake", true);
    }

    @Test void sharedDraftIsolatesBindingsEvenWhenItMatchesTheRunningGraph(){
        var controller = controller();
        var applied = controller.graphRuntimeForDraftSession();
        var owner = new AdvancedGraphDraftSession(controller, null);
        var first = new AdvancedGraphDraftSession(controller, UUID.randomUUID(), owner);
        var second = new AdvancedGraphDraftSession(controller, UUID.randomUUID(), owner);
        try{
            assertTrue(owner.replaceValidated(0, new AdvancedGraphDocument()));
            assertSame(applied, owner.engine());
            first.binding("turn", true);
            second.binding("turn", true);
            assertNotSame(applied, owner.engine());
            assertNull(applied.bindingInteractionPlayer("turn", true));
            first.close();
            assertNotNull(second.engine().bindingInteractionPlayer("turn", true));
            second.releaseKeys();
            assertNull(second.engine().bindingInteractionPlayer("turn", true));
        }finally{
            first.close();
            second.close();
            owner.close();
        }
    }

    @Test void luaTypingDetachesFromTheLiveTerminalBeforeInput() throws Exception{
        var controller = controller();
        var applied = controller.graphRuntimeForDraftSession();
        var player = mock(ServerPlayer.class);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        var level = (ServerLevel)controller.getLevel();
        when(player.serverLevel()).thenReturn(level);
        var draft = new AdvancedGraphDraftSession(controller, player.getUUID());
        var scripts = mock(ScriptSessions.class);
        var source = UUID.randomUUID();
        when(scripts.keyFor(source)).thenReturn("lua");
        var sessions = GraphRuntime.class.getDeclaredField("luaScripts");
        sessions.setAccessible(true);
        sessions.set(applied, scripts);
        try{
            assertTrue(draft.replaceValidated(0, new AdvancedGraphDocument()));
            assertSame(applied, draft.engine());
            for(String action : new String[]{"key", "key_up", "char", "paste"}){
                var input = new ScriptInput(action, 0, 0, 65, "A");
                assertTrue(input.isKeyboard());
                draft.terminalInput(player, source, input);
                assertNotSame(applied, draft.engine());
            }
            verify(scripts, never()).reference(anyString());
            assertFalse(new ScriptInput("click", 0, 0, 0).isKeyboard());
        }finally{ draft.close(); }
    }

    private static AdvancedContraptionControllerBlockEntity controller(){
        var controller = mock(AdvancedContraptionControllerBlockEntity.class);
        var level = mock(ServerLevel.class);
        var server = mock(MinecraftServer.class);
        var players = mock(net.minecraft.server.players.PlayerList.class);
        when(server.getPlayerList()).thenReturn(players);
        var budget = mock(AccComputeBudget.class);
        when(level.getServer()).thenReturn(server);
        when(controller.getLevel()).thenReturn(level);
        when(controller.getComputeBudget()).thenReturn(budget);
        var runtime = new GraphRuntime(controller);
        runtime.compile(new AdvancedGraphDocument());
        when(controller.graphRuntimeForDraftSession()).thenReturn(runtime);
        return controller;
    }
}
