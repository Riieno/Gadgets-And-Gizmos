package com.rieno.gadgetsandgizmos.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.rieno.gadgetsandgizmos.compat.createpropulsion.PropulsionDyeCompatibility;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

// Light the nightly's plume glow with the applied dye preset instead of the native flame colour
@Pseudo
@Mixin(targets = "dev.propulsionteam.propulsionsimulated.client.render.plume.ThrusterVisualEffects", remap = false)
public abstract class PropulsionPlumeGlowDyeMixin{
    @WrapOperation(method = "keepGlow", require = 0, at = @At(value = "INVOKE",
            target = "Ldev/propulsionteam/propulsionsimulated/client/render/plume/PlumeGlow;keep(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;JFFFFF)V"))
    private static void createthrusters$glowDye(BlockPos pos, Vec3 at, long gameTime, float time, float power,
                                              float red, float green, float blue, Operation<Void> original){
        // The plume dye wrapper around renderInternal has already pushed this thruster's preset
        ColorEffectContext.Snapshot snapshot = PropulsionDyeCompatibility.enabled() ? ColorEffectContext.current() : null;
        if(snapshot != null && snapshot.preset().active()){
            int rgb = snapshot.preset().sample(snapshot.time(), 0.0F, 0);
            red = (rgb >> 16 & 0xFF) / 255.0F;
            green = (rgb >> 8 & 0xFF) / 255.0F;
            blue = (rgb & 0xFF) / 255.0F;
        }
        original.call(pos, at, gameTime, time, power, red, green, blue);
    }
}
