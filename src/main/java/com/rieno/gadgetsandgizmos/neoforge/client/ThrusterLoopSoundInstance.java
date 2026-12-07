package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.content.ThrusterBlockEntity;
import com.rieno.gadgetsandgizmos.lib.client.sound.FadingLoopSoundInstance;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import com.rieno.gadgetsandgizmos.registry.CTSoundEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

// One fading source per shared throttle, positioned at the multiblock's moving centre.
public final class ThrusterLoopSoundInstance extends FadingLoopSoundInstance{
    private final boolean focusedMode;
    private final long createdAtTick;

    public ThrusterLoopSoundInstance(ThrusterBlockEntity thruster, boolean focusedMode, long createdAtTick){
        super(focusedMode ? CTSoundEvents.THRUSTER_BEAM.get() : CTSoundEvents.THRUSTER_IDLE.get(),
                SoundSource.BLOCKS,.92F,
                () -> thruster.isClientEffectSourceValid() && thruster.getLevel() == Minecraft.getInstance().level
                        ? WorldSpaces.toWorldPosition(thruster,thruster.controlledThrustPosition()) : null,
                volumeTarget(thruster,focusedMode));
        this.focusedMode = focusedMode;
        this.createdAtTick = createdAtTick;
    }

    private static java.util.function.DoubleSupplier volumeTarget(ThrusterBlockEntity thruster, boolean focusedMode){
        var origin = thruster.getClusterOrigin();
        return () -> origin.equals(thruster.getClusterOrigin()) ? targetVolume(thruster,focusedMode) : 0;
    }

    private static float targetVolume(ThrusterBlockEntity thruster, boolean focusedMode){
        if(thruster.isFocusedMode() != focusedMode
                || !thruster.isActive() || thruster.isSoundFiltered()) return 0;
        float max = Mth.clamp(CTConfigs.CLIENT.thrusterMaxVolume.get().floatValue(),0,2);
        float throttle = Mth.clamp(thruster.getAppliedThrottle(),0,1);
        return (focusedMode ? .03F+.45F*throttle : .06F+1.45F*throttle*throttle*throttle)*max;
    }

    public boolean isFocusedMode(){ return focusedMode; }
    public boolean isInStartupGrace(long tick){ return tick-createdAtTick < 35; }
}
