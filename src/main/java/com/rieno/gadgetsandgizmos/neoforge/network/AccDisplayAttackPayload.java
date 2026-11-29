package com.rieno.gadgetsandgizmos.neoforge.network;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.content.AccDisplayBlock;
import com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity;
import com.rieno.gadgetsandgizmos.content.ShipPermissions;
import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext;
import com.rieno.gadgetsandgizmos.lib.view.ViewReference;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Resolve the aimed screen on the server after the client consumes vanilla attack input
public record AccDisplayAttackPayload(MenuConfigTarget target) implements CustomPacketPayload{
    public static final Type<AccDisplayAttackPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "acc_display_attack"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AccDisplayAttackPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> MenuConfigTarget.STREAM_CODEC.encode(buffer, payload.target()),
            buffer -> new AccDisplayAttackPayload(MenuConfigTarget.STREAM_CODEC.decode(buffer)));
    @Override public Type<? extends CustomPacketPayload> type(){ return TYPE; }

    public static void handle(AccDisplayAttackPayload payload, IPayloadContext context){
        context.enqueueWork(() -> {
            if(!(context.player() instanceof ServerPlayer player) || !player.getMainHandItem().isEmpty()) return;
            var display = SimulatedHelper.findBlockEntity(player.level(), payload.target().subLevelId(),
                    payload.target().pos(), AccDisplayBlockEntity.class);
            if(display == null || !ShipPermissions.allows(player, display.getLevel(), display.getBlockPos(), ShipPermission.INTERACT)) return;
            var hit = ViewInteractionContext.pick(player);
            if(hit == null || !hit.reference().equals(ViewReference.of(display))
                    || hit.face() != display.getBlockState().getValue(AccDisplayBlock.FACING)) return;
            display.interact(player, hit.localHit(player.level()), 0);
        });
    }
}
