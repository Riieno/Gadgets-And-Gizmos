package com.rieno.gadgetsandgizmos.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.rieno.gadgetsandgizmos.lib.client.render.AccessoryHeadwearRenderer;
import com.rieno.gadgetsandgizmos.neoforge.client.PlayerMannequinRenderer.MannequinRenderPlayer;
import com.simibubi.create.content.equipment.hats.CreateHatArmorLayer;
import com.simibubi.create.content.equipment.hats.EntityHats;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Animated heads may have empty root cubes, so use the player head transform for mannequin hats
@Mixin(value = CreateHatArmorLayer.class, remap = false)
public abstract class PlayerMannequinHeadwearMixin<T extends LivingEntity, M extends EntityModel<T>>
        extends RenderLayer<T, M>{
    protected PlayerMannequinHeadwearMixin(RenderLayerParent<T, M> parent){ super(parent); }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void ct$mannequinHat(PoseStack poses, MultiBufferSource buffers, int light, LivingEntity entity,
                                  float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                                  float netHeadYaw, float headPitch, CallbackInfo callback){
        if(!(entity instanceof MannequinRenderPlayer) || !(getParentModel() instanceof HumanoidModel<?> model)) return;
        AccessoryHeadwearRenderer.renderHat(EntityHats.getHatFor(entity), entity, model, poses, buffers, light, 0);
        callback.cancel();
    }
}
