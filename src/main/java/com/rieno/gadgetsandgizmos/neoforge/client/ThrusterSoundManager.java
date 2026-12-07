package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.content.ThrusterBlockEntity;
import net.minecraft.client.Minecraft;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import java.util.Map;

// A rendered member can start its controller's loop even when the controller itself is off screen.
public final class ThrusterSoundManager{
    private record Source(UUID frame, BlockPos controller){}
    private record Playback(ThrusterBlockEntity owner, ThrusterLoopSoundInstance sound){}
    private static final Map<Source,Playback> ACTIVE = new HashMap<>();
    private static Source source(ThrusterBlockEntity member){
        return new Source(SimulatedHelper.getContainingSubLevelId(member),member.getClusterOrigin());
    }
    private ThrusterSoundManager(){}

    public static void touch(ThrusterBlockEntity member){
        var minecraft = Minecraft.getInstance();
        if(minecraft.level == null || minecraft.isPaused()) return;
        var root = member.getClusterController();
        if(!root.isClientEffectSourceValid() || root.getLevel() != minecraft.level || !root.isActive()
                || root.isSoundFiltered() || CTConfigs.CLIENT.thrusterMaxVolume.get() <= 0) return;
        Source key = source(root);
        var playback = ACTIVE.get(key);
        var sound = playback == null ? null : playback.sound();
        if(sound != null && sound.isFocusedMode() == root.isFocusedMode() && !sound.isStopped()) return;
        if(sound != null) sound.stopImmediately();
        var created = new ThrusterLoopSoundInstance(root,root.isFocusedMode(),minecraft.level.getGameTime());
        ACTIVE.put(key,new Playback(root,created));
        minecraft.getSoundManager().queueTickingSound(created);
    }

    public static void stop(ThrusterBlockEntity member){
        ACTIVE.values().removeIf(playback -> {
            if(playback.owner() != member) return false;
            playback.sound().stopImmediately(); return true;
        });
    }

    public static void tick(){
        var minecraft = Minecraft.getInstance();
        var iterator = ACTIVE.entrySet().iterator();
        while(iterator.hasNext()){
            var entry = iterator.next();
            var root = entry.getValue().owner();
            var sound = entry.getValue().sound();
            if(minecraft.level == null || root.getLevel() != minecraft.level || !root.isClientEffectSourceValid()
                    || !entry.getKey().equals(source(root)) || root.isFocusedMode() != sound.isFocusedMode()){
                sound.stopImmediately(); iterator.remove();
            }else if(sound.isStopped() || !minecraft.getSoundManager().isActive(sound)
                    && !sound.isInStartupGrace(minecraft.level.getGameTime())) iterator.remove();
        }
    }
}
