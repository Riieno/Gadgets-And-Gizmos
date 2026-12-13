package com.rieno.gadgetsandgizmos.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.lib.client.render.BearingLinkRenderer;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

// Retain Simulated's renderer and add the fixed Maglev link
public final class AnchoredSwivelBearingRenderer extends SwivelBearingRenderer{
    public AnchoredSwivelBearingRenderer(BlockEntityRendererProvider.Context context){ super(context); }
    @Override protected void renderSafe(SwivelBearingBlockEntity bearing, float partialTick, PoseStack poses,
            MultiBufferSource buffers, int light, int overlay){
        BearingLinkRenderer.render(bearing, partialTick, poses, buffers, light, overlay);
        super.renderSafe(bearing, partialTick, poses, buffers, light, overlay);
    }
}
