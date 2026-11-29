package com.rieno.gadgetsandgizmos.content;

import com.mojang.serialization.MapCodec;
import com.rieno.gadgetsandgizmos.lib.physics.TransientLightBlock;
import net.minecraft.world.level.block.Block;

// Retain the plume marker registration while sharing light expiration with other emitters
public final class PlumeLightBlock extends TransientLightBlock{
    public static final MapCodec<PlumeLightBlock> CODEC = simpleCodec(PlumeLightBlock::new);
    public PlumeLightBlock(Properties properties){ super(properties); }
    @Override protected MapCodec<? extends Block> codec(){ return CODEC; }
}
