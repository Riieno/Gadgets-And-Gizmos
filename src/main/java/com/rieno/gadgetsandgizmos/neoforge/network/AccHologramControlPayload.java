package com.rieno.gadgetsandgizmos.neoforge.network;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.content.*;
import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import com.rieno.gadgetsandgizmos.lib.display.DropdownOptions;
import com.rieno.gadgetsandgizmos.lib.display.WidgetControlValues;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Recompute the visible widget under the player's ray before accepting any control command
public record AccHologramControlPayload(MenuConfigTarget target, String nodeId, String interactionId, CompoundTag command) implements CustomPacketPayload{
    public static final Type<AccHologramControlPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "acc_hologram_control"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AccHologramControlPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, value) -> { MenuConfigTarget.STREAM_CODEC.encode(buffer, value.target()); buffer.writeUtf(value.nodeId(), 128); buffer.writeUtf(value.interactionId(), 128); buffer.writeNbt(value.command()); },
            buffer -> new AccHologramControlPayload(MenuConfigTarget.STREAM_CODEC.decode(buffer), buffer.readUtf(128), buffer.readUtf(128), buffer.readNbt()));
    @Override public Type<? extends CustomPacketPayload> type(){ return TYPE; }
    public static void handle(AccHologramControlPayload payload, IPayloadContext context){
        context.enqueueWork(() -> {
            if(!(context.player() instanceof ServerPlayer player) || payload.command() == null) return;
            var found = com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper.findLoadedBlockEntityExact(player.level(), payload.target().subLevelId(), payload.target().pos());
            if(!(found instanceof AdvancedContraptionControllerBlockEntity controller)
                    || !ShipPermissions.allows(player, controller, ShipPermission.INTERACT)) return;
            var eye = com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.eye(player);
            var direction = com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.direction(player);
            double reach = com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.range(player);
            var cursor = com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.cursor(player);
            if(cursor != null && !com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.canUse(player, controller)) return;
            if(cursor != null){
                var picked = com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext.pick(player);
                if(picked == null || !picked.reference().equals(com.rieno.gadgetsandgizmos.lib.view.ViewReference.of(controller))) return;
                reach = Math.min(reach, picked.distance() + .05D);
            }else{
                var block = player.pick(reach, 1, false);
                if(block.getType() != HitResult.Type.MISS) reach = Math.min(reach, eye.distanceTo(block.getLocation()) + .05);
            }
            var hit = AccHologramWidgetGeometry.pick(controller, eye, direction, reach);
            if(hit == null || !hit.node().id().equals(payload.nodeId()) || !hit.element().getString("InteractionId").equals(payload.interactionId())) return;
            var element = hit.element();
            String type = element.getString("Type"), action = payload.command().getString("Action");
            if("camera".equals(action) && "camera_source".equals(type)){
                AdvancedHudCameraSource.handle(controller, player, hit.node(), element,
                        port -> AccHologramWidgetGeometry.value(controller, hit.node(), port), AdvancedGraphDocument.Value.map(payload.command().getCompound("Camera"))); return;
            }
            if("text".equals(action)){
                String value = payload.command().getString("Text");
                boolean valid = "text_input".equals(type) && value.length() <= AdvancedHudInteractions.MAX_TEXT_INPUT_LENGTH
                        || "dropdown".equals(type) && value.length() <= AdvancedHudDropdown.MAX_KEY_LENGTH
                        && DropdownOptions.find(AdvancedHudDropdown.options(element, port -> AccHologramWidgetGeometry.value(controller, hit.node(), port)), value) != null;
                if(valid) controller.handleHudInteraction(player, payload.nodeId(), payload.interactionId(), AdvancedGraphDocument.Value.string(value));
                return;
            }
            if(!"press".equals(action) && !"drag".equals(action)) return;
            switch(type){
                case "button" -> { if("press".equals(action)) controller.handleHudButtonInteraction(player, payload.nodeId(), payload.interactionId()); }
                case "toggle" -> { if("press".equals(action)) controller.handleHudToggleInteraction(player, payload.nodeId(), payload.interactionId()); }
                case "slider" -> controller.handleHudInteraction(player, payload.nodeId(), payload.interactionId(), AdvancedGraphDocument.Value.number(WidgetControlValues.slider(element, hit.x())));
            }
        });
    }
}
