package com.rieno.gadgetsandgizmos.compat.createpropulsion.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.rieno.gadgetsandgizmos.compat.createpropulsion.PropulsionDyeCompatibility;
import com.rieno.gadgetsandgizmos.lib.client.render.ColorEffectRenderTypes;
import com.rieno.gadgetsandgizmos.lib.client.render.ColorEffectShader;
import com.rieno.gadgetsandgizmos.lib.client.render.ColorEffectShaderPreset;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
import java.util.function.Consumer;
import com.rieno.gadgetsandgizmos.lib.client.render.ColorEffectVertexConsumer;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectTarget;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectContext;
import dev.propulsionteam.propulsionsimulated.client.render.plume.PlumeRenderParams;
import dev.propulsionteam.propulsionsimulated.client.render.plume.PlumeRenderType;
import dev.propulsionteam.propulsionsimulated.client.render.plume.PlumeShaders;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jetbrains.annotations.Nullable;

// Keep the native plume shader's shape and detail before desaturating and applying each vertex's preset
public final class PropulsionPlumeDyeRenderer{
    private static final VertexFormat FORMAT = ColorEffectShader.withTint(DefaultVertexFormat.POSITION_TEX_COLOR);
    private static ShaderInstance shader;
    private static ShaderInstance queuedShader;
    private static final RenderType QUEUED_ALPHA = ColorEffectRenderTypes.shader("createthrusters_propulsion_queued_dye", FORMAT,
            PropulsionPlumeDyeRenderer::queuedShader, false);
    private static final RenderType QUEUED_ADDITIVE = ColorEffectRenderTypes.shader("createthrusters_propulsion_queued_dye_additive", FORMAT,
            PropulsionPlumeDyeRenderer::queuedShader, PlumeRenderType.plume());
    private static final RenderType ALPHA = ColorEffectRenderTypes.shader("createthrusters_propulsion_dye", FORMAT,
            PropulsionPlumeDyeRenderer::shader, false);
    private static final RenderType ADDITIVE = ColorEffectRenderTypes.shader("createthrusters_propulsion_dye_additive", FORMAT,
            PropulsionPlumeDyeRenderer::shader, PlumeRenderType.plume());

    private PropulsionPlumeDyeRenderer(){}

    public static void registerShaders(RegisterShadersEvent evt){
        try{
            evt.registerShader(ColorEffectShader.create(evt.getResourceProvider(), ResourceLocation.parse("createpropulsion:plume"),
                    ResourceLocation.parse("createthrusters:propulsion_dye_plume"), FORMAT), val -> shader = val);
            evt.registerShader(ColorEffectShader.createPreset(evt.getResourceProvider(), ResourceLocation.parse("createpropulsion:plume"),
                    ResourceLocation.parse("createthrusters:propulsion_dye_queued_plume"), FORMAT), val -> queuedShader = val);
        }catch(java.io.IOException err){ throw new IllegalStateException("Failed to load Propulsion dye plume shader", err); }
    }

    private static ShaderInstance shader(){
        ColorEffectRenderTypes.copyFloatUniforms(PlumeShaders.plume(), shader, "Time", "Power", "Voxel", "DyeColor");
        return shader;
    }

    // Copy the native shape uniforms and upload this queued plume's full preset at its flush
    private static ShaderInstance queuedShader(){
        ColorEffectRenderTypes.copyFloatUniforms(PlumeShaders.plume(), queuedShader, "Time", "Power", "Voxel", "DyeColor");
        var snapshot = ColorEffectContext.current();
        var preset = snapshot == null ? ColorEffectPreset.DEFAULT : snapshot.preset();
        ColorEffectShaderPreset.apply(queuedShader, preset, snapshot == null ? 0 : snapshot.time());
        if(queuedShader != null && preset.active()){
            var dye = queuedShader.getUniform("DyeColor");
            if(dye != null) dye.set(-1.0F, -1.0F, -1.0F);
        }
        return queuedShader;
    }

    // Flush each deferred plume while its matrices, native uniforms and own preset are still current
    public static void draw(@Nullable ColorEffectContext.Snapshot snapshot, PoseStack pose, MultiBufferSource buffers,
                            PlumeRenderParams params, Vec3 direction, Consumer<MultiBufferSource> render){
        if(!PropulsionDyeCompatibility.enabled() || snapshot == null
                || !snapshot.preset().active() && !snapshot.preset().additive()){
            render.accept(buffers);
            return;
        }
        if(!(buffers instanceof MultiBufferSource.BufferSource source)){
            render.accept(buffers(snapshot, buffers));
            return;
        }
        RenderType type = snapshot.preset().additive() ? QUEUED_ADDITIVE : QUEUED_ALPHA;
        Vec3 axis = direction.normalize();
        var progress = ColorEffectVertexConsumer.localProgress(pose.last().pose(), (x, y, z) ->
                (float)((x * axis.x + y * axis.y + z * axis.z) / Math.max(params.length(), 1.0E-4F)));
        MultiBufferSource dyed = nativeType -> nativeType != PlumeRenderType.plume() ? buffers.getBuffer(nativeType)
                : ColorEffectVertexConsumer.shaderProgress(source.getBuffer(type), progress);
        try(var scope = ColorEffectContext.push(snapshot.preset(), snapshot.time())){
            try{ render.accept(dyed); }
            finally{ source.endBatch(type); }
        }
    }

    public static MultiBufferSource buffers(BlockEntity owner, MultiBufferSource buffers, float partialTick){
        if(!PropulsionDyeCompatibility.enabled() || !(owner instanceof ColorEffectTarget target)) return buffers;
        var preset = target.colorEffect();
        double time = owner.getLevel() == null ? 0 : owner.getLevel().getGameTime() + partialTick;
        return buffers(new ColorEffectContext.Snapshot(preset, time), buffers);
    }

    public static MultiBufferSource buffers(ColorEffectContext.Snapshot snapshot, MultiBufferSource buffers){
        if(!PropulsionDyeCompatibility.enabled() || snapshot == null) return buffers;
        var preset = snapshot.preset();
        if(!preset.active() && !preset.additive()) return buffers;
        return type -> type != PlumeRenderType.plume() ? buffers.getBuffer(type)
                : new ColorEffectVertexConsumer(buffers.getBuffer(preset.additive() ? ADDITIVE : ALPHA),
                        preset, snapshot.time(), (x, y, z) -> 0, true, true);
    }

    // Sample the preset once per queued plume and hand it to the native DyeColor uniform
    public static PlumeRenderParams dyed(@Nullable ColorEffectContext.Snapshot snapshot, PlumeRenderParams params){
        if(!PropulsionDyeCompatibility.enabled() || snapshot == null || !snapshot.preset().active()) return params;
        int rgb = snapshot.preset().sample(snapshot.time(), 0.0F, 0) & 0xFFFFFF;
        return new PlumeRenderParams(params.direction(), params.power(), params.length(), params.radius(), params.alpha(),
                params.red(), params.green(), params.blue(), params.shape(), rgb, params.capRadius(), params.flare(), params.settle());
    }
}
