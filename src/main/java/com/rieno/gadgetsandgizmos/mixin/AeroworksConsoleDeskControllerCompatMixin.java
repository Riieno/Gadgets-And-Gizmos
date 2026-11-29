package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.compat.aeroworks.AeroworksControllerCompat;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Expose Aeroworks 1.5+ control desks and control stands to the analogue controller
@Pseudo
@Mixin(targets = "com.mred231.aeroworks.content.controls.console.ConsoleBlockEntity", remap = false)
public abstract class AeroworksConsoleDeskControllerCompatMixin {
    // Reapply controller signals after unattended channels spring back and before the console pushes its network
    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mred231/aeroworks/content/controls/console/ConsoleBlockEntity;pushNetworkIfChanged()V",
                    shift = At.Shift.BEFORE
            ),
            require = 0,
            remap = false
    )
    private void ct$reapplyControllerSignals(CallbackInfo callbackInfo) {
        AeroworksControllerCompat.reapplyDirectSignals((BlockEntity) (Object) this);
    }
}
