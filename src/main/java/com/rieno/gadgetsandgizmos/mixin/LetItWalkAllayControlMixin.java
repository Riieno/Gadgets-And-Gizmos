package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.lib.compat.letitwalk.LetItWalkApi;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Let an external pilot hold the vessel's native controls until its request expires
@Pseudo
@Mixin(targets = "dev.letitwalk.content.AllayVesselBlockEntity", remap = false)
public abstract class LetItWalkAllayControlMixin{
    @Inject(method = "wander", at = @At("HEAD"), cancellable = true)
    private void createThrusters$externalPilot(CallbackInfo ci){
        if(LetItWalkApi.externallyControlled((BlockEntity)(Object)this)) ci.cancel();
    }
}
