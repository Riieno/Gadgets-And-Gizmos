package com.rieno.gadgetsandgizmos.content;

import com.mojang.logging.LogUtils;
import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.neoforge.client.AdvancedContraptionControllerScreen;
import com.rieno.gadgetsandgizmos.lib.client.graph.GraphCollaborationEditor;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import java.util.*;

@EventBusSubscriber(modid="createthrusters",value=Dist.CLIENT)
public final class GraphCollaborationClientChecks{
    private static int phase, ticks, since, ack=-1, frames, historyStage;
    private static boolean initialized, changed, closed, telemetryReset;
    private static int functionStage;
    private static String luaSource;
    private static long cursorCacheBuilds = -1;
    static void phase(int next){ if(next!=phase){ phase=next; since=0; changed=false; } }
    private static int index(){ return Integer.getInteger("gadgetsngizmos.graphObservationClientIndex",1); }
    private static void acknowledge(){ ack=phase; PacketDistributor.sendToServer(new GraphCollaborationGameChecks.Ack(phase)); }
    @SubscribeEvent public static void render(ScreenEvent.Render.Post event){
        if(!GraphCollaborationGameChecks.enabled() || !(event.getScreen() instanceof AdvancedContraptionControllerScreen screen)) return;
        frames++;
        try{ if(phase>=2 && phase<=8) editor(screen).cursor("",coordinate(screen,"graphX",coordinate(screen,"graphLeft")+80+index()*28+Math.sin(ticks*.1)*20),coordinate(screen,"graphY",coordinate(screen,"graphBottom")-110-index()*20+Math.cos(ticks*.1)*15)); }
        catch(Exception failure){ fail(failure); }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!GraphCollaborationGameChecks.enabled()) return;
        var mc=Minecraft.getInstance();
        try{
            if(!initialized){ com.rieno.gadgetsandgizmos.lib.client.tutorial.TutorialHistory.autoStart(false); initialized=true; }
            if(mc.screen instanceof com.rieno.gadgetsandgizmos.lib.client.tutorial.TutorialSandboxScreen tutorial){ tutorial.close(); return; }
            if(mc.player==null || mc.level==null){ if(ticks>0){ LogUtils.getLogger().info("GRAPH COLLABORATION CLIENT CHECKS FINISHED: phase={} frames={}",phase,frames); mc.stop(); } return; }
            ticks++; since++;
            if(ticks%100==0) LogUtils.getLogger().info("GRAPH COLLABORATION client index={} phase={} since={} ack={} screen={} frames={}",index(),phase,since,ack,mc.screen==null?"none":mc.screen.getClass().getSimpleName(),frames);
            if(phase==0){ if(ticks>60 && ack<0) acknowledge(); return; }
            if(phase==7 && closed){ if(ack<7) acknowledge(); return; }
            if(!(mc.screen instanceof AdvancedContraptionControllerScreen screen)) return;
            GraphCollaborationGameChecks.check(GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(),GLFW.GLFW_VISIBLE)==GLFW.GLFW_TRUE,"Test client windows are really visible");
            var editor=editor(screen); var graph=graph(screen);
            if(phase<=8 && !editor.active()) return;
            if(phase==1){
                var outputs=outputs(screen);
                if(outputs.get("gradient0:gradient")==null || outputs.get("lua0:samples")==null || frames==0) return;
                GraphCollaborationGameChecks.check(outputs.get("gradient0:gradient").payload().size()==100,"Structured gradient samples reach real clients");
                GraphCollaborationGameChecks.check(outputs.get("lua0:samples").payload().size()==32,"Expensive Lua structured output reaches real clients");
                if(ack<phase) acknowledge();
            }else if(phase==2){
                long cacheBuilds = (long)GraphObservationGameChecks.get(screen,AdvancedContraptionControllerScreen.class,"graphRenderCacheBuilds");
                if(cursorCacheBuilds < 0) cursorCacheBuilds = cacheBuilds;
                GraphCollaborationGameChecks.check(cacheBuilds == cursorCacheBuilds,"Moving collaborator cursors never rebuilds the graph render cache");
                if(editor.presence().size()<GraphCollaborationGameChecks.clients() || GraphCollaborationGameChecks.clients()>1 && editor.cursorFrames()<100) return;
                if(ack<phase){ net.minecraft.client.Screenshot.grab(mc.gameDirectory,mc.getMainRenderTarget(),message -> {}); acknowledge(); }
            }else if(phase==3){
                if(index()==1 && since>40 && !telemetryReset){
                    ((com.rieno.gadgetsandgizmos.lib.graph.GraphRuntimeValueStream.Decoder<?>)GraphObservationGameChecks.get(screen,AdvancedContraptionControllerScreen.class,"draftValueStream")).clear(); telemetryReset=true;
                }
                if(since%10==0){
                    var node=GraphCollaborationGameChecks.node(graph,"constant"+index()); node.data().putDouble("Value",10000*index()+since);
                    int position=graph.nodes().indexOf(node); graph.nodes().set(position,new AdvancedGraphDocument.Node(node.id(),node.type(),node.label(),node.x()+1,node.y(),node.data()));
                    var gradient=GraphCollaborationGameChecks.node(graph,"gradient"+(23+index()));
                    gradient.data().put(com.rieno.gadgetsandgizmos.lib.graph.GradientGraphNode.PRESET,new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset(com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Mode.GRADIENT,0,List.of(new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Stop(0,(since*12345)&0xFFFFFF),new com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset.Stop(1,0xFFFFFF)),false).write());
                    if(since%100==0){
                        var lua=GraphCollaborationGameChecks.node(graph,"lua"+(index()-1));
                        var function=AdvancedLuaFunctions.find(graph,lua.data().getString(com.rieno.gadgetsandgizmos.lib.script.ScriptFunction.REFERENCE));
                        if(function!=null){ if(luaSource==null) luaSource=function.data().getString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE); function.data().putString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE,luaSource.replace("outputs.result = inputs.value + inputs.offset","outputs.result = inputs.value + inputs.offset + "+(index()*100))+"\n-- live edit "+since); AdvancedLuaFunctions.synchronize(graph); }
                    }
                    editor.capture();
                }
            }else if(phase==4){
                if(!changed){ var checkpoint=AdvancedContraptionControllerScreen.class.getDeclaredMethod("checkpoint"); checkpoint.setAccessible(true); checkpoint.invoke(screen); GraphCollaborationGameChecks.node(graph,"constant"+index()).data().putDouble("Value",2000+index()); editor.capture(); changed=true; }
                if(editor.pending()) return;
                if(historyStage==1){ restore(screen,true); editor.capture(); historyStage=2; return; }
                for(int i=1;i<=GraphCollaborationGameChecks.clients();i++) if(GraphCollaborationGameChecks.node(graph,"constant"+i).data().getDouble("Value")!=2000+i) return;
                if(historyStage==0){ restore(screen,false); editor.capture(); historyStage=1; return; }
                if(ack<phase) acknowledge();
            }else if(phase==5){
                if(!changed){
                    graph.nodes().removeIf(node->node.id().equals("constant"+(100+index())) || node.id().equals("constant"+(120+index())));
                    var node=new AdvancedGraphDocument.Node("collab-added-"+index(),"constant_number","Collaborator "+index(),0,0,AdvancedGraphNodeFactory.createDefaultData("constant_number",null)); node.data().putDouble("Value",index()); graph.nodes().add(node);
                    var function=new AdvancedGraphDocument.FunctionGraph("collab-function-"+index(),"Shared function "+index());
                    function.nodes().add(new AdvancedGraphDocument.Node("function-value-"+index(),"constant_number","",0,0,AdvancedGraphNodeFactory.createDefaultData("constant_number",null))); graph.functions().add(function);
                    graph.edges().removeIf(edge -> edge.toNode().equals("math0") && edge.toPort().equals("a"));
                    graph.edges().add(new AdvancedGraphDocument.Edge("collab-wire-"+index(),"constant"+index(),"value","math0","a"));
                    editor.capture(); changed=true;
                }
                if(editor.pending() || graph.functions().size()<GraphCollaborationGameChecks.clients()) return;
                if(graph.edges().stream().filter(edge -> edge.toNode().equals("math0") && edge.toPort().equals("a")).count()!=1) return;
                for(int i=1;i<=GraphCollaborationGameChecks.clients();i++){
                    final int peer=i;
                    if(graph.nodes().stream().noneMatch(node->node.id().equals("collab-added-"+peer))) return;
                    if(graph.nodes().stream().anyMatch(node->node.id().equals("constant"+(100+peer)))) return;
                }
                if(functionStage==0){
                    var select=AdvancedContraptionControllerScreen.class.getDeclaredMethod("selectGraphTab",String.class); select.setAccessible(true); select.invoke(screen,"collab-function-"+index());
                    graph.functions().stream().filter(function->function.id().equals("collab-function-"+index())).findFirst().orElseThrow().nodes().getFirst().data().putDouble("Value",300*index());
                    editor.capture(); functionStage=1; return;
                }
                if(functionStage==1){
                    var value=outputs(screen).get("function:collab-function-"+index()+"/function-value-"+index()+":value");
                    if(value==null || value.asNumber()!=300*index()) return;
                    var select=AdvancedContraptionControllerScreen.class.getDeclaredMethod("selectGraphTab",String.class); select.setAccessible(true); select.invoke(screen,new Object[]{null}); functionStage=2;
                }
                if(ack<phase) acknowledge();
            }else if(phase==6){
                if(index()==1 && !changed){ var method=AdvancedContraptionControllerScreen.class.getDeclaredMethod("send",String.class,String.class); method.setAccessible(true); method.invoke(screen,"save",""); changed=true; }
                if(index()==1 && since==100){ var method=AdvancedContraptionControllerScreen.class.getDeclaredMethod("send",String.class,String.class); method.setAccessible(true); method.invoke(screen,"save_apply",""); }
                if(since>160 && ack<phase) acknowledge();
            }else if(phase==7){
                if(index()==1){
                    if(!changed){ GraphCollaborationGameChecks.node(graph,"constant1").data().putDouble("Value",7777); editor.capture(); changed=true; }
                    if(editor.pending()) return;
                    screen.onClose(); closed=true; acknowledge();
                }else if(ack<phase) acknowledge();
            }else if(phase==8){
                if(GraphCollaborationGameChecks.node(graph,"constant1").data().getDouble("Value")!=7777) return;
                if(ack<phase) acknowledge();
            }else if(phase==9){
                if(since%100==0) LogUtils.getLogger().info("GRAPH COLLABORATION private transition active={} documentRevision={} runtimeRevision={} controller={}",editor.active(),GraphObservationGameChecks.get(screen,AdvancedContraptionControllerScreen.class,"draftSessionRevision"),GraphObservationGameChecks.get(screen,AdvancedContraptionControllerScreen.class,"draftRuntimeRevision"),screen.getMenu().getMenuConfigTargetBlockEntity());
                if(editor.active()) return;
                if(!changed){ if(index()==1) mc.level.removeBlockEntity(GraphObservationGameChecks.POS); changed=true; }
                GraphCollaborationGameChecks.node(graph,"constant0").data().putDouble("Value",9000+index());
                var value=outputs(screen).get("constant0:value");
                if(value!=null && value.asNumber()==9000+index() && ack<phase) acknowledge();
            }
        }catch(Throwable failure){ fail(failure); }
    }
    private static double coordinate(AdvancedContraptionControllerScreen screen,String name,double...value)throws Exception{
        var method=AdvancedContraptionControllerScreen.class.getDeclaredMethod(name,value.length==0?new Class<?>[0]:new Class<?>[]{double.class}); method.setAccessible(true);
        return ((Number)method.invoke(screen,value.length==0?new Object[0]:new Object[]{value[0]})).doubleValue();
    }
    private static void restore(AdvancedContraptionControllerScreen screen,boolean redo)throws Exception{
        var method=AdvancedContraptionControllerScreen.class.getDeclaredMethod("restoreFrom",com.rieno.gadgetsandgizmos.lib.nbt.DocumentHistory.class,com.rieno.gadgetsandgizmos.lib.nbt.DocumentHistory.class); method.setAccessible(true);
        method.invoke(screen,GraphObservationGameChecks.get(screen,AdvancedContraptionControllerScreen.class,redo?"redo":"undo"),GraphObservationGameChecks.get(screen,AdvancedContraptionControllerScreen.class,redo?"undo":"redo"));
    }
    private static GraphCollaborationEditor editor(AdvancedContraptionControllerScreen screen)throws Exception { return (GraphCollaborationEditor)GraphObservationGameChecks.get(screen,AdvancedContraptionControllerScreen.class,"collaborationEditor"); }
    private static AdvancedGraphDocument graph(AdvancedContraptionControllerScreen screen)throws Exception { return (AdvancedGraphDocument)GraphObservationGameChecks.get(screen,AdvancedContraptionControllerScreen.class,"draft"); }
    private static Map<String,AdvancedGraphDocument.Value> outputs(AdvancedContraptionControllerScreen screen)throws Exception { return (Map<String,AdvancedGraphDocument.Value>)GraphObservationGameChecks.get(screen,AdvancedContraptionControllerScreen.class,"draftRuntimeOutputs"); }
    private static void fail(Throwable failure){ LogUtils.getLogger().error("GRAPH COLLABORATION CLIENT CHECKS FAILED",failure); Minecraft.getInstance().stop(); }
}
