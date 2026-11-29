package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.compat.createpropulsion.PropulsionDyeCompatibility;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectState;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectTarget;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// RCS blocks use their own block entity rather than the ordinary thruster base
@Pseudo
@Mixin(targets = "dev.propulsionteam.propulsionsimulated.content.thruster.rcs_thruster.RcsThrusterBlockEntity", remap = false)
public abstract class PropulsionRcsDyeMixin implements ColorEffectTarget{
    @Unique private final ColorEffectState createthrusters$dye = new ColorEffectState();
    @Override public boolean acceptsColorEffect(){ return PropulsionDyeCompatibility.enabled(); }
    @Override public ColorEffectPreset colorEffect(){ return createthrusters$dye.preset(); }
    @Override public void applyColorEffect(ColorEffectPreset preset){
        if(acceptsColorEffect()) createthrusters$dye.apply((BlockEntity)(Object)this, preset);
    }
    @Inject(method = "write", at = @At("TAIL"))
    private void createthrusters$writeDye(CompoundTag tag, HolderLookup.Provider provider, boolean packet, CallbackInfo ci){ createthrusters$dye.write(tag); }
    @Inject(method = "read", at = @At("TAIL"))
    private void createthrusters$readDye(CompoundTag tag, HolderLookup.Provider provider, boolean packet, CallbackInfo ci){ createthrusters$dye.read(tag); }
}
