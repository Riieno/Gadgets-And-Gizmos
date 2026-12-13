package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.client.create.CasingAppearanceModels;
import com.rieno.gadgetsandgizmos.lib.client.render.EmissiveModelParts;
import com.rieno.gadgetsandgizmos.content.ThrusterBlock;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.registry.CTEntityTypes;
import com.simibubi.create.content.fluids.tank.FluidTankRenderer;
import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import com.simibubi.create.content.kinetics.simpleRelays.encased.EncasedCogRenderer;
import com.simibubi.create.content.kinetics.simpleRelays.encased.EncasedCogVisual;
import com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

// Register the client renderers
public final class CTClientRenderers {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the CT client renderers
    private CTClientRenderers() {
    }

    // Register the visualizers
    public static void registerVisualizers() {
        BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(ResourceLocation.parse("simulated:swivel_bearing"))
                .ifPresent(type -> SimpleBlockEntityVisualizer.builder(CTClientRenderers.<dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity>cast(type))
                        .factory(dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingVisual::new)
                        .neverSkipVanillaRender().apply());
        SimpleBlockEntityVisualizer.builder(CTBlockEntities.BLACKSTONE_ENCASED_SHAFT.get())
                .factory(SingleAxisRotatingVisual::shaft).apply();
        SimpleBlockEntityVisualizer.builder(CTBlockEntities.BLACKSTONE_ENCASED_COGWHEEL.get())
                .factory(EncasedCogVisual::small).apply();
        SimpleBlockEntityVisualizer.builder(CTBlockEntities.BLACKSTONE_ENCASED_LARGE_COGWHEEL.get())
                .factory(EncasedCogVisual::large).apply();
        if (CTBlockEntities.THRUSTER_BEARING != null) {
            SimpleBlockEntityVisualizer.builder(CTBlockEntities.THRUSTER_BEARING.get())
                    .factory(ThrusterBearingVisual::new)
                    .neverSkipVanillaRender()
                    .apply();
        }
        if(CTBlockEntities.VECTOR_BEARING != null){
            SimpleBlockEntityVisualizer.builder(CTBlockEntities.VECTOR_BEARING.get())
                    .factory(VectorBearingVisual::new)
                    .neverSkipVanillaRender()
                    .apply();
        }
        if (CTBlockEntities.AILERON_BEARING != null) {
            SimpleBlockEntityVisualizer.builder(CTBlockEntities.AILERON_BEARING.get())
                    .factory(AileronBearingShaftVisual::new)
                    .neverSkipVanillaRender()
                    .apply();
        }
        if (CTBlockEntities.SCISSOR_PISTON != null) {
            SimpleBlockEntityVisualizer.builder(CTBlockEntities.SCISSOR_PISTON.get())
                    .factory(ScissorPistonShaftVisual::new)
                    .neverSkipVanillaRender()
                    .apply();
        }
        if (CTBlockEntities.CLAW != null) {
            SimpleBlockEntityVisualizer.builder(CTBlockEntities.CLAW.get())
                .factory(ClawVisual::new)
                .neverSkipVanillaRender()
                .apply();
        }
        if (CTBlockEntities.PHYSICS_GANTRY_CARRIAGE != null) {
            SimpleBlockEntityVisualizer.builder(CTBlockEntities.PHYSICS_GANTRY_CARRIAGE.get())
                .factory(PhysicsGantryCarriageVisual::new)
                .apply();
        }
        if (CTBlockEntities.PHYSICS_GANTRY_BELT_WHEEL != null) {
            SimpleBlockEntityVisualizer.builder(CTBlockEntities.PHYSICS_GANTRY_BELT_WHEEL.get())
                .factory(PhysicsGantryBeltWheelVisual::new)
                .neverSkipVanillaRender()
                .apply();
        }
        if (CTBlockEntities.RCS_THRUSTER != null) {
            SimpleBlockEntityVisualizer.builder(CTBlockEntities.RCS_THRUSTER.get())
                    .factory(RcsThrusterVisual::new)
                    .apply();
        }
        if (CTBlockEntities.RATCHET_COGWHEEL != null) {
            SimpleBlockEntityVisualizer.builder(CTBlockEntities.RATCHET_COGWHEEL.get())
                    .factory(RatchetCogwheelVisual::new)
                    .apply();
        }

    }

    // Register the renderers
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers evt) {
        CTPartialModels.init();
        evt.registerBlockEntityRenderer(CTBlockEntities.BLACKSTONE_ENCASED_SHAFT.get(), ShaftRenderer::new);
        evt.registerBlockEntityRenderer(CTBlockEntities.BLACKSTONE_ENCASED_COGWHEEL.get(), EncasedCogRenderer::small);
        evt.registerBlockEntityRenderer(CTBlockEntities.BLACKSTONE_ENCASED_LARGE_COGWHEEL.get(), EncasedCogRenderer::large);
        evt.registerBlockEntityRenderer(CTBlockEntities.CAMERA.get(), CameraRenderer::new);
        if (CTBlockEntities.BLACKSTONE_PIPE != null) evt.registerBlockEntityRenderer(CTBlockEntities.BLACKSTONE_PIPE.get(), BlackstonePipeRenderer::new);
        evt.registerBlockEntityRenderer(CTBlockEntities.WORLD_HOLOGRAM_PROJECTOR.get(), WorldHologramProjectorRenderer::new);
        if (CTEntityTypes.LAUNCHED_CLAW != null) {
            evt.registerEntityRenderer(CTEntityTypes.LAUNCHED_CLAW.get(), EntityLauncherClawRenderer::new);
        }
        if (CTEntityTypes.PLAYER_MANNEQUIN != null) {
            evt.registerEntityRenderer(CTEntityTypes.PLAYER_MANNEQUIN.get(), PlayerMannequinRenderer::new);
        }
        if (CTBlockEntities.ALTERNATOR != null) evt.registerBlockEntityRenderer(CTBlockEntities.ALTERNATOR.get(), AlternatorRenderer::new);
        if (CTBlockEntities.FUEL_OXIDIZER != null) evt.registerBlockEntityRenderer(CTBlockEntities.FUEL_OXIDIZER.get(), FuelOxidizerRenderer::new);
        if (CTBlockEntities.INDUSTRIAL_MOTOR != null) evt.registerBlockEntityRenderer(CTBlockEntities.INDUSTRIAL_MOTOR.get(), IndustrialMotorRenderer::new);
        if (CTBlockEntities.VARIABLE_TRANSMISSION != null) evt.registerBlockEntityRenderer(CTBlockEntities.VARIABLE_TRANSMISSION.get(), VariableTransmissionRenderer::new);
        if (CTBlockEntities.BIDIRECTIONAL_GEARBOX != null) evt.registerBlockEntityRenderer(CTBlockEntities.BIDIRECTIONAL_GEARBOX.get(), BiDirectionalGearboxRenderer::new);
        if (CTBlockEntities.BI_DIRECTIONAL_GEARSHIFT != null) evt.registerBlockEntityRenderer(cast(CTBlockEntities.BI_DIRECTIONAL_GEARSHIFT.get()), BiDirectionalGearboxRenderer::new);
        if (CTBlockEntities.RATCHET_COGWHEEL != null) evt.registerBlockEntityRenderer(CTBlockEntities.RATCHET_COGWHEEL.get(), RatchetCogwheelRenderer::new);
        if (CTBlockEntities.VECTOR_BEARING != null) evt.registerBlockEntityRenderer(CTBlockEntities.VECTOR_BEARING.get(), VectorBearingRenderer::new);
        if (CTBlockEntities.AILERON_BEARING != null) evt.registerBlockEntityRenderer(CTBlockEntities.AILERON_BEARING.get(), AileronBearingRenderer::new);
        if (CTBlockEntities.SCISSOR_PISTON != null) evt.registerBlockEntityRenderer(CTBlockEntities.SCISSOR_PISTON.get(), ScissorPistonRenderer::new);
        if (CTBlockEntities.SCISSOR_PISTON_LINK != null) evt.registerBlockEntityRenderer(CTBlockEntities.SCISSOR_PISTON_LINK.get(), ScissorPistonArmRenderer::new);
        if (CTBlockEntities.THRUSTER != null) evt.registerBlockEntityRenderer(CTBlockEntities.THRUSTER.get(), ThrusterRenderer::new);
        if (CTBlockEntities.THRUSTER_BEARING != null) evt.registerBlockEntityRenderer(CTBlockEntities.THRUSTER_BEARING.get(), ThrusterBearingRenderer::new);
        if (CTBlockEntities.ANALOGUE_JOYSTICK != null) evt.registerBlockEntityRenderer(CTBlockEntities.ANALOGUE_JOYSTICK.get(), AnalogueJoystickRenderer::new);
        if (CTBlockEntities.DOUBLE_BUTTON != null) evt.registerBlockEntityRenderer(CTBlockEntities.DOUBLE_BUTTON.get(), DoubleButtonRenderer::new);
        if (CTBlockEntities.ANALOGUE_CONTRAPTION_CONTROLLER != null) evt.registerBlockEntityRenderer(CTBlockEntities.ANALOGUE_CONTRAPTION_CONTROLLER.get(), AnalogueContraptionControllerRenderer::new);
        if (CTBlockEntities.ADVANCED_CONTRAPTION_CONTROLLER != null) evt.registerBlockEntityRenderer(CTBlockEntities.ADVANCED_CONTRAPTION_CONTROLLER.get(), AnalogueContraptionControllerRenderer::new);
        if (CTBlockEntities.ACC_DISPLAY != null) evt.registerBlockEntityRenderer(CTBlockEntities.ACC_DISPLAY.get(), AccDisplayRenderer::new);
        if (CTBlockEntities.ADVANCED_NAVIGATION_TABLE != null) evt.registerBlockEntityRenderer(CTBlockEntities.ADVANCED_NAVIGATION_TABLE.get(), AdvancedNavigationTableRenderer::new);
        if (CTBlockEntities.SHIP_DOCK != null) evt.registerBlockEntityRenderer(CTBlockEntities.SHIP_DOCK.get(), ShipDockRenderer::new);
        if (CTBlockEntities.DIAGNOSTIC_TABLET != null) evt.registerBlockEntityRenderer(CTBlockEntities.DIAGNOSTIC_TABLET.get(), DiagnosticTabletRenderer::new);
        if (CTBlockEntities.CLAW != null) evt.registerBlockEntityRenderer(CTBlockEntities.CLAW.get(), ClawRenderer::new);
        if (CTBlockEntities.ENTITY_LAUNCHER_ANCHOR != null) evt.registerBlockEntityRenderer(CTBlockEntities.ENTITY_LAUNCHER_ANCHOR.get(), EntityLauncherAnchorRenderer::new);
        if (CTBlockEntities.ROPE_KNOT != null) evt.registerBlockEntityRenderer(CTBlockEntities.ROPE_KNOT.get(), RopeKnotRenderer::new);
        if (CTBlockEntities.POWERED_ZIPLINE != null) evt.registerBlockEntityRenderer(CTBlockEntities.POWERED_ZIPLINE.get(), PoweredZiplineRenderer::new);
        if (CTBlockEntities.PHYSICS_GANTRY_CARRIAGE != null) evt.registerBlockEntityRenderer(CTBlockEntities.PHYSICS_GANTRY_CARRIAGE.get(), PhysicsGantryCarriageRenderer::new);
        if (CTBlockEntities.PHYSICS_GANTRY_SHAFT != null) evt.registerBlockEntityRenderer(CTBlockEntities.PHYSICS_GANTRY_SHAFT.get(), PhysicsGantryShaftRenderer::new);
        if (CTBlockEntities.PHYSICS_GANTRY_BELT_WHEEL != null) evt.registerBlockEntityRenderer(CTBlockEntities.PHYSICS_GANTRY_BELT_WHEEL.get(), PhysicsGantryBeltWheelRenderer::new);
        if (CTBlockEntities.RCS_THRUSTER != null) evt.registerBlockEntityRenderer(CTBlockEntities.RCS_THRUSTER.get(), RcsThrusterRenderer::new);
        if (CTBlockEntities.PHYSICS_STAFF_ANCHOR != null) evt.registerBlockEntityRenderer(CTBlockEntities.PHYSICS_STAFF_ANCHOR.get(), PhysicsStaffAnchorRenderer::new);
        if (CTBlockEntities.SMART_TANK != null) evt.registerBlockEntityRenderer(
                cast(CTBlockEntities.SMART_TANK.get()), SmartContainerTabletRenderer.Tank::new);
        if (CTBlockEntities.SMART_VAULT != null) evt.registerBlockEntityRenderer(
                cast(CTBlockEntities.SMART_VAULT.get()), SmartContainerTabletRenderer.Vault::new);
        if (CTBlockEntities.SMART_BATTERY != null) evt.registerBlockEntityRenderer(
                cast(CTBlockEntities.SMART_BATTERY.get()), SmartContainerTabletRenderer.Vault::new);
        evt.registerBlockEntityRenderer(BlockEntityType.LECTERN, PortableLecternControllerRenderer::new);

        BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(ResourceLocation.parse("simulated:swivel_bearing_link_block"))
            .ifPresent(type -> evt.registerBlockEntityRenderer(cast(type), ThrusterSwivelBearingPlateRenderer::new));
        BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(ResourceLocation.parse("simulated:swivel_bearing"))
            .ifPresent(type -> evt.registerBlockEntityRenderer(cast(type), AnchoredSwivelBearingRenderer::new));
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Modify the baking result
    public static void modifyBakingResult(ModelEvent.ModifyBakingResult evt) {
        var links = java.util.Set.of("createthrusters:vector_bearing_link", "createthrusters:aileron_bearing_link",
                "createthrusters:thruster_bearing_link", "simulated:swivel_bearing_link_block");
        evt.getModels().replaceAll((location, model) -> links.contains(location.id().toString())
                && !ModelResourceLocation.INVENTORY_VARIANT.equals(location.getVariant())
                ? new com.rieno.gadgetsandgizmos.lib.client.model.AnchoredLinkModel(model) : model);
        evt.getModels().replaceAll((location, model) -> {
            String variant = location.getVariant();
            if(!variant.contains("focused=true") || !variant.contains("powered=true")
                    || !(BuiltInRegistries.BLOCK.get(location.id()) instanceof ThrusterBlock)) return model;
            return new EmissiveModelParts(model, group -> group == 0 || group == 1);
        });
        ResourceLocation blockId = ResourceLocation.fromNamespaceAndPath(
                CreateThrusters.MOD_ID, "copycat_double_button");
        ResourceLocation dockingConnectorId = ResourceLocation.fromNamespaceAndPath("simulated", "docking_connector");
        ResourceLocation pairedDockingConnectorId = ResourceLocation.fromNamespaceAndPath(
                "simulated", "paired_docking_connector");
        evt.getModels().replaceAll((location, model) -> {
            if (!location.id().equals(blockId)
                    || ModelResourceLocation.INVENTORY_VARIANT.equals(location.getVariant())
                    || model instanceof CopycatDoubleButtonModel) {
                return model;
            }
            return new CopycatDoubleButtonModel(model);
        });
        evt.getModels().replaceAll((location, model) -> {
            if ((!location.id().equals(dockingConnectorId) && !location.id().equals(pairedDockingConnectorId))
                    || ModelResourceLocation.INVENTORY_VARIANT.equals(location.getVariant())
                    || model instanceof DockingConnectorRetexturedModel) {
                return model;
            }
            return new DockingConnectorRetexturedModel(model);
        });
        BlackstoneCasingConnectedTextures.register();
        if (CTBlocks.BLACKSTONE_CASING != null) {
            evt.getModels().replaceAll((location, model) -> {
                net.minecraft.world.level.block.Block block = BuiltInRegistries.BLOCK.get(location.id());
                if (ModelResourceLocation.INVENTORY_VARIANT.equals(location.getVariant())) {
                    return model;
                }
                return BlackstoneCasingConnectedTextures.wrap(model, block);
            });
        }
        if (CTBlocks.PHYSICS_GANTRY_BELT_WHEEL != null) {
            ResourceLocation beltWheelId = CTBlocks.PHYSICS_GANTRY_BELT_WHEEL.getId();
            ResourceLocation beltWheelCasing = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/andesite_casing");
            ResourceLocation beltWheelSide = ResourceLocation.fromNamespaceAndPath("create", "block/andesite_encased_cogwheel_side");
            evt.getModels().replaceAll((location, model) -> {
                if (!location.id().equals(beltWheelId)
                        || ModelResourceLocation.INVENTORY_VARIANT.equals(location.getVariant())) return model;
                return CasingAppearanceModels.wrap(model, beltWheelCasing, beltWheelSide, "_encased_cogwheel_side");
            });
        }
        AccDisplayConnectedTextures.register();
        SmartStorageConnectedTextures.register();
        if (CTBlocks.ACC_DISPLAY != null) {
            evt.getModels().replaceAll((location, model) -> {
                if(ModelResourceLocation.INVENTORY_VARIANT.equals(location.getVariant())) return model;
                net.minecraft.world.level.block.Block block = BuiltInRegistries.BLOCK.get(location.id());
                if (block == CTBlocks.ACC_DISPLAY.get()
                        || block == CTBlocks.ACC_DISPLAY_BLOCK.get()
                        || block == CTBlocks.ACC_DISPLAY_PANEL.get()
                        || block == CTBlocks.ACC_DISPLAY_HALF_PANEL.get()
                        || block == CTBlocks.ACC_DISPLAY_SLAB.get()) {
                    return AccDisplayConnectedTextures.wrap(block, model);
                }
                return model;
            });
        }
        if (CTBlocks.SMART_VAULT != null) {
            evt.getModels().replaceAll((location, model) -> {
                if(ModelResourceLocation.INVENTORY_VARIANT.equals(location.getVariant())) return model;
                net.minecraft.world.level.block.Block block = BuiltInRegistries.BLOCK.get(location.id());
                if (block == CTBlocks.SMART_VAULT.get()
                        || block == CTBlocks.SMART_BATTERY.get()
                        || block == CTBlocks.SMART_TANK.get()) {
                    return SmartStorageConnectedTextures.wrap(block, model);
                }
                return model;
            });
        }
    }

    // Get the cast
    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> cast(BlockEntityType<?> type) {
        return (BlockEntityType<T>) type;
    }
}
