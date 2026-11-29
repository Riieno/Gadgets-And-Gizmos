package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.interaction.BlockInteractionTracker;
import com.rieno.gadgetsandgizmos.lib.physics.SableTransformApi;
import com.rieno.gadgetsandgizmos.registry.CTAdvancements;

// Award a repeating Smart Gearbox face without requiring a particular controller or attached machine
public final class PerpetualEngineAdvancement{
    // Prevent construction
    private PerpetualEngineAdvancement(){}

    // Credit the gearbox's last user and players close enough to observe the engine
    public static void detected(BiDirectionalGearboxBlockEntity gearbox){
        var level = gearbox.getLevel();
        if(level == null || level.isClientSide || gearbox.isRemoved()) return;
        var trigger = CTAdvancements.PERPETUAL_ENGINE.get();
        var origin = BlockInteractionTracker.last(level, gearbox.getBlockPos());
        var server = level.getServer();
        if(origin != null && server != null){
            var player = server.getPlayerList().getPlayer(origin.playerId());
            if(player != null) trigger.trigger(player);
        }
        trigger.triggerNearby(level, SableTransformApi.toWorldPosition(gearbox, gearbox.getBlockPos().getCenter()), 16.0D);
    }
}
