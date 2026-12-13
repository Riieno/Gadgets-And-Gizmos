package com.rieno.gadgetsandgizmos.compat.createpropulsion;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import net.minecraft.util.Mth;

// Handle precise Propulsion throttle values
public final class PropulsionPreciseThrottle {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the propulsion precise throttle
    private PropulsionPreciseThrottle() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Normalize the propulsion precise throttle
    public static float normalize(double throttle) {
        if (!Double.isFinite(throttle)) {
            return 0.0F;
        }
        return (float) Mth.clamp(throttle, 0.0D, 1.0D);
    }

    // Resolve the controller
    public static AbstractThrusterBlockEntity resolveController(AbstractThrusterBlockEntity thruster) {
// Consumer integration: addon_PropulsionPreciseThrottle_1
// End consumer integration: addon_PropulsionPreciseThrottle_1

        Object controller = com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterAccess.controller(thruster);
        return controller instanceof AbstractThrusterBlockEntity target ? target : thruster;
    }

    // Apply the propulsion precise throttle
    public static boolean apply(AbstractThrusterBlockEntity thruster, double throttle) {
        if (thruster == null) {
            return false;
        }
        AbstractThrusterBlockEntity target = resolveController(thruster);
        var control = com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterControl.of(target);
        if(control == null) return false;
        control.setThrottle(throttle);
        return true;
    }
}
