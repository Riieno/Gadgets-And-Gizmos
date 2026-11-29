package com.rieno.gadgetsandgizmos.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.content.CameraBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import com.rieno.gadgetsandgizmos.lib.client.render.ModelParts;
import com.rieno.gadgetsandgizmos.CreateThrusters;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import org.joml.Quaternionf;

// Draw the stand and its independently tilted camera child
public final class CameraRenderer implements BlockEntityRenderer<CameraBlockEntity>{
    private static final ResourceLocation STAND = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/camera/contraption_camera_stand");
    private static final ResourceLocation HEAD = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/camera/contraption_camera");

    public static void registerModels(ModelEvent.RegisterAdditional evt){
        evt.register(new ModelResourceLocation(STAND, "standalone"));
        evt.register(new ModelResourceLocation(HEAD, "standalone"));
    }

    // Create the registered partial renderer
    public CameraRenderer(BlockEntityRendererProvider.Context ctx){}
    // Apply mount, stand and camera transformations around their shared hinge
    @Override
    public void render(CameraBlockEntity be, float partialTick, PoseStack stack,
                              MultiBufferSource buffers, int light, int overlay){
        var joints = be.joints(partialTick);
        var vertices = buffers.getBuffer(RenderType.cutoutMipped());
        stack.pushPose();
        stack.translate(0.5D, 0.5D, 0.5D);
        stack.mulPose(new Quaternionf(be.mountOrientation()));
        stack.mulPose(new Quaternionf(joints.stand()));
        stack.translate(-0.5D, -0.5D, -0.5D);
        ModelParts.render(STAND, be.getBlockState(), stack, vertices, light, overlay);
        stack.translate(0.5D, 0.5D, 0.5D);
        stack.mulPose(new Quaternionf(joints.camera()));
        stack.translate(-0.5D, -0.5D, -0.5D);
        ModelParts.render(HEAD, be.getBlockState(), stack, vertices, light, overlay);
        stack.popPose();
    }
}
