package com.rieno.gadgetsandgizmos.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.rieno.gadgetsandgizmos.lib.client.render.PlayerSkinLayers;
import com.rieno.gadgetsandgizmos.neoforge.client.PlayerMannequinRenderer.MannequinRenderPlayer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Preserve animated face transparency and the mannequin outer skin alpha.
@Mixin(LivingEntityRenderer.class)
public abstract class PlayerMannequinLayerRenderMixin {
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void ct$mannequinBase(LivingEntity entity, boolean bodyVisible, boolean translucent,
                                        boolean glowing, CallbackInfoReturnable<RenderType> result) {
        if (entity instanceof MannequinRenderPlayer player && bodyVisible) {
            result.setReturnValue(PlayerSkinLayers.baseRenderType(player.getSkin().texture()));
        }
    }

    @WrapOperation(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V")
    )
    private void ct$renderMannequinLayers(EntityModel<?> model, PoseStack poseStack, VertexConsumer baseBuffer,
                                          int packedLight, int packedOverlay, int color, Operation<Void> original,
                                          LivingEntity entity, float entityYaw, float partialTicks,
                                          PoseStack renderPoseStack, MultiBufferSource buffers, int renderLight) {
        if (!(entity instanceof MannequinRenderPlayer player)
                || !(model instanceof PlayerModel<?> playerModel)
                || entity.isInvisible()) {
            original.call(model, poseStack, baseBuffer, packedLight, packedOverlay, color);
            return;
        }

        PlayerSkinLayers.render(playerModel, player.getSkin().texture(), baseBuffer, buffers,
                buffer -> original.call(model, poseStack, buffer, packedLight, packedOverlay, color));
    }
}
