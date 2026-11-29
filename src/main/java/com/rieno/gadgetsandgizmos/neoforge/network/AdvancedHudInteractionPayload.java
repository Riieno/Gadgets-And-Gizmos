package com.rieno.gadgetsandgizmos.neoforge.network;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedHudDropdown;
import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import com.rieno.gadgetsandgizmos.lib.view.ViewControlAction;
import com.rieno.gadgetsandgizmos.lib.view.ViewControlInput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

// Send Advanced HUD Interaction
public record AdvancedHudInteractionPayload(MenuConfigTarget target, UUID pairId, String nodeId,
                                            String interactionId, ValueKind valueKind,
                                            double numberValue, boolean booleanValue, String stringValue)
        implements CustomPacketPayload {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final Type<AdvancedHudInteractionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "advanced_hud_interaction"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AdvancedHudInteractionPayload> STREAM_CODEC =
            StreamCodec.of(AdvancedHudInteractionPayload::encode, AdvancedHudInteractionPayload::decode);

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Preserve the constructor used by numeric and boolean interactions
    public AdvancedHudInteractionPayload(MenuConfigTarget target, UUID pairId, String nodeId,
                                         String interactionId, ValueKind valueKind,
                                         double numberValue, boolean booleanValue){
        this(target, pairId, nodeId, interactionId, valueKind, numberValue, booleanValue, "");
    }

    // Send a bounded text value through the paired goggles interaction route
    public static AdvancedHudInteractionPayload text(MenuConfigTarget target, UUID pairId,
                                                     String nodeId, String interactionId, String val){
        return new AdvancedHudInteractionPayload(
                target, pairId, nodeId, interactionId, ValueKind.STRING, 0.0D, false, val == null ? "" : val);
    }

    // Read the numeric value
    public static AdvancedHudInteractionPayload number(MenuConfigTarget target, UUID pairId,
                                                       String nodeId, String interactionId, double val) {
        return new AdvancedHudInteractionPayload(
                target, pairId, nodeId, interactionId, ValueKind.NUMBER, val, false);
    }

    // Get the bool
    public static AdvancedHudInteractionPayload bool(MenuConfigTarget target, UUID pairId,
                                                     String nodeId, String interactionId, boolean val) {
        return new AdvancedHudInteractionPayload(
                target, pairId, nodeId, interactionId, ValueKind.BOOLEAN, 0.0D, val);
    }

    // Carry overlay actions through the existing paired goggles and portable controller route
    public static AdvancedHudInteractionPayload camera(MenuConfigTarget target, UUID pairId,
            String nodeId, String interactionId, ViewControlAction action, ViewControlInput input){
        CompoundTag command = new CompoundTag();
        command.putString("Action", action.name());
        if(input != null) command.put("Input", input.toTag());
        return new AdvancedHudInteractionPayload(target, pairId, nodeId, interactionId,
                ValueKind.CAMERA, 0, false, command.toString());
    }

    // Get the type
    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Handle the advanced HUD interaction
    public static void handle(AdvancedHudInteractionPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)
                    || payload.target() == null
                    || payload.pairId() == null
                    || payload.nodeId().isBlank()
                    || payload.interactionId().isBlank()
                    || !AdvancedContraptionControllerBlockEntity.playerHasGogglesPair(player, payload.pairId())) {
                return;
            }

            AdvancedGraphDocument.Value val = switch(payload.valueKind()){
                case BOOLEAN -> AdvancedGraphDocument.Value.bool(payload.booleanValue());
                case NUMBER -> AdvancedGraphDocument.Value.number(payload.numberValue());
                case STRING -> AdvancedGraphDocument.Value.string(payload.stringValue());
                case CAMERA -> cameraValue(payload.stringValue());
            };
            if(val == null) return;
            AdvancedContraptionControllerBlockEntity controller = SimulatedHelper.findBlockEntity(
                    player.level(), payload.target().subLevelId(), payload.target().pos(),
                    AdvancedContraptionControllerBlockEntity.class);
            if (controller != null
                    && controller.getGogglesTrackerPairLabels().containsKey(payload.pairId())) {
                controller.handleHudElementInteraction(player, payload.nodeId(), payload.interactionId(), val);
                return;
            }
            // Consumer integration: addon_AdvancedHudInteractionPayload_1
            com.rieno.gadgetsandgizmos.content.PortableContraptionControllerRuntime.handleHudInteraction(
                    player, payload.target().pos(), payload.pairId(),
                    payload.nodeId(), payload.interactionId(), val);
            // End consumer integration: addon_AdvancedHudInteractionPayload_1
        });
    }

    // Encode the advanced HUD interaction
    private static void encode(RegistryFriendlyByteBuf buffer, AdvancedHudInteractionPayload payload) {
        MenuConfigTarget.STREAM_CODEC.encode(buffer, payload.target());
        buffer.writeUUID(payload.pairId());
        buffer.writeUtf(payload.nodeId(), 128);
        buffer.writeUtf(payload.interactionId(), 128);
        buffer.writeEnum(payload.valueKind());
        buffer.writeDouble(payload.numberValue());
        buffer.writeBoolean(payload.booleanValue());
        if(payload.valueKind() == ValueKind.STRING){
            buffer.writeUtf(payload.stringValue(), AdvancedHudDropdown.MAX_KEY_LENGTH);
        }
        if(payload.valueKind() == ValueKind.CAMERA) buffer.writeUtf(payload.stringValue(), 512);
    }

    // Decode the advanced HUD interaction
    private static AdvancedHudInteractionPayload decode(RegistryFriendlyByteBuf buffer) {
        MenuConfigTarget target = MenuConfigTarget.STREAM_CODEC.decode(buffer);
        UUID pairId = buffer.readUUID();
        String nodeId = buffer.readUtf(128);
        String interactionId = buffer.readUtf(128);
        ValueKind valueKind = buffer.readEnum(ValueKind.class);
        double numberValue = buffer.readDouble();
        boolean booleanValue = buffer.readBoolean();
        String stringValue = switch(valueKind){
            case STRING -> buffer.readUtf(AdvancedHudDropdown.MAX_KEY_LENGTH);
            case CAMERA -> buffer.readUtf(512);
            default -> "";
        };
        return new AdvancedHudInteractionPayload(
                target, pairId, nodeId, interactionId, valueKind, numberValue, booleanValue, stringValue);
    }

    // Reject malformed commands before they reach a controller runtime
    private static AdvancedGraphDocument.Value cameraValue(String command){
        try{ return AdvancedGraphDocument.Value.map(TagParser.parseTag(command)); }
        catch(com.mojang.brigadier.exceptions.CommandSyntaxException err){ return null; }
    }

    // Define the value kind values
    public enum ValueKind {
        NUMBER,
        BOOLEAN,
        STRING,
        CAMERA
    }
}
