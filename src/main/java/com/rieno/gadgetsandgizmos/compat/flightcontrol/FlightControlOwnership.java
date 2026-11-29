package com.rieno.gadgetsandgizmos.compat.flightcontrol;

import com.rieno.gadgetsandgizmos.lib.control.ControllerOwnership;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;

// Display the active G&G coordinator while retaining native engine diagnostics
public final class FlightControlOwnership{
    private FlightControlOwnership(){}

    public static void updateTooltip(List<Component> tooltip, ControllerOwnership owner){
        com.rieno.gadgetsandgizmos.lib.control.ControllerOwnershipTooltips.updateTooltip(tooltip, owner);
    }
}
