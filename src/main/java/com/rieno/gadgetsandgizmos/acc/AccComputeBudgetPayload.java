package com.rieno.gadgetsandgizmos.acc;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Deliver an open editor's compute budget so the canvas can show it and gate edits before they reach the server
public record AccComputeBudgetPayload(int containerId, CompoundTag budget) implements CustomPacketPayload{
    public static final Type<AccComputeBudgetPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "acc_compute_budget"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AccComputeBudgetPayload> STREAM_CODEC =
            StreamCodec.of(AccComputeBudgetPayload::encode, AccComputeBudgetPayload::decode);

    public AccComputeBudgetPayload{ budget = budget.copy(); }
    @Override public Type<? extends CustomPacketPayload> type(){ return TYPE; }

    public static void handle(AccComputeBudgetPayload payload, IPayloadContext ctx){
        ctx.enqueueWork(() -> com.rieno.gadgetsandgizmos.neoforge.client.AdvancedContraptionControllerScreen.applyComputeBudget(payload));
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AccComputeBudgetPayload payload){
        buffer.writeVarInt(payload.containerId());
        buffer.writeNbt(payload.budget());
    }

    private static AccComputeBudgetPayload decode(RegistryFriendlyByteBuf buffer){
        int containerId = buffer.readVarInt();
        CompoundTag tag = buffer.readNbt();
        return new AccComputeBudgetPayload(containerId, tag == null ? new CompoundTag() : tag);
    }
}
