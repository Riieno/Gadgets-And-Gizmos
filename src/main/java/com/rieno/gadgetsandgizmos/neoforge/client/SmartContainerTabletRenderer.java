package com.rieno.gadgetsandgizmos.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.content.*;
import com.rieno.gadgetsandgizmos.lib.multiblock.MultiblockPanelLayout;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.rieno.gadgetsandgizmos.lib.client.render.MultiFluidTankRenderer;
import com.rieno.gadgetsandgizmos.lib.client.render.RetainedHologramRenderer;
import com.rieno.gadgetsandgizmos.lib.client.render.HologramRenderScope;
import com.rieno.gadgetsandgizmos.lib.client.render.RenderVisibilityGate;
import com.rieno.gadgetsandgizmos.lib.client.render.ClientRenderDistance;
import com.rieno.gadgetsandgizmos.lib.display.DisplayDistancePolicy;
import com.rieno.gadgetsandgizmos.lib.client.view.ViewSceneRenderer;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;
import com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import com.rieno.gadgetsandgizmos.lib.client.render.PanelRenderPose;

// Render the tablet as a decorative partial while retaining the original storage renderers
public final class SmartContainerTabletRenderer{
    private static final float SCALE = .75F;
    private static final AABB TABLET_BOUNDS = new AABB(0, 0, 1.5D / 16, 1, 2D / 16, 14.5D / 16).inflate(.002D);
    private static final RenderVisibilityGate<BlockEntity> VISIBILITY = new RenderVisibilityGate<>();
    private static final DisplayDistancePolicy DISTANCE = new DisplayDistancePolicy(32, 64);
    private SmartContainerTabletRenderer(){}

    private static void render(BlockEntity target, float partial, PoseStack poses, MultiBufferSource buffers, int light){
        render(target, poses, buffers, panel -> light);
    }

    // Draw panels on converted storage, lit from the open space in front of each panel
    public static void renderConverted(BlockEntity target, PoseStack poses, MultiBufferSource buffers){
        renderConvertedPanels(target, poses, buffers);
    }

    public static boolean renderConvertedPanels(BlockEntity target, PoseStack poses, MultiBufferSource buffers){
        var level = target.getLevel();
        if(level == null) return false;
        return render(target, poses, buffers, panel -> net.minecraft.client.renderer.LevelRenderer.getLightColor(level,
                BlockPos.containing(panel.center().x + panel.facing().getStepX() * .5D, panel.center().y,
                        panel.center().z + panel.facing().getStepZ() * .5D)));
    }

    private static boolean render(BlockEntity target, PoseStack poses, MultiBufferSource buffers,
                               java.util.function.ToIntFunction<MultiblockPanelLayout.Panel> lights){
        if(!SmartContainerTablets.tabletVisible(target)) return false;
        boolean hologram = HologramRenderScope.isActive();
        var mode = DISTANCE.mode(ClientRenderDistance.distanceSquared(target), true);
        if(!hologram && mode == DisplayDistancePolicy.Mode.HIDDEN) return false;
        boolean drawn = false;
        var origin = target.getBlockPos();
        for(var panel : SmartContainerTablets.panels(target)){
            if(!panel.owner().equals(target.getBlockPos())) continue;
            poses.pushPose();
            try{
                var face = panel.facing();
                PanelRenderPose.apply(poses, origin, panel.center(), face, .002D);
                poses.scale(SCALE, SCALE, SCALE);
                poses.translate(-.5D, 0, -.5D);
                // Visibility probes also submit geometry and must reach the render-stage flush.
                drawn = true;
                if(!hologram && !ViewSceneRenderer.isCapturing()
                        && !VISIBILITY.shouldRender(target, face, poses, buffers, TABLET_BOUNDS)) continue;
                CachedBuffers.partial(CTPartialModels.SMART_CONTAINER_TABLET, Blocks.AIR.defaultBlockState())
                        .light(lights.applyAsInt(panel)).renderInto(poses, buffers.getBuffer(RenderType.cutoutMipped()));
                if(!hologram) DiagnosticTabletGuiProjection.renderContainer(SmartContainerTablets.controller(target),
                        DiagnosticTabletSurface.screen(net.minecraft.core.Direction.UP), poses, buffers, mode == DisplayDistancePolicy.Mode.LIVE);
            }finally{ poses.popPose(); }
        }
        return drawn;
    }


    public static final class Tank extends MultiFluidTankRenderer{
        public Tank(BlockEntityRendererProvider.Context ctx){ super(ctx); }
        @Override public RetainedHologramRenderer createHologramRenderer(BlockEntity entity){
            return entity instanceof FluidTankBlockEntity tank ? createRetainedTankRenderer(tank,
                    () -> SmartContainerTablets.presentation(tank).ordinal()) : null;
        }
        @Override protected void renderSafe(FluidTankBlockEntity tank, float partial, PoseStack poses,
                                             MultiBufferSource buffers, int light, int overlay){
            if(SmartContainerTablets.contentsVisible(tank)) super.renderSafe(tank, partial, poses, buffers, light, overlay);
            SmartContainerTabletRenderer.render(tank, partial, poses, buffers, light);
        }
        @Override public boolean shouldRender(FluidTankBlockEntity tank, Vec3 camera){
            return (SmartContainerTablets.contentsVisible(tank) && tank.isController()
                    || SmartContainerTablets.tabletVisible(tank) && ClientRenderDistance.distanceSquared(tank) <= 64D * 64D && SmartContainerTablets.ownsPanel(tank))
                    && super.shouldRender(tank, camera);
        }
    }

    public static final class Vault extends SmartBlockEntityRenderer<ItemVaultBlockEntity>{
        public Vault(BlockEntityRendererProvider.Context ctx){ super(ctx); }
        @Override public boolean shouldRender(ItemVaultBlockEntity vault, Vec3 camera){
            return SmartContainerTablets.tabletVisible(vault) && ClientRenderDistance.distanceSquared(vault) <= 64D * 64D
                    && SmartContainerTablets.ownsPanel(vault) && super.shouldRender(vault, camera);
        }
        @Override protected void renderSafe(ItemVaultBlockEntity vault, float partial, PoseStack poses,
                                             MultiBufferSource buffers, int light, int overlay){
            SmartContainerTabletRenderer.render(vault, partial, poses, buffers, light);
        }
    }
}
