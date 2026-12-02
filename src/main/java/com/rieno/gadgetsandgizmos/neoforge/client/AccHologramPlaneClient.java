package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.neoforge.network.AccHologramPlanePayload;
import com.rieno.gadgetsandgizmos.lib.client.render.ClientViewOwnership;
import com.rieno.gadgetsandgizmos.lib.client.render.HologramPlaneHandles;
import com.rieno.gadgetsandgizmos.lib.display.HologramPlane;
import com.rieno.gadgetsandgizmos.lib.display.HologramPlaneDrag;
import com.rieno.gadgetsandgizmos.lib.display.HologramSnapGrid;
import com.rieno.gadgetsandgizmos.lib.client.render.HologramSnapGridRenderer;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import com.rieno.gadgetsandgizmos.lib.view.ViewPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaterniond;
import java.util.*;

// Bind the library's plane gestures to visible ACC nodes and their server-owned placements
public final class AccHologramPlaneClient{
    private static final Map<AdvancedContraptionControllerBlockEntity, Long> VISIBLE = new WeakHashMap<>();
    private static final Map<Key, Preview> PREVIEWS = new HashMap<>();
    private static Grab grabbed;
    private static int ticks;
    private AccHologramPlaneClient(){}

    public static void record(AdvancedContraptionControllerBlockEntity controller){ VISIBLE.put(controller, System.nanoTime()); }
    static List<AdvancedContraptionControllerBlockEntity> controllers(){ return List.copyOf(VISIBLE.keySet()); }
    public static HologramPlane plane(AdvancedContraptionControllerBlockEntity controller, String id){
        var key = new Key(controller, id);
        var preview = PREVIEWS.get(key);
        return preview == null || controller.hologramLocked(id) ? controller.hologramPlane(id) : preview.plane();
    }
    public static void renderHandles(AdvancedContraptionControllerBlockEntity controller, String id, HologramPlane plane,
                                     PoseStack poses, MultiBufferSource buffers){
        if(!hasWrench() || controller.hologramLocked(id) || ClientViewOwnership.isReserved() || Minecraft.getInstance().screen != null || Minecraft.getInstance().options.hideGui) return;
        var key = new Key(controller, id);
        var camera = localCamera(controller);
        double reach = reach();
        var hit = plane.intersect(camera.position(), camera.forward(), reach);
        var pick = plane.pickEditTarget(camera.position(), camera.forward(), reach);
        boolean active = grabbed != null && grabbed.key().equals(key);
        if(!active && pick == null && (hit == null || !hit.inside())) return;
        if(snapping()){
            var hovered = active ? null : pick();
            if(active || hovered != null && hovered.key().equals(key)){
                Vec3 focus = active ? grabbed.drag().target(camera) : camera.position().add(camera.forward().scale(pick.distance()));
                HologramSnapGridRenderer.render(focus, poses, buffers);
            }
        }
        HologramPlaneHandles.render(plane, poses, buffers, active ? grabbed.handle() : pick == null ? null : pick.handle(), camera.position());
    }
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event){
        if(!event.isUseItem() || !hasWrench() || ClientViewOwnership.isReserved()) return;
        var mc = Minecraft.getInstance();
        if(mc.screen != null || mc.level == null || !mc.isWindowActive()) return;
        if(grabbed == null){
            var selected = pick();
            if(selected == null) return;
            var key = selected.key();
            var camera = localCamera(key.controller());
            var anchor = camera.position().add(camera.forward().scale(selected.pick().distance()));
            grabbed = new Grab(key, selected.pick().handle(),
                    new HologramPlaneDrag(plane(key.controller(), key.id()), selected.pick().handle(), camera, anchor));
        }
        event.setSwingHand(false); event.setCanceled(true);
    }
    public static void onScroll(InputEvent.MouseScrollingEvent event){
        var mc = Minecraft.getInstance();
        if(grabbed == null || mc.player == null || event.getScrollDeltaY() == 0 || !hasWrench()
                || !mc.options.keyUse.isDown() || mc.screen != null || !mc.isWindowActive() || ClientViewOwnership.isReserved()
                || grabbed.key().controller().hologramLocked(grabbed.key().id())) return;
        if(CTActionKeys.HOLOGRAM_DEPTH.isHeld()) grabbed.drag().scrollDepth(event.getScrollDeltaY());
        else if(com.rieno.gadgetsandgizmos.lib.client.input.ClientActionKey.isShiftHeld() && grabbed.handle() == HologramPlane.Handle.MOVE) grabbed.drag().scroll(event.getScrollDeltaY(), true);
        else return;
        event.setCanceled(true);
    }
    public static void onTick(ClientTickEvent.Pre event){
        var mc = Minecraft.getInstance(); ticks++;
        long now = System.nanoTime();
        PREVIEWS.entrySet().removeIf(entry -> entry.getKey().controller().isRemoved() || entry.getKey().controller().hologramLocked(entry.getKey().id()) || entry.getValue().expires() < now);
        VISIBLE.entrySet().removeIf(entry -> entry.getKey().isRemoved() || now - entry.getValue() > 1_000_000_000L);
        if(mc.level == null || mc.player == null){ VISIBLE.clear(); PREVIEWS.clear(); grabbed = null; return; }
        if(grabbed == null) return;
        var key = grabbed.key();
        if(key.controller().isRemoved() || key.controller().hologramWidget(key.id()) == null || key.controller().hologramLocked(key.id())){
            PREVIEWS.remove(key); grabbed = null; return;
        }
        if(!hasWrench() || mc.screen != null || !mc.isWindowActive() || ClientViewOwnership.isReserved() || !mc.options.keyUse.isDown()){
            send(key); grabbed = null; return;
        }
        boolean snap = snapping();
        var updated = grabbed.drag().update(localCamera(key.controller()), snap, com.rieno.gadgetsandgizmos.lib.client.input.ClientActionKey.isShiftHeld());
        var origin = new Vec3(.5, .5, .5);
        if(grabbed.handle() == HologramPlane.Handle.MOVE) updated = HologramSnapGrid.constrain(updated, origin, HologramPlane.MAX_OFFSET, snap, HologramPlane.Handle.TOP_LEFT);
        else if(updated.center().distanceTo(origin) > HologramPlane.MAX_OFFSET + 1E-7) return;
        PREVIEWS.put(key, new Preview(updated, now + 2_000_000_000L));
        if(ticks % 4 == 0) send(key);
    }
    private static Selection pick(){
        var mc = Minecraft.getInstance();
        Selection best = null;
        double reach = reach();
        for(var controller : VISIBLE.keySet()){
            if(controller.getLevel() == null || !controller.getLevel().dimension().equals(mc.level.dimension())) continue;
            var camera = localCamera(controller);
            for(var node : controller.clientHudNodes()){
                if(!"acc_hologram_widget".equals(node.type()) || controller.hologramLocked(node.id())
                        || !AdvancedControllerHolograms.value(controller, node, "visible").asBoolean()) continue;
                var pick = plane(controller, node.id()).pickEditTarget(camera.position(), camera.forward(), reach);
                if(pick != null && (best == null || pick.distance() < best.pick().distance())) best = new Selection(new Key(controller, node.id()), pick);
            }
        }
        return best;
    }
    private static double reach(){
        var mc = Minecraft.getInstance();
        if(mc.player == null) return 0;
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        double reach = mc.player.blockInteractionRange() + eye.distanceTo(mc.player.getEyePosition());
        if(mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) reach = Math.min(reach, eye.distanceTo(mc.hitResult.getLocation()) + .05);
        return reach;
    }
    private static ViewPose localCamera(AdvancedContraptionControllerBlockEntity controller){
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        var pose = new ViewPose(camera.getPosition(), new Quaterniond(camera.rotation()), 70);
        var origin = Vec3.atLowerCornerOf(controller.getBlockPos());
        return HologramPlaneDrag.cameraInSpace(pose, point -> WorldSpaces.toLocalPosition(controller, point).subtract(origin),
                direction -> WorldSpaces.toLocalDirection(controller, direction));
    }
    private static boolean snapping(){ return !freeMode(); }
    private static boolean freeMode(){
        if(CTActionKeys.HOLOGRAM_FREE.isHeld()) return true;
        var key = CTActionKeys.HOLOGRAM_FREE.mapping().getKey();
        return com.rieno.gadgetsandgizmos.lib.client.input.ClientActionKey.canHandleGameplayInput(Minecraft.getInstance().getWindow().getWindow())
                && CTActionKeys.HOLOGRAM_FREE.mapping().getKeyModifier() == net.neoforged.neoforge.client.settings.KeyModifier.NONE
                && key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM
                && key.getValue() == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL
                && com.mojang.blaze3d.platform.InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL);
    }
    private static boolean hasWrench(){
        var player = Minecraft.getInstance().player;
        return player != null && (player.getMainHandItem().is(net.neoforged.neoforge.common.Tags.Items.TOOLS_WRENCH)
                || player.getOffhandItem().is(net.neoforged.neoforge.common.Tags.Items.TOOLS_WRENCH));
    }
    private static void send(Key key){
        var mc = Minecraft.getInstance();
        if(mc.getConnection() == null || key.controller().hologramLocked(key.id())) return;
        PacketDistributor.sendToServer(new AccHologramPlanePayload(
                MenuConfigTarget.of(key.controller().getBlockPos(), WorldSpaces.containingId(key.controller())), key.id(), plane(key.controller(), key.id()).toTag()));
    }
    private record Key(AdvancedContraptionControllerBlockEntity controller, String id){}
    private record Preview(HologramPlane plane, long expires){}
    private record Grab(Key key, HologramPlane.Handle handle, HologramPlaneDrag drag){}
    private record Selection(Key key, HologramPlane.Pick pick){}
}
