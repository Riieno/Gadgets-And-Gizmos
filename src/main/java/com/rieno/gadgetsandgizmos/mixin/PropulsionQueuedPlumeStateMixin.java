package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.lib.color.ColorEffectContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Save each submitted plume's own preset before nightly renders the queue
@Pseudo
@Mixin(targets = "dev.propulsionteam.propulsionsimulated.client.render.plume.PlumeRenderParams", remap = false)
public abstract class PropulsionQueuedPlumeStateMixin implements ColorEffectContext.Carrier{
    @Unique private ColorEffectContext.Snapshot createthrusters$effect;

    @Inject(method = "<init>(Lnet/minecraft/core/Direction;FFFFFFFLdev/propulsionteam/propulsionsimulated/client/render/plume/PlumeShape;Ljava/lang/Integer;FFF)V",
            at = @At("RETURN"))
    private void createthrusters$captureEffect(CallbackInfo ci){ createthrusters$effect = ColorEffectContext.current(); }

    @Override public ColorEffectContext.Snapshot colorEffectSnapshot(){ return createthrusters$effect; }
}
