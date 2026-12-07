package com.rieno.gadgetsandgizmos.compat.letitwalk;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

// Delegate the optional native callback to the shared altitude controller
public final class LetItWalkFlightControl{
    private LetItWalkFlightControl(){}
    public static void apply(BlockEntity core, ServerSubLevel body){
        com.rieno.gadgetsandgizmos.lib.compat.letitwalk.LetItWalkFlightControl.apply(core, body);
    }
}
