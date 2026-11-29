package com.rieno.gadgetsandgizmos.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.compat.createpropulsion.PropulsionDyeCompatibility;
import com.rieno.gadgetsandgizmos.lib.client.render.ColorEffectVertexConsumer;
import com.rieno.gadgetsandgizmos.lib.client.render.DesaturatedModelRenderTypes;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectTarget;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;

// Tint native RCS flame models while leaving their redstone-link items unchanged
@Pseudo
@Mixin(targets = "dev.propulsionteam.propulsionsimulated.content.thruster.rcs_thruster.RcsThrusterRenderer", remap = false)
public abstract class PropulsionRcsDyeRenderMixin{
    @WrapMethod(method = "render(Ldev/propulsionteam/propulsionsimulated/content/thruster/rcs_thruster/RcsThrusterBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V")
    private void createthrusters$renderDye(@Coerce BlockEntity owner, float partialTick, PoseStack pose,
                                          MultiBufferSource buffers, int light, int overlay, Operation<Void> original){
        MultiBufferSource result = buffers;
        if(PropulsionDyeCompatibility.enabled() && owner instanceof ColorEffectTarget target){
            var preset = target.colorEffect();
            if(preset.active() || preset.additive()){
                double time = owner.getLevel() == null ? 0 : owner.getLevel().getGameTime() + partialTick;
                boolean single = BuiltInRegistries.BLOCK.getKey(owner.getBlockState().getBlock()).getPath().equals("single_rcs_thruster");
                result = type -> type != RenderType.translucent() ? buffers.getBuffer(type)
                        : new ColorEffectVertexConsumer(buffers.getBuffer(DesaturatedModelRenderTypes.translucent(preset.additive())),
                                preset, time, ColorEffectVertexConsumer.localProgress(pose.last().pose(), (x, y, z) ->
                                (single ? y - .875F : Math.max(Math.abs(x - .5F), Math.abs(z - .5F)) - .5F) / .3F), false);
            }
        }
        original.call(owner, partialTick, pose, result, light, overlay);
    }
}
