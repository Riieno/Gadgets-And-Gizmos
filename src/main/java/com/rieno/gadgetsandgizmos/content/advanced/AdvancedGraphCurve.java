package com.rieno.gadgetsandgizmos.content.advanced;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import net.minecraft.nbt.CompoundTag;
import com.rieno.gadgetsandgizmos.lib.graph.CurveGraphNode;

// Evaluate editable curves with clamped interpolation between control points
public final class AdvancedGraphCurve {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final double DEFAULT_MINIMUM = CurveGraphNode.DEFAULT_MINIMUM;
    public static final double DEFAULT_MAXIMUM = CurveGraphNode.DEFAULT_MAXIMUM;
    public static final double DEFAULT_SPEED = CurveGraphNode.DEFAULT_SPEED;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the advanced graph curve
    private AdvancedGraphCurve() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Evaluate the advanced graph curve
    public static double evaluate(CompoundTag data, double pos) {
        return CurveGraphNode.evaluate(data, pos);
    }

    // Advance the advanced graph curve
    public static double advance(double pos, double speed, boolean forward) {
        return CurveGraphNode.advance(new CurveGraphNode.Playback(pos, forward ? 1 : 0, false, forward), speed).progress();
    }

    // Map the value
    public static double mapValue(CompoundTag data, double pos, double val,
                                  double minimum, double maximum) {
        return CurveGraphNode.mapValue(data, pos, val, minimum, maximum);
    }

    // Check if this is an input pulse
    public static boolean isInputPulse(String eventId) {
        return eventId != null && (eventId.startsWith("input:")
                || eventId.startsWith("key:") || eventId.startsWith("mouse:"));
    }

    // Check if this is an active input pulse
    public static boolean isActiveInputPulse(String eventId) {
        return isInputPulse(eventId) && !eventId.endsWith(":inactive")
                && !eventId.endsWith(":released");
    }

}
