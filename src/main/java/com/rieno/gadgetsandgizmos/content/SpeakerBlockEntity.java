package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.sound.WirelessSpeakerBlockEntity;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class SpeakerBlockEntity extends WirelessSpeakerBlockEntity{
    public SpeakerBlockEntity(BlockPos pos, BlockState state){ super(CTBlockEntities.SPEAKER.get(), pos, state); }
}
