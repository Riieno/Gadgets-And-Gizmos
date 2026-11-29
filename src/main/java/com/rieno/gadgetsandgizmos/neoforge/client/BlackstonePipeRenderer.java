package com.rieno.gadgetsandgizmos.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.content.BlackstonePipeBlock;
import com.rieno.gadgetsandgizmos.content.BlackstonePipeBlockEntity;
import com.rieno.gadgetsandgizmos.lib.client.render.FluidTankLayerLayout;
import com.rieno.gadgetsandgizmos.lib.client.render.MultiFluidTankRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

// Show every fluid in a windowed straight Blackstone Pipe as stacked layers
public final class BlackstonePipeRenderer implements BlockEntityRenderer<BlackstonePipeBlockEntity>{
    private static final float MIN = 4.5F / 16, MAX = 11.5F / 16;

    public BlackstonePipeRenderer(BlockEntityRendererProvider.Context ctx){}

    @Override
    public void render(BlackstonePipeBlockEntity pipe, float partial, PoseStack poses, MultiBufferSource buffers, int light, int overlay){
        var state = pipe.getBlockState();
        if(!(state.getBlock() instanceof BlackstonePipeBlock) || !state.getValue(BlackstonePipeBlock.WINDOW)) return;
        var axis = BlackstonePipeBlock.straightAxis(state);
        var tank = pipe.tank();
        if(axis == null || tank.isEmpty()) return;
        var layers = FluidTankLayerLayout.layout(tank, BlackstonePipeBlockEntity.CAPACITY,
                (float)tank.getFluidAmount() / BlackstonePipeBlockEntity.CAPACITY);
        for(var layer : layers){
            if(axis == Direction.Axis.Y){
                MultiFluidTankRenderer.renderFluidLayer(layer.fluid(), MIN, (float)layer.bottom(), MIN, MAX, (float)layer.top(), MAX,
                        poses, buffers, light);
                continue;
            }
            float bottom = MIN + (float)(layer.bottom() * (MAX - MIN));
            float top = MIN + (float)(layer.top() * (MAX - MIN));
            boolean x = axis == Direction.Axis.X;
            MultiFluidTankRenderer.renderFluidLayer(layer.fluid(), x ? 0 : MIN, bottom, x ? MIN : 0,
                    x ? 1 : MAX, top, x ? MAX : 1, poses, buffers, light);
        }
    }
}
