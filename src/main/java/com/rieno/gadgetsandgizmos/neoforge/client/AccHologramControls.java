package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.content.*;
import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.neoforge.network.AccHologramControlPayload;
import com.rieno.gadgetsandgizmos.lib.client.render.ClientViewOwnership;
import com.rieno.gadgetsandgizmos.lib.client.ui.*;
import com.rieno.gadgetsandgizmos.lib.client.view.ViewFeedControls;
import com.rieno.gadgetsandgizmos.lib.display.HudStyleCatalog;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import com.rieno.gadgetsandgizmos.lib.view.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

// Keep widget controls independent of physical display blocks after a canvas is moved
public final class AccHologramControls{
    private static final Map<Key, Camera> CAMERAS = new HashMap<>();
    private static Selection pressed;
    private AccHologramControls(){}
    public static void renderCamera(AdvancedContraptionControllerBlockEntity controller, String node, String interaction,
                                    ViewReference source, int width, int height, PoseStack poses, MultiBufferSource buffers){
        renderCamera(controller, node, interaction, source, width, height, poses, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
    }
    public static void renderCamera(AdvancedContraptionControllerBlockEntity controller, String node, String interaction,
                                    ViewReference source, int width, int height, PoseStack poses, MultiBufferSource buffers, int light){
        if(ClientViewOwnership.isReserved()) return;
        var key = new Key(controller, node, interaction);
        var camera = CAMERAS.computeIfAbsent(key, ignored -> new Camera(new ViewFeedControls()));
        camera.seen = System.nanoTime();
        camera.controls.renderSurface(Minecraft.getInstance().font, source, width, height, -.01F, poses, buffers, light,
                (action, input) -> camera(key, action, input));
    }
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event){
        var mc = Minecraft.getInstance();
        if(!event.isUseItem() || mc.screen != null || mc.player == null || hasWrench() || ClientViewOwnership.isReserved() || !mc.isWindowActive()) return;
        var selected = pick();
        if(selected == null) return;
        press(selected);
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    public static boolean useFromCamera(AdvancedContraptionControllerBlockEntity controller, boolean down){
        var player = Minecraft.getInstance().player;
        if(player == null) return false;
        if(!down){ release(); return false; }
        var hit = AccHologramWidgetGeometry.pick(controller, ViewInteractionContext.eye(player),
                ViewInteractionContext.direction(player), ViewInteractionContext.range(player));
        if(hit == null) return false;
        press(new Selection(controller, hit));
        return true;
    }

    public static void release(){
        if(pressed != null){
            var camera = CAMERAS.get(key(pressed));
            if(camera != null) camera.controls.mouseReleased();
        }
        pressed = null;
    }

    private static void press(Selection selected){
        var mc = Minecraft.getInstance();
        if(pressed == null){
            var hit = selected.hit();
            var element = hit.element();
            switch(element.getString("Type")){
                case "text_input" -> mc.setScreen(new ControllerTextInputScreen(null, Component.literal("Hologram input"),
                        Component.literal(element.getString("Text")), AccHologramWidgetGeometry.value(selected.controller(), hit.node(), element.getString("ValuePort")).asString(),
                        text -> text(selected, text), AdvancedHudInteractions.MAX_TEXT_INPUT_LENGTH));
                case "dropdown" -> {
                    var options = AdvancedHudDropdown.options(element, port -> AccHologramWidgetGeometry.value(selected.controller(), hit.node(), port));
                    String key = AdvancedHudDropdown.selectedKey(element, options, AccHologramWidgetGeometry.value(selected.controller(), hit.node(), element.getString("ValuePort")));
                    mc.setScreen(new HudDropdownScreen(null, () -> options, key, element.getString("Text"), AdvancedHudWidgetRenderer.style(element),
                            HudStyleCatalog.dropdownStyle(element.getString("Style")), new HudControlRenderer.Rect(mc.getWindow().getGuiScaledWidth() / 2, mc.getWindow().getGuiScaledHeight() / 2, 100, 20), value -> text(selected, value)));
                }
                case "camera_source" -> {
                    var camera = CAMERAS.get(key(selected));
                    if(camera != null) camera.controls.mouseClicked(hit.x(), hit.y(), 1);
                    pressed = selected;
                }
                default -> {
                    send(selected, "press", new CompoundTag());
                    pressed = selected;
                }
            }
        }
    }
    public static void onTick(ClientTickEvent.Pre event){
        var mc = Minecraft.getInstance();
        CAMERAS.entrySet().removeIf(entry -> entry.getKey().controller().isRemoved() || System.nanoTime() - entry.getValue().seen > 2_000_000_000L);
        if(pressed == null) return;
        if(mc.player == null || mc.level == null || mc.screen != null
                || !mc.options.keyUse.isDown() && !com.rieno.gadgetsandgizmos.lib.client.view.ViewInteractionClient.held()
                || hasWrench() || ClientViewOwnership.isReserved() && ViewInteractionContext.cursor(mc.player) == null || !mc.isWindowActive()){
            var camera = CAMERAS.get(key(pressed));
            if(camera != null) camera.controls.mouseReleased();
            pressed = null;
            return;
        }
        var current = pick();
        if(current == null || !key(current).equals(key(pressed))) return;
        if("slider".equals(current.hit().element().getString("Type"))) send(current, "drag", new CompoundTag());
        if("camera_source".equals(current.hit().element().getString("Type"))){
            var camera = CAMERAS.get(key(current));
            if(camera != null) camera.controls.mouseDragged(current.hit().x(), current.hit().y());
        }
    }
    private static Selection pick(){
        var mc = Minecraft.getInstance();
        if(mc.player == null || mc.level == null) return null;
        var eye = ViewInteractionContext.eye(mc.player);
        var direction = ViewInteractionContext.direction(mc.player);
        double reach = ViewInteractionContext.range(mc.player);
        if(ViewInteractionContext.cursor(mc.player) != null){
            var target = ViewInteractionContext.pick(mc.player);
            if(target == null) return null;
            reach = Math.min(reach, target.distance() + .05D);
        }else if(mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) reach = Math.min(reach, eye.distanceTo(mc.hitResult.getLocation()) + .05);
        Selection best = null;
        for(var controller : AccHologramPlaneClient.controllers()){
            if(controller.getLevel() == null || !controller.getLevel().dimension().equals(mc.level.dimension())) continue;
            var hit = AccHologramWidgetGeometry.pick(controller, eye, direction, reach);
            if(hit != null && (best == null || hit.distance() < best.hit().distance())) best = new Selection(controller, hit);
        }
        return best;
    }
    private static boolean hasWrench(){
        var player = Minecraft.getInstance().player;
        return player != null && (player.getMainHandItem().is(net.neoforged.neoforge.common.Tags.Items.TOOLS_WRENCH)
                || player.getOffhandItem().is(net.neoforged.neoforge.common.Tags.Items.TOOLS_WRENCH));
    }
    private static void camera(Key key, ViewControlAction action, ViewControlInput input){
        var camera = new CompoundTag();
        camera.putString("Action", action.name());
        if(input != null) camera.put("Input", input.toTag());
        var command = new CompoundTag();
        command.put("Camera", camera);
        send(key, "camera", command);
    }
    private static void text(Selection selected, String value){
        var command = new CompoundTag();
        command.putString("Text", value);
        send(selected, "text", command);
    }
    private static void send(Selection selected, String action, CompoundTag command){ send(key(selected), action, command); }
    private static void send(Key key, String action, CompoundTag command){
        if(Minecraft.getInstance().getConnection() == null) return;
        command.putString("Action", action);
        PacketDistributor.sendToServer(new AccHologramControlPayload(MenuConfigTarget.of(key.controller().getBlockPos(), com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.containingId(key.controller())), key.node(), key.interaction(), command));
    }
    private static Key key(Selection selection){
        return new Key(selection.controller(), selection.hit().node().id(), selection.hit().element().getString("InteractionId"));
    }
    private record Selection(AdvancedContraptionControllerBlockEntity controller, AccHologramWidgetGeometry.Hit hit){}
    private record Key(AdvancedContraptionControllerBlockEntity controller, String node, String interaction){}
    private static final class Camera{
        private final ViewFeedControls controls;
        private long seen;
        private Camera(ViewFeedControls controls){ this.controls = controls; }
    }
}
