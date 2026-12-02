package com.rieno.gadgetsandgizmos.neoforge.network;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Validate wrench ownership, permissions and finite placement before persisting a plane
public record AccHologramPlanePayload(MenuConfigTarget target, String nodeId, CompoundTag plane) implements CustomPacketPayload{
    public static final Type<AccHologramPlanePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "acc_hologram_plane"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AccHologramPlanePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, value) -> { MenuConfigTarget.STREAM_CODEC.encode(buffer, value.target()); buffer.writeUtf(value.nodeId(), 128); buffer.writeNbt(value.plane()); },
            buffer -> new AccHologramPlanePayload(MenuConfigTarget.STREAM_CODEC.decode(buffer), buffer.readUtf(128), buffer.readNbt()));
    @Override public Type<? extends CustomPacketPayload> type(){ return TYPE; }
    public static void handle(AccHologramPlanePayload payload, IPayloadContext context){
        context.enqueueWork(() -> {
            if(!(context.player() instanceof ServerPlayer player) || payload.plane() == null) return;
            var controller = WorldSpaces.find(player.level(), payload.target().subLevelId(), payload.target().pos(),
                    WorldSpaces.SearchMode.LOADED_EXACT, AdvancedContraptionControllerBlockEntity.class);
            if(controller != null) controller.moveHologram(player, payload.nodeId(), payload.plane());
        });
    }
}
