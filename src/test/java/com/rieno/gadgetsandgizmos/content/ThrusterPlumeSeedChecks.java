package com.rieno.gadgetsandgizmos.content;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@EventBusSubscriber(modid = "createthrusters")
public final class ThrusterPlumeSeedChecks{
    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(Boolean.getBoolean("gadgetsngizmos.thrusterPlumeSeed")) event.getServer().halt(false);
    }
}
