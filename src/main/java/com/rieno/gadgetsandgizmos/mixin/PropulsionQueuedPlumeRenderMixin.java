package com.rieno.gadgetsandgizmos.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.compat.createpropulsion.client.PropulsionPlumeDyeRenderer;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectContext;
import dev.propulsionteam.propulsionsimulated.client.render.plume.PlumeRenderParams;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

// Apply and flush the queued plume's own shader preset after the native renderer selects its uniforms
@Pseudo
@Mixin(targets = "dev.propulsionteam.propulsionsimulated.client.render.plume.PlumeRenderer", remap = false)
public abstract class PropulsionQueuedPlumeRenderMixin{
    @WrapMethod(method = "draw")
    private static void createthrusters$drawEffect(PoseStack pose, MultiBufferSource buffers, PlumeRenderParams params,
                                                 float time, Vec3 direction, Quaternionf orientation, Operation<Void> original){
        var snapshot = (Object)params instanceof ColorEffectContext.Carrier carrier ? carrier.colorEffectSnapshot() : null;
        PropulsionPlumeDyeRenderer.draw(snapshot, pose, buffers, params, direction,
                dyed -> original.call(pose, dyed, params, time, direction, orientation));
    }
}
