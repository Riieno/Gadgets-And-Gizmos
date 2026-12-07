package com.rieno.gadgetsandgizmos.content;

import com.mojang.logging.LogUtils;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.neoforge.client.AdvancedContraptionControllerScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.Map;

// Require real rendered screens and received runtime packets; no hidden-window preview bypass.
@EventBusSubscriber(modid = "createthrusters", value = Dist.CLIENT)
public final class GraphObservationClientChecks{
    private static int stage, cycles, frames, ticks, openedTicks;
    private static boolean edited, initialized, movingAck;
    private static final long startedNanos = System.nanoTime();
    private static final java.util.Set<Double> movingValues = new java.util.HashSet<>(), scriptValues = new java.util.HashSet<>();

    @SubscribeEvent public static void render(ScreenEvent.Render.Post event){
        if(GraphObservationGameChecks.enabled() && event.getScreen() instanceof AdvancedContraptionControllerScreen) frames++;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!GraphObservationGameChecks.enabled()) return;
        var mc = Minecraft.getInstance();
        try{
            if(!initialized){ com.rieno.gadgetsandgizmos.lib.client.tutorial.TutorialHistory.autoStart(false); initialized = true; }
            if(mc.screen instanceof com.rieno.gadgetsandgizmos.lib.client.tutorial.TutorialSandboxScreen tutorial){ tutorial.close(); return; }
            if(ticks == 0 && System.nanoTime() - startedNanos > 180_000_000_000L) throw new AssertionError("The client failed to join its test world");
            if(mc.level == null || mc.player == null){
                if(ticks > 0){ LogUtils.getLogger().info("GRAPH OBSERVATION CLIENT CHECKS FINISHED: {} rendered frames, {} open/close cycles", frames, cycles); mc.stop(); }
                return;
            }
            ticks++;
            if(ticks % 200 == 0) LogUtils.getLogger().info("GRAPH OBSERVATION client stage={} cycles={} screen={} rendered={}", stage, cycles, mc.screen == null ? "none" : mc.screen.getClass().getSimpleName(), frames);
            if(!(mc.screen instanceof AdvancedContraptionControllerScreen screen)){ openedTicks = 0; return; }
            openedTicks++;
            long window = mc.getWindow().getWindow();
            check(GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_VISIBLE) == GLFW.GLFW_TRUE, "The test GUI must really be visible");
            check(GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_FALSE, "The test GUI must not be minimized");
            var outputs = (Map<String, AdvancedGraphDocument.Value>)GraphObservationGameChecks.get(screen, AdvancedContraptionControllerScreen.class, "draftRuntimeOutputs");
            if(openedTicks > 200 && (stage == 0 || stage == 2)) throw new AssertionError("Mixed baseline incomplete: math=" + outputs.get("math63:value") + " Lua result=" + outputs.get("lua0:result") + " valid=" + outputs.get("lua0:valid") + " error=" + outputs.get("lua0:error") + " ramp=" + outputs.get("lua0:rampSize"));
            var constant = outputs.get("constant479:value"); var live = outputs.get("live:value");
            if(constant == null || live == null || frames == 0 || openedTicks < 8) return;
            check(constant.asNumber() == 479, "A disconnected offscreen node receives its baseline through the real client connection");
            if(stage == 0){
                if(!mixedBaseline(outputs, 0)) return;
                check(live.asNumber() == 1, "Initial live telemetry is displayed"); ack(0); stage = 1;
            }else if(stage == 1 && live.asNumber() == 2){
                ack(1); stage = 2;
            }else if(stage == 2){
                int expected = 1000 + Integer.getInteger("gadgetsngizmos.graphObservationClientIndex", 0);
                if(!edited){
                    var graph = (AdvancedGraphDocument)GraphObservationGameChecks.get(screen, AdvancedContraptionControllerScreen.class, "draft");
                    graph.nodes().getFirst().data().putDouble("Value", expected);
                    var method = AdvancedContraptionControllerScreen.class.getDeclaredMethod("tickDraftSimulation"); method.setAccessible(true); method.invoke(screen);
                    edited = true;
                }else if(outputs.get("constant0:value") != null && outputs.get("constant0:value").asNumber() == expected && mixedBaseline(outputs, expected)){ ack(2); stage = 3; }
            }else if(stage == 3){
                int required = Integer.getInteger("gadgetsngizmos.graphObservationCycles", 100);
                if(cycles < required){
                    GraphObservationGameChecks.set(screen, AdvancedContraptionControllerScreen.class, "saveOnClose", false);
                    mc.player.closeContainer(); cycles++; ack(3); openedTicks = 0;
                }else{ ack(4); stage = 4; }
            }else if(stage == 4){
                check(outputs.get("constant0:value").asNumber() == 0, "Closing private drafts never changes the applied graph");
                check(live.asNumber() == 2, "The reopened editor retains the latest live value");
                check(!((Map<?, ?>)GraphObservationGameChecks.get(screen, AdvancedContraptionControllerScreen.class, "draftRuntimePulses")).isEmpty(), "Real execution pulses reach the GUI");
                var math = outputs.get("math63:value"); var script = outputs.get("lua7:checksum");
                if(math != null) movingValues.add(math.asNumber());
                if(script != null) scriptValues.add(script.asNumber());
                if(!movingAck && movingValues.size() >= 5 && scriptValues.size() >= 5){ ack(5); movingAck = true; }
            }
        }catch(Throwable failure){ LogUtils.getLogger().error("GRAPH OBSERVATION CLIENT CHECKS FAILED", failure); mc.stop(); }
    }

    private static boolean mixedBaseline(Map<String, AdvancedGraphDocument.Value> outputs, int offset){
        for(int index = 0; index < 32; index++){
            var gradient = outputs.get("gradient" + index + ":gradient");
            if(gradient == null) return false;
            check(gradient.payload().size() == 100, "Every gradient delivers all 100 structured samples to the GUI");
            var color = outputs.get("gradient" + index + ":color");
            if(color == null) return false;
        }
        var math = outputs.get("math63:value");
        if(math == null) return false;
        check(math.asNumber() == 33, "Connected arithmetic chains deliver the expected baseline: " + math);
        for(int index = 0; index < 8; index++){
            var valid = outputs.get("lua" + index + ":valid"); var result = outputs.get("lua" + index + ":result");
            var samples = outputs.get("lua" + index + ":samples"); var rampSize = outputs.get("lua" + index + ":rampSize");
            if(valid == null || !valid.asBoolean() || result == null || result.asNumber() != 33 + offset || samples == null || samples.payload().size() != 32 || rampSize == null || rampSize.asNumber() != 100) return false;
        }
        return true;
    }

    private static void ack(int phase){ PacketDistributor.sendToServer(new GraphObservationGameChecks.Ack(phase, cycles)); }
    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); }
}
