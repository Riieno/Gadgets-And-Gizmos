package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.ThrusterBlockEntity;
import com.rieno.gadgetsandgizmos.content.ThrusterBlock;
import com.rieno.gadgetsandgizmos.content.PlumeRainbow;
import com.rieno.gadgetsandgizmos.config.SeasonalPlumeEffects;
import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.lib.client.render.EmissiveModelParts;
import com.rieno.gadgetsandgizmos.lib.client.render.MetaballPlumeRenderer;
import com.rieno.gadgetsandgizmos.lib.client.render.SubLevelClientRenderApi;
import com.rieno.gadgetsandgizmos.lib.client.render.WorldParticleCollision;
import com.rieno.gadgetsandgizmos.particle.worldspace.WorldSpaceParticleEmitter;
import net.minecraft.client.multiplayer.ClientLevel;
import com.rieno.gadgetsandgizmos.lib.color.ColorGradient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import com.rieno.gadgetsandgizmos.lib.color.ColorEffectPreset;
import com.rieno.gadgetsandgizmos.lib.client.render.ContainedEntityRenderer;
import com.rieno.gadgetsandgizmos.registry.CTItems;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.item.ItemStack;

// Draw the Thruster
public class ThrusterRenderer implements BlockEntityRenderer<ThrusterBlockEntity> {
        /*--------------------------------------------------------##---------------------------------------------------------

        =======================================================================================================================
                                                               Constants
        =======================================================================================================================

        ------------------------------------------------------------##-----------------------------------------------------*/

        private static final ResourceLocation BEACON_BEAM_TEXTURE =
                        ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/beacon_beam.png");
        private static final float BEAM_WIDTH_SCALE = 1.5f;
        private static final float FOCUSED_PLUME_REACH = 12F;
        private static final float ALLAY_LOOK_SCALE = 0.62f;
        private final ContainedEntityRenderer<Allay> allay = new ContainedEntityRenderer<>(EntityType.ALLAY,
                entity -> entity.setItemSlot(EquipmentSlot.HEAD, new ItemStack(CTItems.PILOT_CAP.get())));

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the thruster
    public ThrusterRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Draw the thruster
    @Override
    public void render(ThrusterBlockEntity be, float partialTicks, PoseStack ms,
                       MultiBufferSource buffer, int light, int overlay) {

        if (!be.isClientEffectSourceValid()) {
            ThrusterSoundManager.stop(be);
            MetaballPlumeRenderer.stopEmitter(be);
            return;
        }

        BlockState state = be.getBlockState();
        boolean focusedMode = be.isFocusedMode();
        if(be.isCelebrationThruster()){
            renderAllay(be, ms, buffer, light);
        }

        if(!CTConfigs.CLIENT.useThrusterPlumeV2Renderer.get() || be.isCelebrationThruster()
                || be.isParticleFiltered() || !CTConfigs.SERVER.enableThrusterParticles.get()
                || CTConfigs.CLIENT.thrusterParticleScale.get() <= 0){
            MetaballPlumeRenderer.removeEmitter(be);
        }else if(be.isClientPlumeVisible()){
            updateWorldPlume(be);
        }else{
            MetaballPlumeRenderer.stopEmitter(be);
        }

        if (!be.isActive()) {
            return;
        }

        if(focusedMode) renderIonGlow(be, ms, buffer);

        ThrusterSoundManager.touch(be);

        if(be.isCelebrationThruster()) return;

        if (be.isParticleFiltered()) {
            return;
        }
        if(!be.isClientPlumeVisible()) return;

        if (focusedMode) {
            if(!CTConfigs.CLIENT.useThrusterPlumeV2Renderer.get()) renderFocusedBeam(be, ms, buffer);
            return;
        }

        if(CTConfigs.CLIENT.useThrusterPlumeV2Renderer.get()) return;

        float throttle = Mth.clamp(be.getAppliedThrottle(), 0.0f, 1.0f);
        int alpha = Mth.clamp(Math.round(64.0f + throttle * 191.0f), 0, 255);
        Vec3 effectDirection = be.getVisualEffectDirection().normalize();

        VertexConsumer translucentConsumer = buffer.getBuffer(RenderType.translucent());
        SuperByteBuffer flame = CachedBuffers.partial(flameFrame(be), state);
        rotateNorthFacingEffectBuffer(flame, effectDirection);

        ms.pushPose();
        flame.disableDiffuse().light(0xF000F0).color(255, 255, 255, alpha).renderInto(ms, translucentConsumer);
        ms.popPose();
    }

        /*--------------------------------------------------------##---------------------------------------------------------

        =======================================================================================================================
                                                               Functions
        =======================================================================================================================

        ------------------------------------------------------------##-----------------------------------------------------*/

        // Draw the raised Allay with a livelier animation while the thruster runs
        private void renderAllay(ThrusterBlockEntity be, PoseStack ms,
                MultiBufferSource buffer, int light){
                Level level = be.getLevel();
                if(level == null) return;
                Vec3 dir = Vec3.atLowerCornerOf(be.getBlockDirection().getNormal());
                Vec3 anchor = new Vec3(0.5D, 0.5D, 0.5D).add(dir.scale(-0.15D));
                Quaternionf orientation = rotationFromUp(dir);
                boolean active = be.isActive();
                float time = AnimationTickHolder.getRenderTime(level);
                float animationTime = time * (active ? 2.5F : 1.0F);
                float yaw = (float) Math.toDegrees(allayLookAngle(be, anchor, dir, orientation));
                if(active) yaw += Mth.sin(time * 0.22F) * 30.0F;
                ms.pushPose();
                try{
                        ms.translate(anchor.x, anchor.y, anchor.z);
                        ms.mulPose(orientation);
                        if(active){
                                ms.translate(0.0D, Mth.sin(time * 0.4F) * 0.035D, 0.0D);
                                ms.mulPose(new Quaternionf().rotateZ(Mth.sin(time * 0.3F) * 0.15F));
                        }
                        ms.scale(0.8F, 0.8F, 0.8F);
                        int age = Mth.floor(animationTime);
                        allay.render(level, age, animationTime - age, yaw, ms, buffer, light);
                }finally{
                        ms.popPose();
                }
        }

        // Get the flame frame
        private static PartialModel flameFrame(ThrusterBlockEntity blockEntity) {
                PartialModel[] frames = blockEntity.isSuperheatedMode() || blockEntity.isSoulThruster()
                                ? CTPartialModels.THRUSTER_FLAME_SUPERHEATED_FRAMES
                                : CTPartialModels.THRUSTER_FLAME_FRAMES;
                Level level = blockEntity.getLevel();
                if (level == null || frames.length == 0) {
                        return blockEntity.isSuperheatedMode() || blockEntity.isSoulThruster()
                                        ? CTPartialModels.THRUSTER_FLAME_SUPERHEATED
                                        : CTPartialModels.THRUSTER_FLAME;
                }
                int frame = Mth.floor(AnimationTickHolder.getRenderTime(level)) % frames.length;
                return frames[frame];
        }

        // Get the rotation from up
        private static Quaternionf rotationFromUp(Vec3 dir) {
                Vector3f target = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z);
                if (target.lengthSquared() < 1.0E-6f) {
                        return new Quaternionf();
                }
                return new Quaternionf().rotateTo(new Vector3f(0.0f, 1.0f, 0.0f), target.normalize());
        }

        // Get the Allay look angle
        private static float allayLookAngle(ThrusterBlockEntity blockEntity, Vec3 baseAnchor,
                                                                                 Vec3 nozzleDirection, Quaternionf orientation) {
                LocalPlayer player = Minecraft.getInstance().player;
                if (player == null || player.isInvisible()) {
                        return 0.0f;
                }

                Vec3 blockOrigin = Vec3.atLowerCornerOf(blockEntity.getBlockPos());
                Vec3 allayCenter = blockOrigin.add(baseAnchor)
                                .add(nozzleDirection.scale(ALLAY_LOOK_SCALE * 0.5D));
                Vec3 toPlayer = new Vec3(player.getX(), player.getEyeY(), player.getZ()).subtract(allayCenter);
                Vector3f localX = new Vector3f(1.0f, 0.0f, 0.0f).rotate(orientation);
                Vector3f localZ = new Vector3f(0.0f, 0.0f, 1.0f).rotate(orientation);
                double x = toPlayer.x * localX.x() + toPlayer.y * localX.y() + toPlayer.z * localX.z();
                double z = toPlayer.x * localZ.x() + toPlayer.y * localZ.y() + toPlayer.z * localZ.z();
                if (x * x + z * z < 1.0E-6D) {
                        return 0.0f;
                }
                return (float) Math.toRadians(Math.toDegrees(-Mth.atan2(z, x)) - 90.0D);
        }

        // Rotate the north facing effect buffer
        private static void rotateNorthFacingEffectBuffer(SuperByteBuffer buffer, Vec3 dir) {
                Quaternionf orientation = new Quaternionf().rotateTo(0.0f, 0.0f, -1.0f,
                                (float) dir.x, (float) dir.y, (float) dir.z);
                buffer.rotateCentered(orientation);
        }

        // Publish the interpolated world nozzle; the library retains and advances released exhaust.
        private static void updateWorldPlume(ThrusterBlockEntity be){
                if(!(WorldSpaceParticleEmitter.resolveWorldLevel(be) instanceof ClientLevel level)) return;
                float partialTicks = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
                float intensity = (float) (CTConfigs.CLIENT.thrusterParticleScale.get()
                                * CTConfigs.SERVER.thrusterParticleIntensity.get());
                if(intensity <= 0){ MetaballPlumeRenderer.removeEmitter(be); return; }
                boolean focused = be.isFocusedMode();
                float power = be.isActive() ? Mth.clamp(be.getAppliedThrottle(), 0, 1) : 0;
                float colorTime = AnimationTickHolder.getRenderTime(be.getLevel());
                var frame = SubLevelClientRenderApi.worldFrame(be, partialTicks);
                Vec3 local = be.getVisualEffectDirection().normalize();
                Vector3f axis = new Vector3f((float) (local.x * frame.scale().x),
                                (float) (local.y * frame.scale().y), (float) (local.z * frame.scale().z)).rotate(frame.orientation());
                float scale = axis.length();
                if(scale < 1.0E-5F) return;
                Vec3 dir = new Vec3(axis.x, axis.y, axis.z).normalize();
                double offset = be.getPlumeNozzleOffset();
                Vec3 origin = frame.position().add(dir.scale(offset * scale));
                ColorGradient fuelColors = be.getFuelPlumeColors();
                SeasonalPlumeEffects.Selection colors = SeasonalPlumeEffects.current(be.getPlumeRainbowMode(), be.getPlumeRainbowPalette());
                ColorEffectPreset effect = be.colorEffect();
                int beamColor = be.getBeamColor();
                float reach = focused ? FOCUSED_PLUME_REACH : 7.5F;
                MetaballPlumeRenderer.submitWorld(be, level, origin, dir, power, reach * scale * (float)be.getClusterPlumeScale(),
                                (focused ? .54F : .65F) * scale,
                                progress -> beamColorAt(colors, effect, focused ? beamColor : fuelColors.sample((float) progress),
                                                colorTime, (float) progress),
                                (focused ? be.getBeamMaxOpacity() : .9F) * Math.min(intensity, 1),
                                CTConfigs.CLIENT.usePlumeMetaballRendering.get(),
                                focused ? MetaballPlumeRenderer.Profile.ION : MetaballPlumeRenderer.Profile.AFTERBURNER,
                                effect.additive() ? MetaballPlumeRenderer.BlendMode.ADDITIVE : MetaballPlumeRenderer.BlendMode.DEFAULT,
                                (from, to) -> {
                                        Vec3 motion = to.subtract(from);
                                        return WorldParticleCollision.clipMotion(level, from, motion).distanceToSqr(motion) > 1.0E-8;
                                });
        }

        // Resolve the same live nozzle color for the model and the volume.
        private static int ionColor(ThrusterBlockEntity be, float time, float progress){
                return beamColorAt(SeasonalPlumeEffects.current(be.getPlumeRainbowMode(), be.getPlumeRainbowPalette()),
                                be.colorEffect(), be.getBeamColor(), time, progress);
        }

        // Color the white glow groups every frame instead of baking a stale tint into the chunk.
        private static void renderIonGlow(ThrusterBlockEntity be, PoseStack ms, MultiBufferSource buffer){
                var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(be.getBlockState());
                if(!(model instanceof EmissiveModelParts parts)) return;
                float time = AnimationTickHolder.getRenderTime(be.getLevel());
                int color = ionColor(be, time, 0);
                float brightness = 0.3F + 0.7F * Mth.clamp(be.getAppliedThrottle(), 0, 1);
                int outer = ColorGradient.blend(0, color, brightness);
                int inner = ColorGradient.blend(0, ColorGradient.blend(color, 0xFFFFFF, 0.35F), brightness);
                parts.render(ms, buffer, be.getBlockState(), group -> group == 0 ? inner : outer);
        }

        // Draw the legacy focused beam when the V2 renderer is disabled.
        private static void renderFocusedBeam(ThrusterBlockEntity blockEntity, PoseStack ms, MultiBufferSource buffer) {
                Vec3 dir = blockEntity.getVisualEffectDirection().normalize();
                if (dir.lengthSqr() < 1.0E-5D) {
                        return;
                }

                float beamLength = Mth.clamp((float) blockEntity.getForcedProcessingDistance(), .75F, 12F) * (float)blockEntity.getClusterPlumeScale();
                int beamColor = blockEntity.getBeamColor();
                SeasonalPlumeEffects.Selection colors = SeasonalPlumeEffects.current(
                                blockEntity.getPlumeRainbowMode(), blockEntity.getPlumeRainbowPalette());
                float throttle = Mth.clamp(blockEntity.getAppliedThrottle(), 0.0f, 1.0f);
                float beamAlpha = Mth.clamp(blockEntity.getBeamMaxOpacity() * (0.15f + 0.85f * throttle), 0.0f, 1.0f);
                Level level = blockEntity.getLevel();
                float renderTime = level == null ? 0.0f : AnimationTickHolder.getRenderTime(level);
                VertexConsumer builder = buffer.getBuffer(RenderType.entityTranslucentEmissive(BEACON_BEAM_TEXTURE, true));

                ms.pushPose();

                ms.translate(0.5D, 0.5D, 0.5D);
                ms.mulPose(new Quaternionf().rotateTo(0.0f, 0.0f, 1.0f,
                                (float) dir.x, (float) dir.y, (float) dir.z));
                renderBeaconBeam(builder, ms, beamLength, beamColor, colors, blockEntity.colorEffect(), beamAlpha, renderTime);
                ms.popPose();
        }

        // Draw the beacon beam
        private static void renderBeaconBeam(VertexConsumer builder, PoseStack ms, float length,
                                             int beamColor, SeasonalPlumeEffects.Selection colors,
                                             ColorEffectPreset effect, float alpha, float renderTime) {
                float start = 0.35f;
                float end = length + start;
                int segments = Math.max(4, Mth.ceil(length * 2.0f));
                float scroll = -renderTime * 0.025f;

                renderBeaconBeamLayer(builder, ms, start, end, segments, 0.115f * BEAM_WIDTH_SCALE,
                                beamColor, colors, effect, alpha, scroll, 1.0f, renderTime);
                renderBeaconBeamLayer(builder, ms, start, end, segments, 0.32f * BEAM_WIDTH_SCALE,
                                beamColor, colors, effect, alpha, scroll * 0.65f, 0.38f, renderTime);
        }

        // Draw the beacon beam layer
        private static void renderBeaconBeamLayer(VertexConsumer builder, PoseStack ms, float start, float end,
                                                  int segments, float radius, int beamColor,
                                                  SeasonalPlumeEffects.Selection colors,
                                                  ColorEffectPreset effect, float alpha, float scroll, float alphaScale, float renderTime) {
                for (int side = 0; side < 4; side++) {
                        float angle0 = (float) (Math.PI * 0.5D * side + Math.PI * 0.25D);
                        float angle1 = (float) (Math.PI * 0.5D * (side + 1) + Math.PI * 0.25D);
                        float x0 = Mth.cos(angle0) * radius;
                        float y0 = Mth.sin(angle0) * radius;
                        float x1 = Mth.cos(angle1) * radius;
                        float y1 = Mth.sin(angle1) * radius;

                        for (int segment = 0; segment < segments; segment++) {
                                float t0 = segment / (float) segments;
                                float t1 = (segment + 1) / (float) segments;
                                float z0 = Mth.lerp(t0, start, end);
                                float z1 = Mth.lerp(t1, start, end);
                                float alpha0 = alpha * alphaScale * beamDistanceAlpha(t0);
                                float alpha1 = alpha * alphaScale * beamDistanceAlpha(t1);
                                float v0 = scroll + z0 * 0.35f;
                                float v1 = scroll + z1 * 0.35f;
                                int color0 = beamColorAt(colors, effect, beamColor, renderTime, t0);
                                int color1 = beamColorAt(colors, effect, beamColor, renderTime, t1);
                                addBeamQuad(builder, ms, x0, y0, x1, y1, z0, z1,
                                                color0, color1, alpha0, alpha1, v0, v1);
                        }
                }
        }

        // Resolve one end of a focused beam segment
        private static int beamColorAt(SeasonalPlumeEffects.Selection colors, ColorEffectPreset effect, int fallback,
                                       float renderTime, float progress) {
                return colors.mode() == PlumeRainbow.Mode.OFF ? (effect.active() ? effect.sample(renderTime, progress, 0) : fallback)
                                : PlumeRainbow.color(colors.mode(), colors.palette(),
                                                (double) renderTime, progress, 0);
        }

        // Get the beam distance alpha
        private static float beamDistanceAlpha(float distanceFraction) {
                return (float) Math.pow(Mth.clamp(1.0f - distanceFraction, 0.0f, 1.0f), 1.65D);
        }

        // Add the beam quad
        private static void addBeamQuad(VertexConsumer builder, PoseStack ms,
                                        float x0, float y0, float x1, float y1, float z0, float z1,
                                        int color0, int color1, float alpha0, float alpha1,
                                        float v0, float v1) {
                Matrix4f matrix = ms.last().pose();
                builder.addVertex(matrix, x0, y0, z0)
                                .setColor((color0 >> 16 & 0xFF) / 255.0f,
                                                (color0 >> 8 & 0xFF) / 255.0f, (color0 & 0xFF) / 255.0f, alpha0)
                                .setUv(0.0f, v0)
                                .setLight(0xF000F0)
                                .setOverlay(OverlayTexture.NO_OVERLAY)
                                .setNormal(0.0f, 1.0f, 0.0f);
                builder.addVertex(matrix, x1, y1, z0)
                                .setColor((color0 >> 16 & 0xFF) / 255.0f,
                                                (color0 >> 8 & 0xFF) / 255.0f, (color0 & 0xFF) / 255.0f, alpha0)
                                .setUv(1.0f, v0)
                                .setLight(0xF000F0)
                                .setOverlay(OverlayTexture.NO_OVERLAY)
                                .setNormal(0.0f, 1.0f, 0.0f);
                builder.addVertex(matrix, x1, y1, z1)
                                .setColor((color1 >> 16 & 0xFF) / 255.0f,
                                                (color1 >> 8 & 0xFF) / 255.0f, (color1 & 0xFF) / 255.0f, alpha1)
                                .setUv(1.0f, v1)
                                .setLight(0xF000F0)
                                .setOverlay(OverlayTexture.NO_OVERLAY)
                                .setNormal(0.0f, 1.0f, 0.0f);
                builder.addVertex(matrix, x0, y0, z1)
                                .setColor((color1 >> 16 & 0xFF) / 255.0f,
                                                (color1 >> 8 & 0xFF) / 255.0f, (color1 & 0xFF) / 255.0f, alpha1)
                                .setUv(0.0f, v1)
                                .setLight(0xF000F0)
                                .setOverlay(OverlayTexture.NO_OVERLAY)
                                .setNormal(0.0f, 1.0f, 0.0f);
        }

        // Check if this should render off screen
        @Override
        public boolean shouldRenderOffScreen(ThrusterBlockEntity blockEntity) {
                return true;
        }

        // Get the render bounding box
        @Override
        public @NotNull AABB getRenderBoundingBox(@NotNull ThrusterBlockEntity blockEntity) {
                return blockEntity.getRenderBoundingBox();
        }

        // Get the view distance
        @Override
        public int getViewDistance() {
                return 256;
        }
}
