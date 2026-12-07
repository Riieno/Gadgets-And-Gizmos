package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.neoforge.network.GraphSoundPayload;
import com.rieno.gadgetsandgizmos.lib.network.SpatialSoundPayload;
import com.rieno.gadgetsandgizmos.lib.client.sound.SpatialSoundClient;

// Keep the mod's existing packet compatible while sharing playback in the library.
public final class GraphSoundClient{
    private GraphSoundClient(){}
    public static void handle(GraphSoundPayload msg){
        SpatialSoundClient.handle(new SpatialSoundPayload(msg.playbackId(), msg.soundId(), msg.x(), msg.y(), msg.z(),
                msg.volume(), msg.pitch(), msg.loop(), msg.stop(), msg.subLevelId(), msg.localX(), msg.localY(), msg.localZ(), msg.updateOnly()));
    }
}
