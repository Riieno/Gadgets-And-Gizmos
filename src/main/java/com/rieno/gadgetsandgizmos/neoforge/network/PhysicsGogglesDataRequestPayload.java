package com.rieno.gadgetsandgizmos.neoforge.network;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.UUID;
import com.rieno.gadgetsandgizmos.lib.physics.PhysicsSnapshot;

// Request optional physics telemetry without loading its native implementation
public record PhysicsGogglesDataRequestPayload(UUID subLevelId) implements CustomPacketPayload{
    public static final Type<PhysicsGogglesDataRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "physics_goggles_data_request"));
    public static final net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf, PhysicsGogglesDataRequestPayload> STREAM_CODEC = net.minecraft.network.codec.StreamCodec.of(PhysicsGogglesDataRequestPayload::encode, PhysicsGogglesDataRequestPayload::decode);
    @Override
    public Type<? extends CustomPacketPayload> type(){ return TYPE; }
    public static void handle(PhysicsGogglesDataRequestPayload payload, IPayloadContext ctx){
        ctx.enqueueWork(() -> {
            if(!(ctx.player() instanceof ServerPlayer player)) return;
            var data = PhysicsSnapshot.collect(player.level(), payload.subLevelId());
            var b = data.bounds();
            var bounds = new PhysicsGogglesDataPayload.Bounds(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
            var forces = data.forces().stream().map(f -> new PhysicsGogglesDataPayload.ForceVector(f.groupId(), f.color(),
                    f.pointX(), f.pointY(), f.pointZ(), f.forceX(), f.forceY(), f.forceZ())).toList();
            PacketDistributor.sendToPlayer(player, new PhysicsGogglesDataPayload(data.subLevelId(), data.mass(), bounds, forces));
        });
    }
    private static void encode(RegistryFriendlyByteBuf buf, PhysicsGogglesDataRequestPayload payload){ buf.writeUUID(payload.subLevelId()); }
    private static PhysicsGogglesDataRequestPayload decode(RegistryFriendlyByteBuf buf){ return new PhysicsGogglesDataRequestPayload(buf.readUUID()); }
}
